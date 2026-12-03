import { mkdtempSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { describe, expect, it } from "vitest";
import type { Ctx } from "../src/context.js";
import { commands } from "../src/commands/definitions.js";
import { formatDuration, parseDuration } from "../src/features/discordmod.js";
import { pickWinners } from "../src/features/giveaways.js";
import { grantXp, levelOf, xpForNext } from "../src/features/levels.js";
import { parsePoll } from "../src/features/utility.js";
import { fillWelcome } from "../src/features/welcome.js";
import { COMMANDS, parseCommand, tokenize, userIdFrom } from "../src/prefix.js";
import { StateStore } from "../src/setup/state.js";

describe("prefix parsing", () => {
  it("keeps quoted text together", () => {
    expect(tokenize(`@a 7d "big grief" here`)).toEqual(["@a", "7d", "big grief", "here"]);
  });
  it("parses commands with the prefix only", () => {
    expect(parseCommand("!Ban <@123456789012345678> 7d griefing", "!")).toEqual({
      name: "ban", args: ["<@123456789012345678>", "7d", "griefing"], rest: "<@123456789012345678> 7d griefing",
    });
    expect(parseCommand("hello !ban", "!")).toBeNull();
    expect(parseCommand("!", "!")).toBeNull();
    expect(parseCommand("!!!", "!")).toBeNull();
    expect(parseCommand("?ping", "?")?.name).toBe("ping");
  });
  it("reads user ids from mentions", () => {
    expect(userIdFrom("<@123456789012345678>")).toBe("123456789012345678");
    expect(userIdFrom("<@!123456789012345678>")).toBe("123456789012345678");
    expect(userIdFrom("123456789012345678")).toBe("123456789012345678");
    expect(userIdFrom("bob")).toBeNull();
    expect(userIdFrom(undefined)).toBeNull();
  });
  it("has lowercase names and staff flags on mod commands", () => {
    for (const name of Object.keys(COMMANDS)) expect(name).toMatch(/^[a-z]+$/);
    for (const name of ["ban", "kick", "softban", "timeout", "purge", "giveaway"]) expect(COMMANDS[name]?.staff).toBe(true);
    for (const name of ["help", "rank", "ping"]) expect(COMMANDS[name]?.staff).toBeFalsy();
  });
});

describe("durations", () => {
  it("parses and caps", () => {
    expect(parseDuration("10m")).toBe(600_000);
    expect(parseDuration("2H")).toBe(7_200_000);
    expect(parseDuration("1w")).toBe(604_800_000);
    expect(parseDuration("29d")).toBeNull();
    expect(parseDuration("60d", 365)).toBe(60 * 864e5);
    expect(parseDuration("0m")).toBeNull();
    expect(parseDuration("soon")).toBeNull();
    expect(parseDuration(null)).toBeNull();
  });
  it("formats back", () => {
    expect(formatDuration(600_000)).toBe("10m");
    expect(formatDuration(864e5 * 3)).toBe("3d");
    expect(formatDuration(6048e5)).toBe("1w");
  });
});

describe("levels", () => {
  it("has a growing curve", () => {
    expect(xpForNext(0)).toBe(100);
    expect(xpForNext(1)).toBe(155);
    expect(levelOf(0)).toEqual({ level: 0, into: 0, needed: 100 });
    expect(levelOf(99).level).toBe(0);
    expect(levelOf(100)).toEqual({ level: 1, into: 0, needed: 155 });
    expect(levelOf(300).level).toBe(2);
  });
  it("grants XP with a cooldown and reports level ups", () => {
    const store = new StateStore(join(mkdtempSync(join(tmpdir(), "veto-")), "state.json"));
    const ctx = { store } as unknown as Ctx;
    const max = () => 0.999; // 25 XP each time
    expect(grantXp(ctx, "u", 0, max)).toBeNull();
    expect(grantXp(ctx, "u", 30_000, max)).toBeNull(); // cooldown, no XP
    expect(store.get().xp.u!.xp).toBe(25);
    for (let i = 1; i <= 2; i++) expect(grantXp(ctx, "u", i * 60_000, max)).toBeNull();
    expect(grantXp(ctx, "u", 3 * 60_000, max)).toBe(1); // 100 XP
    store.flush();
  });
});

describe("giveaways", () => {
  it("picks unique winners", () => {
    const seq = [0, 0, 0];
    expect(pickWinners(["a", "b", "a", "c"], 2, () => seq.shift() ?? 0)).toEqual(["a", "b"]);
    expect(pickWinners(["a"], 3)).toEqual(["a"]);
    expect(pickWinners([], 1)).toEqual([]);
  });
});

describe("polls and welcomes", () => {
  it("parses polls", () => {
    expect(parsePoll("Best biome? | Snow | Desert")).toEqual({ question: "Best biome?", answers: ["Snow", "Desert"] });
    expect(parsePoll("Only one | yes")).toBeNull();
  });
  it("fills welcome templates", () => {
    expect(fillWelcome("Hi {user}, #{count} in {server} ({name})", { mention: "<@1>", name: "Jo", server: "Veto", count: 1234 }))
      .toBe("Hi <@1>, #1,234 in Veto (Jo)");
  });
});

describe("slash command list", () => {
  it("includes the new commands and keeps names unique", () => {
    const names = commands.map((c) => c.name);
    expect(new Set(names).size).toBe(names.length);
    for (const n of ["ban", "kick", "softban", "timeout", "giveaway", "rank", "poll", "welcome", "prefix", "mc"]) expect(names).toContain(n);
    expect(names.length).toBeLessThanOrEqual(100);
  });
});

import { makeChallenge } from "../src/features/verify.js";
describe("verify captcha", () => {
  it("always has 4 different options with the right answer among them", () => {
    let seed = 1;
    const rand = () => { seed = (seed * 16807) % 2147483647; return seed / 2147483647; };
    for (let i = 0; i < 200; i++) {
      const c = makeChallenge(rand);
      const [a, b] = c.question.split(" + ").map(Number);
      expect(c.answer).toBe(a! + b!);
      expect(new Set(c.options).size).toBe(4);
      expect(c.options).toContain(c.answer);
    }
  });
});
