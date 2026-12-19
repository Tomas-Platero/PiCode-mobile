import { test } from "node:test";
import assert from "node:assert/strict";
import { BURST, FIRST_FRAME_MS, RATE_PER_SEC, firstFrameOverdue, newBucket, take } from "./limits.ts";

test("a fresh connection may send a burst of 100 frames at once, and the 101st is refused", () => {
  let bucket = newBucket(1_000);
  for (let i = 0; i < BURST; i++) {
    const next = take(bucket, 1_000);
    assert.ok(next, `frame ${i + 1} should pass`);
    bucket = next;
  }
  assert.equal(take(bucket, 1_000), null);
});

test("the bucket refills at 50 frames a second", () => {
  let bucket = newBucket(0);
  for (let i = 0; i < BURST; i++) bucket = take(bucket, 0)!;
  assert.equal(take(bucket, 0), null);
  // after one second exactly 50 more frames fit
  let passed = 0;
  let b: ReturnType<typeof take> = bucket;
  while (b !== null && passed < 200) {
    b = take(b, 1_000);
    if (b !== null) passed++;
  }
  assert.equal(passed, RATE_PER_SEC);
});

test("idle time never lets the bucket grow past the burst", () => {
  let bucket = newBucket(0);
  bucket = take(bucket, 0)!;
  let passed = 0;
  let b: ReturnType<typeof take> = bucket;
  while (b !== null && passed < 300) {
    b = take(b, 3_600_000);
    if (b !== null) passed++;
  }
  assert.equal(passed, BURST);
});

test("a clock that steps backwards neither refills nor throws", () => {
  let bucket = newBucket(10_000);
  for (let i = 0; i < BURST; i++) bucket = take(bucket, 10_000)!;
  assert.equal(take(bucket, 5_000), null);
});

test("a phone that has not sent anything 10 seconds after connecting is overdue", () => {
  assert.equal(firstFrameOverdue(0, false, FIRST_FRAME_MS - 1), false);
  assert.equal(firstFrameOverdue(0, false, FIRST_FRAME_MS), true);
  assert.equal(firstFrameOverdue(0, true, 60_000), false);
});
