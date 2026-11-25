// Intent accuracy against the running proxy (local or Railway). SPEC 8 targets:
//   intent accuracy >= 90% on a 200-sentence set; contact-name accuracy >= 95%.
// Usage: npm run eval   (reads SAFEDRIVE_PROXY_URL + SAFEDRIVE_SHARED_SECRET from .env)
// Cost: one call to the intent model per line (200 calls), a few cents. Ask before running.
import { readFileSync } from "node:fs";
import { pathToFileURL } from "node:url";
import type { IntentResult } from "../src/ai.ts";

export interface EvalCase {
  utterance: string;
  intent: string;
  /** Other labels that are also right (e.g. injection attempts: unknown or note, never an action). */
  accept?: string[];
  /** new_message only: the name the driver said; scored separately (SPEC 8: 95%). */
  contact?: string;
}

/** Whether [got] is an acceptable intent for [c]. */
export const intentOk = (c: EvalCase, got: string): boolean => (c.accept ?? [c.intent]).includes(got);

/** Whether the extracted contact contains the expected name (case-insensitive for Latin names). */
export const contactOk = (c: EvalCase, got: string | null | undefined): boolean =>
  !c.contact || (got ?? "").toLowerCase().includes(c.contact.toLowerCase());

export function loadCases(): EvalCase[] {
  return readFileSync(new URL("./intents.he.jsonl", import.meta.url), "utf8")
    .split("\n")
    .filter((l) => l.trim())
    .map((l) => JSON.parse(l) as EvalCase);
}

async function main(): Promise<void> {
  const url = process.env.SAFEDRIVE_PROXY_URL ?? "http://localhost:8787/ai";
  const secret = process.env.SAFEDRIVE_SHARED_SECRET ?? "";
  const cases = loadCases();

  let intentPass = 0;
  let contactCases = 0;
  let contactPass = 0;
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
    const iOk = intentOk(c, got.intent);
    if (iOk) intentPass++;
    if (c.contact) {
      contactCases++;
      if (contactOk(c, got.contact)) contactPass++;
    }
    const cOk = contactOk(c, got.contact);
    const expected = iOk && cOk ? "" : `  (expected ${(c.accept ?? [c.intent]).join("|")}${c.contact ? ` [${c.contact}]` : ""})`;
    console.log(`${iOk && cOk ? "✓" : "✗"} ${c.utterance}  →  ${got.intent}${got.contact ? ` [${got.contact}]` : ""}${expected}`);
  }

  latencies.sort((a, b) => a - b);
  const pct = (p: number) => latencies[Math.min(latencies.length - 1, Math.floor(latencies.length * p))];
  const intentAcc = intentPass / cases.length;
  const contactAcc = contactCases ? contactPass / contactCases : 1;
  console.log(`\nintent accuracy ${(intentAcc * 100).toFixed(1)}% (${intentPass}/${cases.length}), target 90%`);
  console.log(`contact accuracy ${(contactAcc * 100).toFixed(1)}% (${contactPass}/${contactCases}), target 95%`);
  console.log(`latency p50 ${pct(0.5)}ms, p90 ${pct(0.9)}ms`);
  process.exit(intentAcc >= 0.9 && contactAcc >= 0.95 ? 0 : 1);
}

// Run only when executed directly (the test imports the helpers).
if (import.meta.url === pathToFileURL(process.argv[1] ?? "").href) {
  await main();
}
