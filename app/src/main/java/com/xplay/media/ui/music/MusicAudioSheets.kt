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
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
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
    skipSilenceEnabled: Boolean = false,
    onToggleSkipSilence: (Boolean) -> Unit = {},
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
    var showSpeedSheet by rememberSaveable { mutableStateOf(false) }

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
                            "Equalizer",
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
                            "Queue",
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
                            contentDescription = "Audio track artwork placeholder",
                            tint = TextMuted,
                            modifier = Modifier.size(52.dp),
                        )
                        val artModel: Any? = remember(audioState.mediaUri, audioState.artworkUri) {
                            audioState.mediaUri?.takeIf { it.isNotBlank() }?.let {
                                com.xplay.media.ui.components.EmbeddedAudioArtRequest(it)
                            } ?: audioState.artworkUri?.let { Uri.parse(it) }
                        }
                        if (artModel != null) {
                            AsyncImage(
                                model = artModel,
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

                // Single compact matte smoked-glass Speed pill button (design_refs/10_now_playing_speed_pill.png)
                val speed = audioState.playbackSpeed.coerceIn(0.25f, 3.0f)
                val isNormalSpeed = abs(speed - 1.0f) < 0.005f
                val speedPillLabel = if (isNormalSpeed) "Speed" else "Speed · ${formatCompactMusicSpeed(speed)}"
                val speedInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        modifier = Modifier
                            .pressScale(speedInteraction, pressedScale = 0.94f)
                            .clip(CircleShape)
                            .background(Color(0xFF1E1E24))
                            .border(
                                width = 1.dp,
                                color = if (isNormalSpeed) Color(0xFF2E2E36) else accent.copy(alpha = 0.6f),
                                shape = CircleShape,
                            )
                            .clickable(
                                interactionSource = speedInteraction,
                                indication = null,
                                onClick = { showSpeedSheet = true },
                            )
                            .padding(start = 10.dp, end = 18.dp, top = 7.dp, bottom = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SpeedPillGlyph(accent = if (isNormalSpeed) PrimaryWhite else accent)
                        Text(
                            text = speedPillLabel,
                            color = PrimaryWhite,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }

    if (showSpeedSheet) {
        PlaybackSpeedSheet(
            currentSpeed = audioState.playbackSpeed.coerceIn(0.25f, 3.0f),
            skipSilenceEnabled = skipSilenceEnabled,
            onSelectSpeed = onSelectSpeed,
            onToggleSkipSilence = onToggleSkipSilence,
            onDismiss = { showSpeedSheet = false },
        )
    }
}

private val MUSIC_SPEED_ROW_1 = listOf(0.5f, 0.75f, 1.0f, 1.25f)
private val MUSIC_SPEED_ROW_2 = listOf(1.5f, 1.75f, 2.0f, 2.5f, 3.0f)

/**
 * Compact vertical +/- capsule glyph matching design_refs/10_now_playing_speed_pill.png.
 */
@Composable
private fun SpeedPillGlyph(accent: Color) {
    Column(
        modifier = Modifier
            .size(width = 20.dp, height = 30.dp)
            .clip(CircleShape)
            .background(Color(0xFF2A2A32)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        Text(
            text = "+",
            color = PrimaryWhite.copy(alpha = 0.85f),
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 8.sp,
        )
        Box(
            modifier = Modifier
                .size(width = 11.dp, height = 4.dp)
                .clip(CircleShape)
                .background(accent),
        )
        Text(
            text = "−",
            color = PrimaryWhite.copy(alpha = 0.85f),
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 8.sp,
        )
    }
}

/**
 * Expanded Playback Speed bottom sheet matching design_refs/11_playback_speed_sheet.png.
 * Hosted as its own ModalBottomSheet above ExpandedNowPlayingSheet so adjusting speed
 * or tapping Done never dismisses Now Playing unintentionally.
 */
@Composable
private fun PlaybackSpeedSheet(
    currentSpeed: Float,
    skipSilenceEnabled: Boolean,
    onSelectSpeed: (Float) -> Unit,
    onToggleSkipSilence: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = XPlayThemeValues.tokens.accent
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var sliderSpeed by remember { mutableFloatStateOf(snapSpeedStep(currentSpeed)) }

    LaunchedEffect(currentSpeed) {
        sliderSpeed = snapSpeedStep(currentSpeed)
    }

    val speedDescriptor = when {
        sliderSpeed < 0.99f -> "Slow"
        sliderSpeed <= 1.01f -> "Normal"
        else -> "Fast"
    }

    fun applySpeed(target: Float) {
        val snapped = snapSpeedStep(target)
        sliderSpeed = snapped
        onSelectSpeed(snapped)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = Color(0xFF141418),
        contentColor = PrimaryWhite,
        scrimColor = Color.Black.copy(alpha = 0.50f),
        dragHandle = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .padding(vertical = 10.dp)
                        .size(width = 36.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF2E2E36)),
                )
                HorizontalDivider(thickness = 1.dp, color = Color(0xFF25252E))
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 14.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header: Playback Speed + Reset pill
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
                val resetInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .pressScale(resetInteraction, pressedScale = 0.94f)
                        .clip(CircleShape)
                        .background(Color(0xFF232329))
                        .clickable(
                            interactionSource = resetInteraction,
                            indication = null,
                            onClick = { applySpeed(1.0f) },
                        )
                        .padding(horizontal = 16.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = "Reset",
                        color = if (abs(sliderSpeed - 1.0f) < 0.005f) TextMuted else PrimaryWhite,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            // Large centered live readout + descriptor
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = String.format(Locale.US, "%.2f×", sliderSpeed),
                    color = PrimaryWhite,
                    fontSize = 38.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = speedDescriptor,
                    color = TextSecondary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                )
            }

            // Slider row flanked by circular - / + buttons (±0.05× per tap) + tick labels
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SpeedStepCircleButton(
                        isPlus = false,
                        enabled = sliderSpeed > 0.255f,
                        onClick = { applySpeed(sliderSpeed - 0.05f) },
                    )
                    Slider(
                        value = sliderSpeed,
                        valueRange = 0.25f..3.0f,
                        onValueChange = { raw ->
                            val snapped = snapSpeedStep(raw)
                            if (abs(snapped - sliderSpeed) >= 0.005f) {
                                sliderSpeed = snapped
                                onSelectSpeed(snapped)
                            }
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = PrimaryWhite,
                            activeTrackColor = accent,
                            inactiveTrackColor = Color(0xFF2B2B33),
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    SpeedStepCircleButton(
                        isPlus = true,
                        enabled = sliderSpeed < 2.995f,
                        onClick = { applySpeed(sliderSpeed + 0.05f) },
                    )
                }

                // Mathematically aligned tick marks & labels (0.25×, 1.0×, 2.0×, 3.0×)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 56.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        for (i in 0..11) {
                            val isMajor = i == 0 || i == 3 || i == 7 || i == 11
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(if (isMajor) 8.dp else 5.dp)
                                    .background(if (isMajor) TextSecondary.copy(alpha = 0.7f) else Color(0xFF34343E)),
                            )
                        }
                    }
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth().height(16.dp)) {
                        val widthDp = maxWidth
                        listOf(
                            0.25f to "0.25×",
                            1.0f to "1.0×",
                            2.0f to "2.0×",
                            3.0f to "3.0×",
                        ).forEach { (value, label) ->
                            val frac = (value - 0.25f) / 2.75f
                            val isEnd = value == 3.0f
                            val isStart = value == 0.25f
                            val xOffset = when {
                                isStart -> 0.dp
                                isEnd -> (widthDp - 34.dp).coerceAtLeast(0.dp)
                                else -> (widthDp * frac - 15.dp).coerceAtLeast(0.dp)
                            }
                            Text(
                                text = label,
                                color = if (abs(sliderSpeed - value) < 0.03f) PrimaryWhite else TextMuted,
                                fontSize = 11.sp,
                                fontWeight = if (abs(sliderSpeed - value) < 0.03f) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.offset(x = xOffset),
                            )
                        }
                    }
                }
            }

            // 2-row preset chips (Row 1: 0.5×–1.25×, Row 2: 1.5×–3.0×)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MUSIC_SPEED_ROW_1.forEach { preset ->
                        SpeedPresetChip(
                            preset = preset,
                            selected = abs(sliderSpeed - preset) < 0.01f,
                            onClick = { applySpeed(preset) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MUSIC_SPEED_ROW_2.forEach { preset ->
                        SpeedPresetChip(
                            preset = preset,
                            selected = abs(sliderSpeed - preset) < 0.01f,
                            onClick = { applySpeed(preset) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = Color(0xFF25252E))

            // Real Skip Silence toggle wired to ExoPlayer.skipSilenceEnabled via UserPrefs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = { onToggleSkipSilence(!skipSilenceEnabled) })
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Skip silence",
                        color = PrimaryWhite,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Auto-skip quiet gaps",
                        color = TextMuted,
                        fontSize = 12.5.sp,
                    )
                }
                Switch(
                    checked = skipSilenceEnabled,
                    onCheckedChange = onToggleSkipSilence,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = PrimaryWhite,
                        checkedTrackColor = accent,
                        uncheckedThumbColor = Color(0xFF94949E),
                        uncheckedTrackColor = Color(0xFF232329),
                        uncheckedBorderColor = Color(0xFF34343E),
                    ),
                )
            }

            // Full-width solid white Done pill button
            val doneInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .pressScale(doneInteraction, pressedScale = 0.97f)
                    .clip(CircleShape)
                    .background(PrimaryWhite)
                    .clickable(
                        interactionSource = doneInteraction,
                        indication = null,
                        onClick = onDismiss,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Done",
                    color = OnPrimaryBlack,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun SpeedStepCircleButton(
    isPlus: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(40.dp)
            .pressScale(interaction, pressedScale = 0.90f)
            .clip(CircleShape)
            .background(Color(0xFF232329))
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (isPlus) Icons.Rounded.Add else Icons.Rounded.Remove,
            contentDescription = if (isPlus) "Increase speed" else "Decrease speed",
            tint = if (enabled) PrimaryWhite else TextMuted.copy(alpha = 0.45f),
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun SpeedPresetChip(
    preset: Float,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .height(38.dp)
            .pressScale(interaction, pressedScale = 0.94f)
            .clip(CircleShape)
            .background(if (selected) PrimaryWhite else Color(0xFF1F1F26))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = formatCompactMusicSpeed(preset),
            color = if (selected) OnPrimaryBlack else Color(0xFFA8A8B3),
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

private fun snapSpeedStep(value: Float): Float =
    ((value / 0.05f).roundToInt() * 0.05f).coerceIn(0.25f, 3.0f)

private fun formatCompactMusicSpeed(speed: Float): String {
    val rounded = (speed * 100f).roundToInt() / 100f
    val raw = if (abs(rounded - rounded.toInt()) < 0.005f) {
        "${rounded.toInt()}.0"
    } else {
        String.format(Locale.US, "%.2f", rounded).trimEnd('0')
    }
    return "${raw}×"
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
