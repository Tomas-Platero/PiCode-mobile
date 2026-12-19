<!-- markdownlint-disable MD033 MD041 -->
<div align="center">

<img src="./docs/banner.png" alt="PiCode Mobile — your desktop agent, in your pocket" width="100%" />

<h3>Your PC's coding agent, in your pocket.</h3>

<p>PiCode Mobile is the free Android companion to <a href="https://github.com/Tomas-Platero/PiCode">PiCode</a>.<br />Start, follow and steer the <a href="https://pi.dev">Pi</a> coding agent on your computer from your phone — on your Wi-Fi or away from home.</p>

<p>Watch what it's doing, answer its questions, talk instead of typing, and read what it makes — while your files stay on your PC.</p>

<p>
<a href="https://github.com/Tomas-Platero/PiCode-mobile/releases/latest"><img src="https://img.shields.io/badge/%E2%AC%87_Download_for_Android-3B9BFF?style=for-the-badge&logo=android&logoColor=white" alt="Download for Android" /></a>
&nbsp;
<a href="https://www.getpicode.app"><img src="https://img.shields.io/badge/getpicode.app-1E1E1E?style=for-the-badge&logo=googlechrome&logoColor=white" alt="Website" /></a>
</p>

<p>
<a href="https://github.com/Tomas-Platero/PiCode-mobile/releases/latest"><img src="https://img.shields.io/github/v/release/Tomas-Platero/PiCode-mobile?style=flat-square&color=3B9BFF&label=release" alt="Latest release" /></a>
<a href="#-install-in-three-steps"><img src="https://img.shields.io/badge/Platform-Android_8%2B-1E1E1E?style=flat-square&logo=android&logoColor=white" alt="Platform: Android 8+" /></a>
<a href="./LICENSE"><img src="https://img.shields.io/badge/License-Apache_2.0-3B9BFF?style=flat-square&logo=opensourceinitiative&logoColor=white" alt="License: Apache 2.0" /></a>
<a href="https://github.com/Tomas-Platero/PiCode-mobile/actions/workflows/release.yml"><img src="https://img.shields.io/github/actions/workflow/status/Tomas-Platero/PiCode-mobile/release.yml?style=flat-square&label=release" alt="Release workflow" /></a>
</p>

</div>

<br />

<table>
<tr>
<td align="center" width="33%">

### 📱
**Your PC agent, in your pocket**<br />
<sub>Follow every answer and tool step, answer approvals, and pick up any session from wherever you are.</sub>

</td>
<td align="center" width="33%">

### 🎙️
**Talk instead of typing**<br />
<sub>Dictate on your phone and transcribe on your PC with Whisper, OpenAI or Deepgram — with live previews.</sub>

</td>
<td align="center" width="33%">

### 🔐
**Your files stay on your PC**<br />
<sub>Always encrypted WSS, QR pairing, per-device revocation and a folder allowlist you control.</sub>

</td>
</tr>
</table>

<img src="./docs/divider.svg" width="100%" alt="" />

## ⚡ Install in three steps

1. **Download PiCode Mobile.** Grab the signed `.apk` from the [latest release](https://github.com/Tomas-Platero/PiCode-mobile/releases/latest) and install it on an Android 8.0+ phone. The release page also has the SHA-256 of the file.
2. **Open PiCode on your PC.** Go to *Settings › Remote Mobile*, turn on **Let my phone connect**, pick the workspaces its phone may use and choose **Pair a phone**. The code works once and expires after two minutes.
3. **Pair and start.** Open PiCode Mobile, scan the QR code (or paste the pairing link), choose your workspace or project and start a session — or open any conversation you already have running on the PC.

> [!NOTE]
> PiCode Mobile lives outside Google Play during the beta, so Android may ask you to allow installs from your browser or file manager. You need PiCode on your computer with Remote Mobile enabled; your phone connects to it over your network or the private away-from-home tunnel.

<img src="./docs/divider.svg" width="100%" alt="" />

## ✨ What it's like to use

### 🎙️ Speak to PiCode

Hold the microphone and talk: the phone records a compact WAV clip and your PC turns it into text, with punctuation and in any language. While you speak you see a fast live sketch of the words, and when you stop talking the clip ends by itself after a short silence and lands in the composer for you to review before sending.

- **The model runs on your PC.** Local whisper.cpp works without any API key; OpenAI (`gpt-4o-mini-transcribe`) and Deepgram (`nova-3`) are supported too. The phone never holds an API key.
- **Quiet by default.** The mic disappears when you turn voice off in Settings or when PiCode's Remote Mobile panel turns dictation off for your phone.
- **Your language, or a fixed one.** Follow the phone's language, or pin a dictation language from PiCode's panel. Live previews can be turned off there too.

### 🗂️ Your real workspaces, ready to go

PiCode sends the workspace open on your PC right now: a multi-folder workspace or a single project, with its real folders and names. *New session* shows it first; tapping it starts a session whose working folder is the workspace's first folder, just like on the PC. The *Choose a folder* browser still lets you pick a sub-folder inside the allowed roots.

New sessions can start with defaults set in PiCode's Remote Mobile panel — model, reasoning effort and even plan mode — shown as chips before you choose where to work. Once a chat is open you can still change the model, search the full catalogue, switch reasoning levels or toggle **Plan** on the fly.

<p align="center"><img src="./docs/screenshots/new-session.png" alt="New session chooser with PiCode defaults" width="46%" /></p>

### 🎛️ Settings that fit how you work

Settings is a menu of pages, each with a purpose: Connection, Appearance, Voice, New sessions, Sessions, Notifications, Language, Privacy and About.

- **Dark, Light or System.** The phone uses PiCode's Dark and Light palettes and a System option that follows your phone's dark mode.
- **Cards or List.** Pick the sessions layout you prefer; both support pull-to-refresh to re-check live sessions and stored history.
- **Notifications that ask properly.** Get a notification when a session finishes or needs your approval while the app is in the background; the switch reflects Android's permission and opens the right system screen when it is blocked.
- **English and 13 more languages.** PiCode Mobile speaks 14 languages in total.

<table>
<tr>
<td width="50%" valign="top"><img src="./docs/screenshots/settings-dark.png" alt="Appearance settings in dark theme" width="100%" /></td>
<td width="50%" valign="top"><img src="./docs/screenshots/settings-light.png" alt="Appearance settings in light theme" width="100%" /></td>
</tr>
</table>

### 🌍 At home or away

On your home network the phone connects over WSS and pins the exact certificate fingerprint carried in the pairing QR; there is no unauthenticated mode. When you are away from home the same QR can carry an OpenTunnel address, and the phone connects with normal system TLS on port 443. Every phone is paired once and can be revoked from PiCode at any time.

### 🔔 It tells you when it's done

Sessions that are working right now sit at the top of the list with a live indicator. When you are not looking at the app, PiCode Mobile can let you know that a session finished working or is waiting for your approval; tapping the notification brings you back.

<img src="./docs/divider.svg" width="100%" alt="" />

<details>
<summary><b>There's plenty more to discover</b></summary>

<br />

**In the chat**

- **Approvals when it matters.** Confirm, deny, pick an option or answer in your own words when the agent asks for permission.
- **Watch every step.** Streaming answers, thinking blocks, tool cards with commands and output, Markdown tables, code and links.
- **Say it better.** Type a rough idea, tap the sparkle in the composer menu and PiCode rewrites it into a clearer request before you send it.
- **Pictures and files.** Attach up to 8 images and 4 files, and preview them right on the phone before sending.
- **Schedule for later.** Leave a message for tonight or tomorrow morning; PiCode keeps it for that conversation.
- **Slash commands.** Extensions, skills and prompt templates offered while you type `/`.
- **Plan mode and models.** Search the model list by name, id or provider, switch reasoning levels and turn plan mode on or off at any time.

**Around the app**

- **Artifacts.** Reports, web pages, images, PDFs, spreadsheets and documents the agent creates, opened in the app's own viewer or shared with another app.
- **Performance.** Live CPU, memory and running programs of your PC, plus a process list you can filter and sort.
- **Memory.** Search and read what PiCode remembers, project by project.
- **Sessions built to scan.** Working sessions first, compact cards or list rows, project names, folders and relative times.

**Making it yours**

- **Shared defaults from PiCode.** Set the model, reasoning effort and plan mode for new phone sessions from PiCode's Remote Mobile panel; the phone shows them and stays in step live.
- **Voice controls from PiCode.** The PC panel also owns the voice master switch, dictation language, live transcription and a read-only view of which transcription backend is ready.
- **Your theme, your layout.** Dark, Light or System, plus Cards or List, and a switch for playful animations if you prefer everything still.
- **Anonymous telemetry is opt-in.** Off by default. When enabled it sends only allowlisted usage events (app opened, session opened, prompt sent, voice used, model changed, theme/style/settings changed) with the app version, locale, Android SDK and a random installation id. It never sends chats, prompts, files, paths or personal data, and turning it off clears the queue.

</details>

<img src="./docs/divider.svg" width="100%" alt="" />

<details>
<summary><b>🔏 Your privacy, and how releases are built</b></summary>

<br />

PiCode Mobile talks only to your own computer while you use it:

- **Your sessions and files** travel between your phone and PiCode on your PC. Things you open are downloaded to the phone only when you ask for them.
- **The AI provider is yours.** Prompts and voice clips go from your PC to the provider configured in PiCode; the phone never holds provider keys.
- **Folder allowlist.** The phone can only start sessions in the workspaces and folders you choose in PiCode's Remote Mobile panel. There is no "bypass permissions" mode on the phone.
- **Pairing and tokens.** The QR code is single-use and expires after two minutes. Each device gets its own token, stored encrypted with the Android Keystore, and can be revoked from PiCode.
- **Optional anonymous usage data.** Off by default and controlled in *Settings › About*; the [privacy policy](https://www.getpicode.app/legal/privacy) has the full story.

**About the releases.** Every release is built by GitHub Actions from this repository, signed with the project's release key, and published with the APK plus its SHA-256 checksum. The release workflow and its signing secrets live on GitHub; no keystore is ever committed.

</details>

<details>
<summary><b>🛠️ Building from source</b></summary>

<br />

| Path | Purpose |
| --- | --- |
| `android/` | Android app (Kotlin + Jetpack Compose, Material 3, Navigation 3); module `app`, package `dev.picode.mobile` |
| `bridge/` | Node/TypeScript bridge that wraps `pi --mode rpc`, used for standalone development and testing |
| `docs/` | Additional design notes and `PARITY-AND-DESIGN.md` |
| `PLAN.md` | Phases, architecture, security model and verified results |

**Android** — from `android/`, with Android Studio's bundled JDK and an SDK with platform 37.0:

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat assembleDebug testDebugUnitTest
```

Release builds read signing values from `android/key.properties` or from the `ANDROID_KEYSTORE_FILE`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` and `ANDROID_KEY_PASSWORD` environment variables. `key.properties` and keystores are git-ignored.

**Bridge** — Node >= 22.18 and `pi` on PATH (developed against pi 1.10.0). From `bridge/`:

```powershell
npm install
npm test            # unit tests
npm run typecheck   # tsc --noEmit
npm run spike       # talks to a real `pi --mode rpc` (sends one cheap prompt)
node src/main.ts --root D:\some\project --host <lan-ip> --pair   # WSS bridge + pairing QR
node src/main.ts devices list                                    # paired phones
node src/main.ts devices revoke <id>                             # cut a phone off
```

Protocol notes: Pi RPC framing is strict JSONL split on LF only (`src/jsonl.ts`, never `node:readline`); stdout of `pi --mode rpc` is protocol only and stderr is diagnostics. The bridge is always WSS + authenticated and never binds `0.0.0.0` by default.

**Voice transcription on the PC** — the standalone bridge picks a backend from environment variables before starting:

| Backend | Variables |
| --- | --- |
| Local whisper.cpp (no API key) | `PICODE_WHISPER_MODEL=<ggml model>`, optional `PICODE_WHISPER_FAST_MODEL` for live interim sketches, `PICODE_WHISPER_BIN` (default `whisper-cli` on PATH), `PICODE_WHISPER_THREADS`, `PICODE_FFMPEG` for non-WAV input |
| OpenAI | `OPENAI_API_KEY=<key>`, optional `PICODE_TRANSCRIBE_MODEL` (default `gpt-4o-mini-transcribe`) |
| Deepgram | `DEEPGRAM_API_KEY=<key>`, optional `PICODE_TRANSCRIBE_MODEL` (default `nova-3`) |

Auto-detection uses OpenAI when `OPENAI_API_KEY` is set, then Deepgram, otherwise local whisper; `PICODE_TRANSCRIBE_PROVIDER=whisper|openai|deepgram` forces one.

**Releases.** Push a tag such as `v1.0.1` after bumping `versionCode` and `versionName` in `android/app/build.gradle.kts`. The `Release Mobile` workflow runs the tests, builds and signs the APK, verifies the signature with `apksigner`, and publishes the APK and its SHA-256 on a GitHub Release.

</details>

<img src="./docs/divider.svg" width="100%" alt="" />

## 🤝 Come say hello

Stuck on something, found a bug, or have an idea? We'd love to hear from you.

- **Found a bug, or have an idea?** [Open an issue](https://github.com/Tomas-Platero/PiCode-mobile/issues/new/choose) and tell us about it.
- **Noticed a security problem?** Please report it privately through [GitHub security advisories](https://github.com/Tomas-Platero/PiCode-mobile/security/advisories/new).
- **Want to learn how PiCode works?** The [PiCode repository](https://github.com/Tomas-Platero/PiCode) and its [wiki](https://github.com/Tomas-Platero/PiCode/wiki) explain the editor and the agent.

<br />

<div align="center">

### 🙏 Built on open source

<p><a href="https://github.com/Tomas-Platero/PiCode"><img src="https://img.shields.io/badge/PiCode-1E1E1E?style=for-the-badge&logo=github&logoColor=white" alt="PiCode" /></a> <a href="https://pi.dev"><img src="https://img.shields.io/badge/Pi_coding_agent-1E1E1E?style=for-the-badge" alt="Pi" /></a> <a href="https://kotlinlang.org"><img src="https://img.shields.io/badge/Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin" /></a> <a href="https://developer.android.com/jetpack/compose"><img src="https://img.shields.io/badge/Jetpack_Compose-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" /></a> <a href="https://www.android.com"><img src="https://img.shields.io/badge/Android-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android" /></a></p>

<sub>PiCode Mobile wouldn't exist without <a href="https://github.com/Tomas-Platero/PiCode">PiCode</a> and <a href="https://pi.dev">Pi</a>, and it is built with Kotlin, Jetpack Compose and Material 3. PiCode Mobile is an independent project.</sub>

<br /><br />

Made with ❤️ by [Tomás Platero](https://tomasplatero.com)

</div>
