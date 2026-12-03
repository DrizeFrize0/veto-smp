import { describe, expect, it } from "vitest";
import { findLeftovers } from "../src/setup/cleanup.js";
import type { ChannelSnapshot, RoleSnapshot } from "../src/setup/plan.js";
import { emptyState } from "../src/setup/state.js";

const ch = (id: string, name: string, kind: ChannelSnapshot["kind"], parentId: string | null = null): ChannelSnapshot =>
  ({ id, name, kind, parentId, topic: null });
const role = (id: string, name: string, managed = false): RoleSnapshot =>
  ({ id, name, color: 0, hoist: false, mentionable: false, managed });

describe("findLeftovers", () => {
  const state = emptyState();
  state.categories = { start: "c1", tickets: "ct" };
  state.channels = { welcome: "w", general: "g" };
  state.roles = { staff: "rs", member: "rm" };
  state.archiveCategory = "ca";

  const snap = {
    channels: [
      ch("c1", "START", "category"), ch("w", "welcome", "text", "c1"), ch("g", "general", "text", "c1"),
      ch("ct", "TICKETS", "category"), ch("t1", "help-0001", "text", "ct"),
      ch("ca", "📦 Archive", "category"), ch("a1", "old-thing", "text", "ca"),
      ch("old", "OLD STUFF", "category"), ch("o1", "old-chat", "text", "old"), ch("o2", "Old VC", "voice", "old"),
      ch("loose", "random", "text"),
      ch("th", "a thread", "other", "g"),
      ch("rules", "rules", "text"),
    ],
    roles: [role("rs", "Staff"), role("rm", "Member"), role("rb", "Server Booster", true), role("rold", "Helper")],
  };

  it("lists only what the layout doesn't own", () => {
    const left = findLeftovers(snap, state, ["rules"]);
    expect(left.channels.map((c) => c.id).sort()).toEqual(["loose", "o1", "o2", "old"]);
    expect(left.roles.map((r) => r.id)).toEqual(["rold"]);
  });

  it("returns nothing on a clean server", () => {
    const clean = { channels: snap.channels.filter((c) => !["old", "o1", "o2", "loose", "rules"].includes(c.id)), roles: snap.roles.slice(0, 3) };
    expect(findLeftovers(clean, state)).toEqual({ channels: [], roles: [] });
  });
});
