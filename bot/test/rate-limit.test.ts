import { describe, expect, it } from "vitest";
import { RateLimiter } from "../src/rate-limit.js";

describe("RateLimiter", () => {
  it("allows up to the limit, then blocks until the window passes", () => {
    let now = 0;
    const limiter = new RateLimiter(3, 1000, () => now);
    expect([limiter.tryHit("a"), limiter.tryHit("a"), limiter.tryHit("a")]).toEqual([true, true, true]);
    expect(limiter.tryHit("a")).toBe(false);
    expect(limiter.retryAfter("a")).toBe(1000);
    now = 999;
    expect(limiter.tryHit("a")).toBe(false);
    now = 1000;
    expect(limiter.tryHit("a")).toBe(true);
  });

  it("keeps users separate", () => {
    const limiter = new RateLimiter(1, 1000, () => 0);
    expect(limiter.tryHit("a")).toBe(true);
    expect(limiter.tryHit("b")).toBe(true);
    expect(limiter.tryHit("a")).toBe(false);
  });

  it("blocked tries don't extend the wait", () => {
    let now = 0;
    const limiter = new RateLimiter(1, 1000, () => now);
    limiter.tryHit("a");
    now = 500;
    limiter.tryHit("a");
    now = 1000;
    expect(limiter.tryHit("a")).toBe(true);
  });
});
