// Uji proxy tanpa jaringan: upstream Anthropic diganti tiruan. Jalankan: node --test proxy/
import { test, beforeEach } from "node:test";
import assert from "node:assert/strict";
import worker from "./worker.js";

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
function call(body, { code = "kode-juri", header = "bearer", beta, raw, rateEnv } = {}) {
  const headers = new Headers({ "content-type": "application/json" });
  if (header === "bearer") headers.set("authorization", `Bearer ${code}`);
  else headers.set("x-api-key", code);
  if (beta) headers.set("anthropic-beta", beta);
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

test("endpoint lain 404", async () => {
  const res = await worker.fetch(new Request("https://proxy.test/v1/models", { method: "GET" }), env);
  assert.equal(res.status, 404);
});
