/**
 * Works out what /setup has to change, without touching Discord. Pure, so it's unit tested.
 * The executor (apply.ts) then does the plan.
 */
import { PermissionFlagsBits } from "discord.js";
import { LAYOUT, ROLES, matchesName, type Access, type CategoryKey, type ChannelKey, type RoleKey } from "./layout.js";
import type { State } from "./state.js";

export interface RoleSnapshot { id: string; name: string; color: number; hoist: boolean; mentionable: boolean; managed: boolean }
export interface ChannelSnapshot { id: string; name: string; kind: "text" | "voice" | "category" | "other"; parentId: string | null; topic: string | null }
export interface Snapshot { roles: RoleSnapshot[]; channels: ChannelSnapshot[] }

export interface RolePlan { key: RoleKey; id: string | null; changes: string[] }
export interface CategoryPlan { key: CategoryKey; id: string | null; changes: string[] }
export interface ChannelPlan { key: ChannelKey; category: CategoryKey; id: string | null; changes: string[] }
export interface Plan { roles: RolePlan[]; categories: CategoryPlan[]; channels: ChannelPlan[]; notes: string[] }

/**
 * One time only: 📝・changelog used to hold the technical posts. That channel, with its old posts, becomes the
 * staff-only dev-changelog, and /setup makes a fresh empty 📝・changelog for players. Nothing gets deleted.
 */
export function splitChangelog(saved: State["channels"]): { channels: State["channels"]; split: boolean } {
  if (saved.devChangelog || !saved.changelog) return { channels: saved, split: false };
  const { changelog, ...rest } = saved;
  return { channels: { ...rest, devChangelog: changelog }, split: true };
}

function pick<T extends { id: string; name: string }>(
  items: T[], used: Set<string>, savedId: string | undefined, spec: { name: string; aliases?: string[] }, ok: (item: T) => boolean,
): T | undefined {
  const byId = savedId ? items.find((i) => i.id === savedId && !used.has(i.id) && ok(i)) : undefined;
  const found = byId ?? items.find((i) => !used.has(i.id) && ok(i) && matchesName(i.name, spec));
  if (found) used.add(found.id);
  return found;
}

export function makePlan(snapshot: Snapshot, state: State): Plan {
  const usedRoles = new Set<string>();
  const roles: RolePlan[] = ROLES.map((spec) => {
    const found = pick(snapshot.roles, usedRoles, state.roles[spec.key], spec, (r) => !r.managed);
    if (!found) return { key: spec.key, id: null, changes: ["create"] };
    const changes: string[] = [];
    if (found.name !== spec.name) changes.push(`rename "${found.name}" → "${spec.name}"`);
    if (found.color !== spec.color) changes.push("colour");
    if (found.hoist !== spec.hoist) changes.push("show separately");
    if (found.mentionable !== spec.mentionable) changes.push("mentionable");
    return { key: spec.key, id: found.id, changes };
  });

  const used = new Set<string>();
  const categories: CategoryPlan[] = LAYOUT.map((spec) => {
    const found = pick(snapshot.channels, used, state.categories[spec.key], spec, (c) => c.kind === "category");
    if (!found) return { key: spec.key, id: null, changes: ["create"] };
    return { key: spec.key, id: found.id, changes: found.name === spec.name ? [] : [`rename "${found.name}" → "${spec.name}"`] };
  });

  const { channels: saved, split } = splitChangelog(state.channels);
  // A channel saved for one key can't be adopted by another just because the name fits.
  const owner = new Map(LAYOUT.flatMap((c) => c.channels).map((s) => [saved[s.key], s.key]));
  const channels: ChannelPlan[] = [];
  for (const [i, category] of LAYOUT.entries()) {
    const categoryId = categories[i]!.id;
    for (const spec of category.channels) {
      const kind = spec.voice ? "voice" : "text";
      const found = pick(snapshot.channels, used, saved[spec.key], spec, (c) => c.kind === kind && (owner.get(c.id) ?? spec.key) === spec.key);
      if (!found) {
        channels.push({ key: spec.key, category: category.key, id: null, changes: ["create"] });
        continue;
      }
      const changes: string[] = [];
      if (found.name !== spec.name) changes.push(`rename "${found.name}" → "${spec.name}"`);
      if (categoryId === null || found.parentId !== categoryId) changes.push("move");
      if (!spec.voice && (spec.topic ?? null) !== (found.topic || null) && spec.topic) changes.push("topic");
      channels.push({ key: spec.key, category: category.key, id: found.id, changes });
    }
  }
  const old = split && snapshot.channels.find((c) => c.id === saved.devChangelog);
  const notes = old ? [`"${old.name}" and its old posts become staff-only, and players get a new empty changelog. Nothing is deleted`] : [];
  return { roles, categories, channels, notes };
}

/** Human-readable summary for /setup preview and the final report. */
export function describePlan(plan: Plan): string[] {
  const lines: string[] = [...plan.notes];
  const add = (kind: string, key: string, changes: string[]) => {
    if (changes.length) lines.push(`${kind} ${key}: ${changes.join(", ")}`);
  };
  plan.roles.forEach((r) => add("Role", r.key, r.changes));
  plan.categories.forEach((c) => add("Category", c.key, c.changes));
  plan.channels.forEach((c) => add("Channel", c.key, c.changes));
  return lines;
}

// ---- Order -----------------------------------------------------------------

export interface Placed { id: string; parentId: string | null; position: number; group: "category" | "text" | "voice" }

/**
 * New positions so layout channels come first in their category, in layout order, and anything else stays after
 * them. Returns only what has to be sent: nothing when the order is already right.
 */
export function orderChanges(channels: Placed[], layoutIds: string[]): { id: string; position: number }[] {
  const rank = new Map(layoutIds.map((id, i) => [id, i]));
  const groups = new Map<string, Placed[]>();
  for (const c of channels) {
    const key = `${c.group}:${c.parentId}`;
    groups.set(key, [...(groups.get(key) ?? []), c]);
  }
  return [...groups.values()].filter((list) => list.some((c) => rank.has(c.id))).flatMap((list) => {
    // Discord sorts by position, and by age when two are equal.
    const now = [...list].sort((a, b) => a.position - b.position || (BigInt(a.id) < BigInt(b.id) ? -1 : 1));
    const want = [...now].sort((a, b) => (rank.get(a.id) ?? Infinity) - (rank.get(b.id) ?? Infinity) || now.indexOf(a) - now.indexOf(b));
    return want.every((c, i) => c === now[i]) ? [] : want.map((c, position) => ({ id: c.id, position }));
  });
}

// ---- Permissions -----------------------------------------------------------

export interface Overwrite { id: string; allow: bigint[]; deny: bigint[] }
export interface PermissionIds { everyone: string; member: string; staff: string; linked: string; bot: string }

const F = PermissionFlagsBits;
const TALK = [F.SendMessages, F.SendMessagesInThreads, F.CreatePublicThreads, F.CreatePrivateThreads, F.AddReactions];
const SEE = [F.ViewChannel, F.ReadMessageHistory, F.Connect];
const STAFF_POWERS = [...SEE, ...TALK, F.ManageMessages, F.Speak];
const BOT = [...SEE, F.SendMessages, F.EmbedLinks, F.AttachFiles, F.ManageMessages, F.ManageChannels];

/** True if Discord already has exactly these permissions, so nothing needs sending. */
export function sameOverwrites(current: { id: string; allow: bigint; deny: bigint }[], want: Overwrite[]): boolean {
  const bits = (list: bigint[]) => list.reduce((a, b) => a | b, 0n);
  return current.length === want.length && want.every((w) => {
    const now = current.find((c) => c.id === w.id);
    return now?.allow === bits(w.allow) && now.deny === bits(w.deny);
  });
}

/** Adds a channel's `extra` role permissions (layout.ts) to its overwrites. */
export function withExtra(overwrites: Overwrite[], extra: Partial<Record<RoleKey, bigint[]>> | undefined, roleIds: Partial<Record<string, string>>): Overwrite[] {
  const added = Object.entries(extra ?? {}).flatMap(([key, allow]) => (roleIds[key] ? [{ id: roleIds[key], allow, deny: [] }] : []));
  return [...overwrites, ...added];
}

/**
 * The permission overwrites for each kind of access. Staff and the bot can always see and post.
 * @everyone can't see anything except #verify; the Member role (given by verifying) unlocks the rest.
 */
export function overwritesFor(access: Access, ids: PermissionIds, rankRoleIds?: string[]): Overwrite[] {
  if (rankRoleIds?.length) {
    // Rank-only channel: those ranks read it, nobody posts but admins and the bot.
    return [
      { id: ids.everyone, allow: [], deny: [F.ViewChannel] },
      ...rankRoleIds.map((id) => ({ id, allow: [F.ViewChannel, F.ReadMessageHistory], deny: TALK })),
      { id: ids.bot, allow: BOT, deny: [] },
    ];
  }
  const staff: Overwrite = { id: ids.staff, allow: STAFF_POWERS, deny: [] };
  const bot: Overwrite = { id: ids.bot, allow: BOT, deny: [] };
  const locked: Overwrite = { id: ids.everyone, allow: [], deny: [F.ViewChannel] };
  switch (access) {
    case "verify":
      // Unverified people read it and press the button. Members don't need to see it any more.
      return [
        { id: ids.everyone, allow: [F.ViewChannel, F.ReadMessageHistory, F.UseApplicationCommands], deny: TALK },
        { id: ids.member, allow: [], deny: [F.ViewChannel] },
        staff,
        bot,
      ];
    case "public":
      return [locked, { id: ids.member, allow: [F.ViewChannel], deny: [] }, staff, bot];
    case "readonly":
      // Slash commands and buttons still work: they need Use Application Commands, not Send Messages.
      return [locked, { id: ids.member, allow: [F.ViewChannel, F.UseApplicationCommands], deny: TALK }, staff, bot];
    case "linked":
      return [
        locked,
        { id: ids.member, allow: [F.ViewChannel], deny: TALK },
        { id: ids.linked, allow: [F.SendMessages, F.AddReactions], deny: [] },
        staff,
        bot,
      ];
    case "staff":
    case "hidden":
      return [locked, staff, bot];
  }
}
