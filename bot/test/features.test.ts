import { describe, expect, it } from "vitest";
import { PUNISH_ACTIONS, PUNISH_ERRORS } from "../src/features/moderation.js";
import { formatStat, formatTop } from "../src/features/stats.js";
import { StatusTracker, renderStatus } from "../src/features/status.js";

describe("stats", () => {
  it("formats playtime and numbers", () => {
    expect(formatStat("playtime", 45)).toBe("45m");
    expect(formatStat("playtime", 125)).toBe("2h 5m");
    expect(formatStat("playtime", 1500)).toBe("1d 1h");
    expect(formatStat("mined", 12345)).toBe("12,345");
    expect(formatStat("walked", 42)).toBe("42 km");
  });

  it("gives medals to the top 3 and escapes names", () => {
    const text = formatTop("deaths", [
      { name: "a_b", value: 9 }, { name: "B", value: 5 }, { name: "C", value: 2 }, { name: "D", value: 1 },
    ]);
    expect(text.split("\n")).toEqual(["🥇 a\\_b: **9**", "🥈 B: **5**", "🥉 C: **2**", "**4.** D: **1**"]);
    expect(formatTop("pvp", [])).toContain("Nobody");
  });
});

describe("status", () => {
  it("alerts staff once after 3 failed checks, then once when it's back", () => {
    const t = new StatusTracker();
    const at = (min: number) => new Date(Date.UTC(2027, 0, 2, 15, min));
    expect(t.record(false, at(0))).toBeNull();
    expect(t.record(false, at(1))).toBeNull();
    expect(t.record(false, at(2))).toEqual({ change: "down" });
    expect(t.record(false, at(3))).toBeNull();
    expect(t.record(true, at(10))).toEqual({ change: "up", minutes: 10 });
    expect(t.record(true, at(11))).toBeNull();
  });

  it("shows offline and online", () => {
    expect(JSON.stringify(renderStatus(null, new Date()))).toContain("offline");
    const online = JSON.stringify(renderStatus({ online: 1, max: 50, players: [{ name: "Steve", uuid: "u" }] }, new Date()));
    expect(online).toContain("1/50");
    expect(online).toContain("Steve");
  });
});

describe("moderation", () => {
  it("explains every error VetoCore can send", () => {
    for (const code of ["invalid_player", "invalid_duration", "action_disabled", "command_failed"]) {
      expect(PUNISH_ERRORS[code]).toBeTruthy();
    }
    expect(PUNISH_ACTIONS).toEqual(["warn", "kick", "tempban", "ban", "unban"]);
  });
});
