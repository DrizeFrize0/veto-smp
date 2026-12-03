import { PermissionFlagsBits, SlashCommandBuilder } from "discord.js";
import { STAT_LABELS } from "../features/stats.js";

const playerOption = (o: import("discord.js").SlashCommandStringOption) =>
  o.setName("player").setDescription("Minecraft name").setRequired(true).setMinLength(1).setMaxLength(16);
const reasonOption = (o: import("discord.js").SlashCommandStringOption) =>
  o.setName("reason").setDescription("Why (the player sees this)").setMaxLength(180);
const staffOnly = PermissionFlagsBits.ModerateMembers;

/** All slash commands. The bot registers them by itself on every start. */
export const commands = [
  // Everyone
  new SlashCommandBuilder()
    .setName("link")
    .setDescription("Link your Minecraft account. Run /link in game first to get a code.")
    .addStringOption((o) =>
      o.setName("code").setDescription("The 6-digit code from /link in game").setRequired(true).setMinLength(6).setMaxLength(6),
    ),
  new SlashCommandBuilder().setName("unlink").setDescription("Unlink your Minecraft account"),
  new SlashCommandBuilder().setName("online").setDescription("See who's online on Veto SMP"),
  new SlashCommandBuilder()
    .setName("stats")
    .setDescription("Playtime, kills, deaths and more")
    .addStringOption((o) => o.setName("player").setDescription("Minecraft name (empty = you)").setMaxLength(16))
    .addUserOption((o) => o.setName("user").setDescription("A Discord member with a linked account")),
  new SlashCommandBuilder()
    .setName("top")
    .setDescription("Leaderboards")
    .addStringOption((o) =>
      o.setName("stat").setDescription("What to rank by").setRequired(true)
        .addChoices(...Object.entries(STAT_LABELS).map(([value, name]) => ({ name, value }))),
    ),
  new SlashCommandBuilder().setName("close").setDescription("Close this ticket"),

  // Staff
  new SlashCommandBuilder().setName("warn").setDescription("Warn a player in game (staff)").setDefaultMemberPermissions(staffOnly)
    .addStringOption(playerOption).addStringOption((o) => reasonOption(o).setRequired(true)),
  new SlashCommandBuilder().setName("kick").setDescription("Kick a player from the server (staff)").setDefaultMemberPermissions(staffOnly)
    .addStringOption(playerOption).addStringOption(reasonOption),
  new SlashCommandBuilder().setName("tempban").setDescription("Ban a player for a while (staff)").setDefaultMemberPermissions(staffOnly)
    .addStringOption(playerOption)
    .addStringOption((o) => o.setName("duration").setDescription("30m, 12h, 7d, 2w, 1mo").setRequired(true).setMaxLength(6))
    .addStringOption((o) => reasonOption(o).setRequired(true)),
  new SlashCommandBuilder().setName("ban").setDescription("Ban a player forever (staff)").setDefaultMemberPermissions(staffOnly)
    .addStringOption(playerOption).addStringOption((o) => reasonOption(o).setRequired(true))
    .addBooleanOption((o) => o.setName("discord").setDescription("Also ban their linked Discord account")),
  new SlashCommandBuilder().setName("unban").setDescription("Lift a ban (staff)").setDefaultMemberPermissions(staffOnly)
    .addStringOption(playerOption),

  // Admin
  new SlashCommandBuilder()
    .setName("setup")
    .setDescription("Build or repair the whole Discord layout: roles, channels, permissions, panels (admin)")
    .setDefaultMemberPermissions(PermissionFlagsBits.Administrator)
    .addBooleanOption((o) => o.setName("preview").setDescription("Only show what would change")),
].map((command) => command.toJSON());
