import { createServer, type IncomingMessage, type Server } from "node:http";
import { timingSafeEqual } from "node:crypto";
import type { ServerEvent } from "./format.js";

const MAX_BODY = 64 * 1024; // a full inventory from [inv] is about 10 KB

export function bearerMatches(expected: string, header: string | undefined): boolean {
  if (!expected || !header?.startsWith("Bearer ")) return false;
  const a = Buffer.from(expected);
  const b = Buffer.from(header.slice("Bearer ".length).trim());
  return a.length === b.length && timingSafeEqual(a, b);
}

function readBody(req: IncomingMessage): Promise<string> {
  return new Promise((resolve, reject) => {
    let size = 0;
    const chunks: Buffer[] = [];
    req.on("data", (chunk: Buffer) => {
      size += chunk.length;
      if (size > MAX_BODY) {
        reject(new Error("body too large"));
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on("end", () => resolve(Buffer.concat(chunks).toString("utf8")));
    req.on("error", reject);
  });
}

/**
 * Listens on 127.0.0.1 for events VetoCore POSTs (chat, join, quit, death, unlink).
 * Only the plugin knows the token, so random internet traffic can't post into Discord.
 */
export function startEventsServer(
  port: number,
  token: string,
  onEvent: (event: ServerEvent) => void,
  host = "127.0.0.1",
): Promise<Server> {
  const server = createServer(async (req, res) => {
    if (req.method !== "POST" || req.url !== "/events") {
      res.writeHead(404).end();
      return;
    }
    if (!bearerMatches(token, req.headers.authorization)) {
      res.writeHead(401).end();
      return;
    }
    try {
      const parsed = JSON.parse(await readBody(req)) as Partial<ServerEvent>;
      if (typeof parsed.type !== "string" || typeof parsed.data !== "object" || parsed.data === null) {
        res.writeHead(400).end();
        return;
      }
      res.writeHead(204).end();
      onEvent({ type: parsed.type, data: parsed.data as Record<string, unknown>, time: parsed.time });
    } catch {
      if (!res.headersSent) res.writeHead(400).end();
    }
  });
  return new Promise((resolve, reject) => {
    server.once("error", reject);
    server.listen(port, host, () => resolve(server));
  });
}
