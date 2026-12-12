/** Giveaways: a message with an Enter button, ends by itself, picks random winners, can reroll. */
import { ActionRowBuilder, ButtonBuilder, ButtonStyle, EmbedBuilder, MessageFlags, type ButtonInteraction, type MessageCreateOptions } from "discord.js";
import { COLORS, brandFooter } from "../brand.js";
import type { Ctx } from "../context.js";
import type { Giveaway } from "../setup/state.js";

/** Picks up to `count` different winners. Pure (random is passed in) so it's tested. */
export function pickWinners(entrants: string[], count: number, random = Math.random): string[] {
  const pool = [...new Set(entrants)];
  const winners: string[] = [];
  while (winners.length < count && pool.length) winners.push(pool.splice(Math.floor(random() * pool.length), 1)[0]!);
  return winners;
}

export function renderGiveaway(g: Giveaway): MessageCreateOptions {
  const ends = Math.floor(g.endsAt / 1000);
  const embed = new EmbedBuilder()
    .setColor(g.ended ? COLORS.tile : COLORS.gold)
    .setTitle(`🎁 ${g.prize}`)
    .setDescription(g.ended
      ? `Ended <t:${ends}:R>\n**Winner${g.winners > 1 ? "s" : ""}:** ${g.winnerIds.length ? g.winnerIds.map((id) => `<@${id}>`).join(", ") : "nobody entered"}`
      : `Press **Enter** to join!\nEnds <t:${ends}:R> (<t:${ends}:f>)\n**${g.winners}** winner${g.winners > 1 ? "s" : ""}`)
    .setFooter(brandFooter(`${g.entrants.length} entr${g.entrants.length === 1 ? "y" : "ies"} · hosted by staff`));
  const button = new ButtonBuilder().setCustomId("giveaway:enter").setLabel(g.ended ? "Ended" : "Enter").setEmoji("🎉")
    .setStyle(ButtonStyle.Primary).setDisabled(g.ended);
  return { embeds: [embed], components: [new ActionRowBuilder<ButtonBuilder>().addComponents(button)] };
}

export async function startGiveaway(ctx: Ctx, channel: { send: (o: MessageCreateOptions) => Promise<{ id: string; channelId: string }> }, hostId: string, prize: string, ms: number, winners: number) {
  const g: Giveaway = { channelId: "", prize, winners, endsAt: Date.now() + ms, hostId, entrants: [], ended: false, winnerIds: [] };
  const sent = await channel.send({ ...renderGiveaway(g), allowedMentions: { parse: [] } });
  ctx.store.update((s) => { s.giveaways[sent.id] = { ...g, channelId: sent.channelId }; });
  return sent.id;
}

export async function handleEnter(ctx: Ctx, interaction: ButtonInteraction) {
  const g = ctx.store.get().giveaways[interaction.message.id];
  // endsAt check: the sweeper runs every 20s, so don't take late entries in that gap
  if (!g || g.ended || Date.now() >= g.endsAt) return void (await interaction.reply({ content: "This giveaway is over.", flags: MessageFlags.Ephemeral }));
  const inIt = g.entrants.includes(interaction.user.id);
  ctx.store.update((s) => {
    const entry = s.giveaways[interaction.message.id]!;
    entry.entrants = inIt ? entry.entrants.filter((id) => id !== interaction.user.id) : [...entry.entrants, interaction.user.id];
  });
  await interaction.update(renderGiveaway(ctx.store.get().giveaways[interaction.message.id]!) as never);
  await interaction.followUp({ content: inIt ? "You left the giveaway." : "🎉 You're in! Press again to leave.", flags: MessageFlags.Ephemeral });
}

/** Ends (or rerolls) a giveaway and announces the winners. Returns a short result. */
export async function endGiveaway(ctx: Ctx, messageId: string, reroll = false): Promise<string> {
  const g = ctx.store.get().giveaways[messageId];
  if (!g) return "❌ No giveaway with that message ID.";
  if (g.ended && !reroll) return "That giveaway already ended. Use reroll for new winners.";
  const pool = reroll ? g.entrants.filter((id) => !g.winnerIds.includes(id)) : g.entrants;
  // Rerolling with nobody left would wipe the current winners: keep them instead.
  if (reroll && !pool.length) return "Nobody else entered, so the winners stay the same.";
  const winnerIds = pickWinners(pool, g.winners);
  ctx.store.update((s) => { Object.assign(s.giveaways[messageId]!, { ended: true, winnerIds }); });
  const channel = await ctx.client.channels.fetch(g.channelId).catch(() => null);
  if (channel?.isTextBased() && "messages" in channel) {
    const message = await channel.messages.fetch(messageId).catch(() => null);
    await message?.edit(renderGiveaway(ctx.store.get().giveaways[messageId]!) as never).catch(() => undefined);
    if (channel.isSendable()) {
      await channel.send({
        content: winnerIds.length ? `🎉 ${reroll ? "New winner" : "Congrats"} ${winnerIds.map((id) => `<@${id}>`).join(", ")}! You won **${g.prize}**. Open a Help ticket to claim it.` : `Nobody entered **${g.prize}**. 😢`,
        allowedMentions: { users: winnerIds },
        reply: message ? { messageReference: messageId, failIfNotExists: false } : undefined,
      }).catch(() => undefined);
    }
  }
  return winnerIds.length ? `Winners: ${winnerIds.map((id) => `<@${id}>`).join(", ")}` : "Nobody entered.";
}

export function startGiveawaySweeper(ctx: Ctx) {
  const sweep = async () => {
    const now = Date.now();
    for (const [id, g] of Object.entries(ctx.store.get().giveaways)) {
      if (!g.ended && g.endsAt <= now) await endGiveaway(ctx, id);
      // forget giveaways 30 days after they end
      if (g.ended && now - g.endsAt > 30 * 864e5) ctx.store.update((s) => { delete s.giveaways[id]; });
    }
  };
  return setInterval(() => void sweep().catch((e) => console.warn("Giveaway sweep failed:", e)), 20_000);
}
