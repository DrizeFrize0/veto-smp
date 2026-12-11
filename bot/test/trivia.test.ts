import { describe, expect, it } from "vitest";
import { parseTriviaXp } from "../src/config.js";
import { BANK, LEVELS } from "../src/features/questions.js";
import { awardIn, monthLabel, resetAt, rollMonth, standings } from "../src/features/trivia.js";
import { spendIn } from "../src/features/wallet.js";
import { emptyState } from "../src/setup/state.js";

const cfg = { triviaDailyCap: 300 };
const T = Date.parse("2026-12-11T12:00:00Z");

describe("trivia levels", () => {
  it("has at least 20 questions per level, all valid and none repeated", () => {
    const seen = new Set<string>();
    for (const level of LEVELS) {
      expect(BANK[level].length).toBeGreaterThanOrEqual(20);
      for (const q of BANK[level]) {
        expect(new Set(q.options).size).toBe(4);
        expect(seen.has(q.q)).toBe(false);
        seen.add(q.q);
      }
    }
  });
  it("reads TRIVIA_XP", () => {
    expect(parseTriviaXp(undefined)).toEqual({ easy: 10, medium: 25, hard: 50 });
    expect(parseTriviaXp("5, 15, 40")).toEqual({ easy: 5, medium: 15, hard: 40 });
    expect(parseTriviaXp("5,15")).toBeNull();
    expect(parseTriviaXp("5,-1,40")).toBeNull();
  });
});

describe("game xp", () => {
  it("pays the board, the wallet and chat xp", () => {
    const s = emptyState();
    expect(awardIn(s, cfg, "a", 50, "hard", T)).toBe(50);
    expect(s.games.board.a).toMatchObject({ xp: 50, wins: 1 });
    expect(s.wallet.accounts.a).toEqual({ balance: 50, earned: 50, spent: 0 });
    expect(s.xp.a!.xp).toBe(50);
    expect(s.wallet.ledger.at(-1)).toMatchObject({ userId: "a", amount: 50, reason: "trivia:hard" });
  });
  it("caps a day's earnings and starts fresh the next Amman day", () => {
    const s = emptyState();
    for (let i = 0; i < 6; i++) awardIn(s, cfg, "a", 50, "hard", T);
    expect(awardIn(s, cfg, "a", 50, "hard", T)).toBe(0);
    expect(s.games.board.a).toMatchObject({ xp: 300, wins: 7 });
    expect(awardIn(s, cfg, "a", 50, "hard", T + 86_400_000)).toBe(50);
  });
  it("the store can spend, never below zero", () => {
    const s = emptyState();
    awardIn(s, cfg, "a", 25, "medium", T);
    expect(spendIn(s, "a", 30, "store:test")).toBe(false);
    expect(spendIn(s, "a", 20, "store:test")).toBe(true);
    expect(s.wallet.accounts.a).toEqual({ balance: 5, earned: 25, spent: 20 });
  });
});

describe("monthly reset", () => {
  it("first run only remembers the month", () => {
    const s = emptyState();
    expect(rollMonth(s.games, "2026-12")).toBeNull();
    expect(s.games.month).toBe("2026-12");
  });
  it("crowns the top player, ties go to who got there first, board clears, wallet stays", () => {
    const s = emptyState();
    rollMonth(s.games, "2026-12");
    awardIn(s, cfg, "b", 50, "hard", T);
    awardIn(s, cfg, "a", 50, "hard", T - 1000);
    awardIn(s, cfg, "c", 10, "easy", T);
    expect(standings(s.games).map((r) => r.userId)).toEqual(["a", "b", "c"]);
    const r = rollMonth(s.games, "2027-01")!;
    expect(r).toEqual({ ended: "2026-12", winner: { userId: "a", xp: 50 }, previousChampion: null });
    expect(s.games.champion).toEqual({ userId: "a", xp: 50, month: "2026-12" });
    expect(s.games.board).toEqual({});
    expect(s.wallet.accounts.a!.balance).toBe(50);
    expect(rollMonth(s.games, "2027-01")).toBeNull();
  });
  it("no players = no champion, old champion loses the title", () => {
    const s = emptyState();
    s.games.month = "2027-01";
    s.games.champion = { userId: "a", xp: 50, month: "2026-12" };
    expect(rollMonth(s.games, "2027-02")).toEqual({ ended: "2027-01", winner: null, previousChampion: "a" });
    expect(s.games.champion).toBeNull();
  });
  it("resets at midnight Amman on the 1st", () => {
    expect(resetAt("2026-12").toISOString()).toBe("2026-12-31T21:00:00.000Z");
    expect(monthLabel("2026-12")).toBe("December 2026");
  });
});
