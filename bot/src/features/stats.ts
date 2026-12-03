import { EmbedBuilder, type ChatInputCommandInteraction } from "discord.js";
import { EMBED } from "../brand.js";
import type { Ctx } from "../context.js";
import { escapeMarkdown } from "../format.js";
import { VetoCoreError, type StatKey } from "../vetocore.js";

export const STAT_LABELS: Record<StatKey, string> = {
  playtime: "⏱ Playtime",
  deaths: "💀 Deaths",
  kills: "⚔ Mob kills",
  pvp: "🗡 Player kills",
  mined: "⛏ Blocks mined",
  walked: "👣 Distance walked",
};

/** "125" minutes -> "2h 5m"; km and counts get thousands separators. */
export function formatStat(stat: StatKey, value: number): string {
  if (stat === "playtime") {
    const days = Math.floor(value / 1440);
    const hours = Math.floor((value % 1440) / 60);
    const minutes = value % 60;
    return days > 0 ? `${days}d ${hours}h` : hours > 0 ? `${hours}h ${minutes}m` : `${minutes}m`;
  }
  const n = value.toLocaleString("en-US");
  return stat === "walked" ? `${n} km` : n;
}

const MEDALS = ["🥇", "🥈", "🥉"];

export function formatTop(stat: StatKey, entries: { name: string; value: number }[]): string {
  if (entries.length === 0) return "Nobody on the board yet. Go play!";
  return entries
    .map((e, i) => `${MEDALS[i] ?? `**${i + 1}.**`} ${escapeMarkdown(e.name)}: **${formatStat(stat, e.value)}**`)
    .join("\n");
}

export async function handleStats(ctx: Ctx, interaction: ChatInputCommandInteraction) {
  const name = interaction.options.getString("player");
  const user = interaction.options.getUser("user") ?? (name ? null : interaction.user);
  await interaction.deferReply();
  try {
    const profile = name ? await ctx.api.stats({ name }) : await ctx.api.stats({ discordId: user!.id });
    if (!profile) {
      await interaction.editReply(
        name ? `Never seen **${escapeMarkdown(name)}** on the server.`
          : user!.id === interaction.user.id ? "You're not linked yet. Link in the link-account channel, or use `/stats player:<name>`."
            : `${user} hasn't linked a Minecraft account.`,
      );
      return;
    }
    const embed = new EmbedBuilder()
      .setColor(EMBED)
      .setTitle(`${profile.founder ? "⭐ " : ""}${profile.name}`)
      .setThumbnail(`https://mc-heads.net/avatar/${profile.uuid}/64`)
      .addFields(
        (Object.keys(STAT_LABELS) as StatKey[]).map((k) => ({ name: STAT_LABELS[k], value: formatStat(k, profile.stats[k] ?? 0), inline: true })),
      )
      .setFooter({ text: profile.founder ? "Founder · updates every few minutes" : "Updates every few minutes" });
    await interaction.editReply({ embeds: [embed] });
  } catch (error) {
    if (!(error instanceof VetoCoreError)) throw error;
    await interaction.editReply("🔴 The server is offline, so stats can't be read right now.");
  }
}

export async function handleTop(ctx: Ctx, interaction: ChatInputCommandInteraction) {
  const stat = (interaction.options.getString("stat") ?? "playtime") as StatKey;
  await interaction.deferReply();
  try {
    const top = await ctx.api.top(stat, 10);
    const embed = new EmbedBuilder().setColor(EMBED).setTitle(`🏆 Top 10: ${STAT_LABELS[stat]}`)
      .setDescription(formatTop(stat, top.entries)).setFooter({ text: "Updates every few minutes" });
    await interaction.editReply({ embeds: [embed] });
  } catch (error) {
    if (!(error instanceof VetoCoreError)) throw error;
    await interaction.editReply({ content: "🔴 The server is offline." });
  }
}
