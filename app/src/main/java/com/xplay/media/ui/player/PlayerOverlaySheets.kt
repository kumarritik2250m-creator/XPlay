package com.xplay.media.ui.player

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xplay.media.ui.components.pressScale
import com.xplay.media.ui.theme.XPlayThemeValues
import com.xplay.media.ui.theme.BorderGlass
import com.xplay.media.ui.theme.BorderGlassBadge
import com.xplay.media.ui.theme.BorderGlassControl
import com.xplay.media.ui.theme.DividerSubtle
import com.xplay.media.ui.theme.OnPrimaryBlack
import com.xplay.media.ui.theme.PrimaryWhite
import com.xplay.media.ui.theme.ProgressTrack
import com.xplay.media.ui.theme.SurfaceGlassControl
import com.xplay.media.ui.theme.SurfaceGlassSheet
import com.xplay.media.ui.theme.SurfaceGlassSubtle
import com.xplay.media.ui.theme.TextMuted
import com.xplay.media.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SpeedSelectorSheet(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceGlassSheet,
        contentColor = PrimaryWhite,
        dragHandle = { SheetDragHandle() },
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
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Playback Speed",
                    color = PrimaryWhite,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Hold screen for 2.0×",
                    color = TextMuted,
                    fontSize = 12.sp,
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                PLAYBACK_SPEEDS.forEach { speed ->
                    val isSelected = kotlin.math.abs(speed - currentSpeed) < 0.01f
                    val interaction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .height(44.dp)
                            .pressScale(interaction, pressedScale = 0.94f)
                            .clip(CircleShape)
                            .background(if (isSelected) PrimaryWhite else SurfaceGlassControl)
                            .border(
                                width = 1.dp,
                                color = if (isSelected) PrimaryWhite else BorderGlassControl,
                                shape = CircleShape,
                            )
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                                onClick = {
                                    onSelectSpeed(speed)
                                    onDismiss()
                                },
                            )
                            .padding(horizontal = 18.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = formatSpeedLabel(speed),
                            color = if (isSelected) OnPrimaryBlack else PrimaryWhite,
                            fontSize = 14.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TrackSelectorSheet(
    audioTracks: List<TrackOption>,
    subtitleTracks: List<TrackOption>,
    ffmpegAvailable: Boolean,
    onSelectAudio: (TrackOption) -> Unit,
    onSelectSubtitle: (TrackOption) -> Unit,
    onImportExternalSubtitle: () -> Unit,
    onDismiss: () -> Unit,
    showAudioSection: Boolean = true,
    showSubtitleSection: Boolean = true,
    subtitleFontSizeSp: Float = 18f,
    subtitleColorHex: String = "#FFFFFF",
    subtitleBgOpacity: Float = 0.40f,
    subtitleBottomMarginFraction: Float = 0.08f,
    subtitleSyncOffsetMs: Int = 0,
    hasExternalSubtitle: Boolean = false,
    onSubtitleFontSizeChange: ((Float) -> Unit)? = null,
    onSubtitleColorChange: ((String) -> Unit)? = null,
    onSubtitleBgOpacityChange: ((Float) -> Unit)? = null,
    onSubtitleBottomMarginChange: ((Float) -> Unit)? = null,
    onSubtitleSyncOffsetChange: ((Int) -> Unit)? = null,
) {
    val accent = XPlayThemeValues.tokens.accent
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF16161B),
        contentColor = PrimaryWhite,
        dragHandle = { SheetDragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = when {
                        showAudioSection && !showSubtitleSection -> "Audio Track"
                        !showAudioSection && showSubtitleSection -> "Subtitles (CC)"
                        else -> "Audio & Subtitles"
                    },
                    color = PrimaryWhite,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                if (ffmpegAvailable) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(SurfaceGlassControl)
                            .border(1.dp, BorderGlassControl, RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = "FFmpeg Audio",
                            color = TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }

            if (showAudioSection) {
                Text(
                    text = "Audio Track",
                    color = accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                when {
                    audioTracks.isEmpty() -> {
                        Text(
                            text = "No embedded audio tracks detected.",
                            color = TextMuted,
                            fontSize = 13.sp,
                        )
                    }
                    audioTracks.size == 1 -> {
                        TrackOptionRow(
                            option = audioTracks.first(),
                            onClick = { onDismiss() },
                        )
                        Text(
                            text = "Single audio track available in this video.",
                            color = TextMuted,
                            fontSize = 11.5.sp,
                        )
                    }
                    else -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            audioTracks.forEach { option ->
                                TrackOptionRow(
                                    option = option,
                                    onClick = {
                                        onSelectAudio(option)
                                        onDismiss()
                                    },
                                )
                            }
                        }
                    }
                }
            }

            if (showAudioSection && showSubtitleSection) {
                HorizontalDivider(color = DividerSubtle)
            }

            if (showSubtitleSection) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Subtitles,
                            contentDescription = "Subtitles",
                            tint = accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Subtitles",
                            color = accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    subtitleTracks.forEach { option ->
                        TrackOptionRow(
                            option = option,
                            onClick = {
                                onSelectSubtitle(option)
                                onDismiss()
                            },
                        )
                    }
                }

                Button(
                    onClick = {
                        onDismiss()
                        onImportExternalSubtitle()
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryWhite,
                        contentColor = OnPrimaryBlack,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.UploadFile,
                        contentDescription = "Load external subtitle",
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Load external subtitle (.srt / .vtt / .ass)",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }

                if (onSubtitleSyncOffsetChange != null) {
                    HorizontalDivider(color = DividerSubtle)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Subtitle Sync (Delay)",
                            color = accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (hasExternalSubtitle) "Full ± sync" else "Embedded + delay",
                            color = TextMuted,
                            fontSize = 11.sp,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        listOf(-500 to "-500", -100 to "-100").forEach { (delta, lbl) ->
                            SyncChip(
                                label = lbl,
                                onClick = { onSubtitleSyncOffsetChange((subtitleSyncOffsetMs + delta).coerceIn(-10_000, 10_000)) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1.25f)
                                .height(36.dp)
                                .clip(CircleShape)
                                .background(if (subtitleSyncOffsetMs != 0) accent.copy(alpha = 0.2f) else SurfaceGlassControl)
                                .border(
                                    1.dp,
                                    if (subtitleSyncOffsetMs != 0) accent else BorderGlassControl,
                                    CircleShape,
                                )
                                .clickable { onSubtitleSyncOffsetChange(0) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (subtitleSyncOffsetMs > 0) "+$subtitleSyncOffsetMs ms" else "$subtitleSyncOffsetMs ms",
                                color = PrimaryWhite,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }
                        listOf(100 to "+100", 500 to "+500").forEach { (delta, lbl) ->
                            SyncChip(
                                label = lbl,
                                onClick = { onSubtitleSyncOffsetChange((subtitleSyncOffsetMs + delta).coerceIn(-10_000, 10_000)) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                if (
                    onSubtitleFontSizeChange != null ||
                    onSubtitleColorChange != null ||
                    onSubtitleBgOpacityChange != null ||
                    onSubtitleBottomMarginChange != null
                ) {
                    HorizontalDivider(color = DividerSubtle)
                    Text(
                        text = "Subtitle Style & Position",
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (onSubtitleFontSizeChange != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Size", color = TextSecondary, fontSize = 12.5.sp, modifier = Modifier.width(56.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                listOf(
                                    14f to "Small",
                                    18f to "Medium",
                                    22f to "Large",
                                    26f to "XL",
                                ).forEach { (size, label) ->
                                    val selected = kotlin.math.abs(subtitleFontSizeSp - size) < 1f
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (selected) PrimaryWhite else SurfaceGlassControl)
                                            .clickable { onSubtitleFontSizeChange(size) }
                                            .padding(horizontal = 11.dp, vertical = 6.dp),
                                    ) {
                                        Text(
                                            text = label,
                                            color = if (selected) OnPrimaryBlack else PrimaryWhite,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (onSubtitleColorChange != null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Color", color = TextSecondary, fontSize = 12.5.sp, modifier = Modifier.width(56.dp))
                            listOf(
                                "#FFFFFF" to "White",
                                "#FFE066" to "Yellow",
                                "#7DD3FC" to "Cyan",
                            ).forEach { (hex, label) ->
                                val selected = subtitleColorHex.equals(hex, ignoreCase = true)
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (selected) accent else SurfaceGlassControl)
                                        .clickable { onSubtitleColorChange(hex) }
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        text = label,
                                        color = PrimaryWhite,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                    if (onSubtitleBgOpacityChange != null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Backdrop", color = TextSecondary, fontSize = 12.5.sp, modifier = Modifier.width(56.dp))
                            listOf(
                                0f to "0%",
                                0.40f to "40%",
                                0.75f to "75%",
                            ).forEach { (alpha, label) ->
                                val selected = kotlin.math.abs(subtitleBgOpacity - alpha) < 0.05f
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (selected) accent else SurfaceGlassControl)
                                        .clickable { onSubtitleBgOpacityChange(alpha) }
                                        .padding(horizontal = 14.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        text = label,
                                        color = PrimaryWhite,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                    if (onSubtitleBottomMarginChange != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Bottom Margin", color = TextSecondary, fontSize = 12.5.sp)
                                Text(
                                    text = "${(subtitleBottomMarginFraction * 100f).toInt()}%",
                                    color = PrimaryWhite,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Slider(
                                value = subtitleBottomMarginFraction.coerceIn(0.04f, 0.40f),
                                onValueChange = onSubtitleBottomMarginChange,
                                valueRange = 0.04f..0.40f,
                                colors = SliderDefaults.colors(
                                    thumbColor = PrimaryWhite,
                                    activeTrackColor = accent,
                                    inactiveTrackColor = ProgressTrack,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(36.dp)
            .clip(CircleShape)
            .background(SurfaceGlassControl)
            .border(1.dp, BorderGlassControl, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = PrimaryWhite,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun TrackOptionRow(
    option: TrackOption,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .pressScale(interaction, pressedScale = 0.985f)
            .clip(RoundedCornerShape(12.dp))
            .background(if (option.isSelected) SurfaceGlassControl else SurfaceGlassSubtle)
            .border(
                width = 1.dp,
                color = if (option.isSelected) PrimaryWhite.copy(alpha = 0.35f) else BorderGlass,
                shape = RoundedCornerShape(12.dp),
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = option.label,
                color = PrimaryWhite,
                fontSize = 14.sp,
                fontWeight = if (option.isSelected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (option.detail.isNotBlank()) {
                Text(
                    text = option.detail,
                    color = TextMuted,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (option.isSelected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Selected",
                tint = XPlayThemeValues.tokens.accent,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun SheetDragHandle() {
    Box(
        modifier = Modifier
            .padding(vertical = 10.dp)
            .size(width = 36.dp, height = 4.dp)
            .clip(CircleShape)
            .background(BorderGlassBadge),
    )
}
