@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package com.xplay.media.ui.music

import android.content.Intent
import android.media.audiofx.AudioEffect
import android.net.Uri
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import coil.compose.AsyncImage
import com.xplay.media.data.model.MediaFormatters
import com.xplay.media.playback.AudioPlaybackUiState
import com.xplay.media.playback.EqPreset
import com.xplay.media.playback.EqualizerUiState
import com.xplay.media.ui.components.AnimatedEqualizerBars
import com.xplay.media.ui.components.pressScale
import com.xplay.media.ui.player.PLAYBACK_SPEEDS
import com.xplay.media.ui.player.formatSpeedLabel
import com.xplay.media.ui.theme.BorderGlass
import com.xplay.media.ui.theme.BorderGlassBadge
import com.xplay.media.ui.theme.BorderGlassControl
import com.xplay.media.ui.theme.DividerSubtle
import com.xplay.media.ui.theme.MatteHairline
import com.xplay.media.ui.theme.MatteSurface
import com.xplay.media.ui.theme.OnPrimaryBlack
import com.xplay.media.ui.theme.PrimaryWhite
import com.xplay.media.ui.theme.ProgressTrack
import com.xplay.media.ui.theme.SurfaceGlassControl
import com.xplay.media.ui.theme.TextMuted
import com.xplay.media.ui.theme.TextSecondary
import com.xplay.media.ui.theme.XPlayThemeValues
import kotlinx.coroutines.flow.StateFlow

private enum class NowPlayingPanel {
    PLAYER,
    QUEUE,
    EQ,
}

/**
 * Real 5-band Equalizer & Bass Boost sheet bound to XPlayAudioService's audioSessionId.
 * Falls back cleanly to Android's system audio effect control panel if direct EQ is blocked.
 */
@Composable
fun AudioEqualizerSheet(
    eqStateFlow: StateFlow<EqualizerUiState>,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (EqPreset) -> Unit,
    onBandChange: (Short, Float) -> Unit,
    onBassBoostChange: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val eqState by eqStateFlow.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF16161B),
        contentColor = PrimaryWhite,
        scrimColor = Color.Black.copy(alpha = 0.62f),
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
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            EqualizerPanelContent(
                eqState = eqState,
                onToggleEnabled = onToggleEnabled,
                onSelectPreset = onSelectPreset,
                onBandChange = onBandChange,
                onBassBoostChange = onBassBoostChange,
            )
        }
    }
}

@Composable
internal fun EqualizerPanelContent(
    eqState: EqualizerUiState,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (EqPreset) -> Unit,
    onBandChange: (Short, Float) -> Unit,
    onBassBoostChange: (Float) -> Unit,
) {
    val context = LocalContext.current
    val accent = XPlayThemeValues.tokens.accent

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.GraphicEq,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "Equalizer & Bass Boost",
                    color = PrimaryWhite,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Switch(
                checked = eqState.isEnabled,
                onCheckedChange = onToggleEnabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = PrimaryWhite,
                    checkedTrackColor = accent,
                    uncheckedThumbColor = PrimaryWhite,
                    uncheckedTrackColor = MatteSurface,
                    uncheckedBorderColor = MatteHairline,
                ),
            )
        }

        if (!eqState.isSupported) {
            Text(
                text = "Direct 5-band audio effect control is restricted on this device. Open the system equalizer panel instead.",
                color = TextSecondary,
                fontSize = 13.sp,
            )
            TextButton(
                onClick = {
                    val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
                        putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
                        putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
                    }
                    runCatching { context.startActivity(intent) }
                },
            ) {
                Text("Open System Equalizer", color = accent, fontWeight = FontWeight.SemiBold)
            }
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EqPreset.entries.forEach { preset ->
                    val selected = preset == eqState.activePreset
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
                                onClick = { onSelectPreset(preset) },
                            )
                            .padding(horizontal = 13.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = preset.label,
                            color = if (selected) OnPrimaryBlack else PrimaryWhite,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                eqState.bands.forEach { band ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = band.label,
                            color = TextSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.width(50.dp),
                        )
                        Slider(
                            value = band.levelFraction,
                            onValueChange = { onBandChange(band.index, it) },
                            colors = SliderDefaults.colors(
                                thumbColor = PrimaryWhite,
                                activeTrackColor = accent,
                                inactiveTrackColor = ProgressTrack,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        val dbLabel = ((band.levelFraction - 0.5f) * 30f).toInt()
                        Text(
                            text = if (dbLabel >= 0) "+${dbLabel}dB" else "${dbLabel}dB",
                            color = TextMuted,
                            fontSize = 11.sp,
                            modifier = Modifier.width(42.dp),
                        )
                    }
                }
            }

            HorizontalDivider(color = DividerSubtle)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Bass Boost",
                    color = PrimaryWhite,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.width(86.dp),
                )
                Slider(
                    value = eqState.bassBoostStrength,
                    onValueChange = onBassBoostChange,
                    colors = SliderDefaults.colors(
                        thumbColor = PrimaryWhite,
                        activeTrackColor = accent,
                        inactiveTrackColor = ProgressTrack,
                    ),
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${(eqState.bassBoostStrength * 100).toInt()}%",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.width(38.dp),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(
                    onClick = {
                        val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
                            putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
                            putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
                        }
                        runCatching { context.startActivity(intent) }
                    },
                ) {
                    Text("System EQ", color = TextSecondary, fontSize = 12.sp)
                }
            }
        }
    }
}

/**
 * Expanded Now-Playing Audio Sheet opened when tapping the Mini-Player bar.
 * Collects audioStateFlow and eqStateFlow locally so XPlayRootShell and ModalBottomSheet
 * remain rock-solid and never dismiss or stutter when playback controls are tapped.
 * Queue and EQ toggle inline inside the same sheet; only drag-down, Back, or scrim tap closes it.
 */
@Composable
fun ExpandedNowPlayingSheet(
    audioStateFlow: StateFlow<AudioPlaybackUiState>,
    eqStateFlow: StateFlow<EqualizerUiState>,
    onSeekTo: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectQueueItem: (Int) -> Unit,
    onToggleEqEnabled: (Boolean) -> Unit,
    onSelectEqPreset: (EqPreset) -> Unit,
    onEqBandChange: (Short, Float) -> Unit,
    onBassBoostChange: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = XPlayThemeValues.tokens.accent
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val audioState by audioStateFlow.collectAsStateWithLifecycle()
    val eqState by eqStateFlow.collectAsStateWithLifecycle()

    var isDragging by remember { mutableStateOf(false) }
    var dragPosMs by remember { mutableLongStateOf(0L) }
    var activePanel by remember { mutableStateOf(NowPlayingPanel.PLAYER) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF16161B),
        contentColor = PrimaryWhite,
        scrimColor = Color.Black.copy(alpha = 0.62f),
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
                    text = when (activePanel) {
                        NowPlayingPanel.PLAYER -> "Now Playing"
                        NowPlayingPanel.QUEUE -> "Playing Queue (${audioState.queue.size})"
                        NowPlayingPanel.EQ -> "Equalizer"
                    },
                    color = accent,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            activePanel = if (activePanel == NowPlayingPanel.EQ) {
                                NowPlayingPanel.PLAYER
                            } else {
                                NowPlayingPanel.EQ
                            }
                        },
                    ) {
                        Icon(
                            Icons.Outlined.GraphicEq,
                            null,
                            tint = if (activePanel == NowPlayingPanel.EQ) accent else PrimaryWhite,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            "EQ",
                            color = if (activePanel == NowPlayingPanel.EQ) accent else PrimaryWhite,
                            fontSize = 12.sp,
                        )
                    }
                    TextButton(
                        onClick = {
                            activePanel = if (activePanel == NowPlayingPanel.QUEUE) {
                                NowPlayingPanel.PLAYER
                            } else {
                                NowPlayingPanel.QUEUE
                            }
                        },
                    ) {
                        Icon(
                            Icons.Outlined.QueueMusic,
                            null,
                            tint = if (activePanel == NowPlayingPanel.QUEUE) accent else PrimaryWhite,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            "Queue",
                            color = if (activePanel == NowPlayingPanel.QUEUE) accent else PrimaryWhite,
                            fontSize = 12.sp,
                        )
                    }
                }
            }

            when (activePanel) {
                NowPlayingPanel.EQ -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        EqualizerPanelContent(
                            eqState = eqState,
                            onToggleEnabled = onToggleEqEnabled,
                            onSelectPreset = onSelectEqPreset,
                            onBandChange = onEqBandChange,
                            onBassBoostChange = onBassBoostChange,
                        )
                    }
                }

                NowPlayingPanel.QUEUE -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(audioState.queue, key = { "${it.index}_${it.mediaId}" }) { entry ->
                            val isCurrent = entry.index == audioState.currentIndex
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isCurrent) SurfaceGlassControl else Color.Transparent)
                                    .clickable { onSelectQueueItem(entry.index) }
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                if (isCurrent) {
                                    AnimatedEqualizerBars(isPlaying = audioState.isPlaying, color = accent)
                                } else {
                                    Text(
                                        text = "${entry.index + 1}",
                                        color = TextMuted,
                                        fontSize = 12.sp,
                                        modifier = Modifier.width(16.dp),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.title,
                                        color = if (isCurrent) accent else PrimaryWhite,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = entry.artist.ifBlank { "Local audio" },
                                        color = TextMuted,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }

                NowPlayingPanel.PLAYER -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 36.dp)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF1C1C22))
                            .border(1.dp, BorderGlass, RoundedCornerShape(18.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MusicNote,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(52.dp),
                        )
                        audioState.artworkUri?.let { art ->
                            AsyncImage(
                                model = Uri.parse(art),
                                contentDescription = audioState.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = audioState.title,
                            color = PrimaryWhite,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = audioState.artist.ifBlank { "Local audio" },
                            color = TextMuted,
                            fontSize = 13.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (activePanel != NowPlayingPanel.EQ) {
                // Seek Slider
                val shownPos = if (isDragging) dragPosMs else audioState.positionMs
                val safeDur = audioState.durationMs.coerceAtLeast(1L)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Slider(
                        value = (shownPos.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f),
                        onValueChange = { frac ->
                            isDragging = true
                            dragPosMs = (frac * safeDur).toLong()
                        },
                        onValueChangeFinished = {
                            isDragging = false
                            onSeekTo(dragPosMs)
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = PrimaryWhite,
                            activeTrackColor = accent,
                            inactiveTrackColor = ProgressTrack,
                        ),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(MediaFormatters.formatTimestamp(shownPos), color = TextSecondary, fontSize = 11.5.sp)
                        Text(MediaFormatters.formatTimestamp(audioState.durationMs), color = TextMuted, fontSize = 11.5.sp)
                    }
                }

                // Transport row with full 48.dp touch targets so taps never slip to the scrim
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TransportIconButton(
                        onClick = onToggleShuffle,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shuffle,
                            contentDescription = "Shuffle",
                            tint = if (audioState.isShuffleEnabled) accent else TextSecondary,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    TransportIconButton(
                        onClick = onPrevious,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Previous",
                            tint = PrimaryWhite,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                    val playInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .size(62.dp)
                            .pressScale(playInteraction, pressedScale = 0.92f)
                            .clip(CircleShape)
                            .background(PrimaryWhite)
                            .clickable(
                                interactionSource = playInteraction,
                                indication = null,
                                onClick = onTogglePlayPause,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (audioState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (audioState.isPlaying) "Pause" else "Play",
                            tint = OnPrimaryBlack,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                    TransportIconButton(
                        enabled = audioState.hasNext,
                        onClick = onNext,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Next",
                            tint = if (audioState.hasNext) PrimaryWhite else TextMuted.copy(alpha = 0.45f),
                            modifier = Modifier.size(34.dp),
                        )
                    }
                    val repeatIcon = if (audioState.repeatMode == Player.REPEAT_MODE_ONE) {
                        Icons.Outlined.RepeatOne
                    } else {
                        Icons.Outlined.Repeat
                    }
                    TransportIconButton(
                        onClick = onToggleRepeat,
                    ) {
                        Icon(
                            imageVector = repeatIcon,
                            contentDescription = "Repeat mode",
                            tint = if (audioState.repeatMode != Player.REPEAT_MODE_OFF) accent else TextSecondary,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }

                // Playback speed chips
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    PLAYBACK_SPEEDS.forEach { spd ->
                        val active = kotlin.math.abs(spd - audioState.playbackSpeed) < 0.01f
                        val chipInteraction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .pressScale(chipInteraction, pressedScale = 0.94f)
                                .clip(CircleShape)
                                .background(if (active) PrimaryWhite else SurfaceGlassControl)
                                .clickable(
                                    interactionSource = chipInteraction,
                                    indication = null,
                                    onClick = { onSelectSpeed(spd) },
                                )
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = formatSpeedLabel(spd),
                                color = if (active) OnPrimaryBlack else TextSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TransportIconButton(
    enabled: Boolean = true,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(48.dp)
            .pressScale(interaction, pressedScale = 0.9f)
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
