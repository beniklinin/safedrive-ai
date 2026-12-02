// STT comparison scoring (#27): pure functions, no network.
import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { editDistance, normalize, parseFileName, score, summarize, wer } from "../eval/stt/score.ts";
import type { Sentence } from "../eval/stt/score.ts";

const sentences = JSON.parse(readFileSync(new URL("../eval/stt/sentences.he.json", import.meta.url), "utf8")) as Sentence[];

test("normalize: punctuation, niqqud, quotes, Latin case, spaces", () => {
  assert.equal(normalize("  רגע,   חכה!  "), "רגע חכה");
  assert.equal(normalize("שָׁלוֹם"), "שלום");
  assert.equal(normalize("אח״כ"), "אחכ");
  assert.equal(normalize("OK send to Ofek that I'm late."), "ok send to ofek that im late");
});

test("editDistance and WER on words", () => {
  assert.equal(editDistance(["a", "b", "c"], ["a", "x", "c"]), 1);
  assert.equal(editDistance([], ["a"]), 1);
  assert.equal(wer("תשלח את הטיוטה", "תשלח את הטיוטה."), 0);
  assert.equal(wer("לא בסדר", "בסדר"), 0.5); // the dangerous miss: one dropped word
  assert.equal(wer("יאללה שלח", "יאללה שלח לו"), 0.5);
});

test("noise clips score the words the recognizer invented", () => {
  assert.equal(wer("", ""), 0);
  assert.equal(wer("", "שלח"), 1);
});

test("file names map to sentence ids and conditions", () => {
  assert.deepEqual(parseFileName("04B.m4a"), { id: "04", condition: "B" });
  assert.deepEqual(parseFileName("15a.wav"), { id: "15", condition: "A" });
  assert.deepEqual(parseFileName("n2.m4a"), { id: "N2", condition: "noise" });
  assert.equal(parseFileName("recording 1.m4a"), null);
});

test("the sentence list matches issue #27: 15 sentences + 3 noise clips", () => {
  assert.equal(sentences.filter((s) => s.text).length, 15);
  assert.deepEqual(sentences.filter((s) => !s.text).map((s) => s.id), ["N1", "N2", "N3"]);
  assert.deepEqual(sentences.filter((s) => s.command).map((s) => s.id), ["01", "02", "03", "04", "05", "12", "13"]);
});

test("score + summarize per condition, with command exactness", () => {
  const rows = score(sentences, [
    { file: "02A.m4a", text: "סבבה", ms: 600 },
    { file: "04A.m4a", text: "בסדר", ms: 700 }, // dangerous: refusal heard as approval
    { file: "06A.m4a", text: "תגיד לה שאני מגיע בעוד רבע שעה", ms: 900 },
    { file: "N1.m4a", text: "", ms: 400 },
    { file: "N2.m4a", text: "שלום", ms: 500 },
    { file: "junk.m4a", text: "x", ms: 1 }, // ignored
  ]);
  assert.equal(rows.length, 5);
  const [a, noise] = summarize(sentences, rows);
  assert.equal(a!.condition, "A");
  assert.equal(a!.files, 3);
  assert.equal(a!.commandsExact, 0.5); // "סבבה" right, "לא בסדר" wrong
  assert.ok(Math.abs(a!.meanWer - (0 + 0.5 + 0) / 3) < 1e-9);
  assert.equal(noise!.condition, "noise");
  assert.equal(noise!.meanWer, 0.5); // one invented word over two clips
  assert.equal(noise!.commandsExact, null);
});
