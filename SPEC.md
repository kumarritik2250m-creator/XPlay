# XPlay — Product, Design & Architecture Specification

> **Status:** Setup complete — awaiting approval before Milestone 1 implementation.  
> **Repository:** `kumarritik2250m-creator/XPlay`  
> **Rule:** ZERO mock, dummy, sample, or hardcoded videos/audio files anywhere in the app. Every item displayed in XPlay comes strictly from the device's real `MediaStore` or the user's encrypted Private Vault.

---

## 1. Installed Design & Motion Skills

Stored locally under `.agent/skills/` for consistent craft during implementation and review:

| Skill | Path | Source | Purpose |
| :--- | :--- | :--- | :--- |
| `emil-design-eng` | `.agent/skills/emil-design-eng/SKILL.md` | `emilkowalski/skills` | Motion curves, spring physics, press states, gesture continuity, and micro-interaction craft. |
| `critique` | `.agent/skills/critique/SKILL.md` | `pbakaus/impeccable` (`reference/critique.md`, `critique-rubric.md`, `android.md`) | Objective visual/UX review against `SPEC.md` and `design_refs/` during M2 and M5. |
| `polish` | `.agent/skills/polish/SKILL.md` | `pbakaus/impeccable` (`reference/polish.md`, `android.md`) | Final alignment, spacing, contrast, state completeness, and interaction refinement in M5. |

---

## 2. Tech Stack

- **Platform:** Native Android (`minSdk 26`, `targetSdk 35`, `compileSdk 35`)
- **Language:** Kotlin (Coroutines + Flow)
- **UI Framework:** Jetpack Compose + Material 3 (custom obsidian dark theme overriding surface/accent tokens; edge-to-edge WindowInsets, predictive Back support, `>= 48×48 dp` touch targets)
- **Media Engine:** AndroidX Media3 (ExoPlayer + `MediaSessionService` + `MediaController` + Transformer/Muxer for local audio extraction where supported)
- **Local Persistence:** Room DB (playback resume positions, duration/watch-progress ratios, folder metadata cache, play counts, Music playlists, Sleep Timer prefs, Vault index)
- **Image/Thumbnail Loading:** Coil (`coil-compose` + `coil-video`) for real local video frame extraction and album art
- **Security (Vault):** Encrypted local storage inside app-private directory + Android Keystore-backed key & salted SHA-256/PBKDF2 PIN hash (plus optional BiometricPrompt later)
- **CI/CD:** GitHub Actions (`.github/workflows/build-debug-apk.yml`) compiling and uploading `XPlay-debug.apk` on every push

---

## 3. Reference Screenshot Analysis (`design_refs/`)

All three user-provided screenshots are archived in `design_refs/` and define XPlay's visual contract:

| File | Original Frame Analysis | Role in XPlay |
| :--- | :--- | :--- |
| [`design_refs/01_hero_reel.png`](design_refs/01_hero_reel.png) | Full-bleed dark obsidian card with upper ~58% edge-to-edge cinematic preview frame, smooth dark bottom gradient scrim melting into `#0A0A0C`, red eyebrow (`Netflix series`), bold white title, compact translucent metadata pills (`TV MA`, `HD`, `CC Subtitles`, `Audio description`), 2-line muted summary, wide pure white `#FFFFFF` `Play  S7 Episode 1` pill button with black icon/text, and 2 circular translucent glass icon buttons (download, `+`) in the thumb zone. | **Primary Home / Hero Reel state** (full-screen vertical discovery & quick-resume view for the user's real latest/continue-watching local videos). |
| [`design_refs/02_swipe_blur_sheet.png`](design_refs/02_swipe_blur_sheet.png) | Refined swipe-up detail sheet with dynamic blurred backdrop derived from the playing media frame, top-left circular `X` close button, top-right circular Share button, top-left rounded mini-player thumbnail with bottom white progress bar, animated red equalizer + `Trailer playing` status label, title + pills, wide white `Play` pill + 2 circular glass buttons, **ONE consolidated dark glass metadata card** (`1px rgba(255,255,255,0.12)` border) containing description + 2-column metadata grid (`Starring` / `Created by`), **3 red-underline tabs** (`Episodes`, `More Like This`, `Trailers & More`), left section title + **right-side dropdown pill** (`Season 7 v`), and **horizontal swipeable 16:9 cards** with rounded corners, top-right circular icon, `#E50914` bottom watch-progress bars, title, and muted subtitle. | **Canonical Expanded Sheet state** (layout blueprint for the Swipe-Up Blurred Mini-Player Sheet, Glass Card, 3 tabs `Videos` / `Music` / `Vault`, folder dropdown pill, and horizontal 16:9 carousel). |
| [`design_refs/03_horizontal_row.png`](design_refs/03_horizontal_row.png) | Earlier/zoomed mid-scroll comparison frame showing the same upper blurred backdrop, mini-player, white `Play` pill, 2 circular glass buttons, single consolidated glass card, and 3 red-underline tabs above a compact dropdown (`Season 7 v`), info button, and vertical episode row with centered play icon overlay. | **Secondary reference** confirming sticky tab/dropdown density, glass card border contrast, and single-row media metadata hierarchy. XPlay intentionally implements the **refined horizontal 16:9 carousel + right-side dropdown pill** from `02_swipe_blur_sheet.png` rather than the simple vertical list row. |

---

## 4. Strict Visual Tokens

### 4.1 Color Tokens

| Token | Value | Usage |
| :--- | :--- | :--- |
| `CanvasObsidian` | `#0A0A0C` | Primary app background, bottom scrim destination, tab sheet floor. |
| `SurfaceGlass` | `rgba(20, 20, 24, 0.64)` | Consolidated metadata card fill over blurred backdrop. |
| `SurfaceGlassControl` | `rgba(255, 255, 255, 0.12)` | Circular translucent glass buttons (`X`, Share, thumb-zone actions), pill dropdowns, metadata chips. |
| `BorderGlass` | `1px solid rgba(255, 255, 255, 0.12)` | **Required** hairline border on the ONE consolidated metadata glass card and subtle control rings. |
| `DividerSubtle` | `rgba(255, 255, 255, 0.08)` | Thin horizontal rule beneath the 3-tab bar. |
| `AccentRed` | `#E50914` | Hero eyebrow label, equalizer bars, active tab underline, 16:9 card watch-progress bar fill. |
| `PrimaryWhite` | `#FFFFFF` | Wide Play/Resume pill fill, primary titles, active tab text, mini-player progress bar fill, primary icons. |
| `OnPrimaryBlack` | `#0A0A0C` | Play/Resume pill label & play icon text. |
| `TextSecondary` | `#B3B3B8` | Short summaries, metadata pill labels, secondary Play pill hint. |
| `TextMuted` | `#8E8E93` | Inactive tab labels, card durations/metadata, column headers inside glass card. |
| `ProgressTrack` | `rgba(255, 255, 255, 0.20)` | Unfilled track beneath `#E50914` progress bars and white mini-player progress bar. |

### 4.2 Scrim & Blur Rules

- **Hero Bottom Scrim:** Multi-stop vertical gradient over the bottom 45–55% of the full-bleed preview: `Color.Transparent (0%)` → `rgba(10,10,12,0.52) (45%)` → `rgba(10,10,12,0.92) (82%)` → `#0A0A0C (100%)`.
- **Swipe-Up Blurred Backdrop:** Render the active video's real thumbnail/frame behind the top half of the sheet with `RenderEffect` / Compose `Modifier.blur(radius = 36.dp)` (plus graceful downscaled bitmap blur fallback on Android 8–11 / API 26–30 where `Modifier.blur` is unsupported) and a vertical dark vignette fading seamlessly into solid `#0A0A0C`.

### 4.3 Geometry, Spacing & Typography

- **Corner Radii:**
  - Play/Resume pill & folder dropdown pill: `RoundedCornerShape(999.dp)` (full capsule).
  - Circular glass buttons: `CircleShape`, `44.dp` visual diameter (minimum `48.dp` clickable touch target).
  - Consolidated glass metadata card: `RoundedCornerShape(16.dp)`.
  - Top-left mini-player preview: `RoundedCornerShape(12.dp)` (portrait/4:5 ~`96×116.dp`, slim white progress bar inset along bottom edge).
  - Horizontal 16:9 media cards: `RoundedCornerShape(12.dp)` with flush `3.dp` `#E50914` bottom progress bar.
  - Metadata badge pills: `RoundedCornerShape(6.dp)`.
- **Glass Card Rule:** **EXACTLY ONE** consolidated dark glass metadata card per expanded sheet — never scatter metadata into multiple stacked boxed cards.
  - Upper block: real local summary line (filename, folder, duration, codec/container facts — zero fabricated text).
  - Lower 2-column grid: **Left (`Details`)**: Resolution / Format / File Size; **Right (`Audio & Folder`)**: Folder name / Audio & Subtitle tracks / Last Played.
- **Tab Bar Contract:**
  - Exactly **3 tabs**: `Videos` | `Music` | `Vault`.
  - Active tab uses crisp `#FFFFFF` SemiBold label + `2.5.dp` `#E50914` rounded underline indicator directly beneath the text.
  - Below tab bar: left-aligned bold section title + right-aligned capsule folder dropdown pill (e.g., `All Folders v`, `Camera v`, `Downloads v`).
- **Horizontal Card Row (`LazyRow`):**
  - Strict `16:9` aspect ratio (`~168.dp` width so 2 cards + a clear peek of card 3 are visible on standard phone widths).
  - Top-right translucent quick-action circle icon overlay (e.g., Video-to-MP3 / options / Vault lock icon).
  - Bottom-edge `#E50914` progress bar bound to live Room DB playback progress (`lastPositionMs / durationMs`).
  - Below thumbnail: 1-line white title (`ellipsis`) + 1-line muted subtitle (`duration • resolution` or `artist • duration`).
- **Typography (System Roboto via Compose `sp` scale):**
  - Hero Title: `30.sp`, Bold, tight `-0.5.sp` letter spacing.
  - Sheet Title: `22.sp`, Bold.
  - Eyebrow / Equalizer Status: `12.sp`, SemiBold.
  - Section Header: `18.sp`, Bold.
  - Play Pill Label: `15.sp`, Bold (`#0A0A0C`) + optional `14.sp` Medium (`#6E6E73`).
  - Tabs / Card Title: `14.sp`, SemiBold/Medium.
  - Badges / Subtitles: `11–12.sp`, Medium/Regular.

### 4.4 Motion & Interaction Language (`emil-design-eng`)

- **Hero ↔ Swipe-Up Sheet:** Shared-element-inspired continuous drag/spring transition (`spring(dampingRatio = 0.85f, stiffness = 360f)`): dragging up smoothly scales/docks the hero preview into the top-left rounded mini-player, crossfades in the blurred backdrop, fades out the hero scrim text, and settles the Play pill + glass card + tabs into place. Velocity-aware snap open/close + predictive Back support.
- **Press States:** Subtle crisp scale-down (`0.96f` on Play pill and circular glass buttons, `0.98f` on 16:9 cards) with immediate tactile release.
- **Tab Indicator:** Smooth spring slide & width morph of the `#E50914` underline across `Videos`, `Music`, and `Vault`.
- **Equalizer Indicator:** Lightweight 3-bar `#E50914` animated level indicator running only while preview/audio is actively playing (respects system `ANIMATOR_DURATION_SCALE` / reduced motion).
- **Interrupted Gestures:** Every sheet drag, seek drag, and tab switch is fully interruptible without jank or snapping back to zero.

---

## 5. Full PLAYit Feature Mapping

| Feature | Implementation Detail | Real Data Source |
| :--- | :--- | :--- |
| **Real Local MediaStore Scan** | Runtime permission handling (`READ_MEDIA_VIDEO` + `READ_MEDIA_AUDIO` on API 33+, `READ_EXTERNAL_STORAGE` on API 26–32). `ContentResolver` queries sorted by `DATE_MODIFIED DESC`, grouping videos by `BUCKET_DISPLAY_NAME` (folder). Pull-to-refresh & `ContentObserver` sync. **Zero mock data.** | Device `MediaStore.Video` & `MediaStore.Audio` |
| **Auto-Resume** | Periodic throttled position saves (and on pause/stop/exit) to Room DB. Hero Reel & cards reflect real resume timestamp (`Resume  04:12 left`) and `#E50914` progress bar. Marks watched when `>= 95%`. | Room `PlaybackProgressEntity` |
| **Hero Reel + Swipe-Up Sheet** | Vertical pager over real local videos with muted inline Media3 preview (auto-paused when scrolled off-screen or sheet closed). Swipe up anywhere on the hero or tap metadata to reveal the blurred mini-player sheet. | `MediaStore` + Room + Media3 |
| **Full-Screen Gesture Player** | Dedicated landscape/auto-rotate Media3 ExoPlayer surface: **left-side vertical drag** = brightness overlay, **right-side vertical drag** = volume overlay, **horizontal drag** = frame-accurate seek with preview timestamp delta, **double-tap left/right** = ±10s skip with ripple cue, **single-tap** = toggle chrome. | Media3 ExoPlayer |
| **Playback Speed** | `0.5x`, `0.75x`, `1.0x`, `1.25x`, `1.5x`, `1.75x`, `2.0x` selector pill/sheet + press-and-hold `2.0x` boost. Persisted per-session or optionally per-video. | ExoPlayer `PlaybackParameters` |
| **Zoom / Aspect Ratio** | Cycle / select `Fit`, `Fill` (Crop), `Stretch`, `16:9`, `4:3` plus pinch-to-zoom & pan inside `PlayerView` / Compose gesture layer. | Media3 `AspectRatioFrameLayout` / transform |
| **Dual Audio & Subtitle Tracks** | Track picker sheet reading actual embedded `C.TRACK_TYPE_AUDIO` and `C.TRACK_TYPE_TEXT` tracks via Media3 `Tracks`. Supports loading external local `.srt` / `.vtt` / `.ass` subtitle files via SAF `ACTION_OPEN_DOCUMENT`. | Media3 `TrackSelectionOverride` |
| **Screen Lock** | Lock toggle hides controls & disables seek/brightness/volume gestures until user taps the translucent floating unlock pill. | Player UI state |
| **Picture-in-Picture (PiP)** | Native Android `enterPictureInPictureMode` with `Rational` matching video aspect ratio, `RemoteAction` play/pause/skip buttons, and automatic entry option on Home/App-switch when enabled. | Android PiP API + Media3 |
| **Background Audio Service** | Foreground `MediaSessionService` (`FOREGROUND_SERVICE_MEDIA_PLAYBACK`) with persistent rich notification controls, lock-screen metadata/artwork, audio focus handling, headphone-disconnect pause, and seamless video→audio-only background mode. | AndroidX Media3 `MediaSessionService` |
| **Music Tab & Sleep Timer** | Real local `MediaStore.Audio` library under the `Music` tab with folder/artist/album dropdown filter, horizontal cards/list, now-playing mini bar synced with `MediaSessionService`, and Sleep Timer presets (`15m`, `30m`, `45m`, `60m`, `End of track`, `Off`) with live countdown badge. | `MediaStore.Audio` + Room + `MediaSessionService` |
| **One-Tap Video-to-MP3 Extraction** | Triggered from the circular thumb-zone action button or 16:9 card quick-action icon. Runs in a background coroutine/service with progress notification and saves real extracted audio into `Music/XPlay/`. Uses AndroidX Media3 Transformer / FFmpeg-free native `MediaExtractor` + `MediaMuxer` (outputs `.m4a`/AAC natively where MP3 encoder isn't built in, or LAME/FFmpeg encoder if bundled — exact codec choice locked cleanly during M5 so APK stays fast & reliable). | Real local video URI → device `Music/XPlay/` |
| **PIN-Locked Private Vault** | Under the `Vault` tab: first-time 4–6 digit PIN setup (hashed with salt + Android Keystore protection). Files moved into the Vault are copied/encrypted into app-private storage (removed from public `MediaStore` visibility with user confirmation), invisible to other apps, viewable exclusively inside XPlay after PIN unlock, and restorable back to public storage anytime. Auto-locks on background/screen-off. | App-private encrypted storage + Room `VaultItemEntity` |

---

## 6. Empty, Loading & Permission States

Because XPlay prohibits mock/dummy content:
- **Permission Needed State:** Dark obsidian full-screen card explaining why local storage media permission is needed, with a pure white `#FFFFFF` `Allow Access` pill button (and graceful Settings deep-link if permanently denied).
- **Empty Library State:** Clean obsidian empty state with subtle icon, concise message (e.g., `"No local videos found on this device"`), and a `Refresh Scan` pill button.
- **Vault Locked State:** Dark frosted PIN keypad modal over `#0A0A0C` with crisp haptic-feeling dots and subtle shake animation on wrong PIN.
- **Corrupt / Unsupported File State:** Inline non-blocking error banner/snackbar offering `Open externally` or `Skip to next` without crashing.

---

## 7. 5-Milestone Implementation Plan

### Milestone 1 (M1) — Project Scaffold, CI Build, MediaStore Scanner & Room DB
- Initialize native Android Gradle Kotlin DSL project (`app/`, version catalog `libs.versions.toml`, Kotlin, Jetpack Compose BOM, Material 3, Media3, Room, Coil).
- Add `.github/workflows/build-debug-apk.yml` that builds the debug APK on every push and uploads `XPlay-debug.apk` as a workflow artifact.
- Implement runtime media permission flow, real `MediaStore` Video & Audio scanners with folder grouping (`BUCKET_DISPLAY_NAME`), and `ContentObserver` auto-sync.
- Implement Room DB schema & DAOs (`MediaMetadata`, `PlaybackProgress`, `VaultItem`, `UserPrefs`) with zero mock data.
- **Exit Criteria:** Clean green GitHub Actions build producing `XPlay-debug.apk`; scanner reads real device folders & media into StateFlow.

### Milestone 2 (M2) — Exact Reference UI (Hero Reel → Swipe-Up Blurred Sheet → Horizontal Cards)
- Implement strict visual tokens from Section 4 (`#0A0A0C`, `#E50914`, `#FFFFFF`, `1px rgba(255,255,255,0.12)` glass border).
- Build Hero Reel screen matching `design_refs/01_hero_reel.png` (full-bleed muted Media3 preview, dark bottom scrim, red eyebrow, title, real metadata pills, summary, wide white Play/Resume pill, 2 circular glass buttons).
- Build continuous drag/spring Swipe-Up Blurred Mini-Player Sheet matching `design_refs/02_swipe_blur_sheet.png` (dynamic blurred backdrop with API 26–30 fallback, top-left `X`, top-right Share, mini-player + white progress bar, animated equalizer status, Play pill, ONE consolidated glass metadata card, 3 red-underline tabs `Videos` | `Music` | `Vault`, right-side folder dropdown pill, horizontal 16:9 `LazyRow` cards with `#E50914` progress bars).
- Apply `.agent/skills/emil-design-eng/SKILL.md` for gesture continuity, springs, and press feedback.
- Run `.agent/skills/critique/SKILL.md` review pass comparing Compose implementation against all 3 reference screenshots.
- **Exit Criteria:** Visual & interaction parity with `design_refs/`, zero mock data, green CI APK.

### Milestone 3 (M3) — Full-Screen PLAYit Gesture Video Player
- Build full-screen Media3 ExoPlayer screen with auto-rotate/landscape toggle and edge-to-edge immersive mode.
- Implement gesture zones: left vertical brightness, right vertical volume, horizontal seek with delta overlay, double-tap ±10s, pinch-to-zoom, single-tap chrome toggle.
- Add playback speed (`0.5x–2.0x` + hold `2.0x`), aspect ratio/zoom modes (`Fit`/`Fill`/`Stretch`/`16:9`/`4:3`), dual audio & embedded/external `.srt`/`.vtt` subtitle track selector, screen lock button, and Room DB auto-resume persistence.
- **Exit Criteria:** Smooth hardware-decoded playback of local videos with all gestures, tracks, lock, and resume verified.

### Milestone 4 (M4) — Floating PiP, Background Audio Service, Music Tab & Sleep Timer
- Implement native Android Picture-in-Picture with aspect-ratio-matched `Rational` and `RemoteAction` controls.
- Build foreground `MediaSessionService` with media notification controls, artwork, audio focus, Bluetooth/headphone unplug pause, and "Play as Audio" background toggle from video player.
- Populate `Music` tab with real `MediaStore.Audio` library, folder/artist filter dropdown, synchronized mini-player state, and Sleep Timer (`15m`, `30m`, `45m`, `60m`, `End of track`, `Off`) with countdown UI.
- **Exit Criteria:** Video transitions cleanly to PiP and background audio; Music tab plays real audio files and honors Sleep Timer.

### Milestone 5 (M5) — Video-to-MP3 Extractor, PIN Private Vault & Final Critique/Polish
- Implement one-tap audio extraction from local videos into `Music/XPlay/` with progress notification & media scan registration.
- Implement PIN-locked `Vault` tab (PIN setup/change/verify, encrypted app-private storage, hide/restore real files with clear confirmation, auto-lock on background).
- Execute final `.agent/skills/critique/SKILL.md` and `.agent/skills/polish/SKILL.md` pass across every screen, state (empty, permission, loading, error, locked), touch target, contrast ratio, and animation curve.
- **Exit Criteria:** Full feature set complete, zero mock data, polished UX, final green `XPlay-debug.apk` on GitHub Actions.

---

## 8. Folder Structure Preview (Starting M1)

```text
XPlay/
├── .agent/skills/
│   ├── emil-design-eng/
│   ├── critique/
│   └── polish/
├── .github/workflows/
│   └── build-debug-apk.yml        # Added in M1
├── design_refs/
│   ├── 01_hero_reel.png
│   ├── 02_swipe_blur_sheet.png
│   └── 03_horizontal_row.png
├── SPEC.md
└── app/                           # Created in M1
    └── src/main/java/.../xplay/
        ├── data/                  # MediaStore scanner, Room DB, Vault crypto
        ├── playback/              # Media3 player manager, MediaSessionService, Extractor
        ├── ui/
        │   ├── theme/             # Strict visual tokens
        │   ├── home/              # Hero Reel + Swipe-Up Blurred Sheet
        │   ├── player/            # Full-screen gesture player + PiP
        │   ├── music/             # Music tab + Sleep Timer
        │   └── vault/             # PIN lock + Vault browser
        └── MainActivity.kt
```
