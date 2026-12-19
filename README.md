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

Design follows the PiCode editor: the "PiCode Dark" and "PiCode Light" palettes (`ui/theme/Color.kt`, with a System option that follows the phone's dark mode), the editor's animated mark (`ui/components/PiMark.kt`: float, blink, antenna glow, wave) and the same mark as launcher icon.

### Settings

Settings is a menu of navigable categories, each with its own page: Connection, Appearance (Dark / Light / System theme plus the playful animations switch), Voice (turn dictation on or off; off hides the microphone), New sessions (read-only defaults coming from PiCode's Remote Mobile panel), Sessions (Cards or List layout, both with pull-to-refresh), Notifications (session finished / approval alerts, with the Android 13+ permission flow), Language, Privacy, and About (version, privacy policy, GitHub issues support link and the anonymous telemetry opt-in).

PiCode's **Remote Mobile** panel owns shared settings the phone reflects: the default model, reasoning effort and plan mode for new phone sessions, and voice dictation (master switch, fixed language or the phone's language, live interim transcription and the read-only transcription backend status). The bridge sends them on pair/auth and pushes changes live without restarting.

Telemetry is off by default. When enabled it queues only anonymous events (`app_opened`, `session_opened`, `prompt_sent`, `voice_used`, `model_changed`, `theme_changed`, `session_style_changed`, `settings_changed`) with the app version, locale, Android SDK and a random installation id; it never sends chats, prompts, paths or secrets. Batches go to `https://www.getpicode.app/api/mobile/telemetry` (to be implemented in `picode-web`), and stay queued up to 200 events when the endpoint is unavailable. Turning it off clears the queue.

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

### Voice transcription (on the PC)

The phone records a clip (16 kHz mono WAV, up to 60 s) and sends a `transcribe` frame; the model runs on the PC and its text (with model punctuation, any language) returns as `transcript`. Pick a backend with environment variables before starting the bridge:

| Backend | Variables |
|---|---|
| Local whisper.cpp (no API key) | `PICODE_WHISPER_MODEL=<ggml model>`, optional `PICODE_WHISPER_FAST_MODEL` for live interim sketches, `PICODE_WHISPER_BIN` (default `whisper-cli` on PATH), `PICODE_WHISPER_THREADS`, `PICODE_FFMPEG` for non-WAV input |
| OpenAI | `OPENAI_API_KEY=<key>`, optional `PICODE_TRANSCRIBE_MODEL` (default `gpt-4o-mini-transcribe`) |
| Deepgram | `DEEPGRAM_API_KEY=<key>`, optional `PICODE_TRANSCRIBE_MODEL` (default `nova-3`) |

Auto-detection uses OpenAI when `OPENAI_API_KEY` is set, then Deepgram, otherwise local whisper; `PICODE_TRANSCRIBE_PROVIDER=whisper|openai|deepgram` forces one. Language is auto-detected by the model.
