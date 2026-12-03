import { mkdtempSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { describe, expect, it } from "vitest";
import { Ai, type Verdict } from "../src/ai.js";
import { commands } from "../src/commands/definitions.js";
import { checkRules, normalize } from "../src/features/automod.js";
import { cleanBody, newMerges } from "../src/features/changelog.js";
import { parseDuration } from "../src/features/staff.js";
import { addWarning, clearWarnings, escalation, warningsOf } from "../src/features/warnings.js";
import { StateStore } from "../src/setup/state.js";

const now = 1_800_000_000_000;
const rules = (content: string, recent: { at: number; content: string }[] = [], mentions = 0, words: string[] = []) =>
  checkRules(content, mentions, recent, now, words, "Hdzr5E5dHb");

describe("automod rules", () => {
  it("allows normal chat and our own invite", () => {
    expect(rules("anyone want to build a farm?")).toBeNull();
    expect(rules("join us discord.gg/Hdzr5E5dHb")).toBeNull();
    expect(rules("GG")).toBeNull();
  });

  it("catches other servers' invites, mass pings, caps", () => {
    expect(rules("best smp discord.gg/abc123")?.rule).toBe("invite");
    expect(rules("https://discord.com/invite/xyz")?.rule).toBe("invite");
    expect(rules("hi", [], 6)?.rule).toBe("mentions");
    expect(rules("WHY IS EVERYONE SO BAD AT THIS GAME")?.rule).toBe("caps");
  });

  it("catches spam and repeated messages", () => {
    const fast = Array.from({ length: 5 }, (_, i) => ({ at: now - i * 1000, content: `msg ${i}` }));
    expect(rules("again", fast)?.rule).toBe("spam");
    const same = [{ at: now - 20_000, content: "buy my stuff" }, { at: now - 10_000, content: "Buy my stuff!!" }];
    expect(rules("buy my stuff", same)?.rule).toBe("duplicate");
    expect(rules("buy my stuff", [same[0]!])).toBeNull();
  });

  it("blocks words even with leetspeak, but not inside other words", () => {
    expect(rules("you are a n00b", [], 0, ["noob"])?.rule).toBe("word");
    expect(rules("snoobs", [], 0, ["noob"])).toBeNull();
    expect(normalize("H3LLOOOO!!")).toBe("hello");
  });
});

describe("warnings", () => {
  it("escalates to timeouts", () => {
    expect([0, 1, 2, 3, 5, 7].map(escalation)).toEqual([0, 0, 0, 10, 60, 1440]);
  });

  it("stores, counts and clears", () => {
    const store = new StateStore(join(mkdtempSync(join(tmpdir(), "veto-")), "state.json"));
    expect(addWarning(store, "1", { at: now - 2 * 864e5, reason: "old", by: "automod" }).recent).toBe(1);
    addWarning(store, "1", { at: now - 1000, reason: "a", by: "automod" });
    expect(addWarning(store, "1", { at: now, reason: "b", by: "ai" })).toEqual({ recent: 2, timeoutMinutes: 0 });
    expect(warningsOf(store, "1", now)).toHaveLength(3);
    expect(clearWarnings(store, "1")).toBe(3);
    expect(warningsOf(store, "1", now)).toHaveLength(0);
  });
});

describe("staff tools", () => {
  it("parses durations up to 28 days", () => {
    expect(parseDuration("10m")).toBe(600_000);
    expect(parseDuration("2h")).toBe(7_200_000);
    expect(parseDuration("28d")).toBe(28 * 864e5);
    expect(parseDuration("29d")).toBeNull();
    expect(parseDuration("forever")).toBeNull();
  });

  it("every slash command is valid", () => {
    const names = commands.map((c) => c.name);
    expect(new Set(names).size).toBe(names.length);
    expect(names).toEqual(expect.arrayContaining(["purge", "timeout", "automod", "ticket", "changelog", "setup"]));
  });
});

describe("changelog", () => {
  const pull = (number: number, merged_at: string | null, labels: string[] = []) =>
    ({ number, title: `PR ${number}`, body: null, html_url: `https://x/${number}`, merged_at, labels: labels.map((name) => ({ name })) });

  it("picks merges after the last one, oldest first, skipping closed-unmerged", () => {
    const result = newMerges([pull(3, "2026-12-03T10:00:00Z"), pull(2, null), pull(1, "2026-12-03T09:00:00Z"), pull(0, "2026-12-01T00:00:00Z")], "2026-12-02T00:00:00Z");
    expect(result.map((p) => p.number)).toEqual([1, 3]);
  });

  it("cleans attribution out of PR bodies", () => {
    const body = "<!-- claude-projects-attribution: {} -->\n_Requested by **jado** · [thread](x)_\n\n## What\nNew stuff\n\n🤖 Generated with [Claude Code](x)\n\nhttps://claude.ai/x";
    expect(cleanBody(body)).toBe("## What\nNew stuff");
  });
});

describe("AI moderation", () => {
  function fakeClient(fast: Verdict, smart: Verdict) {
    const calls: string[] = [];
    const client = {
      messages: { parse: async (p: { model: string }) => { calls.push(p.model); return { stop_reason: "end_turn", parsed_output: fast }; } },
      beta: { messages: { parse: async (p: { model: string }) => { calls.push(p.model); return { stop_reason: "end_turn", parsed_output: smart }; } } },
    };
    return { client, calls };
  }
  const ok: Verdict = { action: "ok", category: "none", reason: "fine" };
  const remove: Verdict = { action: "remove", category: "hate", reason: "slur" };
  const review: Verdict = { action: "review", category: "harassment", reason: "borderline" };

  it("is off without a key", async () => {
    const ai = new Ai({ apiKey: undefined, dailyLimit: 10 });
    expect(ai.enabled).toBe(false);
    expect(await ai.moderate("hi", [])).toBeNull();
  });

  it("only asks the smart model when the fast one wants to delete", async () => {
    const a = fakeClient(ok, remove);
    expect(await new Ai({ apiKey: "x", dailyLimit: 10, client: a.client as never }).moderate("hi", [])).toEqual(ok);
    expect(a.calls).toEqual(["claude-haiku-5-5"]);

    const b = fakeClient(remove, review);
    expect((await new Ai({ apiKey: "x", dailyLimit: 10, client: b.client as never }).moderate("x", []))?.action).toBe("review");
    expect(b.calls).toEqual(["claude-haiku-5-5", "claude-opus-5-5"]);
  });

  it("stops at the daily limit and resets the next day", async () => {
    let day = new Date("2027-01-02T10:00:00Z");
    const { client } = fakeClient(ok, ok);
    const ai = new Ai({ apiKey: "x", dailyLimit: 2, client: client as never, now: () => day });
    expect(await ai.moderate("a", [])).toEqual(ok);
    expect(await ai.moderate("b", [])).toEqual(ok);
    expect(await ai.moderate("c", [])).toBeNull();
    day = new Date("2027-01-03T00:01:00Z");
    expect(await ai.moderate("d", [])).toEqual(ok);
  });
});
