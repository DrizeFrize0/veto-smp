import { MessageFlags, type ChatInputCommandInteraction, type GuildMember } from "discord.js";
import type { Config } from "../config.js";
import { RateLimiter } from "../rate-limit.js";
import { VetoCoreError, type VetoCoreClient } from "../vetocore.js";

// 5 tries per 10 minutes per Discord user. Guessing a 6-digit code becomes hopeless.
const linkTries = new RateLimiter(5, 10 * 60 * 1000);
setInterval(() => linkTries.sweep(), 10 * 60 * 1000).unref();

const OFFLINE = "The Minecraft server is offline right now. Try again in a few minutes.";

async function setLinkedRole(member: GuildMember | null, roleId: string | undefined, linked: boolean) {
  if (!member || !roleId) return;
  try {
    if (linked) await member.roles.add(roleId, "Linked Minecraft account");
    else await member.roles.remove(roleId, "Unlinked Minecraft account");
  } catch (error) {
    console.warn(`Could not ${linked ? "add" : "remove"} linked role for ${member.user.tag}:`, error);
  }
}

function memberOf(interaction: ChatInputCommandInteraction): GuildMember | null {
  return interaction.inCachedGuild() ? interaction.member : null;
}

export async function handleLink(interaction: ChatInputCommandInteraction, config: Config, api: VetoCoreClient) {
  await interaction.deferReply({ flags: MessageFlags.Ephemeral });
  const userId = interaction.user.id;

  if (!linkTries.tryHit(userId)) {
    const minutes = Math.ceil(linkTries.retryAfter(userId) / 60000);
    await interaction.editReply(`Too many tries. Wait ${minutes} min and run /link in game for a fresh code.`);
    return;
  }

  const code = interaction.options.getString("code", true).trim();
  if (!/^\d{6}$/.test(code)) {
    await interaction.editReply("Codes are 6 digits. Run `/link` in game to get one.");
    return;
  }

  try {
    const result = await api.confirmLink(code, userId);
    if (result.ok) {
      await setLinkedRole(memberOf(interaction), config.linkedRoleId, true);
      await interaction.editReply(`✅ Linked to **${result.link.name}**.`);
    } else if (result.reason === "discord_taken") {
      await interaction.editReply("Your Discord is already linked to another Minecraft account. Use `/unlink` first.");
    } else {
      await interaction.editReply("That code is wrong or expired. Run `/link` in game for a new one.");
    }
  } catch (error) {
    if (!(error instanceof VetoCoreError)) throw error;
    await interaction.editReply(OFFLINE);
  }
}

export async function handleUnlink(interaction: ChatInputCommandInteraction, config: Config, api: VetoCoreClient) {
  await interaction.deferReply({ flags: MessageFlags.Ephemeral });
  try {
    const removed = await api.unlink(interaction.user.id);
    if (!removed) {
      await interaction.editReply("You're not linked.");
      return;
    }
    await setLinkedRole(memberOf(interaction), config.linkedRoleId, false);
    await interaction.editReply(`Unlinked from **${removed.name}**.`);
  } catch (error) {
    if (!(error instanceof VetoCoreError)) throw error;
    await interaction.editReply(OFFLINE);
  }
}

export async function handleOnline(interaction: ChatInputCommandInteraction, api: VetoCoreClient) {
  await interaction.deferReply();
  try {
    const { online, max, players } = await api.players();
    const names = players.map((p) => p.name.replace(/_/g, "\\_")).join(", ");
    await interaction.editReply(online === 0 ? `Nobody's online (0/${max}). Be the first!` : `**${online}/${max}** online: ${names}`);
  } catch (error) {
    if (!(error instanceof VetoCoreError)) throw error;
    await interaction.editReply("🔴 The server is offline.");
  }
}
