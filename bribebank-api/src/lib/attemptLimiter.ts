/**
 * Counts attempts per key in a fixed time window, in memory (the API runs as one process; a
 * restart clears the counts).
 *
 * An attempt is counted when it starts, not when it fails. Otherwise many guesses sent at once
 * would all get through before the first failure was recorded.
 */
export class AttemptLimiter {
  private readonly attempts = new Map<string, { count: number; windowStart: number }>();
  private lastSweep = Date.now();

  constructor(
    private readonly maxAttempts: number,
    private readonly windowMs: number
  ) {}

  /** Counts an attempt. Returns 0 if it may go ahead, or the seconds to wait if it may not. */
  take(key: string): number {
    const now = Date.now();
    this.sweep(now);

    const current = this.attempts.get(key);
    if (!current || now - current.windowStart >= this.windowMs) {
      this.attempts.set(key, { count: 1, windowStart: now });
      return 0;
    }
    if (current.count >= this.maxAttempts) {
      return Math.ceil((current.windowStart + this.windowMs - now) / 1000);
    }
    current.count += 1;
    return 0;
  }

  /** Takes back one attempt that shouldn't count (it succeeded, or the server failed). */
  giveBack(key: string): void {
    const current = this.attempts.get(key);
    if (!current) return;
    current.count -= 1;
    if (current.count <= 0) this.attempts.delete(key);
  }

  /** Forgets every attempt for the key. */
  clear(key: string): void {
    this.attempts.delete(key);
  }

  /** Drops finished windows, at most once per window, so the map can't grow forever. */
  private sweep(now: number): void {
    if (now - this.lastSweep < this.windowMs) return;
    this.lastSweep = now;
    for (const [key, { windowStart }] of this.attempts) {
      if (now - windowStart >= this.windowMs) this.attempts.delete(key);
    }
  }
}
