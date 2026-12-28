// Uji proxy tanpa jaringan: upstream Anthropic diganti tiruan. Jalankan: node --test proxy/
import { test, beforeEach } from "node:test";
import * as nodeModule from "node:module";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import worker from "./worker.js";
import { Limits, memoryStore } from "./limits.js";

const env = { ANTHROPIC_API_KEY: "sk-upstream", ACCESS_CODE: "kode-juri, kode-tim", ALLOWED_MODELS: "claude-opus-5-5", MAX_TOKENS: "16000" };
let upstreamCalls;

beforeEach(() => {
  upstreamCalls = [];
  globalThis.fetch = async (url, init) => {
    upstreamCalls.push({ url, headers: init.headers, body: JSON.parse(init.body) });
    return new Response(JSON.stringify({ type: "message", content: [] }), {
      status: 200,
      headers: { "content-type": "application/json", "request-id": "req_1", "anthropic-organization-id": "org-rahasia" },
    });
  };
});

let ip = 0;
function call(body, { code = "kode-juri", header = "bearer", beta, raw, rateEnv, from } = {}) {
  const headers = new Headers({ "content-type": "application/json" });
  if (header === "bearer") headers.set("authorization", `Bearer ${code}`);
  else headers.set("x-api-key", code);
  if (beta) headers.set("anthropic-beta", beta);
  if (from) headers.set("cf-connecting-ip", from);
  // Kode unik per test supaya batas per kode tidak saling memengaruhi, kecuali diminta.
  const e = { ...env, ...(rateEnv || {}) };
  if (!rateEnv) e.ACCESS_CODE = `${env.ACCESS_CODE}, ${code}`;
  return worker.fetch(new Request(`https://proxy.test/v1/messages`, {
    method: "POST", headers, body: raw ?? JSON.stringify(body),
  }), e);
}

const ok = () => ({
  model: "claude-opus-5-5", max_tokens: 4096, system: "s",
  messages: [{ role: "user", content: "halo" }],
  tools: [{ name: "list_projects", description: "d", input_schema: { type: "object", properties: {} } }],
  output_config: { effort: "medium" }, fallbacks: "default",
});
const uniq = () => `kode-${++ip}-${Math.random()}`;

test("permintaan aplikasi diteruskan dengan key asli, kode akses Bearer", async () => {
  const res = await call(ok(), { code: uniq(), beta: "server-side-fallback-2026-07-01" });
  assert.equal(res.status, 200);
  assert.equal(upstreamCalls.length, 1);
  assert.equal(upstreamCalls[0].headers.get("x-api-key"), "sk-upstream");
  assert.equal(upstreamCalls[0].headers.get("authorization"), null);
  assert.equal(upstreamCalls[0].headers.get("anthropic-beta"), "server-side-fallback-2026-07-01");
  assert.equal(res.headers.get("anthropic-organization-id"), null, "header akun tidak bocor");
});

// Dibuat dan dijaga tetap sama oleh AgentRequestTest di aplikasi: cache_control, system berupa daftar, dan tool strict.
const agentRequest = () => JSON.parse(readFileSync(new URL("./agent-request.fixture.json", import.meta.url), "utf8"));

test("permintaan agen yang sebenarnya diteruskan utuh, termasuk cache dan tool strict", async () => {
  const body = agentRequest();
  assert.deepEqual(body.cache_control, { type: "ephemeral" });
  assert.deepEqual(body.system.at(-1).cache_control, { type: "ephemeral" });
  assert.ok(body.tools.some((t) => t.strict === true && t.input_schema.additionalProperties === false));
  const res = await call(body, { code: uniq(), beta: "server-side-fallback-2026-07-01" });
  assert.equal(res.status, 200, await res.clone().text());
  assert.deepEqual(upstreamCalls[0].body, body);
});

test("ditolak 400: cache satu jam, karena lebih mahal", async () => {
  const body = agentRequest();
  body.cache_control.ttl = "1h";
  assert.equal((await call(body, { code: uniq() })).status, 400);
  assert.equal(upstreamCalls.length, 0);
});

test("kode akses lewat x-api-key juga diterima", async () => {
  const res = await call(ok(), { code: uniq(), header: "x-api-key" });
  assert.equal(res.status, 200);
});

test("kode salah ditolak 401 tanpa memanggil upstream", async () => {
  const res = await worker.fetch(new Request("https://proxy.test/v1/messages", {
    method: "POST", headers: { authorization: "Bearer salah" }, body: JSON.stringify(ok()),
  }), env);
  assert.equal(res.status, 401);
  assert.equal(upstreamCalls.length, 0);
});

for (const [name, mutate] of [
  ["speed fast", (b) => { b.speed = "fast"; }],
  ["mcp_servers", (b) => { b.mcp_servers = [{ url: "https://x" }]; }],
  ["tool bawaan server", (b) => { b.tools.push({ type: "web_search_20260318", name: "web_search" }); }],
  ["model lain", (b) => { b.model = "claude-fable-5-2"; }],
  ["effort max", (b) => { b.output_config = { effort: "max" }; }],
  ["output_config format", (b) => { b.output_config = { effort: "low", format: { type: "json_schema" } }; }],
  ["tool_choice any", (b) => { b.tool_choice = { type: "any" }; }],
  ["fallbacks array", (b) => { b.fallbacks = [{ model: "claude-fable-5-2" }]; }],
  ["tanpa messages", (b) => { delete b.messages; }],
]) {
  test(`ditolak 400: ${name}`, async () => {
    const body = ok();
    mutate(body);
    const res = await call(body, { code: uniq() });
    assert.equal(res.status, 400, await res.clone().text());
    assert.equal(upstreamCalls.length, 0);
  });
}

test("header beta lain ditolak 400", async () => {
  const res = await call(ok(), { code: uniq(), beta: "server-side-fallback-2026-07-01,mcp-client-2025-11-20" });
  assert.equal(res.status, 400);
  assert.equal(upstreamCalls.length, 0);
});

test("max_tokens dibatasi", async () => {
  const body = ok();
  body.max_tokens = 999999;
  const res = await call(body, { code: uniq() });
  assert.equal(res.status, 200);
  assert.equal(upstreamCalls[0].body.max_tokens, 16000);
});

test("body terlalu besar ditolak 413", async () => {
  const body = ok();
  body.messages[0].content = "x".repeat(210_000);
  const res = await call(body, { code: uniq() });
  assert.equal(res.status, 413);
  assert.equal(upstreamCalls.length, 0);
});

test("permintaan ke-21 dalam semenit ditolak 429 (cadangan tanpa binding)", async () => {
  const code = uniq();
  const rateEnv = { ACCESS_CODE: code };
  for (let i = 0; i < 20; i++) assert.equal((await call(ok(), { code, rateEnv })).status, 200);
  assert.equal((await call(ok(), { code, rateEnv })).status, 429);
});

test("binding Rate Limiting dipakai bila ada", async () => {
  const keys = [];
  const rateEnv = { ACCESS_CODE: "kode-rl", RATE_LIMITER: { limit: async ({ key }) => { keys.push(key); return { success: false }; } } };
  const res = await call(ok(), { code: "kode-rl", rateEnv });
  assert.equal(res.status, 429);
  assert.equal(keys.length, 1);
  assert.match(keys[0], /^[0-9a-f]{64}$/, "kunci rate limit berupa hash, bukan kode mentah");
});

// ---- batas kode salah (N-23) dan batas harian (N-24) -------------------------------------------

const MINUTE = 60_000;
/** Durable Object tiruan: satu Limits per nama, dengan jam yang bisa diputar. Nama yang dipakai dicatat. */
function usage(start = "2027-01-04T05:00:00Z") {
  const objects = new Map();
  const clock = { now: Date.parse(start) };
  return {
    clock,
    names: () => [...objects.keys()],
    getByName(name) {
      if (!objects.has(name)) objects.set(name, new Limits(memoryStore(), () => clock.now));
      const limits = objects.get(name);
      return {
        wrongCode: async () => limits.wrongCode(),
        blockedFor: async () => limits.blockedFor(),
        takeDaily: async (max) => limits.takeDaily(max),
      };
    },
  };
}

for (const withBinding of [true, false]) {
  test(`kode salah berulang dari satu IP dikunci ${withBinding ? "lewat Durable Object" : "tanpa binding"}`, async () => {
    const from = `203.0.113.${withBinding ? 1 : 2}`;
    const rateEnv = { ACCESS_CODE: "kode-benar", ...(withBinding ? { USAGE: usage() } : {}) };
    for (let i = 0; i < 10; i++) assert.equal((await call(ok(), { code: `tebakan-${i}`, from, rateEnv })).status, 401);
    const locked = await call(ok(), { code: "tebakan-10", from, rateEnv });
    assert.equal(locked.status, 429);
    assert.equal(locked.headers.get("retry-after"), "600");
    assert.equal(locked.headers.get("x-should-retry"), "false", "SDK tidak mencoba ulang sendiri");
    assert.equal((await call(ok(), { code: "kode-benar", from, rateEnv })).status, 429,
      "kode yang benar pun ditolak, supaya tebakan yang tepat tidak ketahuan");
    assert.equal(upstreamCalls.length, 0);
    assert.equal((await call(ok(), { code: "kode-benar", from: "203.0.113.99", rateEnv })).status, 200, "IP lain tidak terganggu");
  });
}

test("kunci kode salah terbuka setelah 10 menit", async () => {
  const USAGE = usage();
  const rateEnv = { ACCESS_CODE: "kode-benar", USAGE };
  const from = "203.0.113.3";
  for (let i = 0; i < 11; i++) await call(ok(), { code: "salah", from, rateEnv });
  USAGE.clock.now += 9 * MINUTE;
  assert.equal((await call(ok(), { code: "kode-benar", from, rateEnv })).status, 429);
  USAGE.clock.now += MINUTE;
  assert.equal((await call(ok(), { code: "kode-benar", from, rateEnv })).status, 200);
});

test("berganti alamat di jaringan IPv6 yang sama tetap dihitung", async () => {
  const rateEnv = { ACCESS_CODE: "kode-benar", USAGE: usage() };
  for (let i = 0; i < 10; i++) await call(ok(), { code: "salah", from: `2001:db8:1:2::${i + 1}`, rateEnv });
  assert.equal((await call(ok(), { code: "salah", from: "2001:db8:1:2:aaaa:bbbb:cccc:dddd", rateEnv })).status, 429);
  assert.equal((await call(ok(), { code: "salah", from: "2001:db8:1:3::1", rateEnv })).status, 401, "jaringan lain");
});

test("IP dan kode akses tidak pernah disimpan atau dicatat apa adanya", async () => {
  const written = [];
  const original = { log: console.log, warn: console.warn, error: console.error };
  for (const k of Object.keys(original)) console[k] = (...a) => written.push(a.join(" "));
  const USAGE = usage();
  try {
    await call(ok(), { code: "salah", from: "203.0.113.4", rateEnv: { ACCESS_CODE: "kode-benar", USAGE } });
    await call(ok(), { code: "kode-benar", from: "203.0.113.4", rateEnv: { ACCESS_CODE: "kode-benar", USAGE } });
  } finally {
    Object.assign(console, original);
  }
  assert.deepEqual(written, []);
  assert.equal(USAGE.names().length, 2);
  for (const name of USAGE.names()) assert.match(name, /^(ip|kode):[0-9a-f]{64}$/);
});

test("batas harian per kode akses, lalu terbuka lagi saat hari berganti di WIB", async () => {
  const USAGE = usage("2027-01-04T16:58:00Z"); // 23.58 WIB
  const rateEnv = { ACCESS_CODE: "kode-a,kode-b", USAGE, DAILY_LIMIT: "3", RATE_LIMITER: { limit: async () => ({ success: true }) } };
  for (let i = 0; i < 3; i++) assert.equal((await call(ok(), { code: "kode-a", rateEnv })).status, 200);
  const full = await call(ok(), { code: "kode-a", rateEnv });
  assert.equal(full.status, 429);
  assert.equal(full.headers.get("retry-after"), "120", "sampai tengah malam WIB");
  assert.equal(full.headers.get("x-should-retry"), "false");
  assert.match((await full.json()).error.message, /Batas harian/);
  assert.equal(upstreamCalls.length, 3);
  assert.equal((await call(ok(), { code: "kode-b", rateEnv })).status, 200, "kode lain punya jatah sendiri");

  USAGE.clock.now += 2 * MINUTE; // 00.00 WIB, masih tanggal yang sama di UTC
  assert.equal((await call(ok(), { code: "kode-a", rateEnv })).status, 200);
});

test("permintaan yang ditolak tidak mengurangi jatah harian", async () => {
  const rateEnv = { ACCESS_CODE: "kode-a", USAGE: usage(), DAILY_LIMIT: "1" };
  assert.equal((await call({ ...ok(), speed: "fast" }, { code: "kode-a", rateEnv })).status, 400);
  assert.equal((await call(ok(), { code: "kode-a", rateEnv })).status, 200);
  assert.equal((await call(ok(), { code: "kode-a", rateEnv })).status, 429);
});

test("bila penghitung tidak bisa dibaca, permintaan tidak diteruskan", async () => {
  const USAGE = { getByName: () => ({ blockedFor: async () => { throw new Error("kuota habis"); } }) };
  const res = await call(ok(), { code: "kode-a", rateEnv: { ACCESS_CODE: "kode-a", USAGE } });
  assert.equal(res.status, 503);
  assert.equal(upstreamCalls.length, 0);
});

test("Durable Object menyimpan hitungan dan menghapus data IP setelah kuncinya selesai", {
  skip: typeof nodeModule.registerHooks !== "function" && "butuh Node 22.15 atau lebih baru",
}, async () => {
  // Modul bawaan Cloudflare hanya ada di Workers, jadi diganti kelas dasar yang sama bentuknya.
  const base = "data:text/javascript,export class DurableObject { constructor(ctx, env) { this.ctx = ctx; this.env = env; } }";
  nodeModule.registerHooks({
    resolve: (name, context, next) => (name === "cloudflare:workers" ? { url: base, shortCircuit: true } : next(name, context)),
  });
  const main = await import("./index.js");
  assert.equal(main.default, worker);

  const kv = new Map();
  let alarm = null;
  const ctx = { storage: {
    kv: { get: (k) => kv.get(k), put: (k, v) => { kv.set(k, v); } },
    setAlarm: async (at) => { alarm = at; },
    deleteAll: async () => kv.clear(),
  } };
  const before = Date.now();
  for (let i = 0; i < 10; i++) assert.equal(await new main.Usage(ctx, {}).wrongCode(), 0, "hitungan bertahan walau objeknya dimuat ulang");
  assert.ok(await new main.Usage(ctx, {}).wrongCode() > 0);
  assert.ok(await new main.Usage(ctx, {}).blockedFor() > 0);
  assert.ok(alarm >= before + 10 * MINUTE && alarm <= Date.now() + 10 * MINUTE);
  await new main.Usage(ctx, {}).alarm();
  assert.equal(kv.size, 0);
  assert.equal(await new main.Usage(ctx, {}).blockedFor(), 0);
  assert.equal(await new main.Usage(ctx, {}).takeDaily(1), 0);
  assert.ok(await new main.Usage(ctx, {}).takeDaily(1) > 0);
});

test("endpoint lain 404", async () => {
  const res = await worker.fetch(new Request("https://proxy.test/v1/models", { method: "GET" }), env);
  assert.equal(res.status, 404);
});
