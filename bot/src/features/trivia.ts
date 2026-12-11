/**
 * Minecraft trivia in three levels: 🟢 easy, 🟡 medium, 🔴 hard. First right answer wins Game XP
 * by level (TRIVIA_XP, default 10/25/50). One question a day at 6 PM Amman time in #games, and
 * /trivia [level] for one now.
 *
 * Game XP goes three places:
 *  1. the monthly board (/gametop). On the 1st (Amman midnight) the top player gets the
 *     🏆 Trivia Champion role until next month, and the board starts again from zero;
 *  2. their wallet balance (features/wallet.ts), which never resets and is what the store will spend;
 *  3. their chat XP, so /rank levels still move.
 */
import {
  ActionRowBuilder, ButtonBuilder, ButtonStyle, MessageFlags,
  type ButtonInteraction, type ChatInputCommandInteraction, type EmbedBuilder, type User,
} from "discord.js";
import { brandEmbed, COLORS } from "../brand.js";
import type { Config } from "../config.js";
import type { Ctx } from "../context.js";
import { channelOf, guildOf, postTo } from "../context.js";
import type { GamesState, State } from "../setup/state.js";
import { BANK, LEVELS, type Level, type Question } from "./questions.js";
import { accountOf, earnIn } from "./wallet.js";

export { BANK, LEVELS, type Level, type Question };

/** Every question in one list (all levels). */
export const QUESTIONS: Question[] = LEVELS.flatMap((l) => BANK[l]);

export const LEVEL_STYLE: Record<Level, { emoji: string; label: string; color: number }> = {
  easy: { emoji: "🟢", label: "Easy", color: COLORS.green },
  medium: { emoji: "🟡", label: "Medium", color: COLORS.gold },
  hard: { emoji: "🔴", label: "Hard", color: COLORS.red },
};

const ROUND_MS = 10 * 60 * 1000;
/** How long one person waits between /trivia calls. */
const ASK_COOLDOWN_MS = 2 * 60 * 1000;
const LETTERS = ["A", "B", "C", "D"];

interface Live { level: Level; xp: number; guessed: Set<string>; winner?: string; paid?: number; question: Question }
const live = new Map<string, Live>();
const lastAsk = new Map<string, number>();
/** Recently asked question texts, so the same one doesn't come up twice in a row. */
const recent: string[] = [];

// ---- Time (Amman) ----------------------------------------------------------

/** Today's date and hour in Amman, for the daily question and the monthly reset. */
export function ammanNow(date = new Date()): { day: string; hour: number; month: string } {
  const parts = new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Amman", year: "numeric", month: "2-digit", day: "2-digit", hour: "2-digit", hourCycle: "h23" })
    .formatToParts(date);
  const get = (t: string) => parts.find((p) => p.type === t)?.value ?? "";
  return { day: `${get("year")}-${get("month")}-${get("day")}`, hour: Number(get("hour")), month: `${get("year")}-${get("month")}` };
}

/** "2026-12" -> "December 2026". */
export function monthLabel(month: string): string {
  const [y, m] = month.split("-").map(Number);
  return new Date(Date.UTC(y!, m! - 1, 15)).toLocaleString("en-US", { month: "long", year: "numeric", timeZone: "UTC" });
}

/** When the board for `month` resets: the 1st of the next month, midnight Amman (UTC+3, no DST since 2022). */
export function resetAt(month: string): Date {
  const [y, m] = month.split("-").map(Number);
  return new Date(Date.UTC(y!, m!, 1) - 3 * 3600_000);
}

// ---- Questions -------------------------------------------------------------

export function pickLevel(random = Math.random): Level {
  return LEVELS[Math.floor(random() * LEVELS.length)]!;
}

export function pickQuestion(level: Level, random = Math.random): Question {
  const pool = BANK[level].filter((q) => !recent.includes(q.q));
  const list = pool.length ? pool : BANK[level];
  const question = list[Math.floor(random() * list.length)]!;
  recent.push(question.q);
  if (recent.length > 20) recent.shift();
  return question;
}

// ---- Scoring (pure on the state, so tests can run it) -----------------------

/**
 * Pays a right answer: Game XP onto the monthly board, the wallet and chat XP.
 * The daily cap can cut the payout down (or to 0); a capped win still counts as a win.
 */
export function awardIn(state: State, config: Pick<Config, "triviaDailyCap">, userId: string, xp: number, level: Level, now: number): number {
  const { day } = ammanNow(new Date(now));
  const g = state.games;
  if (g.today.day !== day) g.today = { day, by: {} };
  const already = g.today.by[userId] ?? 0;
  const pay = config.triviaDailyCap > 0 ? Math.max(0, Math.min(xp, config.triviaDailyCap - already)) : xp;
  const row = g.board[userId] ?? { xp: 0, wins: 0, at: now };
  g.board[userId] = { xp: row.xp + pay, wins: row.wins + 1, at: pay > 0 ? now : row.at };
  if (pay > 0) {
    g.today.by[userId] = already + pay;
    earnIn(state, userId, pay, `trivia:${level}`, now);
    const chat = state.xp[userId] ?? { xp: 0, last: 0 };
    state.xp[userId] = { xp: chat.xp + pay, last: chat.last };
  }
  return pay;
}

/** This month's board, best first. Ties go to whoever got there first. */
export function standings(g: GamesState): { userId: string; xp: number; wins: number }[] {
  return Object.entries(g.board)
    .filter(([, r]) => r.xp > 0)
    .sort((a, b) => b[1].xp - a[1].xp || a[1].at - b[1].at)
    .map(([userId, r]) => ({ userId, xp: r.xp, wins: r.wins }));
}

export interface Rollover { ended: string; winner: { userId: string; xp: number } | null; previousChampion: string | null }

/**
 * If the month changed, closes the old board: crowns its winner, clears the board.
 * Returns what happened, or null if it's still the same month (or the very first run).
 */
export function rollMonth(g: GamesState, month: string): Rollover | null {
  if (g.month === null) { g.month = month; return null; }
  if (g.month === month) return null;
  const ended = g.month;
  const top = standings(g)[0] ?? null;
  const previousChampion = g.champion?.userId ?? null;
  const winner = top ? { userId: top.userId, xp: top.xp } : null;
  g.champion = winner ? { ...winner, month: ended } : null;
  if (winner) {
    g.history.push({ month: ended, ...winner });
    if (g.history.length > 24) g.history.splice(0, g.history.length - 24);
  }
  g.board = {};
  g.month = month;
  return { ended, winner, previousChampion };
}

// ---- Discord ---------------------------------------------------------------

function build(live: Live, reveal = false) {
  const { question, level, xp } = live;
  const style = LEVEL_STYLE[level];
  const footer = reveal
    ? `\n\n✅ Answer: **${LETTERS[question.answer]}. ${question.options[question.answer]}**` +
      (live.winner ? `\n🏆 First right: <@${live.winner}> (+${live.paid ?? xp} Game XP${live.paid === 0 ? ", daily cap reached" : ""})` : "\nNobody got it!")
    : `\n\nOne guess each. First right answer wins **${xp} Game XP**. Ends in 10 minutes.`;
  const embed = brandEmbed(style.color)
    .setTitle(`🎲 Minecraft trivia · ${style.emoji} ${style.label} · ${xp} XP`)
    .setDescription(`**${question.q}**\n\n` + question.options.map((o, i) => `${LETTERS[i]}. ${o}`).join("\n") + footer);
  const row = new ActionRowBuilder<ButtonBuilder>().addComponents(
    question.options.map((_, i) => new ButtonBuilder().setCustomId(`trivia:${i}`).setLabel(LETTERS[i]!)
      .setStyle(ButtonStyle.Secondary).setDisabled(reveal)),
  );
  return { embeds: [embed], components: [row] };
}

async function post(ctx: Ctx, channel: { send: (o: never) => Promise<import("discord.js").Message> }, level: Level) {
  const state: Live = { level, xp: ctx.config.triviaXp[level], guessed: new Set(), question: pickQuestion(level) };
  const msg = await channel.send(build(state) as never);
  live.set(msg.id, state);
  setTimeout(() => {
    if (!live.delete(msg.id)) return;
    void msg.edit(build(state, true)).catch(() => undefined);
  }, ROUND_MS).unref();
  return msg;
}

export async function handleTriviaCommand(ctx: Ctx, interaction: ChatInputCommandInteraction) {
  if (!interaction.channel?.isSendable()) return;
  const allowed = [ctx.store.channel("games"), ctx.store.channel("botCommands")];
  if (!allowed.includes(interaction.channelId)) {
    return void (await interaction.reply({ content: `Use this in <#${ctx.store.channel("games")}>.`, flags: MessageFlags.Ephemeral }));
  }
  if (live.size >= 2) {
    return void (await interaction.reply({ content: "Two questions are already running. Answer those first!", flags: MessageFlags.Ephemeral }));
  }
  const last = lastAsk.get(interaction.user.id) ?? 0;
  if (Date.now() - last < ASK_COOLDOWN_MS) {
    const at = Math.ceil((last + ASK_COOLDOWN_MS) / 1000);
    return void (await interaction.reply({ content: `Slow down! You can ask for another <t:${at}:R>.`, flags: MessageFlags.Ephemeral }));
  }
  lastAsk.set(interaction.user.id, Date.now());
  const picked = interaction.options.getString("level");
  const level = picked && (LEVELS as string[]).includes(picked) ? (picked as Level) : pickLevel();
  await interaction.reply({ content: `Here's a ${LEVEL_STYLE[level].emoji} **${LEVEL_STYLE[level].label}** one:`, allowedMentions: { parse: [] } });
  await post(ctx, interaction.channel as never, level);
}

export async function handleTriviaButton(ctx: Ctx, interaction: ButtonInteraction, choice: number) {
  const state = live.get(interaction.message.id);
  if (!state) return void (await interaction.reply({ content: "This question has ended.", flags: MessageFlags.Ephemeral }));
  if (state.guessed.has(interaction.user.id)) return void (await interaction.reply({ content: "One guess each!", flags: MessageFlags.Ephemeral }));
  state.guessed.add(interaction.user.id);
  if (choice !== state.question.answer) return void (await interaction.reply({ content: "❌ Nope.", flags: MessageFlags.Ephemeral }));
  if (state.winner) return void (await interaction.reply({ content: "✅ Right, but someone was faster.", flags: MessageFlags.Ephemeral }));
  state.winner = interaction.user.id;
  live.delete(interaction.message.id);
  let paid = 0;
  ctx.store.update((s) => { paid = awardIn(s, ctx.config, interaction.user.id, state.xp, state.level, Date.now()); });
  state.paid = paid;
  await interaction.update(build(state, true));
}

/** /gametop: this month's trivia board. */
export function gameTopEmbed(ctx: Ctx): EmbedBuilder {
  const g = ctx.store.get().games;
  const month = g.month ?? ammanNow().month;
  const rows = standings(g).slice(0, 10);
  const medals = ["🥇", "🥈", "🥉"];
  const lines = rows.map((r, i) => `${medals[i] ?? `**${i + 1}.**`} <@${r.userId}> · **${r.xp}** XP · ${r.wins} right`);
  const embed = brandEmbed().setTitle(`🏆 Trivia leaderboard · ${monthLabel(month)}`).setDescription(
    (lines.join("\n") || "Nobody has scored yet this month. `/trivia` to start!") +
      `\n\nResets <t:${Math.floor(resetAt(month).getTime() / 1000)}:R>. #1 gets the **🏆 Trivia Champion** role for a month.`,
  );
  if (g.champion) embed.addFields({ name: "Current champion", value: `<@${g.champion.userId}> · ${monthLabel(g.champion.month)} · ${g.champion.xp} XP` });
  embed.addFields({ name: "XP per right answer", value: LEVELS.map((l) => `${LEVEL_STYLE[l].emoji} ${LEVEL_STYLE[l].label} **${ctx.config.triviaXp[l]}**`).join(" · ") });
  return embed;
}

/** /gamexp: someone's Game XP balance and this month's place. */
export function gameXpEmbed(ctx: Ctx, user: User): EmbedBuilder {
  const s = ctx.store.get();
  const account = accountOf(s, user.id);
  const board = standings(s.games);
  const place = board.findIndex((r) => r.userId === user.id);
  const month = s.games.board[user.id];
  return brandEmbed().setAuthor({ name: user.username, iconURL: user.displayAvatarURL() }).setTitle("🎟 Game XP").addFields(
    { name: "Balance", value: `**${account.balance}** XP`, inline: true },
    { name: "This month", value: month ? `${month.xp} XP · ${month.wins} right` : "Not played yet", inline: true },
    { name: "Place", value: place >= 0 ? `#${place + 1} of ${board.length}` : "-", inline: true },
  ).setDescription("Win trivia to earn it. Your balance never resets. **Store coming soon** to spend it.");
}

export async function handleGameTop(ctx: Ctx, interaction: ChatInputCommandInteraction) {
  await interaction.reply({ embeds: [gameTopEmbed(ctx)], allowedMentions: { parse: [] } });
}

export async function handleGameXp(ctx: Ctx, interaction: ChatInputCommandInteraction) {
  const user = interaction.options.getUser("user") ?? interaction.user;
  await interaction.reply({ embeds: [gameXpEmbed(ctx, user)], allowedMentions: { parse: [] } });
}

/** New month: move the champion role and announce. */
async function crown(ctx: Ctx, result: Rollover) {
  const guild = guildOf(ctx);
  const roleId = ctx.store.role("triviaChampion");
  if (guild && roleId) {
    await guild.members.fetch().catch(() => undefined);
    const role = guild.roles.cache.get(roleId);
    for (const member of role?.members.values() ?? []) {
      if (member.id !== result.winner?.userId) await member.roles.remove(roleId, "Trivia month ended").catch((e) => console.warn("Trivia role remove failed:", (e as Error).message));
    }
    if (result.winner) {
      const member = await guild.members.fetch(result.winner.userId).catch(() => null);
      if (member) await member.roles.add(roleId, `Trivia Champion ${monthLabel(result.ended)}`).catch((e) => console.warn("Trivia role add failed:", (e as Error).message));
    }
  } else if (!roleId) {
    console.warn("No Trivia Champion role yet. Run /setup once so the bot makes it.");
  }
  const embed = brandEmbed(COLORS.gold).setTitle(`🏆 Trivia Champion · ${monthLabel(result.ended)}`).setDescription(
    result.winner
      ? `<@${result.winner.userId}> won the month with **${result.winner.xp} Game XP**!\n` +
        "They hold the **🏆 Trivia Champion** title until next month.\n\nThe board is back at zero. `/trivia` to start climbing."
      : "Nobody played trivia last month, so no champion. The board is open: `/trivia`!",
  );
  const mention = result.winner ? { users: [result.winner.userId] } : { parse: [] as never[] };
  for (const key of ["announcements", "games"] as const) {
    await postTo(ctx, key, { content: result.winner ? `<@${result.winner.userId}>` : undefined, embeds: [embed], allowedMentions: mention });
  }
}

export function checkMonth(ctx: Ctx, now = new Date()) {
  let result: Rollover | null = null;
  const { month } = ammanNow(now);
  if (ctx.store.get().games.month === month) return;
  ctx.store.update((s) => { result = rollMonth(s.games, month); });
  if (result) void crown(ctx, result).catch((e) => console.warn("Trivia month rollover failed:", e));
}

export function startDailyTrivia(ctx: Ctx) {
  const tick = () => {
    checkMonth(ctx);
    const { day, hour } = ammanNow();
    if (hour < 18 || ctx.store.get().trivia.lastDaily === day) return;
    ctx.store.update((s) => { s.trivia.lastDaily = day; });
    void channelOf(ctx, "games").then((c) => c && post(ctx, c as never, pickLevel())).catch((e) => console.warn("Daily trivia failed:", e));
  };
  tick();
  setInterval(tick, 60_000).unref();
}
