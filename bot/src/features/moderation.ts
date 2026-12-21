/** /mc warn|kick|tempban|ban|unban from Discord, run in game through VetoCore, logged in mod-log. */
import { EmbedBuilder, MessageFlags, PermissionFlagsBits, type ChatInputCommandInteraction } from "discord.js";
import { COLORS } from "../brand.js";
import type { Ctx } from "../context.js";
import { postTo } from "../context.js";
import { escapeMarkdown } from "../format.js";
import { mayPunishInGame } from "../permissions.js";
import { VetoCoreError, type PunishAction } from "../vetocore.js";
import { rankBlock } from "./discordmod.js";

export const PUNISH_ACTIONS: PunishAction[] = ["warn", "kick", "tempban", "ban", "unban"];

export const PUNISH_ERRORS: Record<string, string> = {
  invalid_player: "That's not a valid Minecraft name (letters, numbers, _ only, max 16).",
  invalid_duration: "Duration must look like 30m, 12h, 7d, 2w or 1mo.",
  action_disabled: "That action is turned off in VetoCore's config.yml (punish.commands).",
  invalid_action: "Unknown action.",
  command_failed: "The server ran the command but it failed. Is the ban plugin installed?",
};

const VERB: Record<PunishAction, string> = { warn: "Warned", kick: "Kicked", tempban: "Temp-banned", ban: "Banned", unban: "Unbanned" };

export function isStaff(ctx: Ctx, interaction: ChatInputCommandInteraction): boolean {
  if (!interaction.inCachedGuild()) return false;
  const staff = ctx.store.role("staff");
  return interaction.member.permissions.has(PermissionFlagsBits.Administrator) || (!!staff && interaction.member.roles.cache.has(staff));
}

export async function handlePunish(ctx: Ctx, interaction: ChatInputCommandInteraction) {
  const action = interaction.options.getSubcommand() as PunishAction;
  if (!isStaff(ctx, interaction)) {
    await interaction.reply({ content: "Staff only.", flags: MessageFlags.Ephemeral });
    return;
  }
  if (!interaction.inCachedGuild()) return;
  const trialMod = ctx.store.role("trialMod");
  if (!mayPunishInGame(interaction.member, action, !!trialMod && interaction.member.roles.cache.has(trialMod))) {
    await interaction.reply({ content: "Your rank can't do that. Ask a Mod.", flags: MessageFlags.Ephemeral });
    return;
  }
  const player = interaction.options.getString("player", true).trim();
  const duration = interaction.options.getString("duration") ?? undefined;
  const reason = interaction.options.getString("reason") ?? undefined;
  const alsoDiscord = interaction.options.getBoolean("discord") ?? false;
  await interaction.deferReply({ flags: MessageFlags.Ephemeral });

  try {
    // The game runs this as the console, which ignores every "can't ban staff" rule there. So check ranks here.
    if (action !== "unban") {
      const known = await ctx.api.stats({ name: player });
      const owner = known ? await ctx.api.findByUuid(known.uuid) : null;
      const target = owner ? await interaction.guild.members.fetch(owner.discordId).catch(() => null) : null;
      const blocked = rankBlock(ctx, { member: interaction.member, guild: interaction.guild }, target);
      if (blocked) {
        await interaction.editReply(`❌ ${blocked}`);
        return;
      }
    }
    const result = await ctx.api.punish({ action, player, duration, reason, staff: interaction.user.username });
    if (!result.ok) {
      await interaction.editReply(`❌ ${PUNISH_ERRORS[result.error] ?? result.error}`);
      return;
    }
    let discordNote = "";
    if (alsoDiscord && action === "ban" && interaction.inCachedGuild()) {
      const profile = await ctx.api.stats({ name: player });
      const link = profile ? await ctx.api.findByUuid(profile.uuid) : null;
      if (link) {
        await interaction.guild.bans.create(link.discordId, { reason: `${reason ?? "Banned"} (by ${interaction.user.username})` });
        discordNote = `\nAlso banned their Discord <@${link.discordId}>.`;
      } else {
        discordNote = "\nThey have no linked Discord, so only the game ban applies.";
      }
    }
    const embed = new EmbedBuilder()
      .setColor(action === "unban" ? COLORS.green : action === "warn" ? COLORS.gold : COLORS.red)
      .setTitle(`${VERB[action]} ${escapeMarkdown(player)}`)
      .addFields(
        { name: "By", value: `${interaction.user}`, inline: true },
        ...(duration && action === "tempban" ? [{ name: "For", value: duration, inline: true }] : []),
        ...(reason ? [{ name: "Reason", value: reason.slice(0, 1000) }] : []),
      )
      .setTimestamp();
    await postTo(ctx, "modLog", { embeds: [embed] });
    await interaction.editReply(`✅ ${VERB[action]} **${escapeMarkdown(player)}** in game.${discordNote}`);
  } catch (error) {
    if (!(error instanceof VetoCoreError)) throw error;
    await interaction.editReply("🔴 The server is offline, so nothing happened. Try again when it's back.");
  }
}
