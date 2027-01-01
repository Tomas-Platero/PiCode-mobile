# Feature parity with the Claude app, and design review

Goal: the PiCode Mobile app should feel like the Claude mobile app (and its Claude Code / Remote Control
surface), while looking like PiCode. This document is the original plan and design review, kept for history;
current behavior and setup are described in `README.md`, and the phase notes at the end record what was verified.

## 0. Sync and lifecycle review (phase S: done except items 5-bis and 7-bis below)

Question asked: if one side closes, does the other side know? Checked in `bridge/src/{server,session,session-manager,main}.ts`
and `android/.../AppViewModel.kt`. Gaps found, in order of impact:

| # | Situation | What happens today | Fix |
|---|---|---|---|
| 1 | `pi` exits or crashes inside a session | The bridge appends a `bridge_session_exit` event, but the app's reducer ignores unknown events, so the chat looks alive and the composer stays enabled | Reducer handles it: mark the session ended, show "Session ended (exit code N)", disable the composer, offer "New session" |
| 2 | Bridge stops (Ctrl+C / PC shutdown) | `shutdown()` terminates sockets abruptly; the phone sees a generic failure and retries forever as "Offline" | Send a `server_closing` frame and close with 1001 before terminating; the phone shows "PC bridge stopped" and stops the aggressive retry (slow poll) |
| 3 | Bridge restarts (sessions live in memory only) | Reconnect succeeds, then `attach` fails with "unknown session"; the phone stays inside a dead chat with a one-line error | Treat "unknown session" as session lost: leave the chat, refresh the list, explain why |
| 4 | Replay `gap` (phone was away longer than the 5000-event ring buffer) | `Attached.gap` is ignored, so the chat silently misses events | On `gap`, clear local state and rebuild from `get_messages`, then continue live |
| 5 | Phone app closed or killed while a run is in progress | The bridge unsubscribes on socket close and the run continues (good), but with no server heartbeat a half-open TCP connection can linger | Server-side ping/pong with a timeout; on the phone, a reopened app attaches with `since=0` and shows the finished or still-running run |
| 6 | Session list freshness | `SessionInfo` has `exited` but no `running` / `needsApproval` / `lastActivity`, so the list cannot show status and the phone cannot tell a run finished while it was away | Bridge tracks `running` (agent_start..agent_settled), pending approval and last activity; included in `sessions` and pushed as a `session_updated` frame to every attached device |
| 7 | Chat screen when the link drops | Only the session list shows connection state; in a chat the user just gets "Not connected" after pressing Send | Persistent banner in chat ("Reconnecting..." / "Offline"), composer queues or disables; approvals pending on the PC are re-sent on reattach |
| 8 | Several phones attached to one session | Events fan out, but `ui_response` is first-answer-wins with no feedback to the others | Broadcast `approval_resolved` so every phone dismisses the dialog |

All of these get a test against a recorded or fake-`pi` stream on the bridge side and a reducer/ViewModel test on
the app side, before UI work. Protocol additions stay backwards compatible (unknown frames are ignored by `Unknown`).

## 1. Honest review of the current design

Reviewed from the emulator screenshots of the Home, Sessions and Chat screens.

| Area | Problem | Fix |
|---|---|---|
| Sessions list | Shows the raw Windows path (`C:\Users\...`); no "last active", no running/idle/needs-approval state; "Unpair" sits top-right as a text button, easy to hit by mistake | Folder name as title, short path below, relative time, status dot (running / needs you / idle / ended); move Unpair into Settings |
| Session creation | "New session" starts in the default folder; no way to pick a project | Folder picker fed by the bridge allowlist, recent folders first |
| Chat text | Plain `Text`: no markdown, no code blocks, no links, no copy | Streaming-safe markdown renderer with code blocks (monospace, language label, copy button) |
| Chat rows | User bubble is full width; assistant text has no avatar/identity; thinking is always visible in italics; no per-message actions | Right-aligned bubble capped at ~85% width; collapsible "Thinking" row; long-press / action row: copy, retry, fork from here |
| Tool cards | Name + 2-line args only; output hidden until tapped; no grouping of consecutive calls | Per-tool presentation (bash = command + output, read/edit/write = file + diff stat), collapsed groups "Ran 4 commands", live spinner while running |
| Composer | Bare text field + button; no attachments, model, mode or slash commands | Rounded composer with `+` (photo, camera, file), model chip, mode chip, send/stop morph, voice dictation |
| Empty/loading states | One grey sentence | Mark + 3 suggested prompts; skeleton rows while attaching; clear offline banner |
| Scrolling | Always jumps to the newest row, even when the user scrolled up to read | Follow only while at the bottom; floating "jump to latest" button |
| Theme | Dark only; default Roboto typography; no haptics, no transitions between screens | Add PiCode Light (from the editor's light theme); define a type scale; shared-element-style transitions; haptics on send / approve |
| Accessibility | Not checked | Content descriptions, 48 dp targets, font scale up to 200 %, contrast check on `Muted`/`Disabled` against `Background` |

What is already right and stays: the palette taken from `picode-dark.json`, the animated mark, the dark-first
launch (no white flash), state-driven navigation.

## 2. Feature parity matrix

"pi support" says whether the Pi RPC already offers what is needed (verified list in `PLAN.md`; anything marked
**verify** must be checked against `pi --help` / docs.pi.dev before building, per `CLAUDE.md`).

| Claude app feature | PiCode Mobile equivalent | pi / bridge support | Phase |
|---|---|---|---|
| Conversation list + history | Sessions list per folder; open an old session and see its messages | `get_messages`, `get_entries`; bridge must list pi's stored sessions (**verify** storage layout); `switch_session` is deliberately blocked, so resume = new attach | B |
| New chat | New session in a chosen folder | Exists; add folder picker + allowlist listing in the bridge | B |
| Streaming, stop | Done; add steer / follow-up while running | `prompt.streamingBehavior`, `steer`, `follow_up`, `abort` | A |
| Markdown, code blocks, copy | Renderer + copy | Client only | A |
| Message actions (copy, retry, edit) | Copy; retry = re-send; edit = fork from that entry | `fork`, `clone`, `get_tree` | B |
| Model picker | Sheet with available models, current one marked | `get_available_models`, `set_model`, `cycle_model` | C |
| Extended thinking control | Thinking level chip | `set_thinking_level` | C |
| Permission prompts | Dialog today; make it a bottom sheet with the command, timeout ring, "always allow in this session" | `extension_ui_request/response`; bridge already forwards | C |
| Permission modes (Manual / Accept edits / Plan / Auto) | Mode chip. **No bypass mode on the phone** (project rule) | Depends on the user's extensions (**verify** how pi exposes modes) | C |
| Image / photo attachments, camera | `+` menu: gallery, camera, files | Prompt `images` field (**verify**); bridge size limits | D |
| Voice input | Android `SpeechRecognizer` dictation into the composer (on-device where available) | Client only | D |
| Slash commands | `/` opens the command list | `get_commands` | C |
| `/compact`, `/clear` | Menu actions | `compact`, `new_session` | C |
| Diff / changes view | Per-turn "changes" card and a full diff screen from `git diff` | New bridge command, read-only, inside allowed folders | E |
| File viewer (Claude's artifacts analogue) | Open a file the agent touched; syntax highlight, copy | New bridge read command with the same allowlist | E |
| Library (files PiCode makes in sessions) | List by day with search and filters by type and project, open by id, view images / PDF / Markdown / text in the app, hand everything else to the system | PC side done (`list_artifacts`, `get_artifact`, 4 MiB cap, ids only); app side done, verified on a Galaxy against a stand-in PC: list, project filter, zoomable image, 2-page PDF, Markdown, CSV, HTML and DOCX via Open with / Share, "too large" error. HTML is never rendered inside the app. Not yet run against the real PC build | E |
| Search | Search sessions by name and content | Local index over cached messages | F |
| Push notifications | "Needs approval" and "run finished", muted while the PC is in use | Bridge hook + FCM or a self-hosted push; decide in phase G | G |
| Offline cache | Last N messages per session readable offline | Room / DataStore | F |
| Settings | Theme (dark/light/system), paired PC and devices, revoke, haptics, font size, about | Bridge `devices list/revoke` exposed read-only | F |
| Onboarding | Pair flow with QR scan, checklist of what to run on the PC | CameraX + ML Kit | A |
| Multi-PC | Switch between paired bridges | Store several `PairedBridge` | H |
| Share / export a conversation | Share text/markdown through the Android share sheet | Client only (`export_html` stays blocked) | F |
| Home-screen shortcuts / widget | "New session" shortcut | Android shortcuts API | H |

Deliberately **not** copied, with reasons: Claude's own connectors, memory, web search and billing/plan screens
(they belong to Claude's service, not to a local agent; PiCode's connectors are the editor's own and the phone shows
them read only, see `PLAN.md`); spoken replies (TTS) and live voice conversation
(large, separate product); anything that would let the phone disable approvals or run arbitrary shell on the PC.

## 3. Design direction

- **Identity:** PiCode editor palette and mark; Claude-like layout density and interaction patterns.
- **Type:** one UI family plus monospace for code. Pick and bundle fonts the editor uses if licensing allows
  (**verify**); otherwise keep Roboto but define an explicit scale (display / title / body / code / label).
- **Motion:** the mark's float/wave on empty states only; streaming caret; 150-250 ms transitions; respect the
  system animation scale (already done for the mark).
- **Light theme:** map from PiCode Light; follow the system by default.
- **Tablet / foldable:** two-pane (sessions left, chat right) from 600 dp width.

## 4. Build order (each phase ends with a commit, tests, and a check on the emulator)

| Phase | Scope | Done when |
|---|---|---|
| S | Section 0: sync and lifecycle fixes (bridge + app) | Kill `pi`, stop the bridge, kill the app: each side shows the right state and recovers |
| A | Chat quality: markdown + code blocks, scroll behaviour, thinking collapse, message actions (copy), composer redesign, tool-card redesign, QR scanning | A real multi-tool run reads like Claude's chat; a QR scan pairs |
| O | Pi mascot system (section 5) and interactive onboarding with demo mode (section 6) | A new install reaches a real prompt result guided by Pi; demo mode works with no PC |
| B | Sessions: folder picker, history of stored sessions, status dots, relative times, retry / fork | Reopening an old session shows its history |
| C | Control: model picker, thinking level, modes, slash commands, compact/clear, approval bottom sheet | Switch model and approve a command from the phone |
| D | Attachments + voice | Send a photo and a dictated prompt |
| E | Changes: diff screen, file viewer | See and review what the agent changed |
| F | Settings, light theme, offline cache, search, share, accessibility pass | Works offline for history; light and dark both pass contrast |
| G | Push notifications | Phone buzzes when an approval is pending |
| H | Multi-PC, shortcuts, tablet layout | Two PCs paired |
| P | Free/Pro: `Entitlements`, Play Billing, paywall, server-side token check for tunnel and push features (section 7) | A free build locks Pro keys gracefully; a test purchase unlocks them |

Bridge work needed along the way (each with tests against recorded streams): list allowed folders, list stored
sessions and their history, `git diff` and file read (read-only, allowlisted), push hook.

## 5. Pi, the mascot, as a system (not just a logo)

Today the mark only appears on the landing screen. It becomes the app's character, driven by real state, so the
app feels alive and tells the user what the agent is doing without reading.

| Mood | Triggered by (reducer / link state) | Animation |
|---|---|---|
| Idle | No run, connected | Float + blink + antenna glow (exists) |
| Greeting | App open, tap, onboarding start | Wave (exists) |
| Thinking | `agent_start`, `thinking_delta` | Eyes look around, antenna pulses faster |
| Working | `tool_execution_start` | Typing arms, small code glyphs; icon per tool (read, edit, bash) |
| Needs you | Pending approval | PiCode-blue ring around the antenna, one arm raised |
| Success | `agent_settled` without error | Happy eyes, short hop, subtle confetti dots; haptic tick |
| Error | Tool failure, `extension_error` | Dizzy eyes, antenna droops |
| Sleeping | Link lost / PC offline | Eyes closed, "z" drifting; wakes when reconnected |
| Ended | `bridge_session_exit` | Powered-down pose |

Placement: onboarding, empty states, small avatar beside assistant messages (animated only on the live row),
sessions-list status, notification icon, paywall, error screens. Built as one composable `Pi(mood, size)` reusing the
existing geometry in `PiMark.kt`; the `mark-chat` / `mark-mouth` animations from the editor's `onboarding.css`
(not yet ported) are ported here. Respects the system animation scale and a "reduce motion" setting; moods are also
exposed as text for accessibility. A mood is a pure function of state, so it is unit-testable.

## 6. Interactive onboarding

Goal: a first-time user goes from install to "my phone just ran a prompt on my PC" in under two minutes, and learns
by doing. Pi guides every step and reacts to what the user does.

| Step | Screen | Interactive part |
|---|---|---|
| 1 | Meet Pi | Tap Pi to make it wave; short value line; "I already have a PC set up" / "Show me first" |
| 2 | See it work (demo mode) | Replays the recorded real `pi` run (the existing test fixture) in the real chat UI, with no PC needed; the user can tap a tool card, approve a fake prompt, and stop the run |
| 3 | Prepare your PC | Short steps to open PiCode on the PC, turn on Let my phone connect in Settings > Remote Mobile and choose Pair a phone; the QR code appears there |
| 4 | Pair | Live camera QR scanner (CameraX + ML Kit) with a rationale before the permission prompt; paste-link fallback; Pi reacts: searching, found, connected; certificate fingerprint shown in short form for the security-minded |
| 5 | First task | Pick a folder from the allowlist and send a real starter prompt ("Summarise this project"); the user watches Pi work and sees a real result |
| 6 | Make it yours | Theme (dark/light/system), notifications opt-in with an honest explanation, approvals explained once ("Pi asks before running commands") |
| 7 | Done | Free plan summary and a non-blocking Pro mention (see section 7) |

Rules: every step is skippable and resumable (progress kept in DataStore); "demo mode" is also reachable later from
Settings; no account is required; nothing is requested (camera, notifications) before the user reaches the step that
needs it. Functional checks for the emulator: a test hook feeds a fake pairing link and the recorded stream.

## 7. Free and Pro

Principle: **security and the ability to drive your own PC are never paywalled**. Pairing, certificate pinning,
approvals, revoking devices, and a normal chat with one PC stay free. Pro sells convenience and things that cost
money to run.

| Area | Free | Pro |
|---|---|---|
| PCs | 1 paired PC | Several PCs |
| Sessions | Active sessions plus recent history (e.g. last 20) | Full history, search across sessions, export/share |
| Chat | Full streaming chat, tool cards, markdown, stop, approvals | Slash commands palette, message fork/edit, pinned prompts/templates |
| Control | Default model, basic thinking level | Model picker with per-session presets, saved modes |
| Attachments | Photos | Camera, files, bigger limits, voice dictation |
| Changes | Per-turn changed-files summary | Full diff viewer and file viewer |
| Notifications | Local notification while the app runs in the background | Push when the app is closed ("needs approval", "run finished") through a hosted push service |
| Away from home | Same Wi-Fi | OpenTunnel link (no VPN needed) |
| Look | Dark + light | Extra PiCode themes (Neon Minimal, Slate, Sepia, Synthwave), Pi skins |
| Widgets/shortcuts | Basic | Four home-screen widgets (last session, sessions, status, shortcuts) with chosen colour, transparency and dark mode, quick shortcuts |

Entitlements: Google Play Billing (subscription and/or one-time unlock; decision below), cached locally with an
offline grace period; a single `Entitlements` object is the only place that asks "is this Pro?", so features declare
a `ProFeature` key and the UI shows a friendly locked state with Pi, never a dead end. The paywall screen is built
after the free experience is solid.

Honest caveats:
- Without a server, client-side gating is an honour system and the repository is public, so anyone can build the app
  with Pro unlocked. That is acceptable for convenience features. Features that cost real money to run (push service,
  tunnel hosting) are enforced on the server side by validating the Play purchase token, which also makes them the
  natural core of Pro.
- Store listing needs a privacy policy, the Play data-safety form, and a clear statement that the app talks only to
  the user's own PC unless an away-from-home tunnel is paired.

## 8. Risks

- Pi's stored-session layout and image/prompt fields may differ from what is assumed above: verify first, adjust.
- Streaming markdown re-parses on every delta; needs incremental parsing or throttling to stay smooth on long answers.
- Push without Google services (FCM) conflicts with the "outbound-only, no third party" stance; may need a
  self-hosted option.
- Scope: this is months of Claude's work; phases A-C already deliver the experience people notice.

## Phase S results (verified)

- Bridge: `session_updated` and `session_closed` go to every authenticated device; `running` / `lastActivity` in the
  session info; `bridge_approval_resolved` logged and replayed; server heartbeat; graceful shutdown (`server_closing`
  + close 1001). 44 bridge tests pass (6 new, written first and seen failing).
- App: sync rules are pure and unit-tested (`SyncRules.kt`); pi exit shows "Session ended" and disables the
  composer; unknown session after a bridge restart leaves the chat with an explanation; replay gaps are admitted;
  chat shows a connection banner; the sessions list shows Working / Idle / Ended and relative time. 51 app tests pass.
- Emulator, real bridge + real pi: killing `pi` ended the chat on the phone within 3 s; killing the bridge showed
  "Offline. Reconnecting..." and, after restarting it, the phone reconnected on its own and left the dead chat.
- Not covered by a real run: the graceful `server_closing` path (Windows cannot deliver SIGINT to a background node
  process from this harness; it is covered by an automated test), and two phones at once.
- Remaining from section 0: item 4 rebuilds nothing on a gap (it only warns; a rebuild from `get_messages` waits for
  phase B), and the pending-approval re-send on reattach needs the bridge to remember open questions (phase C).

## Phase A results (partial)

- Markdown renderer (streaming-safe parser with 11 unit tests), copyable code cards, safe http(s)-only links.
- Tool cards (verb, target, expandable output), circular send/stop composer, collapsible thinking, copy on long press,
  smart auto-scroll with a jump-to-latest button, empty state with Pi and suggestion chips.
- QR pairing through Google's code scanner (no CAMERA permission); only `picode://pair` codes are accepted. Verified on
  the emulator that the scanner opens; a real QR scan needs a physical phone.
- Not yet: diff view for `edit` tool calls, image attachments, session search (later phases).

## Phase O results (partial)

- Pi moods: `PiMood` and `moodFor(state, connected, celebrate)` are pure and unit-tested (8 tests); `PiMark` draws a pose
  per mood (thinking, working, needs-you ring, success, error, sleeping, ended). Shown live in the chat header.
- Onboarding (4 steps, skippable, remembered): meet Pi, an offline demo that replays the recorded real pi run through the
  real chat UI (with a fake approval the user answers), get PiCode ready to pair in Settings > Remote Mobile, then pair. 5 script tests.
- Reducer fix found while testing the demo: a tool still running when the run settles or the session ends is marked
  failed instead of spinning forever.
- Verified on the emulator: first run, every step, deny and allow paths, hand-off to pairing, no guide on relaunch.
- Not yet: Pi beside assistant messages, sessions-list Pi status, notification icon, reduce-motion setting, onboarding
  steps 5-7 (first real task, preferences, plan summary; they need the folder picker and Pro from later phases).

## Phase B results (folders, history, resume)

Verified with the real bridge and real `pi` on the emulator:

- **Folder picker**: "New session" lists the allowed roots, drills into sub-folders and starts the session in the chosen one. The bridge never lists anything outside its allowlist (tested, including `..` traversal).
- **History**: "Earlier on your PC" lists stored pi conversations of allowed folders (title, folder, relative time). `modified` is rounded to whole milliseconds on the bridge and tolerated as a fractional number on the phone.
- **Resume**: tapping an entry creates a session with `--session <id>` and rebuilds the past through `get_messages` (`ChatState.withHistory`), so user messages, tool cards and answers appear as if they had just streamed. While it loads the chat says "Loading conversation…" and Pi looks like it is thinking.
- Tests: bridge 55/55, Android unit tests green, `assembleDebug` OK.

Opening any session from the list also asks pi for `get_messages` and replaces the replayed tail with the full history (kept as is while a run is in progress, since a live run cannot be merged). Verified on the emulator: resume, kill the app, reopen from the list shows the whole conversation.

## Phase C results (partial: model and thinking level)

Verified on the emulator against the real bridge and real `pi`:

- Opening, resuming or re-attaching a session asks pi for `get_state` and `get_available_thinking_levels`; the model catalogue (`get_available_models`, ~50 KB) is only fetched when the picker opens.
- Two chips under the header show the model and the thinking level; both open one bottom sheet with the levels and the model list. Choosing a model sends `set_model {provider, modelId}` and the chip follows pi's own answer; the thinking level is applied optimistically and sent with `set_thinking_level {level}`.
- Answers are matched by request id and only applied for the open session and when `success` is true (unit tested in `SyncRulesTest` and `ControlsTest`).

Still pending in phase C: modes, slash commands (`get_commands`), compact / clear, approval bottom sheet, and re-sending open approvals when the phone re-attaches (needs the bridge to remember them).

Phase C, second slice (verified on an emulator with a Galaxy S25 Ultra screen, 1440x3120 at 505 dpi):

- **Slash commands**: the chat fetches `get_commands` and, while the draft is just `/prefix`, lists up to 6 matching commands with their description; tapping one fills `/name ` so an argument can follow. They run as ordinary prompts.
- **Compact**: a button in the model sheet sends `compact` (not yet exercised on a device).
- **Keyboard layout bug fixed**: `windowSoftInputMode` was set on `<application>`, where Android ignores it, so the window panned and the chat slid under the status bar. It now lives on the activity as `adjustResize`.

Still pending in phase C: modes, approval bottom sheet, re-sending open approvals on re-attach.
