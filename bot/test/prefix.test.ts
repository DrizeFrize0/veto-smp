import { afterEach, describe, expect, it, vi } from "vitest";
import type { Message } from "discord.js";
import type { Ctx } from "../src/context.js";
import { onMessageForXp } from "../src/features/levels.js";
import { onMessageForAfk } from "../src/features/utility.js";
import { COMMANDS, findCommand, onPrefixMessage, prefixHint } from "../src/prefix.js";

const CHAT = ["...", ". . .", ".", "..", ".5", ".5 hearts left", ".lol", ".gg/invite", "...help", ".help.", ". top", ".constructor", ".toString", "hi .help"];

describe("findCommand", () => {
  it("accepts ! and . for the same command", () => {
    for (const p of ["!", "."]) {
      expect(findCommand(`${p}Rank <@123456789012345678>`, "!")).toMatchObject({ name: "rank", args: ["<@123456789012345678>"] });
      expect(findCommand(`${p}lb`, "!")?.name).toBe("levels");
    }
  });
  it("leaves normal chat alone, also when . is the main prefix", () => {
    for (const text of CHAT) {
      expect(findCommand(text, "!"), text).toBeNull();
      expect(findCommand(text, "."), text).toBeNull();
    }
  });
  it("keeps . working after /prefix changes the main one", () => {
    expect(findCommand("?ping", "?")?.name).toBe("ping");
    expect(findCommand(".ping", "?")?.name).toBe("ping");
    expect(findCommand("..ping", "..")?.name).toBe("ping");
    expect(findCommand("!ping", "?")).toBeNull();
  });
  it("only mentions . in help when it isn't the main prefix", () => {
    expect(prefixHint("!")).toContain(".help");
    expect(prefixHint(".")).toBe("");
  });
});

describe("messages", () => {
  afterEach(() => vi.restoreAllMocks());

  function setup(content: string) {
    const state = { prefix: "!", xp: {} as Record<string, unknown>, afk: {} as Record<string, unknown> };
    const update = (fn: (s: typeof state) => void) => fn(state);
    const ctx = {
      config: { guildId: "g" }, client: { ws: { ping: 5 } },
      store: { get: () => state, update, updateLazy: update, channel: () => undefined, role: () => undefined },
    } as unknown as Ctx;
    const reply = vi.fn().mockResolvedValue(null);
    const message = {
      content, guildId: "g", inGuild: () => true, reply, author: { id: "u", bot: false },
      member: { id: "u", roles: { cache: new Map() }, permissions: { has: () => false } },
      mentions: { users: { filter: () => ({ first: () => [] }) } },
    } as unknown as Message;
    return { ctx, message, reply, state };
  }

  it("answers .ping and !ping", async () => {
    for (const text of [".ping", "!ping"]) {
      const { ctx, message, reply } = setup(text);
      await onPrefixMessage(ctx, message);
      expect(reply).toHaveBeenCalledOnce();
      expect(reply.mock.calls[0]![0].content).toContain("Pong");
    }
  });
  it("says nothing to normal chat", async () => {
    for (const text of CHAT) {
      const { ctx, message, reply } = setup(text);
      await onPrefixMessage(ctx, message);
      expect(reply, text).not.toHaveBeenCalled();
    }
  });
  it("still blocks staff commands for members", async () => {
    const run = vi.spyOn(COMMANDS.ban!, "run");
    const { ctx, message, reply } = setup(".ban <@123456789012345678> hi");
    await onPrefixMessage(ctx, message);
    expect(reply.mock.calls[0]![0].content).toBe("Staff only.");
    expect(run).not.toHaveBeenCalled();
  });
  it("gives chat XP for '... ok' but not for commands", async () => {
    for (const [text, earns] of [["... ok", true], [".ping", false], ["!ping", false]] as const) {
      const { ctx, message, state } = setup(text);
      await onMessageForXp(ctx, message);
      expect("u" in state.xp, text).toBe(earns);
    }
  });
  it("keeps you AFK when you type .afk, and brings you back when you talk", async () => {
    for (const [text, away] of [[".afk food", true], ["!afk food", true], ["... back", false]] as const) {
      const { ctx, message, state } = setup(text);
      state.afk.u = { reason: "food", since: 0 };
      await onMessageForAfk(ctx, message);
      expect("u" in state.afk, text).toBe(away);
    }
  });
});
