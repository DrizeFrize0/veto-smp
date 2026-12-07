/** The Veto Vote in Discord: one message with a button per option, live tally, results when it closes. */
import { ActionRowBuilder, ButtonBuilder, ButtonStyle, EmbedBuilder, MessageFlags, type ButtonInteraction, type MessageCreateOptions } from "discord.js";
import { COLORS, EMBED, brandEmbed, brandFooter } from "../brand.js";
import type { Ctx } from "../context.js";
import { postTo } from "../context.js";
import { escapeMarkdown } from "../format.js";
import { upsertMessage } from "../setup/panels.js";
import { VetoCoreError } from "../vetocore.js";

const KEY = "vote";

/** "██████░░░░ 60%" */
export function bar(count: number, total: number, width = 10): string {
  const share = total > 0 ? count / total : 0;
  const filled = Math.round(share * width);
  return `${"█".repeat(filled)}${"░".repeat(width - filled)} ${Math.round(share * 100)}%`;
}

export function renderVote(options: string[], tally: number[], closed: { winner: string } | null): MessageCreateOptions {
  const total = tally.reduce((a, b) => a + b, 0);
  const lines = options.map((o, i) => `**${i + 1}. ${escapeMarkdown(o)}**\n${bar(tally[i] ?? 0, total)} · ${tally[i] ?? 0}`);
  const embed = brandEmbed(closed ? COLORS.gold : EMBED)
    .setTitle(closed ? `🏆 Veto Vote closed: ${closed.winner}` : "🗳 Veto Vote is open")
    .setDescription(
      (closed ? "This rule is on for the week.\n\n" : "Pick next week's server rule. Linked players only. You can change your vote.\n\n") +
        lines.join("\n\n"),
    )
    .setFooter(brandFooter(`${total} vote${total === 1 ? "" : "s"}${closed ? "" : " · also /veto in game"}`));
  if (closed) return { embeds: [embed], components: [] };
  const row = new ActionRowBuilder<ButtonBuilder>().addComponents(
    options.slice(0, 5).map((o, i) =>
      new ButtonBuilder().setCustomId(`vote:${i + 1}`).setStyle(ButtonStyle.Primary).setLabel(`${i + 1}. ${o}`.slice(0, 80)),
    ),
  );
  return { embeds: [embed], components: [row] };
}

export async function onVoteStart(ctx: Ctx, options: string[]) {
  ctx.store.update((s) => { delete s.messages[KEY]; }); // a new vote gets a new message
  const ping = ctx.store.role("pingVote");
  if (ping) await postTo(ctx, "vetoVote", { content: `<@&${ping}> a new Veto Vote is open!`, allowedMentions: { roles: [ping] } });
  await upsertMessage(ctx, KEY, "vetoVote", renderVote(options, options.map(() => 0), null));
}

export async function onVoteEnd(ctx: Ctx, options: string[], tally: number[], winner: string) {
  await upsertMessage(ctx, KEY, "vetoVote", renderVote(options, tally, { winner }));
  ctx.store.update((s) => { delete s.messages[KEY]; });
}

/** On startup: if a vote is open in game but has no Discord message yet, post one. */
export async function syncVote(ctx: Ctx) {
  const vote = await ctx.api.vote().catch(() => null);
  if (vote?.open) await upsertMessage(ctx, KEY, "vetoVote", renderVote(vote.options, vote.tally, null));
}

export async function handleVoteButton(ctx: Ctx, interaction: ButtonInteraction, option: number) {
  await interaction.deferReply({ flags: MessageFlags.Ephemeral });
  try {
    const result = await ctx.api.castVote(interaction.user.id, option);
    if (!result.ok) {
      const why = {
        not_linked: "Link your Minecraft account first (link-account channel), then vote.",
        no_vote: "This vote is already closed.",
        invalid_option: "That option doesn't exist anymore.",
      }[result.reason];
      await interaction.editReply(why);
      return;
    }
    if (result.vote.open) await interaction.message.edit(renderVote(result.vote.options, result.vote.tally, null) as never).catch(() => undefined);
    await interaction.editReply(result.previous && result.previous !== option
      ? `Changed your vote from ${result.previous} to **${option}**.`
      : `Voted for **${option}**. You can change it until the vote closes.`);
  } catch (error) {
    if (!(error instanceof VetoCoreError)) throw error;
    await interaction.editReply("The server is offline, so votes can't be counted right now.");
  }
}
