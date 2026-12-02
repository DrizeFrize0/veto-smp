import { describe, expect, it } from "vitest";
import { parseTicketTopic, ticketChannelName, ticketTopic } from "../src/tickets.js";

describe("tickets", () => {
  it("round-trips the owner through the channel topic", () => {
    const topic = ticketTopic("appeal", "123456789012345678");
    expect(parseTicketTopic(topic)).toEqual({ kind: "appeal", userId: "123456789012345678" });
  });

  it("rejects channels that aren't tickets", () => {
    expect(parseTicketTopic("general chat")).toBeNull();
    expect(parseTicketTopic(null)).toBeNull();
  });

  it("makes safe channel names", () => {
    expect(ticketChannelName("help", "Cool.Guy__99")).toBe("help-cool-guy-99");
    expect(ticketChannelName("appeal", "___")).toBe("appeal-user");
  });
});
