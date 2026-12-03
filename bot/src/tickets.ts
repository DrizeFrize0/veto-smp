/**
 * Tickets: Help, Report a player, Bug, Appeal.
 * Each opens a private numbered channel in the hidden TICKETS category for the player and Staff.
 * Staff can claim, add people, and close. Closed tickets get a transcript (+ AI summary) in ticket-logs,
 * and a copy is DMed to the player. Quiet tickets close themselves after 3 days.
 */
import {
  ActionRowBuilder, AttachmentBuilder, ButtonBuilder, ButtonStyle, ChannelType, EmbedBuilder, MessageFlags, ModalBuilder,
  PermissionFlagsBits, TextInputBuilder, TextInputStyle,
  type ButtonInteraction, type ChatInputCommandInteraction, type Guild, type GuildMember, type ModalSubmitInteraction, type TextChannel,
} from "discord.js";
import { EMBED } from "./brand.js";
import type { Ctx } from "./context.js";
import { guildOf, postTo } from "./context.js";

export const TICKET_KINDS = ["help", "report", "bug", "appeal"] as const;
export type TicketKind = (typeof TICKET_KINDS)[number];

const LABELS: Record<TicketKind, { title: string; emoji: string; button: string }> = {
  help: { title: "Help request", emoji: "🛟", button: "Get help" },
  report: { title: "Player report", emoji: "🚩", button: "Report a player" },
  bug: { title: "Bug report", emoji: "🐛", button: "Report a bug" },
  appeal: { title: "Appeal", emoji: "⚖️", button: "Appeal" },
};

const QUIET_WARN = 48 * 3600_000; // warn after 2 days without messages
const QUIET_CLOSE = 24 * 3600_000; // close 1 day after the warning

/** Ticket channels store their owner in the topic: "ticket:<kind>:<userId>". */
export function ticketTopic(kind: TicketKind, userId: string): string {
  return `ticket:${kind}:${userId}`;
}

export function parseTicketTopic(topic: string | null | undefined): { kind: TicketKind; userId: string } | null {
  const match = /^ticket:(help|report|bug|appeal):(\d{17,20})$/.exec(topic ?? "");
  return match ? { kind: match[1] as TicketKind, userId: match[2]! } : null;
}

/** "help-0007" */
export function ticketChannelName(kind: TicketKind, number: number): string {
  return `${kind}-${String(number).padStart(4, "0")}`;
}

export function panelButtons() {
  return new ActionRowBuilder<ButtonBuilder>().addComponents(
    TICKET_KINDS.map((kind) =>
      new ButtonBuilder().setCustomId(`ticket:open:${kind}`).setLabel(LABELS[kind].button).setEmoji(LABELS[kind].emoji)
        .setStyle(kind === "help" ? ButtonStyle.Primary : ButtonStyle.Secondary),
    ),
  );
}

export async function showTicketModal(interaction: ButtonInteraction, kind: TicketKind) {
  const modal = new ModalBuilder().setCustomId(`ticket:submit:${kind}`).setTitle(LABELS[kind].title);
  const field = (id: string, label: string, style: TextInputStyle, max: number, required = true) =>
    new ActionRowBuilder<TextInputBuilder>().addComponents(
      new TextInputBuilder().setCustomId(id).setLabel(label).setStyle(style).setMaxLength(max).setRequired(required),
    );
  const name = field("mcname", "Your Minecraft name", TextInputStyle.Short, 16, kind === "appeal");
  switch (kind) {
    case "appeal":
      modal.addComponents(name, field("punishment", "What punishment? (ban, mute, warn)", TextInputStyle.Short, 100),
        field("reason", "Why should it be lifted?", TextInputStyle.Paragraph, 1500));
      break;
    case "report":
      modal.addComponents(name, field("target", "Who are you reporting?", TextInputStyle.Short, 32),
        field("reason", "What happened? Where and when?", TextInputStyle.Paragraph, 1500),
        field("evidence", "Screenshots or video links (optional)", TextInputStyle.Short, 400, false));
      break;
    case "bug":
      modal.addComponents(name, field("reason", "What's broken? How do we see it?", TextInputStyle.Paragraph, 1500),
        field("coords", "Where? (coords or place, optional)", TextInputStyle.Short, 100, false));
      break;
    default:
      modal.addComponents(name, field("reason", "What do you need help with?", TextInputStyle.Paragraph, 1500));
  }
  await interaction.showModal(modal);
}

function openTickets(guild: Guild, categoryId: string): TextChannel[] {
  return [...guild.channels.cache.filter((c): c is TextChannel => c.type === ChannelType.GuildText && c.parentId === categoryId && !!parseTicketTopic(c.topic)).values()];
}

const OWNER_PERMS = [PermissionFlagsBits.ViewChannel, PermissionFlagsBits.SendMessages, PermissionFlagsBits.AttachFiles, PermissionFlagsBits.EmbedLinks, PermissionFlagsBits.ReadMessageHistory];

export async function createTicket(ctx: Ctx, interaction: ModalSubmitInteraction, kind: TicketKind) {
  if (!interaction.inCachedGuild()) return;
  const categoryId = ctx.store.get().categories.tickets;
  const staffRoleId = ctx.store.role("staff");
  if (!categoryId || !staffRoleId) {
    await interaction.reply({ content: "Tickets aren't set up yet. Ask an admin to run /setup.", flags: MessageFlags.Ephemeral });
    return;
  }
  await interaction.deferReply({ flags: MessageFlags.Ephemeral });
  const { guild, user } = interaction;

  const mine = openTickets(guild, categoryId).filter((c) => parseTicketTopic(c.topic)?.userId === user.id);
  const sameKind = mine.find((c) => parseTicketTopic(c.topic)?.kind === kind);
  if (sameKind) return void (await interaction.editReply(`You already have one open: ${sameKind}`));
  if (mine.length >= 3) return void (await interaction.editReply("You have 3 tickets open. Wait for one to close first."));

  let number = 0;
  ctx.store.update((s) => { number = ++s.tickets.counter; });
  const linked = await ctx.api.findByDiscord(user.id).catch(() => null);
  const answer = (id: string) => {
    try { return interaction.fields.getTextInputValue(id).trim(); } catch { return ""; }
  };

  const channel = await guild.channels.create({
    name: ticketChannelName(kind, number),
    type: ChannelType.GuildText,
    parent: categoryId,
    topic: ticketTopic(kind, user.id),
    permissionOverwrites: [
      { id: guild.roles.everyone.id, deny: [PermissionFlagsBits.ViewChannel] },
      { id: user.id, allow: OWNER_PERMS },
      { id: staffRoleId, allow: [...OWNER_PERMS, PermissionFlagsBits.ManageMessages] },
      { id: guild.members.me!.id, allow: [...OWNER_PERMS, PermissionFlagsBits.ManageChannels] },
    ],
  });

  const embed = new EmbedBuilder()
    .setColor(EMBED)
    .setTitle(`${LABELS[kind].emoji} ${LABELS[kind].title} #${number}`)
    .setAuthor({ name: user.tag, iconURL: user.displayAvatarURL() })
    .addFields(
      { name: "Minecraft name", value: answer("mcname") || "Not given", inline: true },
      { name: "Linked account", value: linked ? linked.name : "Not linked", inline: true },
    )
    .setTimestamp();
  if (kind === "appeal") embed.addFields({ name: "Punishment", value: answer("punishment") || "—" });
  if (kind === "report") embed.addFields({ name: "Reported player", value: answer("target") || "—" });
  embed.addFields({ name: "Details", value: answer("reason") || "—" });
  if (answer("evidence")) embed.addFields({ name: "Evidence", value: answer("evidence") });
  if (answer("coords")) embed.addFields({ name: "Where", value: answer("coords") });

  const buttons = new ActionRowBuilder<ButtonBuilder>().addComponents(
    new ButtonBuilder().setCustomId("ticket:claim").setLabel("Claim").setStyle(ButtonStyle.Primary).setEmoji("🙋"),
    new ButtonBuilder().setCustomId("ticket:close").setLabel("Close").setStyle(ButtonStyle.Danger).setEmoji("🔒"),
  );
  await channel.send({
    content: `${user} <@&${staffRoleId}>\n` + (kind === "appeal"
      ? "A staff member who didn't give the punishment will review this."
      : "Staff will be with you soon. Add any screenshots here."),
    embeds: [embed],
    components: [buttons],
    allowedMentions: { users: [user.id], roles: [staffRoleId] },
  });
  await interaction.editReply(`Opened ${channel}.`);
}

function isStaff(ctx: Ctx, member: GuildMember): boolean {
  const staff = ctx.store.role("staff");
  return (!!staff && member.roles.cache.has(staff)) || member.permissions.has(PermissionFlagsBits.ManageChannels);
}

function ticketOf(interaction: ButtonInteraction | ChatInputCommandInteraction) {
  const channel = interaction.channel;
  const info = channel?.type === ChannelType.GuildText ? parseTicketTopic(channel.topic) : null;
  return info && channel?.type === ChannelType.GuildText ? { channel, info } : null;
}

export async function claimTicket(ctx: Ctx, interaction: ButtonInteraction) {
  if (!interaction.inCachedGuild()) return;
  if (!isStaff(ctx, interaction.member)) {
    await interaction.reply({ content: "Only staff can claim tickets.", flags: MessageFlags.Ephemeral });
    return;
  }
  const row = new ActionRowBuilder<ButtonBuilder>().addComponents(
    new ButtonBuilder().setCustomId("ticket:claim").setLabel(`Claimed by ${interaction.member.displayName}`.slice(0, 80)).setStyle(ButtonStyle.Success).setDisabled(true),
    new ButtonBuilder().setCustomId("ticket:close").setLabel("Close").setStyle(ButtonStyle.Danger).setEmoji("🔒"),
  );
  await interaction.update({ components: [row] });
  await interaction.followUp({ content: `🙋 ${interaction.user} is handling this ticket.`, allowedMentions: { parse: [] } });
}

/** /ticket add|remove <user> */
export async function handleTicketCommand(ctx: Ctx, interaction: ChatInputCommandInteraction) {
  if (!interaction.inCachedGuild()) return;
  const ticket = ticketOf(interaction);
  if (!ticket) return void (await interaction.reply({ content: "Use this inside a ticket.", flags: MessageFlags.Ephemeral }));
  if (!isStaff(ctx, interaction.member)) return void (await interaction.reply({ content: "Staff only.", flags: MessageFlags.Ephemeral }));
  const user = interaction.options.getUser("user", true);
  if (interaction.options.getSubcommand() === "add") {
    await ticket.channel.permissionOverwrites.edit(user.id, { ViewChannel: true, SendMessages: true, AttachFiles: true, ReadMessageHistory: true });
    await interaction.reply({ content: `➕ Added ${user}.`, allowedMentions: { users: [user.id] } });
  } else {
    if (user.id === ticket.info.userId) return void (await interaction.reply({ content: "That's the ticket owner. Close the ticket instead.", flags: MessageFlags.Ephemeral }));
    await ticket.channel.permissionOverwrites.delete(user.id);
    await interaction.reply({ content: `➖ Removed ${user}.`, allowedMentions: { parse: [] } });
  }
}

async function transcriptOf(channel: TextChannel): Promise<string> {
  const all = [];
  let before: string | undefined;
  for (let page = 0; page < 5; page++) { // up to 500 messages
    const batch = await channel.messages.fetch({ limit: 100, before });
    if (batch.size === 0) break;
    all.push(...batch.values());
    before = batch.last()!.id;
  }
  return all.reverse().map((m) => {
    const embeds = m.embeds.map((e) => ` [${e.title ?? "embed"}: ${[e.description, ...e.fields.map((f) => `${f.name}: ${f.value}`)].filter(Boolean).join(" | ")}]`).join("");
    const files = m.attachments.map((a) => ` [file: ${a.url}]`).join("");
    return `[${m.createdAt.toISOString().slice(0, 16).replace("T", " ")}] ${m.author.tag}: ${m.content}${embeds}${files}`;
  }).join("\n");
}

/** Closes a ticket: transcript + summary to ticket-logs, copy to the player, delete the channel. */
async function doClose(ctx: Ctx, channel: TextChannel, info: { kind: TicketKind; userId: string }, closedBy: string, reason: string) {
  const transcript = await transcriptOf(channel).catch(() => "");
  const summary = transcript ? await ctx.ai.summarizeTicket(transcript) : null;
  const file = () => new AttachmentBuilder(Buffer.from(transcript, "utf8"), { name: `${channel.name}.txt` });
  const embed = new EmbedBuilder().setColor(EMBED).setTitle(`🔒 ${channel.name} closed`)
    .addFields(
      { name: "Opened by", value: `<@${info.userId}>`, inline: true },
      { name: "Closed by", value: closedBy, inline: true },
      { name: "Reason", value: reason.slice(0, 1000) },
      ...(summary ? [{ name: "🧠 Summary", value: summary.slice(0, 1000) }] : []),
    ).setTimestamp();
  await postTo(ctx, "ticketLogs", { embeds: [embed], files: [file()] });
  const owner = await ctx.client.users.fetch(info.userId).catch(() => null);
  await owner?.send({ content: `Your Veto SMP ticket **${channel.name}** was closed: ${reason}\nHere's a copy of the chat.`, files: [file()] }).catch(() => undefined);
  ctx.store.update((s) => { delete s.tickets.warned[channel.id]; });
  setTimeout(() => void channel.delete(`Ticket closed: ${reason}`).catch((e) => console.warn("Could not delete ticket:", e)), 5000);
}

export async function closeTicket(ctx: Ctx, interaction: ButtonInteraction | ChatInputCommandInteraction) {
  if (!interaction.inCachedGuild()) return;
  const ticket = ticketOf(interaction);
  if (!ticket) return void (await interaction.reply({ content: "This isn't a ticket channel.", flags: MessageFlags.Ephemeral }));
  if (interaction.user.id !== ticket.info.userId && !isStaff(ctx, interaction.member)) {
    return void (await interaction.reply({ content: "Only staff or the ticket owner can close this.", flags: MessageFlags.Ephemeral }));
  }
  const reason = (interaction.isChatInputCommand() ? interaction.options.getString("reason") : null) ?? "Resolved";
  await interaction.reply("🔒 Closing in 5 seconds… saving a transcript.");
  await doClose(ctx, ticket.channel, ticket.info, `${interaction.user}`, reason);
}

/** Every 30 min: warn quiet tickets, close ones that stayed quiet after the warning. */
export function startTicketSweeper(ctx: Ctx) {
  const sweep = async () => {
    const guild = guildOf(ctx);
    const categoryId = ctx.store.get().categories.tickets;
    if (!guild || !categoryId) return;
    const now = Date.now();
    for (const channel of openTickets(guild, categoryId)) {
      const info = parseTicketTopic(channel.topic)!;
      const last = (await channel.messages.fetch({ limit: 1 }).catch(() => null))?.first();
      const lastAt = last?.createdTimestamp ?? channel.createdTimestamp;
      const warnedAt = ctx.store.get().tickets.warned[channel.id];
      if (warnedAt && last?.author.id === ctx.client.user?.id && now - warnedAt > QUIET_CLOSE) {
        await doClose(ctx, channel, info, "Veto bot", "No reply for 3 days");
      } else if (!warnedAt && now - lastAt > QUIET_WARN) {
        await channel.send({ content: `<@${info.userId}> this ticket has been quiet for 2 days. It closes in 24 hours unless someone replies.`, allowedMentions: { users: [info.userId] } });
        ctx.store.update((s) => { s.tickets.warned[channel.id] = now; });
      } else if (warnedAt && last?.author.id !== ctx.client.user?.id) {
        ctx.store.update((s) => { delete s.tickets.warned[channel.id]; }); // someone replied: reset
      }
    }
  };
  return setInterval(() => void sweep().catch((e) => console.warn("Ticket sweep failed:", e)), 30 * 60_000);
}
