/** Discord staff slash commands. The moderation actions themselves live in discordmod.ts (shared with ! commands). */
import {
  ActionRowBuilder, ChannelType, EmbedBuilder, MessageFlags, ModalBuilder, PermissionFlagsBits, TextInputBuilder, TextInputStyle,
  type ChatInputCommandInteraction, type GuildMember, type ModalSubmitInteraction,
} from "discord.js";
import { COLORS, brandEmbed, brandFooter } from "../brand.js";
import type { Ctx } from "../context.js";
import { postTo } from "../context.js";
import { isStaffMember } from "./automod.js";
import * as mod from "./discordmod.js";
import { endGiveaway, startGiveaway } from "./giveaways.js";
import { clearWarnings, warningsOf } from "./warnings.js";

export const STAFF_COMMANDS = ["purge", "ban", "unban", "kick", "softban", "timeout", "untimeout", "warn", "slowmode", "lock", "unlock", "announce", "history", "clearwarnings", "automod", "say", "giveaway"];

export { parseDuration } from "./discordmod.js";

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
    case "ban":
    case "kick":
    case "softban":
    case "timeout":
    case "untimeout":
    case "warn":
    case "unban": {
      await interaction.deferReply({ flags: MessageFlags.Ephemeral });
      const actor = { member: interaction.member, guild: interaction.guild };
      const reason = opts.getString("reason") ?? "No reason given";
      const name = interaction.commandName;
      if (name === "unban") return ephemeral(interaction, await mod.unban(ctx, actor, opts.getString("user_id", true), reason));
      const user = opts.getUser("user", true);
      const result =
        name === "ban" ? await mod.ban(ctx, actor, user, reason, { duration: opts.getString("duration"), deleteDays: opts.getInteger("delete_days") ?? 0 })
          : name === "kick" ? await mod.kick(ctx, actor, user, reason)
            : name === "softban" ? await mod.softban(ctx, actor, user, reason)
              : name === "timeout" ? await mod.timeout(ctx, actor, user, opts.getString("duration", true), reason)
                : name === "untimeout" ? await mod.untimeout(ctx, actor, user)
                  : await mod.warn(ctx, actor, user, reason);
      return ephemeral(interaction, result);
    }
    case "say": {
      if (!channel?.isSendable()) return ephemeral(interaction, "Can't post here.");
      await channel.send({ content: opts.getString("text", true), allowedMentions: { parse: [] } });
      await modLog(ctx, interaction, "🗣 Used /say", [{ name: "Channel", value: `${channel}` }, { name: "Text", value: opts.getString("text", true).slice(0, 1000) }]);
      return ephemeral(interaction, "Sent.");
    }
    case "giveaway": {
      const sub = opts.getSubcommand();
      if (sub === "start") {
        const ms = mod.parseDuration(opts.getString("duration", true), 30);
        if (!ms) return ephemeral(interaction, "Duration like 1h, 1d, 7d (max 30d).");
        if (!channel?.isSendable()) return ephemeral(interaction, "Can't post here.");
        await startGiveaway(ctx, channel as never, interaction.user.id, opts.getString("prize", true), ms, opts.getInteger("winners") ?? 1);
        return ephemeral(interaction, "🎁 Giveaway started.");
      }
      return ephemeral(interaction, await endGiveaway(ctx, opts.getString("message_id", true), sub === "reroll"));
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
    case "history": {
      const user = opts.getUser("user", true);
      const list = warningsOf(ctx.store, user.id);
      const lines = list.slice(-15).reverse().map((w) => `<t:${Math.floor(w.at / 1000)}:R> ${w.by === "automod" ? "🤖" : w.by === "ai" ? "🧠" : `<@${w.by}>`}: ${w.reason}`);
      return interaction.reply({
        embeds: [brandEmbed().setTitle(`History: ${user.tag}`).setDescription(lines.join("\n") || "Clean. No warnings in 30 days.").setFooter({ text: `${list.length} warning(s) in the last 30 days` })],
        flags: MessageFlags.Ephemeral, allowedMentions: { parse: [] },
      });
    }
    case "clearwarnings": {
      const user = opts.getUser("user", true);
      if (user.id === interaction.user.id) return ephemeral(interaction, "Ask someone else to clear your own.");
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
  const embed = brandEmbed().setTitle(interaction.fields.getTextInputValue("title"))
    .setDescription(interaction.fields.getTextInputValue("body")).setFooter(brandFooter(`Posted by ${interaction.member.displayName}`)).setTimestamp();
  await postTo(ctx, "announcements", {
    content: everyone ? "@everyone" : roleId ? `<@&${roleId}>` : undefined,
    embeds: [embed],
    allowedMentions: { parse: everyone ? ["everyone"] : [], roles: roleId ? [roleId] : [] },
  });
  await interaction.reply({ content: "📣 Posted.", flags: MessageFlags.Ephemeral });
}
