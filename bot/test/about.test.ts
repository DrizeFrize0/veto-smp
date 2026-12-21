import { readFileSync } from "node:fs";
import { describe, expect, it } from "vitest";
import { LAUNCH, aboutPanel, socialUrl } from "../src/features/about.js";
import type { Ctx } from "../src/context.js";
import { emptyState } from "../src/setup/state.js";

const ctxWith = (socials: Record<string, string>) =>
  ({ store: { get: () => ({ ...emptyState(), socials }), channel: (k: string) => k } }) as unknown as Ctx;
type Json = { toJSON(): { fields?: { name: string; value: string }[]; components?: { url: string }[] } };

describe("socialUrl", () => {
  it("accepts the usual ways to paste a link and drops tracking", () => {
    expect(socialUrl("tiktok", "https://www.tiktok.com/@veto?_r=1&_t=abc")).toBe("https://www.tiktok.com/@veto");
    expect(socialUrl("youtube", "youtube.com/@veto/")).toBe("https://youtube.com/@veto");
    expect(socialUrl("x", " https://twitter.com/veto ")).toBe("https://twitter.com/veto");
  });
  it("refuses other sites, lookalikes and links without a profile", () => {
    for (const bad of ["https://evil.com/@veto", "https://tiktok.com.evil.com/@veto", "https://tiktok.com@evil.com/x", "https://nottiktok.com/@veto", "https://tiktok.com", "javascript:alert(1)", "@veto", ""]) {
      expect(socialUrl("tiktok", bad), bad).toBeNull();
    }
  });
});

describe("aboutPanel", () => {
  it("says socials are coming soon until there are some", () => {
    const p = aboutPanel(ctxWith({}));
    expect(p.components).toHaveLength(1);
    expect((p.embeds![0] as unknown as Json).toJSON().fields!.find((f) => f.name === "📱 Follow us")!.value).toMatch(/^Coming soon/);
  });
  it("shows each saved account as a link and a button", () => {
    const p = aboutPanel(ctxWith({ youtube: "https://youtube.com/@veto" }));
    expect((p.embeds![0] as unknown as Json).toJSON().fields!.find((f) => f.name === "📱 Follow us")!.value).toContain("(https://youtube.com/@veto)");
    expect((p.components![1] as unknown as Json).toJSON().components!.map((b) => b.url)).toEqual(["https://youtube.com/@veto"]);
  });
  it("has the same launch time as the website", () => {
    const at = /launchAt: "([^"]+)"/.exec(readFileSync(new URL("../../site/config.js", import.meta.url), "utf8"))![1]!;
    expect(Date.parse(at) / 1000).toBe(LAUNCH);
  });
});
