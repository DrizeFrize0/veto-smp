/**
 * #counting: count up together. A wrong number, or the same person twice in a row, starts it over.
 * Messages that don't start with a number are deleted so the channel stays readable.
 */
import type { Message } from "discord.js";
import type { Ctx } from "../context.js";

export type CountResult = { kind: "ignore" } | { kind: "ok"; next: number; record: boolean } | { kind: "fail"; reached: number; why: string };

/** Pure: what happens when `userId` posts `text`. */
export function judgeCount(state: { current: number; lastUser: string | null; record: number }, userId: string, text: string): CountResult {
  const match = /^\s*(\d{1,9})\b/.exec(text);
  if (!match) return { kind: "ignore" };
  const n = Number(match[1]);
  if (state.lastUser === userId) return { kind: "fail", reached: state.current, why: "you can't count twice in a row" };
  if (n !== state.current + 1) return { kind: "fail", reached: state.current, why: `the next number was **${state.current + 1}**` };
  return { kind: "ok", next: n, record: n > state.record };
}

export async function onCountingMessage(ctx: Ctx, message: Message) {
  if (message.author.bot || !message.inGuild() || message.channelId !== ctx.store.channel("counting")) return;
  const state = ctx.store.get().counting;
  const result = judgeCount(state, message.author.id, message.content);
  if (result.kind === "ignore") {
    await message.delete().catch(() => undefined);
    return;
  }
  if (result.kind === "ok") {
    ctx.store.updateLazy((s) => {
      s.counting.current = result.next;
      s.counting.lastUser = message.author.id;
      if (result.record) s.counting.record = result.next;
    });
    await message.react(result.record && result.next % 50 === 0 ? "🏆" : "✅").catch(() => undefined);
    return;
  }
  ctx.store.update((s) => { s.counting.current = 0; s.counting.lastUser = null; });
  await message.react("❌").catch(() => undefined);
  await message.reply({
    content: `💥 ${message.author} broke it at **${result.reached}**: ${result.why}. Back to **1**. Record: **${state.record}**.`,
    allowedMentions: { parse: [] },
  }).catch(() => undefined);
}
