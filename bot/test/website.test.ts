import { describe, expect, it } from "vitest";
import { Feed, HEARTBEAT_MS, MIN_GAP_MS, PushGate, buildSnapshot, feedEntry } from "../src/features/website.js";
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
    expect(snap.server).toEqual({ online: true, players: 3, max: 50, list: ["Nulyx"] });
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

describe("site feed", () => {
  it("turns public events into plain lines and ignores the rest", () => {
    expect(feedEntry("town_rule_vetoed", { name: "Pearl Ban", mayor: "Nulyx" }, 1)).toEqual({ t: 1, kind: "veto", text: "Mayor Nulyx vetoed Pearl Ban" });
    expect(feedEntry("chat", { name: "Nulyx", message: "hi" }, 1)).toBeNull();
    expect(feedEntry("guard", { name: "Nulyx" }, 1)).toBeNull();
    expect(feedEntry("join", { name: "<b>bad</b>" }, 1)).toBeNull();
  });

  it("keeps the newest first and one join per player per half hour", () => {
    const feed = new Feed(3);
    feed.record("join", { name: "Nulyx" }, 0);
    feed.record("join", { name: "nulyx" }, 60_000);
    feed.record("server_vote", { name: "Steve" }, 120_000);
    expect(feed.list().map((e) => e.kind)).toEqual(["vote", "join"]);
    feed.record("join", { name: "Nulyx" }, 31 * 60_000);
    feed.record("end_open", {}, 32 * 60_000);
    expect(feed.list()).toHaveLength(3);
    expect(feed.list()[0].kind).toBe("end");
  });

  it("goes into the snapshot, with up to 6 leaderboards", () => {
    const snap = buildSnapshot({
      players: null, discord: null, town: null,
      top: { mined: { stat: "mined", entries: [{ name: "A", uuid: "u", value: 5 }] } },
      feed: [{ t: 1, kind: "join", text: "A joined the game" }],
    });
    expect(snap.top).toEqual({ mined: [{ name: "A", value: 5 }] });
    expect(snap.feed).toHaveLength(1);
  });
});

describe("Discord invite", async () => {
  const { inviteUsable } = await import("../src/features/invite.js");
  const { checkRules } = await import("../src/features/automod.js");
  const now = 1_000_000_000;

  it("keeps a permanent invite, replaces dead or expiring ones", () => {
    expect(inviteUsable({ expiresAt: null, maxUses: 0, uses: 500 }, now)).toBe(true);
    expect(inviteUsable(null, now)).toBe(false);
    expect(inviteUsable({ expiresAt: now + 10 * 60_000, maxUses: 0, uses: 0 }, now)).toBe(false);
    expect(inviteUsable({ expiresAt: now + 3 * 86_400_000, maxUses: 0, uses: 0 }, now)).toBe(true);
    expect(inviteUsable({ expiresAt: null, maxUses: 10, uses: 10 }, now)).toBe(false);
  });

  it("puts the invite in the snapshot", () => {
    expect(buildSnapshot({ players: null, discord: null, town: null, top: {}, invite: "abcDEF12" }).invite).toBe("abcDEF12");
    expect(buildSnapshot({ players: null, discord: null, town: null, top: {}, invite: null }).invite).toBeUndefined();
  });

  it("automod allows both the old and the new invite", () => {
    expect(checkRules("join discord.gg/NewOne1", 0, [], now, [], ["Hdzr5E5dHb", "NewOne1"])).toBeNull();
    expect(checkRules("join discord.gg/Hdzr5E5dHb", 0, [], now, [], ["Hdzr5E5dHb", "NewOne1"])).toBeNull();
    expect(checkRules("join discord.gg/other", 0, [], now, [], ["Hdzr5E5dHb", "NewOne1"])?.rule).toBe("invite");
  });
});
