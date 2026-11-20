// OpenAI via the official SDK (Responses API, structured outputs).
import OpenAI from "openai";
import { RefusalError, UpstreamError } from "../ai.ts";
import type { AiProvider, JsonSchema } from "../ai.ts";

// Defaults from developers.openai.com/api/docs/models (2026-11): Luna is the efficient model for
// high-volume tasks (every command goes here), Terra the fast general model for short replies.
// Both are overridable through env without a code change.
export const OPENAI_INTENT_MODEL = "gpt-6-luna";
export const OPENAI_WRITER_MODEL = "gpt-6.1-terra";

/** The part of the SDK client we use: lets tests pass a small fake. */
export type OpenAIClient = Pick<OpenAI, "responses">;

/** Reasoning effort levels we allow (both models support none … max; more than medium is never worth it here). */
export const EFFORTS = ["none", "low", "medium"] as const;
export type Effort = (typeof EFFORTS)[number];
export const DEFAULT_EFFORT: Effort = "low";

export interface OpenAIModels {
  intent?: string;
  writer?: string;
  intentEffort?: Effort;
  writerEffort?: Effort;
}

/** The fields of a Responses API result that we read (kept loose: fakes return plain JSON). */
interface ResponseLike {
  status?: string | null;
  incomplete_details?: { reason?: string | null } | null;
  output?: ReadonlyArray<{ type: string; content?: ReadonlyArray<{ type: string; text?: unknown; refusal?: unknown }> }>;
}

/** Concatenated output_text parts and whether any part is a refusal. */
function read(response: ResponseLike): { text: string; refused: boolean } {
  let text = "";
  let refused = false;
  for (const item of response.output ?? []) {
    if (item.type !== "message") continue;
    for (const part of item.content ?? []) {
      if (part.type === "refusal") refused = true;
      else if (part.type === "output_text" && typeof part.text === "string") text += part.text;
    }
  }
  return { text: text.trim(), refused };
}

/** SDK errors (HTTP status or connection) become UpstreamError; everything else passes through. */
async function upstream<T>(call: () => Promise<T>): Promise<T> {
  try {
    return await call();
  } catch (err) {
    if (err instanceof OpenAI.APIError) throw new UpstreamError(typeof err.status === "number" ? err.status : null);
    throw err;
  }
}

export function createOpenAIProvider(client: OpenAIClient = new OpenAI(), models: OpenAIModels = {}): AiProvider {
  const intentModel = models.intent || OPENAI_INTENT_MODEL;
  const writerModel = models.writer || OPENAI_WRITER_MODEL;
  const intentEffort = models.intentEffort ?? DEFAULT_EFFORT;
  const writerEffort = models.writerEffort ?? DEFAULT_EFFORT;

  return {
    name: "openai",
    models: { intent: intentModel, writer: writerModel },

    async json(system: string, user: string, schema: JsonSchema): Promise<string | null> {
      const response: ResponseLike = await upstream(() =>
        client.responses.create({
          model: intentModel,
          instructions: system,
          input: user,
          max_output_tokens: 2048, // includes reasoning tokens
          reasoning: { effort: intentEffort },
          text: { format: { type: "json_schema", name: "intent", schema, strict: true } },
          // No application-state storage (default would keep responses 30+ days). Abuse-monitoring
          // logs (up to 30 days) still apply unless the account has Zero Data Retention.
          store: false,
        }),
      );
      const { text, refused } = read(response);
      // Refusal, or cut off (max_output_tokens / content_filter): never parse partial JSON.
      if (refused || response.status === "incomplete") return null;
      return text;
    },

    async text(system: string, user: string): Promise<string> {
      const response: ResponseLike = await upstream(() =>
        client.responses.create({
          model: writerModel,
          instructions: system,
          input: user,
          max_output_tokens: 1024,
          reasoning: { effort: writerEffort }, // short replies; keep latency inside the 2.5 s budget
          store: false,
        }),
      );
      const { text, refused } = read(response);
      if (refused || response.incomplete_details?.reason === "content_filter") throw new RefusalError("model declined");
      return text; // a reply cut at max_output_tokens is still usable; empty → caller's error
    },
  };
}
