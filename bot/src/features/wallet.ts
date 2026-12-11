/**
 * Game XP wallet: a spendable balance per Discord user, ready for the coming store.
 *
 * Games pay in with earn(). The store will take out with spend(), which never lets a balance go
 * below zero. Every change is written to a short ledger so staff can check "where did my XP go?".
 * Kept separate from the monthly leaderboard: the board resets every month, the wallet never does.
 */
import type { Ctx } from "../context.js";
import type { State, WalletEntry } from "../setup/state.js";

/** How many ledger lines to keep (oldest dropped first). */
export const LEDGER_MAX = 1000;

export interface Account { balance: number; earned: number; spent: number }

export function accountOf(state: State, userId: string): Account {
  return state.wallet.accounts[userId] ?? { balance: 0, earned: 0, spent: 0 };
}

function log(state: State, entry: WalletEntry) {
  state.wallet.ledger.push(entry);
  if (state.wallet.ledger.length > LEDGER_MAX) state.wallet.ledger.splice(0, state.wallet.ledger.length - LEDGER_MAX);
}

/** Adds XP to a balance. Pure on the state, so tests can call it directly. */
export function earnIn(state: State, userId: string, amount: number, reason: string, now = Date.now()): Account {
  if (!Number.isInteger(amount) || amount <= 0) throw new Error("earn amount must be a positive whole number");
  const a = accountOf(state, userId);
  const next = { balance: a.balance + amount, earned: a.earned + amount, spent: a.spent };
  state.wallet.accounts[userId] = next;
  log(state, { at: now, userId, amount, reason });
  return next;
}

/** Takes XP out. Returns false (and changes nothing) if they can't afford it. For the store. */
export function spendIn(state: State, userId: string, amount: number, reason: string, now = Date.now()): boolean {
  if (!Number.isInteger(amount) || amount <= 0) throw new Error("spend amount must be a positive whole number");
  const a = accountOf(state, userId);
  if (a.balance < amount) return false;
  state.wallet.accounts[userId] = { balance: a.balance - amount, earned: a.earned, spent: a.spent + amount };
  log(state, { at: now, userId, amount: -amount, reason });
  return true;
}

export function earn(ctx: Ctx, userId: string, amount: number, reason: string): Account {
  let result!: Account;
  ctx.store.update((s) => { result = earnIn(s, userId, amount, reason); });
  return result;
}

export function spend(ctx: Ctx, userId: string, amount: number, reason: string): boolean {
  let ok = false;
  ctx.store.update((s) => { ok = spendIn(s, userId, amount, reason); });
  return ok;
}
