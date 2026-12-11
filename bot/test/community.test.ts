import { describe, expect, it } from "vitest";
import { applyPanel, canApply, COOLDOWN_DAYS, POSITIONS } from "../src/features/applications.js";
import { judgeCount } from "../src/features/counting.js";
import { playtimeRoleKeys, roleDiff, STAFF_GROUPS } from "../src/features/ranksync.js";
import { ammanNow, QUESTIONS } from "../src/features/trivia.js";
import type { Ctx } from "../src/context.js";

const DAY = 86_400_000;

describe("applications", () => {
  const base = { open: true, lastBy: {} as Record<string, number>, items: {} };
  it("checks open, pending and cooldown", () => {
    expect(canApply(base, "u", 0)).toBeNull();
    expect(canApply({ ...base, open: false }, "u", 0)).toMatch(/closed/);
    expect(canApply({ ...base, items: { 1: { userId: "u", position: "helper", status: "interview", at: 0 } } }, "u", 0)).toMatch(/already/);
    expect(canApply({ ...base, lastBy: { u: 0 } }, "u", 3 * DAY)).toMatch(/11 days/);
    expect(canApply({ ...base, lastBy: { u: 0 } }, "u", COOLDOWN_DAYS * DAY)).toBeNull();
  });
  it("modal labels fit Discord's 45 characters", () => {
    for (const p of Object.values(POSITIONS)) expect(p.short.length).toBeLessThanOrEqual(45);
  });
  it("panel buttons follow open/closed", () => {
    const closed = applyPanel(false).components![0]!.toJSON() as { components: { disabled?: boolean }[] };
    expect(closed.components.every((b) => b.disabled)).toBe(true);
  });
});

describe("counting", () => {
  const s = { current: 4, lastUser: "a", record: 10 };
  it("accepts the next number from someone else", () => {
    expect(judgeCount(s, "b", "5")).toEqual({ kind: "ok", next: 5, record: false });
    expect(judgeCount({ ...s, current: 10 }, "b", "11 nice")).toEqual({ kind: "ok", next: 11, record: true });
  });
  it("fails on wrong number or double post, ignores chat", () => {
    expect(judgeCount(s, "b", "7").kind).toBe("fail");
    expect(judgeCount(s, "a", "5").kind).toBe("fail");
    expect(judgeCount(s, "b", "hello").kind).toBe("ignore");
  });
});

describe("rank sync", () => {
  const roles: Record<string, string> = { mod: "m", helper: "h", owner: "o" };
  const ctx = { store: { role: (k: string) => roles[k] } } as unknown as Ctx;
  it("maps Discord staff roles to game groups, never owner", () => {
    expect(roleDiff(ctx, new Set(["h"]), new Set(["m", "o"]))).toEqual([
      { key: "mod", group: "mod", add: true },
      { key: "helper", group: "helper", add: false },
    ]);
    expect(Object.keys(STAFF_GROUPS)).not.toContain("owner");
  });
  it("turns game ranks into roles", () => {
    expect(playtimeRoleKeys(["settler", "legend", "nope"])).toEqual(["settler", "legend"]);
    expect(playtimeRoleKeys(undefined)).toEqual([]);
  });
});

describe("trivia", () => {
  it("every question has 4 unique options and a valid answer", () => {
    for (const q of QUESTIONS) {
      expect(new Set(q.options).size).toBe(4);
      expect(q.answer).toBeGreaterThanOrEqual(0);
      expect(q.answer).toBeLessThan(4);
    }
  });
  it("knows Amman time", () => {
    expect(ammanNow(new Date("2027-01-02T15:30:00Z"))).toEqual({ day: "2027-01-02", hour: 18, month: "2027-01" });
  });
});
