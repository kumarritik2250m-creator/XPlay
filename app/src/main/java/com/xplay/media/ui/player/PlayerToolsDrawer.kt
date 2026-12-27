@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.xplay.media.ui.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.BrightnessHigh
import androidx.compose.material.icons.outlined.BrightnessLow
import androidx.compose.material.icons.outlined.Cast
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Feedback
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Nightlight
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.VideoCall
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.xplay.media.data.db.BookmarkEntity
import com.xplay.media.data.db.UserPrefsEntity
import com.xplay.media.data.model.MediaFormatters
import com.xplay.media.data.model.VideoItem
import com.xplay.media.ui.components.pressScale
import com.xplay.media.ui.theme.BorderGlassBadge
import com.xplay.media.ui.theme.MatteHairline
import com.xplay.media.ui.theme.MatteSurface
import com.xplay.media.ui.theme.MatteTrack
import com.xplay.media.ui.theme.OnPrimaryBlack
import com.xplay.media.ui.theme.PrimaryWhite
import com.xplay.media.ui.theme.ProgressTrack
import com.xplay.media.ui.theme.SmokedDrawerBorder
import com.xplay.media.ui.theme.SmokedDrawerFill
import com.xplay.media.ui.theme.SmokedGlassBorderBottom
import com.xplay.media.ui.theme.SmokedGlassBorderTop
import com.xplay.media.ui.theme.SmokedGlassFill
import com.xplay.media.ui.theme.TextMuted
import com.xplay.media.ui.theme.TextSecondary
import com.xplay.media.ui.theme.XPlayThemeValues
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val SmokedSpecularBrush = Brush.verticalGradient(
    colors = listOf(SmokedGlassBorderTop, SmokedGlassBorderBottom),
)

/**
 * Refined dark smoked-glass circular button matching design_refs/08_video_player.png.
 * Deep translucent obsidian fill (#111116 @ 75%) + 1.dp top-lit specular rim.
 */
@Composable
fun SmokedCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    visualSize: Dp = 42.dp,
    iconSize: Dp = 20.dp,
    isActive: Boolean = false,
    activeTint: Color = XPlayThemeValues.tokens.accent,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    val borderBrush = if (isActive) {
        Brush.verticalGradient(listOf(activeTint.copy(alpha = 0.85f), activeTint.copy(alpha = 0.35f)))
    } else {
        SmokedSpecularBrush
    }
    Box(
        modifier = modifier
            .size(maxOf(46.dp, visualSize))
            .pressScale(interaction, pressedScale = 0.92f)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(visualSize)
                .clip(CircleShape)
                .background(if (isActive) activeTint.copy(alpha = 0.22f) else SmokedGlassFill)
                .border(1.dp, borderBrush, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (isActive) activeTint else PrimaryWhite,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

/**
 * Refined dark smoked-glass pill button for "{speed}x Speed" and compact player actions.
 */
@Composable
fun SmokedPillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    height: Dp = 40.dp,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .height(height)
            .pressScale(interaction, pressedScale = 0.94f)
            .clip(CircleShape)
            .background(SmokedGlassFill)
            .border(1.dp, SmokedSpecularBrush, CircleShape)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = PrimaryWhite,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = label,
            color = PrimaryWhite,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/**
 * Slide-over Right-Side Tools Drawer strictly matching design_refs/09_video_player_drawer.png.
 * Falls back cleanly to a full-width dark smoked bottom sheet if locked in portrait mode.
 */
@Composable
fun PlayerToolsDrawer(
    visible: Boolean,
    isFavorite: Boolean,
    bookmarkCount: Int,
    isVrMode: Boolean,
    isNightMode: Boolean,
    isMirrorMode: Boolean,
    abRepeatActive: Boolean,
    sleepTimerLabel: String?,
    isShuffleEnabled: Boolean,
    repeatMode: Int,
    brightness: Float,
    decoderMode: String,
    onDismiss: () -> Unit,
    onAudioTrackClick: () -> Unit,
    onEqualizerClick: () -> Unit,
    onCastClick: () -> Unit,
    onShareClick: () -> Unit,
    onCutClick: () -> Unit,
    onFavoriteClick: () -> Unit,
    onBookmarkClick: () -> Unit,
    onVrClick: () -> Unit,
    onAbRepeatClick: () -> Unit,
    onNightModeClick: () -> Unit,
    onMirrorModeClick: () -> Unit,
    onTimerClick: () -> Unit,
    onShuffleClick: () -> Unit,
    onLoopOneClick: () -> Unit,
    onLoopAllClick: () -> Unit,
    onLoopOffClick: () -> Unit,
    onBrightnessChange: (Float) -> Unit,
    onSelectDecoder: (String) -> Unit,
    onEditPlayerClick: () -> Unit,
    onTutorialsClick: () -> Unit,
    onFileInfoClick: () -> Unit,
    onFeedbackClick: () -> Unit,
    onScreenshotClick: () -> Unit = {},
    showStatsOverlay: Boolean = false,
    onToggleStatsClick: () -> Unit = {},
) {
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.screenWidthDp >= configuration.screenHeightDp

    if (!isLandscape) {
        if (visible) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = onDismiss,
                sheetState = sheetState,
                containerColor = Color(0xF00D0D12),
                contentColor = PrimaryWhite,
                scrimColor = Color.Black.copy(alpha = 0.55f),
                dragHandle = {
                    Box(
                        modifier = Modifier
                            .padding(vertical = 10.dp)
                            .size(width = 36.dp, height = 4.dp)
                            .clip(CircleShape)
                            .background(BorderGlassBadge),
                    )
                },
            ) {
                DrawerInnerContent(
                    isFavorite = isFavorite,
                    bookmarkCount = bookmarkCount,
                    isVrMode = isVrMode,
                    isNightMode = isNightMode,
                    isMirrorMode = isMirrorMode,
                    abRepeatActive = abRepeatActive,
                    sleepTimerLabel = sleepTimerLabel,
                    isShuffleEnabled = isShuffleEnabled,
                    repeatMode = repeatMode,
                    brightness = brightness,
                    decoderMode = decoderMode,
                    onAudioTrackClick = onAudioTrackClick,
                    onEqualizerClick = onEqualizerClick,
                    onCastClick = onCastClick,
                    onShareClick = onShareClick,
                    onCutClick = onCutClick,
                    onFavoriteClick = onFavoriteClick,
                    onBookmarkClick = onBookmarkClick,
                    onVrClick = onVrClick,
                    onAbRepeatClick = onAbRepeatClick,
                    onNightModeClick = onNightModeClick,
                    onMirrorModeClick = onMirrorModeClick,
                    onTimerClick = onTimerClick,
                    onShuffleClick = onShuffleClick,
                    onLoopOneClick = onLoopOneClick,
                    onLoopAllClick = onLoopAllClick,
                    onLoopOffClick = onLoopOffClick,
                    onBrightnessChange = onBrightnessChange,
                    onSelectDecoder = onSelectDecoder,
                    onEditPlayerClick = onEditPlayerClick,
                    onTutorialsClick = onTutorialsClick,
                    onFileInfoClick = onFileInfoClick,
                    onFeedbackClick = onFeedbackClick,
                    onScreenshotClick = onScreenshotClick,
                    showStatsOverlay = showStatsOverlay,
                    onToggleStatsClick = onToggleStatsClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = (configuration.screenHeightDp * 0.78f).dp)
                        .navigationBarsPadding(),
                )
            }
        }
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Dim scrim to dismiss drawer on outside tap
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(180, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(150, easing = FastOutSlowInEasing)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
            )
        }

        // Slide-over right drawer (~54% width matching 09_video_player_drawer.png)
        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally(
                animationSpec = tween(220, easing = FastOutSlowInEasing),
                initialOffsetX = { it },
            ) + fadeIn(tween(180)),
            exit = slideOutHorizontally(
                animationSpec = tween(180, easing = FastOutSlowInEasing),
                targetOffsetX = { it },
            ) + fadeOut(tween(140)),
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.54f)
                    .background(SmokedDrawerFill)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { /* absorb backdrop taps inside drawer */ },
                    ),
            ) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(SmokedDrawerBorder),
                )
                DrawerInnerContent(
                    isFavorite = isFavorite,
                    bookmarkCount = bookmarkCount,
                    isVrMode = isVrMode,
                    isNightMode = isNightMode,
                    isMirrorMode = isMirrorMode,
                    abRepeatActive = abRepeatActive,
                    sleepTimerLabel = sleepTimerLabel,
                    isShuffleEnabled = isShuffleEnabled,
                    repeatMode = repeatMode,
                    brightness = brightness,
                    decoderMode = decoderMode,
                    onAudioTrackClick = onAudioTrackClick,
                    onEqualizerClick = onEqualizerClick,
                    onCastClick = onCastClick,
                    onShareClick = onShareClick,
                    onCutClick = onCutClick,
                    onFavoriteClick = onFavoriteClick,
                    onBookmarkClick = onBookmarkClick,
                    onVrClick = onVrClick,
                    onAbRepeatClick = onAbRepeatClick,
                    onNightModeClick = onNightModeClick,
                    onMirrorModeClick = onMirrorModeClick,
                    onTimerClick = onTimerClick,
                    onShuffleClick = onShuffleClick,
                    onLoopOneClick = onLoopOneClick,
                    onLoopAllClick = onLoopAllClick,
                    onLoopOffClick = onLoopOffClick,
                    onBrightnessChange = onBrightnessChange,
                    onSelectDecoder = onSelectDecoder,
                    onEditPlayerClick = onEditPlayerClick,
                    onTutorialsClick = onTutorialsClick,
                    onFileInfoClick = onFileInfoClick,
                    onFeedbackClick = onFeedbackClick,
                    onScreenshotClick = onScreenshotClick,
                    showStatsOverlay = showStatsOverlay,
                    onToggleStatsClick = onToggleStatsClick,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .displayCutoutPadding(),
                )
            }
        }
    }
}

@Composable
private fun DrawerInnerContent(
    isFavorite: Boolean,
    bookmarkCount: Int,
    isVrMode: Boolean,
    isNightMode: Boolean,
    isMirrorMode: Boolean,
    abRepeatActive: Boolean,
    sleepTimerLabel: String?,
    isShuffleEnabled: Boolean,
    repeatMode: Int,
    brightness: Float,
    decoderMode: String,
    onAudioTrackClick: () -> Unit,
    onEqualizerClick: () -> Unit,
    onCastClick: () -> Unit,
    onShareClick: () -> Unit,
    onCutClick: () -> Unit,
    onFavoriteClick: () -> Unit,
    onBookmarkClick: () -> Unit,
    onVrClick: () -> Unit,
    onAbRepeatClick: () -> Unit,
    onNightModeClick: () -> Unit,
    onMirrorModeClick: () -> Unit,
    onTimerClick: () -> Unit,
    onShuffleClick: () -> Unit,
    onLoopOneClick: () -> Unit,
    onLoopAllClick: () -> Unit,
    onLoopOffClick: () -> Unit,
    onBrightnessChange: (Float) -> Unit,
    onSelectDecoder: (String) -> Unit,
    onEditPlayerClick: () -> Unit,
    onTutorialsClick: () -> Unit,
    onFileInfoClick: () -> Unit,
    onFeedbackClick: () -> Unit,
    onScreenshotClick: () -> Unit = {},
    showStatsOverlay: Boolean = false,
    onToggleStatsClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val accent = XPlayThemeValues.tokens.accent
    val isSoftware = decoderMode.equals("SOFTWARE", ignoreCase = true)

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Quick action pills: Clean Screenshot + Stats for Nerds toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(CircleShape)
                    .background(SmokedGlassFill)
                    .border(1.dp, SmokedSpecularBrush, CircleShape)
                    .clickable(onClick = onScreenshotClick)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.PhotoCamera,
                    contentDescription = "Take clean screenshot",
                    tint = PrimaryWhite,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Screenshot",
                    color = PrimaryWhite,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
            Row(
                modifier = Modifier
                    .weight(0.85f)
                    .height(40.dp)
                    .clip(CircleShape)
                    .background(if (showStatsOverlay) accent.copy(alpha = 0.22f) else SmokedGlassFill)
                    .border(
                        width = 1.dp,
                        color = if (showStatsOverlay) accent else Color.White.copy(alpha = 0.16f),
                        shape = CircleShape,
                    )
                    .clickable(onClick = onToggleStatsClick)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Analytics,
                    contentDescription = "Toggle Stats for Nerds",
                    tint = if (showStatsOverlay) accent else PrimaryWhite,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Stats",
                    color = if (showStatsOverlay) accent else PrimaryWhite,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }

        // Section 1: 4×2 Circular Tools Grid
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            DrawerToolTile(
                icon = Icons.Outlined.MusicNote,
                label = "Audio track",
                onClick = onAudioTrackClick,
                modifier = Modifier.weight(1f),
            )
            DrawerToolTile(
                icon = Icons.Outlined.GraphicEq,
                label = "Equalizer",
                onClick = onEqualizerClick,
                modifier = Modifier.weight(1f),
            )
            DrawerToolTile(
                icon = Icons.Outlined.Cast,
                label = "Cast",
                onClick = onCastClick,
                modifier = Modifier.weight(1f),
            )
            DrawerToolTile(
                icon = Icons.Outlined.Share,
                label = "Share",
                onClick = onShareClick,
                modifier = Modifier.weight(1f),
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            DrawerToolTile(
                icon = Icons.Outlined.ContentCut,
                label = "Cut",
                onClick = onCutClick,
                modifier = Modifier.weight(1f),
            )
            DrawerToolTile(
                icon = if (isFavorite) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                label = "Favorite",
                isActive = isFavorite,
                activeColor = accent,
                onClick = onFavoriteClick,
                modifier = Modifier.weight(1f),
            )
            DrawerToolTile(
                icon = if (bookmarkCount > 0) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                label = if (bookmarkCount > 0) "Book ($bookmarkCount)" else "Bookmark",
                isActive = bookmarkCount > 0,
                activeColor = accent,
                onClick = onBookmarkClick,
                modifier = Modifier.weight(1f),
            )
            DrawerToolTile(
                icon = Icons.Outlined.ViewInAr,
                label = "VR",
                isActive = isVrMode,
                activeColor = accent,
                onClick = onVrClick,
                modifier = Modifier.weight(1f),
            )
        }

        HorizontalDivider(color = SmokedDrawerBorder, thickness = 1.dp)

        // Section 2: PLAY SETTINGS (4-col row)
        DrawerSectionLabel("PLAY SETTINGS", accent)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            DrawerToolTile(
                icon = Icons.Outlined.Repeat,
                label = "AB Repeat",
                isActive = abRepeatActive,
                activeColor = accent,
                onClick = onAbRepeatClick,
                modifier = Modifier.weight(1f),
            )
            DrawerToolTile(
                icon = Icons.Outlined.Nightlight,
                label = "Night mode",
                isActive = isNightMode,
                activeColor = accent,
                onClick = onNightModeClick,
                modifier = Modifier.weight(1f),
            )
            DrawerToolTile(
                icon = Icons.Outlined.Flip,
                label = "Mirror mode",
                isActive = isMirrorMode,
                activeColor = accent,
                onClick = onMirrorModeClick,
                modifier = Modifier.weight(1f),
            )
            DrawerToolTile(
                icon = Icons.Outlined.Timer,
                label = sleepTimerLabel ?: "Timer",
                isActive = sleepTimerLabel != null,
                activeColor = accent,
                onClick = onTimerClick,
                modifier = Modifier.weight(1f),
            )
        }

        // Section 3: LOOP (4-segment pill bar)
        DrawerSectionLabel("LOOP", accent)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .clip(CircleShape)
                .background(Color(0xFF14141A))
                .border(1.dp, SmokedDrawerBorder, CircleShape)
                .padding(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LoopSegmentButton(
                icon = Icons.Outlined.Shuffle,
                contentDescription = "Shuffle",
                selected = isShuffleEnabled,
                accent = accent,
                onClick = onShuffleClick,
                modifier = Modifier.weight(1f),
            )
            LoopSegmentButton(
                icon = Icons.Outlined.RepeatOne,
                contentDescription = "Loop one",
                selected = !isShuffleEnabled && repeatMode == Player.REPEAT_MODE_ONE,
                accent = accent,
                onClick = onLoopOneClick,
                modifier = Modifier.weight(1f),
            )
            LoopSegmentButton(
                icon = Icons.Outlined.Repeat,
                contentDescription = "Loop all",
                selected = !isShuffleEnabled && repeatMode == Player.REPEAT_MODE_ALL,
                accent = accent,
                onClick = onLoopAllClick,
                modifier = Modifier.weight(1f),
            )
            LoopSegmentButton(
                icon = Icons.Outlined.VisibilityOff,
                contentDescription = "No loop",
                selected = !isShuffleEnabled && repeatMode == Player.REPEAT_MODE_OFF,
                accent = accent,
                onClick = onLoopOffClick,
                modifier = Modifier.weight(1f),
            )
        }

        // Section 4: BRIGHTNESS slider
        DrawerSectionLabel("BRIGHTNESS", accent)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.BrightnessLow,
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(18.dp),
            )
            Slider(
                value = brightness.coerceIn(0.05f, 1.0f),
                onValueChange = onBrightnessChange,
                valueRange = 0.05f..1.0f,
                colors = SliderDefaults.colors(
                    thumbColor = PrimaryWhite,
                    activeTrackColor = accent,
                    inactiveTrackColor = ProgressTrack,
                ),
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.Outlined.BrightnessHigh,
                contentDescription = null,
                tint = PrimaryWhite,
                modifier = Modifier.size(20.dp),
            )
        }

        // Section 5: DECODER pills (HW vs SW)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DrawerSectionLabel("DECODER", accent)
            Spacer(modifier = Modifier.weight(1f))
            DecoderPill(
                label = "HW Decoder",
                selected = !isSoftware,
                accent = accent,
                onClick = { onSelectDecoder("HARDWARE") },
            )
            DecoderPill(
                label = "SW Decoder",
                selected = isSoftware,
                accent = accent,
                onClick = { onSelectDecoder("SOFTWARE") },
            )
        }

        HorizontalDivider(color = SmokedDrawerBorder, thickness = 1.dp)

        // Section 6: MORE (4-col row)
        DrawerSectionLabel("MORE", accent)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            DrawerToolTile(
                icon = Icons.Outlined.Edit,
                label = "Edit player",
                onClick = onEditPlayerClick,
                modifier = Modifier.weight(1f),
            )
            DrawerToolTile(
                icon = Icons.AutoMirrored.Outlined.MenuBook,
                label = "Tutorials",
                onClick = onTutorialsClick,
                modifier = Modifier.weight(1f),
            )
            DrawerToolTile(
                icon = Icons.Outlined.Info,
                label = "File info",
                onClick = onFileInfoClick,
                modifier = Modifier.weight(1f),
            )
            DrawerToolTile(
                icon = Icons.Outlined.Feedback,
                label = "Feedback",
                onClick = onFeedbackClick,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun DrawerSectionLabel(text: String, accent: Color) {
    Text(
        text = text,
        color = accent,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.6.sp,
    )
}

@Composable
private fun DrawerToolTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isActive: Boolean = false,
    activeColor: Color = XPlayThemeValues.tokens.accent,
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .pressScale(interaction, pressedScale = 0.92f)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(if (isActive) activeColor.copy(alpha = 0.22f) else SmokedGlassFill)
                .border(
                    width = 1.dp,
                    brush = if (isActive) {
                        Brush.verticalGradient(listOf(activeColor.copy(alpha = 0.8f), activeColor.copy(alpha = 0.35f)))
                    } else {
                        SmokedSpecularBrush
                    },
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (isActive) activeColor else PrimaryWhite,
                modifier = Modifier.size(20.dp),
            )
        }
        Text(
            text = label,
            color = if (isActive) activeColor else TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LoopSegmentButton(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clip(CircleShape)
            .background(if (selected) accent else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (selected) PrimaryWhite else TextSecondary,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun DecoderPill(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .height(34.dp)
            .clip(CircleShape)
            .background(if (selected) accent else Color(0xFF14141A))
            .border(1.dp, if (selected) accent else SmokedDrawerBorder, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = PrimaryWhite,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

// ---------- Supporting Real Modal Sheets & Dialogs for Player Tools ----------

@Composable
fun VideoQueueSheet(
    queue: List<VideoItem>,
    currentMediaKey: String,
    onSelectVideo: (VideoItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = XPlayThemeValues.tokens.accent
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF16161B),
        contentColor = PrimaryWhite,
        dragHandle = { PlayerSheetHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Up Next (${queue.size})",
                color = PrimaryWhite,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
            )
            if (queue.isEmpty()) {
                Text(
                    text = "No other videos in this folder.",
                    color = TextMuted,
                    fontSize = 13.sp,
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(items = queue, key = { _, item -> item.mediaKey }) { _, item ->
                        val active = item.mediaKey == currentMediaKey
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) MatteTrack else MatteSurface)
                                .border(
                                    1.dp,
                                    if (active) accent.copy(alpha = 0.6f) else MatteHairline,
                                    RoundedCornerShape(12.dp),
                                )
                                .clickable {
                                    onSelectVideo(item)
                                    onDismiss()
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = if (active) accent else TextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    color = if (active) accent else PrimaryWhite,
                                    fontSize = 13.5.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${item.formattedDuration} · ${item.formattedSize}",
                                    color = TextMuted,
                                    fontSize = 11.5.sp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TrimVideoSheet(
    video: VideoItem,
    durationMs: Long,
    isTrimming: Boolean,
    trimProgress: Float,
    onStartTrim: (startMs: Long, endMs: Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = XPlayThemeValues.tokens.accent
    val safeDur = durationMs.coerceAtLeast(1_000L)
    var range by remember(safeDur) { mutableStateOf(0f..safeDur.toFloat()) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = { if (!isTrimming) onDismiss() },
        sheetState = sheetState,
        containerColor = Color(0xFF16161B),
        contentColor = PrimaryWhite,
        dragHandle = { PlayerSheetHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Outlined.VideoCall, null, tint = accent, modifier = Modifier.size(20.dp))
                Text("Cut / Trim Video", color = PrimaryWhite, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
            Text(
                text = "Saves trimmed clip to Movies/XPlay/ using keyframe stream-copy.",
                color = TextMuted,
                fontSize = 12.sp,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Start: ${MediaFormatters.formatTimestamp(range.start.toLong())}",
                    color = PrimaryWhite,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Clip: ${MediaFormatters.formatTimestamp((range.endInclusive - range.start).toLong().coerceAtLeast(0L))}",
                    color = accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "End: ${MediaFormatters.formatTimestamp(range.endInclusive.toLong())}",
                    color = PrimaryWhite,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            RangeSlider(
                value = range,
                onValueChange = { updated ->
                    val minGap = 1_000f.coerceAtMost(safeDur.toFloat() * 0.5f)
                    if (updated.endInclusive - updated.start >= minGap) {
                        range = updated
                    }
                },
                valueRange = 0f..safeDur.toFloat(),
                enabled = !isTrimming,
                colors = SliderDefaults.colors(
                    thumbColor = PrimaryWhite,
                    activeTrackColor = accent,
                    inactiveTrackColor = ProgressTrack,
                ),
            )
            if (isTrimming) {
                LinearProgressIndicator(
                    progress = { trimProgress.coerceIn(0f, 1f) },
                    color = accent,
                    trackColor = MatteTrack,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape),
                )
                Text(
                    text = "Trimming… ${(trimProgress * 100).toInt()}%",
                    color = TextSecondary,
                    fontSize = 12.sp,
                )
            }
            Button(
                onClick = { onStartTrim(range.start.toLong(), range.endInclusive.toLong()) },
                enabled = !isTrimming,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrimaryWhite,
                    contentColor = OnPrimaryBlack,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Text(
                    text = if (isTrimming) "Saving…" else "Save Trimmed Clip",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
fun BookmarkSheet(
    currentPositionMs: Long,
    bookmarks: List<BookmarkEntity>,
    onAddBookmark: (label: String) -> Unit,
    onSeekTo: (Long) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = XPlayThemeValues.tokens.accent
    var labelInput by remember { mutableStateOf("") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF16161B),
        contentColor = PrimaryWhite,
        dragHandle = { PlayerSheetHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 440.dp)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Bookmarks (${bookmarks.size})",
                color = PrimaryWhite,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = labelInput,
                    onValueChange = { labelInput = it },
                    singleLine = true,
                    placeholder = {
                        Text(
                            "At ${MediaFormatters.formatTimestamp(currentPositionMs)}",
                            color = TextMuted,
                            fontSize = 13.sp,
                        )
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = PrimaryWhite,
                        unfocusedTextColor = PrimaryWhite,
                        focusedBorderColor = accent,
                        unfocusedBorderColor = MatteHairline,
                        cursorColor = accent,
                    ),
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        val finalLabel = labelInput.trim().ifBlank {
                            "Bookmark ${MediaFormatters.formatTimestamp(currentPositionMs)}"
                        }
                        onAddBookmark(finalLabel)
                        labelInput = ""
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryWhite,
                        contentColor = OnPrimaryBlack,
                    ),
                ) {
                    Icon(Icons.Outlined.BookmarkAdd, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
            if (bookmarks.isEmpty()) {
                Text(
                    text = "No bookmarks yet. Tap Add to mark this exact timestamp.",
                    color = TextMuted,
                    fontSize = 12.5.sp,
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(items = bookmarks, key = { _, b -> b.id }) { _, bm ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MatteSurface)
                                .border(1.dp, MatteHairline, RoundedCornerShape(12.dp))
                                .clickable {
                                    onSeekTo(bm.positionMs)
                                    onDismiss()
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = MediaFormatters.formatTimestamp(bm.positionMs),
                                color = accent,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.width(62.dp),
                            )
                            Text(
                                text = bm.label,
                                color = PrimaryWhite,
                                fontSize = 13.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { onDeleteBookmark(bm.id) }) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Delete bookmark",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AbRepeatSheet(
    currentPositionMs: Long,
    pointAMs: Long?,
    pointBMs: Long?,
    onSetA: () -> Unit,
    onSetB: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = XPlayThemeValues.tokens.accent
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF16161B),
        contentColor = PrimaryWhite,
        dragHandle = { PlayerSheetHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("A-B Repeat Loop", color = PrimaryWhite, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(
                text = "Current position: ${MediaFormatters.formatTimestamp(currentPositionMs)}",
                color = TextMuted,
                fontSize = 12.5.sp,
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onSetA,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (pointAMs != null) accent else MatteTrack,
                        contentColor = PrimaryWhite,
                    ),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = if (pointAMs != null) "A: ${MediaFormatters.formatTimestamp(pointAMs)}" else "Set A",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                    )
                }
                Button(
                    onClick = onSetB,
                    enabled = pointAMs != null,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (pointBMs != null) accent else MatteTrack,
                        contentColor = PrimaryWhite,
                    ),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = if (pointBMs != null) "B: ${MediaFormatters.formatTimestamp(pointBMs)}" else "Set B",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                    )
                }
            }
            if (pointAMs != null || pointBMs != null) {
                Button(
                    onClick = {
                        onClear()
                        onDismiss()
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryWhite,
                        contentColor = OnPrimaryBlack,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Clear A-B Loop", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
fun VideoSleepTimerSheet(
    activeOption: VideoSleepOption,
    remainingSec: Long,
    onSelect: (VideoSleepOption) -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = XPlayThemeValues.tokens.accent
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF16161B),
        contentColor = PrimaryWhite,
        dragHandle = { PlayerSheetHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Sleep Timer", color = PrimaryWhite, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                if (activeOption != VideoSleepOption.OFF) {
                    val label = if (activeOption.endOfVideo) {
                        "End of video"
                    } else {
                        MediaFormatters.formatTimestamp(remainingSec * 1_000L)
                    }
                    Text(label, color = accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                VideoSleepOption.entries.forEach { option ->
                    val selected = option == activeOption
                    Box(
                        modifier = Modifier
                            .height(40.dp)
                            .clip(CircleShape)
                            .background(if (selected) PrimaryWhite else MatteTrack)
                            .clickable {
                                onSelect(option)
                                onDismiss()
                            }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = option.label,
                            color = if (selected) OnPrimaryBlack else PrimaryWhite,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EditPlayerSheet(
    prefs: UserPrefsEntity,
    onUpdatePrefs: ((UserPrefsEntity) -> UserPrefsEntity) -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = XPlayThemeValues.tokens.accent
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF16161B),
        contentColor = PrimaryWhite,
        dragHandle = { PlayerSheetHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Edit Player Controls", color = PrimaryWhite, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            EditToggleRow("Subtitles (CC)", prefs.playerShowSubtitleButton, accent) { v ->
                onUpdatePrefs { it.copy(playerShowSubtitleButton = v) }
            }
            EditToggleRow("Background Audio", prefs.playerShowAudioButton, accent) { v ->
                onUpdatePrefs { it.copy(playerShowAudioButton = v) }
            }
            EditToggleRow("Queue / Up Next", prefs.playerShowQueueButton, accent) { v ->
                onUpdatePrefs { it.copy(playerShowQueueButton = v) }
            }
            EditToggleRow("Mute / Unmute", prefs.playerShowMuteButton, accent) { v ->
                onUpdatePrefs { it.copy(playerShowMuteButton = v) }
            }
            EditToggleRow("Screen Lock", prefs.playerShowLockButton, accent) { v ->
                onUpdatePrefs { it.copy(playerShowLockButton = v) }
            }
            EditToggleRow("Cut / Trim Shortcut", prefs.playerShowCutButton, accent) { v ->
                onUpdatePrefs { it.copy(playerShowCutButton = v) }
            }
            EditToggleRow("Rotate Orientation", prefs.playerShowRotateButton, accent) { v ->
                onUpdatePrefs { it.copy(playerShowRotateButton = v) }
            }
            EditToggleRow("Clean Screenshot Button", prefs.playerShowScreenshotButton, accent) { v ->
                onUpdatePrefs { it.copy(playerShowScreenshotButton = v) }
            }
            EditToggleRow("Speed Pill", prefs.playerShowSpeedPill, accent) { v ->
                onUpdatePrefs { it.copy(playerShowSpeedPill = v) }
            }
            EditToggleRow("Aspect Ratio", prefs.playerShowAspectButton, accent) { v ->
                onUpdatePrefs { it.copy(playerShowAspectButton = v) }
            }
            EditToggleRow("Picture-in-Picture", prefs.playerShowPipButton, accent) { v ->
                onUpdatePrefs { it.copy(playerShowPipButton = v) }
            }
            HorizontalDivider(color = MatteHairline, modifier = Modifier.padding(vertical = 4.dp))
            EditToggleRow("Gesture Controls", prefs.gestureOperationEnabled, accent) { v ->
                onUpdatePrefs { it.copy(gestureOperationEnabled = v) }
            }
            EditToggleRow("200% Volume Boost", prefs.volumeBoostEnabled, accent) { v ->
                onUpdatePrefs { it.copy(volumeBoostEnabled = v) }
            }
            EditToggleRow("Battery & Clock Overlay", prefs.displayBatteryAndTime, accent) { v ->
                onUpdatePrefs { it.copy(displayBatteryAndTime = v) }
            }
        }
    }
}

@Composable
private fun EditToggleRow(
    label: String,
    checked: Boolean,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, color = PrimaryWhite, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = PrimaryWhite,
                checkedTrackColor = accent,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = MatteTrack,
            ),
        )
    }
}

@Composable
fun FileInfoSheet(
    video: VideoItem,
    videoCodec: String?,
    audioCodec: String?,
    fps: Float?,
    bitrateKbps: Int?,
    decoderLabel: String,
    onDismiss: () -> Unit,
) {
    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.getDefault()) }
    val modifiedText = remember(video.dateModifiedSec) {
        if (video.dateModifiedSec > 0L) dateFmt.format(Date(video.dateModifiedSec * 1_000L)) else "Unknown"
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF16161B),
        contentColor = PrimaryWhite,
        dragHandle = { PlayerSheetHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 440.dp)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("File Info", color = PrimaryWhite, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
            FileInfoRow("Name", video.displayName)
            FileInfoRow("Folder / Path", video.relativePath.ifBlank { video.bucketName })
            FileInfoRow("Size", video.formattedSize)
            FileInfoRow("Duration", video.formattedDuration)
            FileInfoRow("Resolution", if (video.width > 0 && video.height > 0) "${video.width} × ${video.height}" else "Unknown")
            FileInfoRow("Frame Rate", if (fps != null && fps > 0f) String.format(Locale.US, "%.2f fps", fps) else "Unknown")
            FileInfoRow("Video Codec", videoCodec ?: video.formatBadge)
            FileInfoRow("Audio Codec", audioCodec ?: "Unknown")
            FileInfoRow("Bitrate", if (bitrateKbps != null && bitrateKbps > 0) "$bitrateKbps kbps" else "Unknown")
            FileInfoRow("Active Decoder", decoderLabel)
            FileInfoRow("Modified", modifiedText)
        }
    }
}

@Composable
private fun FileInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = label,
            color = TextMuted,
            fontSize = 12.5.sp,
            modifier = Modifier.width(106.dp),
        )
        Text(
            text = value,
            color = PrimaryWhite,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
fun TutorialsSheet(onDismiss: () -> Unit) {
    val accent = XPlayThemeValues.tokens.accent
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF16161B),
        contentColor = PrimaryWhite,
        dragHandle = { PlayerSheetHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Gestures & Controls", color = PrimaryWhite, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            listOf(
                "Left Vertical Swipe" to "Adjust screen brightness smoothly.",
                "Right Vertical Swipe" to "Adjust media volume.",
                "Horizontal Swipe" to "Seek forward/backward with time delta preview.",
                "Double-Tap Left / Right" to "Skip backward or forward quickly.",
                "Press & Hold" to "Temporarily boost playback speed with haptic pulse.",
                "Pinch to Zoom & Pan" to "Zoom directly into any frame; tap Reset to restore.",
                "Tools Drawer (⋮)" to "Cut, VR SBS, A-B Repeat, Night Mode, Mirror, Decoder, Bookmarks.",
            ).forEach { (title, desc) ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(title, color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(desc, color = TextSecondary, fontSize = 12.5.sp)
                }
            }
        }
    }
}

fun openSystemCastSettings(context: Context): Boolean {
    return runCatching {
        context.startActivity(Intent(Settings.ACTION_CAST_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)
}

fun sendPlayerFeedbackEmail(context: Context, videoTitle: String) {
    val pkgVersion = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0"
    }.getOrDefault("1.0")
    val body = buildString {
        appendLine("XPlay Version: $pkgVersion")
        appendLine("Android API: ${Build.VERSION.SDK_INT} (${Build.MODEL})")
        appendLine("Playing: $videoTitle")
        appendLine()
        appendLine("Feedback:")
    }
    val intent = Intent(Intent.ACTION_SENDTO).apply {
        data = Uri.parse("mailto:support@xplay.media")
        putExtra(Intent.EXTRA_SUBJECT, "XPlay Video Player Feedback")
        putExtra(Intent.EXTRA_TEXT, body)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(Intent.createChooser(intent, "Send Feedback")) }
}

@Composable
private fun PlayerSheetHandle() {
    Box(
        modifier = Modifier
            .padding(vertical = 10.dp)
            .size(width = 36.dp, height = 4.dp)
            .clip(CircleShape)
            .background(BorderGlassBadge),
    )
}
