import { PermissionFlagsBits, SlashCommandBuilder } from "discord.js";

/** All slash commands. Run `npm run register` after changing this file. */
export const commands = [
  new SlashCommandBuilder()
    .setName("link")
    .setDescription("Link your Minecraft account. Run /link in game first to get a code.")
    .addStringOption((o) =>
      o.setName("code").setDescription("The 6-digit code from /link in game").setRequired(true).setMinLength(6).setMaxLength(6),
    ),
  new SlashCommandBuilder().setName("unlink").setDescription("Unlink your Minecraft account"),
  new SlashCommandBuilder().setName("online").setDescription("See who's online on Veto SMP"),
  new SlashCommandBuilder()
    .setName("ticket-panel")
    .setDescription("Post the help and appeal buttons in this channel (staff)")
    .setDefaultMemberPermissions(PermissionFlagsBits.ManageChannels),
  new SlashCommandBuilder().setName("close").setDescription("Close this ticket"),
].map((command) => command.toJSON());
