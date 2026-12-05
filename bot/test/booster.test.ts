import { describe, expect, it } from "vitest";
import { boosterChange } from "../src/features/ranksync.js";

describe("boosterChange", () => {
  const d = new Date("2026-12-05T12:00:00Z");
  it("adds the booster rank when someone starts boosting", () => {
    expect(boosterChange(null, d)).toEqual({ group: "booster", add: true });
  });
  it("removes it when the boost ends", () => {
    expect(boosterChange(d, null)).toEqual({ group: "booster", add: false });
  });
  it("does nothing when nothing changed", () => {
    expect(boosterChange(d, d)).toBeNull();
    expect(boosterChange(null, undefined)).toBeNull();
  });
});
