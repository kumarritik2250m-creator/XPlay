<div align="center">

<img src="branding/banner.svg" alt="XPlay — video, music & more" width="100%" />

# XPlay

*video, music & more*

**v1.1.0 (build 2)**

[![Latest Release](https://img.shields.io/badge/Download-Latest%20Release-E53935?style=for-the-badge&logo=github&logoColor=white)](https://github.com/kumarritik2250m-creator/XPlay/releases/latest)

![Platform](https://img.shields.io/badge/platform-Android%208.0%2B-3DDC84?logo=android&logoColor=white)
![Version](https://img.shields.io/badge/version-v1.1.0%20(build%202)-E53935)
![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?logo=kotlin&logoColor=white)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Media3](https://img.shields.io/badge/Media3-1.5.1-EA4335)
[![Build Debug APK](https://github.com/kumarritik2250m-creator/XPlay/actions/workflows/build-debug-apk.yml/badge.svg)](https://github.com/kumarritik2250m-creator/XPlay/actions/workflows/build-debug-apk.yml)

</div>

<p align="center">
  <a href="https://github.com/kumarritik2250m-creator/XPlay/releases/latest">Download</a> ·
  <a href="#whats-new--core-features">Features</a> ·
  <a href="#branch-workflow">Branches</a> ·
  <a href="#tech-stack">Tech Stack</a> ·
  <a href="#build-instructions">Build</a> ·
  <a href="docs/ARCHITECTURE.md">Architecture</a> ·
  <a href="SPEC.md">Design Spec</a>
</p>

---

## What's New & Core Features

### Highlights in v1.1.0

- **Custom Opening Splash:** Seamless pure-black `Red Dot Pulse` opening animation (`~1.6s`) on cold start with zero white flash on Android 12+. Automatically skipped on rotation, resume, and external `ACTION_VIEW` / `ACTION_SEND` launches.
- **Interactive Fast Scroller:** Files by Google–style draggable `▲▼` handle on the right edge with a live date/letter pill bubble while dragging and `1500ms` auto-hide on audio and video media lists (`Videos`, `Music`, `File Transfer`, `Downloads`, `Vault`, and `Search`).
- **File Transfer Thumbnails:** Rounded video frame and album art thumbnails on the File Transfer screen with fast, memory/disk-cached loading via Coil.
- **Android Share Sheet Integration (`ACTION_SEND`):** Share `text/plain` links directly from YouTube, Instagram, Facebook, X/Twitter, Reddit, and other apps into XPlay to immediately open the Search URL Preview (Play / Download flow).
- **In-App Updates:** `Check for updates` directly below `About` on the `Me` page, powered by GitHub Releases (`AppUpdateManager`) with semantic version checks, release notes dialog, live APK download progress, and Android installer launch via `FileProvider`.
- **Redesigned About XPlay:** Clean Material Design 3 Dark screen featuring the pure-black XPlay hero mark, version badge (`v1.1.0 (build 2)`), `POWERED BY` card, GitHub source link, open-source licenses sheet, and integrated update checker.

### Core Features

| Area | Details |
|---|---|
| **Media Player & Downloader** | Local video/audio playback powered by Media3 ExoPlayer (gesture brightness/volume/seek, 200% volume boost, playback speed, external `.srt`/`.vtt`/`.ass` subtitles & sync, live thumbnail scrubbing, Stats for Nerds, PiP, clean pause at end of video) + stream resolution and downloading via `yt-dlp` & FFmpeg with Smart Error & Solution recovery |
| **Music** | Background playback (`MediaSessionService`), queue management, 5-band equalizer & bass boost, sleep timer, compact playback speed sheet with skip silence |
| **Library** | Real device MediaStore scanning, folders, playlists, instant search, history, Recycle Bin, and Global Font Switcher (`System` or bundled `Inter`) |
| **Convert & Cut** | Extract audio from local videos and trim video clips |
| **Privacy Vault** | Encrypted on-device media storage (AES-256-GCM with Android Keystore), PIN/biometric unlock, and decoy PIN support |
| **Wi-Fi Drop** | Transfer files over a local browser on the same Wi-Fi/Hotspot network with QR code pairing |
| **Network & LAN** | Direct HTTP / HTTPS / HLS URL streaming and SMB share browsing |

---

## Branch Workflow

| Branch | Purpose | Build Command |
|---|---|---|
| `main` | Production / Release APK builds | `./gradlew assembleRelease` |
| `debug-build` | Development / Debug APK builds | `./gradlew assembleDebug` |

---

## Tech Stack

- **Language:** Kotlin `2.0.21` (Coroutines & Flow)
- **UI:** Jetpack Compose (BOM `2024.12.01`), Material Design 3 Dark, bundled Inter font family (optional System font mode)
- **Playback:** AndroidX Media3 `1.5.1` (ExoPlayer, HLS, MediaSession, UI) + Jellyfin FFmpeg audio decoder `1.5.0+1`
- **Downloader:** `yt-dlp` & FFmpeg via `youtubedl-android 0.18.1`
- **Media Loading:** Coil `2.7.0` (`coil-compose` & `coil-video`)
- **Data & Security:** Room `2.6.1` (KSP), AndroidX Biometric `1.1.0`
- **Networking & Sharing:** SMBJ `0.13.0`, ZXing `3.5.3`
- **Updates:** Standard `HttpURLConnection` against GitHub Releases API + Android `FileProvider`
- **Targets:** `minSdk 26` (Android 8.0+), `targetSdk 35`, `compileSdk 35`, JDK 17 (`arm64-v8a`, `armeabi-v7a`)

---

## Build Instructions

**Prerequisites:** JDK 17 and the Android SDK (API 35).

```bash
git clone https://github.com/kumarritik2250m-creator/XPlay.git
cd XPlay
chmod +x gradlew
```

**Debug APK** (recommended on `debug-build`):

```bash
./gradlew assembleDebug
```

Output: `app/build/outputs/apk/debug/app-debug.apk`

**Release APK** (recommended on `main`, with R8 minification & resource shrinking enabled):

```bash
./gradlew assembleRelease
```

Output: `app/build/outputs/apk/release/app-release.apk` (currently signed with the debug signing config for direct installs over existing builds).

> **GitHub Releases & CI:** Prebuilt release APKs are published under [Releases](https://github.com/kumarritik2250m-creator/XPlay/releases/latest). Automated debug artifacts (`XPlay-debug.apk`, retained 30 days) are also produced by the **Build Debug APK** workflow on pushes to `main`.

---

## Project Layout

```text
app/src/main/java/com/xplay/media/
  data/        MediaStore scanner, Room database, repository, Privacy Vault
  network/     yt-dlp manager & download service, Wi-Fi Drop server, SMB client
  playback/    Background audio service, equalizer, sleep timer, extractor, trimmer
  update/      GitHub Releases update checker, APK downloader, installer launcher
  ui/          Home, detail, player, music, vault, me, settings, components, theme
branding/      Brand banner SVG
design_refs/   UI reference images
docs/          Architecture & security documentation
.github/       GitHub Actions APK build workflow
```

---

<div align="center">

Made by **Ritik Kumar** · [kumarritik2250m-creator/XPlay](https://github.com/kumarritik2250m-creator/XPlay)

</div>
