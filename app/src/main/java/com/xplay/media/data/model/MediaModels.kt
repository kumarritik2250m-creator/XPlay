package com.xplay.media.data.model

import java.util.Locale

enum class MediaKind {
    VIDEO,
    AUDIO;

    fun keyFor(mediaStoreId: Long): String = "${name}:$mediaStoreId"
}

data class VideoItem(
    val mediaStoreId: Long,
    val contentUri: String,
    val displayName: String,
    val title: String,
    val bucketId: String,
    val bucketName: String,
    val relativePath: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val mimeType: String,
    val dateModifiedSec: Long,
    val dateAddedSec: Long,
    val hasMultipleAudioTracks: Boolean = false,
    val hasSubtitleTracks: Boolean = false,
    val progressMs: Long = 0L,
    val lastPlayedAtMs: Long = 0L,
    val isWatched: Boolean = false,
) {
    val mediaKey: String get() = MediaKind.VIDEO.keyFor(mediaStoreId)

    val progressFraction: Float
        get() = if (durationMs > 0L) {
            (progressMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    val isResumable: Boolean
        get() = progressMs > 0L && !isWatched && progressFraction < 0.95f

    val resolutionBadge: String?
        get() {
            val maxDim = maxOf(width, height)
            val minDim = minOf(width, height)
            return when {
                maxDim >= 3800 || minDim >= 2100 -> "4K"
                maxDim >= 2500 || minDim >= 1400 -> "2K"
                maxDim >= 1900 || minDim >= 1000 -> "1080p"
                maxDim >= 1200 || minDim >= 700 -> "HD"
                minDim > 0 -> "${minDim}p"
                else -> null
            }
        }

    val formatBadge: String
        get() {
            val ext = displayName.substringAfterLast('.', "").uppercase(Locale.US)
            if (ext.isNotBlank() && ext.length <= 5) return ext
            return when {
                mimeType.contains("matroska", ignoreCase = true) -> "MKV"
                mimeType.contains("mp4", ignoreCase = true) -> "MP4"
                mimeType.contains("webm", ignoreCase = true) -> "WEBM"
                mimeType.contains("quicktime", ignoreCase = true) -> "MOV"
                else -> "VIDEO"
            }
        }

    val formattedSize: String get() = MediaFormatters.formatBytes(sizeBytes)
    val formattedDuration: String get() = MediaFormatters.formatTimestamp(durationMs)
    val formattedTimeLeft: String
        get() = MediaFormatters.formatRemaining((durationMs - progressMs).coerceAtLeast(0L))
    val formattedResumeAt: String get() = MediaFormatters.formatTimestamp(progressMs)
}

data class AudioItem(
    val mediaStoreId: Long,
    val contentUri: String,
    val displayName: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val bucketName: String,
    val relativePath: String = "",
    val sizeBytes: Long,
    val durationMs: Long,
    val mimeType: String,
    val dateModifiedSec: Long,
    val progressMs: Long = 0L,
    val lastPlayedAtMs: Long = 0L,
) {
    val mediaKey: String get() = MediaKind.AUDIO.keyFor(mediaStoreId)
    val formattedSize: String get() = MediaFormatters.formatBytes(sizeBytes)
    val formattedDuration: String get() = MediaFormatters.formatTimestamp(durationMs)

    val formatBadge: String
        get() {
            val ext = displayName.substringAfterLast('.', "").uppercase(Locale.US)
            if (ext.isNotBlank() && ext.length <= 5) return ext
            return when {
                mimeType.contains("flac", ignoreCase = true) -> "FLAC"
                mimeType.contains("mp4", ignoreCase = true) || mimeType.contains("m4a", ignoreCase = true) -> "M4A"
                mimeType.contains("mpeg", ignoreCase = true) || mimeType.contains("mp3", ignoreCase = true) -> "MP3"
                mimeType.contains("wav", ignoreCase = true) -> "WAV"
                mimeType.contains("ogg", ignoreCase = true) -> "OGG"
                mimeType.contains("opus", ignoreCase = true) -> "OPUS"
                else -> "AUDIO"
            }
        }

    val isLossless: Boolean
        get() = formatBadge in setOf("FLAC", "WAV", "ALAC", "APE", "AIFF") ||
            mimeType.contains("flac", ignoreCase = true) ||
            mimeType.contains("wav", ignoreCase = true)

    val isExtracted: Boolean
        get() = relativePath.contains("Music/XPlay", ignoreCase = true) ||
            bucketName.equals("XPlay", ignoreCase = true) ||
            bucketName.contains("XPlay", ignoreCase = true)
}

data class VideoFolderSummary(
    val bucketId: String,
    val bucketName: String,
    val videoCount: Int,
    val totalSizeBytes: Long,
    val previewUris: List<String>,
    val latestModifiedSec: Long,
) {
    val formattedSize: String get() = MediaFormatters.formatBytes(totalSizeBytes)
    val formattedSummary: String
        get() {
            val noun = if (videoCount == 1) "video" else "videos"
            return "$videoCount $noun · $formattedSize"
        }
}

data class ManagedFolderEntry(
    val bucketName: String,
    val videoCount: Int,
    val audioCount: Int,
    val totalSizeBytes: Long,
    val isHidden: Boolean,
) {
    val formattedSize: String get() = MediaFormatters.formatBytes(totalSizeBytes)
    val summary: String
        get() = buildString {
            if (videoCount > 0) append("$videoCount ${if (videoCount == 1) "video" else "videos"}")
            if (videoCount > 0 && audioCount > 0) append(" · ")
            if (audioCount > 0) append("$audioCount audio")
            append(" · $formattedSize")
        }
}

enum class VideoSortOrder(val key: String, val label: String) {
    DATE_NEWEST("DATE_NEWEST", "Date (Newest)"),
    DATE_OLDEST("DATE_OLDEST", "Date (Oldest)"),
    NAME_ASC("NAME_ASC", "Name (A–Z)"),
    SIZE_DESC("SIZE_DESC", "Size (Largest)"),
    DURATION_DESC("DURATION_DESC", "Duration (Longest)");

    companion object {
        fun fromKey(key: String?): VideoSortOrder =
            entries.firstOrNull { it.key == key } ?: DATE_NEWEST
    }
}

data class VideoMonthGroup(
    val monthKey: String,
    val label: String,
    val videos: List<VideoItem>,
)

data class AudioArtistGroup(
    val name: String,
    val artworkAlbumId: Long,
    val tracks: List<AudioItem>,
)

data class AudioAlbumGroup(
    val albumId: Long,
    val name: String,
    val artist: String,
    val tracks: List<AudioItem>,
)

data class MediaScanState(
    val hasVideoPermission: Boolean = false,
    val hasAudioPermission: Boolean = false,
    val isScanning: Boolean = false,
    val videos: List<VideoItem> = emptyList(),
    val sortedVideos: List<VideoItem> = emptyList(),
    val sortedVideoMonthGroups: List<VideoMonthGroup> = emptyList(),
    val audioTracks: List<AudioItem> = emptyList(),
    val audioFolders: List<String> = emptyList(),
    val audioArtistGroups: List<AudioArtistGroup> = emptyList(),
    val audioAlbumGroups: List<AudioAlbumGroup> = emptyList(),
    val allVideosRaw: List<VideoItem> = emptyList(),
    val allAudioRaw: List<AudioItem> = emptyList(),
    val videoFolders: List<VideoFolderSummary> = emptyList(),
    val managedFolders: List<ManagedFolderEntry> = emptyList(),
    val lastWatchedVideo: VideoItem? = null,
    val lastScannedAtMs: Long = 0L,
    val isDbSynced: Boolean = false,
    val errorMessage: String? = null,
    val totalVideoBytes: Long = 0L,
    val totalAudioBytes: Long = 0L,
    val totalFolderCount: Int = 0,
) {
    val hasAnyPermission: Boolean get() = hasVideoPermission || hasAudioPermission
    val hasAllPermissions: Boolean get() = hasVideoPermission && hasAudioPermission
    val totalMediaBytes: Long get() = totalVideoBytes + totalAudioBytes
}

object MediaFormatters {
    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.1f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun formatTimestamp(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatRemaining(remainingMs: Long): String {
        val totalMinutes = ((remainingMs + 59_999L) / 60_000L).coerceAtLeast(0L)
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return when {
            hours > 0L && minutes > 0L -> "${hours}h ${minutes}m left"
            hours > 0L -> "${hours}h left"
            totalMinutes > 0L -> "${totalMinutes}m left"
            else -> "0m left"
        }
    }
}
