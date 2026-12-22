// Tests for functions/api/live.js. Run: node --test tests/site
import { test } from "node:test";
import assert from "node:assert/strict";
import { clean, onRequestGet, onRequestPost } from "../../functions/api/live.js";

function kv() {
  const m = new Map();
  return { get: async (k) => m.get(k) ?? null, put: async (k, v) => void m.set(k, v), m };
}
const post = (body, token) =>
  new Request("https://vetosmp.net/api/live", {
    method: "POST",
    headers: token ? { Authorization: `Bearer ${token}` } : {},
    body: typeof body === "string" ? body : JSON.stringify(body),
  });

test("clean keeps known fields and drops the rest", () => {
  const out = clean({
    server: { online: true, players: 7, max: 50, secret: "x" },
    town: {
      month: "2027-01",
      mayor: { name: "Nulyx", vetoesLeft: 1, vetoesMax: 2, uuid: "hide" },
      election: { phase: "voting", candidates: [{ name: "Nulyx", votes: 4 }, { name: "<script>", votes: 1 }] },
      rules: [
        { name: "No food regen", kind: "bad", status: "active" },
        { name: "Old", status: "expired" },
      ],
    },
    vote: { open: true, options: ["a", "b"], tally: [0, 3] },
    top: { playtime: [{ name: "Nulyx", value: 3600 }], hacks: [1] },
    evil: true,
  }, 5);
  assert.equal(out.updatedAt, 5);
  assert.deepEqual(out.server, { online: true, players: 7, max: 50 });
  assert.equal(out.town.mayor.name, "Nulyx");
  assert.equal(out.town.mayor.uuid, undefined);
  assert.deepEqual(out.town.election.candidates.map((c) => c.name), ["Nulyx"]);
  assert.deepEqual(out.town.rules.map((r) => r.name), ["No food regen"]);
  assert.deepEqual(out.vote.tally, [0, 3]);
  assert.deepEqual(Object.keys(out.top), ["playtime"]);
  assert.equal(out.evil, undefined);
});

test("POST needs the token", async () => {
  const env = { LIVE: kv(), SITE_PUSH_TOKEN: "t".repeat(40) };
  assert.equal((await onRequestPost({ env, request: post({}, "wrong") })).status, 401);
  assert.equal((await onRequestPost({ env, request: post({}) })).status, 401);
  assert.equal((await onRequestPost({ env, request: post("{bad", env.SITE_PUSH_TOKEN) })).status, 400);
  assert.equal((await onRequestPost({ env, request: post("x".repeat(40000), env.SITE_PUSH_TOKEN) })).status, 413);
  assert.equal((await onRequestPost({ env, request: post({ server: { online: true } }, env.SITE_PUSH_TOKEN) })).status, 200);
  assert.ok(env.LIVE.m.get("snapshot").includes('"online":true'));
});

test("POST without KV set up says so", async () => {
  assert.equal((await onRequestPost({ env: {}, request: post({}, "x") })).status, 503);
});

test("GET merges the snapshot with Discord's invite counts", async () => {
  const env = { LIVE: kv() };
  await env.LIVE.put("snapshot", JSON.stringify({ updatedAt: 1, server: { online: true, players: 2, max: 50 } }));
  const realFetch = globalThis.fetch;
  globalThis.fetch = async () => Response.json({ approximate_member_count: 120, approximate_presence_count: 30, guild: { name: "Veto SMP" } });
  try {
    const res = await onRequestGet({ env, request: new Request("https://vetosmp.net/api/live") });
    const body = await res.json();
    assert.equal(body.server.players, 2);
    assert.equal(body.discord.members, 120);
    assert.equal(body.discord.online, 30);
    assert.equal(res.headers.get("Access-Control-Allow-Origin"), "*");
  } finally {
    globalThis.fetch = realFetch;
  }
});

test("GET still answers when Discord and KV are both missing", async () => {
  const realFetch = globalThis.fetch;
  globalThis.fetch = async () => { throw new Error("offline"); };
  try {
    const res = await onRequestGet({ env: {}, request: new Request("https://vetosmp.net/api/live") });
    assert.equal(res.status, 200);
    assert.deepEqual(await res.json(), {});
  } finally {
    globalThis.fetch = realFetch;
  }
});

test("clean keeps online names, more leaderboards and a safe feed", () => {
  const out = clean({
    server: { online: true, players: 2, list: ["Nulyx", "<img src=x>", "Steve"] },
    top: { mined: [{ name: "Nulyx", value: 9 }], walked: [{ name: "Steve", value: 3 }] },
    feed: [
      { t: 5, kind: "veto", text: "Mayor Nulyx vetoed Pearl Ban", extra: 1 },
      { t: 6, kind: "chat", text: "nope" },
      { t: 7, kind: "join", text: "x".repeat(500) },
    ],
  }, 9);
  assert.deepEqual(out.server.list, ["Nulyx", "Steve"]);
  assert.deepEqual(Object.keys(out.top), ["mined", "walked"]);
  assert.deepEqual(out.feed[0], { t: 5, kind: "veto", text: "Mayor Nulyx vetoed Pearl Ban" });
  assert.equal(out.feed.length, 2);
  assert.equal(out.feed[1].text.length, 140);
});

test("times survive cleaning (they are bigger than the cap for other numbers)", () => {
  const at = Date.parse("2027-01-08T00:00:00+03:00");
  const out = clean({
    town: { mayor: { name: "Nulyx", since: at }, election: { phase: "voting", endsAt: at }, recall: { active: true, phase: "voting", endsAt: at } },
    vote: { open: true, options: ["a"], closesAt: at },
    feed: [{ kind: "join", text: "Nulyx joined", t: at }],
  }, at);
  assert.equal(out.town.mayor.since, at);
  assert.equal(out.town.election.endsAt, at);
  assert.equal(out.town.recall.endsAt, at);
  assert.equal(out.vote.closesAt, at);
  assert.equal(out.feed[0].t, at);
});
