import { test } from "node:test";
import assert from "node:assert/strict";
import {
  MAX_FRAME_CHARS,
  encodeToHost,
  isValidRoomId,
  parseFromHost,
  secretMatches,
  hashSecret,
} from "./envelope.ts";

test("room ids must be long unguessable url-safe tokens", () => {
  assert.equal(isValidRoomId("A".repeat(22)), true);
  assert.equal(isValidRoomId("abc-_DEF123456789012345678"), true);
  assert.equal(isValidRoomId("short"), false);
  assert.equal(isValidRoomId("has space " + "a".repeat(20)), false);
  assert.equal(isValidRoomId("a/b" + "a".repeat(20)), false);
  assert.equal(isValidRoomId("a".repeat(100)), false);
});

test("frames for the host carry the client id and keep the payload untouched", () => {
  assert.equal(encodeToHost({ kind: "open", client: "c1" }), "o:c1");
  assert.equal(encodeToHost({ kind: "close", client: "c1" }), "c:c1");
  assert.equal(encodeToHost({ kind: "message", client: "c1", data: "AbC=:x:y" }), "m:c1:AbC=:x:y");
});

test("host frames are parsed into a target client and payload", () => {
  assert.deepEqual(parseFromHost("m:c7:cGF5bG9hZA=="), { kind: "message", client: "c7", data: "cGF5bG9hZA==" });
  assert.deepEqual(parseFromHost("m:c7:a:b:c"), { kind: "message", client: "c7", data: "a:b:c" });
  assert.deepEqual(parseFromHost("c:c7"), { kind: "close", client: "c7" });
});

test("malformed or oversized host frames are rejected", () => {
  assert.equal(parseFromHost(""), null);
  assert.equal(parseFromHost("x:c1:data"), null);
  assert.equal(parseFromHost("m::data"), null);
  assert.equal(parseFromHost("m:c1"), null);
  assert.equal(parseFromHost("m:bad id:data"), null);
  assert.equal(parseFromHost("m:c1:" + "a".repeat(MAX_FRAME_CHARS + 1)), null);
});

test("the host secret is stored only as a hash and compared in constant time", async () => {
  const stored = await hashSecret("s3cret-value");
  assert.notEqual(stored, "s3cret-value");
  assert.equal(await secretMatches("s3cret-value", stored), true);
  assert.equal(await secretMatches("s3cret-valuE", stored), false);
  assert.equal(await secretMatches("", stored), false);
});
