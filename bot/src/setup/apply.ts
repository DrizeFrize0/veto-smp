/** Makes the real Discord server match layout.ts. Safe to run again and again. */
import {
  ChannelType, PermissionFlagsBits, RateLimitError,
  type CategoryChannel, type Guild, type GuildBasedChannel, type GuildMember, type Role, type TextChannel, type VoiceChannel,
} from "discord.js";
import { BOOSTER_COLOR, LAYOUT, ROLES, type CategoryKey, type RoleKey } from "./layout.js";
import {
  makePlan, orderChanges, overwritesFor, sameOverwrites, splitChangelog, withExtra,
  type ChannelSnapshot, type Overwrite, type Plan, type Snapshot,
} from "./plan.js";
import type { StateStore } from "./state.js";

export function snapshot(guild: Guild): Snapshot {
  const kindOf = (c: GuildBasedChannel): ChannelSnapshot["kind"] =>
    c.type === ChannelType.GuildCategory ? "category"
      : c.type === ChannelType.GuildText || c.type === ChannelType.GuildAnnouncement ? "text"
        : c.type === ChannelType.GuildVoice ? "voice" : "other";
  return {
    roles: guild.roles.cache
      .filter((r) => r.id !== guild.id)
      .map((r) => ({ id: r.id, name: r.name, color: r.color, hoist: r.hoist, mentionable: r.mentionable, managed: r.managed })),
    channels: guild.channels.cache.map((c) => ({
      id: c.id,
      name: c.name,
      kind: kindOf(c),
      parentId: c.parentId,
      topic: "topic" in c ? (c.topic ?? null) : null,
    })),
  };
}

/** Returns a problem to show the user, or null if the bot has what it needs. */
export function missingPowers(guild: Guild): string | null {
  const me = guild.members.me;
  if (!me) return "I can't see myself in this server. Try again in a minute.";
  if (me.permissions.has(PermissionFlagsBits.Administrator)) return null;
  const need = [PermissionFlagsBits.ManageRoles, PermissionFlagsBits.ManageChannels];
  return need.every((p) => me.permissions.has(p))
    ? null
    : "I need **Administrator** (or Manage Roles + Manage Channels). Server Settings → Roles → Veto bot role → turn it on, then run /setup again.";
}

export interface ApplyResult {
  plan: Plan;
  warnings: string[];
  /** Steps that didn't work, in plain words. Everything else was still done. */
  failed: string[];
}

/** How many channels or panels are updated at the same time. Discord limits each one separately. */
const PARALLEL = 4;

/** Runs `job` for every item, a few at a time. Jobs must handle their own errors. */
export async function inParallel<T>(items: T[], job: (item: T) => Promise<void>, size = PARALLEL): Promise<void> {
  const queue = [...items];
  await Promise.all(Array.from({ length: Math.min(size, queue.length) }, async () => {
    for (let item = queue.shift(); item !== undefined; item = queue.shift()) await job(item);
  }));
}

/** Longest /setup waits for Discord on one step. Renaming a channel a third time can mean 10 minutes. */
const MAX_WAIT_MS = 45_000;
let running = false;

export const setupRunning = () => running;

/** Marks /setup as busy while `job` runs, so two can't fight each other. */
export async function whileSetupRuns<T>(job: () => Promise<T>): Promise<T> {
  running = true;
  try {
    return await job();
  } finally {
    running = false;
  }
}

/**
 * For the Discord client's `rejectOnRateLimit`. Normally discord.js waits silently, however long that is.
 * During /setup a very long wait becomes an error for that one step, so the rest carries on.
 */
export function rejectLongWaits(limit: { method: string; route: string; retryAfter: number }): boolean {
  return running && limit.method !== "GET" && /^\/(guilds|channels)\//.test(limit.route) && limit.retryAfter > MAX_WAIT_MS;
}

/** A Discord error in words an admin can use. */
export function explain(error: unknown): string {
  if (error instanceof RateLimitError) {
    return `Discord makes me wait ${Math.ceil(error.retryAfter / 60_000)} min for this. Run /setup again after that`;
  }
  return error instanceof Error ? error.message : String(error);
}

/** Every member. Uses what the bot already loaded at startup: asking Discord for the full list again is slow. */
export async function allMembers(guild: Guild): Promise<GuildMember[]> {
  const loaded = guild.members.cache;
  return [...(loaded.size >= guild.memberCount ? loaded : await guild.members.fetch()).values()];
}

/**
 * Makes Discord match the layout. One broken step never stops the rest, only real differences are sent, and
 * every new role or channel is saved right away, so a run that gets cut off is finished by the next one.
 */
export async function applyLayout(
  guild: Guild, store: StateStore, reason: string, progress: (text: string) => void = () => undefined,
): Promise<ApplyResult> {
  await guild.roles.fetch();
  await guild.channels.fetch();
  const plan = makePlan(snapshot(guild), store.get());
  const warnings: string[] = [];
  const failed: string[] = [];
  const attempt = async <T>(what: string, job: () => Promise<T>): Promise<T | null> => {
    try {
      return await job();
    } catch (error) {
      console.warn(`/setup: ${what} failed:`, error);
      failed.push(`${what}: ${explain(error)}`);
      return null;
    }
  };
  // Both halves together: with only one saved, a cut-off run would mix up the two changelogs.
  const { channels: savedChannels, split } = splitChangelog(store.get().channels);
  if (split) store.update((s) => { s.channels = savedChannels; });

  const me = guild.members.me!;
  const myTop = () => me.roles.highest.position; // new roles push mine up, so never remember this

  // 1. Roles, one by one: Discord has a single limit for all of them
  const roleIds: Partial<Record<RoleKey, string>> = {};
  for (const [i, spec] of ROLES.entries()) {
    progress(`Roles ${i + 1}/${ROLES.length}`);
    const step = plan.roles[i]!;
    const data = { name: spec.name, color: spec.color, hoist: spec.hoist, mentionable: spec.mentionable, reason };
    const existing = step.id ? guild.roles.cache.get(step.id) : undefined;
    const role = existing ?? await attempt(`Role ${spec.name}`, () => guild.roles.create({ ...data, permissions: [] }));
    if (!role) continue;
    roleIds[spec.key] = role.id;
    if (store.role(spec.key) !== role.id) store.update((s) => { s.roles[spec.key] = role.id; });
    if (existing && step.changes.length) {
      if (role.position >= myTop()) {
        warnings.push(`Role **${role.name}** is above my role, so I left it. Drag the Veto bot role to the top of the list.`);
      } else {
        await attempt(`Role ${spec.name}`, () => role.edit(data));
      }
    }
    if (spec.perms && role.position < myTop()) {
      const want = spec.perms.reduce((a, b) => a | b, 0n);
      if (role.permissions.bitfield !== want) await attempt(`Powers of ${spec.name}`, () => role.setPermissions(want, reason));
    }
  }
  // Every bot account gets the Bots role so they list separately.
  const botsRole = roleIds.bots;
  if (botsRole) {
    await attempt("Bots role", async () => {
      for (const m of await allMembers(guild)) {
        if (m.user.bot && !m.roles.cache.has(botsRole)) await m.roles.add(botsRole, reason).catch(() => undefined);
      }
    });
  }
  // Order our roles directly under the bot's own role, top to bottom like layout.ts.
  await attempt("Role order", async () => {
    await guild.roles.fetch();
    const top = myTop();
    const wanted = ROLES.map((s) => guild.roles.cache.get(roleIds[s.key] ?? ""))
      .filter((r): r is Role => !!r && r.position < top)
      .map((r, i) => ({ role: r, position: Math.max(1, top - 1 - i) }));
    if (wanted.some((w) => w.role.position !== w.position)) {
      await guild.roles.setPositions(wanted.map((w) => ({ role: w.role.id, position: w.position })));
    }
  });
  const booster = guild.roles.premiumSubscriberRole;
  if (booster && booster.color !== BOOSTER_COLOR && booster.position < myTop()) {
    await booster.setColor(BOOSTER_COLOR, reason).catch(() => undefined);
  }

  const { member, staff, linked } = roleIds;
  if (!member || !staff || !linked) {
    failed.push("Channels: skipped, because the Member, Staff or Linked role is missing and permissions need them");
    return { plan, warnings, failed };
  }
  const ids = { everyone: guild.id, member, staff, linked, bot: me.id };

  /** Sends only what's different. Name and topic go separately: Discord allows just 2 of those per 10 min. */
  const update = async (
    label: string, channel: CategoryChannel | TextChannel | VoiceChannel, permissionOverwrites: Overwrite[],
    text: { name?: string; topic?: string }, parent?: string,
  ) => {
    const current = channel.permissionOverwrites.cache.map((o) => ({ id: o.id, allow: o.allow.bitfield, deny: o.deny.bitfield }));
    const move = parent !== undefined && channel.parentId !== parent;
    if (move || !sameOverwrites(current, permissionOverwrites)) {
      await attempt<unknown>(`${label} permissions`, () => channel.edit({ permissionOverwrites, reason, ...(move ? { parent } : {}) }));
    }
    if (Object.keys(text).length) await attempt<unknown>(`${label} name/topic`, () => channel.edit({ ...text, reason }));
  };

  // 2. Categories, then the channels inside them
  progress("Categories");
  const categoryIds: Partial<Record<CategoryKey, string>> = {};
  for (const [i, spec] of LAYOUT.entries()) {
    const overwrites = overwritesFor(spec.access, ids);
    const id = plan.categories[i]!.id;
    const existing = id ? guild.channels.cache.get(id) : undefined;
    if (existing?.type === ChannelType.GuildCategory) {
      categoryIds[spec.key] = existing.id;
      await update(`Category ${spec.name}`, existing, overwrites, existing.name === spec.name ? {} : { name: spec.name });
    } else {
      const made = await attempt(`Category ${spec.name}`, () =>
        guild.channels.create({ name: spec.name, type: ChannelType.GuildCategory, permissionOverwrites: overwrites, reason }));
      if (made) categoryIds[spec.key] = made.id;
    }
    const now = categoryIds[spec.key];
    if (now && store.get().categories[spec.key] !== now) store.update((s) => { s.categories[spec.key] = now; });
  }

  const jobs = LAYOUT.flatMap((category) => category.channels.map((spec, position) => ({ category, spec, position })))
    .map((job, i) => ({ ...job, id: plan.channels[i]!.id }));
  let done = 0;
  await inParallel(jobs, async ({ category, spec, position, id }) => {
    const parent = categoryIds[category.key];
    const lostRole = [...(spec.ranks ?? []), ...(Object.keys(spec.extra ?? {}) as RoleKey[])].find((k) => !roleIds[k]);
    if (!parent) {
      failed.push(`${spec.name}: skipped, its category is missing`);
    } else if (lostRole) {
      failed.push(`${spec.name}: skipped, the ${lostRole} role is missing`);
    } else {
      const overwrites = withExtra(overwritesFor(spec.access, ids, spec.ranks?.map((k) => roleIds[k]!)), spec.extra, roleIds);
      const existing = id ? guild.channels.cache.get(id) : undefined;
      let now = existing?.id;
      if (existing) {
        const channel = existing as TextChannel | VoiceChannel; // plan.ts only matches text to text and voice to voice
        await update(spec.name, channel, overwrites, {
          ...(channel.name === spec.name ? {} : { name: spec.name }),
          ...(spec.topic && "topic" in channel && channel.topic !== spec.topic ? { topic: spec.topic } : {}),
        }, parent);
      } else {
        const made = await attempt(spec.name, () => guild.channels.create({
          name: spec.name, parent, permissionOverwrites: overwrites, position, reason,
          ...(spec.voice ? { type: ChannelType.GuildVoice } : { type: ChannelType.GuildText, topic: spec.topic }),
        }));
        now = made?.id;
      }
      if (now && store.channel(spec.key) !== now) store.update((s) => { s.channels[spec.key] = now; });
    }
    progress(`Channels ${++done}/${jobs.length}`);
  });

  // 3. Order, in one request, and only if something is out of place
  await attempt("Channel order", async () => {
    await guild.channels.fetch();
    const { categories, channels } = store.get();
    const patches = orderChanges(
      guild.channels.cache.filter((c) => !c.isThread()).map((c) => ({
        id: c.id, parentId: c.parentId, position: c.rawPosition,
        group: c.type === ChannelType.GuildCategory ? "category" as const : c.isVoiceBased() ? "voice" as const : "text" as const,
      })),
      LAYOUT.flatMap((c) => [categories[c.key], ...c.channels.map((ch) => channels[ch.key])]).filter((x): x is string => !!x),
    );
    if (patches.length) await guild.channels.setPositions(patches.map((p) => ({ channel: p.id, position: p.position })));
  });
  return { plan, warnings, failed };
}
