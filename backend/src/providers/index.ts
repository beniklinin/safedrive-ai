// Picks the AI provider from the environment (Railway variables or .env).
//   AI_PROVIDER=openai|anthropic   explicit choice (its key must be set)
//   otherwise                      whichever key is set; with both, Anthropic
import type { AiProvider } from "../ai.ts";
import { createAnthropicProvider } from "./anthropic.ts";
import { createOpenAIProvider, EFFORTS } from "./openai.ts";
import type { Effort } from "./openai.ts";

export class ConfigError extends Error {
  override readonly name = "ConfigError";
}

type Env = Record<string, string | undefined>;

export type ProviderName = AiProvider["name"];

/** Which provider the environment selects. Throws ConfigError with a fix-it message. Never echoes values. */
export function chooseProvider(env: Env): ProviderName {
  const has = (k: string) => Boolean(env[k]?.trim());
  const explicit = env.AI_PROVIDER?.trim().toLowerCase();

  if (explicit) {
    if (explicit !== "openai" && explicit !== "anthropic") {
      throw new ConfigError("AI_PROVIDER must be 'openai' or 'anthropic'");
    }
    const key = explicit === "openai" ? "OPENAI_API_KEY" : "ANTHROPIC_API_KEY";
    if (!has(key)) throw new ConfigError(`AI_PROVIDER=${explicit} but ${key} is not set`);
    return explicit;
  }
  if (has("ANTHROPIC_API_KEY")) return "anthropic";
  if (has("OPENAI_API_KEY")) return "openai";
  throw new ConfigError("No AI key: set OPENAI_API_KEY or ANTHROPIC_API_KEY");
}

/** OPENAI_INTENT_EFFORT / OPENAI_WRITER_EFFORT: none | low | medium (unset = the default). */
export function effortFromEnv(env: Env, key: string): Effort | undefined {
  const v = env[key]?.trim().toLowerCase();
  if (!v) return undefined;
  if (!(EFFORTS as readonly string[]).includes(v)) throw new ConfigError(`${key} must be one of: ${EFFORTS.join(", ")}`);
  return v as Effort;
}

/** Builds the selected provider with the real SDK client (keys and base URLs come from env). */
export function providerFromEnv(env: Env = process.env): AiProvider {
  return chooseProvider(env) === "openai"
    ? createOpenAIProvider(undefined, {
        intent: env.OPENAI_INTENT_MODEL?.trim(),
        writer: env.OPENAI_WRITER_MODEL?.trim(),
        intentEffort: effortFromEnv(env, "OPENAI_INTENT_EFFORT"),
        writerEffort: effortFromEnv(env, "OPENAI_WRITER_EFFORT"),
      })
    : createAnthropicProvider();
}
