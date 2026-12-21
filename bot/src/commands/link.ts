import {
  ActionRowBuilder,
  MessageFlags,
  ModalBuilder,
  TextInputBuilder,
  TextInputStyle,
  type ButtonInteraction,
  type ChatInputCommandInteraction,
  type GuildMember,
  type ModalSubmitInteraction,
} from "discord.js";
import type { Ctx } from "../context.js";
import { guildOf } from "../context.js";
import { RateLimiter } from "../rate-limit.js";
import type { RoleKey } from "../setup/layout.js";
import { VetoCoreError } from "../vetocore.js";
import { onStaffLinked, onStaffUnlinked, playtimeRoleKeys } from "../features/ranksync.js";

// 5 tries per 10 minutes per Discord user. Guessing a 6-digit code becomes hopeless.
const linkTries = new RateLimiter(5, 10 * 60 * 1000);
setInterval(() => linkTries.sweep(), 10 * 60 * 1000).unref();

export const OFFLINE = "The Minecraft server is offline right now. Try again in a few minutes.";

async function setRole(ctx: Ctx, member: GuildMember | null | undefined, key: RoleKey, on: boolean, reason: string) {
  const roleId = ctx.store.role(key);
  if (!member || !roleId || member.roles.cache.has(roleId) === on) return;
  try {
    if (on) await member.roles.add(roleId, reason);
    else await member.roles.remove(roleId, reason);
  } catch (error) {
    console.warn(`Could not ${on ? "add" : "remove"} ${key} role for ${member.user.tag}:`, (error as Error).message);
  }
}

/** Linked role on, plus Founder if they're a founder in game. Called after linking and on join. */
export async function syncLinkedRoles(ctx: Ctx, member: GuildMember | null | undefined) {
  if (!member) return;
  const profile = await ctx.api.stats({ discordId: member.id }).catch(() => undefined);
  if (profile === undefined) return; // server offline: change nothing
  await setRole(ctx, member, "linked", profile !== null, "Linked Minecraft account");
  if (profile?.founder) await setRole(ctx, member, "founder", true, "Founder in game");
  for (const key of playtimeRoleKeys(profile?.ranks)) await setRole(ctx, member, key, true, "Playtime rank in game");
}

export async function memberById(ctx: Ctx, discordId: string) {
  return guildOf(ctx)?.members.fetch(discordId).catch(() => null);
}

async function confirm(ctx: Ctx, interaction: ChatInputCommandInteraction | ModalSubmitInteraction, rawCode: string) {
  await interaction.deferReply({ flags: MessageFlags.Ephemeral });
  const userId = interaction.user.id;
  if (!linkTries.tryHit(userId)) {
    const minutes = Math.ceil(linkTries.retryAfter(userId) / 60000);
    await interaction.editReply(`Too many tries. Wait ${minutes} min and run /link in game for a fresh code.`);
    return;
  }
  const code = rawCode.trim();
  if (!/^\d{6}$/.test(code)) {
    await interaction.editReply("Codes are 6 digits. Run `/link` in game to get one.");
    return;
  }
  try {
    const result = await ctx.api.confirmLink(code, userId);
    if (result.ok) {
      const member = await memberById(ctx, userId);
      await syncLinkedRoles(ctx, member);
      await onStaffLinked(ctx, member, result.link.name);
      await interaction.editReply(`✅ Linked to **${result.link.name}**. You can now chat in the game channel and vote.`);
    } else if (result.reason === "discord_taken") {
      await interaction.editReply("Your Discord is already linked to another Minecraft account. Unlink first.");
    } else {
      await interaction.editReply("That code is wrong or expired. Run `/link` in game for a new one.");
    }
  } catch (error) {
    if (!(error instanceof VetoCoreError)) throw error;
    await interaction.editReply(OFFLINE);
  }
}

export function handleLink(ctx: Ctx, interaction: ChatInputCommandInteraction) {
  return confirm(ctx, interaction, interaction.options.getString("code", true));
}

export async function showLinkModal(interaction: ButtonInteraction) {
  await interaction.showModal(
    new ModalBuilder().setCustomId("link:submit").setTitle("Link your account").addComponents(
      new ActionRowBuilder<TextInputBuilder>().addComponents(
        new TextInputBuilder().setCustomId("code").setLabel("6-digit code from /link in game")
          .setStyle(TextInputStyle.Short).setMinLength(6).setMaxLength(6).setRequired(true),
      ),
    ),
  );
}

export function handleLinkModal(ctx: Ctx, interaction: ModalSubmitInteraction) {
  return confirm(ctx, interaction, interaction.fields.getTextInputValue("code"));
}

export async function handleUnlink(ctx: Ctx, interaction: ChatInputCommandInteraction | ButtonInteraction) {
  await interaction.deferReply({ flags: MessageFlags.Ephemeral });
  try {
    const removed = await ctx.api.unlink(interaction.user.id);
    if (!removed) {
      await interaction.editReply("You're not linked.");
      return;
    }
    await setRole(ctx, await memberById(ctx, interaction.user.id), "linked", false, "Unlinked Minecraft account");
    await interaction.editReply(`Unlinked from **${removed.name}**.`);
  } catch (error) {
    if (!(error instanceof VetoCoreError)) throw error;
    await interaction.editReply(OFFLINE);
  }
}

/** An account was unlinked (in game or with /unlink here): take the Linked role and any staff rank in game away. */
export async function onGameUnlink(ctx: Ctx, discordId: string, uuid?: string, name?: string) {
  const member = await memberById(ctx, discordId);
  await setRole(ctx, member, "linked", false, "Unlinked in game");
  if (uuid && name) await onStaffUnlinked(ctx, member, uuid, name);
}

export async function handleOnline(ctx: Ctx, interaction: ChatInputCommandInteraction) {
  await interaction.deferReply();
  try {
    const { online, max, players } = await ctx.api.players();
    const names = players.map((p) => p.name.replace(/_/g, "\\_")).join(", ");
    await interaction.editReply(online === 0 ? `Nobody's online (0/${max}). Be the first!` : `**${online}/${max}** online: ${names}`);
  } catch (error) {
    if (!(error instanceof VetoCoreError)) throw error;
    await interaction.editReply("🔴 The server is offline.");
  }
}
