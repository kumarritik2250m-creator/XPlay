package com.xplay.media.ui.player

import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.ColorInfo
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import com.xplay.media.ui.theme.PrimaryWhite
import com.xplay.media.ui.theme.TextMuted
import com.xplay.media.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Non-Compose telemetry bucket updated by Media3 [AnalyticsListener].
 * Polled exclusively inside the leaf [StatsForNerdsOverlay] every 1000ms while visible.
 */
@Stable
class PlayerTelemetryState {
    @Volatile var videoDecoderName: String? = null
    @Volatile var audioDecoderName: String? = null
    @Volatile var totalDroppedFrames: Int = 0
    @Volatile var videoFormat: Format? = null
    @Volatile var audioFormat: Format? = null

    fun reset() {
        videoDecoderName = null
        audioDecoderName = null
        totalDroppedFrames = 0
        videoFormat = null
        audioFormat = null
    }
}

@Immutable
private data class StatsSnapshot(
    val videoLine1: String = "Codec: N/A",
    val videoLine2: String = "Decoder: N/A",
    val audioLine1: String = "Codec: N/A",
    val audioLine2: String = "Decoder: N/A",
    val playbackLine1: String = "Bitrate: N/A · Drops: 0",
    val playbackLine2: String = "Buffer: 0.0s",
)

@OptIn(UnstableApi::class)
fun createStatsAnalyticsListener(telemetry: PlayerTelemetryState): AnalyticsListener =
    object : AnalyticsListener {
        override fun onVideoDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long,
        ) {
            telemetry.videoDecoderName = decoderName
        }

        override fun onAudioDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long,
        ) {
            telemetry.audioDecoderName = decoderName
        }

        override fun onDroppedVideoFrames(
            eventTime: AnalyticsListener.EventTime,
            droppedFrames: Int,
            elapsedMs: Long,
        ) {
            telemetry.totalDroppedFrames += droppedFrames
        }

        override fun onVideoInputFormatChanged(
            eventTime: AnalyticsListener.EventTime,
            format: Format,
            decoderReuseEvaluation: DecoderReuseEvaluation?,
        ) {
            telemetry.videoFormat = format
        }

        override fun onAudioInputFormatChanged(
            eventTime: AnalyticsListener.EventTime,
            format: Format,
            decoderReuseEvaluation: DecoderReuseEvaluation?,
        ) {
            telemetry.audioFormat = format
        }
    }

/**
 * Compact matte OLED telemetry card anchored top-left inside the video player.
 * Performs zero polling and zero allocations when [visible] is false.
 */
@OptIn(UnstableApi::class)
@Composable
fun StatsForNerdsOverlay(
    visible: Boolean,
    player: ExoPlayer,
    telemetry: PlayerTelemetryState,
    accent: Color,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var snapshot by remember { mutableStateOf(StatsSnapshot()) }

    LaunchedEffect(visible, player) {
        if (!visible) return@LaunchedEffect
        while (true) {
            snapshot = buildStatsSnapshot(player, telemetry)
            delay(1_000L)
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(130)),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 236.dp, max = 310.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xD1111116))
                .border(1.dp, Color(0xFF2A2A35), RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            // Header uses bundled Inter/Sans-Serif
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Stats for Nerds",
                    color = accent,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.3.sp,
                )
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1F1F26))
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close Stats for Nerds",
                        tint = PrimaryWhite,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }

            HorizontalDivider(thickness = 1.dp, color = Color(0xFF23232D))

            TelemetrySection(label = "VIDEO", line1 = snapshot.videoLine1, line2 = snapshot.videoLine2)
            TelemetrySection(label = "AUDIO", line1 = snapshot.audioLine1, line2 = snapshot.audioLine2)
            TelemetrySection(label = "PLAYBACK", line1 = snapshot.playbackLine1, line2 = snapshot.playbackLine2)
        }
    }
}

@Composable
private fun TelemetrySection(
    label: String,
    line1: String,
    line2: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = label,
            color = TextMuted,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
        )
        Text(
            text = line1,
            color = PrimaryWhite,
            fontSize = 10.5.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = line2,
            color = TextSecondary,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(UnstableApi::class)
private fun buildStatsSnapshot(
    player: ExoPlayer,
    telemetry: PlayerTelemetryState,
): StatsSnapshot {
    val vFmt = player.videoFormat ?: telemetry.videoFormat
    val aFmt = player.audioFormat ?: telemetry.audioFormat

    val vCodec = mapVideoCodec(vFmt?.sampleMimeType)
    val res = if (vFmt != null && vFmt.width > 0 && vFmt.height > 0) {
        "${vFmt.width}×${vFmt.height}"
    } else {
        "N/A"
    }
    val fps = if (vFmt != null && vFmt.frameRate > 0f) {
        String.format(Locale.US, "%.2ffps", vFmt.frameRate)
    } else {
        "N/A"
    }
    val hdr = mapHdrTag(vFmt?.colorInfo)
    val vDec = formatVideoDecoderLabel(telemetry.videoDecoderName)

    val aCodec = mapAudioCodec(aFmt?.sampleMimeType)
    val ch = mapChannelLayout(aFmt?.channelCount ?: Format.NO_VALUE)
    val sr = if (aFmt != null && aFmt.sampleRate > 0) {
        val khz = aFmt.sampleRate / 1000.0
        if (khz % 1.0 == 0.0) "${khz.toInt()} kHz" else String.format(Locale.US, "%.1f kHz", khz)
    } else {
        "N/A"
    }
    val aDec = formatAudioDecoderLabel(telemetry.audioDecoderName)

    val rawBitrate = (vFmt?.bitrate?.takeIf { it > 0 } ?: 0).toLong() +
        (aFmt?.bitrate?.takeIf { it > 0 } ?: 0).toLong()
    val bitrateText = formatTelemetryBitrate(rawBitrate)
    val drops = telemetry.totalDroppedFrames
    val bufferAheadSec = ((player.bufferedPosition - player.currentPosition).coerceAtLeast(0L)) / 1000.0
    val bufferText = String.format(Locale.US, "%.1fs", bufferAheadSec)

    return StatsSnapshot(
        videoLine1 = "$vCodec · $res · $fps · $hdr",
        videoLine2 = "Dec: $vDec",
        audioLine1 = "$aCodec · $ch · $sr",
        audioLine2 = "Dec: $aDec",
        playbackLine1 = "Rate: $bitrateText · Drop: $drops",
        playbackLine2 = "Buffer ahead: $bufferText",
    )
}

private fun mapVideoCodec(mimeType: String?): String {
    val lower = mimeType?.lowercase(Locale.US) ?: return "N/A"
    return when {
        lower.contains("hevc") || lower.contains("h265") -> "HEVC"
        lower.contains("avc") || lower.contains("h264") -> "H.264"
        lower.contains("vp9") -> "VP9"
        lower.contains("vp8") -> "VP8"
        lower.contains("av01") || lower.contains("av1") -> "AV1"
        lower.contains("mp4v") -> "MPEG-4"
        lower.contains("mpeg2") -> "MPEG-2"
        else -> lower.substringAfter('/').uppercase(Locale.US)
    }
}

private fun mapAudioCodec(mimeType: String?): String {
    val lower = mimeType?.lowercase(Locale.US) ?: return "N/A"
    return when {
        lower.contains("mp4a") || lower.contains("aac") -> "AAC"
        lower.contains("eac3-joc") -> "E-AC-3 JOC"
        lower.contains("eac3") -> "E-AC-3"
        lower.contains("ac3") -> "AC-3"
        lower.contains("dts.hd") || lower.contains("dtshd") -> "DTS-HD"
        lower.contains("dts") -> "DTS"
        lower.contains("true-hd") || lower.contains("truehd") -> "TrueHD"
        lower.contains("opus") -> "Opus"
        lower.contains("flac") -> "FLAC"
        lower.contains("vorbis") -> "Vorbis"
        lower.contains("mpeg") -> "MP3"
        lower.contains("raw") || lower.contains("pcm") -> "PCM"
        else -> lower.substringAfter('/').uppercase(Locale.US)
    }
}

@OptIn(UnstableApi::class)
private fun mapHdrTag(colorInfo: ColorInfo?): String = when (colorInfo?.colorTransfer) {
    C.COLOR_TRANSFER_ST2084 -> "HDR10"
    C.COLOR_TRANSFER_HLG -> "HLG"
    else -> "SDR"
}

private fun mapChannelLayout(channelCount: Int): String = when (channelCount) {
    1 -> "1.0"
    2 -> "2.0"
    6 -> "5.1"
    8 -> "7.1"
    in 3..16 -> "${channelCount}ch"
    else -> "N/A"
}

private fun shortenDecoderName(name: String): String {
    val trimmed = name.substringAfterLast('.').ifBlank { name }
    return if (trimmed.length > 18) trimmed.take(17) + "…" else trimmed
}

private fun formatVideoDecoderLabel(decoderName: String?): String {
    val name = decoderName?.takeIf { it.isNotBlank() } ?: return "N/A"
    val lower = name.lowercase(Locale.US)
    val kind = if (
        lower.startsWith("omx.google.") ||
        lower.startsWith("c2.android.") ||
        lower.contains(".sw.") ||
        lower.contains("ffmpeg")
    ) {
        "SW"
    } else {
        "HW"
    }
    return "$kind · ${shortenDecoderName(name)}"
}

private fun formatAudioDecoderLabel(decoderName: String?): String {
    val name = decoderName?.takeIf { it.isNotBlank() } ?: return "N/A"
    val lower = name.lowercase(Locale.US)
    val kind = when {
        lower.contains("ffmpeg") -> "FFmpeg"
        lower.startsWith("omx.google.") ||
            lower.startsWith("c2.android.") ||
            lower.contains(".sw.") -> "SW"
        else -> "HW"
    }
    return "$kind · ${shortenDecoderName(name)}"
}

private fun formatTelemetryBitrate(bps: Long): String = when {
    bps >= 1_000_000L -> String.format(Locale.US, "%.2f Mbps", bps / 1_000_000.0)
    bps >= 1_000L -> String.format(Locale.US, "%d Kbps", bps / 1_000L)
    else -> "N/A"
}
