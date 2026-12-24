import { mkdirSync, readFileSync, renameSync, writeFileSync } from "node:fs";
import { dirname } from "node:path";
import type { CategoryKey, ChannelKey, RoleKey } from "./layout.js";

/** IDs /setup found or made, plus the bot's own panel messages. Saved in data/state.json. */
export interface State {
  roles: Partial<Record<RoleKey, string>>;
  categories: Partial<Record<CategoryKey, string>>;
  channels: Partial<Record<ChannelKey, string>>;
  /** The hidden 📦 Archive category that /cleanup moves old channels into. */
  archiveCategory?: string;
  /** True once existing members were given Member so they skip the new verify gate. */
  verifyMigrated?: boolean;
  /** Panel name -> message ID, so a re-run edits the panel instead of posting a new one. */
  messages: Record<string, string>;
  /** Panel name -> fingerprint of what was last posted, so /setup skips panels that didn't change. */
  panelHashes: Record<string, string>;
  /** Automod settings staff change with /automod. */
  automod: AutomodSettings;
  /** Discord-side warnings (automod, AI, /dwarn), newest last. */
  warnings: Record<string, WarningEntry[]>;
  tickets: { counter: number; warned: Record<string, number> };
  changelog: { lastMergedAt: string | null };
  /** userId -> when their temporary ban ends (ms). */
  tempbans: Record<string, number>;
  /** userId -> chat XP. */
  xp: Record<string, { xp: number; last: number }>;
  /** userId -> AFK note. */
  afk: Record<string, { reason: string; since: number }>;
  /** message ID -> giveaway. */
  giveaways: Record<string, Giveaway>;
  welcome: WelcomeSettings;
  /** Main prefix for text commands, like "!" in "!ban". "." always works as well. */
  prefix: string;
  applications: ApplicationsState;
  /** Our social media links, shown in about-us. Set with /socials. */
  socials: Partial<Record<"tiktok" | "youtube" | "instagram" | "x" | "twitch", string>>;
  counting: { current: number; lastUser: string | null; record: number };
  trivia: { lastDaily: string | null };
  /** The never-expiring invite the website uses (features/invite.ts). */
  invite?: { code: string; createdAt: number };
  /** Monthly game leaderboard (trivia). Resets on the 1st, Amman time. */
  games: GamesState;
  /** Spendable Game XP per user, for the coming store. Never resets. See features/wallet.ts. */
  wallet: { accounts: Record<string, { balance: number; earned: number; spent: number }>; ledger: WalletEntry[] };
}

export interface GamesState {
  /** The month the board is counting, like "2026-12" (Amman). null until the bot first runs. */
  month: string | null;
  /** userId -> XP this month, right answers this month, and when they last scored (tie-break: first there wins). */
  board: Record<string, { xp: number; wins: number; at: number }>;
  /** Who holds the champion role now. */
  champion: { userId: string; month: string; xp: number } | null;
  /** Past champions, newest last (kept 24). */
  history: { month: string; userId: string; xp: number }[];
  /** Per-user Game XP earned today (Amman), for the daily cap. */
  today: { day: string; by: Record<string, number> };
}

export interface WalletEntry {
  at: number;
  userId: string;
  /** Positive = earned, negative = spent. */
  amount: number;
  reason: string;
}

export type Position = "helper" | "builder" | "dev";
export type AppStatus = "open" | "interview" | "accepted" | "denied";

export interface Application {
  userId: string;
  position: Position;
  status: AppStatus;
  at: number;
  /** The review message in #applications. */
  messageId?: string;
  /** The private interview channel, while one is open. */
  interviewChannelId?: string;
  decidedBy?: string;
}

export interface ApplicationsState {
  open: boolean;
  counter: number;
  /** userId -> when they last applied (ms), for the cooldown. */
  lastBy: Record<string, number>;
  items: Record<string, Application>;
}

export interface Giveaway {
  channelId: string;
  prize: string;
  winners: number;
  endsAt: number;
  hostId: string;
  entrants: string[];
  ended: boolean;
  winnerIds: string[];
}

export interface WelcomeSettings {
  /** {user} {name} {server} {count} are filled in. */
  message: string;
  dm: boolean;
  goodbye: boolean;
}

export interface AutomodSettings {
  enabled: boolean;
  ai: boolean;
  words: string[];
}

export interface WarningEntry {
  at: number;
  reason: string;
  by: string; // "automod", "ai" or a staff member's ID
}

export function emptyState(): State {
  return {
    roles: {}, categories: {}, channels: {}, messages: {}, panelHashes: {},
    automod: { enabled: true, ai: true, words: [] },
    warnings: {},
    tickets: { counter: 0, warned: {} },
    changelog: { lastMergedAt: null },
    tempbans: {},
    xp: {},
    afk: {},
    giveaways: {},
    welcome: {
      message: "Welcome {user}! You're member **#{count}** of {server}. Grab the server address in how-to-join and say hi 👋",
      dm: true,
      goodbye: true,
    },
    prefix: "!",
    applications: { open: true, counter: 0, lastBy: {}, items: {} },
    socials: {},
    counting: { current: 0, lastUser: null, record: 0 },
    trivia: { lastDaily: null },
    games: { month: null, board: {}, champion: null, history: [], today: { day: "", by: {} } },
    wallet: { accounts: {}, ledger: [] },
  };
}

export class StateStore {
  private state: State;

  constructor(private readonly file: string) {
    this.state = StateStore.read(file);
  }

  static read(file: string): State {
    try {
      const parsed = JSON.parse(readFileSync(file, "utf8")) as Partial<State>;
      const base = emptyState();
      return {
        ...base,
        ...parsed,
        automod: { ...base.automod, ...parsed.automod },
        tickets: { ...base.tickets, ...parsed.tickets },
        changelog: { ...base.changelog, ...parsed.changelog },
        welcome: { ...base.welcome, ...parsed.welcome },
        applications: { ...base.applications, ...parsed.applications },
        socials: { ...base.socials, ...parsed.socials },
        counting: { ...base.counting, ...parsed.counting },
        trivia: { ...base.trivia, ...parsed.trivia },
        games: { ...base.games, ...parsed.games },
        wallet: { ...base.wallet, ...parsed.wallet },
      };
    } catch {
      return emptyState();
    }
  }

  get(): State {
    return this.state;
  }

  private timer: NodeJS.Timeout | null = null;

  update(change: (state: State) => void): void {
    change(this.state);
    this.flush();
  }

  /** For frequent small changes (XP): saves within 10 seconds instead of on every message. */
  updateLazy(change: (state: State) => void): void {
    change(this.state);
    this.timer ??= setTimeout(() => this.flush(), 10_000).unref();
  }

  flush(): void {
    if (this.timer) clearTimeout(this.timer);
    this.timer = null;
    mkdirSync(dirname(this.file), { recursive: true });
    const tmp = `${this.file}.tmp`;
    writeFileSync(tmp, JSON.stringify(this.state, null, 2));
    renameSync(tmp, this.file); // atomic: a crash mid-write never leaves a broken file
  }

  role(key: RoleKey): string | undefined {
    return this.state.roles[key];
  }

  channel(key: ChannelKey): string | undefined {
    return this.state.channels[key];
  }
}
