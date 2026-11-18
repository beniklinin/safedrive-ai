// Intent accuracy against the running proxy (local or Railway). Spec target: >= 90%.
// Usage: npm run eval   (reads SAFEDRIVE_PROXY_URL + SAFEDRIVE_SHARED_SECRET from .env)
// Cost: one call to the intent model per line (~30 calls), well under a cent.
import { readFileSync } from "node:fs";
import type { IntentResult } from "../src/ai.ts";

interface EvalCase {
  utterance: string;
  intent: string;
  contact?: string;
}

const url = process.env.SAFEDRIVE_PROXY_URL ?? "http://localhost:8787/ai";
const secret = process.env.SAFEDRIVE_SHARED_SECRET ?? "";
const cases: EvalCase[] = readFileSync(new URL("./intents.he.jsonl", import.meta.url), "utf8")
  .split("\n")
  .filter((l) => l.trim())
  .map((l) => JSON.parse(l) as EvalCase);

let pass = 0;
const latencies: number[] = [];
for (const c of cases) {
  const started = Date.now();
  const res = await fetch(url, {
    method: "POST",
    headers: { "content-type": "application/json", "x-safedrive-secret": secret },
    body: JSON.stringify({ task: "intent", input: c.utterance, context: { mode: "command" } }),
  });
  latencies.push(Date.now() - started);
  const got: Pick<IntentResult, "contact"> & { intent: string } = res.ok
    ? ((await res.json()) as IntentResult)
    : { intent: `HTTP ${res.status}`, contact: null };
  const intentOk = got.intent === c.intent;
  const contactOk = !c.contact || (got.contact ?? "").includes(c.contact);
  const ok = intentOk && contactOk;
  if (ok) pass++;
  const expected = ok ? "" : `  (expected ${c.intent}${c.contact ? ` [${c.contact}]` : ""})`;
  console.log(`${ok ? "✓" : "✗"} ${c.utterance}  →  ${got.intent}${got.contact ? ` [${got.contact}]` : ""}${expected}`);
}

latencies.sort((a, b) => a - b);
const pct = (p: number) => latencies[Math.min(latencies.length - 1, Math.floor(latencies.length * p))];
const acc = pass / cases.length;
console.log(`\naccuracy ${(acc * 100).toFixed(1)}% (${pass}/${cases.length})`);
console.log(`latency p50 ${pct(0.5)}ms, p90 ${pct(0.9)}ms`);
process.exit(acc >= 0.9 ? 0 : 1);
