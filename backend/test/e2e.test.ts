// End-to-end: the real proxy process + the real Anthropic SDK, against a local mock of the Anthropic API.
// It makes the same HTTP calls the Android app makes (see frontend ProxyAiClient).
// The OpenAI path has the same suite in openai.test.ts.
// Set E2E_LIVE=1 (with OPENAI_API_KEY or ANTHROPIC_API_KEY) to also run real calls (costs money).
import { test, before, after } from "node:test";
import assert from "node:assert/strict";
import { anthropicEnv, startMockAnthropic, startProxy, postAi, json, FAKE_API_KEY } from "./helpers.ts";
import type { MockAnthropic, RunningProxy } from "./helpers.ts";

let mock: MockAnthropic;
let proxy: RunningProxy;

before(async () => {
  mock = await startMockAnthropic();
  proxy = await startProxy(anthropicEnv(mock.url));
});

after(() => {
  proxy?.stop();
  mock?.close();
});

const lastUpstream = () => {
  const r = mock.requests.at(-1);
  assert.ok(r, "no upstream request recorded");
  return r;
};

test("health endpoint (Railway healthcheck)", async () => {
  const res = await fetch(`${proxy.url}/health`);
  assert.deepEqual(await json(res), { ok: true });
});

test("app → proxy → Anthropic: intent", async () => {
  const res = await postAi(proxy.url, {
    task: "intent",
    input: "תענה לה שבעוד חצי שעה",
    context: { mode: "command", now: "2026-11-13T17:00" },
  });
  assert.equal(res.status, 200);
  const body = await json(res);
  assert.equal(body.intent, "reply");
  assert.equal(typeof body.ms, "number");

  const upstream = lastUpstream();
  assert.equal(upstream.url, "/v1/messages");
  // Key is added by the server, never by the app. SDK 1.x sends it as a Bearer token.
  const auth = upstream.headers["x-api-key"] ?? String(upstream.headers.authorization).replace(/^Bearer /, "");
  assert.equal(auth, FAKE_API_KEY);
  assert.equal(upstream.body.model, "claude-haiku-5-5");
  assert.match(JSON.stringify(upstream.body.messages), /2026-11-13T17:00/);
});

test("app → proxy → Anthropic: draft (beta fallback header)", async () => {
  const res = await postAi(proxy.url, {
    task: "draft",
    input: "מתי אתה מגיע?",
    context: { sender: "אמא", app: "whatsapp", isGroup: false, instruction: "תגיד לה שבעוד חצי שעה", driverGender: "male" },
  });
  assert.equal(res.status, 200);
  assert.equal((await json(res)).text, "אני מגיע בעוד חצי שעה");

  const upstream = lastUpstream();
  assert.match(upstream.url, /^\/v1\/messages/);
  assert.match(String(upstream.headers["anthropic-beta"]), /server-side-fallback-2026-07-01/);
  assert.equal(upstream.body.model, "claude-sonnet-5-5");
});

test("app → proxy → Anthropic: summarize", async () => {
  const res = await postAi(proxy.url, { task: "summarize", input: "הודעה ארוכה ".repeat(30), context: { sender: "יוסי" } });
  assert.equal(res.status, 200);
  assert.ok(((await json(res)).text ?? "").length > 0);
});

test("upstream 400 becomes 502 without leaking details", async () => {
  const res = await postAi(proxy.url, { task: "intent", input: "FORCE_400" });
  assert.equal(res.status, 502);
  const text = await res.text();
  assert.doesNotMatch(text, /sk-ant|invalid_request_error/);
});

test("intent refusal degrades to unknown (app will ask again)", async () => {
  const res = await postAi(proxy.url, { task: "intent", input: "FORCE_REFUSAL" });
  assert.equal(res.status, 200);
  assert.equal((await json(res)).intent, "unknown");
});

test("live smoke test (real provider from .env)", { skip: process.env.E2E_LIVE !== "1" && "set E2E_LIVE=1 to run" }, async () => {
  // Same selection as the server: AI_PROVIDER, else Anthropic if its key is set, else OpenAI.
  const live = await startProxy({
    AI_PROVIDER: process.env.AI_PROVIDER,
    ANTHROPIC_API_KEY: process.env.ANTHROPIC_API_KEY,
    OPENAI_API_KEY: process.env.OPENAI_API_KEY,
  });
  try {
    const intent = await json(await postAi(live.url, { task: "intent", input: "תזכיר לי מחר בשמונה להתקשר לחשמלאי" }));
    assert.equal(intent.intent, "reminder");
    assert.match(intent.time ?? "", /T08:00/);
    const draft = await json(await postAi(live.url, {
      task: "draft", input: "מתי אתה מגיע?", context: { sender: "אמא", instruction: "תגיד לה שבעוד חצי שעה" },
    }));
    assert.ok(draft.text && draft.text.length < 120);
  } finally {
    live.stop();
  }
});
