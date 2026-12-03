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
  /** Prefix for text commands, like "!" in "!ban". */
  prefix: string;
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
    roles: {}, categories: {}, channels: {}, messages: {},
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
