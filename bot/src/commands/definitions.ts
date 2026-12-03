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
  new SlashCommandBuilder().setName("close").setDescription("Close this ticket")
    .addStringOption((o) => o.setName("reason").setDescription("Why it's closed (the player sees this)").setMaxLength(300)),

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

  // Discord staff tools
  new SlashCommandBuilder().setName("purge").setDescription("Delete recent messages in this channel (staff)").setDefaultMemberPermissions(PermissionFlagsBits.ManageMessages)
    .addIntegerOption((o) => o.setName("amount").setDescription("How many (1-100)").setRequired(true).setMinValue(1).setMaxValue(100))
    .addUserOption((o) => o.setName("user").setDescription("Only this person's messages"))
    .addStringOption((o) => o.setName("contains").setDescription("Only messages containing this text")),
  new SlashCommandBuilder().setName("timeout").setDescription("Mute someone on Discord for a while (staff)").setDefaultMemberPermissions(staffOnly)
    .addUserOption((o) => o.setName("user").setDescription("Who").setRequired(true))
    .addStringOption((o) => o.setName("duration").setDescription("10m, 2h, 1d (max 28d)").setRequired(true).setMaxLength(6))
    .addStringOption((o) => o.setName("reason").setDescription("Why").setMaxLength(300)),
  new SlashCommandBuilder().setName("untimeout").setDescription("Unmute someone (staff)").setDefaultMemberPermissions(staffOnly)
    .addUserOption((o) => o.setName("user").setDescription("Who").setRequired(true)),
  new SlashCommandBuilder().setName("dwarn").setDescription("Warn someone on Discord; 3+ in a day = auto timeout (staff)").setDefaultMemberPermissions(staffOnly)
    .addUserOption((o) => o.setName("user").setDescription("Who").setRequired(true))
    .addStringOption((o) => o.setName("reason").setDescription("Why (they get a DM)").setRequired(true).setMaxLength(300)),
  new SlashCommandBuilder().setName("history").setDescription("Someone's Discord warnings from the last 30 days (staff)").setDefaultMemberPermissions(staffOnly)
    .addUserOption((o) => o.setName("user").setDescription("Who").setRequired(true)),
  new SlashCommandBuilder().setName("clearwarnings").setDescription("Wipe someone's Discord warnings (staff)").setDefaultMemberPermissions(staffOnly)
    .addUserOption((o) => o.setName("user").setDescription("Who").setRequired(true)),
  new SlashCommandBuilder().setName("slowmode").setDescription("Limit how fast people can post here (staff)").setDefaultMemberPermissions(PermissionFlagsBits.ManageChannels)
    .addIntegerOption((o) => o.setName("seconds").setDescription("0 = off").setRequired(true).setMinValue(0).setMaxValue(21600)),
  new SlashCommandBuilder().setName("lock").setDescription("Stop everyone posting in this channel (staff)").setDefaultMemberPermissions(PermissionFlagsBits.ManageChannels)
    .addStringOption((o) => o.setName("reason").setDescription("Shown in the channel").setMaxLength(200)),
  new SlashCommandBuilder().setName("unlock").setDescription("Let everyone post here again (staff)").setDefaultMemberPermissions(PermissionFlagsBits.ManageChannels),
  new SlashCommandBuilder().setName("announce").setDescription("Post an announcement (staff)").setDefaultMemberPermissions(staffOnly)
    .addStringOption((o) => o.setName("ping").setDescription("Who to ping").addChoices(
      { name: "Nobody", value: "none" }, { name: "Events Ping", value: "events" }, { name: "Vote Ping", value: "vote" },
      { name: "Dev-log Ping", value: "devlog" }, { name: "@everyone", value: "everyone" },
    )),
  new SlashCommandBuilder().setName("changelog").setDescription("Post a changelog entry by hand (staff)").setDefaultMemberPermissions(staffOnly)
    .addStringOption((o) => o.setName("title").setDescription("Short title").setRequired(true).setMaxLength(100))
    .addStringOption((o) => o.setName("changes").setDescription("Changes, separated by |").setRequired(true).setMaxLength(1500)),
  new SlashCommandBuilder().setName("ticket").setDescription("Manage this ticket (staff)").setDefaultMemberPermissions(staffOnly)
    .addSubcommand((c) => c.setName("add").setDescription("Let someone see this ticket").addUserOption((o) => o.setName("user").setDescription("Who").setRequired(true)))
    .addSubcommand((c) => c.setName("remove").setDescription("Take someone out of this ticket").addUserOption((o) => o.setName("user").setDescription("Who").setRequired(true))),
  new SlashCommandBuilder().setName("automod").setDescription("Automod settings (staff)").setDefaultMemberPermissions(PermissionFlagsBits.ManageGuild)
    .addSubcommand((c) => c.setName("status").setDescription("What's on, blocked words, AI calls today"))
    .addSubcommand((c) => c.setName("toggle").setDescription("Turn automod on or off").addBooleanOption((o) => o.setName("on").setDescription("On?").setRequired(true)))
    .addSubcommand((c) => c.setName("ai").setDescription("Turn AI moderation on or off").addBooleanOption((o) => o.setName("on").setDescription("On?").setRequired(true)))
    .addSubcommand((c) => c.setName("addword").setDescription("Block a word").addStringOption((o) => o.setName("word").setDescription("Word").setRequired(true).setMaxLength(50)))
    .addSubcommand((c) => c.setName("removeword").setDescription("Unblock a word").addStringOption((o) => o.setName("word").setDescription("Word").setRequired(true).setMaxLength(50))),

  // Admin
  new SlashCommandBuilder()
    .setName("setup")
    .setDescription("Build or repair the whole Discord layout: roles, channels, permissions, panels (admin)")
    .setDefaultMemberPermissions(PermissionFlagsBits.Administrator)
    .addBooleanOption((o) => o.setName("preview").setDescription("Only show what would change")),
].map((command) => command.toJSON());
