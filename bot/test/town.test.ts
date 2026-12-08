import { describe, expect, it, vi } from "vitest";
import { formatTownEvent, renderTown } from "../src/features/town.js";
import { VetoCoreClient, type TownState } from "../src/vetocore.js";

type Row = { toJSON(): { components: { custom_id: string }[] } };
const ids = (msg: ReturnType<typeof renderTown>) =>
  (msg.components as unknown as Row[]).flatMap((r) => r.toJSON().components.map((c) => c.custom_id));

const base: TownState = {
  month: "2027-01",
  mayor: { name: "Nulyx", vetoesLeft: 1, vetoesMax: 2, taxPercent: 3 },
  election: { phase: "none", endsAt: 1_800_000_000_000, signaturesNeeded: 5, candidates: [] },
  recall: { active: false },
  rules: [
    { id: "no_food_regen", name: "Starving Season", kind: "bad", status: "upcoming", liveAt: 1_800_000_000_000 },
    { id: "double_xp", name: "Double XP", kind: "good", status: "active" },
    { id: "keep_inventory", name: "Safety Net", kind: "good", status: "vetoed" },
  ],
  suggestions: [{ id: 4, name: "Pig Day", by: "Steve", votes: 2 }],
};

describe("Town Hall panel", () => {
  it("shows the mayor, rules and ideas", () => {
    const json = JSON.stringify(renderTown(base).embeds![0]);
    expect(json).toContain("Nulyx");
    expect(json).toContain("1/2 vetoes left");
    expect(json).toContain("~~Safety Net~~");
    expect(json).toContain("<t:1800000000:R>");
    expect(json).toContain("Pig Day");
  });

  it("offers the right buttons for each phase", () => {
    expect(ids(renderTown(base))).toEqual(["town:veto", "town:suggest", "town:ideas", "town:recall"]);
    const nominations = renderTown({ ...base, rules: [], election: { phase: "signatures", candidates: [{ name: "Steve", signatures: 2 }] } });
    expect(ids(nominations)).toEqual(["town:run", "town:sign", "town:suggest", "town:ideas", "town:recall"]);
    const voting = renderTown({ ...base, rules: [], election: { phase: "voting", candidates: [{ name: "Steve", qualified: true, votes: 3 }] } });
    expect(ids(voting)).toContain("town:vote");
    const recall = renderTown({ ...base, rules: [], recall: { active: true, phase: "voting", yes: 10, no: 2 } });
    expect(ids(recall)).toEqual(["town:suggest", "town:ideas", "town:recall-yes", "town:recall-no"]);
  });

  it("hides candidates without enough signatures while voting", () => {
    const json = JSON.stringify(renderTown({ ...base, election: { phase: "voting", candidates: [
      { name: "Steve", qualified: true, votes: 3 }, { name: "Alex", qualified: false },
    ] } }).embeds![0]);
    expect(json).toContain("Steve");
    expect(json).not.toContain("Alex");
  });

  it("has no mayor buttons without a mayor", () => {
    expect(ids(renderTown({ ...base, mayor: null }))).toEqual(["town:suggest", "town:ideas"]);
  });
});

describe("town events", () => {
  it("pings for a new rule and can't ping everyone", () => {
    const line = formatTownEvent("town_rule_announced", { name: "@everyone Pig Day", kind: "bad", description: "x", liveAt: 1_800_000_000_000 })!;
    expect(line.ping).toBe(true);
    expect(line.text).not.toContain("@everyone");
    expect(line.text).toContain("🔴 bad");
  });

  it("announces the election result", () => {
    const line = formatTownEvent("town_mayor_elected", { name: "Nulyx", votes: 7, results: [{ name: "Nulyx", votes: 7 }, { name: "Steve", votes: 3 }] })!;
    expect(line.text).toContain("new Mayor of Veto");
    expect(line.text).toContain("2. Steve: 3");
  });

  it("ignores unknown events", () => {
    expect(formatTownEvent("town_pay", {})).toBeNull();
  });
});

describe("VetoCore town API", () => {
  const client = (status: number, body: unknown) => {
    const fetchImpl = vi.fn(async () => new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } }));
    return { api: new VetoCoreClient("http://x", "t", fetchImpl as unknown as typeof fetch), fetchImpl };
  };

  it("passes the game's message through", async () => {
    const { api, fetchImpl } = client(200, { ok: true, message: "You voted for Steve." });
    expect(await api.townAction("123456789012345678", { action: "vote", candidate: "Steve" })).toEqual({ ok: true, message: "You voted for Steve." });
    const sent = JSON.parse((fetchImpl.mock.calls[0] as unknown as [string, RequestInit])[1].body as string);
    expect(sent).toEqual({ discordId: "123456789012345678", action: "vote", candidate: "Steve" });
  });

  it("reports rejections and missing links", async () => {
    expect(await client(409, { error: "rejected", message: "Voting opens on day 26." }).api.townAction("1", { action: "recall-sign" }))
      .toEqual({ ok: false, reason: "rejected", message: "Voting opens on day 26." });
    expect((await client(404, { error: "not_linked" }).api.townAction("1", { action: "recall-sign" })).ok).toBe(false);
    expect((await client(404, { error: "town_off" }).api.townAction("1", { action: "recall-sign" }) as { reason: string }).reason).toBe("off");
  });
});
