import type { Client, Guild, SendableChannels } from "discord.js";
import type { Ai } from "./ai.js";
import type { Config } from "./config.js";
import type { ChannelKey } from "./setup/layout.js";
import type { StateStore } from "./setup/state.js";
import type { VetoCoreClient } from "./vetocore.js";

/** Everything a feature needs, passed around instead of globals. */
export interface Ctx {
  config: Config;
  api: VetoCoreClient;
  store: StateStore;
  client: Client;
  ai: Ai;
}

export function guildOf(ctx: Ctx): Guild | undefined {
  return ctx.client.guilds.cache.get(ctx.config.guildId);
}

/** A channel from the layout, or null if /setup hasn't run yet. */
export async function channelOf(ctx: Ctx, key: ChannelKey): Promise<SendableChannels | null> {
  const id = ctx.store.channel(key);
  if (!id) return null;
  const channel = ctx.client.channels.cache.get(id) ?? (await ctx.client.channels.fetch(id).catch(() => null));
  return channel?.isSendable() ? channel : null;
}

/** Posts to a layout channel; does nothing if it doesn't exist. Never pings anyone unless told to. */
export async function postTo(ctx: Ctx, key: ChannelKey, payload: Parameters<SendableChannels["send"]>[0]) {
  const channel = await channelOf(ctx, key);
  if (!channel) return null;
  const body = typeof payload === "string" ? { content: payload } : payload;
  return channel.send({ allowedMentions: { parse: [] }, ...body } as never).catch((e) => {
    console.warn(`Could not post in ${key}:`, (e as Error).message);
    return null;
  });
}
