import { PermissionFlagsBits, SlashCommandBuilder } from "discord.js";
import { SOCIALS } from "../features/about.js";
import { STAT_LABELS } from "../features/stats.js";
import { STAFF_RANKS, roleName } from "../features/staffranks.js";

const playerOption = (o: import("discord.js").SlashCommandStringOption) =>
  o.setName("player").setDescription("Minecraft name").setRequired(true).setMinLength(1).setMaxLength(16);
const reasonOption = (o: import("discord.js").SlashCommandStringOption) =>
  o.setName("reason").setDescription("Why (the player sees this)").setMaxLength(180);
const staffOnly = PermissionFlagsBits.ModerateMembers;
const modsUp = PermissionFlagsBits.BanMembers; // Mod, Sr. Mod, Admin (see MOD_PERMS in setup/layout.ts)

const socialChoices = Object.entries(SOCIALS).map(([value, s]) => ({ name: s.name, value }));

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
  new SlashCommandBuilder().setName("mc").setDescription("Punish a player in Minecraft (staff)").setDefaultMemberPermissions(staffOnly)
    .addSubcommand((c) => c.setName("warn").setDescription("Warn a player in game").addStringOption(playerOption).addStringOption((o) => reasonOption(o).setRequired(true)))
    .addSubcommand((c) => c.setName("kick").setDescription("Kick a player from the server").addStringOption(playerOption).addStringOption(reasonOption))
    .addSubcommand((c) => c.setName("tempban").setDescription("Ban a player for a while").addStringOption(playerOption)
      .addStringOption((o) => o.setName("duration").setDescription("30m, 12h, 7d, 2w, 1mo").setRequired(true).setMaxLength(6))
      .addStringOption((o) => reasonOption(o).setRequired(true)))
    .addSubcommand((c) => c.setName("ban").setDescription("Ban a player forever").addStringOption(playerOption).addStringOption((o) => reasonOption(o).setRequired(true))
      .addBooleanOption((o) => o.setName("discord").setDescription("Also ban their linked Discord account")))
    .addSubcommand((c) => c.setName("unban").setDescription("Lift a game ban").addStringOption(playerOption)),

  // Discord staff tools
  new SlashCommandBuilder().setName("purge").setDescription("Delete recent messages in this channel (staff)").setDefaultMemberPermissions(PermissionFlagsBits.ManageMessages)
    .addIntegerOption((o) => o.setName("amount").setDescription("How many (1-100)").setRequired(true).setMinValue(1).setMaxValue(100))
    .addUserOption((o) => o.setName("user").setDescription("Only this person's messages"))
    .addStringOption((o) => o.setName("contains").setDescription("Only messages containing this text")),
  new SlashCommandBuilder().setName("ban").setDescription("Ban someone from the Discord (staff)").setDefaultMemberPermissions(PermissionFlagsBits.BanMembers)
    .addUserOption((o) => o.setName("user").setDescription("Who").setRequired(true))
    .addStringOption((o) => o.setName("reason").setDescription("Why (they get a DM)").setRequired(true).setMaxLength(400))
    .addStringOption((o) => o.setName("duration").setDescription("For a temp ban: 1h, 7d, 2w (empty = forever)").setMaxLength(6))
    .addIntegerOption((o) => o.setName("delete_days").setDescription("Delete their messages from the last N days (0-7)").setMinValue(0).setMaxValue(7)),
  new SlashCommandBuilder().setName("unban").setDescription("Lift a Discord ban (staff)").setDefaultMemberPermissions(PermissionFlagsBits.BanMembers)
    .addStringOption((o) => o.setName("user_id").setDescription("Their user ID").setRequired(true).setMinLength(17).setMaxLength(20))
    .addStringOption((o) => o.setName("reason").setDescription("Why").setMaxLength(400)),
  new SlashCommandBuilder().setName("kick").setDescription("Kick someone from the Discord (staff)").setDefaultMemberPermissions(PermissionFlagsBits.KickMembers)
    .addUserOption((o) => o.setName("user").setDescription("Who").setRequired(true))
    .addStringOption((o) => o.setName("reason").setDescription("Why (they get a DM)").setRequired(true).setMaxLength(400)),
  new SlashCommandBuilder().setName("softban").setDescription("Kick + delete their last 24h of messages (staff)").setDefaultMemberPermissions(PermissionFlagsBits.BanMembers)
    .addUserOption((o) => o.setName("user").setDescription("Who").setRequired(true))
    .addStringOption((o) => o.setName("reason").setDescription("Why (they get a DM)").setRequired(true).setMaxLength(400)),
  new SlashCommandBuilder().setName("timeout").setDescription("Mute someone on Discord for a while (staff)").setDefaultMemberPermissions(staffOnly)
    .addUserOption((o) => o.setName("user").setDescription("Who").setRequired(true))
    .addStringOption((o) => o.setName("duration").setDescription("10m, 2h, 1d (max 28d)").setRequired(true).setMaxLength(6))
    .addStringOption((o) => o.setName("reason").setDescription("Why").setMaxLength(400)),
  new SlashCommandBuilder().setName("untimeout").setDescription("Unmute someone (staff)").setDefaultMemberPermissions(staffOnly)
    .addUserOption((o) => o.setName("user").setDescription("Who").setRequired(true)),
  new SlashCommandBuilder().setName("warn").setDescription("Warn someone on Discord; 3+ in a day = auto timeout (staff)").setDefaultMemberPermissions(staffOnly)
    .addUserOption((o) => o.setName("user").setDescription("Who").setRequired(true))
    .addStringOption((o) => o.setName("reason").setDescription("Why (they get a DM)").setRequired(true).setMaxLength(400)),
  new SlashCommandBuilder().setName("history").setDescription("Someone's Discord warnings from the last 30 days (staff)").setDefaultMemberPermissions(staffOnly)
    .addUserOption((o) => o.setName("user").setDescription("Who").setRequired(true)),
  new SlashCommandBuilder().setName("clearwarnings").setDescription("Wipe someone's Discord warnings (staff)").setDefaultMemberPermissions(staffOnly)
    .addUserOption((o) => o.setName("user").setDescription("Who").setRequired(true)),
  new SlashCommandBuilder().setName("slowmode").setDescription("Limit how fast people can post here (staff)").setDefaultMemberPermissions(modsUp)
    .addIntegerOption((o) => o.setName("seconds").setDescription("0 = off").setRequired(true).setMinValue(0).setMaxValue(21600)),
  new SlashCommandBuilder().setName("lock").setDescription("Stop everyone posting in this channel (staff)").setDefaultMemberPermissions(modsUp)
    .addStringOption((o) => o.setName("reason").setDescription("Shown in the channel").setMaxLength(200)),
  new SlashCommandBuilder().setName("unlock").setDescription("Let everyone post here again (staff)").setDefaultMemberPermissions(modsUp),
  new SlashCommandBuilder().setName("announce").setDescription("Post an announcement (staff)").setDefaultMemberPermissions(staffOnly)
    .addStringOption((o) => o.setName("ping").setDescription("Who to ping").addChoices(
      { name: "Nobody", value: "none" }, { name: "Events Ping", value: "events" }, { name: "Town Ping", value: "vote" },
      { name: "Dev-log Ping", value: "devlog" }, { name: "@everyone", value: "everyone" },
    )),
  new SlashCommandBuilder().setName("changelog").setDescription("Tell players what's new, in 📝・changelog (staff)").setDefaultMemberPermissions(staffOnly)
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

  new SlashCommandBuilder().setName("say").setDescription("Make the bot say something here (staff)").setDefaultMemberPermissions(staffOnly)
    .addStringOption((o) => o.setName("text").setDescription("What to say").setRequired(true).setMaxLength(2000)),
  new SlashCommandBuilder().setName("giveaway").setDescription("Giveaways (staff)").setDefaultMemberPermissions(staffOnly)
    .addSubcommand((c) => c.setName("start").setDescription("Start a giveaway in this channel")
      .addStringOption((o) => o.setName("prize").setDescription("What they win").setRequired(true).setMaxLength(200))
      .addStringOption((o) => o.setName("duration").setDescription("1h, 1d, 7d (max 30d)").setRequired(true).setMaxLength(6))
      .addIntegerOption((o) => o.setName("winners").setDescription("How many winners (default 1)").setMinValue(1).setMaxValue(10)))
    .addSubcommand((c) => c.setName("end").setDescription("End a giveaway now").addStringOption((o) => o.setName("message_id").setDescription("The giveaway message's ID").setRequired(true)))
    .addSubcommand((c) => c.setName("reroll").setDescription("Pick new winners").addStringOption((o) => o.setName("message_id").setDescription("The giveaway message's ID").setRequired(true))),

  // Everyone: fun and info
  new SlashCommandBuilder().setName("help").setDescription("All bot commands"),
  new SlashCommandBuilder().setName("ping").setDescription("Is the bot alive?"),
  new SlashCommandBuilder().setName("rank").setDescription("Your chat level").addUserOption((o) => o.setName("user").setDescription("Someone else")),
  new SlashCommandBuilder().setName("levels").setDescription("Chat level leaderboard"),
  new SlashCommandBuilder().setName("userinfo").setDescription("Info about someone").addUserOption((o) => o.setName("user").setDescription("Who (empty = you)")),
  new SlashCommandBuilder().setName("serverinfo").setDescription("Info about this Discord"),
  new SlashCommandBuilder().setName("avatar").setDescription("Someone's profile picture").addUserOption((o) => o.setName("user").setDescription("Who (empty = you)")),
  new SlashCommandBuilder().setName("afk").setDescription("Tell people who ping you that you're away").addStringOption((o) => o.setName("reason").setDescription("Why").setMaxLength(200)),
  new SlashCommandBuilder().setName("poll").setDescription("Start a poll")
    .addStringOption((o) => o.setName("question").setDescription("The question").setRequired(true).setMaxLength(300))
    .addStringOption((o) => o.setName("answers").setDescription("Answers separated by | (2-10)").setRequired(true).setMaxLength(600))
    .addIntegerOption((o) => o.setName("hours").setDescription("How long (default 24)").setMinValue(1).setMaxValue(168)),

  // Admin
  new SlashCommandBuilder().setName("welcome").setDescription("Welcome settings (admin)").setDefaultMemberPermissions(PermissionFlagsBits.ManageGuild)
    .addSubcommand((c) => c.setName("message").setDescription("Set the welcome text. Use {user} {name} {server} {count}")
      .addStringOption((o) => o.setName("text").setDescription("The message").setRequired(true).setMaxLength(1500)))
    .addSubcommand((c) => c.setName("dm").setDescription("DM new members the essentials").addBooleanOption((o) => o.setName("on").setDescription("On?").setRequired(true)))
    .addSubcommand((c) => c.setName("goodbye").setDescription("Say when someone leaves").addBooleanOption((o) => o.setName("on").setDescription("On?").setRequired(true)))
    .addSubcommand((c) => c.setName("test").setDescription("Show the welcome card for yourself")),
  new SlashCommandBuilder().setName("prefix").setDescription("Change the main text command prefix, . always works too (admin)").setDefaultMemberPermissions(PermissionFlagsBits.ManageGuild)
    .addStringOption((o) => o.setName("prefix").setDescription("Like ! or ? or v!").setRequired(true).setMinLength(1).setMaxLength(3)),
  new SlashCommandBuilder()
    .setName("setup")
    .setDescription("Build or repair the whole Discord layout: roles, channels, permissions, panels (admin)")
    .setDefaultMemberPermissions(PermissionFlagsBits.Administrator)
    .addBooleanOption((o) => o.setName("preview").setDescription("Only show what would change")),
  new SlashCommandBuilder().setName("socials").setDescription("Social media links in about-us (admin)").setDefaultMemberPermissions(PermissionFlagsBits.Administrator)
    .addSubcommand((c) => c.setName("set").setDescription("Add or change a link")
      .addStringOption((o) => o.setName("platform").setDescription("Which one").setRequired(true).addChoices(...socialChoices))
      .addStringOption((o) => o.setName("link").setDescription("The full link to our profile").setRequired(true).setMaxLength(500)))
    .addSubcommand((c) => c.setName("remove").setDescription("Take a link down")
      .addStringOption((o) => o.setName("platform").setDescription("Which one").setRequired(true).addChoices(...socialChoices))),
  new SlashCommandBuilder().setName("staff").setDescription("Give, change or remove staff ranks (admin)").setDefaultMemberPermissions(PermissionFlagsBits.Administrator)
    .addSubcommand((c) => c.setName("set").setDescription("Give a rank: adds the Staff role too and swaps out the old rank")
      .addUserOption((o) => o.setName("user").setDescription("Who").setRequired(true))
      .addStringOption((o) => o.setName("rank").setDescription("Their new rank").setRequired(true).addChoices(...STAFF_RANKS.map((value) => ({ name: roleName(value), value }))))
      .addStringOption((o) => o.setName("reason").setDescription("Why (saved in #staff-log)").setMaxLength(300)))
    .addSubcommand((c) => c.setName("remove").setDescription("Take someone off the staff team")
      .addUserOption((o) => o.setName("user").setDescription("Who").setRequired(true))
      .addStringOption((o) => o.setName("reason").setDescription("Why (saved in #staff-log)").setMaxLength(300)))
    .addSubcommand((c) => c.setName("list").setDescription("The whole team by rank, plus role mistakes to fix")),
  new SlashCommandBuilder()
    .setName("cleanup")
    .setDescription("Find old channels and roles that aren't in the new layout, then archive or delete them (admin)")
    .setDefaultMemberPermissions(PermissionFlagsBits.Administrator),
  new SlashCommandBuilder().setName("trivia").setDescription("A Minecraft trivia question. Easy 10 XP, medium 25, hard 50")
    .addStringOption((o) => o.setName("level").setDescription("How hard (empty = random)")
      .addChoices({ name: "🟢 Easy", value: "easy" }, { name: "🟡 Medium", value: "medium" }, { name: "🔴 Hard", value: "hard" })),
  new SlashCommandBuilder().setName("gametop").setDescription("This month's trivia leaderboard. #1 gets the Trivia Champion role"),
  new SlashCommandBuilder().setName("gamexp").setDescription("Your Game XP balance and leaderboard place")
    .addUserOption((o) => o.setName("user").setDescription("Someone else")),
  new SlashCommandBuilder().setName("applications").setDescription("Staff applications (admin)").setDefaultMemberPermissions(PermissionFlagsBits.ManageRoles)
    .addSubcommand((c) => c.setName("open").setDescription("Open applications"))
    .addSubcommand((c) => c.setName("close").setDescription("Close applications"))
    .addSubcommand((c) => c.setName("status").setDescription("See waiting applications")),
].map((command) => command.toJSON());
