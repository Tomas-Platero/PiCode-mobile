import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import {
  RELAY_KEY_BYTES,
  HANDSHAKE_BYTES,
  deriveRelayKeys,
  RelaySealer,
  RelayOpener,
  encodeRelayKey,
  decodeRelayKey,
} from "./relay-crypto.ts";

const ROOM = "room-abcdefghijklmnopqrstuv";
const key = Buffer.alloc(RELAY_KEY_BYTES, 7);
const cn = Buffer.alloc(HANDSHAKE_BYTES, 1); // the phone's random half of the handshake
const hn = Buffer.alloc(HANDSHAKE_BYTES, 2); // the PC's random half

function pair() {
  const k = deriveRelayKeys(key, cn, hn);
  return {
    phone: { seal: new RelaySealer(k.phoneToHost, ROOM), open: new RelayOpener(k.hostToPhone, ROOM) },
    host: { seal: new RelaySealer(k.hostToPhone, ROOM), open: new RelayOpener(k.phoneToHost, ROOM) },
  };
}

test("a frame sealed by one side opens on the other, both ways, in order", () => {
  const { phone, host } = pair();
  for (const text of ['{"type":"hello"}', '{"type":"prompt","text":"héllo \u2028 ✓"}', ""]) {
    assert.equal(host.open.open(phone.seal.seal(text)).toString("utf8"), text);
    assert.equal(phone.open.open(host.seal.seal(text)).toString("utf8"), text);
  }
});

test("a frame is text the relay can carry, and never contains the plaintext", () => {
  const { phone } = pair();
  const frame = phone.seal.seal('{"secret":"pairing-code-123456"}');
  assert.match(frame, /^[A-Za-z0-9_-]+$/);
  assert.ok(!Buffer.from(frame, "base64url").toString("latin1").includes("pairing-code"));
});

test("a changed frame is refused", () => {
  const { phone, host } = pair();
  const frame = phone.seal.seal("hello");
  const bytes = Buffer.from(frame, "base64url");
  bytes[0] ^= 1;
  assert.throws(() => host.open.open(bytes.toString("base64url")));
});

test("a replayed frame is refused", () => {
  const { phone, host } = pair();
  const frame = phone.seal.seal("pay");
  host.open.open(frame);
  assert.throws(() => host.open.open(frame));
});

test("frames out of order are refused", () => {
  const { phone, host } = pair();
  const first = phone.seal.seal("one");
  const second = phone.seal.seal("two");
  assert.throws(() => host.open.open(second));
  // a failed open must not move the counter: the right order still works afterwards
  assert.equal(host.open.open(first).toString(), "one");
  assert.equal(host.open.open(second).toString(), "two");
});

test("a frame meant for the PC does not open on the phone", () => {
  const { phone, host } = pair();
  assert.throws(() => phone.open.open(phone.seal.seal("loop")));
  assert.throws(() => host.open.open(host.seal.seal("loop")));
});

test("another key, another room or another handshake cannot open the frame", () => {
  const { phone } = pair();
  const frame = phone.seal.seal("hello");
  const other = deriveRelayKeys(Buffer.alloc(RELAY_KEY_BYTES, 8), cn, hn);
  assert.throws(() => new RelayOpener(other.phoneToHost, ROOM).open(frame));
  const k = deriveRelayKeys(key, cn, hn);
  assert.throws(() => new RelayOpener(k.phoneToHost, "another-room-abcdefghijklmno").open(frame));
  const next = deriveRelayKeys(key, cn, Buffer.alloc(HANDSHAKE_BYTES, 3));
  assert.throws(() => new RelayOpener(next.phoneToHost, ROOM).open(frame));
});

test("the two directions use different keys", () => {
  const k = deriveRelayKeys(key, cn, hn);
  assert.notDeepEqual(k.phoneToHost, k.hostToPhone);
});

test("bad inputs are refused up front", () => {
  assert.throws(() => deriveRelayKeys(Buffer.alloc(16), cn, hn));
  assert.throws(() => deriveRelayKeys(key, Buffer.alloc(3), hn));
  assert.throws(() => new RelaySealer(Buffer.alloc(5), ROOM));
  const { host } = pair();
  assert.throws(() => host.open.open("!!not base64!!"));
  assert.throws(() => host.open.open("AAAA")); // shorter than a tag
});

test("the key travels in the QR as unpadded base64url", () => {
  const text = encodeRelayKey(key);
  assert.equal(text.length, 43);
  assert.deepEqual(decodeRelayKey(text), key);
  assert.equal(decodeRelayKey("short"), null);
  assert.equal(decodeRelayKey(text + "="), null);
});

test("matches the shared test vectors the Android app is checked against", () => {
  const vectors = JSON.parse(readFileSync(new URL("../../docs/relay-test-vectors.json", import.meta.url), "utf8"));
  const k = deriveRelayKeys(Buffer.from(vectors.key, "base64url"), Buffer.from(vectors.phoneNonce, "base64url"), Buffer.from(vectors.hostNonce, "base64url"));
  assert.equal(k.phoneToHost.toString("base64url"), vectors.phoneToHostKey);
  assert.equal(k.hostToPhone.toString("base64url"), vectors.hostToPhoneKey);
  const phone = new RelaySealer(k.phoneToHost, vectors.room);
  const host = new RelaySealer(k.hostToPhone, vectors.room);
  assert.deepEqual(vectors.phoneToHost.map((m: { plain: string }) => phone.seal(m.plain)), vectors.phoneToHost.map((m: { frame: string }) => m.frame));
  assert.deepEqual(vectors.hostToPhone.map((m: { plain: string }) => host.seal(m.plain)), vectors.hostToPhone.map((m: { frame: string }) => m.frame));
});
