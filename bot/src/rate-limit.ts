/**
 * Sliding-window limiter: at most `limit` hits per `windowMs` for each key.
 * Used to stop people guessing /link codes (6 digits = 1 in a million per try).
 */
export class RateLimiter {
  private readonly hits = new Map<string, number[]>();

  constructor(
    private readonly limit: number,
    private readonly windowMs: number,
    private readonly now: () => number = Date.now,
  ) {}

  /** Records a try. Returns false if the key is over the limit (the try is not counted). */
  tryHit(key: string): boolean {
    const now = this.now();
    const recent = (this.hits.get(key) ?? []).filter((t) => now - t < this.windowMs);
    if (recent.length >= this.limit) {
      this.hits.set(key, recent);
      return false;
    }
    recent.push(now);
    this.hits.set(key, recent);
    return true;
  }

  /** Milliseconds until the key can try again (0 if it can now). */
  retryAfter(key: string): number {
    const now = this.now();
    const recent = (this.hits.get(key) ?? []).filter((t) => now - t < this.windowMs);
    if (recent.length < this.limit) return 0;
    return this.windowMs - (now - recent[0]!);
  }

  /** Drops keys with no recent hits so the map doesn't grow forever. */
  sweep(): void {
    const now = this.now();
    for (const [key, times] of this.hits) {
      if (times.every((t) => now - t >= this.windowMs)) this.hits.delete(key);
    }
  }
}
