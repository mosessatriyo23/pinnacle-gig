/**
 * Pinnacle Gig - proxy Claude untuk juri dan demo (Cloudflare Worker).
 *
 * Aplikasi desktop tidak pernah memegang API key Anthropic. Juri cukup diberi URL proxy
 * dan kode akses; key asli tersimpan sebagai secret di Worker ini.
 *
 * Pengaman:
 * - Hanya meneruskan POST /v1/messages (endpoint yang dipakai aplikasi).
 * - Wajib kode akses yang cocok. SDK Java mengirimnya sebagai `Authorization: Bearer <kode>`;
 *   header `x-api-key` juga diterima (mis. untuk uji dengan curl). Kode dibandingkan
 *   lewat hash SHA-256 supaya waktu pembandingan tidak membocorkan panjang kode.
 * - Body dibangun ulang hanya dari field yang dipakai aplikasi. Field lain (mis. `speed`,
 *   `container`, `mcp_servers`) dan tool bawaan server (web search, code execution) ditolak.
 * - Hanya header beta yang dipakai aplikasi yang diteruskan.
 * - Model dibatasi, max_tokens dibatasi, ukuran body dibatasi.
 * - Rate limit per kode akses (binding Rate Limiting Cloudflare, lihat wrangler.toml).
 * - Atur juga batas belanja bulanan di Claude Console untuk workspace key ini.
 *
 * Secret (set lewat `wrangler secret put`):
 *   ANTHROPIC_API_KEY  key Anthropic asli
 *   ACCESS_CODE        kode akses untuk juri (boleh beberapa, pisahkan dengan koma)
 * Variabel (wrangler.toml):
 *   ALLOWED_MODELS     daftar model yang boleh dipakai, dipisah koma
 *   MAX_TOKENS         batas atas max_tokens per permintaan
 *   MAX_BODY_BYTES     batas ukuran body permintaan (default 200000)
 * Binding (wrangler.toml):
 *   RATE_LIMITER       Rate Limiting Cloudflare; tanpa binding dipakai batas per-isolate
 */

const UPSTREAM = "https://api.anthropic.com";

/** Field yang boleh diteruskan ke Claude: hanya yang dipakai aplikasi. */
const ALLOWED_FIELDS = new Set([
  "model", "max_tokens", "system", "messages", "tools", "tool_choice",
  "output_config", "fallbacks", "stream", "cache_control",
]);
const ALLOWED_BETAS = new Set(["server-side-fallback-2026-07-01"]);
const ALLOWED_EFFORTS = new Set(["low", "medium", "high"]);
const MAX_TOOLS = 32;
const FALLBACK_RATE = { limit: 20, periodMs: 60_000 };

export default {
  async fetch(request, env) {
    const url = new URL(request.url);

    if (request.method === "GET" && url.pathname === "/") {
      return json(200, { ok: true, service: "pinnacle-gig-proxy" });
    }
    if (request.method !== "POST" || url.pathname !== "/v1/messages") {
      return error(404, "not_found_error", "Endpoint tidak tersedia di proxy ini.");
    }

    const given = accessCodeFrom(request);
    const codes = String(env.ACCESS_CODE || "")
      .split(",")
      .map((c) => c.trim())
      .filter(Boolean);
    if (codes.length === 0 || !(await matchesAny(given, codes))) {
      return error(401, "authentication_error", "Kode akses tidak valid.");
    }
    if (!env.ANTHROPIC_API_KEY) {
      return error(500, "api_error", "Proxy belum dikonfigurasi.");
    }

    if (!(await withinRateLimit(env, await sha256Hex(given)))) {
      return error(429, "rate_limit_error", "Terlalu banyak permintaan. Tunggu sebentar lalu coba lagi.");
    }

    const maxBytes = Number(env.MAX_BODY_BYTES || 200_000);
    const declared = Number(request.headers.get("content-length") || 0);
    if (declared > maxBytes) return tooLarge(maxBytes);
    const raw = await request.text();
    if (new TextEncoder().encode(raw).length > maxBytes) return tooLarge(maxBytes);

    let body;
    try {
      body = JSON.parse(raw);
    } catch {
      return error(400, "invalid_request_error", "Body harus JSON.");
    }
    if (!body || typeof body !== "object" || Array.isArray(body)) {
      return error(400, "invalid_request_error", "Body harus objek JSON.");
    }

    const problem = validate(body, env);
    if (problem) return error(400, "invalid_request_error", problem);

    const forwarded = {};
    for (const key of ALLOWED_FIELDS) if (key in body) forwarded[key] = body[key];
    const cap = Number(env.MAX_TOKENS || 16000);
    forwarded.max_tokens = Math.min(Number(body.max_tokens) || cap, cap);

    const betas = (request.headers.get("anthropic-beta") || "")
      .split(",")
      .map((b) => b.trim())
      .filter(Boolean);
    const unknownBeta = betas.find((b) => !ALLOWED_BETAS.has(b));
    if (unknownBeta) {
      return error(400, "invalid_request_error", `Fitur beta ${unknownBeta} tidak diizinkan di proxy ini.`);
    }

    const headers = new Headers({
      "content-type": "application/json",
      "x-api-key": env.ANTHROPIC_API_KEY,
      "anthropic-version": request.headers.get("anthropic-version") || "2023-06-01",
    });
    if (betas.length) headers.set("anthropic-beta", betas.join(","));

    // Query hanya `beta=true` (dipakai SDK untuk endpoint beta); yang lain dibuang.
    const query = url.searchParams.get("beta") === "true" ? "?beta=true" : "";
    const upstream = await fetch(UPSTREAM + url.pathname + query, {
      method: "POST",
      headers,
      body: JSON.stringify(forwarded),
    });

    // Kembalikan respons apa adanya (termasuk streaming), tanpa header yang membocorkan detail akun.
    const out = new Headers();
    for (const [k, v] of upstream.headers) {
      const key = k.toLowerCase();
      if (key === "content-type" || key === "request-id" || key.startsWith("retry-after")) out.set(k, v);
    }
    return new Response(upstream.body, { status: upstream.status, headers: out });
  },
};

/** Mengembalikan pesan kesalahan, atau null bila body boleh diteruskan. */
function validate(body, env) {
  const extra = Object.keys(body).filter((k) => !ALLOWED_FIELDS.has(k) && k !== "max_tokens");
  if (extra.length) return `Field ${extra.join(", ")} tidak diizinkan di proxy ini.`;

  const allowedModels = String(env.ALLOWED_MODELS || "claude-opus-5-5")
    .split(",")
    .map((m) => m.trim());
  if (!allowedModels.includes(body.model)) return `Model ${body.model} tidak diizinkan di proxy ini.`;

  if (!Array.isArray(body.messages) || body.messages.length === 0) return "messages wajib diisi.";

  if ("tools" in body) {
    if (!Array.isArray(body.tools) || body.tools.length > MAX_TOOLS) return `tools harus berupa daftar (maks. ${MAX_TOOLS}).`;
    for (const tool of body.tools) {
      // Tool bawaan server (web search, code execution, dll.) punya `type` dan tanpa input_schema.
      const custom = tool && typeof tool === "object" && tool.input_schema
        && (tool.type === undefined || tool.type === "custom");
      if (!custom) return "Hanya tool buatan aplikasi yang diizinkan; tool bawaan server ditolak.";
    }
  }

  if ("tool_choice" in body) {
    const type = body.tool_choice && body.tool_choice.type;
    if (type !== "auto" && type !== "none") return "tool_choice hanya boleh auto atau none.";
  }

  if ("output_config" in body) {
    const oc = body.output_config;
    if (!oc || typeof oc !== "object" || Object.keys(oc).some((k) => k !== "effort")) {
      return "output_config hanya boleh berisi effort.";
    }
    if (oc.effort !== undefined && !ALLOWED_EFFORTS.has(oc.effort)) return `effort ${oc.effort} tidak diizinkan.`;
  }

  if ("fallbacks" in body && body.fallbacks !== "default") return "fallbacks hanya boleh \"default\".";

  if ("stream" in body && typeof body.stream !== "boolean") return "stream harus boolean.";

  if ("cache_control" in body) {
    const cc = body.cache_control;
    if (!cc || cc.type !== "ephemeral" || Object.keys(cc).some((k) => k !== "type")) {
      return "cache_control hanya boleh {\"type\": \"ephemeral\"}.";
    }
  }
  return null;
}

// ---- rate limit -----------------------------------------------------------------------------

const localWindows = new Map();

async function withinRateLimit(env, key) {
  if (env.RATE_LIMITER && typeof env.RATE_LIMITER.limit === "function") {
    const { success } = await env.RATE_LIMITER.limit({ key });
    return success;
  }
  // Cadangan tanpa binding: jendela geser per isolate (tidak dibagi antar-lokasi, tapi tetap menahan banjir).
  const now = Date.now();
  const recent = (localWindows.get(key) || []).filter((t) => now - t < FALLBACK_RATE.periodMs);
  if (recent.length >= FALLBACK_RATE.limit) {
    localWindows.set(key, recent);
    return false;
  }
  recent.push(now);
  localWindows.set(key, recent);
  return true;
}

// ---- kode akses -----------------------------------------------------------------------------

function accessCodeFrom(request) {
  const auth = request.headers.get("authorization") || "";
  const bearer = auth.match(/^Bearer\s+(.+)$/i);
  if (bearer) return bearer[1].trim();
  return (request.headers.get("x-api-key") || "").trim();
}

async function sha256(text) {
  return new Uint8Array(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(text)));
}

async function sha256Hex(text) {
  return [...(await sha256(text))].map((b) => b.toString(16).padStart(2, "0")).join("");
}

/** Membandingkan hash (panjang selalu 32 byte) supaya waktu tidak bergantung pada panjang kode. */
async function matchesAny(given, codes) {
  const g = await sha256(given);
  let match = false;
  for (const code of codes) {
    const c = await sha256(code);
    let diff = 0;
    for (let i = 0; i < c.length; i++) diff |= c[i] ^ g[i];
    match = match || diff === 0;
  }
  return match;
}

// ---- respons --------------------------------------------------------------------------------

function tooLarge(maxBytes) {
  return error(413, "request_too_large", `Permintaan melebihi ${maxBytes} byte.`);
}

function json(status, obj) {
  return new Response(JSON.stringify(obj), { status, headers: { "content-type": "application/json" } });
}

function error(status, type, message) {
  return json(status, { type: "error", error: { type, message } });
}
