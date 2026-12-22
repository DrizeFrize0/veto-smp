import { PermissionFlagsBits as F } from "discord.js";
import { mkdtempSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { describe, expect, it } from "vitest";
import { LAYOUT, ROLES, matchesName } from "../src/setup/layout.js";
import { describePlan, makePlan, overwritesFor, withExtra, type Snapshot } from "../src/setup/plan.js";
import { StateStore, emptyState } from "../src/setup/state.js";
import { rulesToEmbed } from "../src/setup/panels.js";

const empty: Snapshot = { roles: [], channels: [] };
const ids = { everyone: "1", staff: "2", linked: "3", bot: "4", member: "5" };

describe("layout", () => {
  it("has unique keys and names", () => {
    const keys = LAYOUT.flatMap((c) => c.channels.map((ch) => ch.key));
    expect(new Set(keys).size).toBe(keys.length);
    expect(new Set(ROLES.map((r) => r.name)).size).toBe(ROLES.length);
  });

  it("matches old channel names to the new ones", () => {
    const mcChat = LAYOUT.find((c) => c.key === "community")!.channels.find((c) => c.key === "mcChat")!;
    expect(matchesName("mc-chat", mcChat)).toBe(true);
    expect(matchesName("🎮・mc-chat", mcChat)).toBe(true);
    expect(matchesName("general", mcChat)).toBe(false);
  });
});

describe("makePlan", () => {
  it("creates everything on an empty server", () => {
    const plan = makePlan(empty, emptyState());
    expect(plan.roles.every((r) => r.changes[0] === "create")).toBe(true);
    expect(plan.channels.length).toBe(LAYOUT.flatMap((c) => c.channels).length);
    expect(describePlan(plan).length).toBeGreaterThan(20);
  });

  it("adopts existing channels and roles instead of duplicating them", () => {
    const snap: Snapshot = {
      roles: [
        { id: "10", name: "Staff", color: 0, hoist: false, mentionable: true, managed: false },
        { id: "13", name: "🔨 Moderator", color: 0x4da3ff, hoist: true, mentionable: true, managed: false },
        { id: "11", name: "Linked", color: 0x123456, hoist: false, mentionable: false, managed: false },
        { id: "12", name: "Veto", color: 0, hoist: false, mentionable: false, managed: true },
      ],
      channels: [
        { id: "20", name: "mc-chat", kind: "text", parentId: null, topic: null },
        { id: "21", name: "Tickets", kind: "category", parentId: null, topic: null },
      ],
    };
    const plan = makePlan(snap, emptyState());
    expect(plan.roles.find((r) => r.key === "staff")).toEqual({ key: "staff", id: "10", changes: [] });
    // the old "Moderator" role is now the Mod rank, not Staff
    expect(plan.roles.find((r) => r.key === "mod")).toEqual({ key: "mod", id: "13", changes: [] });
    // roles from before the emoji names are renamed, not duplicated
    expect(plan.roles.find((r) => r.key === "linked")).toEqual({ key: "linked", id: "11", changes: ['rename "Linked" → "🔗 Linked"', "colour"] });
    const mc = plan.channels.find((c) => c.key === "mcChat")!;
    expect(mc.id).toBe("20");
    expect(mc.changes).toContain('rename "mc-chat" → "🎮・mc-chat"');
    expect(plan.categories.find((c) => c.key === "tickets")!.id).toBe("21");
  });

  it("prefers the saved ID even if someone renamed the channel", () => {
    const snap: Snapshot = { roles: [], channels: [{ id: "30", name: "chat-renamed", kind: "text", parentId: null, topic: null }] };
    const state = { ...emptyState(), channels: { general: "30" } };
    expect(makePlan(snap, state).channels.find((c) => c.key === "general")!.id).toBe("30");
  });

  it("splits the old changelog once: old channel goes to staff, players get a new one", () => {
    const old = { id: "50", name: "📝・changelog", kind: "text" as const, parentId: null, topic: null };
    const state = { ...emptyState(), channels: { changelog: "50" } };
    const plan = makePlan({ roles: [], channels: [old] }, state);
    const at = (p: typeof plan, key: string) => p.channels.find((c) => c.key === key)!;
    expect(at(plan, "devChangelog").id).toBe("50");
    expect(at(plan, "changelog")).toMatchObject({ id: null, changes: ["create"] });
    expect(describePlan(plan)[0]).toContain("Nothing is deleted");

    const after = { ...emptyState(), channels: { changelog: "51", devChangelog: "50" } };
    const again = makePlan({ roles: [], channels: [{ ...old, name: "🧰・dev-changelog" }, { ...old, id: "51" }] }, after);
    expect([at(again, "devChangelog").id, at(again, "changelog").id, again.notes]).toEqual(["50", "51", []]);
  });

  it("never matches a voice channel for a text channel", () => {
    const snap: Snapshot = { roles: [], channels: [{ id: "40", name: "general", kind: "voice", parentId: null, topic: null }] };
    expect(makePlan(snap, emptyState()).channels.find((c) => c.key === "general")!.id).toBeNull();
  });
});

describe("overwritesFor", () => {
  const find = (list: ReturnType<typeof overwritesFor>, id: string) => list.find((o) => o.id === id)!;

  it("readonly: members read, can't post, can still press buttons", () => {
    const member = find(overwritesFor("readonly", ids), "5");
    expect(member.deny).toContain(F.SendMessages);
    expect(member.allow).toContain(F.UseApplicationCommands);
  });

  it("everything but #verify is hidden until you verify", () => {
    for (const access of ["public", "readonly", "linked", "staff", "hidden"] as const) {
      expect(find(overwritesFor(access, ids), "1").deny).toContain(F.ViewChannel);
    }
    for (const access of ["public", "readonly", "linked"] as const) {
      expect(find(overwritesFor(access, ids), "5").allow).toContain(F.ViewChannel);
    }
    const verify = overwritesFor("verify", ids);
    expect(find(verify, "1").allow).toContain(F.ViewChannel);
    expect(find(verify, "1").deny).toContain(F.SendMessages);
    expect(find(verify, "5").deny).toContain(F.ViewChannel);
  });

  it("linked: only linked players talk", () => {
    const o = overwritesFor("linked", ids);
    expect(find(o, "5").deny).toContain(F.SendMessages);
    expect(find(o, "3").allow).toContain(F.SendMessages);
  });

  it("staff: hidden from everyone, staff and bot see it", () => {
    const o = overwritesFor("staff", ids);
    expect(find(o, "1").deny).toContain(F.ViewChannel);
    expect(find(o, "2").allow).toContain(F.ViewChannel);
    expect(find(o, "4").allow).toContain(F.ViewChannel);
  });
});

describe("rank-only staff channels", () => {
  it("only the listed ranks see it, read-only; the umbrella Staff role doesn't", () => {
    const o = overwritesFor("staff", ids, ["r1", "r2"]);
    expect(o.find((x) => x.id === "1")!.deny).toContain(F.ViewChannel);
    expect(o.find((x) => x.id === "r1")!.allow).toContain(F.ViewChannel);
    expect(o.find((x) => x.id === "r2")!.deny).toContain(F.SendMessages);
    expect(o.find((x) => x.id === "2")).toBeUndefined();
  });
});

describe("media team channels", () => {
  const roleIds = { jrMedia: "j", media: "m", srMedia: "s" };
  const canPost = (key: string, role: string) => {
    const spec = LAYOUT.flatMap((c) => c.channels).find((c) => c.key === key)!;
    return withExtra(overwritesFor(spec.access, ids), spec.extra, roleIds).find((o) => o.id === role)?.allow.includes(F.SendMessages) ?? false;
  };
  it("they post in news and staff-chat, the Jr. not in announcements", () => {
    for (const key of ["devlog", "events", "staffChat"]) expect(["j", "m", "s"].map((r) => canPost(key, r)), key).toEqual([true, true, true]);
    expect(["j", "m", "s"].map((r) => canPost("announcements", r))).toEqual([false, true, true]);
  });
  it("they get nothing in the other staff channels", () => {
    const open = LAYOUT.find((c) => c.key === "staff")!.channels.filter((c) => c.extra).map((c) => c.key);
    expect(open).toEqual(["staffChat"]);
  });
  it("a role that doesn't exist yet is skipped", () => {
    expect(withExtra([], { media: [F.SendMessages] }, {})).toEqual([]);
  });
});

describe("StateStore", () => {
  it("saves and reloads", () => {
    const file = join(mkdtempSync(join(tmpdir(), "veto-")), "sub", "state.json");
    const store = new StateStore(file);
    store.update((s) => { s.channels.general = "123"; });
    expect(new StateStore(file).channel("general")).toBe("123");
  });

  it("starts empty when the file is missing or broken", () => {
    expect(StateStore.read("/nonexistent/state.json")).toEqual(emptyState());
  });
});

describe("rulesToEmbed", () => {
  it("turns each ## section into a field", () => {
    const embed = rulesToEmbed("# Veto Rules\nBe nice.\n\n## 1. Cheating\nNo hacks.\n\n## 2. Chat\nNo spam.").toJSON();
    expect(embed.title).toBe("📜 Veto Rules");
    expect(embed.description).toBe("Be nice.");
    expect(embed.fields?.map((f) => f.name)).toEqual(["1. Cheating", "2. Chat"]);
    expect(embed.fields?.[0]?.value).toBe("No hacks.");
  });
});
