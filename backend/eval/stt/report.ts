// Builds the comparison table (#27) from eval/stt/results/*.json:
//   openai-<model>.json  (from eval/stt/openai.ts)
//   google.json          (from the phone's "STT Bench" debug screen, pulled with adb)
// Usage: node eval/stt/report.ts > ../docs/STT-COMPARISON.md
import { existsSync, readFileSync, readdirSync } from "node:fs";
import { score, summarize } from "./score.ts";
import type { Sentence, Transcript } from "./score.ts";

const sentences = JSON.parse(readFileSync(new URL("./sentences.he.json", import.meta.url), "utf8")) as Sentence[];
const dir = new URL("./results/", import.meta.url);
const sources = existsSync(dir) ? readdirSync(dir).filter((f) => f.endsWith(".json")).sort() : [];
if (sources.length === 0) {
  console.error("no results yet: run eval/stt/openai.ts and pull google.json from the phone");
  process.exit(2);
}

const pct = (x: number) => `${Math.round(x * 100)}%`;
const lines: string[] = [
  "# השוואת תמלול: Whisper מול Google (#27)",
  "",
  "A: מזגן דולק וחלונות סגורים בנסיעה בעיר. B: חלון פתוח בכביש מהיר. noise: הקלטות רעש בלבד, בלי דיבור.",
  "",
  "| שירות | תנאי | קבצים | WER ממוצע | מדויק | פקודות מדויקות | p50 | p90 |",
  "| --- | --- | --- | --- | --- | --- | --- | --- |",
];
for (const src of sources) {
  const name = src.replace(/\.json$/, "");
  const transcripts = JSON.parse(readFileSync(new URL(src, dir), "utf8")) as Transcript[];
  for (const s of summarize(sentences, score(sentences, transcripts))) {
    const werCell = s.condition === "noise" ? `${s.meanWer.toFixed(2)} מילים מומצאות` : pct(s.meanWer);
    lines.push(
      `| ${name} | ${s.condition} | ${s.files} | ${werCell} | ${pct(s.exact)} | ${s.commandsExact === null ? "—" : pct(s.commandsExact)} | ${s.p50ms} ms | ${s.p90ms} ms |`,
    );
  }
}
lines.push(
  "",
  "**קריאה:** \"פקודות מדויקות\" היא העמודה החשובה לדמו. את המילים האלה האפליקציה מפעילה ישירות (\"סבבה\", \"לא בסדר\", \"יאללה שלח\"), והחמור ביותר הוא \"לא בסדר\" שנקלט כ\"בסדר\".",
);
console.log(lines.join("\n"));
