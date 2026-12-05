/**
 * Minecraft trivia. One question a day at 6 PM Amman time in #games, and /trivia for one now.
 * Four buttons, one guess each. The first right answer wins 100 chat XP.
 */
import {
  ActionRowBuilder, ButtonBuilder, ButtonStyle, EmbedBuilder, MessageFlags,
  type ButtonInteraction, type ChatInputCommandInteraction,
} from "discord.js";
import { EMBED } from "../brand.js";
import type { Ctx } from "../context.js";
import { channelOf } from "../context.js";

export interface Question { q: string; options: [string, string, string, string]; answer: 0 | 1 | 2 | 3 }

export const QUESTIONS: Question[] = [
  { q: "Which pickaxe is the weakest that can mine obsidian?", options: ["Iron", "Diamond", "Stone", "Gold"], answer: 1 },
  { q: "How many Eyes of Ender fill a whole End portal?", options: ["8", "10", "12", "16"], answer: 2 },
  { q: "Which mob drops blaze rods?", options: ["Ghast", "Blaze", "Magma Cube", "Wither Skeleton"], answer: 1 },
  { q: "What is a Nether portal frame made of?", options: ["Crying obsidian", "Netherrack", "Obsidian", "Blackstone"], answer: 2 },
  { q: "How many iron blocks build an iron golem?", options: ["2", "3", "4", "5"], answer: 2 },
  { q: "What do you feed a wolf to tame it?", options: ["Raw beef", "Bone", "Rotten flesh", "Cookie"], answer: 1 },
  { q: "How many ender pearls fit in one stack?", options: ["8", "16", "32", "64"], answer: 1 },
  { q: "What do you get when you smelt sand?", options: ["Glass", "Sandstone", "Clay", "Quartz"], answer: 0 },
  { q: "Where do mooshrooms spawn?", options: ["Dark forest", "Swamp", "Mushroom fields", "Plains"], answer: 2 },
  { q: "Which food breeds pigs?", options: ["Wheat", "Carrots", "Seeds", "Apples"], answer: 1 },
  { q: "In which dimension do you find ancient debris?", options: ["Overworld", "The End", "The Nether", "Deep Dark only"], answer: 2 },
  { q: "What is the highest normal level of Sharpness?", options: ["III", "IV", "V", "X"], answer: 2 },
  { q: "Which of these mobs drops gunpowder?", options: ["Creeper", "Zombie", "Spider", "Skeleton"], answer: 0 },
  { q: "How many hearts does a player have at full health?", options: ["8", "10", "12", "20"], answer: 1 },
  { q: "Which helmet gives you extra time to breathe underwater?", options: ["Chainmail", "Gold", "Turtle shell", "Leather"], answer: 2 },
  { q: "A villager next to a lectern becomes a…", options: ["Cleric", "Librarian", "Cartographer", "Mason"], answer: 1 },
  { q: "Which mob guards ocean monuments?", options: ["Drowned", "Guardian", "Witch", "Pillager"], answer: 1 },
  { q: "What do you throw to find a stronghold?", options: ["Ender pearl", "Eye of Ender", "Snowball", "Fire charge"], answer: 1 },
  { q: "What is the boss of the End called?", options: ["The Wither", "Elder Guardian", "Ender Dragon", "Warden"], answer: 2 },
  { q: "Which armor material is the strongest?", options: ["Diamond", "Netherite", "Iron", "Chainmail"], answer: 1 },
  { q: "How many slots does a single chest have?", options: ["18", "27", "36", "54"], answer: 1 },
  { q: "Which mob drops shulker shells?", options: ["Endermite", "Shulker", "Phantom", "Enderman"], answer: 1 },
  { q: "What saves you from dying once if you hold it?", options: ["Golden apple", "Totem of Undying", "Nether star", "Heart of the Sea"], answer: 1 },
  { q: "Which mob trades with you for gold ingots?", options: ["Piglin", "Villager", "Wandering Trader", "Hoglin"], answer: 0 },
  { q: "What do you craft from 3 wool and 3 planks?", options: ["Banner", "Bed", "Carpet", "Painting"], answer: 1 },
  { q: "Which block makes a beacon's base?", options: ["Iron blocks", "Obsidian", "Glass", "Quartz"], answer: 0 },
  { q: "What does a fully grown sniffer dig up?", options: ["Bones", "Seeds", "Emeralds", "Truffles"], answer: 1 },
  { q: "Which mob can only be found in the Deep Dark?", options: ["Warden", "Allay", "Breeze", "Vex"], answer: 0 },
];

interface Live { answer: number; guessed: Set<string>; winner?: string; question: Question }
const live = new Map<string, Live>();
const LETTERS = ["A", "B", "C", "D"];

export function pickQuestion(random = Math.random): Question {
  return QUESTIONS[Math.floor(random() * QUESTIONS.length)]!;
}

function build(question: Question, reveal?: { winner?: string }) {
  const embed = new EmbedBuilder().setColor(EMBED).setTitle("🎲 Minecraft trivia").setDescription(
    `**${question.q}**\n\n` + question.options.map((o, i) => `${LETTERS[i]}. ${o}`).join("\n") +
      (reveal ? `\n\n✅ Answer: **${LETTERS[question.answer]}. ${question.options[question.answer]}**` +
        (reveal.winner ? `\n🏆 First right: <@${reveal.winner}> (+100 XP)` : "\nNobody got it!")
        : "\n\nOne guess each. First right answer wins **100 XP**. Ends in 10 minutes."),
  );
  const row = new ActionRowBuilder<ButtonBuilder>().addComponents(
    question.options.map((_, i) => new ButtonBuilder().setCustomId(`trivia:${i}`).setLabel(LETTERS[i]!)
      .setStyle(ButtonStyle.Secondary).setDisabled(!!reveal)),
  );
  return { embeds: [embed], components: [row] };
}

async function post(ctx: Ctx, channel: { send: (o: never) => Promise<import("discord.js").Message> }) {
  const question = pickQuestion();
  const msg = await channel.send(build(question) as never);
  live.set(msg.id, { answer: question.answer, guessed: new Set(), question });
  setTimeout(() => {
    const state = live.get(msg.id);
    live.delete(msg.id);
    if (state) void msg.edit(build(question, { winner: state.winner })).catch(() => undefined);
  }, 10 * 60 * 1000).unref();
  return msg;
}

export async function handleTriviaCommand(ctx: Ctx, interaction: ChatInputCommandInteraction) {
  if (!interaction.channel?.isSendable()) return;
  const allowed = [ctx.store.channel("games"), ctx.store.channel("botCommands")];
  if (!allowed.includes(interaction.channelId)) {
    return void (await interaction.reply({ content: `Use this in <#${ctx.store.channel("games")}>.`, flags: MessageFlags.Ephemeral }));
  }
  if ([...live.values()].length >= 2) {
    return void (await interaction.reply({ content: "Two questions are already running. Answer those first!", flags: MessageFlags.Ephemeral }));
  }
  await interaction.reply({ content: "Here's one:", allowedMentions: { parse: [] } });
  await post(ctx, interaction.channel as never);
}

export async function handleTriviaButton(ctx: Ctx, interaction: ButtonInteraction, choice: number) {
  const state = live.get(interaction.message.id);
  if (!state) return void (await interaction.reply({ content: "This question has ended.", flags: MessageFlags.Ephemeral }));
  if (state.guessed.has(interaction.user.id)) return void (await interaction.reply({ content: "One guess each!", flags: MessageFlags.Ephemeral }));
  state.guessed.add(interaction.user.id);
  if (choice !== state.answer) return void (await interaction.reply({ content: "❌ Nope.", flags: MessageFlags.Ephemeral }));
  if (state.winner) return void (await interaction.reply({ content: "✅ Right, but someone was faster.", flags: MessageFlags.Ephemeral }));
  state.winner = interaction.user.id;
  ctx.store.updateLazy((s) => {
    const entry = s.xp[interaction.user.id] ?? { xp: 0, last: 0 };
    s.xp[interaction.user.id] = { xp: entry.xp + 100, last: entry.last };
  });
  live.delete(interaction.message.id);
  await interaction.update(build(state.question, { winner: interaction.user.id }));
}

/** Today's date and hour in Amman, for the daily question. */
export function ammanNow(date = new Date()): { day: string; hour: number } {
  const parts = new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Amman", year: "numeric", month: "2-digit", day: "2-digit", hour: "2-digit", hourCycle: "h23" })
    .formatToParts(date);
  const get = (t: string) => parts.find((p) => p.type === t)?.value ?? "";
  return { day: `${get("year")}-${get("month")}-${get("day")}`, hour: Number(get("hour")) };
}

export function startDailyTrivia(ctx: Ctx) {
  setInterval(() => {
    const { day, hour } = ammanNow();
    if (hour < 18 || ctx.store.get().trivia.lastDaily === day) return;
    ctx.store.update((s) => { s.trivia.lastDaily = day; });
    void channelOf(ctx, "games").then((c) => c && post(ctx, c as never)).catch((e) => console.warn("Daily trivia failed:", e));
  }, 60_000).unref();
}
