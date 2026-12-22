/**
 * vetosmp.net/api/live : the live numbers the website shows.
 *
 * Cloudflare Pages runs this file for us (a "Pages Function"). No build step.
 *
 *   GET  /api/live   anyone. Returns the last snapshot the bot sent (server + online names, mayor, laws, current Discord invite,
 *                    leaderboards, live feed)
 *                    plus the Discord member count, which this function asks Discord for itself.
 *   POST /api/live   the bot only (Authorization: Bearer SITE_PUSH_TOKEN). Saves a new snapshot.
 *
 * Needs two things in the Cloudflare dashboard (Pages project -> Settings):
 *   - KV binding named LIVE        (where the snapshot is kept)
 *   - Secret SITE_PUSH_TOKEN       (same value as in the bot's .env)
 * Without them GET still works and returns only the Discord numbers.
 */

/** Fallback when the bot hasn't sent its own invite yet. Keep in step with site/config.js. */
export const FALLBACK_INVITE = "Hdzr5E5dHb";
export const INVITE_CODE = /^[A-Za-z0-9-]{2,32}$/;
const KEY = "snapshot";
const MAX_BODY = 32 * 1024;
const DISCORD_CACHE_SECONDS = 120;

export async function onRequestGet({ env, request, waitUntil }) {
  const snapshot = await readSnapshot(env);
  const discord = await discordCounts(request, waitUntil, snapshot?.invite || FALLBACK_INVITE);
  const body = { ...(snapshot ?? {}), discord: { ...(discord ?? {}), ...(snapshot?.discord ?? {}) } };
  if (!discord && !snapshot?.discord) delete body.discord;
  return json(body, 200, { "Cache-Control": "public, max-age=30" });
}

export async function onRequestPost({ env, request }) {
  if (!env.LIVE || !env.SITE_PUSH_TOKEN) return json({ error: "not set up" }, 503);
  const auth = request.headers.get("Authorization") ?? "";
  if (!(await sameSecret(auth, `Bearer ${env.SITE_PUSH_TOKEN}`))) return json({ error: "unauthorized" }, 401);

  const text = await request.text();
  if (text.length > MAX_BODY) return json({ error: "too big" }, 413);
  let raw;
  try {
    raw = JSON.parse(text);
  } catch {
    return json({ error: "bad json" }, 400);
  }
  const snapshot = clean(raw, Date.now());
  await env.LIVE.put(KEY, JSON.stringify(snapshot));
  return json({ ok: true }, 200);
}

export function onRequest() {
  return json({ error: "method not allowed" }, 405, { Allow: "GET, POST" });
}

// ---- helpers ---------------------------------------------------------------

export async function readSnapshot(env) {
  if (!env.LIVE) return null;
  try {
    const text = await env.LIVE.get(KEY);
    return text ? JSON.parse(text) : null;
  } catch {
    return null;
  }
}

/** Member + online counts from our public invite. Cached so Discord sees at most one call per 2 minutes. */
async function discordCounts(request, waitUntil, invite) {
  const url = `https://discord.com/api/v10/invites/${invite}?with_counts=true`;
  const cache = globalThis.caches?.default;
  const cacheKey = new Request(new URL(`/api/_discord-counts/${invite}`, request.url).toString());
  try {
    const hit = cache && (await cache.match(cacheKey));
    if (hit) return await hit.json();
    const res = await fetch(url, { headers: { "User-Agent": "VetoSMP-site (vetosmp.net)" } });
    if (!res.ok) return null;
    const data = await res.json();
    const counts = {
      members: num(data.approximate_member_count),
      online: num(data.approximate_presence_count),
      name: str(data.guild?.name, 60),
    };
    if (cache) {
      const stored = new Response(JSON.stringify(counts), {
        headers: { "Content-Type": "application/json", "Cache-Control": `max-age=${DISCORD_CACHE_SECONDS}` },
      });
      const put = cache.put(cacheKey, stored);
      if (waitUntil) waitUntil(put);
      else await put;
    }
    return counts;
  } catch {
    return null;
  }
}

/** Constant-time compare, so the token can't be guessed one letter at a time. */
async function sameSecret(a, b) {
  const enc = new TextEncoder();
  const [ha, hb] = await Promise.all([
    crypto.subtle.digest("SHA-256", enc.encode(a)),
    crypto.subtle.digest("SHA-256", enc.encode(b)),
  ]);
  const x = new Uint8Array(ha);
  const y = new Uint8Array(hb);
  let diff = 0;
  for (let i = 0; i < x.length; i++) diff |= x[i] ^ y[i];
  return diff === 0;
}

function json(body, status, headers = {}) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json; charset=utf-8", "Access-Control-Allow-Origin": "*", "X-Content-Type-Options": "nosniff", ...headers },
  });
}

// ---- cleaning the bot's snapshot ---------------------------------------------
// Only known fields with sane sizes are kept, so a bug (or a leaked token) can't put
// anything weird on the website. The page also escapes everything it shows.

const num = (v, max = 1e12) => (typeof v === "number" && Number.isFinite(v) ? Math.max(0, Math.min(v, max)) : undefined);
const time = (v) => num(v, 1e14); // epoch milliseconds: already above 1e12 since 2001
const str = (v, max = 120) => (typeof v === "string" ? v.slice(0, max) : undefined);
const oneOf = (v, allowed) => (allowed.includes(v) ? v : undefined);
const list = (v, max, fn) => (Array.isArray(v) ? v.slice(0, max).map(fn).filter((x) => x !== null && x !== undefined) : undefined);
const obj = (v) => (v && typeof v === "object" && !Array.isArray(v) ? v : null);
const name = (v) => (typeof v === "string" && /^[A-Za-z0-9_.*-]{1,20}$/.test(v) ? v : undefined);

export function clean(raw, now) {
  const r = obj(raw) ?? {};
  const out = { updatedAt: now };
  if (typeof r.invite === "string" && INVITE_CODE.test(r.invite)) out.invite = r.invite;

  const s = obj(r.server);
  if (s) {
    out.server = { online: s.online === true, players: num(s.players, 10000), max: num(s.max, 10000) };
    const names = list(s.list, 60, name);
    if (names?.length) out.server.list = names;
  }

  const d = obj(r.discord);
  if (d) out.discord = { members: num(d.members), online: num(d.online) };

  const t = obj(r.town);
  if (t) {
    const mayor = obj(t.mayor);
    const election = obj(t.election);
    const recall = obj(t.recall);
    out.town = {
      month: str(t.month, 10),
      mayor: mayor && name(mayor.name)
        ? { name: mayor.name, since: time(mayor.since), vetoesLeft: num(mayor.vetoesLeft, 10), vetoesMax: num(mayor.vetoesMax, 10) }
        : null,
      election: election
        ? {
            phase: oneOf(election.phase, ["none", "signatures", "campaign", "voting"]) ?? "none",
            endsAt: time(election.endsAt),
            signaturesNeeded: num(election.signaturesNeeded, 1000),
            candidates: list(election.candidates, 12, (c) => {
              const o = obj(c);
              return o && name(o.name)
                ? { name: o.name, signatures: num(o.signatures, 1e6), votes: num(o.votes, 1e6), slogan: str(o.slogan, 100) }
                : null;
            }) ?? [],
          }
        : undefined,
      recall: recall
        ? {
            active: recall.active === true,
            phase: oneOf(recall.phase, ["petition", "voting"]),
            signatures: num(recall.signatures, 1e6),
            needed: num(recall.needed, 1e6),
            yes: num(recall.yes, 1e6),
            no: num(recall.no, 1e6),
            endsAt: time(recall.endsAt),
          }
        : undefined,
      rules: list(t.rules, 30, (x) => {
        const o = obj(x);
        const status = o && oneOf(o.status, ["active", "vetoed", "upcoming", "voting"]);
        return o && status && str(o.name)
          ? { name: str(o.name, 60), description: str(o.description, 200), kind: oneOf(o.kind, ["good", "bad"]), status, votes: num(o.votes, 1e6) }
          : null;
      }) ?? [],
      suggestions: list(t.suggestions, 10, (x) => {
        const o = obj(x);
        return o && str(o.name) ? { name: str(o.name, 60), by: name(o.by), votes: num(o.votes, 1e6) } : null;
      }) ?? [],
    };
  }

  const v = obj(r.vote);
  if (v && v.open === true) {
    out.vote = {
      open: true,
      options: list(v.options, 6, (o) => str(o, 60)) ?? [],
      tally: list(v.tally, 6, (n) => num(n, 1e6) ?? 0) ?? [],
      closesAt: time(v.closesAt),
    };
  } else if (v) out.vote = { open: false };

  const top = obj(r.top);
  if (top) {
    out.top = {};
    for (const stat of ["playtime", "kills", "pvp", "mined", "walked", "deaths", "money"]) {
      const rows = list(top[stat], 10, (x) => {
        const o = obj(x);
        return o && name(o.name) && num(o.value) !== undefined ? { name: o.name, value: num(o.value) } : null;
      });
      if (rows) out.top[stat] = rows;
    }
  }

  const feed = list(r.feed, 25, (x) => {
    const o = obj(x);
    const kind = o && oneOf(o.kind, ["join", "vote", "invite", "rule", "veto", "election", "mayor", "recall", "end"]);
    return kind && time(o.t) && str(o.text) ? { t: time(o.t), kind, text: str(o.text, 140) } : null;
  });
  if (feed?.length) out.feed = feed;
  return out;
}
