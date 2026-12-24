import { beforeEach, describe, expect, it, vi } from "vitest";
import { COLORS } from "../src/brand.js";
import type { Ctx } from "../src/context.js";
import { chatMessage, eventCard, headUrl } from "../src/features/mcchat.js";

const SKIN = "292009a4925b58f02c77dadc3ecef07ea4c7472f64e0fdc32ce5522489362680";
const PAID = "069a79f4-44e9-4726-a5be-fca90e38aaf5";
const CRACKED = "b50ad385-829d-3141-a216-7e7d7539ba7f";
const chat = (name: string, message: string) => ({ type: "chat", data: { name, uuid: CRACKED, message } });

describe("player heads", () => {
  it("uses the worn skin, then a paid UUID, then the name", () => {
    expect(headUrl({ name: "Notch", uuid: PAID, skin: SKIN })).toContain(`/avatar/${SKIN}/`);
    expect(headUrl({ name: "Notch", uuid: PAID })).toContain(`/avatar/${PAID}/`);
    expect(headUrl({ name: "Notch", uuid: CRACKED })).toContain("/avatar/Notch/"); // no skin under a cracked UUID
    expect(headUrl({ name: "../x", uuid: "", skin: "../../evil" })).toBeUndefined();
  });
});

describe("chat", () => {
  it("shows as the player, with markdown and pings made harmless", () => {
    const m = chatMessage(chat("cool_guy", "@everyone **hi**"))!;
    expect(m.username).toBe("cool_guy");
    expect(m.content).not.toContain("@everyone");
    expect(m.content).toContain("\\*\\*hi\\*\\*");
  });

  it("falls back for names Discord refuses", () => {
    expect(chatMessage(chat("DiscordKid", "hi"))).toBeNull();
  });
});

describe("cards", () => {
  const show = (type: string, data: Record<string, unknown>) => eventCard({ type, data: { name: "Steve", uuid: PAID, ...data } })?.toJSON();

  it("colours each kind of event differently", () => {
    const colors = [
      show("join", { online: 3 }), show("join", { online: 3, first: true }), show("quit", { online: 2 }), show("death", { message: "Steve fell" }),
      show("advancement", { title: "A", frame: "TASK" }), show("advancement", { title: "A", frame: "GOAL" }), show("advancement", { title: "A", frame: "CHALLENGE" }),
    ].map((c) => c!.color);
    expect(new Set(colors).size).toBe(7);
  });

  it("says what happened", () => {
    expect(show("join", { online: 3 })!.author!.name).toBe("Steve joined (3 online)");
    expect(show("quit", { online: -1 })!.author!.name).toBe("Steve left (0 online)");
    expect(show("death", { message: "Steve fell" })!.author!.name).toBe("💀 Steve fell");
    expect(show("death", { message: "Steve was slain by Bob", killer: "Bob" })!.author!.name).toContain("⚔️");
    expect(show("advancement", { title: "Stone Age", description: "Mine stone", frame: "TASK" })!.description).toBe("**Stone Age**\nMine stone");
    expect(show("server_vote", { service: "x" })!.color).toBe(COLORS.gold);
  });

  it("shows nothing for staff, unknown or broken events", () => {
    for (const type of ["guard", "warn", "anticheat_alert", "explode", "death", "advancement"]) expect(show(type, {})).toBeUndefined();
    expect(eventCard({ type: "join", data: {} })).toBeNull();
  });
});

describe("posting", () => {
  let mod: typeof import("../src/features/mcchat.js");
  const sent: string[] = [];
  const hook = (fail?: unknown) => ({
    name: "Veto game chat", token: "t", owner: { id: "bot" },
    send: vi.fn(async (m: { username: string; content: string }) => { if (fail) throw fail; sent.push(`${m.username}: ${m.content}`); }),
  });
  function setup(existing: unknown[], create: () => unknown) {
    const channel = {
      id: "c", isSendable: () => true,
      fetchWebhooks: vi.fn(async () => existing),
      createWebhook: vi.fn(async () => create()),
      send: vi.fn(async (m: { content?: string; embeds?: unknown[] }) => { sent.push(m.content ?? "card"); }),
    };
    const ctx = { store: { channel: () => "c" }, client: { user: { id: "bot" }, channels: { cache: new Map([["c", channel]]) } } } as unknown as Ctx;
    return { channel, ctx };
  }
  beforeEach(async () => {
    sent.length = 0;
    vi.resetModules(); // each test starts without a remembered webhook
    vi.spyOn(console, "warn").mockImplementation(() => undefined);
    mod = await import("../src/features/mcchat.js");
  });

  it("reuses its webhook and keeps chat and cards in order", async () => {
    const { channel, ctx } = setup([hook()], hook);
    await Promise.all([
      mod.postGameEvent(ctx, chat("a", "1")),
      mod.postGameEvent(ctx, { type: "join", data: { name: "b", online: 1 } }),
      mod.postGameEvent(ctx, chat("a", "2")),
    ]);
    expect(sent).toEqual(["a: 1", "card", "a: 2"]);
    expect(channel.createWebhook).not.toHaveBeenCalled();
    expect(channel.fetchWebhooks).toHaveBeenCalledTimes(1);
  });

  it("makes a new webhook if someone deleted it", async () => {
    const existing: unknown[] = [hook({ code: 10015 })];
    const { ctx, channel } = setup(existing, hook);
    channel.fetchWebhooks.mockResolvedValueOnce(existing).mockResolvedValue([]);
    await mod.postGameEvent(ctx, chat("a", "hi"));
    expect(sent).toEqual(["a: hi"]);
  });

  it("still shows chat when Discord refuses webhooks, without asking every time", async () => {
    const { ctx, channel } = setup([], () => { throw new Error("Missing Permissions"); });
    await mod.postGameEvent(ctx, chat("a", "1"));
    await mod.postGameEvent(ctx, chat("a", "2"));
    expect(sent).toEqual(["**a**: 1", "**a**: 2"]);
    expect(channel.createWebhook).toHaveBeenCalledTimes(1);
  });
});
