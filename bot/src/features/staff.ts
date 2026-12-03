/** Discord staff tools: /purge /timeout /untimeout /slowmode /lock /unlock /announce /dwarn /history /clearwarnings /automod */
import {
  ActionRowBuilder, ChannelType, EmbedBuilder, MessageFlags, ModalBuilder, PermissionFlagsBits, TextInputBuilder, TextInputStyle,
  type ChatInputCommandInteraction, type GuildMember, type ModalSubmitInteraction,
} from "discord.js";
import { COLORS, EMBED } from "../brand.js";
import type { Ctx } from "../context.js";
import { postTo } from "../context.js";
import { isStaffMember } from "./automod.js";
import { addWarning, clearWarnings, warningsOf } from "./warnings.js";

export const STAFF_COMMANDS = ["purge", "timeout", "untimeout", "slowmode", "lock", "unlock", "announce", "dwarn", "history", "clearwarnings", "automod"];

/** "10m" "2h" "1d" -> milliseconds; null if wrong. Discord allows up to 28 days. */
export function parseDuration(text: string): number | null {
  const match = /^(\d{1,4})\s*(s|m|h|d|w)$/i.exec(text.trim());
  if (!match) return null;
  const unit = { s: 1e3, m: 6e4, h: 36e5, d: 864e5, w: 6048e5 }[match[2]!.toLowerCase() as "s"]!;
  const ms = Number(match[1]) * unit;
  return ms > 0 && ms <= 28 * 864e5 ? ms : null;
}

async function modLog(ctx: Ctx, interaction: ChatInputCommandInteraction | ModalSubmitInteraction, title: string, fields: { name: string; value: string }[]) {
  await postTo(ctx, "modLog", {
    embeds: [new EmbedBuilder().setColor(COLORS.gold).setTitle(title).addFields({ name: "By", value: `${interaction.user}`, inline: true }, ...fields).setTimestamp()],
  });
}

function ephemeral(interaction: ChatInputCommandInteraction, content: string) {
  return interaction.deferred || interaction.replied
    ? interaction.editReply(content)
    : interaction.reply({ content, flags: MessageFlags.Ephemeral });
}

async function targetMember(interaction: ChatInputCommandInteraction): Promise<GuildMember | null> {
  const user = interaction.options.getUser("user", true);
  return interaction.guild!.members.fetch(user.id).catch(() => null);
}

export async function handleStaffCommand(ctx: Ctx, interaction: ChatInputCommandInteraction) {
  if (!interaction.inCachedGuild()) return;
  if (!isStaffMember(ctx, interaction.member)) return ephemeral(interaction, "Staff only.");
  const opts = interaction.options;
  const channel = interaction.channel;

  switch (interaction.commandName) {
    case "purge": {
      const amount = opts.getInteger("amount", true);
      const user = opts.getUser("user");
      const contains = opts.getString("contains")?.toLowerCase();
      if (!channel || channel.type !== ChannelType.GuildText) return ephemeral(interaction, "Only works in text channels.");
      await interaction.deferReply({ flags: MessageFlags.Ephemeral });
      const fetched = await channel.messages.fetch({ limit: 100 });
      const twoWeeks = Date.now() - 14 * 864e5 + 60_000;
      const targets = [...fetched.values()]
        .filter((m) => m.createdTimestamp > twoWeeks && !m.pinned)
        .filter((m) => !user || m.author.id === user.id)
        .filter((m) => !contains || m.content.toLowerCase().includes(contains))
        .slice(0, amount);
      const deleted = targets.length ? await channel.bulkDelete(targets, true) : new Map();
      await modLog(ctx, interaction, `🧹 Purged ${deleted.size} messages`, [{ name: "Channel", value: `${channel}` }, ...(user ? [{ name: "From", value: `${user}` }] : [])]);
      return ephemeral(interaction, `🧹 Deleted ${deleted.size} message${deleted.size === 1 ? "" : "s"}. (Discord can't bulk-delete messages older than 14 days.)`);
    }
    case "timeout": {
      const member = await targetMember(interaction);
      const ms = parseDuration(opts.getString("duration", true));
      const reason = opts.getString("reason") ?? "No reason given";
      if (!member) return ephemeral(interaction, "They're not in the server.");
      if (!ms) return ephemeral(interaction, "Duration like 10m, 2h, 1d (max 28d).");
      if (!member.moderatable || isStaffMember(ctx, member)) return ephemeral(interaction, "I can't time out that member (staff, or above my role).");
      await member.timeout(ms, `${reason} (by ${interaction.user.username})`);
      await modLog(ctx, interaction, `⏳ Timed out ${member.user.tag}`, [{ name: "For", value: opts.getString("duration", true) }, { name: "Reason", value: reason }]);
      return ephemeral(interaction, `⏳ ${member} is timed out.`);
    }
    case "untimeout": {
      const member = await targetMember(interaction);
      if (!member) return ephemeral(interaction, "They're not in the server.");
      await member.timeout(null, `by ${interaction.user.username}`);
      await modLog(ctx, interaction, `✅ Removed timeout from ${member.user.tag}`, []);
      return ephemeral(interaction, `✅ ${member} can talk again.`);
    }
    case "slowmode": {
      const seconds = opts.getInteger("seconds", true);
      if (!channel || channel.type !== ChannelType.GuildText) return ephemeral(interaction, "Only works in text channels.");
      await channel.setRateLimitPerUser(seconds, `by ${interaction.user.username}`);
      return ephemeral(interaction, seconds ? `🐢 Slowmode: one message every ${seconds}s.` : "Slowmode off.");
    }
    case "lock":
    case "unlock": {
      if (!channel || channel.type !== ChannelType.GuildText) return ephemeral(interaction, "Only works in text channels.");
      const lock = interaction.commandName === "lock";
      await channel.permissionOverwrites.edit(interaction.guild.roles.everyone, { SendMessages: lock ? false : null }, { reason: `by ${interaction.user.username}` });
      const reason = opts.getString("reason");
      await channel.send({ content: lock ? `🔒 Channel locked by staff.${reason ? ` ${reason}` : ""}` : "🔓 Channel unlocked.", allowedMentions: { parse: [] } });
      await modLog(ctx, interaction, `${lock ? "🔒 Locked" : "🔓 Unlocked"} #${channel.name}`, reason ? [{ name: "Reason", value: reason }] : []);
      return ephemeral(interaction, "Done. (/setup resets channel permissions, so it also unlocks everything.)");
    }
    case "announce": {
      const ping = opts.getString("ping") ?? "none";
      const modal = new ModalBuilder().setCustomId(`announce:${ping}`).setTitle("New announcement").addComponents(
        new ActionRowBuilder<TextInputBuilder>().addComponents(new TextInputBuilder().setCustomId("title").setLabel("Title").setStyle(TextInputStyle.Short).setMaxLength(200).setRequired(true)),
        new ActionRowBuilder<TextInputBuilder>().addComponents(new TextInputBuilder().setCustomId("body").setLabel("Message").setStyle(TextInputStyle.Paragraph).setMaxLength(3500).setRequired(true)),
      );
      return interaction.showModal(modal);
    }
    case "dwarn": {
      const user = opts.getUser("user", true);
      const reason = opts.getString("reason", true);
      const { recent, timeoutMinutes } = addWarning(ctx.store, user.id, { at: Date.now(), reason, by: interaction.user.id });
      const member = await interaction.guild.members.fetch(user.id).catch(() => null);
      if (timeoutMinutes && member?.moderatable) await member.timeout(timeoutMinutes * 60_000, `${recent} warnings in 24h`).catch(() => undefined);
      await user.send(`⚠️ You were warned on Veto SMP's Discord: **${reason}**`).catch(() => undefined);
      await modLog(ctx, interaction, `⚠️ Warned ${user.tag}`, [{ name: "Reason", value: reason }, { name: "Warnings in 24h", value: String(recent) }]);
      return ephemeral(interaction, `⚠️ Warned ${user} (${recent} in 24h${timeoutMinutes ? `, auto timeout ${timeoutMinutes} min` : ""}).`);
    }
    case "history": {
      const user = opts.getUser("user", true);
      const list = warningsOf(ctx.store, user.id);
      const lines = list.slice(-15).reverse().map((w) => `<t:${Math.floor(w.at / 1000)}:R> ${w.by === "automod" ? "🤖" : w.by === "ai" ? "🧠" : `<@${w.by}>`}: ${w.reason}`);
      return interaction.reply({
        embeds: [new EmbedBuilder().setColor(EMBED).setTitle(`History: ${user.tag}`).setDescription(lines.join("\n") || "Clean. No warnings in 30 days.").setFooter({ text: `${list.length} warning(s) in the last 30 days` })],
        flags: MessageFlags.Ephemeral, allowedMentions: { parse: [] },
      });
    }
    case "clearwarnings": {
      const user = opts.getUser("user", true);
      const removed = clearWarnings(ctx.store, user.id);
      await modLog(ctx, interaction, `🧽 Cleared ${removed} warnings for ${user.tag}`, []);
      return ephemeral(interaction, `Cleared ${removed} warning(s).`);
    }
    case "automod": {
      const sub = opts.getSubcommand();
      if (sub === "status") {
        const s = ctx.store.get().automod;
        const usage = ctx.ai.usage();
        return ephemeral(interaction,
          `**Automod:** ${s.enabled ? "on" : "off"}\n**AI moderation:** ${!ctx.ai.enabled ? "no API key in .env" : s.ai ? "on" : "off"} (${usage.used}/${usage.limit} calls today, ${usage.smartUsed}/${usage.smartLimit} double-checks)\n**Blocked words:** ${s.words.length ? s.words.map((w) => `||${w}||`).join(", ") : "none"}`);
      }
      if (sub === "toggle" || sub === "ai") {
        const on = opts.getBoolean("on", true);
        ctx.store.update((s) => { if (sub === "toggle") s.automod.enabled = on; else s.automod.ai = on; });
        return ephemeral(interaction, `${sub === "toggle" ? "Automod" : "AI moderation"} is now **${on ? "on" : "off"}**.`);
      }
      const word = opts.getString("word", true).trim().toLowerCase();
      ctx.store.update((s) => {
        s.automod.words = sub === "addword" ? [...new Set([...s.automod.words, word])] : s.automod.words.filter((w) => w !== word);
      });
      return ephemeral(interaction, sub === "addword" ? "Word blocked." : "Word unblocked.");
    }
  }
}

export async function handleAnnounceModal(ctx: Ctx, interaction: ModalSubmitInteraction, ping: string) {
  if (!interaction.inCachedGuild() || !isStaffMember(ctx, interaction.member)) return;
  const pingRoles: Record<string, string | undefined> = { events: ctx.store.role("pingEvents"), vote: ctx.store.role("pingVote"), devlog: ctx.store.role("pingDevlog") };
  const roleId = pingRoles[ping];
  const everyone = ping === "everyone" && interaction.member.permissions.has(PermissionFlagsBits.MentionEveryone);
  const embed = new EmbedBuilder().setColor(EMBED).setTitle(interaction.fields.getTextInputValue("title"))
    .setDescription(interaction.fields.getTextInputValue("body")).setFooter({ text: `— ${interaction.member.displayName}` }).setTimestamp();
  await postTo(ctx, "announcements", {
    content: everyone ? "@everyone" : roleId ? `<@&${roleId}>` : undefined,
    embeds: [embed],
    allowedMentions: { parse: everyone ? ["everyone"] : [], roles: roleId ? [roleId] : [] },
  });
  await interaction.reply({ content: "📣 Posted.", flags: MessageFlags.Ephemeral });
}
