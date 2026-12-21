/**
 * Automod: free rule checks on every message, then (optionally) Claude for the subtle stuff.
 * Staff and the bot are never checked.
 */
import {
  ActionRowBuilder, ButtonBuilder, ButtonStyle, EmbedBuilder, MessageFlags, PermissionFlagsBits,
  type ButtonInteraction, type GuildMember, type Message, type PartialMessage,
} from "discord.js";
import { COLORS } from "../brand.js";
import type { Ctx } from "../context.js";
import { postTo } from "../context.js";
import type { ChannelKey } from "../setup/layout.js";
import { ownInviteCodes } from "./invite.js";
import { addWarning } from "./warnings.js";

export type RuleHit = { rule: "invite" | "mentions" | "spam" | "duplicate" | "caps" | "word"; reason: string };

export interface RecentMessage { at: number; content: string }

const INVITE = /(discord\.gg|discord(?:app)?\.com\/invite)\/([\w-]+)/gi;
const SPAM_COUNT = 6;
const SPAM_WINDOW = 8_000;
const DUPLICATE_COUNT = 3;
const DUPLICATE_WINDOW = 60_000;

/** Pure rule checks. `recent` is this user's earlier messages, oldest first. */
export function checkRules(
  content: string, mentionCount: number, recent: RecentMessage[], now: number, words: string[], ownInvite: string | string[],
): RuleHit | null {
  const own = (Array.isArray(ownInvite) ? ownInvite : [ownInvite]).map((c) => c.toLowerCase());
  for (const match of content.matchAll(INVITE)) {
    if (!own.includes(match[2]!.toLowerCase())) return { rule: "invite", reason: "Invite links to other servers" };
  }
  if (mentionCount >= 5) return { rule: "mentions", reason: `Pinged ${mentionCount} people at once` };
  if (recent.filter((m) => now - m.at < SPAM_WINDOW).length + 1 >= SPAM_COUNT) return { rule: "spam", reason: "Sending messages too fast" };
  const normal = normalize(content);
  if (normal.length >= 3 && recent.filter((m) => now - m.at < DUPLICATE_WINDOW && normalize(m.content) === normal).length + 1 >= DUPLICATE_COUNT) {
    return { rule: "duplicate", reason: "Same message over and over" };
  }
  const letters = content.replace(/[^a-zA-Z]/g, "");
  if (letters.length >= 15 && letters.replace(/[^A-Z]/g, "").length / letters.length > 0.7) return { rule: "caps", reason: "Too many CAPS" };
  const lower = ` ${normalize(content)} `;
  const word = words.find((w) => w && lower.includes(` ${normalize(w)} `));
  if (word) return { rule: "word", reason: "Blocked word" };
  return null;
}

/** Lowercase, leetspeak-folded, punctuation turned into spaces. "H3LL0!!" -> "hello" */
export function normalize(text: string): string {
  return text.toLowerCase()
    .replace(/[0134578@$]/g, (c) => ({ "0": "o", "1": "i", "3": "e", "4": "a", "5": "s", "7": "t", "8": "b", "@": "a", "$": "s" })[c]!)
    .replace(/[^a-z0-9]+/g, " ")
    .replace(/(.)\1{2,}/g, "$1")
    .trim();
}

/** Channels where automod and AI watch. Staff channels, tickets and info channels are skipped. */
const WATCHED: ChannelKey[] = ["general", "mcChat", "suggestions", "clans", "trading", "creators", "screenshots", "botCommands", "games"];

const history = new Map<string, RecentMessage[]>();
setInterval(() => {
  const cutoff = Date.now() - DUPLICATE_WINDOW;
  for (const [id, list] of history) {
    const kept = list.filter((m) => m.at > cutoff);
    if (kept.length) history.set(id, kept);
    else history.delete(id);
  }
}, 60_000).unref();

export function isStaffMember(ctx: Ctx, member: GuildMember | null): boolean {
  if (!member) return false;
  const staff = ctx.store.role("staff");
  return member.permissions.has(PermissionFlagsBits.ManageMessages) || (!!staff && member.roles.cache.has(staff));
}

/** Edits: post something harmless, then edit the bad link in. Same rules, minus the "too fast" ones. */
export async function onEditForAutomod(ctx: Ctx, before: Message | PartialMessage, after: Message | PartialMessage) {
  if (before.content === after.content) return; // Discord also sends "edits" when a link preview loads
  if (before.partial && !after.editedTimestamp) return;
  const message = after.partial ? await after.fetch().catch(() => null) : after;
  if (message) await onMessageForAutomod(ctx, message, true);
}

/** Short notice in the channel that deletes itself, so the player knows why. */
async function notice(message: Message, text: string) {
  if (!message.channel.isSendable()) return;
  const sent = await message.channel.send({ content: `${message.author} ${text}`, allowedMentions: { users: [message.author.id] } }).catch(() => null);
  if (sent) setTimeout(() => void sent.delete().catch(() => undefined), 10_000);
}

async function punish(ctx: Ctx, message: Message, reason: string, by: "automod" | "ai") {
  const { timeoutMinutes, recent } = addWarning(ctx.store, message.author.id, { at: Date.now(), reason, by });
  let extra = "";
  if (timeoutMinutes && message.member?.moderatable) {
    await message.member.timeout(timeoutMinutes * 60_000, `${recent} warnings in 24h`).catch(() => undefined);
    extra = ` Timed out for ${timeoutMinutes >= 60 ? `${timeoutMinutes / 60}h` : `${timeoutMinutes} min`} (${recent} warnings today).`;
  }
  await notice(message, `your message was removed: **${reason}**.${extra}`);
  return extra;
}

function logEmbed(message: Message, title: string, reason: string, color: number) {
  return new EmbedBuilder()
    .setColor(color)
    .setTitle(title)
    .setAuthor({ name: message.author.tag, iconURL: message.author.displayAvatarURL() })
    .setDescription(message.content.slice(0, 1500) || "*(no text)*")
    .addFields({ name: "Why", value: reason.slice(0, 1000) }, { name: "Where", value: `${message.channel}`, inline: true }, { name: "User", value: `${message.author}`, inline: true })
    .setTimestamp();
}

export async function onMessageForAutomod(ctx: Ctx, message: Message, edited = false) {
  if (!message.inGuild() || message.author.bot || message.webhookId) return;
  const settings = ctx.store.get().automod;
  if (!settings.enabled) return;
  const channels = ctx.store.get().channels;
  // A thread (every suggestion gets one) counts as the channel it hangs under.
  const where = message.channel.isThread() ? message.channel.parentId : message.channelId;
  if (!WATCHED.some((k) => channels[k] === where)) return;
  if (isStaffMember(ctx, message.member)) return;

  const now = Date.now();
  const recent = edited ? [] : history.get(message.author.id) ?? [];
  const hit = checkRules(message.content, message.mentions.users.size, recent, now, settings.words, ownInviteCodes(ctx));
  if (!edited) {
    recent.push({ at: now, content: message.content });
    history.set(message.author.id, recent.slice(-20));
  }

  if (hit) {
    await message.delete().catch(() => undefined);
    const extra = await punish(ctx, message, hit.reason, "automod");
    await postTo(ctx, "modLog", { embeds: [logEmbed(message, `🤖 Automod: ${hit.rule}`, hit.reason + extra, COLORS.gold)] });
    return;
  }

  // Claude, only for messages that could actually say something.
  if (!settings.ai || !ctx.ai.enabled || message.content.replace(/<[^>]+>|https?:\S+|\s/g, "").length < 4) return;
  const context = (await message.channel.messages.fetch({ limit: 4, before: message.id }).catch(() => null))
    ?.reverse().map((m) => `${m.author.username}: ${m.content.slice(0, 300)}`) ?? [];
  const verdict = await ctx.ai.moderate(`${message.author.username}: ${message.content.slice(0, 1500)}`, context);
  if (!verdict || verdict.action === "ok") return;

  if (verdict.action === "remove") {
    await message.delete().catch(() => undefined);
    const extra = await punish(ctx, message, `Breaks the rules (${verdict.category.replace("_", " ")})`, "ai");
    await postTo(ctx, "modLog", {
      embeds: [logEmbed(message, `🧠 AI removed: ${verdict.category}`, verdict.reason + extra, COLORS.red)],
      components: [reviewButtons(message, true)],
    });
  } else {
    await postTo(ctx, "modLog", {
      embeds: [logEmbed(message, `🧠 AI flag: ${verdict.category}`, verdict.reason, COLORS.sky)],
      components: [reviewButtons(message, false)],
    });
  }
}

function reviewButtons(message: Message, removed: boolean) {
  const id = `${message.channelId}:${message.id}:${message.author.id}`;
  return new ActionRowBuilder<ButtonBuilder>().addComponents(
    ...(removed ? [] : [new ButtonBuilder().setCustomId(`mod:delete:${id}`).setLabel("Delete + warn").setStyle(ButtonStyle.Danger)]),
    new ButtonBuilder().setCustomId(`mod:timeout:${id}`).setLabel("Timeout 1h").setStyle(ButtonStyle.Secondary),
    new ButtonBuilder().setCustomId(`mod:ok:${id}`).setLabel(removed ? "Was fine" : "It's fine").setStyle(ButtonStyle.Success),
  );
}

/** Staff pressing a button on an AI flag in mod-log. */
export async function handleReviewButton(ctx: Ctx, interaction: ButtonInteraction, action: string, channelId: string, messageId: string, userId: string) {
  if (!interaction.inCachedGuild() || !isStaffMember(ctx, interaction.member)) {
    await interaction.reply({ content: "Staff only.", flags: MessageFlags.Ephemeral });
    return;
  }
  let result: string;
  if (action === "delete") {
    const channel = interaction.guild.channels.cache.get(channelId);
    if (channel?.isTextBased()) await channel.messages.delete(messageId).catch(() => undefined);
    const { timeoutMinutes } = addWarning(ctx.store, userId, { at: Date.now(), reason: "Removed by staff after AI flag", by: interaction.user.id });
    if (timeoutMinutes) {
      const member = await interaction.guild.members.fetch(userId).catch(() => null);
      await member?.timeout(timeoutMinutes * 60_000, "Too many warnings").catch(() => undefined);
    }
    result = `🗑 Deleted and warned by ${interaction.user}`;
  } else if (action === "timeout") {
    const member = await interaction.guild.members.fetch(userId).catch(() => null);
    await member?.timeout(60 * 60_000, `AI flag, confirmed by ${interaction.user.username}`).catch(() => undefined);
    result = `⏳ Timed out 1h by ${interaction.user}`;
  } else {
    result = `✅ Marked fine by ${interaction.user}`;
  }
  await interaction.update({ content: result, components: [] });
}
