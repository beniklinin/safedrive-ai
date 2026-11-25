// Scoring for the STT comparison (#27, SPEC section 9). Pure: unit-tested in test/stt-score.test.ts.

export interface Sentence {
  id: string; // "01".."15", "N1".."N3"
  text: string; // what was said ("" for noise-only clips)
  command?: boolean; // the app acts on these words directly ("סבבה", "לא בסדר", ...)
  noise?: string;
}

/** One transcription of one file by one service. */
export interface Transcript {
  file: string; // e.g. "04B.m4a"
  text: string;
  ms: number;
}

export interface Scored {
  file: string;
  id: string;
  condition: string; // "A" | "B" | "noise"
  wer: number; // word error rate vs the reference (0 = perfect); noise clips: words invented
  exact: boolean; // normalized transcript equals the reference
  ms: number;
}

/** Hebrew-friendly normalization: lower-case Latin, drop niqqud and punctuation, collapse spaces. */
export function normalize(s: string): string {
  return s
    .toLowerCase()
    .replace(/[֑-ׇ]/g, "") // niqqud and cantillation
    .replace(/['’`"״׳]/g, "") // quotes and geresh: "I'm" == "Im", "אח״כ" == "אחכ"
    .replace(/[^\p{L}\p{N}\s]/gu, " ")
    .replace(/\s+/g, " ")
    .trim();
}

const words = (s: string): string[] => (normalize(s) ? normalize(s).split(" ") : []);

/** Word-level Levenshtein distance. */
export function editDistance(a: readonly string[], b: readonly string[]): number {
  const prev = Array.from({ length: b.length + 1 }, (_, j) => j);
  for (let i = 1; i <= a.length; i++) {
    let diag = prev[0]!;
    prev[0] = i;
    for (let j = 1; j <= b.length; j++) {
      const up = prev[j]!;
      prev[j] = Math.min(up + 1, prev[j - 1]! + 1, diag + (a[i - 1] === b[j - 1] ? 0 : 1));
      diag = up;
    }
  }
  return prev[b.length]!;
}

/** WER = edits / reference words. A noise clip (empty reference) scores the number of invented words. */
export function wer(reference: string, hypothesis: string): number {
  const ref = words(reference);
  const hyp = words(hypothesis);
  if (ref.length === 0) return hyp.length;
  return editDistance(ref, hyp) / ref.length;
}

/** "04B.m4a" → { id: "04", condition: "B" }; "N2.wav" → { id: "N2", condition: "noise" }; else null. */
export function parseFileName(file: string): { id: string; condition: string } | null {
  const m = /^(?:(\d{2})([AB])|(N\d))\.[a-z0-9]+$/i.exec(file);
  if (!m) return null;
  return m[3] ? { id: m[3].toUpperCase(), condition: "noise" } : { id: m[1]!, condition: m[2]!.toUpperCase() };
}

export function score(sentences: readonly Sentence[], transcripts: readonly Transcript[]): Scored[] {
  const byId = new Map(sentences.map((s) => [s.id, s]));
  return transcripts.flatMap((t) => {
    const parsed = parseFileName(t.file);
    const s = parsed && byId.get(parsed.id);
    if (!parsed || !s) return [];
    return [{
      file: t.file,
      id: parsed.id,
      condition: parsed.condition,
      wer: wer(s.text, t.text),
      exact: normalize(s.text) === normalize(t.text),
      ms: t.ms,
    }];
  });
}

export interface Summary {
  condition: string;
  files: number;
  meanWer: number; // speech clips: mean WER; noise clips: mean invented words
  exact: number; // share of exact transcripts (0..1)
  commandsExact: number | null; // share exact among command sentences (null for noise)
  p50ms: number;
  p90ms: number;
}

const pct = (xs: number[], p: number): number => {
  if (xs.length === 0) return 0;
  const s = [...xs].sort((a, b) => a - b);
  return s[Math.min(s.length - 1, Math.floor(s.length * p))]!;
};

export function summarize(sentences: readonly Sentence[], scored: readonly Scored[]): Summary[] {
  const commands = new Set(sentences.filter((s) => s.command).map((s) => s.id));
  return ["A", "B", "noise"].flatMap((condition) => {
    const rows = scored.filter((r) => r.condition === condition);
    if (rows.length === 0) return [];
    const cmd = rows.filter((r) => commands.has(r.id));
    return [{
      condition,
      files: rows.length,
      meanWer: rows.reduce((a, r) => a + r.wer, 0) / rows.length,
      exact: rows.filter((r) => r.exact).length / rows.length,
      commandsExact: condition === "noise" || cmd.length === 0 ? null : cmd.filter((r) => r.exact).length / cmd.length,
      p50ms: pct(rows.map((r) => r.ms), 0.5),
      p90ms: pct(rows.map((r) => r.ms), 0.9),
    }];
  });
}
