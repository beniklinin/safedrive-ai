// Security tests (spec section 7): auth, abuse limits, input validation, no leaks, no secrets in the repo.
import { test, before, after } from "node:test";
import assert from "node:assert/strict";
import type http from "node:http";
import { readdirSync, readFileSync, statSync } from "node:fs";
import { join } from "node:path";
import { fileURLToPath } from "node:url";
import { createServer, createRateLimiter } from "../src/server.ts";
import { fakeClient, portOf, textMsg, startMockAnthropic, startProxy, postAi, SECRET, FAKE_API_KEY } from "./helpers.ts";

// ---------------------------------------------------------------- in-process server with a log spy

const logLines: string[] = [];
const spyLog = {
  info: (m: string) => void logLines.push(m),
  warn: (m: string) => void logLines.push(m),
  error: (m: string) => void logLines.push(m),
};
const client = fakeClient({
  messages: () => textMsg('{"intent":"note","contact":null,"text":"x","time":null,"confidence":1}'),
  beta: () => textMsg("ok"),
});

let server: http.Server;
let base: string;
before(async () => {
  server = createServer({ client, secret: SECRET, log: spyLog, rateLimit: createRateLimiter({ limit: 5, windowMs: 60_000 }) });
  await new Promise<void>((r) => server.listen(0, "127.0.0.1", r));
  base = `http://127.0.0.1:${portOf(server)}`;
});
after(() => server.close());

const aiPost = (body: string, headers: Record<string, string>) =>
  fetch(`${base}/ai`, { method: "POST", headers: { "content-type": "application/json", ...headers }, body });

test("missing, empty, wrong and near-miss secrets are all rejected", async () => {
  for (const s of [undefined, "", "wrong", SECRET.slice(0, -1), `${SECRET}x`, SECRET.toUpperCase()]) {
    const headers: Record<string, string> = s === undefined ? {} : { "x-safedrive-secret": s };
    const res = await aiPost('{"task":"intent","input":"x"}', headers);
    assert.equal(res.status, 401, `secret ${JSON.stringify(s)}`);
  }
});

test("server refuses to authorize anyone when its secret is empty", async () => {
  const open = createServer({ client, secret: "", log: spyLog });
  await new Promise<void>((r) => open.listen(0, "127.0.0.1", r));
  const res = await postAi(`http://127.0.0.1:${portOf(open)}`, { task: "intent", input: "x" }, "");
  open.close();
  assert.equal(res.status, 401);
});

test("oversized bodies are cut off (413)", async () => {
  const res = await postAi(base, JSON.stringify({ task: "intent", input: "x".repeat(40_000) }));
  assert.equal(res.status, 413);
});

test("malformed JSON and odd payloads are rejected, never crash", async () => {
  const bodies = ["{", "null", "[]", '"str"', '{"task":"constructor","input":"x"}', '{"task":"toString","input":"x"}', '{"task":"intent","input":123}'];
  for (const [i, body] of bodies.entries()) {
    const res = await aiPost(body, { "x-safedrive-secret": SECRET, "x-forwarded-for": `192.0.2.${i}` });
    assert.equal(res.status, 400, `${body} → ${res.status}`);
  }
  const health = await fetch(`${base}/health`);
  assert.equal(health.status, 200); // still alive
});

test("only POST /ai and GET /health exist", async () => {
  assert.equal((await fetch(`${base}/ai`)).status, 405);
  assert.equal((await fetch(`${base}/admin`)).status, 404);
  assert.equal((await fetch(`${base}/../etc/passwd`)).status, 404);
});

async function burst(forwardedFor: (i: number) => string): Promise<number[]> {
  const statuses: number[] = [];
  for (let i = 0; i < 7; i++) {
    const res = await aiPost('{"task":"intent","input":"x"}', { "x-safedrive-secret": SECRET, "x-forwarded-for": forwardedFor(i) });
    statuses.push(res.status);
  }
  return statuses;
}

test("rate limit returns 429 after the per-client budget", async () => {
  const statuses = await burst(() => "203.0.113.7");
  assert.deepEqual(statuses.slice(0, 5), [200, 200, 200, 200, 200]);
  assert.equal(statuses[6], 429);
});

test("rate limit can't be bypassed by spoofing X-Forwarded-For", async () => {
  // Attacker rotates a fake first hop; the proxy-appended real IP (last entry) stays the same.
  const statuses = await burst((i) => `10.0.0.${i}, 203.0.113.99`);
  assert.equal(statuses[6], 429);
});

test("logs never contain message content or secrets (privacy, spec 7)", async () => {
  logLines.length = 0;
  const privateText = "הסיסמה של הכספת היא 4321";
  await aiPost(
    JSON.stringify({ task: "draft", input: privateText, context: { sender: "בנק", instruction: privateText } }),
    { "x-safedrive-secret": SECRET, "x-forwarded-for": "198.51.100.1" },
  );
  const all = logLines.join("\n");
  assert.ok(all.length > 0);
  assert.doesNotMatch(all, /4321|הסיסמה/);
  assert.ok(!all.includes(SECRET));
});

test("real process: API key never appears in responses or logs", async () => {
  const mock = await startMockAnthropic();
  const proxy = await startProxy(mock.url);
  try {
    const responses: string[] = [];
    for (const input of ["hello", "FORCE_400", "FORCE_REFUSAL"]) {
      responses.push(await (await postAi(proxy.url, { task: "draft", input })).text());
    }
    const everything = responses.join("\n") + proxy.logs();
    assert.ok(!everything.includes(FAKE_API_KEY));
    assert.ok(!everything.includes(SECRET));
  } finally {
    proxy.stop();
    mock.close();
  }
});

// ---------------------------------------------------------------- repository scan

const REPO = fileURLToPath(new URL("../..", import.meta.url));
const SKIP_DIRS = new Set(["node_modules", ".git", "build", ".gradle", ".idea"]);
const SKIP_FILES = new Set([".env", "local.properties"]); // git-ignored, local only

function* walk(dir: string): Generator<string> {
  for (const name of readdirSync(dir)) {
    const p = join(dir, name);
    if (statSync(p).isDirectory()) {
      if (!SKIP_DIRS.has(name)) yield* walk(p);
    } else if (!SKIP_FILES.has(name)) {
      yield p;
    }
  }
}

test("no real API keys committed anywhere in frontend/ or backend/", () => {
  const offenders: string[] = [];
  for (const file of walk(REPO)) {
    if (!/\.(kt|kts|ts|mjs|js|json|md|properties|xml|example|toml|ya?ml)$/.test(file)) continue;
    const text = readFileSync(file, "utf8");
    // Real Anthropic keys are long; the placeholders "sk-ant-..." and the test key are allowed.
    const keys = text.match(/sk-ant-[A-Za-z0-9_-]{20,}/g) ?? [];
    if (keys.some((k) => k !== FAKE_API_KEY)) offenders.push(file);
  }
  assert.deepEqual(offenders, []);
});

test(".gitignore keeps local secrets out of git", () => {
  const ignore = readFileSync(join(REPO, ".gitignore"), "utf8");
  for (const entry of [".env", "local.properties", "node_modules"]) {
    assert.match(ignore, new RegExp(entry.replace(".", "\\.")), entry);
  }
});
