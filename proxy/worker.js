/**
 * Pinnacle Gig - proxy Claude untuk juri dan demo (Cloudflare Worker).
 *
 * Aplikasi desktop tidak pernah memegang API key Anthropic. Juri cukup diberi URL proxy
 * dan kode akses; key asli tersimpan sebagai secret di Worker ini.
 *
 * Pengaman:
 * - Hanya meneruskan POST /v1/messages (endpoint yang dipakai aplikasi).
 * - Wajib kode akses yang cocok (dikirim aplikasi sebagai header x-api-key).
 * - Model dibatasi ke daftar yang diizinkan, max_tokens dibatasi.
 * - Atur juga batas belanja bulanan di Claude Console untuk workspace key ini.
 *
 * Secret (set lewat `wrangler secret put`):
 *   ANTHROPIC_API_KEY  key Anthropic asli
 *   ACCESS_CODE        kode akses untuk juri (boleh beberapa, pisahkan dengan koma)
 * Variabel (wrangler.toml):
 *   ALLOWED_MODELS     daftar model yang boleh dipakai, dipisah koma
 *   MAX_TOKENS         batas atas max_tokens per permintaan
 */

const UPSTREAM = "https://api.anthropic.com";

export default {
  async fetch(request, env) {
    const url = new URL(request.url);

    if (request.method === "GET" && url.pathname === "/") {
      return json(200, { ok: true, service: "pinnacle-gig-proxy" });
    }
    if (request.method !== "POST" || url.pathname !== "/v1/messages") {
      return error(404, "not_found_error", "Endpoint tidak tersedia di proxy ini.");
    }

    const codes = String(env.ACCESS_CODE || "")
      .split(",")
      .map((c) => c.trim())
      .filter(Boolean);
    const given = request.headers.get("x-api-key") || "";
    if (codes.length === 0 || !codes.some((c) => safeEqual(c, given))) {
      return error(401, "authentication_error", "Kode akses tidak valid.");
    }
    if (!env.ANTHROPIC_API_KEY) {
      return error(500, "api_error", "Proxy belum dikonfigurasi.");
    }

    let body;
    try {
      body = await request.json();
    } catch {
      return error(400, "invalid_request_error", "Body harus JSON.");
    }

    const allowed = String(env.ALLOWED_MODELS || "claude-opus-5-5")
      .split(",")
      .map((m) => m.trim());
    if (!allowed.includes(body.model)) {
      return error(400, "invalid_request_error", `Model ${body.model} tidak diizinkan di proxy ini.`);
    }
    const cap = Number(env.MAX_TOKENS || 16000);
    if (typeof body.max_tokens !== "number" || body.max_tokens > cap) {
      body.max_tokens = Math.min(Number(body.max_tokens) || cap, cap);
    }

    // Teruskan header versi/beta dari SDK, ganti kredensial dengan key asli.
    const headers = new Headers({
      "content-type": "application/json",
      "x-api-key": env.ANTHROPIC_API_KEY,
      "anthropic-version": request.headers.get("anthropic-version") || "2023-06-01",
    });
    const beta = request.headers.get("anthropic-beta");
    if (beta) headers.set("anthropic-beta", beta);

    const upstream = await fetch(UPSTREAM + url.pathname + url.search, {
      method: "POST",
      headers,
      body: JSON.stringify(body),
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

function safeEqual(a, b) {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

function json(status, obj) {
  return new Response(JSON.stringify(obj), { status, headers: { "content-type": "application/json" } });
}

function error(status, type, message) {
  return json(status, { type: "error", error: { type, message } });
}
