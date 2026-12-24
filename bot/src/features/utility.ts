/** Info and fun: userinfo, serverinfo, avatar, ping, poll, say, AFK. */
import { EmbedBuilder, type Guild, type GuildMember, type Message, type User } from "discord.js";
import { EMBED, brandEmbed, brandFooter } from "../brand.js";
import type { Ctx } from "../context.js";
import { findCommand } from "../prefix.js";
import { levelOf } from "./levels.js";
import { warningsOf } from "./warnings.js";

const ts = (ms: number, style = "R") => `<t:${Math.floor(ms / 1000)}:${style}>`;

export function userInfo(ctx: Ctx, user: User, member: GuildMember | null, showWarnings: boolean): EmbedBuilder {
  const embed = new EmbedBuilder().setColor(member?.displayColor || EMBED)
    .setAuthor({ name: user.tag, iconURL: user.displayAvatarURL() })
    .setThumbnail(user.displayAvatarURL({ size: 256 }))
    .addFields(
      { name: "Account made", value: `${ts(user.createdTimestamp, "D")} (${ts(user.createdTimestamp)})`, inline: true },
      ...(member?.joinedTimestamp ? [{ name: "Joined", value: ts(member.joinedTimestamp), inline: true }] : []),
      { name: "Level", value: String(levelOf(ctx.store.get().xp[user.id]?.xp ?? 0).level), inline: true },
    )
    .setFooter(brandFooter(`ID ${user.id}`));
  if (member) {
    const roles = member.roles.cache.filter((r) => r.id !== member.guild.id).sort((a, b) => b.position - a.position).map((r) => `${r}`);
    embed.addFields({ name: `Roles (${roles.length})`, value: roles.slice(0, 15).join(" ") || "None" });
    if (member.communicationDisabledUntilTimestamp && member.communicationDisabledUntilTimestamp > Date.now()) {
      embed.addFields({ name: "⏳ Timed out", value: `until ${ts(member.communicationDisabledUntilTimestamp)}` });
    }
  }
  if (showWarnings) embed.addFields({ name: "Warnings (30 days)", value: String(warningsOf(ctx.store, user.id).length), inline: true });
  return embed;
}

export function serverInfo(guild: Guild): EmbedBuilder {
  const humans = guild.members.cache.filter((m) => !m.user.bot).size;
  return brandEmbed().setTitle(guild.name).setThumbnail(guild.iconURL())
    .addFields(
      { name: "Members", value: guild.memberCount.toLocaleString("en-US"), inline: true },
      { name: "Humans (cached)", value: String(humans), inline: true },
      { name: "Boosts", value: `${guild.premiumSubscriptionCount ?? 0} (tier ${guild.premiumTier})`, inline: true },
      { name: "Channels", value: String(guild.channels.cache.size), inline: true },
      { name: "Roles", value: String(guild.roles.cache.size - 1), inline: true },
      { name: "Created", value: ts(guild.createdTimestamp, "D"), inline: true },
    );
}

export function avatarEmbed(user: User): EmbedBuilder {
  return brandEmbed().setTitle(`${user.username}'s avatar`).setImage(user.displayAvatarURL({ size: 1024 }));
}

/** "Pizza or tacos? | Pizza | Tacos" -> { question, answers }. Pure, tested. */
export function parsePoll(text: string): { question: string; answers: string[] } | null {
  const parts = text.split("|").map((p) => p.trim()).filter(Boolean);
  if (parts.length < 3 || parts.length > 11) return null;
  return { question: parts[0]!.slice(0, 300), answers: parts.slice(1).map((a) => a.slice(0, 55)) };
}

/** Native Discord poll. */
export function pollPayload(question: string, answers: string[], hours: number) {
  return { poll: { question: { text: question }, answers: answers.map((text) => ({ text })), duration: Math.min(768, Math.max(1, hours)), allowMultiselect: false } };
}

// ---- AFK ----

export function setAfk(ctx: Ctx, userId: string, reason: string) {
  ctx.store.update((s) => { s.afk[userId] = { reason: reason.slice(0, 200) || "AFK", since: Date.now() }; });
}

/** On every message: welcome back AFK people, and tell others when they ping someone AFK. */
export async function onMessageForAfk(ctx: Ctx, message: Message) {
  if (!message.inGuild() || message.author.bot) return;
  const afk = ctx.store.get().afk;
  if (afk[message.author.id] && findCommand(message.content, ctx.store.get().prefix)?.name !== "afk") {
    ctx.store.update((s) => { delete s.afk[message.author.id]; });
    const sent = await message.reply({ content: "👋 Welcome back, I removed your AFK.", allowedMentions: { repliedUser: false } }).catch(() => null);
    if (sent) setTimeout(() => void sent.delete().catch(() => undefined), 8000);
  }
  const away = message.mentions.users.filter((u) => !!afk[u.id] && u.id !== message.author.id).first(3);
  if (away.length) {
    await message.reply({
      content: away.map((u) => `💤 **${u.username}** is AFK: ${afk[u.id]!.reason} (${ts(afk[u.id]!.since)})`).join("\n"),
      allowedMentions: { parse: [], repliedUser: false },
    }).catch(() => undefined);
  }
}
