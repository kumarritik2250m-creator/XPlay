# XPlay — Product, Design & Architecture Specification

> **Status:** Production M5 + Matte OLED Dark UI lock (`00`–`07`). Zero mock data, zero placeholders, zero dead buttons.  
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
- **UI Framework:** Jetpack Compose + Material 3 (custom obsidian dark theme overriding surface/accent tokens; bundled static Inter TTFs; edge-to-edge WindowInsets, predictive Back support, `>= 48×48 dp` touch targets)
- **Media Engine:** AndroidX Media3 (ExoPlayer + FFmpeg audio decoder + `MediaSessionService` + `MediaController`) + `MediaExtractor`/`MediaMuxer` for Video-to-M4A/Audio extraction + `android.media.audiofx.Equalizer`/`BassBoost`
- **Local Persistence:** Room DB v3 (media metadata cache, playback resume positions & history, playlists, Recycle Bin soft-delete `TrashItemEntity`, encrypted `VaultItemEntity` index, full `UserPrefsEntity`)
- **Image/Thumbnail Loading:** Coil (`coil-compose` + `coil-video`) for real local video frame extraction, 2×2 folder mosaics, and album art
- **Security (Vault):** Android Keystore AES-256-GCM encryption into app-private `filesDir/vault/` + salted PBKDF2-HMAC-SHA256 PIN hash stored in Room `UserPrefs`
- **CI/CD:** GitHub Actions (`.github/workflows/build-debug-apk.yml`) compiling and uploading `XPlay-debug.apk` on every push

---

## 3. Reference Screenshot Architecture (`design_refs/`)

All eight user-provided screenshots are archived in `design_refs/`. They split strictly into **four distinct surfaces**:

1. **Home Screen (Primary App Entry / `Videos` tab):** `00_home_screen.png`
2. **Video Preview & Swipe-Up Mini-Player Detail Sheet Flow:** `01_hero_reel.png`, `02_swipe_blur_sheet.png`, `03_horizontal_row.png`
3. **Music Screen (`Music` tab):** `04_music_screen.png` (content above the universal flat matte bottom bar)
4. **Matte OLED Dark `Me`, `Settings` Hub, `Video` Settings & Universal Flat Bottom Bar:** `05_me_screen.png`, `06_settings_hub.png`, `07_video_settings.png`

| File | Original Frame Analysis | Strict Role in XPlay |
| :--- | :--- | :--- |
| [`design_refs/00_home_screen.png`](design_refs/00_home_screen.png) | Strict Matte OLED Dark `#09090B` Home Screen (NO glassmorphism/blur): top bar with white `XPlay•` left + borderless Search & Folder icons right over `1.dp #1C1C22` hairline; `#141418` (`16.dp` radius, `#1C1C22` border) Featured Hero Card with upper sharp 16:9 thumbnail + accent bottom progress bar, lower solid `#141418` section (`Continue watching` / `Recently added` accent eyebrow, bold white title, matte `#232329` pills `4K`/`MP4` beside `Folder · Size · Duration`, wide `#FFFFFF` `50.dp` `Resume`/`Play` pill + two `#232329` circles: Headphones MP3 extract & PiP); PLAYit-style tab strip (`Video` active accent text + `2.dp` accent underline, `Folder`, `Playlist`) with right-side Sort (`⇅`) + List/Grid toggle icons; open month-grouped vertical list (`Dec`, `Nov`, ...) directly on `#09090B` (no outer card boxes) with `~44%` rounded 16:9 thumbnail + bottom-right `▶ MM:SS` badge, filename (`maxLines = 2`), `1080p | 48.2 MB`, `#18181E` folder pill, and `⋮` 7-action menu; universal flat matte `#111116` bottom bar. *(Ignore tiny bottom-right diamond watermark.)* | **Finalized Home Screen contract** (`Videos` destination root). |
| [`design_refs/01_hero_reel.png`](design_refs/01_hero_reel.png) | Full-bleed dark obsidian `#0A0A0C` preview card with upper ~58% edge-to-edge cinematic preview frame, smooth dark bottom gradient scrim, red eyebrow, bold white title, compact translucent metadata pills, 2-line muted summary, wide pure white `#FFFFFF` Play/Resume pill button, and 2 circular translucent glass icon buttons in the thumb zone. | **Video Preview Reel state** (strictly inside the Video Detail flow — full-screen vertical preview before swiping up or launching playback). |
| [`design_refs/02_swipe_blur_sheet.png`](design_refs/02_swipe_blur_sheet.png) | Refined swipe-up detail sheet with dynamic blurred backdrop derived from the playing media frame, top-left circular `X` close button, top-right circular Share button, top-left rounded mini-player thumbnail with bottom white progress bar, animated red equalizer + status label, title + pills, wide white `Play` pill + 2 circular glass buttons, **ONE consolidated dark glass metadata card** (`1px rgba(255,255,255,0.12)` border) containing description + 2-column metadata grid, **3 red-underline tabs**, left section title + **right-side dropdown pill**, and **horizontal swipeable 16:9 cards** with `#E50914` bottom watch-progress bars. | **Canonical Swipe-Up Mini-Player Detail Sheet** (strictly inside the Video Detail flow). |
| [`design_refs/03_horizontal_row.png`](design_refs/03_horizontal_row.png) | Mid-scroll / earlier comparison frame confirming sticky tab/dropdown density, glass card border contrast, and single-row media metadata hierarchy. | **Secondary Video Detail reference** (XPlay keeps the refined horizontal 16:9 carousel + right-side dropdown from `02_swipe_blur_sheet.png`). |
| [`design_refs/04_music_screen.png`](design_refs/04_music_screen.png) | Dark `#09090B` Music Screen: top-left `XPlay•` wordmark, top-right Search + Sleep Timer moon-clock circles (compact dark bottom pill badge like `30m` when active); ~36% full-bleed album art hero fading into `#09090B`, tiny 3-bar `#E50914` equalizer + red `Now playing` (`Ready to play` when idle), bold Inter track title, compact outlined dark glass badges (`FLAC`/`MP3`/`M4A`, `Lossless`, `Extracted`), single muted `Artist · Duration · Folder` line, wide `#FFFFFF` pill (`52.dp`, black Play/Pause + stacked `Playing`/`Play` over timestamp) + 2 circular glass buttons (Shuffle + Equalizer); 3 tabs (`Tracks` active + `2.dp` `#E50914` underline, `Artists`, `Albums`) + right-aligned `All Audio ⌄` dropdown pill; vertical track rows (`46.dp`, `10.dp` radius art, title, `Artist · Duration · Format`, right `...` menu) with active row inside a dark glass card (`rgba(255,255,255,0.06)`, `14.dp` radius) + far-left `#E50914` equalizer; opaque `#16161B` mini-player (`1.dp #2A2A32` border) docked `8.dp` above the universal flat matte bottom bar. *(Ignore corner diamond watermark.)* | **Finalized Music Screen contract** (above the universal flat matte bottom bar). |
| [`design_refs/05_me_screen.png`](design_refs/05_me_screen.png) | Strict Matte OLED Dark `#09090B` `Me` tab (NO glass/blur): `XPlay•` left + borderless Rescan & Gear right; `My Library` + `Local` pill + real total GB + `{video} Videos · {audio} Audio · {folder} Folders` + proportional segmented bar (`#E50914` video + `#FFFFFF` audio on `#232329` track); 3×3 flat matte `#141418` (`14.dp` radius) grid (`Downloads`, `MP3 Converter`, `Privacy`, `File Transfer`, `Media Manage`, `Theme`, `History`, `Clean` with live `StatFs` storage ring %, `Playlists`); 4 `#1C1C22` divider-separated rows (`Settings`, `Recycle Bin`, `Help & Feedback`, `About`); **Universal Flat Matte Bottom Navigation Bar** (`#111116` solid fill behind gesture bar, `1.dp #1C1C22` top hairline, NO pill/margins/blur/shadow, `Videos` · `Music` · `Vault` · `Me`, active `#FFFFFF` + `4.dp` `#E50914` dot, inactive `#94949E`). *(Ignore corner diamond watermark.)* | **Finalized `Me` Tab & Universal Bottom Navigation Bar contract across all 4 root tabs.** |
| [`design_refs/06_settings_hub.png`](design_refs/06_settings_hub.png) | Strict Matte OLED Dark `#09090B` Settings Hub: Back arrow + bold `Settings` header; hairline-separated rows (`General`, `Video`, `Audio`, `Downloads`, `Privacy & Vault`, `Storage & Clean`, `About XPlay`) with thin-stroke leading icons, subtitles, and right chevrons. *(Ignore corner diamond watermark.)* | **Finalized Settings Hub contract.** |
| [`design_refs/07_video_settings.png`](design_refs/07_video_settings.png) | Strict Matte OLED Dark `#09090B` Video Settings screen: Back arrow + `Video` header; crimson section labels (`DISPLAY`, `PLAYBACK`), `#E50914` active switches, hairline `#1C1C22` dividers, and working pickers/dialogs for every display and playback option. *(Ignore corner diamond watermark.)* | **Finalized Video Settings contract.** |
| [`design_refs/08_video_player.png`](design_refs/08_video_player.png) | Refined dark smoked-glass Video Player main overlay (`Color(0xBF111116)` + delicate `1.dp` top-lit specular rim, thin white icons, smooth edge scrims): top bar (`Back` + filename left; `CC`, `Headphones`, `Queue`, `⋮ More` right), left vertical (`Mute`, `Lock`), right vertical (`Cut`, `Rotate`), bottom timeline (`MM:SS`, accent track + white thumb + bookmark/A-B markers, `-MM:SS`), bottom row (`Prev`, crisp `#FFFFFF` `Play/Pause`, `Next` left; `{speed}x Speed` pill, `Aspect Ratio`, `PiP` right). *(Ignore corner diamond watermark.)* | **Finalized Video Player Main Overlay contract.** |
| [`design_refs/09_video_player_drawer.png`](design_refs/09_video_player_drawer.png) | Slide-over Right-Side Tools Drawer (`~54%` width in landscape, bottom sheet fallback in portrait, `Color(0xE60D0D12)` + `1.dp #25252E` left border): 4×2 grid (`Audio track`, `Equalizer`, `Cast`, `Share`, `Cut`, `Favorite`, `Bookmark`, `VR`), `PLAY SETTINGS` (`AB Repeat`, `Night mode`, `Mirror mode`, `Timer`), 4-segment `LOOP` bar (`Shuffle` \| `Loop One` \| `Loop All` \| `No Loop`), `BRIGHTNESS` slider, `DECODER` pills (`HW Decoder` vs `SW Decoder`), and `MORE` (`Edit player`, `Tutorials`, `File info`, `Feedback`). *(Ignore corner diamond watermark.)* | **Finalized Video Player Tools Drawer contract.** |

---

## 4. Home Screen Specification (`00_home_screen.png` — Matte OLED Redesign)

The Home Screen is the primary landing screen when `Videos` is selected in the universal edge-to-edge flat matte bottom navigation bar (`#111116`, `1.dp #1C1C22` top divider).

### 4.1 Vertical Layout Anatomy (NO Glassmorphism, NO Blur)

1. **Top Bar (`#09090B` with `1.dp #1C1C22` bottom hairline, respects `statusBarsPadding()`):**
   - **Left:** Bold crisp white **`XPlay`** wordmark with raised active-accent dot (`#E50914` default).
   - **Right:** Two clean borderless thin-stroke white icons (`48×48.dp` touch target): **Search** (instant local search overlay) + **Folder browser** (switches to `Folder` tab).
2. **Matte OLED Featured Hero Card (`#141418`, `16.dp` radius, `1.dp #1C1C22` border):**
   - **Upper 16:9 sharp thumbnail** of the latest Continue Watching (or most recent) local video with a thin accent progress bar along its bottom edge.
   - **Lower solid `#141418` section:** Accent eyebrow (`Continue watching` / `Recently added`), bold white title (`maxLines = 1–2`, ellipsis), compact matte `#232329` pills (`4K`/`1080p`/`HD`, `MP4`/`MKV`) beside muted `Folder · Size · Duration`, and action row:
     - Wide pure white `#FFFFFF` pill (`50.dp` height, black play triangle + stacked bold `#0A0A0C` `Resume`/`Play` over muted `#52525B` timestamp).
     - Two circular solid matte `#232329` icon buttons (`48.dp`): **Headphones** (MP3 extraction) + **Picture-in-Picture** (floating window).
3. **PLAYit-Style Tab & Control Strip (`1.dp #1C1C22` bottom hairline):**
   - **Left:** `Video` (active accent text + centered `2.dp` accent spring underline), `Folder`, `Playlist`.
   - **Right:** Sort icon (`⇅`, bottom sheet: `Date (Newest)`, `Date (Oldest)`, `Name (A–Z)`, `Size (Largest)`, `Duration (Longest)`, persisted) + Layout toggle icon (open vertical list / 2-column grid, persisted).
4. **Open Month-Grouped Video List (`Video` tab default list mode):**
   - Pre-computed on `Dispatchers.Default` by month (`Dec`, `Nov`, ...).
   - Rows sit directly on `#09090B` (no outer card boxes/borders): `~44%` rounded 16:9 thumbnail (`10.dp` radius) with dark bottom-right `▶ MM:SS` badge, crisp white filename (`maxLines = 2`), muted `1080p | 48.2 MB` metadata, compact `#18181E` folder pill at bottom-left, and vertical `⋮` 7-action menu (`Play`, `Extract MP3`, `Add to Playlist`, `Move to Vault`, `Share`, `Details`, `Move to Recycle Bin`).
5. **Universal Flat Matte Bottom Navigation Bar (`#111116`, `1.dp #1C1C22` top hairline):**
   - Edge-to-edge docked bar with `navigationBarsPadding()` inside: `Videos`, `Music`, `Vault`, `Me`. Active tab: `#FFFFFF` icon/label + `4.dp` accent dot. Inactive tabs: `#94949E`.

---

## 5. Video Preview & Swipe-Up Detail Sheet Flow (`01`–`03`)

These three screenshots govern **exclusively** the Video Detail flow launched from Home:

- **Initial Preview State (`01_hero_reel.png`):** Full-bleed `#0A0A0C` canvas, upper ~58% live muted Media3 preview frame, deep gradient bottom scrim, `#E50914` eyebrow, bold title, compact translucent metadata pills, 2-line real metadata summary, wide white `Play` / `Resume` pill + 2 circular glass buttons in the thumb zone. Swipe up anywhere on the preview to morph continuously into the blurred detail sheet.
- **Expanded Swipe-Up Blurred Sheet (`02_swipe_blur_sheet.png`):**
  - Dynamic blurred backdrop from the active video frame (`Modifier.blur(36.dp)` on API 31+, downscaled bitmap blur fallback on API 26–30) + dark vignette fading into `#0A0A0C`.
  - Top bar: top-left circular glass Close (`X`) button + top-right circular glass Share button (`ACTION_SEND`).
  - Header row: top-left rounded mini-player (`~96×116.dp`, `12.dp` radius) with slim white bottom progress bar + animated 3-bar `#E50914` equalizer status label + bold title + metadata badges.
  - Full-width white `Play` / `Resume` pill + 2 circular glass buttons (Extract Audio/MP3 + Move to Vault).
  - **EXACTLY ONE Consolidated Dark Glass Metadata Card** (`16.dp` radius, `rgba(20,20,24,0.64)` fill, **`1px rgba(255,255,255,0.12)`** border): real technical summary above a 2-column grid (**`Details`**: Resolution / Format / File Size; **`Audio & Folder`**: Folder / Audio & Subtitle tracks / Last Played).
  - **3 Red-Underline Tabs** (`Videos` | `Music` | `Vault`) + left section title & **right-side folder dropdown pill**.
  - **Horizontal Swipeable 16:9 Cards (`LazyRow`)** with `#E50914` bottom watch-progress bars (keeping `02_swipe_blur_sheet.png`'s refined carousel over `03_horizontal_row.png`'s earlier simple vertical row).

---

## 6. Strict Visual Tokens

### 6.1 Color Tokens

| Token | Value | Usage |
| :--- | :--- | :--- |
| `CanvasHome` | `#09090B` | Home Screen background & hero bottom fade destination (`00_home_screen.png`). |
| `CanvasDetail` | `#0A0A0C` | Video Preview Reel, Swipe-Up Detail Sheet floor, and modal backdrops (`01`–`03`). |
| `SurfaceGlass` | `rgba(20, 20, 24, 0.64)` | Consolidated metadata card fill over blurred backdrop. |
| `SurfaceGlassDock` | `#101014` at 95% (`0xF2101014`) | Smoked-obsidian shared floating bottom navigation capsule (`04_music_screen.png`). |
| `SurfaceGlassMiniPlayer` | `Color(0xEB141418)` | Floating smoked-glass Music now-playing mini-player bar. |
| `SurfaceTrackActive` | `rgba(255, 255, 255, 0.06)` | Active playing track row glass highlight card on Music tab. |
| `SurfaceGlassSubtle` | `rgba(255, 255, 255, 0.05)` | Frosted-glass Folder mosaic cards on Home Screen. |
| `SurfaceGlassControl` | `rgba(255, 255, 255, 0.10–0.12)` | Circular translucent glass buttons, `All Folders`/`All Audio` pill, hero metadata chips, `...` button. |
| `BorderGlass` | `1px solid rgba(255, 255, 255, 0.12)` | Consolidated metadata card, folder cards. |
| `BorderGlassMiniPlayer` | `1px solid rgba(255, 255, 255, 0.14)` | Floating smoked-glass Music mini-player bar border. |
| `BorderDockSpecular` | `1.dp` vertical gradient `20%` → `9%` white | Top-lit specular hairline border around the floating bottom navigation capsule. |
| `BorderGlassControl` | `1px solid rgba(255, 255, 255, 0.16)` | Top-bar circles, hero action circles, hero metadata badges, dropdown pill. |
| `DividerSubtle` | `rgba(255, 255, 255, 0.08)` | Subtle baseline divider beneath tab bars. |
| `AccentRed` | `#E50914` | `XPlay•` dot, `Continue watching`/`Now playing` label, equalizer bars, `2.dp` active tab underline, watch-progress bars, active dock dot. |
| `PrimaryWhite` | `#FFFFFF` | Wordmark, Play/Resume/Playing pill fill, titles, active tab label/icon, mini-player progress fill. |
| `OnPrimaryBlack` | `#0A0A0C` | Play/Resume pill icon & primary label text. |
| `TextSecondary` | `#B3B3B8` | Summaries, badge text, pill secondary hints. |
| `TextNavInactive` | `#A8A8B3` | Inactive floating dock icons & labels for crisp legibility on obsidian. |
| `TextMuted` | `#8E8E93` | Inactive tabs, `Folder · Size · Time left`, `See all`, card subtitles. |
| `ProgressTrack` | `rgba(255, 255, 255, 0.22)` | Unfilled track beneath `#E50914` and `#FFFFFF` progress bars. |

### 6.2 Corner Radii & Elevation

- Floating bottom nav capsule, Play/Resume pills, dropdown pills: `RoundedCornerShape(999.dp)` (capsule).
- Circular glass buttons (`Search`, `Rescan`, `Headphones`, `PiP`, `X`, `Share`, `...`): `CircleShape` (`>= 48.dp` touch target).
- Consolidated glass metadata card: `RoundedCornerShape(16.dp)`.
- Folder 2×2 mosaic cards: `RoundedCornerShape(14.dp)` (mosaic inner clip `10.dp`, `2.dp` gap).
- Top-left mini-player & 16:9 video cards: `RoundedCornerShape(12.dp)`.
- Hero metadata badges: `RoundedCornerShape(6.dp)`.

### 6.3 Motion & Interaction Language (`emil-design-eng`)

- **Hero → Swipe-Up Detail Sheet:** Continuous drag/spring transition (`spring(dampingRatio = 0.85f, stiffness = 360f)`) morphing the preview into the top-left rounded mini-player with blurred backdrop crossfade and velocity-aware snap + predictive Back.
- **Home Floating Dock:** Stays calmly anchored while content scrolls underneath with `110.dp` bottom padding; switching tabs performs subtle icon crossfade and `#E50914` dot transition.
- **Tab Underlines:** Smooth spring slide & width morph of the `2.dp` `#E50914` indicator across `Recent` / `Folders` / `Playlists` (Home) and `Videos` / `Music` / `Vault` (Detail Sheet).
- **Press States:** Subtle scale-down (`0.96f` pills/circles, `0.98f` video/folder cards) with crisp tactile release.
- **Equalizer Indicator:** Lightweight 3-bar `#E50914` animation running only while media is actively playing (honors system reduced-motion setting).

---

## 7. Full PLAYit Feature Mapping

| Feature | Implementation Detail | Real Data Source |
| :--- | :--- | :--- |
| **Real Local MediaStore Scan** | Runtime permission handling (`READ_MEDIA_VIDEO` + `READ_MEDIA_AUDIO` on API 33+, `READ_EXTERNAL_STORAGE` on API 26–32). `ContentResolver` queries sorted by `DATE_MODIFIED DESC`, grouping videos by `BUCKET_DISPLAY_NAME`. Triggered automatically, via `ContentObserver`, and manually via top-right Folder Rescan icon. **Zero mock data.** | Device `MediaStore.Video` & `MediaStore.Audio` |
| **Auto-Resume** | Periodic throttled position saves (and on pause/stop/exit) to Room DB. Home Hero displays real `Resume` + timestamp + `time left`; 16:9 cards display inset `#E50914` progress bars. Marks watched at `>= 95%`. | Room `PlaybackProgressEntity` |
| **Search & Local Playlists** | Top-right Search icon filters real local videos/folders instantly; `Playlists` tab & `...` quick menu (`Add to Playlist`) manage real user-created playlists in Room DB. | Room `PlaylistEntity` + `MediaStore` |
| **Full-Screen Gesture Player** | Dedicated landscape/auto-rotate Media3 ExoPlayer surface: **left vertical drag** = brightness, **right vertical drag** = volume, **horizontal drag** = seek with preview delta, **double-tap left/right** = ±10s skip, **single-tap** = toggle chrome. | Media3 ExoPlayer |
| **Playback Speed** | `0.5x`–`2.0x` selector + press-and-hold `2.0x` boost. | ExoPlayer `PlaybackParameters` |
| **Zoom / Aspect Ratio** | `Fit`, `Fill` (Crop), `Stretch`, `16:9`, `4:3` + pinch-to-zoom & pan. | Media3 / transform layer |
| **Dual Audio & Subtitle Tracks** | Track picker reading embedded `C.TRACK_TYPE_AUDIO` & `C.TRACK_TYPE_TEXT` tracks + external `.srt`/`.vtt`/`.ass` import via SAF. | Media3 `TrackSelectionOverride` |
| **Screen Lock** | Hides chrome & blocks accidental gestures until unlocked via floating pill. | Player UI state |
| **Picture-in-Picture (PiP)** | Native Android PiP with aspect-ratio `Rational` and `RemoteAction` controls; launchable directly from the Home Hero PiP button or from inside the player. | Android PiP API + Media3 |
| **Background Audio Service** | Foreground `MediaSessionService` (`FOREGROUND_SERVICE_MEDIA_PLAYBACK`) with rich notification controls, lock-screen metadata/art, audio focus, unplug pause, and direct launch from Home Hero Headphones button. | AndroidX Media3 `MediaSessionService` |
| **Music Tab & Sleep Timer** | Accessible via the floating dock's `Music` destination. Real `MediaStore.Audio` library, artist/folder filter, synced mini-player, and Sleep Timer (`15m`, `30m`, `45m`, `60m`, `End of track`, `Off`) with live countdown badge. | `MediaStore.Audio` + Room + `MediaSessionService` |
| **One-Tap Video-to-MP3 Extraction** | Triggered from the 16:9 card `...` quick menu (`MP4-to-MP3`) or Detail Sheet circular action button. Background extraction saves real audio into `Music/XPlay/` with progress notification and media scan registration (native `MediaExtractor`/`MediaMuxer` `.m4a`/AAC or bundled encoder). | Real local video URI → `Music/XPlay/` |
| **PIN-Locked Private Vault** | Accessible via the floating dock's `Vault` destination or `...` → `Move to Vault`. 4–6 digit PIN (salted hash + Keystore), encrypted app-private file storage removed from public `MediaStore` visibility with confirmation, restorable anytime, auto-locks on background. | App-private encrypted storage + Room `VaultItemEntity` |
| **Settings Tab** | Accessible via the floating dock's `Settings` destination: playback defaults (auto-resume, default speed, hardware/software decoding preference), PiP auto-enter toggle, Vault PIN management, rescan/cache clear, and app info. | DataStore / Room `UserPrefs` |

---

## 8. Empty, Loading & Permission States

- **Permission Needed State:** Dark `#09090B` full-screen prompt explaining local media permission with a white `#FFFFFF` `Allow Access` pill (plus Settings deep-link if permanently denied).
- **Empty Library State:** Obsidian empty state showing `"No local videos found on this device"` + `Refresh Scan` pill (never fake sample videos).
- **Vault Locked State:** Dark frosted PIN keypad modal over `#09090B` with subtle shake on invalid PIN.
- **Unsupported / Missing File State:** Non-blocking inline snackbar offering `Open externally` or `Remove from list`.

---

## 9. 5-Milestone Implementation Plan

### Milestone 1 (M1) — Project Scaffold, CI Build, MediaStore Scanner & Room DB
- Initialize native Android Gradle Kotlin DSL project (`app/`, `libs.versions.toml`, Kotlin, Jetpack Compose BOM, Material 3, Media3, Room, Coil).
- Add `.github/workflows/build-debug-apk.yml` that builds and uploads `XPlay-debug.apk` on every push.
- Implement runtime media permission flow, real `MediaStore` Video & Audio scanners with folder grouping (`BUCKET_DISPLAY_NAME`), size aggregation (`X videos · Y GB`), and `ContentObserver` + manual rescan support.
- Implement Room DB schema & DAOs (`MediaMetadata`, `PlaybackProgress`, `Playlist`, `VaultItem`, `UserPrefs`) with zero mock data.
- **Exit Criteria:** Green GitHub Actions build producing `XPlay-debug.apk`; scanner reads real device folders & media into `StateFlow`.

### Milestone 2 (M2) — Exact Reference UI (Home Screen + Video Preview / Swipe-Up Detail Sheet)
- Implement strict visual tokens (`#09090B`, `#0A0A0C`, `#E50914`, `#FFFFFF`, `1px rgba(255,255,255,0.12)` glass border).
- Build **Home Screen** matching `design_refs/00_home_screen.png`: `XPlay•` top bar with Search + Rescan circles, ~44% hero with stacked `Resume`/timestamp pill + Headphones + PiP buttons, `Recent`/`Folders`/`Playlists` tabs + `All Folders ⌄` pill, horizontal 16:9 cards with `...` quick menu & inset red progress bars, `Folders` 2×2 mosaic card row, and floating bottom navigation capsule (`Videos`, `Music`, `Vault`, `Settings`) with `110.dp` bottom scroll padding.
- Build **Video Preview & Swipe-Up Blurred Mini-Player Detail Sheet** matching `design_refs/01_hero_reel.png` and `02_swipe_blur_sheet.png` (continuous drag/spring transition, blurred backdrop with API 26–30 fallback, top-left `X` / top-right Share, mini-player + white progress bar, animated equalizer, ONE glass metadata card, 3 red-underline tabs, right-side dropdown pill, horizontal 16:9 cards).
- Apply `emil-design-eng` motion polish and run a `critique` review comparing Compose screens against all 4 reference screenshots.
- **Exit Criteria:** Visual & interaction parity with `design_refs/00`–`03`, zero mock data, green CI APK.

### Milestone 3 (M3) — Full-Screen PLAYit Gesture Video Player
- Build full-screen Media3 ExoPlayer screen with auto-rotate/landscape toggle and edge-to-edge immersive mode.
- Gesture controls: left vertical brightness, right vertical volume, horizontal seek with delta overlay, double-tap ±10s, pinch-to-zoom, single-tap chrome toggle.
- Add speed (`0.5x–2.0x` + hold `2.0x`), aspect ratio/zoom modes, dual audio & embedded/external `.srt`/`.vtt` subtitles, screen lock, and Room DB auto-resume persistence.
- **Exit Criteria:** Smooth hardware-decoded playback with all gestures, tracks, lock, and resume verified.

### Milestone 4 (M4) — Floating PiP, Background Audio Service, Music Tab, Settings & Sleep Timer
- Wire native Android PiP (from player and directly from Home Hero PiP button) with `Rational` and `RemoteAction` controls.
- Build foreground `MediaSessionService` with notification controls, lock-screen art, audio focus, unplug pause, and direct launch from Home Hero Headphones button.
- Complete `Music` tab (real `MediaStore.Audio`, artist/folder filter, synced mini-player, Sleep Timer with countdown badge) and `Settings` tab.
- **Exit Criteria:** Seamless PiP & background audio transitions; Music tab honors Sleep Timer; Settings persists cleanly.

### Milestone 5 (M5) — Video-to-MP3 Extractor, PIN Private Vault & Final Critique/Polish
- Wire `MP4-to-MP3` extraction from the Home card `...` quick menu and Detail Sheet action button into `Music/XPlay/` with progress notification & media scan registration.
- Wire `Move to Vault` and PIN-locked `Vault` tab (PIN setup/verify/change, encrypted app-private storage, hide/restore real files with confirmation, auto-lock on background).
- Run final `.agent/skills/critique/SKILL.md` and `.agent/skills/polish/SKILL.md` pass across every screen, state (empty, permission, loading, error, locked), touch target, contrast ratio, and animation curve.
- **Exit Criteria:** Complete PLAYit feature set, zero mock data, polished UI matching `00`–`03`, final green `XPlay-debug.apk` on GitHub Actions.

---

## 10. Folder Structure Preview (Starting M1)

```text
XPlay/
├── .agent/skills/
│   ├── emil-design-eng/
│   ├── critique/
│   └── polish/
├── .github/workflows/
│   └── build-debug-apk.yml        # Added in M1
├── design_refs/
│   ├── 00_home_screen.png         # Finalized Home Screen (Videos root)
│   ├── 01_hero_reel.png           # Video Detail: Preview Reel
│   ├── 02_swipe_blur_sheet.png    # Video Detail: Swipe-Up Blurred Sheet
│   ├── 03_horizontal_row.png      # Video Detail: Secondary Reference
│   └── 04_music_screen.png        # Finalized Music Screen & Dock
├── SPEC.md
└── app/                           # Created in M1
    └── src/main/java/.../xplay/
        ├── data/                  # MediaStore scanner, Room DB, Vault crypto
        ├── playback/              # Media3 player manager, MediaSessionService, Extractor
        ├── ui/
        │   ├── theme/             # Strict visual tokens (#09090B, #0A0A0C, #E50914)
        │   ├── components/        # Floating nav capsule, glass cards, badges, quick menu
        │   ├── home/              # Home Screen (00_home_screen.png) + Search + Folders/Playlists
        │   ├── detail/            # Video Preview Reel + Swipe-Up Blurred Sheet (01–03)
        │   ├── player/            # Full-screen gesture player + PiP
        │   ├── music/             # Music tab + Sleep Timer
        │   ├── vault/             # PIN lock + Vault browser
        │   └── settings/          # Settings tab
        └── MainActivity.kt
```
