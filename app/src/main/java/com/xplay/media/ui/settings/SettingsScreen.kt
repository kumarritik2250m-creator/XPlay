package com.xplay.media.ui.settings

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xplay.media.BuildConfig
import com.xplay.media.data.db.UserPrefsEntity
import com.xplay.media.data.model.MediaScanState
import com.xplay.media.playback.XPlayRenderersFactory
import com.xplay.media.ui.components.XPlayWordmark
import com.xplay.media.ui.components.pressScale
import com.xplay.media.ui.player.PLAYBACK_SPEEDS
import com.xplay.media.ui.player.formatSpeedLabel
import com.xplay.media.ui.theme.AccentRed
import com.xplay.media.ui.theme.BorderGlass
import com.xplay.media.ui.theme.BorderGlassControl
import com.xplay.media.ui.theme.CanvasHome
import com.xplay.media.ui.theme.DividerSubtle
import com.xplay.media.ui.theme.OnPrimaryBlack
import com.xplay.media.ui.theme.PrimaryWhite
import com.xplay.media.ui.theme.SurfaceGlassControl
import com.xplay.media.ui.theme.SurfaceGlassSubtle
import com.xplay.media.ui.theme.TextMuted
import com.xplay.media.ui.theme.TextSecondary

private val SUBTITLE_FONT_SIZES = listOf(14f, 18f, 22f, 26f)
private val SUBTITLE_COLOR_PRESETS = listOf(
    "White" to "#FFFFFF",
    "Yellow" to "#FFE066",
    "Cyan" to "#67E8F9",
    "Gray" to "#D4D4D8",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    prefs: UserPrefsEntity,
    scanState: MediaScanState,
    hasMiniPlayer: Boolean,
    onSetAutoResume: (Boolean) -> Unit,
    onSetDefaultSpeed: (Float) -> Unit,
    onSetPreferHardware: (Boolean) -> Unit,
    onSetAutoEnterPip: (Boolean) -> Unit,
    onSetSubtitleStyle: (Float, String) -> Unit,
    onVaultPinClick: () -> Unit,
    onRescanMedia: () -> Unit,
    onClearThumbnailCache: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ffmpegAvailable = remember { XPlayRenderersFactory.isFfmpegAudioAvailable() }
    val bottomClearance = if (hasMiniPlayer) 184.dp else 110.dp

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(CanvasHome)
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 12.dp,
            bottom = bottomClearance,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                XPlayWordmark()
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Settings",
                    color = PrimaryWhite,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                )
            }
        }

        // 1. Playback Preferences
        item {
            SettingsSectionCard(title = "PLAYBACK") {
                SettingsToggleRow(
                    title = "Auto-Resume",
                    subtitle = "Continue local videos from your last saved timestamp",
                    checked = prefs.autoResumeEnabled,
                    onCheckedChange = onSetAutoResume,
                )
                HorizontalDivider(color = DividerSubtle)
                SettingsToggleRow(
                    title = "Auto-PiP on Home",
                    subtitle = "Shrink active video into floating window when leaving XPlay",
                    checked = prefs.autoEnterPip,
                    onCheckedChange = onSetAutoEnterPip,
                )
                HorizontalDivider(color = DividerSubtle)
                SettingsToggleRow(
                    title = "Hardware Audio First",
                    subtitle = if (prefs.preferHardwareDecoding) {
                        "Platform MediaCodec first, FFmpeg fallback"
                    } else {
                        "FFmpeg preferred for AC3/EAC3/DTS/FLAC parity"
                    },
                    checked = prefs.preferHardwareDecoding,
                    onCheckedChange = onSetPreferHardware,
                )
                HorizontalDivider(color = DividerSubtle)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Default Playback Speed",
                        color = PrimaryWhite,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PLAYBACK_SPEEDS.forEach { speed ->
                            val selected = kotlin.math.abs(speed - prefs.defaultPlaybackSpeed) < 0.01f
                            SelectableChip(
                                label = formatSpeedLabel(speed),
                                selected = selected,
                                onClick = { onSetDefaultSpeed(speed) },
                            )
                        }
                    }
                }
            }
        }

        // 2. Subtitle Appearance
        item {
            val previewColor = remember(prefs.subtitleColorHex) {
                runCatching { Color(AndroidColor.parseColor(prefs.subtitleColorHex)) }
                    .getOrDefault(PrimaryWhite)
            }
            SettingsSectionCard(title = "SUBTITLES") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Font Size",
                        color = PrimaryWhite,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SUBTITLE_FONT_SIZES.forEach { sizeSp ->
                            val selected = kotlin.math.abs(sizeSp - prefs.subtitleFontSizeSp) < 0.5f
                            SelectableChip(
                                label = "${sizeSp.toInt()}sp",
                                selected = selected,
                                onClick = { onSetSubtitleStyle(sizeSp, prefs.subtitleColorHex) },
                            )
                        }
                    }
                }

                HorizontalDivider(color = DividerSubtle)

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Subtitle Color",
                        color = PrimaryWhite,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SUBTITLE_COLOR_PRESETS.forEach { (label, hex) ->
                            val swatch = Color(AndroidColor.parseColor(hex))
                            val selected = prefs.subtitleColorHex.equals(hex, ignoreCase = true)
                            val interaction = remember { MutableInteractionSource() }
                            Row(
                                modifier = Modifier
                                    .pressScale(interaction, pressedScale = 0.94f)
                                    .clip(CircleShape)
                                    .background(if (selected) SurfaceGlassControl else Color.Transparent)
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) PrimaryWhite else BorderGlassControl,
                                        shape = CircleShape,
                                    )
                                    .clickable(
                                        interactionSource = interaction,
                                        indication = null,
                                        onClick = { onSetSubtitleStyle(prefs.subtitleFontSizeSp, hex) },
                                    )
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(swatch),
                                )
                                Text(
                                    text = label,
                                    color = PrimaryWhite,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                )
                            }
                        }
                    }
                }

                // Live subtitle preview box
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF000000))
                        .border(1.dp, DividerSubtle, RoundedCornerShape(12.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Sample subtitle preview",
                        color = previewColor,
                        fontSize = prefs.subtitleFontSizeSp.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }

        // 3. Privacy & Security (Vault PIN wired in M5)
        item {
            SettingsSectionCard(title = "PRIVACY & SECURITY") {
                SettingsActionRow(
                    icon = Icons.Outlined.Lock,
                    title = "Private Vault PIN",
                    subtitle = if (prefs.vaultPinHash != null) {
                        "PIN configured · Managed in Milestone 5"
                    } else {
                        "Set up encrypted PIN lock (Milestone 5)"
                    },
                    onClick = onVaultPinClick,
                )
            }
        }

        // 4. Storage & Library
        item {
            SettingsSectionCard(title = "STORAGE & LIBRARY") {
                SettingsActionRow(
                    icon = Icons.Outlined.Refresh,
                    title = "Rescan MediaStore",
                    subtitle = "${scanState.videos.size} videos · ${scanState.videoFolders.size} folders · ${scanState.audioTracks.size} audio",
                    onClick = onRescanMedia,
                )
                HorizontalDivider(color = DividerSubtle)
                SettingsActionRow(
                    icon = Icons.Outlined.CleaningServices,
                    title = "Clear Thumbnail Cache",
                    subtitle = "Remove cached Coil video frame previews",
                    onClick = onClearThumbnailCache,
                )
            }
        }

        // 5. About
        item {
            SettingsSectionCard(title = "ABOUT") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(SurfaceGlassControl)
                            .border(1.dp, BorderGlass, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = PrimaryWhite,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "XPlay v${BuildConfig.VERSION_NAME}",
                            color = PrimaryWhite,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Local-first Media3 player · FFmpeg audio: ${if (ffmpegAvailable) "Active" else "Fallback"} · Zero mock media",
                            color = TextMuted,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                        )
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.navigationBarsPadding())
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            color = AccentRed,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(start = 4.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(SurfaceGlassSubtle)
                .border(1.dp, BorderGlass, RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = PrimaryWhite,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = subtitle,
                color = TextMuted,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = OnPrimaryBlack,
                checkedTrackColor = PrimaryWhite,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = SurfaceGlassControl,
                uncheckedBorderColor = BorderGlassControl,
            ),
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interaction, pressedScale = 0.985f)
            .clip(RoundedCornerShape(10.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(SurfaceGlassControl)
                .border(1.dp, BorderGlass, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = PrimaryWhite,
                modifier = Modifier.size(19.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = PrimaryWhite,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = subtitle,
                color = TextMuted,
                fontSize = 12.sp,
            )
        }
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = TextMuted,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun SelectableChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .pressScale(interaction, pressedScale = 0.94f)
            .clip(CircleShape)
            .background(if (selected) PrimaryWhite else SurfaceGlassControl)
            .border(
                width = 1.dp,
                color = if (selected) PrimaryWhite else BorderGlassControl,
                shape = CircleShape,
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) OnPrimaryBlack else PrimaryWhite,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        )
    }
}
