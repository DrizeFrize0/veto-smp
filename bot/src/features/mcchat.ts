/**
 * How the game looks in 🎮・mc-chat.
 * Chat is posted through a webhook, so each line shows the player's own name and skin head.
 * Joins, leaves, deaths and advancements are one-line cards, coloured by what happened.
 */
import { EmbedBuilder, type TextChannel, type Webhook } from "discord.js";
import { COLORS } from "../brand.js";
import { channelOf, postTo, type Ctx } from "../context.js";
import { defuseMentions, escapeMarkdown, formatEvent, type ServerEvent } from "../format.js";

export const WEBHOOK_NAME = "Veto game chat";
const UNKNOWN_WEBHOOK = 10015;
/** After Discord refuses the webhook, use plain bot messages this long before trying again. */
const RETRY_MS = 5 * 60_000;

const str = (value: unknown) => (typeof value === "string" ? value : "");
const clip = (text: string, max: number) => (text.length <= max ? text : `${text.slice(0, max - 1)}…`);

/**
 * The player's head. The skin they're wearing is best: cracked accounts have no skin under their UUID,
 * so SkinsRestorer's texture ID or the name is the only way to get the right face.
 */
export function headUrl(data: Record<string, unknown>): string | undefined {
  const skin = str(data.skin);
  const uuid = str(data.uuid);
  const name = str(data.name);
  const id = /^[0-9a-f]{32,64}$/i.test(skin) ? skin
    : /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(uuid) ? uuid // version 4 = paid account
      : /^\w{1,16}$/.test(name) ? name : null;
  return id ? `https://mc-heads.net/avatar/${id}/128` : undefined;
}

export interface GameChat {
  username: string;
  avatarURL?: string;
  content: string;
}

/** A chat line as the player's own message, or null if it can't be shown that way. */
export function chatMessage(event: ServerEvent): GameChat | null {
  const username = str(event.data.name);
  const message = str(event.data.message);
  // Discord refuses webhook names with these words in them; those players get the plain "name: message" line.
  if (event.type !== "chat" || !username || !message || /discord|clyde/i.test(username)) return null;
  return { username: username.slice(0, 80), avatarURL: headUrl(event.data), content: clip(defuseMentions(escapeMarkdown(message)), 1900) };
}

/** The card for everything that isn't chat, or null for events mc-chat doesn't show. */
export function eventCard(event: ServerEvent): EmbedBuilder | null {
  const d = event.data;
  const name = str(d.name);
  // Embed author lines are plain text: no markdown and no pings, so nothing to escape.
  const card = (color: number, text: string) =>
    new EmbedBuilder().setColor(color).setAuthor({ name: clip(text, 256), iconURL: headUrl(d) });
  const online = Math.max(0, Number(d.online) || 0);
  switch (event.type) {
    case "chat":
      return null;
    case "join":
      if (!name) return null;
      return d.first === true
        ? card(COLORS.gold, `🎉 ${name} joined for the first time! Say hi (${online} online)`)
        : card(COLORS.green, `${name} joined (${online} online)`);
    case "quit":
      return name ? card(COLORS.tile, `${name} left (${online} online)`) : null;
    case "death": {
      const message = str(d.message);
      return name && message ? card(COLORS.red, `${str(d.killer) ? "⚔️" : "💀"} ${message}`) : null;
    }
    case "advancement": {
      const title = str(d.title);
      if (!name || !title) return null;
      const [color, text] = d.frame === "CHALLENGE" ? [COLORS.violet, `🏆 ${name} completed a challenge`]
        : d.frame === "GOAL" ? [COLORS.aurora, `🎯 ${name} reached a goal`]
          : [COLORS.sky, `⭐ ${name} got an advancement`];
      const safe = (value: string) => defuseMentions(escapeMarkdown(value));
      const about = str(d.description);
      return card(color, text).setDescription(clip(`**${safe(title)}**${about ? `\n${safe(about)}` : ""}`, 1000));
    }
    default: { // votes, invites, the End: same words as before, on a gold card
      const line = formatEvent(event);
      return line ? new EmbedBuilder().setColor(COLORS.gold).setDescription(line) : null;
    }
  }
}

let hook: { channelId: string; webhook: Webhook } | null = null;
let pausedUntil = 0;

/** Our webhook in this channel: the saved one, one from before a restart, or a new one. */
async function gameWebhook(ctx: Ctx, channel: TextChannel): Promise<Webhook> {
  if (hook?.channelId === channel.id) return hook.webhook;
  const mine = (await channel.fetchWebhooks()).find((w) => w.name === WEBHOOK_NAME && !!w.token && w.owner?.id === ctx.client.user?.id);
  const webhook = mine ?? await channel.createWebhook({ name: WEBHOOK_NAME, reason: "Shows game chat with each player's name and head" });
  hook = { channelId: channel.id, webhook };
  return webhook;
}

/** Posts as the player. False = Discord wouldn't, so use a normal bot message. */
async function sendAsPlayer(ctx: Ctx, chat: GameChat): Promise<boolean> {
  if (Date.now() < pausedUntil) return false;
  const channel = await channelOf(ctx, "mcChat");
  if (!channel || !("createWebhook" in channel)) return false;
  const send = async () => (await gameWebhook(ctx, channel as TextChannel)).send({ ...chat, allowedMentions: { parse: [] } });
  try {
    await send().catch((error: { code?: unknown }) => {
      if (error.code !== UNKNOWN_WEBHOOK) throw error;
      hook = null; // someone deleted it: make a new one and try once more
      return send();
    });
    return true;
  } catch (error) {
    hook = null;
    pausedUntil = Date.now() + RETRY_MS;
    console.warn("Can't show game chat with player heads, using plain messages for 5 min (does the bot have Manage Webhooks?):", (error as Error).message);
    return false;
  }
}

async function post(ctx: Ctx, event: ServerEvent): Promise<void> {
  const chat = chatMessage(event);
  if (chat && await sendAsPlayer(ctx, chat)) return;
  const card = eventCard(event);
  const payload = card ? { embeds: [card] } : formatEvent(event);
  if (payload) await postTo(ctx, "mcChat", payload); // nobody gets pinged from Minecraft chat, ever
}

let last: Promise<void> = Promise.resolve();

/** Shows a game event in mc-chat. One at a time, so chat and cards stay in the order they happened. */
export function postGameEvent(ctx: Ctx, event: ServerEvent): Promise<void> {
  const next = last.then(() => post(ctx, event));
  last = next.catch(() => undefined);
  return next;
}
