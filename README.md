# VoiceJournal

<p align="center">
  <img src="assets/hero_banner.jpg" alt="VoiceJournal Banner" width="100%"/>
</p>

<p align="center">
  <strong>Privacy-first Android voice journaling with fully offline AI transcription and encrypted local backups.</strong>
</p>

<p align="center">
  <a href="https://github.com/rajroshan110/VoiceJournal/releases"><img src="https://img.shields.io/github/v/release/rajroshan110/VoiceJournal?include_prereleases&style=flat-square&color=blue" alt="Latest Release"/></a>
  <a href="https://developer.android.com/about/versions/10"><img src="https://img.shields.io/badge/Android-10%2B%20(API%2029%2B)-3DDC84.svg?style=flat-square&logo=android&logoColor=white" alt="Android 10+"/></a>
  <img src="https://img.shields.io/badge/Offline--First-Internet%20Kill%20Switch-success.svg?style=flat-square" alt="Offline-First with Internet Kill Switch"/>
  <img src="https://img.shields.io/badge/Trackers-0-success.svg?style=flat-square" alt="Zero Trackers"/>
  <a href="https://github.com/k2-fsa/sherpa-onnx"><img src="https://img.shields.io/badge/STT-sherpa--onnx-orange.svg?style=flat-square" alt="sherpa-onnx"/></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPLv3%20%2B%20Commons%20Clause-red.svg?style=flat-square" alt="GPLv3 + Commons Clause"/></a>
</p>

---

## Why VoiceJournal Stands Out

- **Instant Autosave & Crash-Proof Recording** — No Save button required: every text, title, formatting, mood, tag, date, photo, voice note, and transcript edit persists automatically via a serialized single-flight queue. Active recording runs inside a `microphone` foreground service with synced notification Pause/Resume/Stop controls and always captures repairable 16-bit PCM WAV underneath (atomically converted to M4A on stop when selected), paired with an atomic recovery marker for crash/power-off protection.
- **Unified Undo/Redo & Safe Media Editing** — Chronological Title + Body Undo/Redo stays permanently accessible in the note header (even when the rich-text toolbar is turned off), with deferred media deletion and a 5-second Undo Snackbar. Draft and Archive lifecycle actions live in the `⋮` menu with confirmation prompts.
- **100% On-Device AI Transcription** — Powered by `sherpa-onnx` with selectable models (**Parakeet Ultra**, **IndicConformer** for 22 Indian languages with neural punctuation, **Hinglish Swift**, and **SenseVoice**). Supports English, 24 European languages, 22 Indian languages, Hinglish, and East Asian languages with zero cloud calls.
- **App-Level Internet Kill Switch** — Toggle **Internet Access** under **Privacy & Security** to block all outbound network connections in the app (only the 4 optional STT model downloaders ever use the network; turning it off cancels active downloads and prompts **Enable & Download** before future downloads).
- **Encrypted & Automatic Backups (`.vjbackup.enc`)** — Optional passphrase-encrypted exports using streaming **PBKDF2-HMAC-SHA256** (210k iterations) + chunked **AES-256-GCM** (`VJBKENC1`, header/chunk-index AAD), paired with two-stage atomic restore protected against Zip-Slip and Zip-Bomb exploits. Supports optional **daily automatic backups** to a chosen device folder via SAF with 3-day rolling cleanup (always preserving the newest valid archive).
- **Defense-in-Depth App Lock** — Hardware-backed Keystore **6-digit PIN** (existing 4-digit PINs stay unlockable on upgrade), progressive **+15s lockout escalation** (up to 1h), constant-time verification, and biometric unlock.
- **Zero-Tracking Privacy** — No accounts, no telemetry, no ads, and no storage permissions (uses Android Photo Picker and app-private sandbox storage).
- **Optional Daily Reminders** — Off by default under **General Settings**. Includes a themed time picker, flexible weekday selection, smart skip when you've already journaled today, and time-aware rotating prompts.
- **Audio & Playback Engine** — M4A (AAC-LC) and 16-bit PCM WAV recording, multi-track entries, cached 64-bar waveforms, 5s skip, per-track playback speed (1x–2x in 5 steps), and lock-screen background controls.
- **Editorial UI & Local Insights** — 12 Material 3 Light/Dark themes with System Day/Night pairing, customizable glass navigation bar, editorial timeline and compact feed layouts, folders/tags/drafts/archive/trash, sub-second full-text search, selective note sharing (text, `.txt`, photos, audio), and interactive mood/activity insights.

---

## Screenshots

<div align="center">
<table>
<tr>
<td align="center" width="50%">
  <a href="assets/screenshots/home.jpg"><img src="assets/screenshots/home.jpg" width="100%" alt="Dashboard"/></a><br/>
  <b>Timeline & One-Tap Capture</b>
</td>
<td align="center" width="50%">
  <a href="assets/screenshots/notes.jpg"><img src="assets/screenshots/notes.jpg" width="100%" alt="Note Editor"/></a><br/>
  <b>Multi-Track Note Editor</b>
</td>
</tr>
<tr>
<td align="center" width="50%">
  <a href="assets/screenshots/transcript.jpg"><img src="assets/screenshots/transcript.jpg" width="100%" alt="Transcription"/></a><br/>
  <b>Offline AI Transcription</b>
</td>
<td align="center" width="50%">
  <a href="assets/screenshots/organize.jpg"><img src="assets/screenshots/organize.jpg" width="100%" alt="Organize"/></a><br/>
  <b>Folders, Tags & States</b>
</td>
</tr>
<tr>
<td align="center" width="50%">
  <a href="assets/screenshots/settings.jpg"><img src="assets/screenshots/settings.jpg" width="100%" alt="Settings"/></a><br/>
  <b>Security & Preferences</b>
</td>
<td align="center" width="50%">
  <a href="assets/screenshots/import-export.jpg"><img src="assets/screenshots/import-export.jpg" width="100%" alt="Backup"/></a><br/>
  <b>Backup & Restore</b>
</td>
</tr>
</table>
</div>

---

## Tech Stack

| Layer | Technology |
|---|---|
| **Language & UI** | Kotlin 2.1, Jetpack Compose, Material Design 3 |
| **Architecture** | Clean Architecture + MVVM + UDF, Dagger Hilt |
| **Persistence** | Room SQLite (2.7), Jetpack DataStore, WorkManager (2.10) |
| **Speech & ML** | `sherpa-onnx` (2.0.3), ONNX Runtime (1.23) for neural punctuation |
| **Audio & Media** | Media3 ExoPlayer, AudioRecord / MediaCodec, Coil 3 |
| **Security** | Android Keystore, BiometricPrompt, PBKDF2 + AES-256-GCM |

> See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for package layout, data flows, and backup wire format details.

---

## Quick Start

**Requirements:** Android 10+ (API 29+, `targetSdk = 35`), 3GB+ RAM recommended, JDK 17, Android Studio Ladybug (2024.2)+.

```bash
git clone https://github.com/rajroshan110/VoiceJournal.git
cd VoiceJournal

./gradlew testDebugUnitTest      # Run unit tests
./gradlew assembleDebug          # Build app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

For release builds (`assembleRelease` / `bundleRelease`), configure release signing env vars or `signing.properties` — see [docs/RELEASING.md](docs/RELEASING.md).

---

## Contributing & License

Contributions are welcome under the terms of [CLA.md](CLA.md). Fork, branch, run `./gradlew testDebugUnitTest`, and open a PR using Conventional Commits.

Licensed under **GPLv3 with Commons Clause v1.0** — see [LICENSE](LICENSE). Free to inspect, fork, and build for personal, non-commercial use.

**Author:** Raj Roshan ([@rajroshan110](https://github.com/rajroshan110))
