# PiCode Mobile

Android client + Node bridge for the Pi coding agent. Read `PLAN.md` first: it holds the architecture, phases and decisions.

## Commands (run in `bridge/`)

- `npm test` — node:test unit tests
- `npm run typecheck` — `tsc --noEmit`
- `npm run spike` — live round trip against `pi --mode rpc` (costs a few tokens)

## Android (in `android/`)

- Build: `$env:JAVA_HOME="C:\Program Files\Android\Android Studio\jbr"; .\gradlew assembleDebug testDebugUnitTest`. The Gradle wrapper pins Gradle 9.1.0; do not bump AGP/Kotlin/Compose versions individually, they come from Android Studio's own project template and are mutually compatible.
- Design must match the PiCode editor: colours live only in `ui/theme/Color.kt` (from `picode-dark.json`), the mark is `ui/components/PiMark.kt` (geometry from the editor's `onboarding.js` `ROBOT_SVG`, motion from `onboarding.css`). Do not introduce Material default purple/dynamic colour.
- Emulator: AVD `Medium_Phone_API_37.0`; `adb exec-out screencap -p` for screenshots. Stop an emulator you started (`adb emu kill`).

## Conventions

- Code, comments, docs, commit messages: English. Conventional Commits. No AI attribution lines.
- TypeScript runs directly on Node (type stripping): no enums, no namespaces, no parameter properties; import with the `.ts` extension.
- Pi RPC framing is strict JSONL split on LF only. Never use `node:readline` for it (it splits on U+2028/U+2029). Use `src/jsonl.ts`.
- stdout of `pi --mode rpc` is protocol only; stderr is diagnostics and must never be parsed.
- The bridge is always WSS + authenticated; never add an unauthenticated or plain-WS mode. Never bind 0.0.0.0 by default; never offer a "bypass permissions" mode to the phone.
- Away from home uses OpenTunnel: the pairing link is `picode://pair?tunnel=<hostname>&code=<code>` and the phone connects to `wss://<hostname>/` on 443 with normal system TLS (public certificate, no pinning, no app-layer encryption). Frames stay the same plain JSON protocol as direct mode.
- Secrets (device tokens, pairing codes) are never logged and never stored in clear; compare them in constant time.
- Pi RPC changes between releases: verify against `pi --help` / docs.pi.dev before relying on a command.
- Tests-first for behavior changes; the bridge is tested against recorded event streams, not a live model.

## Phase tracking

Update the "Phase 0 spike results"-style notes in `PLAN.md` when a phase finishes, with what was verified.
