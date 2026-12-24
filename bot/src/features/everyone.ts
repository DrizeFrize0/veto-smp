/** Slash versions of the info and fun commands (/help /ping /rank /levels /userinfo /serverinfo /avatar /afk /poll) and admin /welcome /prefix. */
import { MessageFlags, type ChatInputCommandInteraction } from "discord.js";
import { brandEmbed } from "../brand.js";
import type { Ctx } from "../context.js";
import { COMMANDS, prefixHint } from "../prefix.js";
import { isStaffMember } from "./automod.js";
import { levelsEmbed, rankEmbed } from "./levels.js";
import { avatarEmbed, pollPayload, serverInfo, setAfk, userInfo } from "./utility.js";
import { handleWelcomeCommand } from "./welcome.js";

export const EVERYONE_COMMANDS = ["help", "ping", "rank", "levels", "userinfo", "serverinfo", "avatar", "afk", "poll", "welcome", "prefix"];

export async function handleEveryoneCommand(ctx: Ctx, interaction: ChatInputCommandInteraction) {
  if (!interaction.inCachedGuild()) return;
  const opts = interaction.options;
  const user = opts.getUser("user") ?? interaction.user;
  switch (interaction.commandName) {
    case "help": {
      const p = ctx.store.get().prefix;
      const staff = isStaffMember(ctx, interaction.member);
      const lines = Object.values(COMMANDS).filter((c) => staff || !c.staff).map((c) => `\`${p}${c.usage}\` ${c.help}${c.staff ? " 🛡" : ""}`);
      return interaction.reply({
        embeds: [brandEmbed().setTitle("Veto bot commands").setDescription(
          `Type them with **${p}** or use the / version. ${prefixHint(p)}\n\n${lines.join("\n")}\n\nAlso: /link, /unlink, /close${staff ? ", /mc (game punishments), /staff (ranks), /setup, /automod, /announce, /changelog, /ticket, /welcome, /prefix" : ""}`,
        )],
        flags: MessageFlags.Ephemeral,
      });
    }
    case "ping":
      return interaction.reply(`🏓 Pong! ${Math.round(ctx.client.ws.ping)} ms`);
    case "rank":
      return interaction.reply({ embeds: [rankEmbed(ctx, user)] });
    case "levels":
      return interaction.reply({ embeds: [levelsEmbed(ctx)], allowedMentions: { parse: [] } });
    case "userinfo":
      return interaction.reply({
        embeds: [userInfo(ctx, user, await interaction.guild.members.fetch(user.id).catch(() => null), isStaffMember(ctx, interaction.member))],
        allowedMentions: { parse: [] },
      });
    case "serverinfo":
      return interaction.reply({ embeds: [serverInfo(interaction.guild)] });
    case "avatar":
      return interaction.reply({ embeds: [avatarEmbed(user)] });
    case "afk": {
      const reason = opts.getString("reason") ?? "";
      setAfk(ctx, interaction.user.id, reason);
      return interaction.reply(`💤 ${interaction.user} is AFK${reason ? `: ${reason}` : ""}.`);
    }
    case "poll": {
      const answers = opts.getString("answers", true).split("|").map((a) => a.trim().slice(0, 55)).filter(Boolean);
      if (answers.length < 2 || answers.length > 10) return interaction.reply({ content: "Give 2-10 answers separated by |", flags: MessageFlags.Ephemeral });
      return interaction.reply(pollPayload(opts.getString("question", true), answers, opts.getInteger("hours") ?? 24) as never);
    }
    case "welcome": {
      const result = await handleWelcomeCommand(ctx, opts.getSubcommand(), { text: opts.getString("text"), on: opts.getBoolean("on") }, interaction.member);
      return interaction.reply(typeof result === "string" ? { content: result, flags: MessageFlags.Ephemeral } : { ...result, flags: MessageFlags.Ephemeral } as never);
    }
    case "prefix": {
      const prefix = opts.getString("prefix", true).trim();
      if (!prefix || /\s|[`@#]/.test(prefix)) return interaction.reply({ content: "No spaces, backticks, @ or #.", flags: MessageFlags.Ephemeral });
      ctx.store.update((s) => { s.prefix = prefix; });
      return interaction.reply({ content: `✅ Text commands now start with **${prefix}** (try \`${prefix}help\`). ${prefixHint(prefix)}`.trim(), flags: MessageFlags.Ephemeral });
    }
  }
}
