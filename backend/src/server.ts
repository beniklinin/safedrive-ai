// SafeDrive proxy — plain node:http, Railway-ready (listens on $PORT, GET /health).
//   POST /ai  {task: "intent"|"draft"|"summarize"|"answer", input: string, context?: object}
//   header    x-safedrive-secret: $SAFEDRIVE_SHARED_SECRET
import http from "node:http";
import type { IncomingMessage, ServerResponse } from "node:http";
import { timingSafeEqual } from "node:crypto";
import { pathToFileURL } from "node:url";
import { RefusalError, TASKS, UpstreamError } from "./ai.ts";
import type { AiProvider, Task, UntrustedContext } from "./ai.ts";
import { ConfigError, providerFromEnv } from "./providers/index.ts";

const MAX_INPUT_CHARS = 4000;
const MAX_BODY_BYTES = 32 * 1024;

export type RateLimiter = (key: string) => boolean;

export interface Logger {
  info(msg: string): void;
  warn(msg: string): void;
  error(msg: string): void;
}

export interface ServerOptions {
  provider: AiProvider;
  secret: string;
  rateLimit?: RateLimiter;
  log?: Logger;
}

class HttpError extends Error {
  readonly status: number;
  constructor(status: number, message: string) {
    super(message);
    this.status = status;
  }
}

/** Constant-time compare. A repeated header arrives as string[] and is rejected, not joined. */
function sameSecret(given: string | string[] | undefined, expected: string): boolean {
  if (typeof given !== "string") return false;
  const x = Buffer.from(given);
  const y = Buffer.from(expected);
  return x.length === y.length && x.length > 0 && timingSafeEqual(x, y);
}

/** Error type for logs. Never the message: it can quote content. */
const errName = (err: unknown): string => (err instanceof Error ? err.name : typeof err);

/**
 * Fixed-window limiter per client key (in memory: fine for a single Railway instance).
 * Expired windows are swept at most once per window, so memory stays bounded by the
 * number of clients active in the last window.
 */
export function createRateLimiter({
  limit = 60,
  windowMs = 60_000,
  now: clock = Date.now,
}: { limit?: number; windowMs?: number; now?: () => number } = {}): RateLimiter & { readonly size: number } {
  const hits = new Map<string, { start: number; count: number }>();
  let lastSweep = clock();
  const allow = (key: string): boolean => {
    const now = clock();
    if (now - lastSweep >= windowMs) {
      for (const [k, e] of hits) if (now - e.start >= windowMs) hits.delete(k);
      lastSweep = now;
    }
    const entry = hits.get(key);
    if (!entry || now - entry.start >= windowMs) {
      hits.set(key, { start: now, count: 1 });
      return true;
    }
    entry.count += 1;
    return entry.count <= limit;
  };
  return Object.defineProperty(allow, "size", { get: () => hits.size }) as RateLimiter & { readonly size: number };
}

/**
 * The client IP for rate limiting. Railway's edge appends the real address as the LAST
 * X-Forwarded-For entry; earlier entries come from the client and can be spoofed.
 */
export function clientIp(req: IncomingMessage): string {
  const xff = String(req.headers["x-forwarded-for"] ?? "").split(",").map((s) => s.trim()).filter(Boolean);
  return xff.at(-1) ?? req.socket.remoteAddress ?? "?";
}

function send(res: ServerResponse, status: number, body: unknown): void {
  res.writeHead(status, { "content-type": "application/json; charset=utf-8" });
  res.end(JSON.stringify(body));
}

async function readJson(req: IncomingMessage): Promise<unknown> {
  let size = 0;
  const chunks: Buffer[] = [];
  for await (const chunk of req as AsyncIterable<Buffer>) {
    size += chunk.length;
    if (size > MAX_BODY_BYTES) throw new HttpError(413, "too large");
    chunks.push(chunk);
  }
  try {
    return JSON.parse(Buffer.concat(chunks).toString("utf8"));
  } catch {
    throw new HttpError(400, "invalid json");
  }
}

const isTask = (t: unknown): t is Task => typeof t === "string" && Object.hasOwn(TASKS, t);
const isObject = (v: unknown): v is Record<string, unknown> => typeof v === "object" && v !== null && !Array.isArray(v);

export function createServer({ provider, secret, rateLimit = createRateLimiter(), log = console }: ServerOptions): http.Server {
  // node:http ignores the handler's promise: catch here so one bad request can never crash the process.
  return http.createServer((req, res) => {
    handle(req, res).catch((err: unknown) => {
      log.error(`[http] unhandled: ${errName(err)}`);
      if (!res.headersSent) send(res, 500, { error: "internal" });
      else res.destroy();
    });
  });

  async function handle(req: IncomingMessage, res: ServerResponse): Promise<void> {
    const url = new URL(req.url ?? "/", "http://localhost");

    if (req.method === "GET" && url.pathname === "/health") return send(res, 200, { ok: true });
    if (url.pathname !== "/ai") return send(res, 404, { error: "not_found" });
    if (req.method !== "POST") return send(res, 405, { error: "method_not_allowed" });
    if (!sameSecret(req.headers["x-safedrive-secret"], secret)) return send(res, 401, { error: "unauthorized" });
    if (!rateLimit(clientIp(req))) return send(res, 429, { error: "rate_limited" });

    let body: unknown;
    try {
      body = await readJson(req);
    } catch (err) {
      const e = err instanceof HttpError ? err : new HttpError(400, "bad request");
      return send(res, e.status, { error: e.message });
    }

    const { task, input, context } = isObject(body) ? body : ({} as Record<string, unknown>);
    if (!isTask(task)) return send(res, 400, { error: "unknown_task" });
    if (typeof input !== "string" || !input.trim()) return send(res, 400, { error: "empty_input" });
    if (input.length > MAX_INPUT_CHARS) return send(res, 400, { error: "input_too_long" });
    const ctx: UntrustedContext = isObject(context) ? context : {};

    const started = Date.now();
    try {
      const result = await TASKS[task](provider, input, ctx);
      const ms = Date.now() - started;
      log.info(`[ai] ${task} ok ${ms}ms`); // no content in logs: messages are private
      return send(res, 200, { ...result, ms });
    } catch (err) {
      const ms = Date.now() - started;
      if (err instanceof RefusalError) {
        log.warn(`[ai] ${task} refused ${ms}ms`);
        return send(res, 422, { error: "refused" });
      }
      if (err instanceof UpstreamError) {
        log.error(`[ai] ${task} upstream ${err.status ?? "unreachable"} ${ms}ms`);
        return send(res, 502, { error: "upstream", status: err.status });
      }
      // Name only: error messages can quote model output or input (security rule 1).
      log.error(`[ai] ${task} failed ${ms}ms: ${errName(err)}`);
      return send(res, 500, { error: "internal" });
    }
  }
}

// Start only when run directly (tests import createServer without listening).
if (import.meta.url === pathToFileURL(process.argv[1] ?? "").href) {
  const secret = process.env.SAFEDRIVE_SHARED_SECRET;
  if (!secret) {
    console.error("SAFEDRIVE_SHARED_SECRET is not set");
    process.exit(1);
  }
  let provider: AiProvider;
  try {
    provider = providerFromEnv(process.env); // OPENAI_API_KEY or ANTHROPIC_API_KEY (+ optional AI_PROVIDER)
  } catch (err) {
    console.error(err instanceof ConfigError ? err.message : "could not create the AI provider");
    process.exit(1);
  }
  const port = Number(process.env.PORT ?? 8787);
  const server = createServer({ provider, secret });
  server.listen(port, () => {
    const addr = server.address();
    const { intent, writer } = provider.models;
    console.log(`safedrive proxy on :${typeof addr === "object" && addr ? addr.port : port} (${provider.name}: ${intent} / ${writer})`);
  });
}
