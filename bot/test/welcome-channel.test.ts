import { describe, expect, it } from "vitest";
import { WELCOME_CHANNEL } from "../src/features/welcome.js";
import { LAYOUT } from "../src/setup/layout.js";

describe("welcome messages", () => {
  it("go to the welcome channel, not general (jado, 17 Dec)", () => {
    expect(WELCOME_CHANNEL).toBe("welcome");
    const keys = LAYOUT.flatMap((c) => c.channels.map((ch) => ch.key));
    expect(keys).toContain(WELCOME_CHANNEL);
  });
});
