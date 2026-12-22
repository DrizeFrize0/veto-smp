import { existsSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { describe, expect, it } from "vitest";
import { BANNERS, COLORS, bannerUrl, brandEmbed, withBanner } from "../src/brand.js";
import { BOOSTER_COLOR, LAYOUT, ROLES, matchesName } from "../src/setup/layout.js";
import { PANELS } from "../src/setup/panels.js";

const DISCORD_DARK = 0x313338;
const linear = (c: number) => [16, 8, 0].map((s) => ((c >> s) & 255) / 255).map((v) => (v <= 0.04045 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4)) as [number, number, number];
const luminance = (c: number) => { const [r, g, b] = linear(c); return 0.2126 * r + 0.7152 * g + 0.0722 * b; };
const contrast = (a: number, b: number) => {
  const [hi, lo] = [luminance(a), luminance(b)].sort((x, y) => y - x) as [number, number];
  return (hi + 0.05) / (lo + 0.05);
};
/** How different two colours look (distance in OKLab). Under about 0.05 they're hard to tell apart as names in chat. */
function difference(a: number, b: number): number {
  const lab = (c: number) => {
    const [r, g, bl] = linear(c);
    const l = Math.cbrt(0.4122 * r + 0.5363 * g + 0.0514 * bl);
    const m = Math.cbrt(0.2119 * r + 0.6807 * g + 0.1074 * bl);
    const s = Math.cbrt(0.0883 * r + 0.2817 * g + 0.63 * bl);
    return [0.2105 * l + 0.7936 * m - 0.0041 * s, 1.978 * l - 2.4286 * m + 0.4506 * s, 0.0259 * l + 0.7828 * m - 0.8087 * s];
  };
  const y = lab(b);
  return Math.hypot(...lab(a).map((v, i) => v - y[i]!));
}

describe("role colours", () => {
  const coloured = [...ROLES.filter((r) => r.color).map((r) => ({ name: r.name, color: r.color })), { name: "Server Booster", color: BOOSTER_COLOR }];

  it.each(coloured)("$name is readable on Discord's dark theme", ({ color }) => {
    expect(contrast(color, DISCORD_DARK)).toBeGreaterThanOrEqual(4.5);
  });
  it("no two look the same", () => {
    const tooClose = coloured.flatMap((a, i) => coloured.slice(i + 1).filter((b) => difference(a.color, b.color) < 0.05).map((b) => `${a.name} / ${b.name}`));
    expect(tooClose).toEqual([]);
  });
  it("adopts every role from before the refresh by its old plain name", () => {
    for (const old of ["Owner", "Admin", "Developer", "Sr. Moderator", "Moderator", "Trial Moderator", "Helper", "Builder", "Staff", "Founder", "Creator",
      "Trivia Champion", "Bots", "Legend", "Veteran", "Explorer", "Settler", "Clan Leader", "Member", "Linked", "Events Ping", "Town Ping", "Dev-log Ping"]) {
      expect(ROLES.filter((r) => matchesName(old, r)), old).toHaveLength(1);
    }
  });
});

describe("channel polish", () => {
  it("every text channel has a topic, within Discord's limit", () => {
    for (const ch of LAYOUT.flatMap((c) => c.channels).filter((c) => !c.voice)) {
      expect(ch.topic, ch.name).toBeTruthy();
      expect(ch.topic!.length).toBeLessThanOrEqual(1024);
    }
  });
});

describe("panel banners", () => {
  it("every banner picture exists on the website", () => {
    for (const b of BANNERS) {
      const path = bannerUrl(b).replace("https://vetosmp.net/", "../../site/");
      expect(existsSync(fileURLToPath(new URL(path, import.meta.url))), path).toBe(true);
    }
  });
  it("every player panel has one", () => {
    expect(PANELS.filter((p) => !p.theme).map((p) => p.key)).toEqual(["rulesHelper", "rulesMod", "rulesAdmin", "rulesDev"]);
  });
  it("sits on top of the text, in the same colour, and keeps the buttons", () => {
    const embed = brandEmbed().setTitle("Hi");
    const out = withBanner("welcome", COLORS.sky, { embeds: [embed], components: [] });
    const [banner, body] = out.embeds!.map((e) => (e as typeof embed).toJSON());
    expect(banner).toEqual({ color: COLORS.sky, image: { url: "https://vetosmp.net/img/discord/welcome.jpg?v=2" } });
    expect(body).toMatchObject({ title: "Hi", color: COLORS.sky });
    expect(out.components).toEqual([]);
  });
});
