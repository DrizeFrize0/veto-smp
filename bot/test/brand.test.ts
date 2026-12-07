import { describe, expect, it } from "vitest";
import { COLORS, EMBED, brandEmbed, brandFooter } from "../src/brand.js";
import { renderStatus } from "../src/features/status.js";

describe("brand embeds", () => {
  it("are royal blue with the Veto footer", () => {
    const e = brandEmbed().toJSON();
    expect(e.color).toBe(EMBED);
    expect(e.footer?.text).toBe("❄ Veto SMP · play.vetosmp.net");
  });
  it("keep extra footer info behind the brand", () => {
    expect(brandFooter("Updates every minute").text).toBe("❄ Veto SMP · Updates every minute");
    expect(brandEmbed(COLORS.gold).toJSON().color).toBe(COLORS.gold);
  });
  it("status embed carries the brand footer", () => {
    const e = renderStatus(null, new Date(0)).embeds![0] as { toJSON(): { footer?: { text: string } } };
    expect(e.toJSON().footer?.text).toBe("❄ Veto SMP · Updates every minute");
  });
});
