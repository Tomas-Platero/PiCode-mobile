# Relay with end-to-end encryption

The phone reaches the PC through the Cloudflare relay (`relay/`) when they are not on the same network.
The relay is a **blind forwarder**: it moves opaque text frames between a phone and the PC's bridge.
It never holds a key, so it cannot read, change, replay or forge a frame. It does see metadata
(that a room exists, frame sizes, timing) and it can drop, delay or close connections.

Reference implementation: `bridge/src/relay-crypto.ts`. Both sides must reproduce
`docs/relay-test-vectors.json` exactly (the bridge test and the Android test do).

## Roles

| Piece | Where | Job |
| --- | --- | --- |
| Relay | `relay/` (Cloudflare Worker + Durable Object) | Forward frames. Wire format in `relay/src/envelope.ts`. |
| PC side ("host") | the editor (PiCode) / `bridge/` | Keep one outbound WSS to `/v1/host/<room>`, run the handshake and the bridge protocol per phone. |
| Phone | `android/` | One WSS to `/v1/phone/<room>`, same handshake, same bridge protocol on top. |

## Secrets and identifiers

- **room**: random id, 22–64 url-safe characters. Public to the relay. Generated on the PC.
- **host secret**: random, used as `Authorization: Bearer <secret>` by the PC to claim the room. The relay stores only its SHA-256. Never leaves the PC.
- **relay key `K`**: 32 random bytes shared by the PC and the paired phones. It travels only in the pairing QR, as 43 unpadded base64url characters, and is stored by the phone in its encrypted credential store. The relay never sees it.
- The existing **one-time pairing code** (2 minutes) and the **device token** keep their meaning; they now travel inside encrypted frames.

## Pairing QR

```
picode://pair?relay=<relay host>&room=<room>&key=<K, 43 chars>&code=<6 digits>
```

The direct (LAN) form `picode://pair?host=&port=&code=&fp=` stays valid. A QR carries one form or the other.
`relay` is a bare host name (`picode-relay.<account>.workers.dev`); the phone connects with `wss://`.
Nothing here is shown as text to the person: scanning is the only way in.

## Handshake (once per WebSocket connection)

Frames are WebSocket **text** frames. Each side contributes 16 random bytes so keys are fresh per connection and frames can never be replayed into another connection.

1. Phone connects to `wss://<relay>/v1/phone/<room>`. The relay tells the PC `o:<client>`.
2. Phone → PC: `H1.<base64url(phoneNonce)>` (16 bytes).
3. PC → phone: `H2.<base64url(hostNonce)>` (16 bytes).
4. Both compute `okm = HKDF-SHA256(ikm = K, salt = phoneNonce || hostNonce, info = "picode-relay-v1", length = 64)`.
   - `phoneToHost = okm[0..32]`
   - `hostToPhone = okm[32..64]`
5. Every later frame is `E.<sealed>`.

Until the handshake is done the PC drops anything that is not `H1.`; the phone drops anything that is not `H2.`.
A second `H1.` on a connection closes it. A frame that fails to open closes the connection (the PC sends `c:<client>`); the phone just reconnects.

## Sealed frames

AES-256-GCM, one key per direction, 16-byte tag.

- **nonce** (12 bytes): `00 00 00 00` followed by the frame counter as a big-endian unsigned 64-bit integer. The counter starts at 0 and counts the frames sealed **by that side in that direction**. It is not sent: the receiver counts the frames it has opened and uses its own count. A replayed, dropped-then-resent or reordered frame therefore fails authentication. A failed open must not advance the counter.
- **AAD**: the room id as UTF-8 bytes (binds a frame to its room).
- **frame text**: `E.` + base64url(ciphertext || tag), no padding.
- **plaintext**: one bridge protocol message (JSON, protocol v1, unchanged), UTF-8. Maximum 512 KiB; the relay limit is 1 MiB of frame text.

## What the PC must do per phone connection

- Keep state per relay `<client>` id: handshake nonces, one `RelaySealer`, one `RelayOpener`.
- Send the existing bridge `hello`, then handle `pair` / `auth` exactly as on a direct connection (same code check, same device tokens, same constant-time comparisons, same allowlists and attach/replay rules). The relay changes the transport, not the trust model.
- On `o:<client>` start a fresh state; on `c:<client>` drop it.
- When the PC sees the room's phone limit (8) or the relay says the room is taken by another secret, report it in the UI; do not retry in a tight loop.
- Never log `K`, the host secret, device tokens, pairing codes or plaintext frames.

## Not in scope here

- Rotating `K` when a phone is revoked: revoking a device invalidates its token; if `K` itself may have leaked, create a new room and a new key (new QR).
- Using LAN first and the relay as fallback from one QR: a later step.

## Status

- Relay (`relay/`): written, unit and integration tested against `wrangler dev`; **not deployed** (needs the owner's Cloudflare login).
- Bridge crypto (`bridge/src/relay-crypto.ts`) and Android crypto (`RelayCrypto.kt`, `RelayLink.kt`): done, both checked against `docs/relay-test-vectors.json`.
- Android: the QR in relay form, the relay `Target` in `BridgeClient`, and the end-to-end key kept in the Keystore-protected store are done and unit tested. Not yet run through a real relay.
- PC side (the editor): pending, owned by the editor session.

## Open points for the PC side

- **Auth rejection over the relay.** On a direct connection the bridge closes with 4401 (not authorised) or 4403 (revoked) and the app stops retrying. Through the relay the phone's socket is closed by the relay, so those codes do not arrive. Until a rule is agreed, a rejected phone keeps retrying; the PC should answer a rejected `auth` with the existing bridge `error` message before sending `c:<client>`.
- The phone gives up on a connection that never answers the handshake only when the socket itself fails; the PC should answer `H1.` immediately.
