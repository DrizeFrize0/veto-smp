/**
 * Sends the website (vetosmp.net) a public snapshot: server online/players (and their names), Discord members,
 * the mayor system, top players and a short feed of public events (joins, votes, laws, vetoes, elections). The site's /api/live function keeps it.
 *
 * Only public info goes out: names, counts and rule text. No UUIDs, IPs or Discord IDs.
 * Cloudflare's free KV allows 1000 writes a day, so we send at most every 2 minutes,
 * and only when something changed (plus a heartbeat every 15 minutes so the site knows we're alive).
 */
import type { Ctx } from "../context.js";
import { guildOf } from "../context.js";
import { currentInvite } from "./invite.js";
import type { OnlinePlayers, TopList, TownState } from "../vetocore.js";

export const MIN_GAP_MS = 2 * 60_000;
export const HEARTBEAT_MS = 15 * 60_000;

export const TOP_STATS = ["playtime", "kills", "pvp", "mined", "walked", "deaths"] as const;
type TopStat = (typeof TOP_STATS)[number];

export interface SnapshotInput {
  players: OnlinePlayers | null;
  discord: { members?: number; online?: number } | null;
  town: TownState | null;
  top: Partial<Record<TopStat, TopList | null>>;
  feed?: FeedEntry[];
  /** Current Discord invite code (features/invite.ts). */
  invite?: string | null;
}

// ---- Live feed: the last public things that happened in game, for the site's "server feed" ----

export type FeedKind = "join" | "vote" | "invite" | "rule" | "veto" | "election" | "mayor" | "recall" | "end";
export interface FeedEntry { t: number; kind: FeedKind; text: string }

const plain = (v: unknown, max = 40) => String(v ?? "").replace(/[\u0000-\u001f]/g, "").slice(0, max).trim();
const player = (v: unknown) => (typeof v === "string" && /^[A-Za-z0-9_.*-]{1,20}$/.test(v) ? v : "");

/** One plain-text line for the website feed, or null for events the public site shouldn't show. */
export function feedEntry(type: string, d: Record<string, unknown>, now: number): FeedEntry | null {
  const name = player(d.name);
  const e = (kind: FeedKind, text: string): FeedEntry => ({ t: now, kind, text: text.slice(0, 140) });
  switch (type) {
    case "join": return name ? e("join", `${name} joined the game`) : null;
    case "server_vote": return name ? e("vote", `${name} voted for Veto and got a Vote Crate key`) : null;
    case "invite_reward": return name && player(d.inviter) ? e("invite", `${player(d.inviter)} brought ${name} to Veto`) : null;
    case "invite_race_won": return name ? e("invite", `${name} won the invite race with ${Number(d.invites) || 0} invites`) : null;
    case "end_open": return e("end", "The End is open! First clan to kill the dragon wins");
    case "town_rule_announced": return e("rule", `New law: ${plain(d.name)} (${d.kind === "bad" ? "bad" : "good"}). Live in 48h unless vetoed`);
    case "town_rule_live": return e("rule", `${plain(d.name)} is now law`);
    case "town_rule_vetoed": return e("veto", `Mayor ${player(d.mayor) || "?"} vetoed ${plain(d.name)}`);
    case "town_nominations_open": return e("election", "Mayor nominations are open: /mayor run <slogan>");
    case "town_voting_open": return e("election", "Voting for mayor is open: /mayor vote <name>");
    case "town_candidate_running": return name ? e("election", `${name} is running for mayor: "${plain(d.slogan, 60)}"`) : null;
    case "town_candidate_qualified": return name ? e("election", `${name} made the ballot`) : null;
    case "town_mayor_elected": return name ? e("mayor", `${name} ${d.reelected ? "is re-elected mayor" : "is the new mayor of Veto"}`) : null;
    case "town_mayor_left": return name && d.why === "recalled" ? e("recall", `${name} was recalled by the people`) : null;
    case "town_recall_started": return e("recall", "A recall petition against the mayor has started");
    case "town_recall_voting": return e("recall", "The recall vote is open: keep or remove the mayor?");
    default: return null;
  }
}

/** Keeps the newest entries, and only one join per player per half hour so rejoins don't flood it. */
export class Feed {
  private items: FeedEntry[] = [];
  private lastJoin = new Map<string, number>();
  constructor(private readonly max = 25) {}

  record(type: string, d: Record<string, unknown>, now = Date.now()) {
    const entry = feedEntry(type, d, now);
    if (!entry) return;
    if (type === "join") {
      const key = player(d.name).toLowerCase();
      if (now - (this.lastJoin.get(key) ?? -Infinity) < 30 * 60_000) return;
      this.lastJoin.set(key, now);
      if (this.lastJoin.size > 500) this.lastJoin.clear();
    }
    this.items.unshift(entry);
    this.items.length = Math.min(this.items.length, this.max);
  }

  list(): FeedEntry[] {
    return [...this.items];
  }
}

export const siteFeed = new Feed();

export function buildSnapshot(input: SnapshotInput) {
  const { players, discord, town, top, feed, invite } = input;
  return {
    invite: invite || undefined,
    server: players
      ? { online: true, players: players.online, max: players.max, list: players.players.slice(0, 40).map((p) => p.name) }
      : { online: false },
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
    top: Object.fromEntries(
      TOP_STATS.filter((k) => top[k]).map((k) => [k, top[k]!.entries.slice(0, 10).map(({ name, value }) => ({ name, value }))]),
    ),
    feed: feed?.length ? feed : undefined,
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
    const [invite, discord, town, ...tops] = await Promise.all([
      currentInvite(ctx).catch(() => null),
      discordCounts(ctx).catch(() => null),
      online ? ctx.api.town().catch(() => null) : null,
      ...TOP_STATS.map((k) => (online ? ctx.api.top(k, 10).catch(() => null) : null)),
    ]);
    const top = Object.fromEntries(TOP_STATS.map((k, i) => [k, tops[i]]));
    const body = JSON.stringify(buildSnapshot({ players, discord, town, top, feed: siteFeed.list(), invite }));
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
