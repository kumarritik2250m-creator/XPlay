package com.xplay.media.ui.theme

import androidx.compose.ui.graphics.Color

// Strict XPlay Visual Tokens (locked in SPEC.md & design_refs/00-07)
val CanvasHome = Color(0xFF09090B)
val CanvasObsidian = Color(0xFF121216)
val CanvasDetail = Color(0xFF0A0A0C)

// Matte OLED Dark Tokens (05_me_screen, 06_settings_hub, 07_video_settings, bottom bar)
val MatteBar = Color(0xFF111116)
val MatteSurface = Color(0xFF141418)
val MatteHairline = Color(0xFF1C1C22)
val MatteTrack = Color(0xFF232329)
val MatteNavInactive = Color(0xFF94949E)

// Glass Tokens (Home Hero, Detail Sheet, Music Hero/Mini-Player)
val SurfaceGlass = Color(0xA3141418)        // rgba(20,20,24,0.64)
val SurfaceGlassDock = Color(0xF2101014)    // legacy ref
val SurfaceGlassMiniPlayer = Color(0xEB141418)
val SurfaceGlassSheet = Color(0xF0121216)
val SurfaceGlassSubtle = Color(0x0DFFFFFF)  // rgba(255,255,255,0.05)
val SurfaceTrackActive = Color(0x0FFFFFFF)  // rgba(255,255,255,0.06)
val SurfaceGlassControl = Color(0x1AFFFFFF) // rgba(255,255,255,0.10)
val SurfaceGlassBadge = Color(0x14FFFFFF)   // rgba(255,255,255,0.08)
val SurfaceGlassOverlay = Color(0x94141418) // rgba(20,20,24,0.58)
val BorderGlass = Color(0x1FFFFFFF)         // rgba(255,255,255,0.12)
val BorderGlassMiniPlayer = Color(0x24FFFFFF)
val BorderGlassControl = Color(0x29FFFFFF)  // rgba(255,255,255,0.16)
val BorderGlassBadge = Color(0x2EFFFFFF)    // rgba(255,255,255,0.18)
val DividerSubtle = Color(0x14FFFFFF)       // rgba(255,255,255,0.08)

// Video Player Smoked-Glass Tokens (08_video_player, 09_video_player_drawer)
val SmokedGlassFill = Color(0xBF111116)     // ~75% obsidian
val SmokedGlassBorderTop = Color(0x38FFFFFF)    // 22% white specular top
val SmokedGlassBorderBottom = Color(0x0FFFFFFF) // 6% white bottom fade
val SmokedDrawerFill = Color(0xE60D0D12)    // 90% deep smoked obsidian
val SmokedDrawerBorder = Color(0xFF25252E)

// Brand & Text Tokens
val AccentRed = Color(0xFFE50914)
val AccentAmber = Color(0xFFF59E0B)
val AccentEmerald = Color(0xFF10B981)
val AccentIceBlue = Color(0xFF38BDF8)
val PrimaryWhite = Color(0xFFFFFFFF)
val OnPrimaryBlack = Color(0xFF0A0A0C)
val OnWhiteMuted = Color(0xFF52525B)
val TextSecondary = Color(0xFFB3B3B8)
val TextMuted = Color(0xFF8E8E93)
val TextMetadata = Color(0xFFA1A1AA)
val ProgressTrack = Color(0x38FFFFFF)       // rgba(255,255,255,0.22)
