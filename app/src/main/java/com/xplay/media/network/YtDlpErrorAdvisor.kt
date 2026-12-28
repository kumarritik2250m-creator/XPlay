package com.xplay.media.network

import android.content.Context
import com.yausername.youtubedl_android.YoutubeDL
import java.util.Locale

enum class ErrorFixAction(val label: String) {
    UPDATE_AND_RETRY("Update & Retry"),
    RETRY("Retry"),
    TRY_720P("Try 720p"),
    TRY_AUDIO("Try Audio"),
    TRY_AUTO_MP4("Try Auto MP4"),
}

data class YtDlpErrorDiagnosis(
    val shortTitle: String,
    val subtitle: String,
    val cardErrorLine: String,
    val inlineFixHint: String,
    val explanation: String,
    val steps: List<String>,
    val primaryAction: ErrorFixAction,
    val secondaryAction: ErrorFixAction?,
    val primaryErrorPreview: String,
    val fullTechnicalLog: String,
)

/**
 * Classifies yt-dlp errors into clear plain-language diagnoses and actionable fixes
 * while stripping noisy outdated-warning prefixes from the primary error line.
 */
object YtDlpErrorAdvisor {

    private val HEIGHT_REGEX = Regex("""(\d{3,4})p""", RegexOption.IGNORE_CASE)
    private val OUTDATED_WARNING_REGEX = Regex(
        """warning:\s*your yt-dlp version.*""",
        RegexOption.IGNORE_CASE,
    )
    private val HTTP_CODE_REGEX = Regex("""HTTP Error\s+(\d{3})""", RegexOption.IGNORE_CASE)

    fun getInstalledVersion(context: Context): String? {
        return runCatching { YoutubeDL.getInstance().version(context) }
            .getOrNull()
            ?.trim()
            ?.takeIf { it.isNotBlank() }
    }

    fun diagnose(
        fullError: String?,
        recentLogs: List<String>,
        installedVersion: String?,
        mediaType: String,
        qualityLabel: String = "",
    ): YtDlpErrorDiagnosis {
        val cleanVersion = installedVersion?.trim()?.takeIf { it.isNotBlank() }
        val isAudioTask = mediaType.equals("AUDIO", ignoreCase = true)
        val rawCombined = buildString {
            if (!fullError.isNullOrBlank()) appendLine(fullError.trim())
            recentLogs.forEach { line ->
                if (line.isNotBlank()) appendLine(line.trim())
            }
        }.trim()
        val lower = rawCombined.lowercase(Locale.US)

        val realErrorLine = extractPrimaryErrorLine(fullError, recentLogs)
        val isOutdated = lower.contains("older than 90 days") ||
            cleanVersion?.startsWith("2025.") == true
        val versionSuffix = cleanVersion?.let { "yt-dlp $it" } ?: "yt-dlp"
        val httpMatch = HTTP_CODE_REGEX.find(rawCombined)?.groupValues?.getOrNull(1)
        val isHigherThan720p = isVideoHigherThan720p(isAudioTask, qualityLabel)

        val technicalLog = buildString {
            appendLine("Engine: yt-dlp ${cleanVersion ?: "unknown"}")
            appendLine("Type: $mediaType${if (qualityLabel.isNotBlank()) " · $qualityLabel" else ""}")
            appendLine()
            if (!fullError.isNullOrBlank()) {
                appendLine(fullError.trim())
            }
            if (recentLogs.isNotEmpty()) {
                appendLine()
                appendLine("--- Recent output ---")
                recentLogs.forEach { appendLine(it) }
            }
        }.trim().ifBlank { realErrorLine }

        // 1. YouTube HTTP Error 403 / SABR / unable to download video data
        val is403OrSabr = lower.contains("http error 403") ||
            (lower.contains("403") && lower.contains("forbidden")) ||
            lower.contains("sabr") ||
            lower.contains("unable to download video data")
        if (is403OrSabr) {
            val codeLabel = if (httpMatch != null) "HTTP Error $httpMatch" else "HTTP Error 403"
            return YtDlpErrorDiagnosis(
                shortTitle = "YouTube blocked download",
                subtitle = "$codeLabel · $versionSuffix",
                cardErrorLine = if (isOutdated) {
                    "ERROR: $codeLabel · yt-dlp outdated"
                } else {
                    "ERROR: $codeLabel: Forbidden"
                },
                inlineFixHint = "Update yt-dlp engine to fix YouTube 403 errors",
                explanation = "Your yt-dlp engine is outdated or YouTube blocked this stream. Update it to restore downloads, then retry.",
                steps = listOf(
                    "1. Tap Update & Retry below",
                    "2. If 403 continues, try 720p or Audio",
                ),
                primaryAction = ErrorFixAction.UPDATE_AND_RETRY,
                secondaryAction = when {
                    isAudioTask -> null
                    isHigherThan720p -> ErrorFixAction.TRY_720P
                    else -> ErrorFixAction.TRY_AUDIO
                },
                primaryErrorPreview = realErrorLine,
                fullTechnicalLog = technicalLog,
            )
        }

        // 2. Sign-in / Bot / Age-restricted / Members-only / Private
        val isRestricted = lower.contains("sign in to confirm") ||
            lower.contains("not a bot") ||
            lower.contains("age-restricted") ||
            lower.contains("confirm your age") ||
            lower.contains("private video") ||
            lower.contains("members-only") ||
            lower.contains("join this channel")
        if (isRestricted) {
            return YtDlpErrorDiagnosis(
                shortTitle = "Restricted video",
                subtitle = "Access blocked · $versionSuffix",
                cardErrorLine = "ERROR: Video requires sign-in or access",
                inlineFixHint = "Update yt-dlp or try a public video link",
                explanation = "This platform asked for account verification, age confirmation, or channel membership for this video.",
                steps = listOf(
                    "1. Tap Update & Retry below",
                    "2. Confirm the video is public in browser",
                ),
                primaryAction = ErrorFixAction.UPDATE_AND_RETRY,
                secondaryAction = if (isAudioTask) null else ErrorFixAction.TRY_AUDIO,
                primaryErrorPreview = realErrorLine,
                fullTechnicalLog = technicalLog,
            )
        }

        // 3. Storage full
        val isStorageFull = lower.contains("no space left") ||
            lower.contains("enospc") ||
            lower.contains("disk full") ||
            lower.contains("not enough space")
        if (isStorageFull) {
            return YtDlpErrorDiagnosis(
                shortTitle = "Not enough storage",
                subtitle = "Storage full · $versionSuffix",
                cardErrorLine = "ERROR: No space left on device",
                inlineFixHint = "Free up phone storage or try a smaller quality",
                explanation = "Your device ran out of free storage while downloading or merging this file.",
                steps = listOf(
                    "1. Delete unused files or downloads",
                    "2. Retry with 720p or Audio",
                ),
                primaryAction = if (isAudioTask) ErrorFixAction.TRY_AUDIO else ErrorFixAction.TRY_720P,
                secondaryAction = null,
                primaryErrorPreview = realErrorLine,
                fullTechnicalLog = technicalLog,
            )
        }

        // 4. Network failure
        val isNetworkError = lower.contains("unable to resolve host") ||
            lower.contains("timed out") ||
            lower.contains("timeout") ||
            lower.contains("connection reset") ||
            lower.contains("network is unreachable") ||
            lower.contains("temporary failure") ||
            lower.contains("connection aborted") ||
            lower.contains("eof occurred")
        if (isNetworkError) {
            return YtDlpErrorDiagnosis(
                shortTitle = "Connection interrupted",
                subtitle = "Network error · $versionSuffix",
                cardErrorLine = "ERROR: Connection interrupted or timed out",
                inlineFixHint = "Check your internet connection and tap Retry",
                explanation = "The download stopped because your connection dropped or the server took too long to respond.",
                steps = listOf(
                    "1. Check Wi-Fi or mobile data signal",
                    "2. Tap Retry to download again",
                ),
                primaryAction = ErrorFixAction.RETRY,
                secondaryAction = null,
                primaryErrorPreview = realErrorLine,
                fullTechnicalLog = technicalLog,
            )
        }

        // 5. Format / Merge / FFmpeg failure
        val isFormatError = lower.contains("requested format is not available") ||
            lower.contains("ffmpeg") ||
            lower.contains("ffprobe") ||
            lower.contains("postprocessing") ||
            lower.contains("conversion failed")
        if (isFormatError) {
            return YtDlpErrorDiagnosis(
                shortTitle = "Format unavailable",
                subtitle = "Stream / merge error · $versionSuffix",
                cardErrorLine = "ERROR: Selected format failed to download",
                inlineFixHint = "Retry with a compatible MP4 or Audio format",
                explanation = "The selected video/audio stream isn't available or FFmpeg couldn't merge it into the target container.",
                steps = listOf(
                    "1. Tap Try Auto MP4 to pick a safe stream",
                    "2. Or download Audio only instead",
                ),
                primaryAction = ErrorFixAction.TRY_AUTO_MP4,
                secondaryAction = if (isAudioTask) null else ErrorFixAction.TRY_AUDIO,
                primaryErrorPreview = realErrorLine,
                fullTechnicalLog = technicalLog,
            )
        }

        // 6. Unavailable / Deleted
        val isUnavailable = lower.contains("video unavailable") ||
            lower.contains("http error 404") ||
            lower.contains("has been removed") ||
            lower.contains("this video is not available")
        if (isUnavailable) {
            val codeLabel = if (httpMatch != null) "HTTP Error $httpMatch" else "Unavailable"
            return YtDlpErrorDiagnosis(
                shortTitle = "Video unavailable",
                subtitle = "$codeLabel · $versionSuffix",
                cardErrorLine = "ERROR: Video unavailable or removed",
                inlineFixHint = "This video may be removed, deleted, or private",
                explanation = "The server reported that this media is deleted, unavailable in your region, or no longer public.",
                steps = listOf(
                    "1. Verify the link still opens online",
                    "2. Remove this task if deleted",
                ),
                primaryAction = ErrorFixAction.RETRY,
                secondaryAction = null,
                primaryErrorPreview = realErrorLine,
                fullTechnicalLog = technicalLog,
            )
        }

        // 7. Default fallback
        val subtitleLabel = if (httpMatch != null) "HTTP Error $httpMatch · $versionSuffix" else versionSuffix
        return YtDlpErrorDiagnosis(
            shortTitle = "Download failed",
            subtitle = subtitleLabel,
            cardErrorLine = realErrorLine.take(78),
            inlineFixHint = "Update yt-dlp or check Technical log for details",
            explanation = "yt-dlp ran into an unexpected error while downloading this link. Updating the engine often resolves it.",
            steps = listOf(
                "1. Tap Update & Retry below",
                "2. Copy Technical log if it fails again",
            ),
            primaryAction = ErrorFixAction.UPDATE_AND_RETRY,
            secondaryAction = if (isAudioTask) null else ErrorFixAction.TRY_720P,
            primaryErrorPreview = realErrorLine,
            fullTechnicalLog = technicalLog,
        )
    }

    private fun isVideoHigherThan720p(isAudioTask: Boolean, qualityLabel: String): Boolean {
        if (isAudioTask) return false
        val q = qualityLabel.lowercase(Locale.US)
        if (q.isBlank() || q.contains("best") || q.contains("4k") || q.contains("2k") || q.contains("8k")) {
            return true
        }
        val height = HEIGHT_REGEX.find(q)?.groupValues?.getOrNull(1)?.toIntOrNull()
        return height == null || height > 720
    }

    private fun extractPrimaryErrorLine(fullError: String?, recentLogs: List<String>): String {
        val candidates = mutableListOf<String>()
        fullError?.lineSequence()?.forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isNotEmpty()) candidates.add(trimmed)
        }
        recentLogs.forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isNotEmpty()) candidates.add(trimmed)
        }

        val cleanedErrorLines = candidates.mapNotNull { raw ->
            val normalized = stripDuplicateErrorPrefixes(raw)
            when {
                normalized.isBlank() -> null
                OUTDATED_WARNING_REGEX.matches(normalized) -> null
                normalized.startsWith("WARNING:", ignoreCase = true) &&
                    normalized.contains("older than 90 days", ignoreCase = true) -> null
                normalized.startsWith("ERROR:", ignoreCase = true) -> {
                    val body = normalized.removePrefix("ERROR:").removePrefix("error:").trim()
                    val inner = stripDuplicateErrorPrefixes(body)
                    if (inner.startsWith("WARNING:", ignoreCase = true) &&
                        inner.contains("older than 90 days", ignoreCase = true)
                    ) {
                        null
                    } else if (inner.startsWith("ERROR:", ignoreCase = true)) {
                        inner
                    } else {
                        "ERROR: $inner"
                    }
                }
                else -> null
            }
        }

        // Prefer real non-warning ERROR: lines (last one usually carries the final failure reason)
        cleanedErrorLines.lastOrNull {
            !it.contains("older than 90 days", ignoreCase = true) &&
                !it.startsWith("ERROR: WARNING:", ignoreCase = true)
        }?.let { return it }

        cleanedErrorLines.firstOrNull()?.let { return it }

        // Fallback to last meaningful non-warning line
        val fallback = candidates.lastOrNull { line ->
            val lower = line.lowercase(Locale.US)
            !lower.startsWith("warning:") &&
                !lower.startsWith("last output:") &&
                !lower.contains("older than 90 days")
        } ?: candidates.firstOrNull()

        return if (fallback.isNullOrBlank()) {
            "ERROR: Download failed"
        } else {
            val normalized = stripDuplicateErrorPrefixes(fallback)
            if (normalized.startsWith("ERROR:", ignoreCase = true)) normalized else "ERROR: $normalized"
        }
    }

    private fun stripDuplicateErrorPrefixes(line: String): String {
        var current = line.trim()
        var changed = true
        while (changed) {
            changed = false
            val upper = current.uppercase(Locale.US)
            when {
                upper.startsWith("ERROR: ERROR:") -> {
                    current = "ERROR: " + current.substring(13).trim()
                    changed = true
                }
                upper.startsWith("ERROR: WARNING:") -> {
                    current = current.substring(7).trim()
                    changed = true
                }
                upper.startsWith("INIT ERROR:") -> {
                    current = "ERROR: " + current.substring(11).trim()
                    changed = true
                }
            }
        }
        return current
    }
}
