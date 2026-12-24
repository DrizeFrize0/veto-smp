/**
 * Text commands like "!ban @someone 7d griefing". Same actions as the slash commands, just typed.
 * The main prefix is "!" by default; admins change it with /prefix. "." always works too.
 */
import { EmbedBuilder, type Message } from "discord.js";
import { brandEmbed } from "./brand.js";
import type { Ctx } from "./context.js";
import { postTo } from "./context.js";
import { escapeMarkdown } from "./format.js";
import { isStaffMember } from "./features/automod.js";
import { mayUse } from "./permissions.js";
import * as mod from "./features/discordmod.js";
import { endGiveaway, startGiveaway } from "./features/giveaways.js";
import { levelsEmbed, rankEmbed } from "./features/levels.js";
import { gameTopEmbed, gameXpEmbed } from "./features/trivia.js";
import { formatStat, formatTop, STAT_LABELS } from "./features/stats.js";
import { avatarEmbed, parsePoll, pollPayload, serverInfo, setAfk, userInfo } from "./features/utility.js";
import { clearWarnings, warningsOf } from "./features/warnings.js";
import { STAT_KEYS, VetoCoreError, type StatKey } from "./vetocore.js";

/** Works next to the main prefix, whatever that is set to. */
export const DOT_PREFIX = ".";

/** Splits on spaces but keeps "quoted text" together. Pure, tested. */
export function tokenize(text: string): string[] {
  return [...text.matchAll(/"([^"]*)"|(\S+)/g)].map((m) => m[1] ?? m[2]!);
}

export function parseCommand(content: string, prefix: string): { name: string; args: string[]; rest: string } | null {
  if (!prefix || !content.startsWith(prefix)) return null;
  // People really do write ". top" in chat, so the dot has to touch the command.
  if (prefix === DOT_PREFIX && /^\s/.test(content.slice(1))) return null;
  const body = content.slice(prefix.length).trim();
  const name = body.split(/\s+/)[0]?.toLowerCase();
  if (!name || !/^[a-z]+$/.test(name)) return null;
  const rest = body.slice(name.length).trim();
  return { name, args: tokenize(rest), rest };
}

/** "<@123…>", "<@!123…>" or a bare ID -> the ID. */
export function userIdFrom(arg: string | undefined): string | null {
  const match = /^<@!?(\d{17,20})>$|^(\d{17,20})$/.exec(arg ?? "");
  return match ? (match[1] ?? match[2])! : null;
}

interface Command {
  usage: string;
  help: string;
  staff?: boolean;
  aliases?: string[];
  run: (ctx: Ctx, message: Message<true>, args: string[], rest: string) => Promise<string | EmbedBuilder | object | void>;
}

async function userArg(ctx: Ctx, arg: string | undefined) {
  const id = userIdFrom(arg);
  return id ? ctx.client.users.fetch(id).catch(() => null) : null;
}

const actor = (m: Message<true>): mod.Actor => ({ member: m.member!, guild: m.guild });
const reasonFrom = (args: string[], from: number) => args.slice(from).join(" ").slice(0, 400) || "No reason given";

export const COMMANDS: Record<string, Command> = {
  help: {
    usage: "help", help: "This list",
    run: async (ctx, m) => {
      const p = ctx.store.get().prefix;
      const staff = isStaffMember(ctx, m.member);
      const lines = Object.entries(COMMANDS).filter(([, c]) => staff || !c.staff)
        .map(([, c]) => `\`${p}${c.usage}\` ${c.help}${c.staff ? " 🛡" : ""}`);
      return brandEmbed().setTitle("Veto bot commands").setDescription(`${lines.join("\n")}\n\n${prefixHint(p)}Everything also works as a / command.`);
    },
  },
  ping: { usage: "ping", help: "Is the bot alive?", run: async (ctx) => `🏓 Pong! ${Math.round(ctx.client.ws.ping)} ms` },
  online: {
    usage: "online", help: "Who's on the Minecraft server",
    run: async (ctx) => {
      try {
        const { online, max, players } = await ctx.api.players();
        return online ? `**${online}/${max}** online: ${players.map((p) => p.name.replace(/_/g, "\\_")).join(", ")}` : `Nobody's online (0/${max}).`;
      } catch (e) {
        if (e instanceof VetoCoreError) return "🔴 The server is offline.";
        throw e;
      }
    },
  },
  stats: {
    usage: "stats [name]", help: "Minecraft stats",
    run: async (ctx, m, args) => {
      const profile = await ctx.api.stats(args[0] ? { name: args[0] } : { discordId: m.author.id }).catch(() => undefined);
      if (profile === undefined) return "🔴 The server is offline.";
      if (!profile) return args[0] ? "Never seen that player." : "You're not linked. Try `stats <name>`.";
      return brandEmbed().setTitle(profile.name).setThumbnail(`https://mc-heads.net/avatar/${profile.uuid}/64`)
        .addFields((Object.keys(STAT_LABELS) as StatKey[]).map((k) => ({ name: STAT_LABELS[k], value: formatStat(k, profile.stats[k] ?? 0), inline: true })));
    },
  },
  top: {
    usage: "top [playtime|deaths|kills|pvp|mined|walked]", help: "Minecraft leaderboards",
    run: async (ctx, _m, args) => {
      const stat = (STAT_KEYS as string[]).includes(args[0] ?? "") ? (args[0] as StatKey) : "playtime";
      const top = await ctx.api.top(stat, 10).catch(() => null);
      if (!top) return "🔴 The server is offline.";
      return brandEmbed().setTitle(`🏆 ${STAT_LABELS[stat]}`).setDescription(formatTop(stat, top.entries));
    },
  },
  rank: { usage: "rank [@user]", help: "Chat level", aliases: ["level"], run: async (ctx, m, args) => rankEmbed(ctx, (await userArg(ctx, args[0])) ?? m.author) },
  levels: { usage: "levels", help: "Chat level leaderboard", aliases: ["leaderboard", "lb"], run: async (ctx) => levelsEmbed(ctx) },
  gametop: { usage: "gametop", help: "This month's trivia leaderboard", aliases: ["triviatop"], run: async (ctx) => gameTopEmbed(ctx) },
  gamexp: { usage: "gamexp [@user]", help: "Game XP balance (for the store)", aliases: ["gxp"], run: async (ctx, m, args) => gameXpEmbed(ctx, (await userArg(ctx, args[0])) ?? m.author) },
  userinfo: {
    usage: "userinfo [@user]", help: "Info about someone", aliases: ["whois", "ui"],
    run: async (ctx, m, args) => {
      const user = (await userArg(ctx, args[0])) ?? m.author;
      return userInfo(ctx, user, await m.guild.members.fetch(user.id).catch(() => null), isStaffMember(ctx, m.member));
    },
  },
  serverinfo: { usage: "serverinfo", help: "Info about this Discord", aliases: ["si"], run: async (_ctx, m) => serverInfo(m.guild) },
  avatar: { usage: "avatar [@user]", help: "Someone's profile picture", aliases: ["av", "pfp"], run: async (ctx, m, args) => avatarEmbed((await userArg(ctx, args[0])) ?? m.author) },
  afk: {
    usage: "afk [reason]", help: "Tell people who ping you that you're away",
    run: async (ctx, m, _a, rest) => { setAfk(ctx, m.author.id, rest); return `💤 You're AFK${rest ? `: ${rest}` : ""}. Talk again to come back.`; },
  },
  poll: {
    usage: "poll Question | Answer 1 | Answer 2", help: "Quick poll (24h)",
    run: async (_ctx, m, _a, rest) => {
      const poll = parsePoll(rest);
      if (!poll) return "Use it like: `poll Pizza or tacos? | Pizza | Tacos` (2-10 answers)";
      await m.channel.send(pollPayload(poll.question, poll.answers, 24) as never);
    },
  },

  // ---- Staff ----
  ban: {
    usage: "ban @user [7d] reason", help: "Ban (add a time for a temp ban)", staff: true,
    run: async (ctx, m, args) => {
      const user = await userArg(ctx, args[0]);
      if (!user) return "Who? `ban @user [7d] reason`";
      const temp = mod.parseDuration(args[1], 365) ? args[1] : null;
      return mod.ban(ctx, actor(m), user, reasonFrom(args, temp ? 2 : 1), { duration: temp });
    },
  },
  unban: {
    usage: "unban <userID> [reason]", help: "Lift a ban", staff: true,
    run: async (ctx, m, args) => { const id = userIdFrom(args[0]); return id ? mod.unban(ctx, actor(m), id, reasonFrom(args, 1)) : "Give their user ID."; },
  },
  kick: {
    usage: "kick @user reason", help: "Kick from the Discord", staff: true,
    run: async (ctx, m, args) => { const user = await userArg(ctx, args[0]); return user ? mod.kick(ctx, actor(m), user, reasonFrom(args, 1)) : "Who?"; },
  },
  softban: {
    usage: "softban @user reason", help: "Kick + delete their last 24h of messages", staff: true,
    run: async (ctx, m, args) => { const user = await userArg(ctx, args[0]); return user ? mod.softban(ctx, actor(m), user, reasonFrom(args, 1)) : "Who?"; },
  },
  timeout: {
    usage: "timeout @user 10m reason", help: "Mute for a while", staff: true, aliases: ["mute"],
    run: async (ctx, m, args) => { const user = await userArg(ctx, args[0]); return user ? mod.timeout(ctx, actor(m), user, args[1] ?? "", reasonFrom(args, 2)) : "Who?"; },
  },
  untimeout: {
    usage: "untimeout @user", help: "Unmute", staff: true, aliases: ["unmute"],
    run: async (ctx, m, args) => { const user = await userArg(ctx, args[0]); return user ? mod.untimeout(ctx, actor(m), user) : "Who?"; },
  },
  warn: {
    usage: "warn @user reason", help: "Warn (3 in a day = auto timeout)", staff: true,
    run: async (ctx, m, args) => { const user = await userArg(ctx, args[0]); return user ? mod.warn(ctx, actor(m), user, reasonFrom(args, 1)) : "Who?"; },
  },
  history: {
    usage: "history @user", help: "Their warnings", staff: true, aliases: ["warnings"],
    run: async (ctx, _m, args) => {
      const id = userIdFrom(args[0]);
      if (!id) return "Who?";
      const list = warningsOf(ctx.store, id).slice(-10).reverse();
      return brandEmbed().setTitle("Warnings (30 days)")
        .setDescription(list.map((w) => `<t:${Math.floor(w.at / 1000)}:R> ${w.reason}`).join("\n") || "Clean.");
    },
  },
  clearwarnings: {
    usage: "clearwarnings @user", help: "Wipe their warnings", staff: true,
    run: async (ctx, m, args) => {
      const id = userIdFrom(args[0]);
      if (id === m.author.id) return "Ask someone else to clear your own.";
      return id ? `Cleared ${clearWarnings(ctx.store, id)} warning(s).` : "Who?";
    },
  },
  purge: {
    usage: "purge <1-100> [@user]", help: "Delete recent messages", staff: true, aliases: ["clear"],
    run: async (_ctx, m, args) => {
      const amount = Math.min(100, Math.max(1, Number(args[0]) || 0));
      if (!Number(args[0])) return "How many? `purge 20`";
      const userId = userIdFrom(args[1]);
      await m.delete().catch(() => undefined);
      const fetched = await m.channel.messages.fetch({ limit: 100 });
      const twoWeeks = Date.now() - 14 * 864e5 + 60_000;
      const targets = [...fetched.values()].filter((x) => x.createdTimestamp > twoWeeks && !x.pinned && (!userId || x.author.id === userId)).slice(0, amount);
      if (!("bulkDelete" in m.channel)) return "Can't purge here.";
      const deleted = targets.length ? await m.channel.bulkDelete(targets, true) : new Map();
      const note = await m.channel.send(`🧹 Deleted ${deleted.size} message(s).`);
      setTimeout(() => void note.delete().catch(() => undefined), 5000);
    },
  },
  slowmode: {
    usage: "slowmode <seconds>", help: "0 = off", staff: true,
    run: async (_ctx, m, args) => {
      const s = Math.min(21600, Math.max(0, Number(args[0]) || 0));
      if (!("setRateLimitPerUser" in m.channel)) return "Can't here.";
      await m.channel.setRateLimitPerUser(s);
      return s ? `🐢 One message every ${s}s.` : "Slowmode off.";
    },
  },
  lock: {
    usage: "lock [reason]", help: "Stop everyone posting here", staff: true,
    run: async (_ctx, m, _a, rest) => {
      if (!("permissionOverwrites" in m.channel)) return "Can't here.";
      await m.channel.permissionOverwrites.edit(m.guild.roles.everyone, { SendMessages: false });
      return `🔒 Locked.${rest ? ` ${rest}` : ""}`;
    },
  },
  unlock: {
    usage: "unlock", help: "Let everyone post again", staff: true,
    run: async (_ctx, m) => {
      if (!("permissionOverwrites" in m.channel)) return "Can't here.";
      await m.channel.permissionOverwrites.edit(m.guild.roles.everyone, { SendMessages: null });
      return "🔓 Unlocked.";
    },
  },
  say: {
    usage: "say <text>", help: "Make the bot say something", staff: true,
    run: async (_ctx, m, _a, rest) => {
      if (!rest) return "Say what?";
      await m.delete().catch(() => undefined);
      await m.channel.send({ content: rest.slice(0, 2000), allowedMentions: { parse: [] } });
    },
  },
  giveaway: {
    usage: "giveaway <1d> <winners> <prize>", help: "Start a giveaway here", staff: true, aliases: ["gstart"],
    run: async (ctx, m, args) => {
      const ms = mod.parseDuration(args[0], 30);
      const winners = Math.min(10, Math.max(1, Number(args[1]) || 0));
      const prize = args.slice(2).join(" ").slice(0, 200);
      if (!ms || !Number(args[1]) || !prize) return "Use it like: `giveaway 1d 1 Diamond pickaxe`";
      await m.delete().catch(() => undefined);
      await startGiveaway(ctx, m.channel as never, m.author.id, prize, ms, winners);
    },
  },
  gend: { usage: "gend <messageID>", help: "End a giveaway now", staff: true, run: async (ctx, _m, args) => endGiveaway(ctx, args[0] ?? "") },
  greroll: { usage: "greroll <messageID>", help: "Pick new giveaway winners", staff: true, run: async (ctx, _m, args) => endGiveaway(ctx, args[0] ?? "", true) },
};

const ALIASES: Record<string, string> = Object.fromEntries(
  Object.entries(COMMANDS).flatMap(([name, c]) => (c.aliases ?? []).map((a) => [a, name])),
);

/** The typed command in a message, or null for normal chat ("...", ".5", ".lol"). Aliases become the real name. */
export function findCommand(content: string, mainPrefix: string): { name: string; command: Command; args: string[]; rest: string } | null {
  for (const prefix of new Set([mainPrefix, DOT_PREFIX])) {
    const parsed = parseCommand(content, prefix);
    if (!parsed) continue;
    const name = Object.hasOwn(ALIASES, parsed.name) ? ALIASES[parsed.name]! : parsed.name;
    if (Object.hasOwn(COMMANDS, name)) return { ...parsed, name, command: COMMANDS[name]! };
  }
  return null;
}

/** One line for the help lists; empty when "." is already the main prefix. */
export function prefixHint(mainPrefix: string): string {
  return mainPrefix === DOT_PREFIX ? "" : `\`${DOT_PREFIX}\` works too, like \`${DOT_PREFIX}help\`. `;
}

/** Staff text commands that don't write their own mod-log entry (bans, kicks, warns and timeouts do). */
const LOGGED = new Set(["purge", "slowmode", "lock", "unlock", "say", "clearwarnings", "giveaway", "gend", "greroll"]);

export async function onPrefixMessage(ctx: Ctx, message: Message) {
  if (!message.inGuild() || message.author.bot || !message.member || message.guildId !== ctx.config.guildId) return;
  const found = findCommand(message.content, ctx.store.get().prefix);
  if (!found) return;
  const { name, command, args, rest } = found;
  const staff = isStaffMember(ctx, message.member);
  if (command.staff && !(staff && mayUse(message.member, name))) {
    await message.reply({ content: staff ? "Your rank can't use that one." : "Staff only.", allowedMentions: { repliedUser: false } }).catch(() => undefined);
    return;
  }
  try {
    const result = await command.run(ctx, message, args, rest);
    if (LOGGED.has(name)) {
      await postTo(ctx, "modLog", `🧾 ${message.author} used \`${name}\` in ${message.channel}: ${escapeMarkdown(rest).slice(0, 300) || "(no text)"}`);
    }
    if (!result) return;
    const body = typeof result === "string" ? { content: result } : result instanceof EmbedBuilder ? { embeds: [result] } : result;
    await message.reply({ ...body, allowedMentions: { parse: [], repliedUser: false } } as never);
  } catch (error) {
    console.error(`Text command ${name} failed:`, error);
    await message.reply({ content: "Something went wrong.", allowedMentions: { repliedUser: false } }).catch(() => undefined);
  }
}
