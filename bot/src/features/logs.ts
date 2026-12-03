/** Server log: deleted and edited messages, joins and leaves, for staff. */
import { EmbedBuilder, type GuildMember, type Message, type PartialGuildMember, type PartialMessage } from "discord.js";
import { COLORS } from "../brand.js";
import type { Ctx } from "../context.js";
import { postTo } from "../context.js";

function skip(ctx: Ctx, message: Message | PartialMessage): boolean {
  return !message.inGuild() || message.guildId !== ctx.config.guildId || !!message.author?.bot
    || message.channelId === ctx.store.channel("serverLog") || message.channelId === ctx.store.channel("modLog");
}

export async function onMessageDelete(ctx: Ctx, message: Message | PartialMessage) {
  if (skip(ctx, message) || !message.content) return; // uncached messages have no content to show
  await postTo(ctx, "serverLog", {
    embeds: [new EmbedBuilder().setColor(COLORS.red).setTitle("🗑 Message deleted")
      .setDescription(message.content.slice(0, 2000))
      .addFields({ name: "By", value: `${message.author}`, inline: true }, { name: "In", value: `${message.channel}`, inline: true }).setTimestamp()],
  });
}

export async function onMessageUpdate(ctx: Ctx, before: Message | PartialMessage, after: Message | PartialMessage) {
  if (skip(ctx, after) || !before.content || before.content === after.content) return;
  await postTo(ctx, "serverLog", {
    embeds: [new EmbedBuilder().setColor(COLORS.sky).setTitle("✏️ Message edited").setURL(after.url)
      .addFields(
        { name: "Before", value: before.content.slice(0, 1000) },
        { name: "After", value: (after.content ?? "").slice(0, 1000) || "*(empty)*" },
        { name: "By", value: `${after.author}`, inline: true }, { name: "In", value: `${after.channel}`, inline: true },
      ).setTimestamp()],
  });
}

export async function onMemberLog(ctx: Ctx, member: GuildMember | PartialGuildMember, joined: boolean) {
  if (member.guild.id !== ctx.config.guildId) return;
  const age = Math.floor((Date.now() - member.user.createdTimestamp) / 864e5);
  await postTo(ctx, "serverLog", {
    embeds: [new EmbedBuilder().setColor(joined ? COLORS.green : COLORS.tile)
      .setAuthor({ name: member.user.tag, iconURL: member.user.displayAvatarURL() })
      .setTitle(joined ? "📥 Joined" : "📤 Left")
      .setDescription(`${member.user}${joined ? `\nAccount age: **${age} days**${age < 7 ? " ⚠️ new account" : ""}` : ""}`)
      .setTimestamp()],
  });
}
