package com.xplay.media.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily

@Immutable
data class XPlayDynamicTokens(
    val canvas: Color = CanvasHome,
    val accent: Color = AccentRed,
    val isCompact: Boolean = false,
    val appFontFamily: FontFamily = FontFamily.Default,
)

val LocalXPlayTokens = staticCompositionLocalOf { XPlayDynamicTokens() }

fun resolveCanvasColor(surfaceMode: String): Color = when (surfaceMode.uppercase()) {
    "OBSIDIAN" -> CanvasObsidian
    else -> CanvasHome
}

fun resolveAccentColor(accentKey: String): Color = when (accentKey.uppercase()) {
    "AMBER" -> AccentAmber
    "EMERALD" -> AccentEmerald
    "ICE_BLUE" -> AccentIceBlue
    else -> AccentRed
}

object XPlayThemeValues {
    val tokens: XPlayDynamicTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalXPlayTokens.current
}

@Composable
fun XPlayTheme(
    surfaceMode: String = "PITCH_BLACK",
    accentKey: String = "CRIMSON",
    listDensity: String = "COMFORTABLE",
    appFontMode: String = "SYSTEM",
    content: @Composable () -> Unit,
) {
    val canvas = resolveCanvasColor(surfaceMode)
    val accent = resolveAccentColor(accentKey)
    val isCompact = listDensity.equals("COMPACT", ignoreCase = true)
    val activeFontFamily = resolveAppFontFamily(appFontMode)
    val activeTypography = buildXPlayTypography(activeFontFamily)
    val tokens = XPlayDynamicTokens(
        canvas = canvas,
        accent = accent,
        isCompact = isCompact,
        appFontFamily = activeFontFamily,
    )

    val colorScheme = darkColorScheme(
        primary = PrimaryWhite,
        onPrimary = OnPrimaryBlack,
        secondary = accent,
        onSecondary = PrimaryWhite,
        background = canvas,
        onBackground = PrimaryWhite,
        surface = MatteSurface,
        onSurface = PrimaryWhite,
        surfaceVariant = SurfaceGlass,
        onSurfaceVariant = TextSecondary,
        outline = MatteHairline,
    )

    CompositionLocalProvider(LocalXPlayTokens provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = activeTypography,
        ) {
            ProvideTextStyle(
                value = TextStyle(
                    fontFamily = activeFontFamily,
                    color = PrimaryWhite,
                ),
                content = content,
            )
        }
    }
}
