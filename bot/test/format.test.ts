import { describe, expect, it } from "vitest";
import { defuseMentions, discordToGame, escapeMarkdown, formatEvent, formatEventReminder, formatGuard, formatVoteMonth, formatWarn } from "../src/format.js";

describe("formatEvent", () => {
  it("formats chat with escaped names", () => {
    expect(formatEvent({ type: "chat", data: { name: "cool_guy", message: "hi" } })).toBe("**cool\\_guy**: hi");
  });

  it("never lets Minecraft chat ping everyone", () => {
    const line = formatEvent({ type: "chat", data: { name: "x", message: "@everyone free diamonds" } })!;
    expect(line).not.toContain("@everyone");
  });

  it("escapes markdown so players can't hide text", () => {
    expect(formatEvent({ type: "chat", data: { name: "x", message: "||spoiler|| **bold**" } })).toBe(
      "**x**: \\|\\|spoiler\\|\\| \\*\\*bold\\*\\*",
    );
  });

  it("formats joins, quits and deaths", () => {
    expect(formatEvent({ type: "join", data: { name: "Steve", online: 3 } })).toContain("Steve** joined (3 online)");
    expect(formatEvent({ type: "quit", data: { name: "Steve", online: 2 } })).toContain("left (2 online)");
    expect(formatEvent({ type: "death", data: { name: "Steve", message: "Steve fell" } })).toContain("Steve fell");
  });

  it("ignores unknown or broken events", () => {
    expect(formatEvent({ type: "explode", data: { name: "x" } })).toBeNull();
    expect(formatEvent({ type: "chat", data: {} })).toBeNull();
    expect(formatEvent({ type: "chat", data: { name: "x" } })).toBeNull();
  });

  it("cuts very long messages to Discord's limit", () => {
    const line = formatEvent({ type: "chat", data: { name: "x", message: "a".repeat(5000) } })!;
    expect(line.length).toBeLessThanOrEqual(1900);
  });
});

describe("helpers", () => {
  it("escapeMarkdown escapes special characters", () => {
    expect(escapeMarkdown("a_b*c`d")).toBe("a\\_b\\*c\\`d");
  });

  it("defuseMentions breaks user and role pings", () => {
    expect(defuseMentions("<@123456789012345678> <@&123456789012345678> @here")).toBe(
      "@123456789012345678 @123456789012345678 @​here",
    );
  });
});

describe("discordToGame", () => {
  it("turns Discord syntax into readable text", () => {
    expect(discordToGame("hi <@123456789012345678> look <:pog:123456789012345678> in <#123456789012345678>", 0)).toBe(
      "hi @someone look :pog: in #channel",
    );
  });

  it("notes attachments and skips empty messages", () => {
    expect(discordToGame("", 1)).toBe("[image]");
    expect(discordToGame("look", 2)).toBe("look [2 files]");
    expect(discordToGame("   ", 0)).toBeNull();
  });

  it("caps length at 256", () => {
    expect(discordToGame("a".repeat(500), 0)!.length).toBe(256);
  });
});

describe("Veto Vote events", () => {
  it("announces a new vote with numbered options", () => {
    const line = formatEvent({ type: "vote_start", data: { options: ["Double ore", "No phantoms"] } })!;
    expect(line).toContain("**1.** Double ore");
    expect(line).toContain("**2.** No phantoms");
    expect(line).toContain("/veto");
  });

  it("announces the winner with counts", () => {
    const line = formatEvent({
      type: "vote_end",
      data: { options: ["Double ore", "No phantoms"], tally: [3, 5], winner: "No phantoms", votes: 8 },
    })!;
    expect(line).toContain("This week: **No phantoms** (8 votes)");
    expect(line).toContain("Double ore: 3");
  });

  it("can't be used to ping everyone", () => {
    const line = formatEvent({ type: "vote_start", data: { options: ["@everyone lol", "b"] } })!;
    expect(line).not.toContain("@everyone");
  });

  it("ignores a vote event without options", () => {
    expect(formatEvent({ type: "vote_start", data: {} })).toBeNull();
  });
});

describe("guard and End events", () => {
  it("keeps guard alerts out of public chat", () => {
    expect(formatEvent({ type: "guard", data: { kind: "alt", name: "Bob", detail: "Alice" } })).toBeNull();
  });

  it("formats VPN blocks and alt alerts for staff", () => {
    expect(formatGuard({ type: "guard", data: { kind: "vpn", name: "Bob", detail: "VPN" } })).toBe(
      "🛡️ **Bob** was blocked from joining: VPN.",
    );
    expect(formatGuard({ type: "guard", data: { kind: "banned_alt", name: "Bob", detail: "Alice (banned)" } })).toContain(
      "`/alts Bob`",
    );
    expect(formatGuard({ type: "guard", data: { kind: "alt", name: "a_b", detail: "@everyone" } })).not.toContain("@everyone");
    expect(formatGuard({ type: "guard", data: { kind: "nope", name: "Bob" } })).toBeNull();
  });

  it("announces the End opening in the bridge", () => {
    expect(formatEvent({ type: "end_open", data: { by: "Nulyx" } })).toContain("The End is now open");
  });
});

describe("in-game warnings", () => {
  it("goes to mod-log with the auto action, never public chat", () => {
    const event = { type: "warn", data: { name: "Bob", reason: "caps @everyone", staff: "Nulyx", count: 3, action: "essentials:tempban Bob 1d x" } };
    expect(formatEvent(event)).toBeNull();
    const line = formatWarn(event)!;
    expect(line).toContain("**Nulyx** warned **Bob**");
    expect(line).toContain("(3 recent)");
    expect(line).toContain("`essentials:tempban Bob 1d x`");
    expect(line).not.toContain("@everyone");
  });
});

describe("weekly event reminders", () => {
  const base = { name: "Build battle", description: "Build a *castle*", meet: "Meet at /warp events.", start: 1_799_000_000_000 };
  it("posts the day before with Discord timestamps", () => {
    const line = formatEventReminder({ type: "event", data: { ...base, stage: "day" } })!;
    expect(line).toContain("**Tomorrow: Build battle**");
    expect(line).toContain("<t:1799000000:t>");
    expect(line).toContain("Build a \\*castle\\*");
  });
  it("posts at the start, skips in-game-only stages and never shows in mc-chat", () => {
    expect(formatEventReminder({ type: "event", data: { ...base, stage: "start" } })).toContain("starting now");
    expect(formatEventReminder({ type: "event", data: { ...base, stage: "hour" } })).toBeNull();
    expect(formatEvent({ type: "event", data: { ...base, stage: "start" } })).toBeNull();
  });
});

describe("server-list votes", () => {
  it("shows a vote in mc-chat with a clean site name", () => {
    expect(formatEvent({ type: "server_vote", data: { name: "Steve", service: "minecraft-mp.com", month: 3 } }))
      .toBe("🗳 **Steve** voted for Veto on minecraft-mp.com (3 this month). Type `/vote` in game for rewards!");
    expect(formatEvent({ type: "server_vote", data: { name: "Steve", service: "<@&123>", month: 1 } }))
      .toBe("🗳 **Steve** voted for Veto on 123. Type `/vote` in game for rewards!");
  });

  it("announces last month's top 3 without pings", () => {
    const line = formatVoteMonth({
      type: "vote_month",
      data: { month: "2027-01", top: [{ name: "Alex", votes: 31 }, { name: "Bee_", votes: 1 }] },
    });
    expect(line).toContain("Top voters of January 2027");
    expect(line).toContain("🥇 **Alex**: 31 votes");
    expect(line).toContain("🥈 **Bee\\_**: 1 vote\n");
    expect(formatVoteMonth({ type: "vote_month", data: { month: "nope", top: [] } })).toBeNull();
    expect(formatVoteMonth({ type: "vote_month", data: { month: "2027-01", top: [] } })).toBeNull();
  });
});

describe("invite rewards", () => {
  it("thanks the inviter in mc-chat", () => {
    expect(formatEvent({ type: "invite_reward", data: { name: "Bee", inviter: "Alex_1" } }))
      .toBe("🤝 **Alex\\_1** brought **Bee** to Veto! Invite a friend: they type `/invitedby <your name>` in game.");
    expect(formatEvent({ type: "invite_reward", data: { name: "Bee" } })).toBeNull();
  });
});
