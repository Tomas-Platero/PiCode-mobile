# PiCode Mobile

Android app to drive the [Pi](https://docs.pi.dev) coding agent running on your PC, modeled after Claude Code Remote Control.

```
Android app (Kotlin/Compose) <--WSS--> bridge (Node/TS, on the PC) <--JSONL stdio--> pi --mode rpc
```

Status: **phase 1 done** (bridge MVP over WebSocket, loopback only, no auth yet). See [PLAN.md](PLAN.md) for the roadmap, architecture and security model.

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
node src/main.ts --root D:\some\project   # start the bridge on ws://127.0.0.1:8787
```
