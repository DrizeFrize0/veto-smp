/**
 * Keeps one Discord invite that never expires, and makes a new one if it stops working
 * (someone deleted it, it expired, or it hit a use limit).
 *
 * The website (via the live snapshot) and vetosmp.net/discord always point at the current one,
 * so nobody ever lands on a dead invite link again.
 *
 * Needs the bot to have Create Invite (Administrator, which /setup asks for, includes it).
 */
import { ChannelType, PermissionFlagsBits, type Guild, type GuildBasedChannel } from "discord.js";
import type { Ctx } from "../context.js";
import { guildOf } from "../context.js";
import type { ChannelKey } from "../setup/layout.js";

/** How often we ask Discord if the invite still works. */
export const CHECK_EVERY_MS = 10 * 60_000;
/** Where new invites point, in order. Verify first: it's the only channel new people can see. */
export const INVITE_CHANNELS: ChannelKey[] = ["verify", "welcome", "rules", "general"];

export const INVITE_CODE = /^[A-Za-z0-9-]{2,32}$/;

export interface InviteInfo {
  /** null = never expires. */
  expiresAt: number | null;
  maxUses: number;
  uses: number;
}

/** True if this invite is still fine to share. Missing (deleted) = not usable. */
export function inviteUsable(info: InviteInfo | null, now: number): boolean {
  if (!info) return false;
  if (info.expiresAt !== null && info.expiresAt - now < 60 * 60_000) return false; // expiring within the hour: replace it
  if (info.maxUses > 0 && info.uses >= info.maxUses) return false;
  return true;
}

let lastCheck = 0;
let checking: Promise<string | null> | null = null;

/** The current invite code, or null. Checks with Discord at most every 10 minutes (or right away if `force`). */
export function currentInvite(ctx: Ctx, force = false): Promise<string | null> {
  const now = Date.now();
  const stored = ctx.store.get().invite?.code ?? null;
  if (!force && stored && now - lastCheck < CHECK_EVERY_MS) return Promise.resolve(stored);
  checking ??= ensureInvite(ctx).finally(() => {
    lastCheck = Date.now();
    checking = null;
  });
  return checking;
}

/** The code the bot treats as "ours" (for automod): the live invite, or INVITE_CODE from .env. */
export function ownInviteCodes(ctx: Ctx): string[] {
  const live = ctx.store.get().invite?.code;
  return [ctx.config.inviteCode, ...(live ? [live] : [])];
}

async function ensureInvite(ctx: Ctx): Promise<string | null> {
  const guild = guildOf(ctx);
  if (!guild) return ctx.store.get().invite?.code ?? null;
  const stored = ctx.store.get().invite?.code;

  if (stored && (await stillWorks(ctx, guild, stored))) return stored;

  const code = await createInvite(ctx, guild);
  if (code) {
    ctx.store.update((s) => (s.invite = { code, createdAt: Date.now() }));
    console.log(`Discord invite ${stored ? `${stored} stopped working, made` : "made"} a new one: discord.gg/${code}`);
    return code;
  }
  return stored ?? null;
}

async function stillWorks(ctx: Ctx, guild: Guild, code: string): Promise<boolean> {
  try {
    const invite = await ctx.client.fetchInvite(code);
    if (invite.guild?.id !== guild.id) return false;
    return inviteUsable(
      { expiresAt: invite.expiresTimestamp ?? null, maxUses: invite.maxUses ?? 0, uses: invite.uses ?? 0 },
      Date.now(),
    );
  } catch (e) {
    // 10006 = Unknown Invite (deleted/expired). Anything else (Discord down, no internet): keep the old one for now.
    return (e as { code?: number }).code !== 10006;
  }
}

async function createInvite(ctx: Ctx, guild: Guild): Promise<string | null> {
  const me = guild.members.me ?? (await guild.members.fetchMe().catch(() => null));
  const candidates: GuildBasedChannel[] = [];
  for (const key of INVITE_CHANNELS) {
    const id = ctx.store.channel(key);
    const ch = id ? guild.channels.cache.get(id) : undefined;
    if (ch) candidates.push(ch);
  }
  // No /setup yet: any text channel.
  if (!candidates.length) candidates.push(...guild.channels.cache.filter((c) => c.type === ChannelType.GuildText).values());

  for (const ch of candidates) {
    if (ch.type !== ChannelType.GuildText) continue;
    if (me && !ch.permissionsFor(me)?.has(PermissionFlagsBits.CreateInstantInvite)) continue;
    try {
      const invite = await ch.createInvite({ maxAge: 0, maxUses: 0, unique: true, reason: "Website invite (the old one stopped working)" });
      return invite.code;
    } catch (e) {
      console.warn(`Could not make an invite in #${ch.name}:`, (e as Error).message);
    }
  }
  console.warn("Could not make a Discord invite. Give the Veto bot role Create Invite (or Administrator).");
  return null;
}
