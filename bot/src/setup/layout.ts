/**
 * The whole Discord server, written down as data. /setup makes Discord match this.
 * Change a name, colour or channel here, redeploy, run /setup again. That's it.
 */

export type RoleKey =
  | "owner" | "staff" | "founder" | "clanLeader" | "member" | "linked"
  | "pingEvents" | "pingVote" | "pingDevlog";

export interface RoleSpec {
  key: RoleKey;
  name: string;
  color: number; // 0 = no colour
  hoist: boolean; // shown separately in the member list
  mentionable: boolean;
  aliases?: string[]; // old names /setup should adopt instead of making a duplicate
}

/** Top to bottom. Server Booster is made by Discord itself; /setup only recolours it. */
export const ROLES: RoleSpec[] = [
  { key: "owner", name: "Owner", color: 0xff5c7a, hoist: true, mentionable: false },
  { key: "staff", name: "Staff", color: 0x4fc3f7, hoist: true, mentionable: true, aliases: ["Moderator", "Mod"] },
  { key: "founder", name: "Founder", color: 0xffd54f, hoist: true, mentionable: false },
  { key: "clanLeader", name: "Clan Leader", color: 0xffa24c, hoist: false, mentionable: false },
  { key: "member", name: "Member", color: 0x7ee2a8, hoist: false, mentionable: false },
  { key: "linked", name: "Linked", color: 0, hoist: false, mentionable: false },
  { key: "pingEvents", name: "Events Ping", color: 0, hoist: false, mentionable: false },
  { key: "pingVote", name: "Vote Ping", color: 0, hoist: false, mentionable: false },
  { key: "pingDevlog", name: "Dev-log Ping", color: 0, hoist: false, mentionable: false },
];
export const BOOSTER_COLOR = 0xf47fff;

/**
 * Who can do what in a channel.
 * - public: everyone reads and talks
 * - readonly: everyone reads, only staff post (info, news, bot panels)
 * - linked: everyone reads, only players with a linked Minecraft account talk
 * - staff: only staff can see it
 * - hidden: nobody but staff and the bot (ticket channels set their own access)
 */
export type Access = "public" | "readonly" | "linked" | "staff" | "hidden";

export type ChannelKey =
  | "welcome" | "rules" | "howToJoin" | "linkAccount" | "roles"
  | "announcements" | "devlog" | "events" | "vetoVote" | "serverStatus"
  | "general" | "mcChat" | "clans" | "trading" | "screenshots" | "botCommands"
  | "voiceHangout" | "voiceGaming"
  | "support"
  | "staffChat" | "staffLog" | "modLog";

export type CategoryKey = "start" | "news" | "community" | "voice" | "support" | "staff";

export interface ChannelSpec {
  key: ChannelKey;
  name: string;
  voice?: boolean;
  topic?: string;
  access: Access;
  aliases?: string[];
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
    key: "start", name: "▬ ❄ START HERE ▬", access: "readonly", channels: [
      { key: "welcome", name: "👋・welcome", access: "readonly", topic: "Welcome to Veto SMP" },
      { key: "rules", name: "📜・rules", access: "readonly", topic: "Read these. Not knowing them is not an excuse." },
      { key: "howToJoin", name: "❓・how-to-join", access: "readonly", topic: "Server address, versions, first steps" },
      { key: "linkAccount", name: "🔗・link-account", access: "readonly", topic: "Link your Minecraft account for perks", aliases: ["link"] },
      { key: "roles", name: "🎭・roles", access: "readonly", topic: "Pick which pings you want" },
    ],
  },
  {
    key: "news", name: "▬ 📣 NEWS ▬", access: "readonly", channels: [
      { key: "announcements", name: "📣・announcements", access: "readonly" },
      { key: "devlog", name: "🛠・dev-log", access: "readonly", topic: "Behind the scenes of the relaunch" },
      { key: "events", name: "🎉・events", access: "readonly", topic: "Weekly events" },
      { key: "vetoVote", name: "🗳・veto-vote", access: "readonly", topic: "Vote on next week's server rule. Link your account to vote." },
      { key: "serverStatus", name: "📊・server-status", access: "readonly", topic: "Live server status" },
    ],
  },
  {
    key: "community", name: "▬ 💬 COMMUNITY ▬", access: "public", channels: [
      { key: "general", name: "💬・general", access: "public" },
      { key: "mcChat", name: "🎮・mc-chat", access: "linked", topic: "Live in-game chat. Link your account to talk here.", aliases: ["mc-chat", "minecraft-chat", "bridge"] },
      { key: "clans", name: "🛡・clans", access: "public", topic: "Recruit for your clan" },
      { key: "trading", name: "💰・trading", access: "public", topic: "Buy, sell, trade" },
      { key: "screenshots", name: "📸・screenshots", access: "public", topic: "Show off your builds" },
      { key: "botCommands", name: "🤖・bot-commands", access: "public", topic: "/stats, /top, /online" },
    ],
  },
  {
    key: "voice", name: "▬ 🔊 VOICE ▬", access: "public", channels: [
      { key: "voiceHangout", name: "🔊 Hangout", voice: true, access: "public" },
      { key: "voiceGaming", name: "🎮 Gaming", voice: true, access: "public" },
    ],
  },
  {
    // Ticket channels are created in this category too, each with its own private access.
    key: "support", name: "▬ 🎫 SUPPORT ▬", access: "readonly", aliases: ["Tickets"], channels: [
      { key: "support", name: "🎫・support", access: "readonly", topic: "Get help or appeal a punishment" },
    ],
  },
  {
    key: "staff", name: "▬ 🛡 STAFF ▬", access: "staff", channels: [
      { key: "staffChat", name: "🛡・staff-chat", access: "staff" },
      { key: "staffLog", name: "📋・staff-log", access: "staff", topic: "Ticket transcripts and server alerts", aliases: ["staff-log"] },
      { key: "modLog", name: "🔨・mod-log", access: "staff", topic: "Every warn, kick and ban from Discord" },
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
