import { describe, expect, it } from "vitest";
import { alertEmbed, parseAntiCheat, punishEmbed, severity } from "../src/features/anticheat.js";
import { COLORS } from "../src/brand.js";

describe("Vulcan anti-cheat embeds", () => {
  it("rejects bad names and fills defaults", () => {
    expect(parseAntiCheat({ name: "x; op me", check: "Speed" })).toBeNull();
    const d = parseAntiCheat({ name: "Cheater_1", check: "Speed", type: "A", vl: "7", maxVl: 20 })!;
    expect(d.vl).toBe(7);
    expect(d.folded).toBe(0);
    expect(d.uuid).toBeUndefined();
  });

  it("colours by confidence", () => {
    expect(severity(2, 20).color).toBe(COLORS.sky);
    expect(severity(10, 20).color).toBe(COLORS.gold);
    expect(severity(18, 20).color).toBe(COLORS.red);
    expect(severity(5, 10).bar).toBe("▰▰▰▰▰▱▱▱▱▱");
    expect(severity(5, 0).label).toBe("Low");
  });

  it("builds a branded alert with lag warning and folded count", () => {
    const d = parseAntiCheat({ name: "Bob", check: "Reach", type: "B", vl: 16, maxVl: 20, folded: 3, ping: 320, tps: 19.9 })!;
    const json = alertEmbed(d).toJSON();
    expect(json.title).toBe("Bob flagged Reach (B)");
    expect(json.author?.name).toBe("Veto Shield · Alert");
    expect(json.color).toBe(COLORS.red);
    expect(json.description).toContain("+3 more flags");
    expect(json.description).toContain("could be lag");
    expect(json.fields?.map((f) => f.name)).toEqual(["📶 Ping", "⏱ TPS"]);
  });

  it("builds a punishment embed showing what ran", () => {
    const d = parseAntiCheat({ name: "Bob", check: "KillAura", type: "A", vl: 10, action: "essentials:tempban Bob 30d x" })!;
    const json = punishEmbed(d).toJSON();
    expect(json.title).toContain("Bob was removed for KillAura (A)");
    expect(json.description).toContain("`essentials:tempban Bob 30d x`");
  });

  it("says so in alert-only mode", () => {
    const json = punishEmbed(parseAntiCheat({ name: "Bob", check: "Fly", type: "A", vl: 8 })!).toJSON();
    expect(json.title).toContain("hit the limit");
    expect(json.description).toContain("Alert-only mode");
  });
});
