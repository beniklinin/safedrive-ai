// Claude via the official Anthropic SDK.
import Anthropic from "@anthropic-ai/sdk";
import { RefusalError, UpstreamError } from "../ai.ts";
import type { AiProvider, JsonSchema } from "../ai.ts";

export const ANTHROPIC_INTENT_MODEL = "claude-haiku-5-5"; // fast + cheap: every command goes here
export const ANTHROPIC_WRITER_MODEL = "claude-sonnet-5-5"; // reply drafting and summaries

/** The parts of the SDK client we use: lets tests pass a small fake. */
export type AnthropicClient = Pick<Anthropic, "messages" | "beta">;

function textOf(message: { content: ReadonlyArray<{ type: string }> }): string {
  return message.content
    .map((b) => (b.type === "text" && "text" in b && typeof b.text === "string" ? b.text : ""))
    .join("")
    .trim();
}

/** SDK errors (HTTP status or connection) become UpstreamError; everything else passes through. */
async function upstream<T>(call: () => Promise<T>): Promise<T> {
  try {
    return await call();
  } catch (err) {
    if (err instanceof Anthropic.APIError) throw new UpstreamError(typeof err.status === "number" ? err.status : null);
    throw err;
  }
}

export function createAnthropicProvider(client: AnthropicClient = new Anthropic()): AiProvider {
  return {
    name: "anthropic",
    models: { intent: ANTHROPIC_INTENT_MODEL, writer: ANTHROPIC_WRITER_MODEL },

    async json(system: string, user: string, schema: JsonSchema): Promise<string | null> {
      const message = await upstream(() =>
        client.messages.create({
          model: ANTHROPIC_INTENT_MODEL,
          max_tokens: 2048,
          output_config: { effort: "low", format: { type: "json_schema", schema } },
          system,
          messages: [{ role: "user", content: user }],
        }),
      );
      // Haiku has no server-side refusal fallback. A max_tokens stop means cut-off JSON.
      if (message.stop_reason === "refusal" || message.stop_reason === "max_tokens") return null;
      return textOf(message);
    },

    async text(system: string, user: string): Promise<string> {
      const message = await upstream(() =>
        client.beta.messages.create({
          model: ANTHROPIC_WRITER_MODEL,
          max_tokens: 1024,
          betas: ["server-side-fallback-2026-07-01"],
          fallbacks: "default", // a safety refusal is retried server-side on a fallback model
          output_config: { effort: "low" }, // short replies; keep latency inside the 2.5 s budget
          system,
          messages: [{ role: "user", content: user }],
        }),
      );
      if (message.stop_reason === "refusal") throw new RefusalError("model declined");
      return textOf(message);
    },
  };
}
