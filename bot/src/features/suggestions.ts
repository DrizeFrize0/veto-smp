/** 💡・suggestions: every message gets 👍 👎 and its own discussion thread. */
import type { Message } from "discord.js";
import type { Ctx } from "../context.js";

export async function onSuggestion(ctx: Ctx, message: Message) {
  if (message.channelId !== ctx.store.channel("suggestions") || message.author.bot || !message.inGuild()) return;
  await message.react("👍").catch(() => undefined);
  await message.react("👎").catch(() => undefined);
  const title = message.content.replace(/\s+/g, " ").slice(0, 90) || "Suggestion";
  await message.startThread({ name: `💬 ${title}`, autoArchiveDuration: 10080 }).catch(() => undefined);
}
