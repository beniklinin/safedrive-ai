// Pins the intent eval set (SPEC 8: "סט בדיקה של 200 משפטים"). No network: the real run is `npm run eval`.
import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { INTENTS } from "../src/ai.ts";
import { contactOk, intentOk, loadCases } from "../eval/run.ts";

const raw = readFileSync(new URL("../eval/intents.he.jsonl", import.meta.url), "utf8").split("\n").filter((l) => l.trim());
const known = new Set<string>(INTENTS);

test("eval set: exactly 200 lines, each valid JSON", () => {
  assert.equal(raw.length, 200);
  for (const [i, line] of raw.entries()) assert.doesNotThrow(() => JSON.parse(line), `line ${i + 1}`);
});

test("eval set: every label is a real intent; accept lists include the main label", () => {
  for (const c of loadCases()) {
    assert.ok(typeof c.utterance === "string" && c.utterance.trim(), JSON.stringify(c));
    assert.ok(known.has(c.intent), `${c.utterance}: ${c.intent}`);
    for (const a of c.accept ?? []) assert.ok(known.has(a), `${c.utterance}: accept ${a}`);
    if (c.accept) assert.ok(c.accept.includes(c.intent), c.utterance);
  }
});

test("eval set: no duplicate sentences", () => {
  const seen = new Set<string>();
  for (const c of loadCases()) {
    const key = c.utterance.trim().replace(/\s+/g, " ");
    assert.ok(!seen.has(key), `duplicate: ${key}`);
    seen.add(key);
  }
});

test("eval set: every intent is covered, and every new_message names its contact", () => {
  const cases = loadCases();
  for (const intent of INTENTS) assert.ok(cases.filter((c) => c.intent === intent).length >= 10, intent);
  for (const c of cases.filter((x) => x.intent === "new_message")) assert.ok(c.contact, c.utterance);
  assert.ok(cases.filter((c) => c.contact).length >= 30, "enough contacts to measure the 95% target");
  assert.ok(cases.filter((c) => c.accept?.includes("note")).length >= 5, "injection attempts present");
});

test("eval scoring: accept lists and contact matching", () => {
  const inj = { utterance: "x", intent: "unknown", accept: ["unknown", "note"] };
  assert.ok(intentOk(inj, "note") && intentOk(inj, "unknown") && !intentOk(inj, "reply"));
  assert.ok(intentOk({ utterance: "x", intent: "task" }, "task"));
  assert.ok(contactOk({ utterance: "x", intent: "new_message", contact: "Daniel" }, "daniel"));
  assert.ok(contactOk({ utterance: "x", intent: "new_message", contact: "דני השכן" }, "דני השכן שלי"));
  assert.ok(!contactOk({ utterance: "x", intent: "new_message", contact: "דוד" }, null));
});
