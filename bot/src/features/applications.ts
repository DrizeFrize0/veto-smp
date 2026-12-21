/**
 * Staff applications.
 * #apply has a button per position. Applying opens a form; the answers land in #applications
 * (staff only) with three buttons:
 *  - Interview: opens a private channel with the applicant and staff, like a ticket.
 *  - Accept (admins): gives the rank role (and Staff for Helper/Developer), DMs them. Rank sync
 *    then gives the same rank in game if their account is linked.
 *  - Deny: DMs them that they can apply again after the cooldown.
 */
import {
  ActionRowBuilder, ButtonBuilder, ButtonStyle, ChannelType, EmbedBuilder, MessageFlags, ModalBuilder,
  PermissionFlagsBits, TextInputBuilder, TextInputStyle,
  type ButtonInteraction, type ChatInputCommandInteraction, type GuildMember, type MessageCreateOptions,
  type ModalSubmitInteraction, type TextChannel,
} from "discord.js";
import { brandEmbed } from "../brand.js";
import type { Ctx } from "../context.js";
import { channelOf, postTo } from "../context.js";
import type { RoleKey } from "../setup/layout.js";
import type { Application, AppStatus, Position } from "../setup/state.js";

export const COOLDOWN_DAYS = 14;
const DAY = 24 * 60 * 60 * 1000;

export const POSITIONS: Record<Position, { label: string; emoji: string; role: RoleKey; staff: boolean; short: string; question: string }> = {
  helper: {
    label: "Helper", emoji: "🛟", role: "helper", staff: true, short: "A player's chest got robbed. What do you do?",
    question: "A new player says someone stole from their chest. What do you do, step by step?",
  },
  builder: {
    label: "Builder", emoji: "🧱", role: "builder", staff: false, short: "Links to builds you've made",
    question: "Link screenshots of builds you've made (Imgur or Discord links).",
  },
  dev: {
    label: "Developer", emoji: "💻", role: "dev", staff: true, short: "What have you coded? (links)",
    question: "What have you coded? Link GitHub or projects, and say what you'd build for Veto.",
  },
};

const isPosition = (p: string): p is Position => p in POSITIONS;

/** Null if they may apply now, else the reason. Pure so it can be tested. */
export function canApply(apps: { open: boolean; lastBy: Record<string, number>; items: Record<string, Application> },
  userId: string, now: number): string | null {
  if (!apps.open) return "Applications are closed right now. Watch #announcements for when they open.";
  const pending = Object.values(apps.items).some((a) => a.userId === userId && (a.status === "open" || a.status === "interview"));
  if (pending) return "You already have an application waiting. Staff will get back to you.";
  const last = apps.lastBy[userId];
  if (last !== undefined && now - last < COOLDOWN_DAYS * DAY) {
    const days = Math.ceil((last + COOLDOWN_DAYS * DAY - now) / DAY);
    return `You can apply again in ${days} day${days === 1 ? "" : "s"}.`;
  }
  return null;
}

export function applyPanel(open: boolean): MessageCreateOptions {
  const embed = brandEmbed().setTitle("📝 Join the Veto team").setDescription(
    (open ? "Applications are **open**." : "Applications are **closed** right now.") + "\n\n" +
      "🛟 **Helper**: answer questions, keep chat friendly. First step to Moderator.\n" +
      "🧱 **Builder**: build spawn, event arenas and season areas.\n" +
      "💻 **Developer**: work on the plugin, bot and website.\n\n" +
      `You need to be verified and active. One application every ${COOLDOWN_DAYS} days. Good answers are honest and specific. ` +
      "If we like it, you'll get a private interview channel.",
  );
  const row = new ActionRowBuilder<ButtonBuilder>().addComponents(
    (Object.entries(POSITIONS) as [Position, (typeof POSITIONS)[Position]][]).map(([key, p]) =>
      new ButtonBuilder().setCustomId(`apply:${key}`).setLabel(p.label).setEmoji(p.emoji)
        .setStyle(ButtonStyle.Primary).setDisabled(!open)),
  );
  return { embeds: [embed], components: [row] };
}

export async function showApplyModal(ctx: Ctx, interaction: ButtonInteraction, position: string) {
  if (!isPosition(position) || !interaction.inCachedGuild()) return;
  const member = ctx.store.role("member");
  if (member && !interaction.member.roles.cache.has(member)) {
    return void (await interaction.reply({ content: "Verify first in #verify.", flags: MessageFlags.Ephemeral }));
  }
  const problem = canApply(ctx.store.get().applications, interaction.user.id, Date.now());
  if (problem) return void (await interaction.reply({ content: problem, flags: MessageFlags.Ephemeral }));
  const p = POSITIONS[position];
  const input = (id: string, label: string, style: TextInputStyle, max: number, placeholder?: string) => {
    const t = new TextInputBuilder().setCustomId(id).setLabel(label).setStyle(style).setRequired(true).setMaxLength(max);
    if (placeholder) t.setPlaceholder(placeholder);
    return new ActionRowBuilder<TextInputBuilder>().addComponents(t);
  };
  await interaction.showModal(new ModalBuilder().setCustomId(`apply:submit:${position}`).setTitle(`${p.label} application`).addComponents(
    input("mc", "Minecraft name", TextInputStyle.Short, 16),
    input("age", "Age and time zone", TextInputStyle.Short, 40, "15, Amman (GMT+3)"),
    input("hours", "Hours a week you can help", TextInputStyle.Short, 40),
    input("why", "Why you? What makes you good for this?", TextInputStyle.Paragraph, 1000),
    input("question", p.short, TextInputStyle.Paragraph, 1000, p.question.slice(0, 100)),
  ));
}

function statusText(a: Application): string {
  switch (a.status) {
    case "open": return "🕓 Waiting for review";
    case "interview": return `🎙 Interviewing${a.interviewChannelId ? ` in <#${a.interviewChannelId}>` : ""}`;
    case "accepted": return `✅ Accepted by <@${a.decidedBy}>`;
    case "denied": return `❌ Denied by <@${a.decidedBy}>`;
  }
}

function reviewButtons(id: string, status: AppStatus, inInterview = false) {
  const done = status === "accepted" || status === "denied";
  const row = new ActionRowBuilder<ButtonBuilder>();
  if (!inInterview) {
    row.addComponents(new ButtonBuilder().setCustomId(`app:interview:${id}`).setLabel("Interview").setEmoji("🎙")
      .setStyle(ButtonStyle.Primary).setDisabled(done || status === "interview"));
  }
  row.addComponents(
    new ButtonBuilder().setCustomId(`app:accept:${id}`).setLabel("Accept").setEmoji("✅").setStyle(ButtonStyle.Success).setDisabled(done),
    new ButtonBuilder().setCustomId(`app:deny:${id}`).setLabel("Deny").setEmoji("✖").setStyle(ButtonStyle.Danger).setDisabled(done),
  );
  if (inInterview) {
    row.addComponents(new ButtonBuilder().setCustomId(`app:end:${id}`).setLabel("End interview").setEmoji("🔒").setStyle(ButtonStyle.Secondary));
  }
  return row;
}

export async function submitApplication(ctx: Ctx, interaction: ModalSubmitInteraction, position: string) {
  if (!isPosition(position) || !interaction.inCachedGuild()) return;
  const now = Date.now();
  const problem = canApply(ctx.store.get().applications, interaction.user.id, now);
  if (problem) return void (await interaction.reply({ content: problem, flags: MessageFlags.Ephemeral }));
  const field = (id: string) => interaction.fields.getTextInputValue(id).trim();
  let id = "";
  ctx.store.update((s) => {
    id = String(++s.applications.counter);
    s.applications.lastBy[interaction.user.id] = now;
    s.applications.items[id] = { userId: interaction.user.id, position, status: "open", at: now };
  });
  const p = POSITIONS[position];
  const linked = await ctx.api.findByDiscord(interaction.user.id).catch(() => null);
  const embed = brandEmbed()
    .setTitle(`${p.emoji} ${p.label} application #${id}`)
    .setAuthor({ name: interaction.user.tag, iconURL: interaction.user.displayAvatarURL() })
    .addFields(
      { name: "Applicant", value: `${interaction.user}`, inline: true },
      { name: "Minecraft", value: `${field("mc")}${linked ? ` (linked: ${linked.name})` : " (not linked)"}`, inline: true },
      { name: "Age / time zone", value: field("age"), inline: true },
      { name: "Hours a week", value: field("hours"), inline: true },
      { name: "Account age", value: `<t:${Math.floor(interaction.user.createdTimestamp / 1000)}:R>`, inline: true },
      { name: "Why them", value: field("why").slice(0, 1024) },
      { name: p.question.slice(0, 256), value: field("question").slice(0, 1024) },
      { name: "Status", value: "🕓 Waiting for review" },
    ).setTimestamp(now);
  const sent = await postTo(ctx, "applications", { embeds: [embed], components: [reviewButtons(id, "open")] });
  if (sent) ctx.store.update((s) => { s.applications.items[id]!.messageId = sent.id; });
  await interaction.reply({
    content: `✅ Sent! Staff will read your ${p.label} application. If they want to talk, you'll get a private interview channel.`,
    flags: MessageFlags.Ephemeral,
  });
}

function isStaff(ctx: Ctx, member: GuildMember): boolean {
  const staff = ctx.store.role("staff");
  return (!!staff && member.roles.cache.has(staff)) || member.permissions.has(PermissionFlagsBits.ManageRoles);
}

/** Updates the review message's status line and buttons. */
async function refreshReview(ctx: Ctx, id: string) {
  const app = ctx.store.get().applications.items[id];
  if (!app?.messageId) return;
  const channel = await channelOf(ctx, "applications");
  if (!channel || !("messages" in channel)) return;
  const msg = await channel.messages.fetch(app.messageId).catch(() => null);
  if (!msg?.embeds[0]) return;
  const embed = EmbedBuilder.from(msg.embeds[0]);
  const fields = (embed.data.fields ?? []).map((f) => (f.name === "Status" ? { ...f, value: statusText(app) } : f));
  embed.setFields(fields);
  await msg.edit({ embeds: [embed], components: [reviewButtons(id, app.status)] }).catch(() => undefined);
}

const VIEW = [PermissionFlagsBits.ViewChannel, PermissionFlagsBits.SendMessages, PermissionFlagsBits.ReadMessageHistory,
  PermissionFlagsBits.AttachFiles, PermissionFlagsBits.EmbedLinks];

export async function handleAppButton(ctx: Ctx, interaction: ButtonInteraction, action: string, id: string) {
  if (!interaction.inCachedGuild()) return;
  const app = ctx.store.get().applications.items[id];
  if (!app) return void (await interaction.reply({ content: "That application is gone.", flags: MessageFlags.Ephemeral }));
  if (!isStaff(ctx, interaction.member)) {
    return void (await interaction.reply({ content: "Staff only.", flags: MessageFlags.Ephemeral }));
  }
  const p = POSITIONS[app.position];
  const guild = interaction.guild;

  if (action === "interview") {
    if (app.status !== "open") return void (await interaction.reply({ content: "Already being handled.", flags: MessageFlags.Ephemeral }));
    const categoryId = ctx.store.get().categories.tickets;
    const staffRole = ctx.store.role("staff");
    if (!categoryId || !staffRole) return void (await interaction.reply({ content: "Run /setup first.", flags: MessageFlags.Ephemeral }));
    await interaction.deferReply({ flags: MessageFlags.Ephemeral });
    const applicant = await guild.members.fetch(app.userId).catch(() => null);
    if (!applicant) return void (await interaction.editReply("They left the server."));
    const channel = await guild.channels.create({
      name: `interview-${applicant.user.username}`.toLowerCase().replace(/[^a-z0-9-]/g, "").slice(0, 90),
      type: ChannelType.GuildText,
      parent: categoryId,
      topic: `Interview for ${p.label} application #${id}`,
      permissionOverwrites: [
        { id: guild.roles.everyone.id, deny: [PermissionFlagsBits.ViewChannel] },
        { id: applicant.id, allow: VIEW },
        { id: staffRole, allow: [...VIEW, PermissionFlagsBits.ManageMessages] },
        { id: guild.members.me!.id, allow: [...VIEW, PermissionFlagsBits.ManageChannels] },
      ],
    });
    ctx.store.update((s) => {
      const a = s.applications.items[id]!;
      a.status = "interview";
      a.interviewChannelId = channel.id;
    });
    await channel.send({
      content: `${applicant} ${interaction.user}`,
      embeds: [brandEmbed().setTitle(`🎙 ${p.label} interview`).setDescription(
        `Hi ${applicant}! Staff liked your application and want to ask a few questions. ` +
          "Answer in your own words, take your time. Only you and staff can see this channel.",
      )],
      components: [reviewButtons(id, "interview", true)],
      allowedMentions: { users: [applicant.id, interaction.user.id] },
    });
    await refreshReview(ctx, id);
    await interaction.editReply(`Opened ${channel}.`);
    return;
  }

  if (action === "end") {
    const channelId = app.interviewChannelId;
    ctx.store.update((s) => {
      const a = s.applications.items[id]!;
      if (a.status === "interview") a.status = "open";
      delete a.interviewChannelId;
    });
    await refreshReview(ctx, id);
    await interaction.reply({ content: "Closing this interview in 5 seconds.", allowedMentions: { parse: [] } });
    const channel = channelId ? guild.channels.cache.get(channelId) : null;
    setTimeout(() => void channel?.delete(`Interview ended by ${interaction.user.tag}`).catch(() => undefined), 5000).unref();
    return;
  }

  if (action === "accept" || action === "deny") {
    if (app.status === "accepted" || app.status === "denied") {
      return void (await interaction.reply({ content: "Already decided.", flags: MessageFlags.Ephemeral }));
    }
    if (action === "accept" && !interaction.member.permissions.has(PermissionFlagsBits.ManageRoles)) {
      return void (await interaction.reply({ content: "Only admins can accept. Interview them, then ping an admin.", flags: MessageFlags.Ephemeral }));
    }
    await interaction.deferReply({ flags: MessageFlags.Ephemeral });
    const applicant = await guild.members.fetch(app.userId).catch(() => null);
    if (action === "accept" && !applicant) return void (await interaction.editReply("They left the server, so there's nobody to give the role to. Press Deny to close it."));
    if (action === "accept" && applicant) {
      const roles = [ctx.store.role(p.role), p.staff ? ctx.store.role("staff") : undefined].filter((r): r is string => !!r);
      const given = await applicant.roles.add(roles, `${p.label} application #${id} accepted by ${interaction.user.tag}`).then(() => true, () => false);
      if (!given) return void (await interaction.editReply("I couldn't give them the role, so nothing was decided. Drag the Veto bot role to the top in Server Settings → Roles, then press Accept again."));
    }
    ctx.store.update((s) => {
      const a = s.applications.items[id]!;
      a.status = action === "accept" ? "accepted" : "denied";
      a.decidedBy = interaction.user.id;
    });
    await refreshReview(ctx, id);
    const dm = action === "accept"
      ? `🎉 You're in! Your **${p.label}** application on Veto SMP was accepted. Link your Minecraft account with /link so your rank shows in game too.`
      : `Thanks for applying for **${p.label}** on Veto SMP. It's a no this time. You can apply again in ${COOLDOWN_DAYS} days.`;
    await applicant?.send(dm).catch(() => undefined);
    if (app.interviewChannelId) {
      const channel = guild.channels.cache.get(app.interviewChannelId) as TextChannel | undefined;
      await channel?.send({ content: action === "accept" ? `✅ Accepted by ${interaction.user}. Welcome to the team!` : `Decision made by ${interaction.user}. Thanks for your time.`, allowedMentions: { parse: [] } }).catch(() => undefined);
    }
    await postTo(ctx, "staffLog", `${action === "accept" ? "✅" : "❌"} ${p.label} application #${id} from <@${app.userId}> ${action === "accept" ? "accepted" : "denied"} by ${interaction.user}.`);
    await interaction.editReply(action === "accept" ? `Accepted. They got the ${p.label} role${p.staff ? " and Staff" : ""}.` : "Denied. They got a DM.");
  }
}

/** /applications open|close|status (admins). */
export async function handleApplicationsCommand(ctx: Ctx, interaction: ChatInputCommandInteraction) {
  const sub = interaction.options.getSubcommand();
  if (sub === "open" || sub === "close") {
    ctx.store.update((s) => { s.applications.open = sub === "open"; });
    const { publishPanel } = await import("../setup/panels.js");
    await publishPanel(ctx, "apply");
    await interaction.reply({ content: `Applications are now ${sub === "open" ? "open" : "closed"}.`, flags: MessageFlags.Ephemeral });
    return;
  }
  const items = Object.entries(ctx.store.get().applications.items).filter(([, a]) => a.status === "open" || a.status === "interview");
  await interaction.reply({
    content: `Applications are **${ctx.store.get().applications.open ? "open" : "closed"}**. Waiting: ${items.length}` +
      (items.length ? "\n" + items.map(([id, a]) => `#${id} ${POSITIONS[a.position].label} <@${a.userId}> ${statusText(a)}`).join("\n") : ""),
    flags: MessageFlags.Ephemeral,
    allowedMentions: { parse: [] },
  });
}
