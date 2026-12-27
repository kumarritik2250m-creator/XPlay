<div align="center">

<img src="branding/banner.svg" alt="XPlay: your videos and music, on your own device" width="100%" />

**A native Android video and music player with a matte OLED dark UI.**

Gesture player · Background audio · Private Vault · Wi-Fi Drop · SMB and URL streaming

![Platform](https://img.shields.io/badge/platform-Android%208.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.0-7F52FF?logo=kotlin&logoColor=white)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Media3](https://img.shields.io/badge/Media3-1.5-EA4335)
[![Build](https://github.com/kumarritik2250m-creator/XPlay/actions/workflows/build-debug-apk.yml/badge.svg)](https://github.com/kumarritik2250m-creator/XPlay/actions/workflows/build-debug-apk.yml)

</div>

<p align="center">
  <a href="#features">Features</a> ·
  <a href="#getting-started">Getting started</a> ·
  <a href="docs/ARCHITECTURE.md">Architecture</a> ·
  <a href="docs/SECURITY.md">Security</a> ·
  <a href="SPEC.md">Design spec</a>
</p>

---

## Features

| | |
|---|---|
| **Library** | Real device media through MediaStore, folders, playlists, search, history and Recycle Bin |
| **Video player** | Swipe for brightness, volume and seek, double-tap skip, speed control, AB repeat, bookmarks, PiP |
| **Tracks and subtitles** | Audio track picker, external `.srt` / `.vtt` / `.ass`, subtitle style and delay |
| **Extra player tools** | Screenshot, mirror mode, night mode, VR side-by-side, stats overlay |
| **Music** | Background playback, queue, equalizer and bass boost, sleep timer |
| **Convert and cut** | Save a video's audio as `.m4a`, trim clips without re-encoding |
| **Private Vault** | PIN or fingerprint lock, decoy PIN, AES-256-GCM encrypted copies ([limits](docs/SECURITY.md#private-vault)) |
| **Wi-Fi Drop** | Send and receive files from a browser on the same network ([read first](docs/SECURITY.md#wi-fi-drop)) |
| **Network** | Play HTTP / HTTPS / HLS links and SMB shares |

## Tech stack

- **Language:** Kotlin, Coroutines and Flow
- **UI:** Jetpack Compose, Material 3, bundled Inter font
- **Playback:** AndroidX Media3 (ExoPlayer, MediaSession), Jellyfin FFmpeg audio decoder
- **Data:** Room, Coil for thumbnails
- **Network:** SMBJ for SMB, ZXing for the Wi-Fi Drop QR code
- **SDK:** min 26, target and compile 35

## Getting started

You need JDK 17 and the Android SDK (API 35).

```bash
git clone https://github.com/kumarritik2250m-creator/XPlay.git
cd XPlay
chmod +x gradlew
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

**No local setup?** Open **Actions → Build Debug APK** and download the `XPlay-debug.apk` artifact. It is kept for 30 days.

## Project layout

```
app/src/main/java/com/xplay/media/
  data/        MediaStore scanner, Room database, repository, Vault
  playback/    Audio service, equalizer, sleep timer, extractor, trimmer
  network/     Wi-Fi Drop server, SMB client
  ui/          Home, detail, player, music, vault, me, settings, theme
design_refs/   Design reference images
.github/       APK build workflow
```

## License

No license file is included yet. The bundled FFmpeg decoder is GPL-licensed, so check its terms before distributing the app.
