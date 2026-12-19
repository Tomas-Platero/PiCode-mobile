import { createCipheriv, createDecipheriv, hkdfSync } from "node:crypto";

/**
 * End-to-end encryption for frames that travel through the relay (see docs/RELAY-E2E.md).
 * The relay only forwards text; it never holds a key. Everything here is pure so the phone side
 * can be checked against the same vectors (docs/relay-test-vectors.json).
 */

export const RELAY_KEY_BYTES = 32;
export const HANDSHAKE_BYTES = 16;
const TAG_BYTES = 16;
const INFO = Buffer.from("picode-relay-v1", "utf8");

export interface RelayKeys {
  phoneToHost: Buffer;
  hostToPhone: Buffer;
}

/** Fresh keys for one relay connection: both sides contribute a random half, so frames never replay across connections. */
export function deriveRelayKeys(key: Uint8Array, phoneNonce: Uint8Array, hostNonce: Uint8Array): RelayKeys {
  if (key.length !== RELAY_KEY_BYTES) throw new Error("relay key must be 32 bytes");
  if (phoneNonce.length !== HANDSHAKE_BYTES || hostNonce.length !== HANDSHAKE_BYTES) throw new Error("handshake nonces must be 16 bytes");
  const salt = Buffer.concat([phoneNonce, hostNonce]);
  const okm = Buffer.from(hkdfSync("sha256", key, salt, INFO, 64));
  return { phoneToHost: okm.subarray(0, 32), hostToPhone: okm.subarray(32, 64) };
}

/** 12-byte GCM nonce: four zero bytes, then the frame counter as a big-endian 64-bit integer. */
function nonceFor(counter: bigint): Buffer {
  const nonce = Buffer.alloc(12);
  nonce.writeBigUInt64BE(counter, 4);
  return nonce;
}

function checkKey(key: Uint8Array): void {
  if (key.length !== 32) throw new Error("direction key must be 32 bytes");
}

/** Seals the frames one side sends. The counter is the nonce, so a key is never reused with the same nonce. */
export class RelaySealer {
  private counter = 0n;
  private readonly key: Buffer;
  private readonly aad: Buffer;

  constructor(key: Uint8Array, roomId: string) {
    checkKey(key);
    this.key = Buffer.from(key);
    this.aad = Buffer.from(roomId, "utf8");
  }

  seal(plain: string | Uint8Array): string {
    const cipher = createCipheriv("aes-256-gcm", this.key, nonceFor(this.counter));
    cipher.setAAD(this.aad);
    const body = Buffer.concat([cipher.update(typeof plain === "string" ? Buffer.from(plain, "utf8") : plain), cipher.final()]);
    this.counter += 1n;
    return Buffer.concat([body, cipher.getAuthTag()]).toString("base64url");
  }
}

/**
 * Opens the frames the other side sends, strictly in order: the expected counter is the nonce, so a
 * replayed, dropped-then-resent or reordered frame fails authentication. A failed open changes nothing.
 */
export class RelayOpener {
  private counter = 0n;
  private readonly key: Buffer;
  private readonly aad: Buffer;

  constructor(key: Uint8Array, roomId: string) {
    checkKey(key);
    this.key = Buffer.from(key);
    this.aad = Buffer.from(roomId, "utf8");
  }

  open(frame: string): Buffer {
    if (!/^[A-Za-z0-9_-]*$/.test(frame)) throw new Error("frame is not base64url");
    const bytes = Buffer.from(frame, "base64url");
    if (bytes.length < TAG_BYTES) throw new Error("frame too short");
    const decipher = createDecipheriv("aes-256-gcm", this.key, nonceFor(this.counter));
    decipher.setAAD(this.aad);
    decipher.setAuthTag(bytes.subarray(bytes.length - TAG_BYTES));
    const plain = Buffer.concat([decipher.update(bytes.subarray(0, bytes.length - TAG_BYTES)), decipher.final()]);
    this.counter += 1n; // only after the tag checked out
    return plain;
  }
}

/** The master key as it travels in the pairing QR: 43 unpadded base64url characters. */
export function encodeRelayKey(key: Uint8Array): string {
  return Buffer.from(key).toString("base64url");
}

export function decodeRelayKey(text: string): Buffer | null {
  if (!/^[A-Za-z0-9_-]{43}$/.test(text)) return null;
  const key = Buffer.from(text, "base64url");
  return key.length === RELAY_KEY_BYTES ? key : null;
}
