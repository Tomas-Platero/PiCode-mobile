# PiCode Mobile — Plan

Android app to drive the Pi coding agent running on your PC, modeled after Claude Code Remote Control + the Claude mobile "Code" tab.

## 1. Research findings

### Local environment (verified)
- `pi` 1.10.0 (`~/.pi/agent/bin/pi`) is the **agent CLI**. It supports `--mode rpc` (headless, JSONL over stdin/stdout), `--session`, `--continue`, `--fork`, `--model`, `--thinking`, `--tools`.
- `picode` (`%LOCALAPPDATA%\Programs\PiCode`) is an **editor** (VS Code fork, 1.149.14, has an `--agents` window). It is a different thing from the `pi` CLI.
- **Assumption:** "PiCode" in the request means the Pi agent. If the target is the editor's agents window, the bridge layer changes (see Open Questions).

### Pi RPC protocol (docs.pi.dev/latest/rpc)
- Launch: `pi --mode rpc [--session-dir ...] [--model ...]`. Strict JSONL, LF-delimited. Do NOT use Node `readline` (splits on U+2028/2029). stdout = protocol only, stderr = diagnostics.
- Commands (stdin, optional `id` echoed in `response`): `prompt` (`streamingBehavior: steer|followUp`), `steer`, `follow_up`, `abort`, `get_state`, `get_messages`, `get_entries`, `get_tree`, `set_model`, `cycle_model`, `get_available_models`, `set_thinking_level`, `new_session`, `switch_session`, `fork`, `clone`, `set_session_name`, `compact`, `bash`/`abort_bash`, `get_commands`, `export_html`.
- Events (stdout): `agent_start/end`, `agent_settled`, `turn_*`, `message_start/update/end` (`text_delta`, `thinking_delta`, `toolcall_*`), `tool_execution_start/update/end`, `queue_update`, `entry_appended`, `session_info_changed`, `compaction_*`, `auto_retry_*`, `bash_execution_update`, `extension_error`.
- **Approvals** are not a core command: they arrive as `extension_ui_request` (`select|confirm|input|editor`, with optional `timeout`) and are answered with `extension_ui_response` (same `id`). Fire-and-forget: `notify`, `setStatus`, `setWidget`, `setTitle`.
- A typed `RpcClient` exists in `@earendil-works/pi-coding-agent` (needs a runnable pi CLI path).

### Claude Remote Control / mobile UX to replicate (code.claude.com/docs/en/remote-control, /mobile)
- Session list with online/offline status; sessions started on the PC, resumable from the phone; phone can start a new session in an allowed folder.
- QR pairing from the terminal; app opens the session.
- Live streaming conversation incl. sub-agent progress; stop a run from the phone.
- Permission prompts and questions that stay open until answered; permission modes (Manual / Accept edits / Plan / Auto; bypass NOT selectable from phone).
- Diff pane for uncommitted changes; model/effort switch; `/compact`, `/clear` equivalents.
- Push notifications for "action required" and "run finished"; suppressed while the user is active at the PC.
- Photo/file attachments forwarded to the agent.
- Auto-reconnect after sleep/network loss; PC must stay awake.
- Security: outbound-only connection, TLS, short-lived scoped credentials, optional device trust.
- Not documented (we design ourselves): token-render UI, tool-call cards, QR handshake, voice.

### Phase 0 spike results (verified, pi 1.10.0, Windows)
- `pi --mode rpc --no-session` + `get_state`, `get_available_models` (90 models), `prompt` -> streamed `text_delta`, then `agent_end` and `agent_settled`. Full round trip ~13 s.
- On startup pi emits many fire-and-forget `extension_ui_request` records (`setStatus`, `setWidget`, `notify`) from installed extensions. The bridge must forward or filter them; they are not errors.
- Spawning `pi` needs `shell: true` on Windows (`pi.cmd`), which triggers Node's DEP0190 warning. Phase 1 should resolve `pi-launcher.js` and spawn `node` directly.
- `pi` prints extension/agent-file parse warnings to stderr; keep stderr separate from the protocol.
- Spike code: `bridge/spike/rpc-spike.ts`; framing: `bridge/src/jsonl.ts` (7 tests passing).

### Phase 1 results (verified)
- `bridge/` now serves protocol v1 over WebSocket (`src/server.ts`): `create_session` (auto-attach), `attach {since}`, `command`, `ui_response`, `close_session`, `list_sessions`.
- Every pi record gets a per-session `seq`; a bounded ring buffer (5000) replays what a reconnecting client missed and flags a `gap` if events were evicted.
- Commands are an allowlist (`ALLOWED_PI_COMMANDS`); `bash`, `switch_session`, `export_html` are rejected. Session folders are checked against an allowlist with symlinks resolved. Client text never reaches argv (session names go through `set_session_name`).
- Binds loopback only; `main.ts` refuses other hosts until phase 2 adds auth.
- Tests: 20 passing (framing, session log/replay/gap/exit, WebSocket approval flow, denial, allowlists, resume). A fake pi (`src/testing/fake-pi.ts`) makes them deterministic.
- Real pi check: create session -> prompt -> streamed `pong` -> `agent_settled` through the bridge (35 events, 10 event types).
- Run: `node src/main.ts --root <folder> [--port 8787]`.
- Not done yet: backpressure on slow clients, the "approvals depend on an installed extension" risk (still unverified), per-session cwd persistence across bridge restarts.

### Phase 2 results (verified)
- Always WSS with a self-signed EC P-256 certificate (10 years) stored in `~/.picode-mobile` (`$PICODE_MOBILE_HOME`). The app trusts only the SHA-256 fingerprint carried in the QR.
- QR payload: `picode://pair?host=&port=&code=&fp=` (`src/pairing-uri.ts`). Pairing code: 10 chars, single use, 2 min, memory only.
- Connection flow: `hello` -> `pair {code, deviceName}` -> `paired {deviceId, token}` (first time) or `auth {deviceId, token}` -> `authed`. Anything else before auth is refused and the socket closed (4401); 10 s auth deadline; 5 failures per address per minute are throttled.
- Device tokens are 256-bit random, stored only as sha256; verified in constant time. `devices list|revoke <id>` CLI; a running bridge closes revoked sockets within ~15 s (4403).
- `--host 0.0.0.0`/`::` refused unless `--allow-all-interfaces`; default bind is loopback. `--pair` prints the QR; typing `pair` + Enter prints another.
- **Deviation from the original plan:** no separate short-lived access token. The device token is presented once per connection over a pinned-TLS channel, and revocation is checked continuously, which gives the same practical protection with less machinery. Revisit for the away-from-home OpenTunnel link (phase 7), which uses normal system TLS instead of pinning.
- Tests: 37 passing. Real run: pinned fingerprint matched the QR, paired, streamed `pong` from real pi, and a reused code was refused.

### Phase 3a results: Android project + PiCode design (verified)
- Project generated from Android Studio's own "Empty Activity (Compose)" template (`android-project-templates.zip` in the Studio install) so versions are compatible: AGP 9.0.1, Kotlin 2.3.20, Compose BOM 2026.03.01, Gradle 9.1.0, Navigation 3. minSdk 26, targetSdk/compileSdk 37. Builds on the Studio JBR (JDK 25) with Kotlin targeting JVM 17 (no JDK download).
- Design taken from the installed editor: palette from `picode-dark.json`; mark geometry from `onboarding.js`; animations from `onboarding.css` (float 4 s, blink 5 s, antenna glow 2.4 s, 1.9 s wave on appear/tap, `rise-in`). Launcher icon is the same mark. Motion is skipped when the system animation scale is 0.
- Verified in the emulator (Android 37): app launches dark from the first frame, mark and wave animation render as in the editor. Light theme (PiCode Light) is not done.
- Template sample code and tests were removed; the app currently shows the landing screen only.

### Phase 3b results: pairing, connection and chat (verified on the emulator)
- Network: OkHttp WSS with a trust manager that accepts only the certificate whose SHA-256 matches the QR fingerprint (no CA, hostname check skipped because the pin is stricter). Device token encrypted with an AES-GCM key in the Android Keystore.
- Flow verified end to end against a real bridge and real `pi` (emulator reaches the loopback bridge through `adb reverse`): paste link -> pair -> token stored -> session list; relaunch the app -> reconnects with the stored token; new session -> prompt -> `read` tool card -> streamed answer.
- Reconnect with backoff (2 s steps up to 15 s) and resume of the open chat from the last applied `seq`; credentials rejected by the bridge (close 4401/4403) clear the pairing instead of retrying. The reconnect path itself was not exercised by killing the bridge.
- Not done yet: QR scanning (link is pasted), approval dialogs are implemented but not exercised against a real `extension_ui_request`, markdown/diff rendering, light theme.

### App sections results: 13 languages, Settings and the robot scenes (verified on emulator and Galaxy)
- Texts live in `values/strings.xml` plus 13 `values-*` folders; `TranslationsTest` checks keys, placeholders and `Messages.known`.
- Settings is the fifth bar destination. Chat defaults (model, reasoning) are not shown: the bridge does not expose them.
- `PiScene` draws one robot scene per section; still when Android removes animations or "Playful animations" is off.
- Checked against a local test PC only (not the real bridge): Japanese and Russian screens, pair again with a used code, the animations switch.

### Away-from-home results: OpenTunnel (unit tested)
- Replaced the Cloudflare Worker relay with OpenTunnel: the PC opens a tunnel and its pairing QR carries `picode://pair?tunnel=<hostname>&code=`.
- The app connects to `wss://<hostname>/` on 443 with OkHttp's default system trust and a 25 s ping; there is no certificate pinning and no app-layer encryption on this path. Direct LAN pairing still pins the fingerprint from the QR.
- Removed the relay Worker, relay crypto/chunking code and test vectors; the tunnel flag is persisted with the paired bridge and maps to `Target.Tunnel`.
- Verified by Android unit tests only: tunnel URI parsing and rejections, payload-to-target mapping and credential toString redaction. A live pairing against a real OpenTunnel hostname has not been run yet.

### New session from PiCode workspaces (bridge + phone)
- PiCode sends only the workspace open right now to the bridge (`mobile/workspaces.json`): one folder is a project, several folders a workspace (the same projects as PiCode's Projects column); its folders join the allowed roots automatically. The settings page shows it marked “In use now”.
- The phone asks `list_workspaces` and shows that workspace/project; tapping it starts a session with `create_session { workspaceId }` (primary folder as cwd, as in PiCode). “Choose a folder…” keeps the folder browser.
- Unit tested on both sides (workspace snapshot validation, protocol, server routing, reducer); the phone screen was checked on the device with the current project.

### Voice transcription results (bridge + phone, verified locally)
- Dictation is server-side like Claude's: the Android app records 16 kHz mono PCM16 with `AudioRecord` into a WAV (`pcmToWav`), sends `transcribe {id,mime,audio}` and fills the draft from `transcript {id,text,language?}`. The system `SpeechRecognizer` is no longer used.
- The model runs on the PC bridge: local whisper.cpp (`PICODE_WHISPER_MODEL`/`PICODE_WHISPER_BIN`), OpenAI `gpt-4o-mini-transcribe`, or Deepgram `nova-3` with `smart_format`; selected by env (`PICODE_TRANSCRIBE_PROVIDER` or the API keys present). The phone never holds an API key.
- Live check with whisper.cpp (`ggml-small-q5_1`) and a Spanish TTS clip: `{"text":"¿Qué tal está el proyecto?","language":"es"}`. Bridge 70 tests and Android 281 tests passing.
- The same handler is ported to PiCode's embedded bridge (`src/vs/code/node/picodeMobile`), configured through `<user data>/mobile/transcription.json` (or env vars); verified live through the running `PiCode.exe --type=picodeMobile` and on the phone: tap mic records, stop sends the WAV, the model returns text and it lands in the composer draft.
- Recording stops by itself: `VoiceActivityGate` waits for speech, then ends the clip after 1.4 s of silence (8 s if nobody speaks, 60 s max) and trims the trailing silence to 300 ms. The phone sends its locale language so whisper skips auto-detection and runs on up to 16 threads; the live bridge answers a Spanish question in ~2 s instead of ~6 s.

### Shared settings with PiCode's Remote Mobile panel
- PiCode config (`picode.mobile.*`) and its Remote Mobile page now include new-session defaults (model, reasoning effort, start in plan mode) and voice controls (allow dictation, language, live transcription) plus a read-only status of the PC transcription backend (Whisper/OpenAI/Deepgram; API keys stay on the PC).
- The bridge carries these as `mobile_settings` (sent after pair/auth and pushed live when PiCode settings change via `shared_settings` to the running child, without restarting it). New phone sessions receive `--model`/`--thinking` and the plan flag before start; resumed sessions keep their own settings.
- The phone shows the defaults in New Session and in Settings > New sessions. Voice honours the PC master switch (hides/disables the mic and shows why), the fixed language and the interim switch; the server also rejects voice when turned off.
- Unit tested on both sides (settings normalization, launch args, server defaults/voice/push, Android parsing and sync rules); verified live after loading the rebuilt PiCode bundle.

### Settings, themes, session layout and telemetry (verified on device)
- Settings is now a menu of categories with their own pages: Connection, Appearance, Voice, Sessions, Notifications, Language, Privacy and About.
- Appearance has Dark, Light (same palette as PiCode Light) and System (follows the phone's dark mode) themes, persisted and applied app-wide including system-bar icons; the animations switch moved into the Appearance page.
- Voice dictation can be turned off (persisted; the microphone button disappears and any recording stops). Session layout can be Cards or compact List rows. Both layouts support pull-to-refresh, which re-requests live sessions and stored history.
- Notifications have a switch plus the Android 13+ permission flow; the switch reflects both the app toggle and the system permission, opens the app notification permission settings when blocked, and posts notifications when a session finishes or asks for approval while the app is in the background. Pure alert rules are unit-tested.
- About shows version, opens the PiCode privacy policy (`getpicode.app/legal/privacy`) and GitHub issues (`Tomas-Platero/PiCode-mobile/issues`), and has the anonymous telemetry opt-in (default off, 200-event bounded queue kept while the endpoint is unavailable; endpoint pointed at `getpicode.app/api/mobile/telemetry` for the future picode-web dashboard). Pure payload/queue tests cover the allowlist and sanitisation.
- Provider errors from pi are now friendly and actionable: missing model and rejected API key notices are localised, and a failed `set_model` shows the banner instead of being ignored.
- Light and dark themes, settings pages, permission flow, list/cards, pull-to-refresh, voice toggle and telemetry queue were checked on the connected device; Android 307 unit tests pass and `TranslationsTest` covers all 14 locales.

### In-app updates and What's New (verified on device)
- The app asks GitHub for the latest PiCode Mobile release on launch (at most every 12 hours) and from *Settings > About*, using the public `releases/latest` API with a proper User-Agent. The semver tags (`v1.1.0`), APK asset and matching `.sha256` asset are parsed defensively; pure code covers parsing, comparisons, checksum parsing and note cleaning.
- When a newer version exists, an update dialog shows its release notes with *Later* or *Update now*. Updating downloads the APK into the app cache, checks it against the release's SHA-256, verifies the archive's package name and version, and hands it to Android's package installer through FileProvider. Android's "install unknown apps" switch is requested when needed and the install continues automatically on return.
- *Settings > What's New* and a once-per-update welcome screen show bundled, localized highlights for the current version line (1.1.0 adds live project mirroring, in-app updates and the What's New page). A new release line adds an entry in `ReleaseHighlights.kt`, like the editor's What's New.
- Version bumped to `1.1.0` (versionCode 2). Android unit tests pass (including the new update/parser/network and What's New gate tests and all 14 locales); verified on the connected phone: after a version change What's New opens straight away, and Settings > About reports the update status.

### Tasks inside each conversation (bridge + phone)

- PiCode's window reports the tasks and agents of each open conversation (`picode.tasks.byTranscript`, the same boards as the editor's Tasks section) to the embedded bridge every couple of seconds while Remote Mobile runs. For a chat the phone runs on its own, the bridge follows its own pi process instead (gentle-pi background jobs and subagents from the RPC events and the activity widget) and merges both into that session's board. The bridge answers `get_tasks { sessionId }` with only that session's board. Only plain fields travel to the phone (name, kind, state, activity, start/end times), never a file path.
- The Android chat shows an expandable strip above the composer when that conversation has tasks: running then finished, each row with state, kind, clock and what it is doing. It hides when there are none, refreshes every three seconds while the chat is open and is read only.
- Tapping a task opens a bottom sheet with its live detail: a job's output or an agent's transcript. The phone asks the bridge with `get_task_detail { sessionId, taskId }` every 1.5 seconds while the sheet is open and receives the text in `task_detail`; the bridge reads the job's output file on the computer or serves the transcript the editor reported, and never sends a file path.

### Connectors on the phone (done; editor half on its own branch, not released)

- **Tool cards.** A connector's tool reads "Sentry · search issues" with a plug icon. Both spellings are understood: `mcp__server__tool` (pi's own servers, which include the apps installed from Connectors) and `mcp_server_tool` (servers the editor runs itself). The `toolPrefixes` the PC reports give the app's real name, one for each server it brings.
- **Settings > Connectors.** Lists PiCode's connectors and their state, read only, with *Open on my PC*. Installing and signing in stay on the PC on purpose, and there is no bottom bar tab.
- **Attach issue** in the composer's plus menu: up to 3 GitHub or Jira issues per prompt. The phone sends only `{source, key}`; the PC reads the issue, checks the Pro plan and adds the text framed as untrusted. If an issue cannot be read nothing is sent, and the text, issues and files return to the composer. The entry is hidden while the PC reports no issue connection.
- **Protocol (additive to v1).** `get_connectors {id}` -> `connectors {id?, available, items:[{id, name, kind: app|issues, state: connected|signedOut|unavailable, brand?, toolPrefixes?: string[]}]}`, also pushed without `id` on a change; `list_issues {id, source: github|jira, sessionId?}` -> `issues {id, source, state, stale, items:[{key, title, project, updatedAt, labels, external}]}`; `host_action {id, action: open_connectors}`; the `prompt` command takes `issues:[{source, key}]`. In the transcript each issue is a `[Issue attached: KEY] TITLE` ... `[End of issue KEY]` block, which the chat folds into a chip.
- **Apps do not reach chats started on the phone.** The editor registers an installed app in memory for each of its own chats; a phone chat only gets the servers in the profile's `mcp.json`. The Connectors page says so. (Reported by the editor's session: `mcp.json` servers tried against pi, the rest read from its code.)
- `list_issues` and prompts with issues need a PiCode window open on the PC (state `noWindow`, or a failed prompt saying `Open PiCode on your PC to attach issues.`); a chat whose folder is not a GitHub repository gets `noRepository`; `issues` goes on `prompt` only.
- An older PiCode refuses `get_connectors`; that never becomes an error banner, the page asks to update PiCode. The standalone bridge answers `available: false`.
- If the link drops while the PC is still reading the issues, the PC sends nothing to the agent and the phone puts the message back in the composer, which waits until then.
- Verified: Android and bridge unit tests; all three parts on the emulator with sample data; and, against a real PiCode build of the editor's `feat/mobile-connectors` (9af6e2ea) over a direct connection, the Connectors page with the real apps, *Open on my PC*, `noRepository` and Jira signed out. **Not verified:** attaching a real issue (no open one was available), the tunnel, and a push after signing in or out.

### Chat and connection polish (phone only, verified on an emulator)
- A finished turn that used tools folds into one row ("Read 2 files · Ran 1 command · 4.5 s"); the time is the sum of the tool durations. Rules in `chat/Turns.kt`.
- "Resend" on an answer repeats the question that led to it, not the agent's text.
- Approvals are a panel in the composer's place (`ApprovalPanel.kt`): only its buttons answer, they ignore taps for the first half second, and they are off while offline. Leaving the chat keeps the question open.
- While the PC is unreachable (`UiState.linkLost`, kept through the retries) every section shows one state with Retry; lists already loaded stay, dimmed. They live in memory only, so a cold start offline has nothing to show.
- The dark accent is the mark's `#3B9BFF` (6.9:1); `#2563EB` (3.8:1) stays for filled buttons with white text. `ContrastTest` guards both. The editor's own accent was not changed.
- Checked with the repo's bridge and a scripted agent, not with a real model or a physical phone.

### Sessions, alerts, Android entry points and app lock (verified on an emulator, API 37)
- Chat title opens the session details: name, folder, model, context meter, tokens, cost, pin. Chats held by PiCode can be renamed and show their context when PiCode answers `get_session_stats` for them (editor branch `fix/phone-session-sync`, not released yet); with an older PiCode the sheet says to rename on the PC. The bridge now announces a new name to every device.
- Messages sent while the agent works go "now" (`steer`) or "when it finishes" (`followUp`), and can be taken back (`clear_queue`).
- The phone follows every running chat, so a question in any of them shows as "Waiting for you" and alerts. A tap opens that chat. A `connectedDevice` foreground service holds the connection only in the background, while a session works and notifications are on; it gives up after 10 minutes without the PC.
- Share target (text, images, files), launcher shortcuts, quick settings tile, home screen widget and camera. Shared content waits for the person to pick a chat and is never sent by itself; `file://` and the app's own provider are refused.
- Four home screen widgets: last session, sessions (those that need you first, as many as fit), session status (waiting / running) and shortcuts. They draw `no_backup/widgets.json`, which the app rewrites at most once a second while it hears from the PC. "Working" and "waiting" are only shown for 10 minutes after the PC last confirmed them. The refresh button makes one short authenticated connection without opening the app. With the app lock on they name no chat. Tapping a chat that is no longer running reopens its stored conversation. Verified on an API 37 emulator against a local bridge: live updates, refresh with the app killed, PC out of reach, reopening a stored chat, light/dark/system theme. Locked and out-of-date states were checked with sample data.
- The widgets have their own look in Settings > Widgets, also reached from "edit widget" on the home screen (Android 12+): dark, light or following the phone (the default, whatever the app's theme), seven background colours with a dark and a light version each, and 0-100 % transparency. One look for all of them. Contrast of every text on every background is tested. Verified on a Samsung A52s (One UI, Android 14) with the shortcuts widget and on the API 37 emulator with the sessions one; not on other brands.
- Every widget stretches both ways and rearranges itself: the shortcuts go from a row to a 2x2 square or a column, the last session stacks its name on up to three lines, the status shrinks to one line or grows its numbers, and the sessions list shows more chats; narrow ones drop the mark and the secondary button first. Verified by dragging the shortcuts on the API 37 emulator and by drawing the other three at their extreme sizes there.
- Android 17 blocks the local network for apps that target it unless the person grants `ACCESS_LOCAL_NETWORK` ("Nearby devices"); without it a direct connection only times out. The app asks just for direct links to a local address, when pairing or once for a PC already paired, and still tries if the answer is no. The offline screen then says why and offers "Allow", which opens the phone's settings only when Android no longer shows the question. Tunnels and older versions are untouched. Verified on the API 37 emulator: refusing, refusing for good, allowing, and a PC paired before. Not tested: Tailscale and other VPN addresses.
- App lock with the phone's own unlock: on start and after 60 s away. Nothing is composed while locked and the recent apps show no content.
- Verified by hand: all of the above in dark, and the sessions and chat screens in light and Spanish. Not verified: a successful unlock, a physical phone, a real model, Android below API 37.
- Left out: fork (PiCode would keep protecting the old transcript) and push with the app closed (needs a hosted service).

### Library (formerly Artifacts; phone only, verified on a Galaxy against the real PC)
- The section is called Library in every language; code and protocol keep `artifacts`. Files are grouped by day, with a search (name, session, project folder; accents ignored) and filters by type and project that add up.
- A card shows an icon per type, the whole name, and what made it. A tap opens the phone's app for it, or our viewer when there is none; the dots or a long press offer Open, View here (only for files the viewer can show) and Share.
- The bottom bar no longer moves the screens in the tree when it hides, so closing a file returns to the same search and scroll.
- Rules in `artifacts/ArtifactRules.kt`. Not verified by hand: an image or PDF from the real PC (it only had Markdown files), a file requested while the link drops, the tablet layout.

## 2. Architecture

```
Android app (Kotlin/Compose)  <--WSS/JSON-->  Bridge (Node/TS, on PC)  <--JSONL stdio-->  pi --mode rpc
                                                   |
                                                   +-- git (diff), fs (folder allowlist), session index
```

- **Bridge** (`bridge/`, TypeScript): one `pi --mode rpc` child process per session; owns process lifecycle, event fan-out to N clients, replay buffer (so a reconnecting phone catches up using `get_entries since`), pairing, auth, folder allowlist, git diff endpoint.
- **App** (`app/`, Kotlin + Jetpack Compose, MVVM/clean layers; OkHttp WebSocket; Room for cached sessions; DataStore for pairing).
- **Protocol** (`protocol/`): app<->bridge messages are a thin envelope over Pi's RPC (`{sessionId, seq, kind: command|event|ui_request|ui_response}`) so the bridge stays mostly a transparent proxy and new Pi features need no app/bridge change. `seq` enables resume.
- **Connectivity:** Same LAN (zero infra). Away from home = OpenTunnel tunnel (public hostname on 443, system TLS, no Worker to deploy).

## 3. Security
- Pairing: bridge prints QR with `{host, port, one-time code, cert fingerprint}`; code is single-use, expires in ~2 min; app exchanges it for a device token (stored in Android Keystore).
- Transport: WSS with a self-signed cert pinned via the QR fingerprint (works on LAN); through OpenTunnel, WSS on 443 with a public certificate validated by the system trust store.
- Short-lived access tokens refreshed with the device token; per-device revoke (`bridge devices revoke`).
- Folder allowlist; no "bypass permissions" mode selectable from the phone; shell tool approvals always forwarded.
- Bridge binds to a specific LAN interface only, never 0.0.0.0 by default.

## 4. Phases

| Phase | Scope | Done when |
|---|---|---|
| 0 | Repo scaffold, protocol types, Pi RPC spike (spawn pi, prompt, read events) | Script streams a reply from `pi --mode rpc` |
| 1 | Bridge MVP: spawn/attach sessions, WS server, event fan-out, replay by `seq`, `extension_ui` forwarding | `wscat` can drive a full session incl. an approval |
| 2 | Pairing + auth (QR, cert pin, device tokens) | Unpaired client rejected; paired client works |
| 3 | App MVP: pair via QR, session list, streaming chat (markdown), tool cards, abort | Prompt from phone, see live output |
| 4 | Approvals + modes, model/thinking picker, new session in allowed folder, compact | Approve/deny a command from phone |
| 5 | Diff viewer (git), attachments (images), reconnect UX, offline cache | Survives sleep/wifi change without losing state |
| 6 | Push notifications (FCM or ntfy-style local), "action required" + "run finished" | Notification when approval needed |
| 7 | Optional: OpenTunnel away-from-home link, voice input, multi-PC | Works off-LAN without VPN |

## 5. Testing
- Bridge: unit tests for JSONL framing (incl. U+2028 in payloads), replay/seq, auth; integration test against a fake `pi` stub emitting recorded events.
- App: ViewModel/reducer tests over recorded event streams; Compose UI tests for approval flow.
- E2E: bridge + real `pi` on a scratch repo.

## 6. Risks
- Pi RPC surface changes between releases (docs say `pi --help` is authoritative) -> pin a tested range, expose `pi` version in handshake.
- No native permission model in Pi: approvals depend on an extension that calls `ctx.ui.confirm/select`. Need to verify installed extensions actually gate tools, or ship a small gating extension.
- Windows process handling (stdio, signals, sleep) -> keep-awake guidance + reconnect logic.
- Push without Google services needs a design choice (FCM vs. self-hosted).

## 7. Open questions
1. Target = `pi` agent CLI (assumed) or the PiCode editor's agents window?
2. Connectivity for v1: LAN direct with pinned TLS, or OpenTunnel away from home with system TLS.
3. App stack: native Kotlin/Compose (recommended) vs. React Native/Expo (shares TS types with bridge).
