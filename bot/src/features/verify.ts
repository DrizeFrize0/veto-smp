/**
 * Verification gate. New members only see ✅・verify. They press Verify, answer a tiny sum
 * (stops simple join-bots), and get the Member role, which unlocks every other channel.
 */
import {
  ActionRowBuilder, ButtonBuilder, ButtonStyle, MessageFlags, type ButtonInteraction, type Guild, type GuildMember,
} from "discord.js";
import { COLORS, brandEmbed, staffEmbed } from "../brand.js";
import type { Ctx } from "../context.js";
import { postTo } from "../context.js";
import { allMembers } from "../setup/apply.js";
import { welcomeVerified } from "./welcome.js";

export interface Challenge { question: string; answer: number; options: number[] }

/** "4 + 7" with four shuffled number buttons, one right. Pure, tested. */
export function makeChallenge(random = Math.random): Challenge {
  const a = 2 + Math.floor(random() * 8);
  const b = 2 + Math.floor(random() * 8);
  const answer = a + b;
  const options = new Set([answer]);
  for (const d of [1, -1, 2, -2, 3, 4]) {
    if (options.size >= 4) break;
    if (random() < 0.7) options.add(answer + d);
  }
  for (let d = 5; options.size < 4; d++) options.add(answer + d);
  const shuffled = [...options];
  for (let i = shuffled.length - 1; i > 0; i--) {
    const j = Math.floor(random() * (i + 1));
    [shuffled[i], shuffled[j]] = [shuffled[j]!, shuffled[i]!];
  }
  return { question: `${a} + ${b}`, answer, options: shuffled };
}

/** Accounts younger than this get flagged to staff (not blocked). */
export const NEW_ACCOUNT_DAYS = 7;
const MAX_FAILS = 3;
const LOCKOUT_MS = 5 * 60_000;

const pending = new Map<string, { answer: number; expires: number }>();
const fails = new Map<string, { count: number; until: number }>();

export function verifyPanel() {
  return {
    embeds: [brandEmbed().setTitle("✅ Verify to get in").setDescription(
      "Press **Verify** and answer one quick question. Then the whole server unlocks.\n\nBy verifying you agree to follow the rules.",
    )],
    components: [new ActionRowBuilder<ButtonBuilder>().addComponents(
      new ButtonBuilder().setCustomId("verify:start").setStyle(ButtonStyle.Success).setLabel("Verify").setEmoji("✅"),
    )],
  };
}

function challengeReply(userId: string) {
  const c = makeChallenge();
  pending.set(userId, { answer: c.answer, expires: Date.now() + 2 * 60_000 });
  return {
    content: `What is **${c.question}**?`,
    components: [new ActionRowBuilder<ButtonBuilder>().addComponents(
      c.options.map((n) => new ButtonBuilder().setCustomId(`verify:pick:${n}`).setStyle(ButtonStyle.Secondary).setLabel(String(n))),
    )],
  };
}

export async function handleVerifyButton(ctx: Ctx, interaction: ButtonInteraction, action: string, pick?: number) {
  if (!interaction.inCachedGuild()) return;
  const memberRole = ctx.store.role("member");
  if (!memberRole) return interaction.reply({ content: "Verification isn't set up yet. Staff need to run /setup.", flags: MessageFlags.Ephemeral });
  if (interaction.member.roles.cache.has(memberRole)) {
    return interaction.reply({ content: "You're already verified. 👍", flags: MessageFlags.Ephemeral });
  }
  const userId = interaction.user.id;
  const lock = fails.get(userId);
  if (lock && lock.until > Date.now()) {
    const text = `Too many wrong answers. Try again <t:${Math.ceil(lock.until / 1000)}:R>.`;
    return action === "start" ? interaction.reply({ content: text, flags: MessageFlags.Ephemeral }) : interaction.update({ content: text, components: [] });
  }

  if (action === "start") return interaction.reply({ ...challengeReply(userId), flags: MessageFlags.Ephemeral });

  const expected = pending.get(userId);
  pending.delete(userId);
  if (!expected || expected.expires < Date.now()) {
    const next = challengeReply(userId);
    return interaction.update({ ...next, content: `That question expired. ${next.content}` });
  }
  if (pick !== expected.answer) {
    const count = (lock && lock.until === 0 ? lock.count : 0) + 1;
    if (count >= MAX_FAILS) {
      fails.set(userId, { count: 0, until: Date.now() + LOCKOUT_MS });
      return interaction.update({ content: `❌ Wrong again. Wait <t:${Math.ceil((Date.now() + LOCKOUT_MS) / 1000)}:R> and press Verify again.`, components: [] });
    }
    fails.set(userId, { count, until: 0 });
    const next = challengeReply(userId);
    return interaction.update({ ...next, content: `❌ Not quite. ${next.content}` });
  }

  fails.delete(userId);
  const added = await interaction.member.roles.add(memberRole, "Verified").then(() => true).catch((e) => {
    console.error("Verify: could not give the Member role (is the bot's role above Member?):", (e as Error).message);
    return false;
  });
  if (!added) {
    await postTo(ctx, "staffLog", `⚠️ ${interaction.member} answered the verify question but I couldn't give them Member. Check that my role is above Member in Server Settings → Roles.`);
    return interaction.update({ content: "✅ Right answer, but I couldn't unlock the server for you. Staff have been told and will sort it soon.", components: [] });
  }
  await interaction.update({ content: "✅ You're in! The rest of the server is unlocked. Start with the rules.", components: [] });
  await afterVerify(ctx, interaction.member);
}

async function afterVerify(ctx: Ctx, member: GuildMember) {
  const ageDays = (Date.now() - member.user.createdTimestamp) / 864e5;
  const young = ageDays < NEW_ACCOUNT_DAYS;
  await postTo(ctx, "serverLog", {
    embeds: [staffEmbed(young ? COLORS.gold : COLORS.green).setDescription(
      `✅ ${member} (**${member.user.username}**) verified. Account is ${Math.floor(ageDays)} days old${young ? " ⚠️ **new account, possible alt**" : ""}.`,
    )],
    allowedMentions: { parse: [] },
  }).catch(() => undefined);
  await welcomeVerified(ctx, member).catch((e) => console.warn("Welcome failed:", e));
}

/**
 * Members who were here before the gate existed don't have to verify.
 * Gives Member to everyone without it, once (first /setup after this update).
 */
export async function grandfatherMembers(ctx: Ctx, guild: Guild): Promise<number> {
  if (ctx.store.get().verifyMigrated) return 0;
  const memberRole = ctx.store.role("member");
  if (!memberRole) return 0;
  const members = await allMembers(guild);
  let count = 0;
  for (const m of members) {
    if (m.user.bot || m.roles.cache.has(memberRole)) continue;
    await m.roles.add(memberRole, "Existing member, skip verification").then(() => count++, () => undefined);
  }
  ctx.store.update((s) => { s.verifyMigrated = true; });
  return count;
}
