// Shared test helpers: a local mock of the Anthropic Messages API, a fake SDK client, and a way
// to run the real proxy process.
import http from "node:http";
import type { AddressInfo } from "node:net";
import { spawn } from "node:child_process";
import { fileURLToPath } from "node:url";
import type { IntentResult, ModelClient, TextResult } from "../src/ai.ts";

/** Any body POST /ai can return: a task result, timing, or an error code. */
export type AiResponse = Partial<IntentResult & TextResult> & { ms?: number; error?: string; ok?: boolean };

/** fetch's json() is `unknown` in Node's types; read it as the proxy's response shape. */
export const json = async <T = AiResponse>(res: Response): Promise<T> => (await res.json()) as T;

export const FAKE_API_KEY = "sk-ant-test-FAKE-KEY-0000";
export const SECRET = "e2e-shared-secret-1234567890";

export interface RecordedRequest {
  url: string;
  headers: http.IncomingHttpHeaders;
  body: { model?: string; messages?: Array<{ role: string; content: string }>; [k: string]: unknown };
}

export interface FakeMessage {
  content: Array<{ type: "text"; text: string }>;
  stop_reason: string;
}

export const textMsg = (text: string, stop_reason = "end_turn"): FakeMessage => ({
  content: text ? [{ type: "text", text }] : [],
  stop_reason,
});

/**
 * A fake of the two SDK methods the proxy uses. `create` receives the request params.
 * Typed loosely on purpose: tests check what the proxy sends, not the SDK's full surface.
 */
export function fakeClient(handlers: {
  messages?: (params: any) => Promise<FakeMessage> | FakeMessage;
  beta?: (params: any) => Promise<FakeMessage> | FakeMessage;
}): ModelClient {
  return {
    messages: { create: async (p: unknown) => handlers.messages?.(p) ?? textMsg("{}") },
    beta: { messages: { create: async (p: unknown) => handlers.beta?.(p) ?? textMsg("ok") } },
  } as unknown as ModelClient;
}

export const portOf = (server: http.Server): number => (server.address() as AddressInfo).port;

const apiMessage = (model: unknown, text: string | null, stop_reason = "end_turn") => ({
  id: "msg_test",
  type: "message",
  role: "assistant",
  model,
  content: text === null ? [] : [{ type: "text", text }],
  stop_reason,
  stop_sequence: null,
  usage: { input_tokens: 10, output_tokens: 5 },
});

export interface MockAnthropic {
  url: string;
  requests: RecordedRequest[];
  close: () => void;
}

/**
 * Mock Anthropic API. Records every request; replies by model:
 *   haiku → intent JSON, sonnet → a Hebrew reply. Content containing "FORCE_400" → HTTP 400,
 *   "FORCE_REFUSAL" → stop_reason refusal.
 */
export async function startMockAnthropic(): Promise<MockAnthropic> {
  const requests: RecordedRequest[] = [];
  const server = http.createServer((req, res) => {
    const chunks: Buffer[] = [];
    req.on("data", (c: Buffer) => chunks.push(c));
    req.on("end", () => reply(req, res, chunks));
  });

  function reply(req: http.IncomingMessage, res: http.ServerResponse, chunks: Buffer[]) {
    const body = JSON.parse(Buffer.concat(chunks).toString("utf8") || "{}") as RecordedRequest["body"];
    requests.push({ url: req.url ?? "", headers: req.headers, body });
    const content = JSON.stringify(body.messages ?? []);

    res.setHeader("content-type", "application/json");
    if (content.includes("FORCE_400")) {
      res.statusCode = 400;
      return res.end(JSON.stringify({ type: "error", error: { type: "invalid_request_error", message: "bad" } }));
    }
    if (content.includes("FORCE_REFUSAL")) return res.end(JSON.stringify(apiMessage(body.model, null, "refusal")));
    if (String(body.model).includes("haiku")) {
      return res.end(JSON.stringify(apiMessage(body.model, JSON.stringify({
        intent: "reply", contact: null, text: "בעוד חצי שעה", time: null, confidence: 0.92,
      }))));
    }
    return res.end(JSON.stringify(apiMessage(body.model, "אני מגיע בעוד חצי שעה")));
  }
  await new Promise<void>((r) => server.listen(0, "127.0.0.1", r));
  return { url: `http://127.0.0.1:${portOf(server)}`, requests, close: () => server.close() };
}

export interface RunningProxy {
  url: string;
  logs: () => string;
  stop: () => void;
}

/** Starts `node src/server.ts` exactly as Railway would, pointed at the given Anthropic URL. */
export async function startProxy(anthropicUrl: string, extraEnv: Record<string, string | undefined> = {}): Promise<RunningProxy> {
  const cwd = fileURLToPath(new URL("..", import.meta.url));
  const child = spawn(process.execPath, ["src/server.ts"], {
    cwd,
    env: {
      ...process.env,
      PORT: "0",
      ANTHROPIC_BASE_URL: anthropicUrl,
      ANTHROPIC_API_KEY: FAKE_API_KEY,
      SAFEDRIVE_SHARED_SECRET: SECRET,
      ...extraEnv,
    },
    stdio: ["ignore", "pipe", "pipe"],
  });
  let output = "";
  child.stdout.on("data", (d: Buffer) => (output += d.toString("utf8")));
  child.stderr.on("data", (d: Buffer) => (output += d.toString("utf8")));

  const port = await new Promise<number>((resolve, reject) => {
    const timer = setTimeout(() => reject(new Error(`proxy did not start:\n${output}`)), 10_000);
    child.stdout.on("data", () => {
      const m = output.match(/safedrive proxy on :(\d+)/);
      if (m) {
        clearTimeout(timer);
        resolve(Number(m[1]));
      }
    });
    child.on("exit", (code) => {
      clearTimeout(timer);
      reject(new Error(`proxy exited with ${code}:\n${output}`));
    });
  });

  return {
    url: `http://127.0.0.1:${port}`,
    logs: () => output,
    stop: () => child.kill(),
  };
}

export function postAi(baseUrl: string, body: unknown, secret: string = SECRET): Promise<Response> {
  return fetch(`${baseUrl}/ai`, {
    method: "POST",
    headers: { "content-type": "application/json", "x-safedrive-secret": secret },
    body: typeof body === "string" ? body : JSON.stringify(body),
  });
}
