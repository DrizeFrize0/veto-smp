/**
 * The Town Hall in Discord (VetoCore 0.11 mayor system): one live panel with the mayor, the election, this month's
 * rules and rule ideas, with buttons to run, sign, vote, veto, suggest and recall. VetoCore checks every action and
 * its message goes straight back to the player, so the rules are the same as in game.
 */
import {
  ActionRowBuilder, ButtonBuilder, ButtonStyle, MessageFlags, ModalBuilder, StringSelectMenuBuilder, TextInputBuilder, TextInputStyle,
  type ButtonInteraction, type MessageCreateOptions, type ModalSubmitInteraction, type StringSelectMenuInteraction,
} from "discord.js";
import { COLORS, brandEmbed, brandFooter, withBanner } from "../brand.js";
import type { Ctx } from "../context.js";
import { postTo } from "../context.js";
import { defuseMentions, escapeMarkdown } from "../format.js";
import { upsertMessage } from "../setup/panels.js";
import { VetoCoreError, type TownAction, type TownResult, type TownState } from "../vetocore.js";
import { isStaffMember } from "./automod.js";

const PANEL = "townHall";
const CHANNEL = "vetoVote"; // the layout key kept its old name; the channel is 🏛・town-hall
const REFRESH_MS = 2 * 60_000;

function clean(text: unknown, max = 100): string {
  return defuseMentions(escapeMarkdown(String(text ?? ""))).slice(0, max);
}

const when = (ms: number | undefined) => (ms ? `<t:${Math.floor(ms / 1000)}:R>` : "soon");

export function renderTown(t: TownState): MessageCreateOptions {
  const e = t.election ?? {};
  const needed = e.signaturesNeeded ?? 5;
  const candidates = e.candidates ?? [];
  const embed = brandEmbed(COLORS.gold).setTitle("🏛 Town Hall").setFooter(brandFooter("in game: /mayor · /veto · /laws · /recall"));

  embed.addFields({
    name: "👑 Mayor",
    value: t.mayor
      ? `**${clean(t.mayor.name, 16)}**${(t.mayor.termsInRow ?? 1) > 1 ? ` (term ${t.mayor.termsInRow} in a row)` : ""}\n` +
        `✋ ${t.mayor.vetoesLeft ?? 0}/${t.mayor.vetoesMax ?? 2} vetoes left · 💰 auction tax ${t.mayor.taxPercent ?? 0}%`
      : "Nobody this month, so every new rule goes live.",
  });

  const phase = e.phase ?? "none";
  const head = phase === "signatures" ? `**Nominations** close ${when(e.endsAt)}. Need ${needed} signatures to make the ballot.`
    : phase === "voting" ? `**Voting** closes ${when(e.endsAt)}. The winner takes office on the 1st.`
    : `Nominations open ${when(e.endsAt)}.`;
  const shown = phase === "voting" ? candidates.filter((c) => c.qualified) : candidates;
  const lines = shown.slice(0, 10).map((c) => `• **${clean(c.name, 16)}** "${clean(c.slogan, 60)}" · ` +
    (phase === "voting" ? `${c.votes ?? 0} votes` : `${c.signatures ?? 0}/${needed} signatures`));
  embed.addFields({ name: "🗳 Election", value: [head, ...lines].join("\n").slice(0, 1024) });

  const rules = t.rules ?? [];
  const ruleLines = rules.map((r) => {
    const icon = r.kind === "bad" ? "🔴" : "🟢";
    const name = clean(r.name, 40);
    const by = r.suggestedBy ? ` (idea by ${clean(r.suggestedBy, 16)})` : "";
    if (r.status === "vetoed") return `${icon} ~~${name}~~ · **vetoed**`;
    if (r.status === "upcoming") return `${icon} **${name}** · starts ${when(r.liveAt)} unless vetoed${by}\n  ${clean(r.description, 120)}`;
    return `${icon} **${name}** · in force${by}\n  ${clean(r.description, 120)}`;
  });
  embed.addFields({ name: "📜 This month's rules", value: (ruleLines.join("\n") || "None yet. A new rule drops every week.").slice(0, 1024) });

  const ideas = (t.suggestions ?? []).slice(0, 5);
  embed.addFields({
    name: "💡 Rule ideas (top one becomes a rule next month)",
    value: ideas.map((i) => `#${i.id} **${clean(i.name, 40)}** · ${i.votes ?? 0} votes · by ${clean(i.by, 16)}`).join("\n") || "No ideas up for votes yet. Suggest one!",
  });

  const r = t.recall;
  if (r?.active) {
    embed.addFields({
      name: "⚠ Recall",
      value: r.phase === "voting"
        ? `Vote to remove the mayor closes ${when(r.endsAt)}: **${r.yes ?? 0} yes / ${r.no ?? 0} no** (needs ${r.yesPercent ?? 60}% yes).`
        : `Petition: ${r.signatures ?? 0}/${r.needed ?? 10} signatures, ends ${when(r.endsAt)}.`,
    });
  }

  const row1 = new ActionRowBuilder<ButtonBuilder>();
  if (phase === "signatures") {
    row1.addComponents(new ButtonBuilder().setCustomId("town:run").setStyle(ButtonStyle.Success).setLabel("Run for mayor").setEmoji("🏃"));
    if (candidates.length) row1.addComponents(new ButtonBuilder().setCustomId("town:sign").setStyle(ButtonStyle.Primary).setLabel("Sign a nomination").setEmoji("✍"));
  }
  if (phase === "voting" && shown.length) {
    row1.addComponents(new ButtonBuilder().setCustomId("town:vote").setStyle(ButtonStyle.Success).setLabel("Vote for mayor").setEmoji("🗳"));
  }
  if (t.mayor && rules.some((x) => x.status === "upcoming")) {
    row1.addComponents(new ButtonBuilder().setCustomId("town:veto").setStyle(ButtonStyle.Danger).setLabel("Veto (mayor)").setEmoji("✋"));
  }
  const row2 = new ActionRowBuilder<ButtonBuilder>().addComponents(
    new ButtonBuilder().setCustomId("town:suggest").setStyle(ButtonStyle.Secondary).setLabel("Suggest a rule").setEmoji("💡"),
  );
  if (ideas.length) row2.addComponents(new ButtonBuilder().setCustomId("town:ideas").setStyle(ButtonStyle.Secondary).setLabel("Vote on ideas").setEmoji("👍"));
  if (t.mayor) {
    if (r?.active && r.phase === "voting") {
      row2.addComponents(
        new ButtonBuilder().setCustomId("town:recall-yes").setStyle(ButtonStyle.Danger).setLabel("Recall: remove").setEmoji("⚠"),
        new ButtonBuilder().setCustomId("town:recall-no").setStyle(ButtonStyle.Secondary).setLabel("Recall: keep"),
      );
    } else {
      row2.addComponents(new ButtonBuilder().setCustomId("town:recall").setStyle(ButtonStyle.Secondary).setLabel(r?.active ? "Sign the recall" : "Start a recall").setEmoji("⚠"));
    }
  }
  return { embeds: [embed], components: row1.components.length ? [row1, row2] : [row2] };
}

export async function refreshTown(ctx: Ctx): Promise<TownState | null> {
  const town = await ctx.api.town().catch(() => null);
  if (town) await upsertMessage(ctx, PANEL, CHANNEL, withBanner("town-hall", COLORS.gold, renderTown(town)));
  return town;
}

export function startTownLoop(ctx: Ctx) {
  const tick = () => void refreshTown(ctx).catch((e) => console.warn("Town Hall refresh failed:", (e as Error).message));
  tick();
  setInterval(tick, REFRESH_MS).unref();
}

// ---- News from the game --------------------------------------------------------------------------

/** A town_* event from VetoCore: the line for #town-hall, whether to ping, and for idea events, the staff card. */
export function formatTownEvent(type: string, d: Record<string, unknown>): { text: string; ping: boolean } | null {
  const name = clean(d.name, 40);
  switch (type) {
    case "town_rule_announced":
      return { ping: true, text: `📜 **New rule: ${name}** (${d.kind === "bad" ? "🔴 bad" : "🟢 good"})\n${clean(d.description, 200)}\n` +
        `It starts ${when(Number(d.liveAt))} unless the mayor vetoes it.${d.suggestedBy ? ` Idea by ${clean(d.suggestedBy, 16)}.` : ""}` };
    case "town_rule_live":
      return { ping: false, text: `⚖ **${name}** is now in force until the end of the month.` };
    case "town_rule_vetoed":
      return { ping: true, text: `✋ **Mayor ${clean(d.mayor, 16)} vetoed ${name}!** ${Number(d.vetoesLeft)} veto${Number(d.vetoesLeft) === 1 ? "" : "es"} left this month.` };
    case "town_rules_expired":
      return { ping: false, text: "🗓 New month: last month's rules are over." };
    case "town_nominations_open":
      return { ping: true, text: `🗳 **Mayor nominations are open!** Run for mayor with the button below or \`/mayor run <slogan>\` in game. ` +
        `You need ${Number(d.signaturesNeeded) || 5} signatures. Nominations close ${when(Number(d.endsAt))}.` };
    case "town_voting_open": {
      const list = Array.isArray(d.candidates) ? d.candidates as { name?: string; slogan?: string }[] : [];
      return { ping: true, text: list.length
        ? `🗳 **Voting for mayor is open** until ${when(Number(d.endsAt))}!\n` + list.map((c) => `• **${clean(c.name, 16)}** "${clean(c.slogan, 60)}"`).join("\n")
        : "🗳 Voting is open, but nobody made the ballot. No mayor next month unless staff step in." };
    }
    case "town_candidate_running":
      return { ping: false, text: `🏃 **${name}** is running for mayor: "${clean(d.slogan, 60)}". Sign their nomination below!` };
    case "town_candidate_qualified":
      return { ping: false, text: `✅ **${name}** has enough signatures and is on the ballot.` };
    case "town_rally":
      return { ping: false, text: `📣 **RALLY · ${name}:** ${clean(d.message, 200)}` };
    case "town_mayor_elected": {
      if (d.appointed) return { ping: true, text: `👑 **${name}** was made mayor by staff.` };
      if (d.runnerUp) return { ping: true, text: `👑 **${name}**, runner-up of the last election, takes over as mayor!` };
      const results = Array.isArray(d.results) ? d.results as { name?: string; votes?: number }[] : [];
      return { ping: true, text: `👑 **${name} ${d.reelected ? "is re-elected" : "is the new Mayor of Veto"}** with ${Number(d.votes)} votes!` +
        (results.length > 1 ? "\n" + results.slice(0, 5).map((r, i) => `${i + 1}. ${clean(r.name, 16)}: ${Number(r.votes)}`).join("\n") : "") };
    }
    case "town_no_mayor":
      return { ping: false, text: "Nobody won the election. Veto has **no mayor** this month, so every new rule goes live." };
    case "town_mayor_left":
      return d.why === "recalled" ? { ping: false, text: `⚠ **${name} has been recalled** by the people!` }
        : d.why === "term_end" ? { ping: false, text: `${name}'s term as mayor is over.` } : { ping: false, text: `${name} is no longer mayor.` };
    case "town_mayor_announce":
      return { ping: false, text: `👑 **Mayor ${name}:** ${clean(d.message, 300)}` };
    case "town_mayor_tax":
      return { ping: false, text: `💰 Mayor ${name} set the auction house tax to **${Number(d.percent)}%**.` };
    case "town_recall_started":
      return { ping: false, text: `⚠ **${clean(d.by, 16)}** started a recall petition against Mayor ${clean(d.mayor, 16)}. ` +
        `${Number(d.needed)} signatures by ${when(Number(d.endsAt))} start a recall vote.` };
    case "town_recall_voting":
      return { ping: true, text: `⚠ **Recall vote against Mayor ${clean(d.mayor, 16)} is open** until ${when(Number(d.endsAt))}! ${Number(d.yesPercent)}% yes removes them.` };
    case "town_recall_result":
      if (d.removed) return { ping: false, text: `The recall passed: ${Number(d.yes)} yes, ${Number(d.no)} no.` };
      if (d.why === "not_enough_signatures") return { ping: false, text: `The recall petition ran out of time (${Number(d.signatures)}/${Number(d.needed)}).` };
      return { ping: false, text: `The mayor survives the recall: ${Number(d.yes)} yes, ${Number(d.no)} no.` };
    case "town_suggestion_approved":
      return { ping: false, text: `💡 Rule idea #${Number(d.id)} **${name}** by ${clean(d.by, 16)} is up for votes.` };
    default:
      return null;
  }
}

export async function onTownEvent(ctx: Ctx, type: string, d: Record<string, unknown>) {
  if (type === "town_suggestion_new") {
    await postIdeaForStaff(ctx, d);
    return;
  }
  const line = formatTownEvent(type, d);
  if (line) {
    const role = line.ping ? ctx.store.role("pingVote") : undefined;
    await postTo(ctx, CHANNEL, {
      content: role ? `<@&${role}>` : undefined,
      embeds: [brandEmbed(type === "town_rule_announced" && d.kind === "bad" ? COLORS.red : COLORS.gold).setDescription(line.text)],
      allowedMentions: { parse: [], roles: role ? [role] : [] },
    });
  }
  if (type === "town_mayor_elected") {
    await postTo(ctx, "announcements", { embeds: [brandEmbed(COLORS.gold).setDescription(line!.text)] });
  }
  await refreshTown(ctx).catch(() => undefined);
}

async function postIdeaForStaff(ctx: Ctx, d: Record<string, unknown>) {
  const id = Number(d.id);
  if (!Number.isInteger(id)) return;
  await postTo(ctx, "staffLog", {
    embeds: [brandEmbed(COLORS.sky).setTitle(`💡 Rule idea #${id}`).setDescription(
      `**${clean(d.name, 40)}**\n${clean(d.description, 200)}\n\nBy ${clean(d.by, 16)}. Approve it as a good or bad rule, or reject it.`)],
    components: [new ActionRowBuilder<ButtonBuilder>().addComponents(
      new ButtonBuilder().setCustomId(`townmod:good:${id}`).setStyle(ButtonStyle.Success).setLabel("Approve (good)"),
      new ButtonBuilder().setCustomId(`townmod:bad:${id}`).setStyle(ButtonStyle.Primary).setLabel("Approve (bad)"),
      new ButtonBuilder().setCustomId(`townmod:reject:${id}`).setStyle(ButtonStyle.Danger).setLabel("Reject"),
    )],
  });
}

// ---- Buttons, menus and forms --------------------------------------------------------------------

async function act(ctx: Ctx, userId: string, action: TownAction): Promise<string> {
  try {
    const result: TownResult = await ctx.api.townAction(userId, action);
    if (result.ok) void refreshTown(ctx).catch(() => undefined);
    return (result.ok ? "✅ " : "❌ ") + result.message;
  } catch (error) {
    if (!(error instanceof VetoCoreError)) throw error;
    return "The server is offline right now, so the town is closed. Try again soon.";
  }
}

export async function handleTownButton(ctx: Ctx, interaction: ButtonInteraction, what: string) {
  if (what === "run") {
    const modal = new ModalBuilder().setCustomId("townmodal:run").setTitle("Run for mayor").addComponents(
      new ActionRowBuilder<TextInputBuilder>().addComponents(new TextInputBuilder().setCustomId("slogan").setLabel("Your campaign slogan")
        .setStyle(TextInputStyle.Short).setMaxLength(60).setRequired(true).setPlaceholder("Diamonds for everyone!")));
    return interaction.showModal(modal);
  }
  if (what === "suggest") {
    const modal = new ModalBuilder().setCustomId("townmodal:suggest").setTitle("Suggest a rule").addComponents(
      new ActionRowBuilder<TextInputBuilder>().addComponents(new TextInputBuilder().setCustomId("name").setLabel("Rule name")
        .setStyle(TextInputStyle.Short).setMinLength(3).setMaxLength(40).setRequired(true).setPlaceholder("Pig Day")),
      new ActionRowBuilder<TextInputBuilder>().addComponents(new TextInputBuilder().setCustomId("description").setLabel("What it does")
        .setStyle(TextInputStyle.Paragraph).setMaxLength(140).setRequired(true).setPlaceholder("Pigs drop double food for the month")));
    return interaction.showModal(modal);
  }
  await interaction.deferReply({ flags: MessageFlags.Ephemeral });
  if (what === "recall") return interaction.editReply(await act(ctx, interaction.user.id, { action: "recall-sign" }));
  if (what === "recall-yes" || what === "recall-no") {
    return interaction.editReply(await act(ctx, interaction.user.id, { action: "recall-vote", yes: what === "recall-yes" }));
  }
  const town = await ctx.api.town().catch(() => null);
  if (!town) return interaction.editReply("The server is offline right now, so the town is closed. Try again soon.");
  const menu = new StringSelectMenuBuilder().setMinValues(1).setMaxValues(1);
  if (what === "sign" || what === "vote") {
    const list = (town.election?.candidates ?? []).filter((c) => what === "sign" || c.qualified).slice(0, 25);
    if (!list.length) return interaction.editReply("Nobody to pick right now.");
    menu.setCustomId(`townsel:${what}`).setPlaceholder(what === "sign" ? "Sign whose nomination?" : "Who should be mayor?")
      .addOptions(list.map((c) => ({ label: c.name.slice(0, 100), value: c.name.slice(0, 100), description: (c.slogan || " ").slice(0, 100) })));
  } else if (what === "veto") {
    const list = (town.rules ?? []).filter((r) => r.status === "upcoming" && r.id).slice(0, 25);
    if (!list.length) return interaction.editReply("No rule is waiting for a veto right now.");
    menu.setCustomId("townsel:veto").setPlaceholder("Veto which rule? (mayor only)")
      .addOptions(list.map((r) => ({ label: r.name.slice(0, 100), value: r.id!.slice(0, 100), description: (r.description || " ").slice(0, 100) })));
  } else if (what === "ideas") {
    const list = (town.suggestions ?? []).slice(0, 25);
    if (!list.length) return interaction.editReply("No ideas up for votes yet.");
    menu.setCustomId("townsel:idea").setPlaceholder("Vote for an idea (pick again to take it back)")
      .addOptions(list.map((i) => ({ label: `#${i.id} ${i.name}`.slice(0, 100), value: String(i.id), description: `${i.votes ?? 0} votes · ${i.description ?? ""}`.slice(0, 100) })));
  } else {
    return interaction.editReply("Unknown button.");
  }
  return interaction.editReply({ components: [new ActionRowBuilder<StringSelectMenuBuilder>().addComponents(menu)] });
}

export async function handleTownSelect(ctx: Ctx, interaction: StringSelectMenuInteraction, what: string) {
  await interaction.deferUpdate();
  const value = interaction.values[0] ?? "";
  const action: TownAction | null = what === "sign" ? { action: "sign", candidate: value }
    : what === "vote" ? { action: "vote", candidate: value }
    : what === "veto" ? { action: "veto", rule: value }
    : what === "idea" ? { action: "suggestion-vote", id: Number(value) }
    : null;
  if (!action) return;
  await interaction.editReply({ content: await act(ctx, interaction.user.id, action), components: [] });
}

export async function handleTownModal(ctx: Ctx, interaction: ModalSubmitInteraction, what: string) {
  await interaction.deferReply({ flags: MessageFlags.Ephemeral });
  const action: TownAction = what === "run"
    ? { action: "run", slogan: interaction.fields.getTextInputValue("slogan") }
    : { action: "suggest", name: interaction.fields.getTextInputValue("name"), description: interaction.fields.getTextInputValue("description") };
  await interaction.editReply(await act(ctx, interaction.user.id, action));
}

export async function handleIdeaModeration(ctx: Ctx, interaction: ButtonInteraction, verdict: string, id: number) {
  if (!interaction.inCachedGuild() || !isStaffMember(ctx, interaction.member)) {
    return interaction.reply({ content: "Only staff can do that.", flags: MessageFlags.Ephemeral });
  }
  await interaction.deferUpdate();
  try {
    const result = await ctx.api.moderateIdea(id, verdict !== "reject", verdict === "bad" ? "bad" : "good", interaction.member.displayName);
    const note = result.ok ? `${verdict === "reject" ? "❌ Rejected" : `✅ Approved as ${verdict}`} by ${clean(interaction.member.displayName, 32)}` : `⚠ ${result.message}`;
    await interaction.editReply({ content: note, components: [] });
  } catch (error) {
    if (!(error instanceof VetoCoreError)) throw error;
    await interaction.followUp({ content: "The server is offline, try again soon.", flags: MessageFlags.Ephemeral });
  }
}
