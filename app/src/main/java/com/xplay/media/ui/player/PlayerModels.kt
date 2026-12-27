package com.xplay.media.ui.player

import android.content.Context
import android.content.pm.ActivityInfo
import android.net.Uri
import android.provider.OpenableColumns
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.TrackGroup
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import java.util.Locale

val PLAYBACK_SPEEDS = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f)

@OptIn(UnstableApi::class)
enum class AspectMode(
    val label: String,
    val resizeMode: Int,
    val fixedRatio: Float? = null,
) {
    FIT("Fit", AspectRatioFrameLayout.RESIZE_MODE_FIT),
    FILL("Fill", AspectRatioFrameLayout.RESIZE_MODE_ZOOM),
    STRETCH("Stretch", AspectRatioFrameLayout.RESIZE_MODE_FILL),
    RATIO_16_9("16:9", AspectRatioFrameLayout.RESIZE_MODE_FILL, 16f / 9f),
    RATIO_4_3("4:3", AspectRatioFrameLayout.RESIZE_MODE_FILL, 4f / 3f);

    fun next(): AspectMode {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

enum class PlayerOrientationMode(
    val label: String,
    val activityOrientation: Int,
) {
    AUTO("Auto", ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED),
    LANDSCAPE("Landscape", ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE),
    PORTRAIT("Portrait", ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT);

    fun next(): PlayerOrientationMode = when (this) {
        AUTO -> LANDSCAPE
        LANDSCAPE -> PORTRAIT
        PORTRAIT -> AUTO
    }
}

data class TrackOption(
    val id: String,
    val mediaTrackGroup: TrackGroup?,
    val trackIndex: Int,
    val label: String,
    val detail: String,
    val isSelected: Boolean,
    val isOffOption: Boolean = false,
)

fun extractTrackOptions(
    tracks: Tracks,
    trackType: @C.TrackType Int,
    includeOffOption: Boolean,
): List<TrackOption> {
    val options = mutableListOf<TrackOption>()
    var anySelected = false

    tracks.groups.forEachIndexed { groupIdx, group ->
        if (group.type != trackType) return@forEachIndexed
        for (trackIdx in 0 until group.length) {
            if (!group.isTrackSupported(trackIdx)) continue
            val format = group.getTrackFormat(trackIdx)
            val selected = group.isTrackSelected(trackIdx)
            if (selected) anySelected = true

            val languageName = format.language?.takeIf { it.isNotBlank() && it != C.LANGUAGE_UNDETERMINED }
                ?.let { code ->
                    val loc = Locale.forLanguageTag(code)
                    loc.displayLanguage.replaceFirstChar {
                        if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
                    }
                }

            val baseLabel = format.label?.takeIf { it.isNotBlank() }
                ?: languageName
                ?: if (trackType == C.TRACK_TYPE_AUDIO) "Audio Track ${options.size + 1}" else "Subtitle ${options.size + 1}"

            val codecLabel = when (format.sampleMimeType) {
                MimeTypes.AUDIO_AC3 -> "AC3"
                MimeTypes.AUDIO_E_AC3, MimeTypes.AUDIO_E_AC3_JOC -> "EAC3"
                MimeTypes.AUDIO_DTS, MimeTypes.AUDIO_DTS_HD, MimeTypes.AUDIO_DTS_EXPRESS -> "DTS"
                MimeTypes.AUDIO_TRUEHD -> "TrueHD"
                MimeTypes.AUDIO_FLAC -> "FLAC"
                MimeTypes.AUDIO_AAC -> "AAC"
                MimeTypes.AUDIO_MPEG -> "MP3"
                MimeTypes.AUDIO_OPUS -> "Opus"
                MimeTypes.AUDIO_VORBIS -> "Vorbis"
                MimeTypes.APPLICATION_SUBRIP -> "SRT"
                MimeTypes.TEXT_VTT -> "VTT"
                MimeTypes.TEXT_SSA -> "ASS/SSA"
                MimeTypes.APPLICATION_TTML -> "TTML"
                MimeTypes.APPLICATION_PGS -> "PGS"
                MimeTypes.APPLICATION_DVBSUBS -> "DVB"
                else -> format.sampleMimeType?.substringAfter('/')?.uppercase(Locale.US)
            }

            val channels = when (format.channelCount) {
                1 -> "Mono"
                2 -> "Stereo"
                6 -> "5.1"
                8 -> "7.1"
                else -> if (format.channelCount > 0) "${format.channelCount}ch" else null
            }

            val detailParts = buildList {
                if (languageName != null && languageName != baseLabel) add(languageName)
                if (codecLabel != null) add(codecLabel)
                if (trackType == C.TRACK_TYPE_AUDIO && channels != null) add(channels)
            }

            options += TrackOption(
                id = "${groupIdx}_$trackIdx",
                mediaTrackGroup = group.mediaTrackGroup,
                trackIndex = trackIdx,
                label = baseLabel,
                detail = detailParts.joinToString(" · "),
                isSelected = selected,
            )
        }
    }

    return if (includeOffOption) {
        listOf(
            TrackOption(
                id = "off",
                mediaTrackGroup = null,
                trackIndex = -1,
                label = "Off",
                detail = "Disable subtitles",
                isSelected = !anySelected,
                isOffOption = true,
            ),
        ) + options
    } else {
        options
    }
}

fun resolveSubtitleMimeType(context: Context, uri: Uri): String {
    val name = runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment.orEmpty()

    return when (name.substringAfterLast('.', "").lowercase(Locale.US)) {
        "vtt" -> MimeTypes.TEXT_VTT
        "ass", "ssa" -> MimeTypes.TEXT_SSA
        "ttml", "xml" -> MimeTypes.APPLICATION_TTML
        else -> MimeTypes.APPLICATION_SUBRIP
    }
}

fun resolveDisplayName(context: Context, uri: Uri): String =
    runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: "External Subtitle"

fun formatSpeedLabel(speed: Float): String =
    if (speed == 1.0f || speed == 2.0f) {
        String.format(Locale.US, "%.1f×", speed)
    } else {
        "${speed.toString().trimEnd('0').trimEnd('.')}×"
    }

fun formatSignedDelta(deltaMs: Long): String {
    val sign = if (deltaMs >= 0L) "+" else "-"
    val totalSec = kotlin.math.abs(deltaMs) / 1000L
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.US, "%s%d:%02d", sign, mins, secs)
}

fun formatRemainingNegative(remainingMs: Long): String {
    val totalSec = (remainingMs.coerceAtLeast(0L) / 1000L)
    val hours = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "-%d:%02d:%02d", hours, mins, secs)
    } else {
        String.format(Locale.US, "-%02d:%02d", mins, secs)
    }
}

enum class VideoSleepOption(val label: String, val minutes: Int, val endOfVideo: Boolean = false) {
    OFF("Off", 0),
    M15("15m", 15),
    M30("30m", 30),
    M45("45m", 45),
    M60("60m", 60),
    END_OF_VIDEO("End of video", 0, endOfVideo = true),
}

enum class DecoderChoice(val key: String, val label: String) {
    HW("HARDWARE", "HW Decoder"),
    SW("SOFTWARE", "SW Decoder"),
}
