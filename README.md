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
| `android/` | Android app (Kotlin + Jetpack Compose, Material 3, Navigation 3); module `app`, package `dev.picode.mobile` |
| `PLAN.md` | Research, architecture, phases, risks |

## Requirements

- Node >= 22.18 (runs `.ts` files directly; developed on Node 26)
- `pi` on PATH (developed against pi 1.10.0)

## Android app

Requires Android Studio (its bundled JDK) and an SDK with platform 37. From `android/`:

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew assembleDebug testDebugUnitTest
```

`android/local.properties` (`sdk.dir=...`) is machine-specific and git-ignored; Android Studio creates it, or write it by hand.

Design follows the PiCode editor: the "PiCode Dark" palette (`ui/theme/Color.kt`), the editor's animated mark (`ui/components/PiMark.kt`: float, blink, antenna glow, wave) and the same mark as launcher icon.

## Develop (bridge)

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

The bridge is always WSS + authenticated. On the local network the phone pins the certificate fingerprint from the QR (`picode://pair?host=&port=&code=&fp=`); there is no unauthenticated mode. Away from home the QR can carry an OpenTunnel hostname (`picode://pair?tunnel=<hostname>&code=`): the phone connects to `wss://<hostname>/` on 443 with normal system TLS (the tunnel client terminates TLS on the PC with a public certificate), so there is no certificate pinning or app-layer encryption in that mode.
