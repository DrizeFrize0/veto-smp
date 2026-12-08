/**
 * Sends the website (vetosmp.net) a public snapshot: server online/players, Discord members,
 * the mayor system and top players. The site's /api/live function keeps it.
 *
 * Only public info goes out: names, counts and rule text. No UUIDs, IPs or Discord IDs.
 * Cloudflare's free KV allows 1000 writes a day, so we send at most every 2 minutes,
 * and only when something changed (plus a heartbeat every 15 minutes so the site knows we're alive).
 */
import type { Ctx } from "../context.js";
import { guildOf } from "../context.js";
import type { OnlinePlayers, TopList, TownState } from "../vetocore.js";

export const MIN_GAP_MS = 2 * 60_000;
export const HEARTBEAT_MS = 15 * 60_000;

export interface SnapshotInput {
  players: OnlinePlayers | null;
  discord: { members?: number; online?: number } | null;
  town: TownState | null;
  top: { playtime?: TopList | null; kills?: TopList | null };
}

export function buildSnapshot(input: SnapshotInput) {
  const { players, discord, town, top } = input;
  return {
    server: players ? { online: true, players: players.online, max: players.max } : { online: false },
    discord: discord ?? undefined,
    town: town
      ? {
          month: town.month,
          mayor: town.mayor
            ? { name: town.mayor.name, since: town.mayor.since, vetoesLeft: town.mayor.vetoesLeft, vetoesMax: town.mayor.vetoesMax }
            : null,
          election: town.election && {
            ...town.election,
            candidates: town.election.candidates?.map(({ name, signatures, votes, slogan, qualified }) => ({ name, signatures, votes, slogan, qualified })),
          },
          recall: town.recall,
          rules: (town.rules ?? []).map(({ name, description, kind, status, votes }) => ({ name, description, kind, status, votes })),
          suggestions: town.suggestions,
        }
      : undefined,
    top: {
      playtime: top.playtime?.entries.slice(0, 5).map(({ name, value }) => ({ name, value })),
      kills: top.kills?.entries.slice(0, 5).map(({ name, value }) => ({ name, value })),
    },
  };
}

/** Decides if a snapshot should be sent now. */
export class PushGate {
  private last = "";
  private lastAt = 0;

  shouldSend(body: string, now: number): boolean {
    if (now - this.lastAt < MIN_GAP_MS) return false;
    return body !== this.last || now - this.lastAt >= HEARTBEAT_MS;
  }

  sent(body: string, now: number) {
    this.last = body;
    this.lastAt = now;
  }
}

async function discordCounts(ctx: Ctx) {
  const guild = guildOf(ctx);
  if (!guild) return null;
  const fresh = await guild.fetch().catch(() => guild); // fetch() fills approximatePresenceCount
  return { members: fresh.approximateMemberCount ?? fresh.memberCount, online: fresh.approximatePresenceCount ?? undefined };
}

export function startWebsiteSync(ctx: Ctx) {
  const { sitePushUrl, sitePushToken } = ctx.config;
  if (!sitePushToken) {
    console.log("Website sync off (no SITE_PUSH_TOKEN in .env)");
    return null;
  }
  const gate = new PushGate();
  let warned = false;
  const tick = async () => {
    const players = await ctx.api.players().catch(() => null);
    const online = players !== null;
    const [discord, town, playtime, kills] = await Promise.all([
      discordCounts(ctx).catch(() => null),
      online ? ctx.api.town().catch(() => null) : null,
      online ? ctx.api.top("playtime", 5).catch(() => null) : null,
      online ? ctx.api.top("kills", 5).catch(() => null) : null,
    ]);
    const body = JSON.stringify(buildSnapshot({ players, discord, town, top: { playtime, kills } }));
    const now = Date.now();
    if (!gate.shouldSend(body, now)) return;
    try {
      const res = await fetch(sitePushUrl, {
        method: "POST",
        headers: { Authorization: `Bearer ${sitePushToken}`, "Content-Type": "application/json" },
        body,
        signal: AbortSignal.timeout(10_000),
      });
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      gate.sent(body, now);
      warned = false;
    } catch (e) {
      if (!warned) console.warn(`Website sync failed (${(e as Error).message}). Will keep trying every minute.`);
      warned = true;
    }
  };
  void tick();
  console.log(`Website sync on -> ${sitePushUrl}`);
  return setInterval(() => void tick(), 60_000);
}
