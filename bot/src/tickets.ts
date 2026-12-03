import {
  ActionRowBuilder,
  AttachmentBuilder,
  ButtonBuilder,
  ButtonStyle,
  ChannelType,
  EmbedBuilder,
  MessageFlags,
  ModalBuilder,
  PermissionFlagsBits,
  TextInputBuilder,
  TextInputStyle,
  type ButtonInteraction,
  type ChatInputCommandInteraction,
  type Guild,
  type GuildMember,
  type ModalSubmitInteraction,
  type TextChannel,
} from "discord.js";
import { EMBED } from "./brand.js";
import type { Ctx } from "./context.js";

export type TicketKind = "help" | "appeal";

const BRAND = EMBED;

/** Ticket channels store their owner in the topic: "ticket:<kind>:<userId>". */
export function ticketTopic(kind: TicketKind, userId: string): string {
  return `ticket:${kind}:${userId}`;
}

export function parseTicketTopic(topic: string | null | undefined): { kind: TicketKind; userId: string } | null {
  const match = /^ticket:(help|appeal):(\d{17,20})$/.exec(topic ?? "");
  return match ? { kind: match[1] as TicketKind, userId: match[2]! } : null;
}

/** Channel names: lowercase letters, numbers and dashes only. */
export function ticketChannelName(kind: TicketKind, username: string): string {
  const safe = username.toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/^-+|-+$/g, "").slice(0, 80);
  return `${kind}-${safe || "user"}`;
}

export async function showTicketModal(interaction: ButtonInteraction, kind: TicketKind) {
  const modal = new ModalBuilder().setCustomId(`ticket:submit:${kind}`);
  const field = (id: string, label: string, style: TextInputStyle, max: number, required = true) =>
    new ActionRowBuilder<TextInputBuilder>().addComponents(
      new TextInputBuilder().setCustomId(id).setLabel(label).setStyle(style).setMaxLength(max).setRequired(required),
    );
  if (kind === "appeal") {
    modal.setTitle("Appeal a punishment").addComponents(
      field("mcname", "Minecraft name", TextInputStyle.Short, 16),
      field("punishment", "What punishment? (ban, mute, warn)", TextInputStyle.Short, 100),
      field("reason", "Why should it be lifted?", TextInputStyle.Paragraph, 1500),
    );
  } else {
    modal.setTitle("Get help").addComponents(
      field("mcname", "Minecraft name", TextInputStyle.Short, 16, false),
      field("reason", "What do you need help with?", TextInputStyle.Paragraph, 1500),
    );
  }
  await interaction.showModal(modal);
}

function findOpenTicket(guild: Guild, categoryId: string, userId: string, kind: TicketKind): TextChannel | undefined {
  return guild.channels.cache.find(
    (c): c is TextChannel =>
      c.type === ChannelType.GuildText && c.parentId === categoryId && c.topic === ticketTopic(kind, userId),
  );
}

export async function createTicket(ctx: Ctx, interaction: ModalSubmitInteraction, kind: TicketKind) {
  if (!interaction.inCachedGuild()) return;
  const categoryId = ctx.store.get().categories.support;
  const staffRoleId = ctx.store.role("staff");
  if (!categoryId || !staffRoleId) {
    await interaction.reply({ content: "Tickets aren't set up yet. Ask an admin to run /setup.", flags: MessageFlags.Ephemeral });
    return;
  }
  await interaction.deferReply({ flags: MessageFlags.Ephemeral });
  const { guild, user } = interaction;

  const existing = findOpenTicket(guild, categoryId, user.id, kind);
  if (existing) {
    await interaction.editReply(`You already have one open: ${existing}`);
    return;
  }

  const linked = await ctx.api.findByDiscord(user.id).catch(() => null);
  const answer = (id: string) => interaction.fields.getTextInputValue(id).trim();

  const channel = await guild.channels.create({
    name: ticketChannelName(kind, user.username),
    type: ChannelType.GuildText,
    parent: categoryId,
    topic: ticketTopic(kind, user.id),
    permissionOverwrites: [
      { id: guild.roles.everyone.id, deny: [PermissionFlagsBits.ViewChannel] },
      {
        id: user.id,
        allow: [
          PermissionFlagsBits.ViewChannel,
          PermissionFlagsBits.SendMessages,
          PermissionFlagsBits.AttachFiles,
          PermissionFlagsBits.ReadMessageHistory,
        ],
      },
      {
        id: staffRoleId,
        allow: [
          PermissionFlagsBits.ViewChannel,
          PermissionFlagsBits.SendMessages,
          PermissionFlagsBits.ReadMessageHistory,
          PermissionFlagsBits.ManageMessages,
        ],
      },
      {
        id: guild.members.me!.id,
        allow: [PermissionFlagsBits.ViewChannel, PermissionFlagsBits.SendMessages, PermissionFlagsBits.ManageChannels],
      },
    ],
  });

  const embed = new EmbedBuilder()
    .setColor(BRAND)
    .setTitle(kind === "appeal" ? "Appeal" : "Help request")
    .setAuthor({ name: user.tag, iconURL: user.displayAvatarURL() })
    .addFields(
      { name: "Minecraft name", value: answer("mcname") || "Not given", inline: true },
      { name: "Linked account", value: linked ? linked.name : "Not linked", inline: true },
    )
    .setTimestamp();
  if (kind === "appeal") embed.addFields({ name: "Punishment", value: answer("punishment") });
  embed.addFields({ name: kind === "appeal" ? "Why it should be lifted" : "Details", value: answer("reason") });

  const close = new ActionRowBuilder<ButtonBuilder>().addComponents(
    new ButtonBuilder().setCustomId("ticket:close").setLabel("Close").setStyle(ButtonStyle.Danger).setEmoji("🔒"),
  );
  await channel.send({
    content: `${user} <@&${staffRoleId}>` + (kind === "appeal" ? "\nA staff member who didn't give the punishment will review this." : ""),
    embeds: [embed],
    components: [close],
    allowedMentions: { users: [user.id], roles: [staffRoleId] },
  });
  await interaction.editReply(`Opened ${channel}.`);
}

function canClose(member: GuildMember, ownerId: string, staffRoleId: string | undefined): boolean {
  return member.id === ownerId || (!!staffRoleId && member.roles.cache.has(staffRoleId)) ||
    member.permissions.has(PermissionFlagsBits.ManageChannels);
}

export async function closeTicket(ctx: Ctx, interaction: ButtonInteraction | ChatInputCommandInteraction) {
  if (!interaction.inCachedGuild()) return;
  const channel = interaction.channel;
  const info = channel?.type === ChannelType.GuildText ? parseTicketTopic(channel.topic) : null;
  if (!channel || channel.type !== ChannelType.GuildText || !info) {
    await interaction.reply({ content: "This isn't a ticket channel.", flags: MessageFlags.Ephemeral });
    return;
  }
  if (!canClose(interaction.member, info.userId, ctx.store.role("staff"))) {
    await interaction.reply({ content: "Only staff or the ticket owner can close this.", flags: MessageFlags.Ephemeral });
    return;
  }
  await interaction.reply("🔒 Closing in 5 seconds…");

  const staffLogId = ctx.store.channel("staffLog");
  if (staffLogId) {
    try {
      const messages = [...(await channel.messages.fetch({ limit: 100 })).values()].reverse();
      const transcript = messages
        .map((m) => `[${m.createdAt.toISOString()}] ${m.author.tag}: ${m.content}${m.embeds.length ? " [embed]" : ""}`)
        .join("\n");
      const log = await interaction.guild.channels.fetch(staffLogId);
      if (log?.isSendable()) {
        await log.send({
          content: `Closed **${channel.name}** (${info.kind}) opened by <@${info.userId}>, closed by ${interaction.user}.`,
          files: [new AttachmentBuilder(Buffer.from(transcript, "utf8"), { name: `${channel.name}.txt` })],
          allowedMentions: { parse: [] },
        });
      }
    } catch (error) {
      console.warn("Could not save ticket transcript:", error);
    }
  }
  setTimeout(() => {
    channel.delete(`Ticket closed by ${interaction.user.tag}`).catch((e) => console.warn("Could not delete ticket:", e));
  }, 5000);
}
