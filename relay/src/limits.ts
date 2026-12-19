/** How hard one phone connection may push the relay. Pure, so the rules are unit tested without a socket. */

export const RATE_PER_SEC = 50;
export const BURST = 100;
/** A phone that has not sent a single frame this long after connecting is idle noise: drop it. */
export const FIRST_FRAME_MS = 10_000;

export interface Bucket {
  tokens: number;
  at: number;
}

export function newBucket(now: number): Bucket {
  return { tokens: BURST, at: now };
}

/** Spends one token. Returns the new bucket, or null when the connection is over its rate. */
export function take(bucket: Bucket, now: number): Bucket | null {
  const elapsed = Math.max(0, now - bucket.at); // a clock that steps back neither refills nor throws
  const tokens = Math.min(BURST, bucket.tokens + (elapsed / 1000) * RATE_PER_SEC);
  if (tokens < 1) return null;
  return { tokens: tokens - 1, at: Math.max(now, bucket.at) };
}

export function firstFrameOverdue(openedAt: number, sentSomething: boolean, now: number): boolean {
  return !sentSomething && now - openedAt >= FIRST_FRAME_MS;
}
