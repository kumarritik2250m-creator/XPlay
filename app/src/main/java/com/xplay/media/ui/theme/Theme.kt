package com.xplay.media.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle

private val XPlayDarkColorScheme = darkColorScheme(
    primary = PrimaryWhite,
    onPrimary = OnPrimaryBlack,
    secondary = AccentRed,
    onSecondary = PrimaryWhite,
    background = CanvasHome,
    onBackground = PrimaryWhite,
    surface = CanvasDetail,
    onSurface = PrimaryWhite,
    surfaceVariant = SurfaceGlass,
    onSurfaceVariant = TextSecondary,
    outline = BorderGlass,
)

@Composable
fun XPlayTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = XPlayDarkColorScheme,
        typography = XPlayTypography,
    ) {
        ProvideTextStyle(
            value = TextStyle(
                fontFamily = InterFontFamily,
                color = PrimaryWhite,
            ),
            content = content,
        )
    }
}
