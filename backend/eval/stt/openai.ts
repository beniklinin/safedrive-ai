// Transcribes the car recordings (#27) with OpenAI and writes one results file per model.
// Usage (key from Railway, never printed):
//   railway run --service safedrive-ai -- node eval/stt/openai.ts <recordings-dir> [model ...]
// Default models: gpt-transcribe (OpenAI's current recommendation) and whisper-1 (the SPEC's "Whisper").
// Cost: a few cents for ~33 short files per model. Recordings and results stay out of git.
import OpenAI from "openai";
import { createReadStream, mkdirSync, readdirSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import { parseFileName } from "./score.ts";
import type { Transcript } from "./score.ts";

const [dir, ...models] = process.argv.slice(2);
if (!dir) {
  console.error("usage: node eval/stt/openai.ts <recordings-dir> [model ...]");
  process.exit(2);
}
const chosen = models.length ? models : ["gpt-transcribe", "whisper-1"];
const files = readdirSync(dir).filter((f) => parseFileName(f) !== null).sort();
if (files.length === 0) {
  console.error(`no recordings named like 01A.m4a / N1.m4a in ${dir}`);
  process.exit(2);
}

const client = new OpenAI(); // OPENAI_API_KEY from the environment
const out = new URL("./results/", import.meta.url);
mkdirSync(out, { recursive: true });

for (const model of chosen) {
  const results: Transcript[] = [];
  for (const file of files) {
    const started = Date.now();
    // gpt-transcribe takes `languages`; older models take a single `language`.
    const res = await client.audio.transcriptions.create(
      model === "gpt-transcribe"
        ? { model, file: createReadStream(join(dir, file)), languages: ["he"] }
        : { model, file: createReadStream(join(dir, file)), language: "he" },
    );
    results.push({ file, text: res.text, ms: Date.now() - started });
    console.log(`${model} ${file} ${Date.now() - started}ms`); // no transcript text in the log
  }
  writeFileSync(new URL(`openai-${model}.json`, out), JSON.stringify(results, null, 2));
}
console.log(`wrote ${chosen.length} result file(s) to eval/stt/results/`);
