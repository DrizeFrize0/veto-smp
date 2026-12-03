import { describe, expect, it } from "vitest";
import { VetoCoreClient, VetoCoreError } from "../src/vetocore.js";

function fakeFetch(status: number, body?: unknown) {
  const calls: { url: string; init: RequestInit }[] = [];
  const impl = (async (url: string, init: RequestInit) => {
    calls.push({ url, init });
    return new Response(body === undefined ? null : JSON.stringify(body), { status });
  }) as unknown as typeof fetch;
  return { impl, calls };
}

describe("VetoCoreClient", () => {
  it("sends the token and maps a successful link", async () => {
    const link = { uuid: "u", name: "Steve", discordId: "1", linkedAt: 1 };
    const { impl, calls } = fakeFetch(200, link);
    const result = await new VetoCoreClient("http://x", "secret", impl).confirmLink("123456", "1");
    expect(result).toEqual({ ok: true, link });
    expect((calls[0]!.init.headers as Record<string, string>).Authorization).toBe("Bearer secret");
    expect(calls[0]!.url).toBe("http://x/api/link");
  });

  it("maps 404 and 409 to friendly reasons", async () => {
    expect(await new VetoCoreClient("http://x", "t", fakeFetch(404).impl).confirmLink("1", "1")).toEqual({
      ok: false,
      reason: "invalid_code",
    });
    expect(await new VetoCoreClient("http://x", "t", fakeFetch(409).impl).confirmLink("1", "1")).toEqual({
      ok: false,
      reason: "discord_taken",
    });
  });

  it("returns null when someone isn't linked", async () => {
    expect(await new VetoCoreClient("http://x", "t", fakeFetch(404).impl).findByDiscord("1")).toBeNull();
  });

  it("turns network errors into VetoCoreError", async () => {
    const broken = (async () => {
      throw new Error("ECONNREFUSED");
    }) as unknown as typeof fetch;
    await expect(new VetoCoreClient("http://x", "t", broken).players()).rejects.toBeInstanceOf(VetoCoreError);
  });

  it("reads stats by name and returns null for unknown players", async () => {
    const profile = { name: "Steve", uuid: "u", founder: true, stats: { playtime: 5 } };
    const { impl, calls } = fakeFetch(200, profile);
    expect(await new VetoCoreClient("http://x", "t", impl).stats({ name: "Ste ve" })).toEqual(profile);
    expect(calls[0]!.url).toBe("http://x/api/stats?name=Ste%20ve");
    expect(await new VetoCoreClient("http://x", "t", fakeFetch(404).impl).stats({ discordId: "1" })).toBeNull();
  });

  it("maps vote results", async () => {
    const body = { option: 2, previous: 1, open: true, options: ["a", "b"], tally: [0, 1], votes: 1 };
    const ok = await new VetoCoreClient("http://x", "t", fakeFetch(200, body).impl).castVote("1", 2);
    expect(ok).toMatchObject({ ok: true, option: 2, previous: 1 });
    expect(await new VetoCoreClient("http://x", "t", fakeFetch(404).impl).castVote("1", 2)).toEqual({ ok: false, reason: "not_linked" });
    expect(await new VetoCoreClient("http://x", "t", fakeFetch(409).impl).castVote("1", 2)).toEqual({ ok: false, reason: "no_vote" });
  });

  it("passes punishment errors through", async () => {
    const api = new VetoCoreClient("http://x", "t", fakeFetch(400, { error: "invalid_duration" }).impl);
    expect(await api.punish({ action: "tempban", player: "Steve", duration: "x", staff: "jado" })).toEqual({ ok: false, error: "invalid_duration" });
    const ok = new VetoCoreClient("http://x", "t", fakeFetch(200, { command: "ban Steve x" }).impl);
    expect(await ok.punish({ action: "ban", player: "Steve", staff: "jado" })).toEqual({ ok: true, command: "ban Steve x" });
  });
});
