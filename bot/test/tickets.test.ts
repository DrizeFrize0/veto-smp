import { describe, expect, it } from "vitest";
import { parseTicketTopic, ticketChannelName, ticketTopic } from "../src/tickets.js";

describe("tickets", () => {
  it("round-trips the owner through the channel topic", () => {
    for (const kind of ["help", "report", "bug", "appeal"] as const) {
      expect(parseTicketTopic(ticketTopic(kind, "123456789012345678"))).toEqual({ kind, userId: "123456789012345678" });
    }
  });

  it("rejects channels that aren't tickets", () => {
    expect(parseTicketTopic("general chat")).toBeNull();
    expect(parseTicketTopic("ticket:hack:123456789012345678")).toBeNull();
    expect(parseTicketTopic(null)).toBeNull();
  });

  it("numbers channels", () => {
    expect(ticketChannelName("help", 7)).toBe("help-0007");
    expect(ticketChannelName("report", 12345)).toBe("report-12345");
  });
});
