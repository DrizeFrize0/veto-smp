/**
 * Rank sync between Discord and the game.
 * - Staff ranks: Discord is the boss. Give someone "Moderator" here and VetoCore runs
 *   "lp user NAME parent add mod" in game. Take it away and it's removed there too.
 * - Playtime ranks and Founder: the game is the boss. VetoCore tells the bot when a player ranks up,
 *   and /link gives the roles they already earned.
 */
import type { GuildMember, PartialGuildMember } from "discord.js";
import type { Ctx } from "../context.js";
import { postTo } from "../context.js";
import type { RoleKey } from "../setup/layout.js";
import { VetoCoreError } from "../vetocore.js";

/** Discord role -> LuckPerms group. Owner is never synced. */
export const STAFF_GROUPS: Partial<Record<RoleKey, string>> = {
  headManager: "headmanager", admin: "admin", dev: "dev", srMod: "srmod", mod: "mod", trialMod: "trialmod",
  helper: "helper", srMedia: "srmedia", media: "media", jrMedia: "jrmedia", builder: "builder", creator: "creator",
};

/** LuckPerms group for Discord server boosters (Discord makes that role itself, so it's not in the layout). */
export const BOOSTER_GROUP = "booster";

/** Started or stopped boosting between two member states, as a rank change. */
export function boosterChange(before: Date | null | undefined, after: Date | null | undefined): { group: string; add: boolean } | null {
  if (!before && after) return { group: BOOSTER_GROUP, add: true };
  if (before && !after) return { group: BOOSTER_GROUP, add: false };
  return null;
}

/** Game playtime rank -> Discord role. */
export const PLAYTIME_ROLES: Record<string, RoleKey> = {
  settler: "settler", explorer: "explorer", veteran: "veteran", legend: "legend",
};

/** Which synced roles were added and removed between two role lists. */
export function roleDiff(ctx: Ctx, before: Set<string>, after: Set<string>): { key: RoleKey; group: string; add: boolean }[] {
  const out: { key: RoleKey; group: string; add: boolean }[] = [];
  for (const [key, group] of Object.entries(STAFF_GROUPS) as [RoleKey, string][]) {
    const id = ctx.store.role(key);
    if (!id) continue;
    if (!before.has(id) && after.has(id)) out.push({ key, group, add: true });
    if (before.has(id) && !after.has(id)) out.push({ key, group, add: false });
  }
  return out;
}

export async function onMemberRolesChanged(ctx: Ctx, oldMember: GuildMember | PartialGuildMember, newMember: GuildMember) {
  if (oldMember.partial) return; // we don't know what they had before
  const changes: { group: string; add: boolean }[] = roleDiff(ctx, new Set(oldMember.roles.cache.keys()), new Set(newMember.roles.cache.keys()));
  const boost = boosterChange(oldMember.premiumSince, newMember.premiumSince);
  if (boost) changes.push(boost);
  if (!changes.length) return;
  const link = await ctx.api.findByDiscord(newMember.id).catch(() => undefined);
  if (link === undefined) {
    await postTo(ctx, "staffLog", `⚠ Rank sync: the server is offline, so ${newMember.user.tag}'s game rank wasn't changed. Change it in game by hand.`);
    return;
  }
  if (link === null) return; // not linked: nothing to mirror
  for (const c of changes) {
    const result = await ctx.api.setRank(link.uuid, c.group, c.add).catch((e) => {
      if (e instanceof VetoCoreError) return { ok: false as const, error: "offline" };
      throw e;
    });
    await postTo(ctx, "staffLog", result.ok
      ? `🔁 Rank sync: **${link.name}** ${c.add ? "is now" : "is no longer"} ${c.group} in game.`
      : `⚠ Rank sync failed for **${link.name}** (${c.group}): ${result.error}. Fix it in game.`);
  }
}

/** Team ranks: gone in game when someone leaves or unlinks. Creator and booster are only thank-you tags, so they stay. */
const POWER: RoleKey[] = ["headManager", "admin", "dev", "srMod", "mod", "trialMod", "helper", "srMedia", "media", "jrMedia", "builder"];

/** The powerful game groups that go with the Discord roles someone has. */
export function powerGroups(ctx: Ctx, roleIds: Iterable<string>): string[] {
  const has = new Set(roleIds);
  return POWER.filter((k) => has.has(ctx.store.role(k) ?? "")).map((k) => STAFF_GROUPS[k]!);
}

async function dropGroups(ctx: Ctx, uuid: string, name: string, groups: string[], why: string) {
  for (const group of groups) {
    const result = await ctx.api.setRank(uuid, group, false).catch((e) => {
      if (e instanceof VetoCoreError) return { ok: false as const, error: "offline" };
      throw e;
    });
    await postTo(ctx, "staffLog", result.ok
      ? `🔻 **${name}** lost ${group} in game: ${why}.`
      : `🚨 **${name}** ${why}, but still has ${group} in game (${result.error}). Run \`lp user ${name} parent remove ${group}\` now.`);
  }
}

/** Staff left, was kicked or was banned: Discord sends no role change for that, so take the game rank here. */
export async function onStaffLeft(ctx: Ctx, member: GuildMember | PartialGuildMember) {
  if (member.partial || member.guild.id !== ctx.config.guildId) return;
  const groups = powerGroups(ctx, member.roles.cache.keys());
  if (!groups.length) return;
  const link = await ctx.api.findByDiscord(member.id).catch(() => undefined);
  if (link === undefined) {
    await postTo(ctx, "staffLog", `🚨 ${member.user.tag} (${groups.join(", ")}) left Discord while the server is offline. Remove their game rank by hand.`);
  } else if (link) {
    await dropGroups(ctx, link.uuid, link.name, groups, "left the Discord");
  }
}

/** Staff unlinked: later role changes can't reach that account any more, so it can't keep the rank. */
export async function onStaffUnlinked(ctx: Ctx, member: GuildMember | null | undefined, uuid: string, name: string) {
  if (member) await dropGroups(ctx, uuid, name, powerGroups(ctx, member.roles.cache.keys()), "unlinked their Discord");
}

/** Staff linked an account. Never hand out power by itself: tell admins, who re-give the role if it's right. */
export async function onStaffLinked(ctx: Ctx, member: GuildMember | null | undefined, name: string) {
  const groups = member ? powerGroups(ctx, member.roles.cache.keys()) : [];
  if (member && groups.length) {
    await postTo(ctx, "staffLog", `🔗 ${member.user.tag} (${groups.join(", ")}) linked **${name}**. To give the rank in game too, take the role off them and give it back.`);
  }
}

/** VetoCore "rank" event: a linked player reached a playtime rank. */
export async function onGameRank(ctx: Ctx, uuid: string, rank: string) {
  const key = PLAYTIME_ROLES[rank];
  const roleId = key && ctx.store.role(key);
  if (!roleId) return;
  const link = await ctx.api.findByUuid(uuid).catch(() => null);
  if (!link?.discordId) return;
  const guild = ctx.client.guilds.cache.get(ctx.config.guildId);
  const member = await guild?.members.fetch(link.discordId).catch(() => null);
  await member?.roles.add(roleId, `Reached ${rank} in game`).catch(() => undefined);
}

/** The playtime roles a player should have, given the ranks VetoCore reports. */
export function playtimeRoleKeys(ranks: string[] | undefined): RoleKey[] {
  return (ranks ?? []).map((r) => PLAYTIME_ROLES[r]).filter((k): k is RoleKey => !!k);
}
