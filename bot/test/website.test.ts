import { describe, expect, it } from "vitest";
import { HEARTBEAT_MS, MIN_GAP_MS, PushGate, buildSnapshot } from "../src/features/website.js";
import { loadConfig } from "../src/config.js";

describe("website snapshot", () => {
  it("only sends public fields", () => {
    const snap = buildSnapshot({
      players: { online: 3, max: 50, players: [{ name: "Nulyx", uuid: "secret-uuid" }] },
      discord: { members: 120, online: 30 },
      town: {
        month: "2027-01",
        mayor: { name: "Nulyx", uuid: "secret-uuid", vetoesLeft: 2, vetoesMax: 2 },
        rules: [{ id: "x", name: "No food regen", kind: "bad", status: "active" }],
        election: { phase: "voting", candidates: [{ name: "Steve", uuid: "secret-uuid", votes: 3, qualified: true }] },
      },
      top: { playtime: { stat: "playtime", entries: [{ name: "Nulyx", uuid: "secret-uuid", value: 60 }] } },
    });
    expect(JSON.stringify(snap)).not.toContain("secret-uuid");
    expect(snap.server).toEqual({ online: true, players: 3, max: 50 });
    expect(snap.town?.mayor?.name).toBe("Nulyx");
    expect(snap.top.playtime).toEqual([{ name: "Nulyx", value: 60 }]);
  });

  it("says offline when the server doesn't answer", () => {
    const snap = buildSnapshot({ players: null, discord: null, town: null, top: {} });
    expect(snap.server).toEqual({ online: false });
    expect(snap.town).toBeUndefined();
  });
});

describe("PushGate", () => {
  it("sends changes at most every 2 minutes, and a heartbeat every 15", () => {
    const gate = new PushGate();
    expect(gate.shouldSend("a", 0 + MIN_GAP_MS)).toBe(true);
    gate.sent("a", MIN_GAP_MS);
    expect(gate.shouldSend("b", MIN_GAP_MS + 60_000)).toBe(false); // too soon
    expect(gate.shouldSend("b", MIN_GAP_MS * 2)).toBe(true); // changed
    expect(gate.shouldSend("a", MIN_GAP_MS * 2)).toBe(false); // same, no heartbeat yet
    expect(gate.shouldSend("a", MIN_GAP_MS + HEARTBEAT_MS)).toBe(true);
  });
});

describe("website config", () => {
  const base = {
    DISCORD_TOKEN: "x", DISCORD_CLIENT_ID: "123456789012345678", DISCORD_GUILD_ID: "123456789012345678",
    VETOCORE_TOKEN: "v".repeat(40),
  };
  it("is off without a token", () => {
    expect(loadConfig(base).sitePushToken).toBeUndefined();
  });
  it("rejects a short token", () => {
    expect(() => loadConfig({ ...base, SITE_PUSH_TOKEN: "short" })).toThrow(/SITE_PUSH_TOKEN/);
  });
});
