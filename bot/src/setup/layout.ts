import { PermissionFlagsBits } from "discord.js";

/**
 * The whole Discord server, written down as data. /setup makes Discord match this.
 * Change a name, colour or channel here, redeploy, run /setup again. That's it.
 */

export type RoleKey =
  | "owner" | "headManager" | "admin" | "dev" | "srMod" | "mod" | "trialMod" | "helper" | "srMedia" | "media" | "jrMedia" | "builder" | "staff"
  | "founder" | "creator" | "triviaChampion" | "bots"
  | "legend" | "veteran" | "explorer" | "settler"
  | "clanLeader" | "member" | "linked"
  | "pingEvents" | "pingVote" | "pingDevlog";

export interface RoleSpec {
  key: RoleKey;
  name: string;
  color: number; // 0 = no colour
  hoist: boolean; // shown separately in the member list
  mentionable: boolean;
  aliases?: string[]; // old names /setup should adopt instead of making a duplicate
  /** Server-wide Discord permissions. Left out = /setup never touches this role's permissions. */
  perms?: bigint[];
}

const P = PermissionFlagsBits;
// Helper / Trial Mod: timeouts + clean chat. Mods add kick, ban and voice control. Admin gets everything.
const HELPER_PERMS = [P.ModerateMembers, P.ManageMessages, P.MuteMembers];
const MOD_PERMS = [...HELPER_PERMS, P.KickMembers, P.BanMembers, P.ManageThreads, P.ManageNicknames, P.MoveMembers, P.DeafenMembers, P.ViewAuditLog];
// Media team: no server-wide powers and no Staff role, so no tickets, logs or moderation. They only get the
// channels that list them under `extra` below. The Sr. can also ping and tidy up there.
const MEDIA_POST = [P.ViewChannel, P.ReadMessageHistory, P.SendMessages, P.SendMessagesInThreads, P.CreatePublicThreads, P.AddReactions, P.EmbedLinks, P.AttachFiles];
const MEDIA_LEAD = [...MEDIA_POST, P.ManageMessages, P.MentionEveryone];
const MEDIA_TEAM = { jrMedia: MEDIA_POST, media: MEDIA_POST, srMedia: MEDIA_LEAD };

/** Top to bottom. Server Booster is made by Discord itself; /setup only recolours it. */
export const ROLES: RoleSpec[] = [
  // Polar Night colours. Every one is readable on Discord's dark theme (4.5:1 or better) and no two look
  // alike: test/theme.test.ts checks both, so a new colour that breaks either fails the tests.
  // They stay in the same colour family as the in-game badges (resourcepack/badges.py), just brighter:
  // the badges have their own dark outline, a name in Discord doesn't.
  //
  // Staff ladder. Each rank is shown on its own in the member list. The Staff role below opens the staff
  // channels and bot staff commands, so everyone except Builders and the media team gets their rank role AND Staff.
  // /staff set does both at once (features/staffranks.ts).
  { key: "owner", name: "👑 Owner", color: 0xff6b8b, hoist: true, mentionable: false },
  // Runs the whole team, Admins included. Same powers as Admin, but above it so Admins can't touch it.
  { key: "headManager", name: "🎩 Head Manager", color: 0xd9f25a, hoist: true, mentionable: false, perms: [P.Administrator] },
  { key: "admin", name: "⚡ Admin", color: 0xff8f5c, hoist: true, mentionable: true, aliases: ["Administrator"], perms: [P.Administrator] },
  { key: "dev", name: "💻 Developer", color: 0x2ee6c5, hoist: true, mentionable: false, aliases: ["Dev"], perms: [] },
  { key: "srMod", name: "🛡 Sr. Moderator", color: 0x8c9eff, hoist: true, mentionable: false, aliases: ["Senior Moderator", "Sr Mod"], perms: MOD_PERMS },
  { key: "mod", name: "🔨 Moderator", color: 0x4da3ff, hoist: true, mentionable: true, aliases: ["Mod"], perms: MOD_PERMS },
  { key: "trialMod", name: "🧊 Trial Moderator", color: 0x8cc4ff, hoist: true, mentionable: false, aliases: ["Trial Mod"], perms: HELPER_PERMS },
  { key: "helper", name: "🛟 Helper", color: 0x4fd8ff, hoist: true, mentionable: true, perms: HELPER_PERMS },
  { key: "srMedia", name: "🎥 Sr. Media Manager", color: 0xff5cc8, hoist: true, mentionable: false, aliases: ["Senior Media Manager"], perms: [] },
  { key: "media", name: "📸 Media Manager", color: 0xf7a1d8, hoist: true, mentionable: false, perms: [] },
  { key: "jrMedia", name: "📱 Jr. Media Manager", color: 0xffc9ec, hoist: true, mentionable: false, aliases: ["Junior Media Manager"], perms: [] },
  { key: "builder", name: "🧱 Builder", color: 0x7bd66b, hoist: true, mentionable: false },
  { key: "staff", name: "Staff", color: 0, hoist: false, mentionable: true, aliases: ["Staff Team"] },
  { key: "founder", name: "🌟 Founder", color: 0xffd54f, hoist: true, mentionable: false },
  { key: "creator", name: "🎬 Creator", color: 0xc09bff, hoist: true, mentionable: false, aliases: ["Content Creator"] },
  // Last month's trivia winner. The bot moves it on the 1st of each month (features/trivia.ts).
  { key: "triviaChampion", name: "🏆 Trivia Champion", color: 0xffe9a8, hoist: true, mentionable: false, aliases: ["Trivia Champion"] },
  // Other bot accounts (music, tickets...). The bot gives it to every bot account automatically.
  { key: "bots", name: "🤖 Bots", color: 0x93a4b8, hoist: true, mentionable: false, aliases: ["Bot"], perms: [] },
  // Playtime ranks, earned in game (VetoCore ranks.playtime). Not shown separately, only coloured.
  { key: "legend", name: "🔥 Legend", color: 0xffb22e, hoist: false, mentionable: false },
  { key: "veteran", name: "🏔 Veteran", color: 0x5fb0e8, hoist: false, mentionable: false },
  { key: "explorer", name: "🧭 Explorer", color: 0x7fe3dc, hoist: false, mentionable: false },
  { key: "settler", name: "⛺ Settler", color: 0xb4c4d4, hoist: false, mentionable: false },
  { key: "clanLeader", name: "🚩 Clan Leader", color: 0xe0a070, hoist: false, mentionable: false },
  { key: "member", name: "❄ Member", color: 0xcdebff, hoist: false, mentionable: false },
  { key: "linked", name: "🔗 Linked", color: 0, hoist: false, mentionable: false },
  { key: "pingEvents", name: "🎉 Events Ping", color: 0, hoist: false, mentionable: false },
  { key: "pingVote", name: "🏛 Town Ping", color: 0, hoist: false, mentionable: false },
  { key: "pingDevlog", name: "🛠 Dev-log Ping", color: 0, hoist: false, mentionable: false },
];
export const BOOSTER_COLOR = 0xf47fff;

/**
 * Who can do what in a channel.
 * - public: everyone reads and talks
 * - readonly: everyone reads, only staff post (info, news, bot panels)
 * - linked: everyone reads, only players with a linked Minecraft account talk
 * - staff: only staff can see it
 * - hidden: nobody but staff and the bot (ticket channels set their own access)
 * - verify: the only thing new members see. Verifying gives Member, which hides it again
 *
 * Everything except "verify" needs the Member role to see, so new people must verify first.
 */
export type Access = "verify" | "public" | "readonly" | "linked" | "staff" | "hidden";

export type ChannelKey =
  | "verify"
  | "welcome" | "about" | "rules" | "guide" | "howToJoin" | "linkAccount" | "roles"
  | "announcements" | "devlog" | "events" | "vetoVote" | "serverStatus"
  | "changelog" | "devChangelog"
  | "general" | "mcChat" | "suggestions" | "clans" | "trading" | "creators" | "screenshots" | "botCommands"
  | "counting" | "games" | "apply" | "applications"
  | "voiceHangout" | "voiceGaming"
  | "support"
  | "staffChat" | "rulesHelper" | "rulesMod" | "rulesAdmin" | "rulesDev" | "staffLog" | "modLog" | "anticheat" | "serverLog" | "ticketLogs";

export type CategoryKey = "verify" | "start" | "news" | "community" | "fun" | "voice" | "support" | "tickets" | "staff";

export interface ChannelSpec {
  key: ChannelKey;
  name: string;
  voice?: boolean;
  topic?: string;
  access: Access;
  aliases?: string[];
  /** Staff channels only: just these ranks see it (read-only), instead of all Staff. */
  ranks?: RoleKey[];
  /** Extra permissions here for roles that aren't Staff, on top of `access`. */
  extra?: Partial<Record<RoleKey, bigint[]>>;
}

export interface CategorySpec {
  key: CategoryKey;
  name: string;
  access: Access;
  aliases?: string[];
  channels: ChannelSpec[];
}

export const LAYOUT: CategorySpec[] = [
  {
    key: "verify", name: "▬ ✅ VERIFY ▬", access: "verify", channels: [
      { key: "verify", name: "✅・verify", access: "verify", topic: "Press Verify to unlock the server", aliases: ["verification"] },
    ],
  },
  {
    key: "start", name: "▬ ❄ START HERE ▬", access: "readonly", channels: [
      { key: "welcome", name: "👋・welcome", access: "readonly", topic: "Welcome to Veto SMP. New members are greeted here" },
      { key: "about", name: "ℹ・about-us", access: "readonly", topic: "Who we are, our website and our social media", aliases: ["about"] },
      { key: "rules", name: "📜・rules", access: "readonly", topic: "Read these. Not knowing them is not an excuse." },
      { key: "guide", name: "📘・guide", access: "readonly", topic: "How everything works. Pick a page from the menu", aliases: ["server-guide", "info"] },
      { key: "howToJoin", name: "❓・how-to-join", access: "readonly", topic: "Server address, versions, first steps" },
      { key: "linkAccount", name: "🔗・link-account", access: "readonly", topic: "Link your Minecraft account for perks", aliases: ["link"] },
      { key: "roles", name: "🎭・roles", access: "readonly", topic: "Pick which pings you want" },
    ],
  },
  {
    key: "news", name: "▬ 📣 NEWS ▬", access: "readonly", channels: [
      { key: "announcements", name: "📣・announcements", access: "readonly", topic: "Big news only: launch, seasons, new features", extra: { media: MEDIA_POST, srMedia: MEDIA_LEAD } },
      { key: "vetoVote", name: "🏛・town-hall", access: "readonly", topic: "The mayor, the election and this month's rules. Link your account to take part.", aliases: ["veto-vote", "🗳・veto-vote"] },
      { key: "events", name: "🎉・events", access: "readonly", topic: "A new event every Saturday, 7 PM Amman. Get the Events Ping in 🎭・roles", extra: MEDIA_TEAM },
      { key: "serverStatus", name: "📊・server-status", access: "readonly", topic: "Live server status" },
      { key: "devlog", name: "🛠・dev-log", access: "readonly", topic: "Behind the scenes: what we're building next", extra: MEDIA_TEAM },
      { key: "changelog", name: "📝・changelog", access: "readonly", topic: "What's new on the server, in plain words" },
    ],
  },
  {
    key: "community", name: "▬ 💬 COMMUNITY ▬", access: "public", channels: [
      { key: "general", name: "💬・general", access: "public", topic: "Talk about anything. Keep it friendly. Need help? 🎫・support" },
      { key: "mcChat", name: "🎮・mc-chat", access: "linked", topic: "Live in-game chat. Link your account to talk here.", aliases: ["mc-chat", "minecraft-chat", "bridge"] },
      { key: "suggestions", name: "💡・suggestions", access: "public", topic: "One idea per message. Vote with 👍 👎, discuss in the thread." },
      { key: "clans", name: "🛡・clans", access: "public", topic: "Find a clan or recruit for yours. Say what you do and who you want" },
      { key: "trading", name: "💰・trading", access: "public", topic: "Buy, sell, trade. In-game items and money only, never real money" },
      { key: "creators", name: "🎬・creators", access: "public", topic: "Post your Veto clips. Good ones get the Creator tag and a feature.", extra: { srMedia: MEDIA_LEAD } },
      { key: "screenshots", name: "📸・screenshots", access: "public", topic: "Show off your builds" },
    ],
  },
  {
    key: "fun", name: "▬ 🎲 FUN ▬", access: "public", channels: [
      { key: "counting", name: "🔢・counting", access: "public", topic: "Count up one number at a time. Same person twice in a row or a wrong number = back to 1." },
      { key: "games", name: "🎲・games", access: "public", topic: "Minecraft trivia: easy 10 XP, medium 25, hard 50. Daily one at 6 PM (Amman). /trivia, /gametop, /gamexp" },
      { key: "botCommands", name: "🤖・bot-commands", access: "public", topic: "/stats, /top, /online, /rank, /levels. Level-ups show here too" },
    ],
  },
  {
    key: "voice", name: "▬ 🔊 VOICE ▬", access: "public", channels: [
      { key: "voiceHangout", name: "🔊・Hangout", voice: true, access: "public" },
      { key: "voiceGaming", name: "🎮・Gaming", voice: true, access: "public" },
    ],
  },
  {
    key: "support", name: "▬ 🎫 SUPPORT ▬", access: "readonly", channels: [
      { key: "support", name: "🎫・support", access: "readonly", topic: "Get help, report a player or bug, or appeal a punishment" },
      { key: "apply", name: "📝・apply", access: "readonly", topic: "Apply for Helper, Builder or Developer" },
    ],
  },
  {
    // Private ticket channels go here. Hidden: each ticket gives its owner access to just their channel.
    key: "tickets", name: "▬ 🎟 TICKETS ▬", access: "hidden", aliases: ["Tickets"], channels: [],
  },
  {
    key: "staff", name: "▬ 🛡 STAFF ▬", access: "staff", channels: [
      { key: "staffChat", name: "🛡・staff-chat", access: "staff", topic: "Staff only. What's said here stays here", extra: MEDIA_TEAM },
      { key: "devChangelog", name: "🧰・dev-changelog", access: "staff", topic: "Every merged change, technical. Press Tell players once it's live to post it in 📝・changelog" },
      // Rank rules: each rank sees its own channel plus every one below it. Text: docs/staff-rules/*.md
      { key: "rulesHelper", name: "📗・helper-rules", access: "staff", topic: "Rules and strikes for Helpers and up", ranks: ["helper", "trialMod", "mod", "srMod", "admin", "headManager", "owner"] },
      { key: "rulesMod", name: "📘・mod-rules", access: "staff", topic: "Rules and strikes for Mods", ranks: ["trialMod", "mod", "srMod", "admin", "headManager", "owner"] },
      { key: "rulesAdmin", name: "📕・admin-rules", access: "staff", topic: "Rules for Admins", ranks: ["admin", "headManager", "owner"] },
      { key: "rulesDev", name: "📙・dev-rules", access: "staff", topic: "Rules for Developers", ranks: ["dev", "admin", "headManager", "owner"] },
      { key: "applications", name: "📥・applications", access: "staff", topic: "Staff applications: Interview, Accept or Deny" },
      { key: "staffLog", name: "📋・staff-log", access: "staff", topic: "Ticket transcripts and server alerts", aliases: ["staff-log"] },
      { key: "modLog", name: "🔨・mod-log", access: "staff", topic: "Automod, AI flags, warns, timeouts and bans" },
      { key: "anticheat", name: "🚨・anticheat", access: "staff", topic: "Vulcan alerts and punishments from the server" },
      { key: "serverLog", name: "🧾・server-log", access: "staff", topic: "Deleted and edited messages, joins and leaves" },
      { key: "ticketLogs", name: "🗂・ticket-logs", access: "staff", topic: "Closed ticket transcripts and summaries" },
    ],
  },
];

/** Strips emoji, dots and decorations so "🎮・mc-chat" and "mc-chat" count as the same channel. */
export function simplifyName(name: string): string {
  return name.toLowerCase().replace(/[^a-z0-9]+/g, " ").trim();
}

export function matchesName(actual: string, spec: { name: string; aliases?: string[] }): boolean {
  const simple = simplifyName(actual);
  return [spec.name, ...(spec.aliases ?? [])].some((n) => simplifyName(n) === simple);
}
