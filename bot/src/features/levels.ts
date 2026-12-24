/** Chat XP and levels: 15-25 XP per message, at most once a minute, level-ups announced in bot-commands. */
import { EmbedBuilder, type Message, type User } from "discord.js";
import { brandEmbed } from "../brand.js";
import type { Ctx } from "../context.js";
import { postTo } from "../context.js";
import { findCommand } from "../prefix.js";

const COOLDOWN = 60_000;

/** XP needed to go from `level` to `level + 1`. Gets harder each level. */
export function xpForNext(level: number): number {
  return 5 * level * level + 50 * level + 100;
}

/** Total XP -> level and progress inside the level. */
export function levelOf(totalXp: number): { level: number; into: number; needed: number } {
  let level = 0;
  let left = totalXp;
  while (left >= xpForNext(level)) {
    left -= xpForNext(level);
    level++;
  }
  return { level, into: left, needed: xpForNext(level) };
}

export function progressBar(into: number, needed: number, width = 12): string {
  const filled = Math.min(width, Math.floor((into / needed) * width));
  return "▰".repeat(filled) + "▱".repeat(width - filled);
}

/** Gives XP for a message. Returns the new level if they just levelled up. */
export function grantXp(ctx: Ctx, userId: string, now: number, random = Math.random): number | null {
  const entry = ctx.store.get().xp[userId] ?? { xp: 0, last: -Infinity };
  if (now - entry.last < COOLDOWN) return null;
  const before = levelOf(entry.xp).level;
  const xp = entry.xp + 15 + Math.floor(random() * 11);
  ctx.store.updateLazy((s) => { s.xp[userId] = { xp, last: now }; });
  const after = levelOf(xp).level;
  return after > before ? after : null;
}

export function rankOf(ctx: Ctx, userId: string): { xp: number; rank: number; total: number } {
  const all = Object.entries(ctx.store.get().xp).sort((a, b) => b[1].xp - a[1].xp);
  const index = all.findIndex(([id]) => id === userId);
  return { xp: ctx.store.get().xp[userId]?.xp ?? 0, rank: index + 1, total: all.length };
}

export async function onMessageForXp(ctx: Ctx, message: Message) {
  if (!message.inGuild() || message.author.bot) return;
  const { prefix } = ctx.store.get();
  if (message.content.startsWith(prefix) || findCommand(message.content, prefix)) return;
  const levelUp = grantXp(ctx, message.author.id, Date.now());
  if (levelUp) {
    await postTo(ctx, "botCommands", {
      content: `🎉 ${message.author} reached **level ${levelUp}**!`,
      allowedMentions: { users: [message.author.id] },
    });
  }
}

export function rankEmbed(ctx: Ctx, user: User): EmbedBuilder {
  const { xp, rank, total } = rankOf(ctx, user.id);
  const { level, into, needed } = levelOf(xp);
  return brandEmbed().setAuthor({ name: user.username, iconURL: user.displayAvatarURL() })
    .setTitle(`Level ${level}`)
    .setDescription(`${progressBar(into, needed)} ${into}/${needed} XP\nTotal **${xp.toLocaleString("en-US")} XP**${rank ? ` · rank **#${rank}** of ${total}` : ""}`);
}

export function levelsEmbed(ctx: Ctx): EmbedBuilder {
  const top = Object.entries(ctx.store.get().xp).sort((a, b) => b[1].xp - a[1].xp).slice(0, 10);
  const medals = ["🥇", "🥈", "🥉"];
  const lines = top.map(([id, e], i) => `${medals[i] ?? `**${i + 1}.**`} <@${id}>: level **${levelOf(e.xp).level}** (${e.xp.toLocaleString("en-US")} XP)`);
  return brandEmbed().setTitle("🏆 Chat levels").setDescription(lines.join("\n") || "Nobody yet. Start chatting!");
}
