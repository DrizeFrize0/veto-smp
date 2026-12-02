import { afterEach, describe, expect, it } from "vitest";
import type { Server } from "node:http";
import { bearerMatches, startEventsServer } from "../src/events-server.js";
import type { ServerEvent } from "../src/format.js";

let server: Server | undefined;
afterEach(() => server?.close());

describe("events server", () => {
  it("checks the bearer token", () => {
    expect(bearerMatches("abc", "Bearer abc")).toBe(true);
    expect(bearerMatches("abc", "Bearer abd")).toBe(false);
    expect(bearerMatches("abc", undefined)).toBe(false);
    expect(bearerMatches("", "Bearer ")).toBe(false);
  });

  it("accepts events with the token and rejects without", async () => {
    const received: ServerEvent[] = [];
    server = await startEventsServer(0, "tok", (e) => received.push(e));
    const port = (server.address() as { port: number }).port;
    const url = `http://127.0.0.1:${port}/events`;
    const body = JSON.stringify({ type: "chat", data: { name: "Steve", message: "hi" } });

    expect((await fetch(url, { method: "POST", body })).status).toBe(401);
    expect((await fetch(url, { method: "POST", body, headers: { Authorization: "Bearer tok" } })).status).toBe(204);
    expect((await fetch(url, { method: "POST", body: "nope", headers: { Authorization: "Bearer tok" } })).status).toBe(400);
    expect(received).toEqual([{ type: "chat", data: { name: "Steve", message: "hi" }, time: undefined }]);
  });
});
