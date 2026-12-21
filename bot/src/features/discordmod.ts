/**
 * Discord-side moderation actions: ban (forever or temporary), unban, kick, softban, timeout, untimeout, warn.
 * Slash commands and ! prefix commands both call these, so they behave exactly the same.
 * Every action: checks the target can be touched, DMs them first (before they lose access), logs to mod-log.
 */
import { EmbedBuilder, PermissionFlagsBits, type Guild, type GuildMember, type User } from "discord.js";
import { COLORS } from "../brand.js";
import type { Ctx } from "../context.js";
import { postTo } from "../context.js";
import { isStaffMember } from "./automod.js";
import { addWarning } from "./warnings.js";

export interface Actor { member: GuildMember; guild: Guild }

/** "10m" "2h" "1d" "2w" -> ms. maxDays caps it (Discord timeouts max 28 days). */
export function parseDuration(text: string | null | undefined, maxDays = 28): number | null {
  const match = /^(\d{1,4})\s*(s|m|h|d|w)$/i.exec((text ?? "").trim());
  if (!match) return null;
  const unit = { s: 1e3, m: 6e4, h: 36e5, d: 864e5, w: 6048e5 }[match[2]!.toLowerCase() as "s"]!;
  const ms = Number(match[1]) * unit;
  return ms > 0 && ms <= maxDays * 864e5 ? ms : null;
}

export function formatDuration(ms: number): string {
  const units: [number, string][] = [[6048e5, "w"], [864e5, "d"], [36e5, "h"], [6e4, "m"], [1e3, "s"]];
  for (const [size, label] of units) if (ms % size === 0) return `${ms / size}${label}`;
  return `${Math.round(ms / 1000)}s`;
}

/** Why the actor's rank is too low for this target, or null if it's fine. Also used for in-game punishments. */
export function rankBlock(ctx: Ctx, actor: Actor, target: GuildMember | null): string | null {
  if (!target) return null; // not in the server: ban/unban by ID still works
  if (target.id === actor.member.id) return "You can't do that to yourself.";
  if (target.id === actor.guild.ownerId) return "That's the server owner.";
  if (target.user.bot && target.id === actor.guild.members.me?.id) return "Nice try.";
  if (actor.member.id !== actor.guild.ownerId && target.roles.highest.position >= actor.member.roles.highest.position) {
    return "Their highest role is the same as or above yours.";
  }
  if (isStaffMember(ctx, target) && !actor.member.permissions.has(PermissionFlagsBits.Administrator)) return "Only admins can do that to staff.";
  return null;
}

/** Why the actor can't touch the target, or null if they can. */
export function blockReason(ctx: Ctx, actor: Actor, target: GuildMember | null, needs: "ban" | "kick" | "timeout"): string | null {
  if (!target) return null;
  const rank = rankBlock(ctx, actor, target);
  if (rank) return rank;
  const ok = needs === "ban" ? target.bannable : needs === "kick" ? target.kickable : target.moderatable;
  return ok ? null : "My role is below theirs. Drag the Veto bot role higher.";
}

async function log(ctx: Ctx, actor: Actor, title: string, target: User, fields: { name: string; value: string }[], color: number) {
  await postTo(ctx, "modLog", {
    embeds: [new EmbedBuilder().setColor(color).setTitle(title)
      .setThumbnail(target.displayAvatarURL())
      .addFields({ name: "User", value: `${target} (${target.tag})`, inline: true }, { name: "By", value: `${actor.member}`, inline: true }, ...fields)
      .setFooter({ text: `ID ${target.id}` }).setTimestamp()],
  });
}

async function dm(user: User, text: string) {
  await user.send(text).catch(() => undefined); // closed DMs are fine
}

const appealLine = "If you think this was wrong, appeal at https://vetosmp.net or ask a friend to open an Appeal ticket.";

export async function ban(ctx: Ctx, actor: Actor, user: User, reason: string, opts: { duration?: string | null; deleteDays?: number } = {}): Promise<string> {
  const target = await actor.guild.members.fetch(user.id).catch(() => null);
  const blocked = blockReason(ctx, actor, target, "ban");
  if (blocked) return `❌ ${blocked}`;
  let ms: number | null = null;
  if (opts.duration) {
    ms = parseDuration(opts.duration, 365);
    if (!ms) return "❌ Duration like 1h, 7d, 2w (max 365d), or leave it out for forever.";
  }
  const length = ms ? `for ${formatDuration(ms)}` : "forever";
  await dm(user, `🔨 You were banned from **Veto SMP's Discord** ${length}.\nReason: ${reason}\n${appealLine}`);
  await actor.guild.bans.create(user.id, {
    reason: `${reason} (by ${actor.member.user.username}${ms ? `, ${formatDuration(ms)}` : ""})`,
    deleteMessageSeconds: Math.min(7, Math.max(0, opts.deleteDays ?? 0)) * 86400,
  });
  ctx.store.update((s) => {
    if (ms) s.tempbans[user.id] = Date.now() + ms;
    else delete s.tempbans[user.id];
  });
  await log(ctx, actor, `🔨 Banned ${length}`, user, [{ name: "Reason", value: reason }], COLORS.red);
  return `🔨 Banned **${user.tag}** ${length}.`;
}

export async function unban(ctx: Ctx, actor: Actor, userId: string, reason: string): Promise<string> {
  const existing = await actor.guild.bans.fetch(userId).catch(() => null);
  if (!existing) return "❌ That user isn't banned.";
  await actor.guild.bans.remove(userId, `${reason} (by ${actor.member.user.username})`);
  ctx.store.update((s) => { delete s.tempbans[userId]; });
  await log(ctx, actor, "✅ Unbanned", existing.user, [{ name: "Reason", value: reason }], COLORS.green);
  return `✅ Unbanned **${existing.user.tag}**.`;
}

export async function kick(ctx: Ctx, actor: Actor, user: User, reason: string): Promise<string> {
  const target = await actor.guild.members.fetch(user.id).catch(() => null);
  if (!target) return "❌ They're not in the server.";
  const blocked = blockReason(ctx, actor, target, "kick");
  if (blocked) return `❌ ${blocked}`;
  await dm(user, `👢 You were kicked from **Veto SMP's Discord**.\nReason: ${reason}\nYou can rejoin, but read the rules first.`);
  await target.kick(`${reason} (by ${actor.member.user.username})`);
  await log(ctx, actor, "👢 Kicked", user, [{ name: "Reason", value: reason }], COLORS.gold);
  return `👢 Kicked **${user.tag}**.`;
}

/** Ban + instant unban: kicks them and wipes their last day of messages. */
export async function softban(ctx: Ctx, actor: Actor, user: User, reason: string): Promise<string> {
  const target = await actor.guild.members.fetch(user.id).catch(() => null);
  if (!target) return "❌ They're not in the server.";
  const blocked = blockReason(ctx, actor, target, "ban");
  if (blocked) return `❌ ${blocked}`;
  await dm(user, `🧹 You were removed from **Veto SMP's Discord** and your recent messages were deleted.\nReason: ${reason}\nYou can rejoin.`);
  await actor.guild.bans.create(user.id, { reason: `Softban: ${reason} (by ${actor.member.user.username})`, deleteMessageSeconds: 86400 });
  await actor.guild.bans.remove(user.id, "Softban: lifting the ban straight away");
  await log(ctx, actor, "🧹 Softbanned (kicked + last 24h of messages deleted)", user, [{ name: "Reason", value: reason }], COLORS.gold);
  return `🧹 Softbanned **${user.tag}**: kicked and their last 24h of messages deleted.`;
}

export async function timeout(ctx: Ctx, actor: Actor, user: User, duration: string, reason: string): Promise<string> {
  const target = await actor.guild.members.fetch(user.id).catch(() => null);
  if (!target) return "❌ They're not in the server.";
  const ms = parseDuration(duration);
  if (!ms) return "❌ Duration like 10m, 2h, 1d (max 28d).";
  const blocked = blockReason(ctx, actor, target, "timeout");
  if (blocked) return `❌ ${blocked}`;
  await target.timeout(ms, `${reason} (by ${actor.member.user.username})`);
  await dm(user, `⏳ You were timed out on **Veto SMP's Discord** for ${formatDuration(ms)}.\nReason: ${reason}`);
  await log(ctx, actor, `⏳ Timed out for ${formatDuration(ms)}`, user, [{ name: "Reason", value: reason }], COLORS.gold);
  return `⏳ Timed out **${user.tag}** for ${formatDuration(ms)}.`;
}

export async function untimeout(ctx: Ctx, actor: Actor, user: User): Promise<string> {
  const target = await actor.guild.members.fetch(user.id).catch(() => null);
  if (!target) return "❌ They're not in the server.";
  await target.timeout(null, `by ${actor.member.user.username}`);
  await log(ctx, actor, "✅ Timeout removed", user, [], COLORS.green);
  return `✅ **${user.tag}** can talk again.`;
}

export async function warn(ctx: Ctx, actor: Actor, user: User, reason: string): Promise<string> {
  const target = await actor.guild.members.fetch(user.id).catch(() => null);
  const above = rankBlock(ctx, actor, target);
  if (above) return `❌ ${above}`;
  const { recent, timeoutMinutes } = addWarning(ctx.store, user.id, { at: Date.now(), reason, by: actor.member.id });
  if (timeoutMinutes && target?.moderatable) await target.timeout(timeoutMinutes * 60_000, `${recent} warnings in 24h`).catch(() => undefined);
  await dm(user, `⚠️ You were warned on **Veto SMP's Discord**: ${reason}`);
  await log(ctx, actor, "⚠️ Warned", user, [{ name: "Reason", value: reason }, { name: "Warnings in 24h", value: String(recent) }], COLORS.gold);
  return `⚠️ Warned **${user.tag}** (${recent} in 24h${timeoutMinutes ? `, auto timeout ${timeoutMinutes} min` : ""}).`;
}

/** Every minute: lift temporary bans that ran out. */
export function startTempbanSweeper(ctx: Ctx) {
  const sweep = async () => {
    const guild = ctx.client.guilds.cache.get(ctx.config.guildId);
    if (!guild) return;
    const now = Date.now();
    for (const [userId, until] of Object.entries(ctx.store.get().tempbans)) {
      if (until > now) continue;
      await guild.bans.remove(userId, "Temporary ban ended").catch(() => undefined);
      ctx.store.update((s) => { delete s.tempbans[userId]; });
      await postTo(ctx, "modLog", `⌛ Temporary ban ended for <@${userId}>.`);
    }
  };
  return setInterval(() => void sweep().catch((e) => console.warn("Tempban sweep failed:", e)), 60_000);
}
