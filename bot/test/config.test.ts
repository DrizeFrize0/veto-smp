import { describe, expect, it } from "vitest";
import { ConfigError, loadConfig } from "../src/config.js";

const ID = "123456789012345678";
const good = {
  DISCORD_TOKEN: "token",
  DISCORD_CLIENT_ID: ID,
  DISCORD_GUILD_ID: ID,
  BRIDGE_CHANNEL_ID: ID,
  TICKET_CATEGORY_ID: ID,
  STAFF_ROLE_ID: ID,
  VETOCORE_TOKEN: "x".repeat(43),
};

describe("loadConfig", () => {
  it("reads a good .env with defaults", () => {
    const config = loadConfig(good);
    expect(config.vetocoreUrl).toBe("http://127.0.0.1:8765");
    expect(config.eventsPort).toBe(3000);
    expect(config.linkedRoleId).toBeUndefined();
  });

  it("lists every problem at once", () => {
    try {
      loadConfig({ ...good, DISCORD_TOKEN: "", STAFF_ROLE_ID: "abc", VETOCORE_TOKEN: "short" });
      expect.unreachable();
    } catch (error) {
      expect(error).toBeInstanceOf(ConfigError);
      const message = (error as Error).message;
      expect(message).toContain("DISCORD_TOKEN is missing");
      expect(message).toContain("STAFF_ROLE_ID must be a Discord ID");
      expect(message).toContain("VETOCORE_TOKEN looks too short");
    }
  });

  it("strips a trailing slash from the VetoCore URL", () => {
    expect(loadConfig({ ...good, VETOCORE_URL: "http://127.0.0.1:9000/" }).vetocoreUrl).toBe("http://127.0.0.1:9000");
  });
});
