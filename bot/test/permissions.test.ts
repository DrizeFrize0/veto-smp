import { mkdtempSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { PermissionsBitField } from "discord.js";
import { describe, expect, it, vi } from "vitest";
import { onEditForAutomod } from "../src/features/automod.js";
import { rankBlock } from "../src/features/discordmod.js";
import { onStaffLeft, onStaffUnlinked, powerGroups } from "../src/features/ranksync.js";
import { mayPunishInGame, mayUse } from "../src/permissions.js";
import { COMMANDS } from "../src/prefix.js";
import { ROLES, type RoleKey } from "../src/setup/layout.js";
import { StateStore } from "../src/setup/state.js";

const rank = (key: RoleKey) => ({
  permissions: new PermissionsBitField(ROLES.find((r) => r.key === key)!.perms ?? []),
}) as never;

function fakeCtx(link: object | null = { uuid: "u-1", name: "Steve", discordId: "9" }) {
  const store = new StateStore(join(mkdtempSync(join(tmpdir(), "veto-")), "state.json"));
  store.update((s) => { s.roles = { mod: "r-mod", helper: "r-helper", creator: "r-creator", staff: "r-staff" }; });
  const setRank = vi.fn(async () => ({ ok: true, command: "" }));
  const ctx = {
    store, config: { guildId: "g" }, api: { findByDiscord: async () => link, setRank },
    client: { channels: { cache: new Map(), fetch: async () => null } },
  } as never;
  return { ctx, setRank };
}
const member = (roles: string[]) => ({
  id: "9", partial: false, guild: { id: "g" }, user: { tag: "steve" }, roles: { cache: new Map(roles.map((r) => [r, {}])) },
}) as never;

describe("who may use which command", () => {
  it("helpers and trial mods mute and warn but can't ban or kick on Discord", () => {
    for (const key of ["helper", "trialMod"] as const) {
      expect(["warn", "timeout", "purge", "history"].every((c) => mayUse(rank(key), c))).toBe(true);
      expect(["ban", "unban", "softban", "kick", "lock", "setup"].some((c) => mayUse(rank(key), c))).toBe(false);
    }
  });
  it("mods can ban, kick and lock; developers can't moderate; only admins run /setup", () => {
    expect(["ban", "kick", "lock", "slowmode"].every((c) => mayUse(rank("mod"), c))).toBe(true);
    expect(["ban", "warn", "purge", "mc", "gend"].some((c) => mayUse(rank("dev"), c))).toBe(false);
    expect([mayUse(rank("mod"), "setup"), mayUse(rank("admin"), "setup")]).toEqual([false, true]);
  });
  it("the media team can't moderate or run staff commands", () => {
    for (const key of ["srMedia", "media", "jrMedia"] as const) {
      expect(["ban", "warn", "purge", "mc", "announce", "setup"].some((c) => mayUse(rank(key), c))).toBe(false);
    }
  });
  it("every staff text command has a permission behind it", () => {
    const open = Object.entries(COMMANDS).filter(([name, c]) => c.staff && mayUse(rank("dev"), name)).map(([name]) => name);
    expect(open).toEqual([]);
  });
  it("in-game punishments follow the in-game ladder", () => {
    expect(["warn", "kick", "tempban", "ban", "unban"].map((a) => mayPunishInGame(rank("helper"), a, false))).toEqual([true, true, false, false, false]);
    expect(["tempban", "ban"].map((a) => mayPunishInGame(rank("trialMod"), a, true))).toEqual([true, false]);
    expect(mayPunishInGame(rank("mod"), "ban", false)).toBe(true);
  });
  it("nobody punishes the owner or their own rank", () => {
    const { ctx } = fakeCtx();
    const who = (id: string, position: number) => ({ id, user: { bot: false }, roles: { cache: new Map(), highest: { position } }, permissions: new PermissionsBitField() });
    const actor = { member: who("1", 5), guild: { ownerId: "owner", members: { me: null } } } as never;
    expect(rankBlock(ctx, actor, who("owner", 1) as never)).toContain("owner");
    expect(rankBlock(ctx, actor, who("2", 5) as never)).toContain("same as or above");
    expect(rankBlock(ctx, actor, who("3", 1) as never)).toBeNull();
  });
});

describe("staff who leave or unlink lose their rank in game", () => {
  it("only power ranks count, not tags", () => {
    expect(powerGroups(fakeCtx().ctx, ["r-mod", "r-creator", "other"])).toEqual(["mod"]);
  });
  it("leaving Discord removes it", async () => {
    const { ctx, setRank } = fakeCtx();
    await onStaffLeft(ctx, member(["r-mod", "r-staff"]));
    expect(setRank.mock.calls).toEqual([["u-1", "mod", false]]);
  });
  it("normal members and unlinked staff cause no calls", async () => {
    const a = fakeCtx();
    await onStaffLeft(a.ctx, member(["r-creator"]));
    const b = fakeCtx(null);
    await onStaffLeft(b.ctx, member(["r-mod"]));
    expect([a.setRank.mock.calls, b.setRank.mock.calls]).toEqual([[], []]);
  });
  it("unlinking removes it", async () => {
    const { ctx, setRank } = fakeCtx();
    await onStaffUnlinked(ctx, member(["r-helper"]), "u-7", "Alex");
    expect(setRank.mock.calls).toEqual([["u-7", "helper", false]]);
  });
});

describe("automod on edits", () => {
  const edit = async (content: string, thread = false) => {
    const { ctx } = fakeCtx();
    (ctx as { store: StateStore }).store.update((s) => { s.channels.suggestions = "c-1"; s.automod.enabled = true; });
    Object.assign(ctx as object, { ai: { enabled: false } });
    (ctx as { config: object }).config = { guildId: "g", inviteCode: "ours" };
    const remove = vi.fn(async () => undefined);
    const after = {
      partial: false, content, author: { id: "5", bot: false, tag: "x", displayAvatarURL: () => "https://x.y/z.png" }, webhookId: null,
      inGuild: () => true, channelId: thread ? "t-1" : "c-1", mentions: { users: new Map() }, delete: remove,
      member: { permissions: new PermissionsBitField(), roles: { cache: new Map() } },
      channel: { isThread: () => thread, parentId: "c-1", isSendable: () => false },
    };
    await onEditForAutomod(ctx, { partial: false, content: "hi" } as never, after as never);
    return remove.mock.calls.length;
  };
  it("removes an invite edited in later, also inside a thread", async () => {
    expect(await edit("discord.gg/other")).toBe(1);
    expect(await edit("discord.gg/other", true)).toBe(1);
  });
  it("leaves normal edits alone", async () => expect(await edit("hi there")).toBe(0));
});
