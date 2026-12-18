/**
 * Wire format between the relay and the host (the bridge on the PC). The relay never looks inside `data`:
 * it is an opaque, already-encrypted string produced by the phone or the bridge.
 *
 *   relay -> host   o:<client>              a phone connected
 *                   c:<client>              a phone disconnected
 *                   m:<client>:<data>       a frame from that phone
 *   host  -> relay  m:<client>:<data>       a frame for that phone
 *                   c:<client>              drop that phone
 */

export const MAX_FRAME_CHARS = 1_048_576;

const ROOM_ID = /^[A-Za-z0-9_-]{22,64}$/;
const CLIENT_ID = /^[A-Za-z0-9]{1,16}$/;

export type ToHost = { kind: "open"; client: string } | { kind: "close"; client: string } | { kind: "message"; client: string; data: string };
export type FromHost = { kind: "close"; client: string } | { kind: "message"; client: string; data: string };

/** A room id is the only thing a phone needs to knock, so it must be long and random (128 bits or more). */
export function isValidRoomId(value: string): boolean {
  return ROOM_ID.test(value);
}

export function encodeToHost(frame: ToHost): string {
  switch (frame.kind) {
    case "open":
      return `o:${frame.client}`;
    case "close":
      return `c:${frame.client}`;
    case "message":
      return `m:${frame.client}:${frame.data}`;
  }
}

export function parseFromHost(text: string): FromHost | null {
  if (text.length > MAX_FRAME_CHARS + 64) return null;
  if (text.startsWith("c:")) {
    const client = text.slice(2);
    return CLIENT_ID.test(client) ? { kind: "close", client } : null;
  }
  if (text.startsWith("m:")) {
    const rest = text.slice(2);
    const split = rest.indexOf(":");
    if (split < 0) return null;
    const client = rest.slice(0, split);
    const data = rest.slice(split + 1);
    if (!CLIENT_ID.test(client) || data.length === 0 || data.length > MAX_FRAME_CHARS) return null;
    return { kind: "message", client, data };
  }
  return null;
}

const encoder = new TextEncoder();

function toHex(bytes: ArrayBuffer): string {
  return [...new Uint8Array(bytes)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

/** The relay stores only this hash of the host secret, never the secret itself. */
export async function hashSecret(secret: string): Promise<string> {
  return toHex(await crypto.subtle.digest("SHA-256", encoder.encode(secret)));
}

/** Constant-time comparison of the hash of `candidate` with a stored hash. */
export async function secretMatches(candidate: string, storedHash: string): Promise<boolean> {
  if (candidate.length === 0) return false;
  const a = encoder.encode(await hashSecret(candidate));
  const b = encoder.encode(storedHash);
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a[i] ^ b[i];
  return diff === 0;
}
