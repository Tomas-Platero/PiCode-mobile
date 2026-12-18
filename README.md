# PiCode Mobile

Android app to drive the [Pi](https://docs.pi.dev) coding agent running on your PC, modeled after Claude Code Remote Control.

```
Android app (Kotlin/Compose) <--WSS--> bridge (Node/TS, on the PC) <--JSONL stdio--> pi --mode rpc
```

Status: **phase 2 done** (bridge over WSS with QR pairing and per-device tokens). Next: the Android app (needs Android Studio). See [PLAN.md](PLAN.md) for the roadmap, architecture and security model.

## Layout

| Path | Purpose |
|---|---|
| `bridge/` | Node/TypeScript bridge that wraps `pi --mode rpc` |
| `app/` | Android app (Kotlin + Jetpack Compose) — not created yet |
| `PLAN.md` | Research, architecture, phases, risks |

## Requirements

- Node >= 22.18 (runs `.ts` files directly; developed on Node 26)
- `pi` on PATH (developed against pi 1.10.0)

## Develop

```powershell
cd bridge
npm install
npm test            # unit tests
npm run typecheck   # tsc --noEmit
npm run spike       # talks to a real `pi --mode rpc` (sends one cheap prompt)
node src/main.ts --root D:\some\project --host <tailscale-or-lan-ip> --pair   # serve over WSS and print a pairing QR
node src/main.ts devices list             # paired phones
node src/main.ts devices revoke <id>      # cut a phone off
```

The bridge is always WSS + authenticated. The phone pins the certificate fingerprint from the QR; there is no unauthenticated mode.
