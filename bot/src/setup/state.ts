import { mkdirSync, readFileSync, renameSync, writeFileSync } from "node:fs";
import { dirname } from "node:path";
import type { CategoryKey, ChannelKey, RoleKey } from "./layout.js";

/** IDs /setup found or made, plus the bot's own panel messages. Saved in data/state.json. */
export interface State {
  roles: Partial<Record<RoleKey, string>>;
  categories: Partial<Record<CategoryKey, string>>;
  channels: Partial<Record<ChannelKey, string>>;
  /** Panel name -> message ID, so a re-run edits the panel instead of posting a new one. */
  messages: Record<string, string>;
  /** Automod settings staff change with /automod. */
  automod: AutomodSettings;
  /** Discord-side warnings (automod, AI, /dwarn), newest last. */
  warnings: Record<string, WarningEntry[]>;
  tickets: { counter: number; warned: Record<string, number> };
  changelog: { lastMergedAt: string | null };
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
      };
    } catch {
      return emptyState();
    }
  }

  get(): State {
    return this.state;
  }

  update(change: (state: State) => void): void {
    change(this.state);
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
