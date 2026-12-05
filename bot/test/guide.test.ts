import { readFileSync } from "node:fs";
import { describe, expect, it } from "vitest";
import { chapterEmbed, guidePanel, lineToMarkdown, parseGuide } from "../src/features/guide.js";

const real = readFileSync(new URL("../../infra/server/essentials/info.txt", import.meta.url), "utf8");

describe("guide", () => {
  it("turns colour codes into markdown", () => {
    expect(lineToMarkdown("&b/info start &7- your first 10 minutes")).toBe("**/info start** - your first 10 minutes");
    expect(lineToMarkdown("&f1. &7You got a &bgolden shovel&7.")).toBe("1. You got a **golden shovel**.");
  });

  it("splits info.txt into the same pages as /info", () => {
    const g = parseGuide(real);
    expect(g.title).toBe("Veto SMP guide");
    expect(g.intro).not.toContain("/info");
    const keys = g.chapters.map((c) => c.key);
    expect(keys).toContain("start");
    expect(keys).toContain("claims");
    expect(keys.length).toBeLessThanOrEqual(25); // Discord menu limit
    for (const c of g.chapters) expect(c.body).not.toMatch(/&[0-9a-fk-or]/);
  });

  it("builds a panel and a page", () => {
    const g = parseGuide(real);
    expect(guidePanel(g).components).toHaveLength(1);
    expect(chapterEmbed(g, "claims")?.data.title).toContain("Land claims");
    expect(chapterEmbed(g, "nope")).toBeNull();
    expect(guidePanel(null).components).toBeUndefined();
  });
});
