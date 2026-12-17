/** New members: a welcome card in 👋・welcome, a DM with the essentials, goodbyes (also in welcome). Plus ping-role buttons. */
import {
  ActionRowBuilder, ButtonBuilder, ButtonStyle, EmbedBuilder, MessageFlags,
  type ButtonInteraction, type GuildMember, type MessageCreateOptions, type PartialGuildMember,
} from "discord.js";
import { SERVER_ADDRESS, WEBSITE, brandEmbed } from "../brand.js";
import type { Ctx } from "../context.js";
import { postTo } from "../context.js";
import { syncLinkedRoles } from "../commands/link.js";
import type { RoleKey } from "../setup/layout.js";

export const PING_ROLES: RoleKey[] = ["pingEvents", "pingVote", "pingDevlog"];

/** Where welcome cards and goodbyes go. Tested, so they never drift back into general. */
export const WELCOME_CHANNEL = "welcome" as const;

/** Fills {user} {name} {server} {count} in the welcome text. Pure, tested. */
export function fillWelcome(template: string, v: { mention: string; name: string; server: string; count: number }): string {
  return template
    .replaceAll("{user}", v.mention)
    .replaceAll("{name}", v.name)
    .replaceAll("{server}", v.server)
    .replaceAll("{count}", v.count.toLocaleString("en-US"));
}

function channelLink(ctx: Ctx, key: Parameters<Ctx["store"]["channel"]>[0], label: string) {
  const id = ctx.store.channel(key);
  const guild = ctx.config.guildId;
  return id ? new ButtonBuilder().setStyle(ButtonStyle.Link).setLabel(label).setURL(`https://discord.com/channels/${guild}/${id}`) : null;
}

/** The welcome card. Used on join and by /welcome test. */
export function welcomeCard(ctx: Ctx, member: GuildMember): MessageCreateOptions {
  const text = fillWelcome(ctx.store.get().welcome.message, {
    mention: `${member}`, name: member.displayName, server: member.guild.name, count: member.guild.memberCount,
  });
  const embed = brandEmbed()
    .setAuthor({ name: `${member.user.username} joined`, iconURL: member.user.displayAvatarURL() })
    .setThumbnail(member.user.displayAvatarURL({ size: 256 }))
    .setDescription(text)
    .addFields({ name: "Server address", value: `\`${SERVER_ADDRESS}\``, inline: true }, { name: "Member", value: `#${member.guild.memberCount.toLocaleString("en-US")}`, inline: true })
    .setTimestamp();
  const buttons = [channelLink(ctx, "rules", "Rules"), channelLink(ctx, "howToJoin", "How to join"), channelLink(ctx, "linkAccount", "Link account")]
    .filter((b): b is ButtonBuilder => b !== null);
  return {
    content: `${member}`,
    embeds: [embed],
    components: buttons.length ? [new ActionRowBuilder<ButtonBuilder>().addComponents(buttons)] : [],
    allowedMentions: { users: [member.id] },
  };
}

/** On join: only sync linked roles. Everything else waits until they press Verify (see verify.ts). */
export async function onMemberJoin(ctx: Ctx, member: GuildMember) {
  if (member.user.bot || member.guild.id !== ctx.config.guildId) return;
  await syncLinkedRoles(ctx, member); // someone who left and came back gets Linked/Founder again
}

/** After verifying: welcome card in 👋・welcome (not general, jado 17 Dec) and the essentials by DM. */
export async function welcomeVerified(ctx: Ctx, member: GuildMember) {
  await postTo(ctx, WELCOME_CHANNEL, welcomeCard(ctx, member));
  if (ctx.store.get().welcome.dm) {
    await member.send({
      embeds: [brandEmbed().setTitle("❄ Welcome to Veto SMP!").setDescription(
        `**Join:** \`${SERVER_ADDRESS}\` (Java, latest version)\n` +
          "**First time:** `/register <password> <password>` in game\n" +
          "**Link your account:** type `/link` in game, then press Link account in the Discord\n" +
          `**Website:** ${WEBSITE}\n\nHave fun, and read the rules. 🧊`,
      )],
    }).catch(() => undefined); // DMs closed: fine
  }
}

export async function onMemberLeave(ctx: Ctx, member: GuildMember | PartialGuildMember) {
  if (member.user?.bot || member.guild.id !== ctx.config.guildId || !ctx.store.get().welcome.goodbye) return;
  await postTo(ctx, WELCOME_CHANNEL, `👋 **${member.user?.username ?? "Someone"}** left. We're ${member.guild.memberCount.toLocaleString("en-US")} now.`);
}

/** /welcome message|dm|goodbye|test */
export async function handleWelcomeCommand(ctx: Ctx, sub: string, value: { text?: string | null; on?: boolean | null }, member: GuildMember): Promise<string | MessageCreateOptions> {
  switch (sub) {
    case "message":
      if (!value.text || value.text.length > 1500) return "Give a message up to 1500 characters. You can use {user} {name} {server} {count}.";
      ctx.store.update((s) => { s.welcome.message = value.text!; });
      return "✅ Welcome message saved. Try `/welcome test`.";
    case "dm":
    case "goodbye":
      ctx.store.update((s) => { s.welcome[sub] = !!value.on; });
      return `✅ ${sub === "dm" ? "Welcome DM" : "Goodbye message"} is now **${value.on ? "on" : "off"}**.`;
    default:
      return welcomeCard(ctx, member);
  }
}



export async function handleRoleButton(ctx: Ctx, interaction: ButtonInteraction, key: string) {
  if (!interaction.inCachedGuild() || !PING_ROLES.includes(key as RoleKey)) return;
  const roleId = ctx.store.role(key as RoleKey);
  if (!roleId) {
    await interaction.reply({ content: "That role isn't set up yet. Ask staff to run /setup.", flags: MessageFlags.Ephemeral });
    return;
  }
  const has = interaction.member.roles.cache.has(roleId);
  if (has) await interaction.member.roles.remove(roleId, "Role button");
  else await interaction.member.roles.add(roleId, "Role button");
  await interaction.reply({ content: has ? `Removed <@&${roleId}>.` : `Added <@&${roleId}>.`, flags: MessageFlags.Ephemeral });
}
