import { Collection, ChannelType, PermissionsBitField, RateLimitError, type Guild } from "discord.js";
import { mkdtempSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { beforeEach, describe, expect, it, vi } from "vitest";
import type { Ctx } from "../src/context.js";
import { applyLayout, inParallel, rejectLongWaits, whileSetupRuns } from "../src/setup/apply.js";
import { report } from "../src/setup/command.js";
import { LAYOUT, ROLES } from "../src/setup/layout.js";
import { PANELS, goneOrThrow, publishPanels } from "../src/setup/panels.js";
import { orderChanges, sameOverwrites } from "../src/setup/plan.js";
import { StateStore } from "../src/setup/state.js";

const bits = (list: bigint | bigint[]) => new PermissionsBitField(list);

/** A pretend Discord server that counts writes and can be told to fail one. */
class FakeDiscord {
  writes: string[] = [];
  fail: (write: string) => Error | null = () => null;
  private nextId = 1000;
  roles = new Collection<string, any>();
  channels = new Collection<string, any>();
  guild: Guild;

  constructor() {
    // Like Discord: equal positions are sorted by age, and a new role goes in at the bottom and pushes the rest up.
    const sorted = () => [...this.roles.values()].sort((a, b) => a.raw - b.raw || Number(a.id) - Number(b.id));
    const addRole = (data: any) => {
      const id = String(this.nextId++);
      const role: any = {
        color: 0, hoist: false, mentionable: false, managed: false, ...data, id, raw: data.raw ?? 1, permissions: bits(data.permissions ?? []),
        edit: async (d: any) => { this.write(`role.edit ${role.name}`); Object.assign(role, d); return role; },
        setPermissions: async (p: bigint) => { this.write(`role.perms ${role.name}`); role.permissions = bits(p); return role; },
      };
      Object.defineProperty(role, "position", { get: () => sorted().indexOf(role) });
      this.roles.set(id, role);
      return role;
    };
    addRole({ name: "@everyone", raw: 0 });
    const botRole = addRole({ name: "Veto", managed: true, raw: 50 });

    const addChannel = (data: any) => {
      const id = String(this.nextId++);
      const setOverwrites = (list: any[]) => new Collection(list.map((o) => [o.id, { id: o.id, allow: bits(o.allow), deny: bits(o.deny) }]));
      const channel: any = {
        id, name: data.name, type: data.type, topic: data.topic ?? null, parentId: data.parent ?? null, rawPosition: data.position ?? 0,
        permissionOverwrites: { cache: setOverwrites(data.permissionOverwrites) },
        isThread: () => false, isVoiceBased: () => data.type === ChannelType.GuildVoice, isSendable: () => true,
        messages: this.messagesOf(data.name),
        send: async () => { this.write(`send ${channel.name}`); return channel.messages.add(); },
        edit: async (d: any) => {
          this.write(`channel.edit ${channel.name} ${Object.keys(d).filter((k) => k !== "reason").join(",")}`);
          if (d.name !== undefined) channel.name = d.name;
          if (d.topic !== undefined) channel.topic = d.topic;
          if (d.parent !== undefined) channel.parentId = d.parent;
          if (d.permissionOverwrites) channel.permissionOverwrites.cache = setOverwrites(d.permissionOverwrites);
          return channel;
        },
      };
      this.channels.set(id, channel);
      return channel;
    };
    this.guild = {
      id: "1", memberCount: 0,
      members: { me: { id: "2", roles: { highest: botRole } }, cache: new Collection() },
      roles: {
        cache: this.roles, premiumSubscriberRole: null, fetch: async () => this.roles,
        create: async (d: any) => { this.write(`role.create ${d.name}`); const r = addRole(d); botRole.raw++; return r; },
        setPositions: async (list: any[]) => {
          this.write("role.order");
          for (const { role, position } of list) this.roles.get(role).raw = position;
        },
      },
      channels: {
        cache: this.channels, fetch: async () => this.channels,
        create: async (d: any) => { this.write(`channel.create ${d.name}`); return addChannel(d); },
        setPositions: async (list: any[]) => {
          this.write("channel.order");
          for (const { channel, position } of list) this.channels.get(channel).rawPosition = position;
        },
      },
    } as unknown as Guild;
  }

  private write(what: string) {
    const error = this.fail(what);
    if (error) throw error;
    this.writes.push(what);
  }

  private messagesOf(name: string) {
    const all = new Map<string, any>();
    return {
      add: () => {
        const message = { id: String(this.nextId++), embeds: [{}], edit: async () => this.write(`message.edit ${name}`) };
        all.set(message.id, message);
        return message;
      },
      fetch: async (id: string) => all.get(id),
    };
  }
}

const newStore = () => new StateStore(join(mkdtempSync(join(tmpdir(), "setup-")), "state.json"));
const rateLimited = (ms: number) => new RateLimitError({
  global: false, method: "PATCH", url: "", route: "/channels/:id", majorParameter: "", hash: "", limit: 2, timeToReset: ms, retryAfter: ms, sublimitTimeout: ms, scope: "user",
} as never);
const channelCount = LAYOUT.flatMap((c) => c.channels).length;

describe("/setup run", () => {
  let discord: FakeDiscord;
  let store: StateStore;
  const run = () => applyLayout(discord.guild, store, "test");
  beforeEach(() => {
    discord = new FakeDiscord();
    store = newStore();
    vi.spyOn(console, "warn").mockImplementation(() => undefined);
  });

  it("builds everything, then a second run sends nothing", async () => {
    expect((await run()).failed).toEqual([]);
    expect(Object.keys(store.get().channels).length).toBe(channelCount);
    discord.writes = [];
    expect((await run()).failed).toEqual([]);
    expect(discord.writes).toEqual([]);
  });

  it("puts new roles in the layout's order under the bot's role", async () => {
    await run();
    const names = [...discord.roles.values()].sort((a, b) => b.position - a.position).map((r) => r.name);
    expect(names).toEqual(["Veto", ...ROLES.map((r) => r.name), "@everyone"]);
  });

  it("carries on when one channel fails, and the next run finishes only that", async () => {
    discord.fail = (w) => (w.includes("create 📜・rules") ? new Error("Discord said no") : null);
    expect((await run()).failed).toEqual(["📜・rules: Discord said no"]);
    expect(Object.keys(store.get().channels).length).toBe(channelCount - 1);
    discord.fail = () => null;
    discord.writes = [];
    expect((await run()).failed).toEqual([]);
    expect(discord.writes.filter((w) => w !== "channel.order")).toEqual(["channel.create 📜・rules"]);
  });

  it("still fixes permissions when a rename has to wait", async () => {
    await run();
    const general = discord.channels.get(store.channel("general")!)!;
    general.name = "old-general";
    general.permissionOverwrites.cache.clear();
    discord.fail = (w) => (w.endsWith("name") ? rateLimited(540_000) : null);
    const { failed } = await run();
    expect(failed).toHaveLength(1);
    expect(failed[0]).toContain("9 min");
    expect(general.permissionOverwrites.cache.size).toBeGreaterThan(0);
  });

  it("never opens channels when a role that locks them is missing", async () => {
    discord.fail = (w) => (w === "role.create Staff" ? new Error("no") : null);
    const { failed } = await run();
    expect(failed.at(-1)).toContain("Channels: skipped");
    expect(discord.channels.size).toBe(0);
  });

  it("keeps the changelog split right when the run is cut off", async () => {
    await run();
    const old = store.channel("devChangelog")!;
    store.update((s) => { s.channels.changelog = old; delete s.channels.devChangelog; });
    discord.channels.delete([...discord.channels.values()].find((c) => c.name === "📝・changelog")!.id);
    discord.fail = (w) => (w.includes("create 📝・changelog") ? new Error("cut off") : null);
    await run();
    expect([store.channel("devChangelog"), store.channel("changelog")]).toEqual([old, undefined]);
    discord.fail = () => null;
    await run();
    expect(store.channel("devChangelog")).toBe(old);
    expect(store.channel("changelog")).not.toBe(old);
  });

  it("posts panels once, skips unchanged ones, and one failure doesn't stop the rest", async () => {
    await run();
    const ctx = { store, config: { rulesFile: "/nope", guideFile: "/nope" }, client: { channels: { cache: discord.channels } } } as unknown as Ctx;
    discord.fail = (w) => (w.startsWith("send 📜・rules") ? new Error("no") : null);
    expect(await publishPanels(ctx)).toEqual(["Message in rules: no"]);
    discord.fail = () => null;
    discord.writes = [];
    expect(await publishPanels(ctx)).toEqual([]);
    expect(discord.writes).toEqual(["send 📜・rules"]);
    expect(PANELS.every((p) => store.get().messages[p.key])).toBe(true);
  });
});

describe("/setup helpers", () => {
  it("orders layout channels first and leaves a right order alone", () => {
    const at = (id: string, position: number) => ({ id, parentId: "9", position, group: "text" as const });
    expect(orderChanges([at("1", 0), at("2", 1), at("3", 2)], ["1", "2"])).toEqual([]);
    expect(orderChanges([at("3", 0), at("2", 1), at("1", 2)], ["1", "2"]).map((p) => p.id)).toEqual(["1", "2", "3"]);
    expect(orderChanges([at("3", 0)], ["1"])).toEqual([]);
  });

  it("spots any permission difference", () => {
    const want = [{ id: "1", allow: [1n, 2n], deny: [4n] }];
    expect(sameOverwrites([{ id: "1", allow: 3n, deny: 4n }], want)).toBe(true);
    expect(sameOverwrites([{ id: "1", allow: 1n, deny: 4n }], want)).toBe(false);
    expect(sameOverwrites([{ id: "1", allow: 3n, deny: 4n }, { id: "2", allow: 1n, deny: 0n }], want)).toBe(false);
  });

  it("only refuses long waits, and only while /setup runs", async () => {
    const limit = { method: "PATCH", route: "/channels/:id", retryAfter: 500_000 };
    expect(rejectLongWaits(limit)).toBe(false);
    await whileSetupRuns(async () => {
      expect(rejectLongWaits(limit)).toBe(true);
      expect(rejectLongWaits({ ...limit, retryAfter: 5_000 })).toBe(false);
    });
    expect(rejectLongWaits(limit)).toBe(false);
  });

  it("runs a few jobs at a time", async () => {
    let now = 0;
    let most = 0;
    await inParallel([1, 2, 3, 4, 5, 6], async () => {
      most = Math.max(most, ++now);
      await new Promise((r) => setTimeout(r, 1));
      now--;
    }, 3);
    expect(most).toBe(3);
  });

  it("doesn't repost a panel because of a passing Discord error", () => {
    expect(() => goneOrThrow(new Error("503"))).toThrow("503");
  });

  it("keeps the final message under Discord's limit, problems first", () => {
    const lots = Array.from({ length: 200 }, (_, i) => `something number ${i}`);
    const text = report(lots, lots, lots, 30);
    expect(text.length).toBeLessThan(2000);
    expect(text.startsWith("⚠️")).toBe(true);
  });
});
