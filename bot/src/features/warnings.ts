/** Discord-side warnings: automod hits, AI removals and /dwarn. Escalate to timeouts automatically. */
import type { StateStore, WarningEntry } from "../setup/state.js";

const DAY = 24 * 60 * 60 * 1000;
const KEEP = 30 * DAY; // older warnings are forgotten

/** Warnings in the last 24 hours -> timeout length in minutes (0 = none). */
export function escalation(recentCount: number): number {
  if (recentCount >= 7) return 24 * 60;
  if (recentCount >= 5) return 60;
  if (recentCount >= 3) return 10;
  return 0;
}

export function addWarning(store: StateStore, userId: string, entry: WarningEntry): { recent: number; timeoutMinutes: number } {
  let recent = 0;
  store.update((s) => {
    const list = (s.warnings[userId] ?? []).filter((w) => entry.at - w.at < KEEP);
    list.push(entry);
    s.warnings[userId] = list.slice(-50);
    recent = list.filter((w) => entry.at - w.at < DAY).length;
  });
  return { recent, timeoutMinutes: escalation(recent) };
}

export function warningsOf(store: StateStore, userId: string, now = Date.now()): WarningEntry[] {
  return (store.get().warnings[userId] ?? []).filter((w) => now - w.at < KEEP);
}

export function clearWarnings(store: StateStore, userId: string): number {
  let removed = 0;
  store.update((s) => {
    removed = s.warnings[userId]?.length ?? 0;
    delete s.warnings[userId];
  });
  return removed;
}
