package com.xplay.media.network

import android.content.Context
import androidx.compose.runtime.Immutable
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.roundToInt

enum class YtDlpDownloadMode(val label: String) {
    AUDIO("Audio"),
    VIDEO("Video"),
    COMMAND("Command"),
}

enum class YtDlpFormatSort(val label: String) {
    QUALITY("Quality"),
    SIZE("Size"),
    FORMAT_ID("Format ID"),
}

@Immutable
data class PlayableStreamResult(
    val videoUrl: String,
    val audioUrl: String? = null,
    val httpHeaders: Map<String, String> = emptyMap(),
    val mimeType: String = "video/mp4",
)

/**
 * Small bounded in-memory registry mapping resolved remote video URLs to their
 * optional split audio track and CDN HTTP headers for ExoPlayer playback.
 */
object RemoteStreamRegistry {
    private const val MAX_ENTRIES = 24
    private val cache = object : LinkedHashMap<String, PlayableStreamResult>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, PlayableStreamResult>?): Boolean {
            return size > MAX_ENTRIES
        }
    }

    @Synchronized
    fun put(result: PlayableStreamResult) {
        if (result.videoUrl.isNotBlank()) {
            cache[result.videoUrl] = result
        }
    }

    @Synchronized
    fun get(videoUrl: String): PlayableStreamResult? = cache[videoUrl]
}

@Immutable
data class YtDlpFormat(
    val formatId: String,
    val ext: String,
    val height: Int,
    val width: Int,
    val fps: Int,
    val vcodec: String,
    val acodec: String,
    val abrKbps: Double,
    val tbrKbps: Double,
    val sampleRateHz: Int,
    val channels: Int,
    val fileSizeBytes: Long,
    val formatNote: String,
    val url: String,
    val httpHeaders: Map<String, String> = emptyMap(),
) {
    val isAudioOnly: Boolean
        get() = (vcodec.isBlank() || vcodec.equals("none", ignoreCase = true)) &&
            acodec.isNotBlank() && !acodec.equals("none", ignoreCase = true)

    val isVideoOnly: Boolean
        get() = vcodec.isNotBlank() && !vcodec.equals("none", ignoreCase = true) &&
            (acodec.isBlank() || acodec.equals("none", ignoreCase = true))

    val hasBoth: Boolean
        get() = vcodec.isNotBlank() && !vcodec.equals("none", ignoreCase = true) &&
            acodec.isNotBlank() && !acodec.equals("none", ignoreCase = true)

    val extensionBadge: String
        get() = ext.uppercase(Locale.US).ifBlank { if (isAudioOnly) "M4A" else "MP4" }

    val resolutionLabel: String
        get() = when {
            isAudioOnly -> {
                val kbps = (if (abrKbps > 0.0) abrKbps else tbrKbps).roundToInt()
                if (kbps > 0) "$kbps kbps" else "Audio"
            }
            height > 0 -> "${height}p"
            formatNote.isNotBlank() -> formatNote
            else -> "Best"
        }

    val dimensionsLabel: String
        get() = when {
            isAudioOnly -> if (channels >= 2) "Stereo" else if (channels == 1) "Mono" else "Audio"
            width > 0 && height > 0 -> "${width}×${height}"
            fps > 0 -> "${fps}fps"
            else -> ""
        }

    val qualityTitle: String
        get() = if (isAudioOnly) {
            val kbps = if (abrKbps > 0.0) abrKbps else tbrKbps
            when {
                kbps >= 150.0 -> "High Audio"
                kbps >= 96.0 -> "Medium Audio"
                kbps > 0.0 -> "Low Audio"
                formatNote.isNotBlank() -> formatNote.replaceFirstChar { it.uppercase() }
                else -> "Standard Audio"
            }
        } else {
            when {
                height >= 2160 -> "4K Ultra HD"
                height >= 1440 -> "1440p QHD"
                height >= 1080 -> "1080p Full HD"
                height >= 720 -> "720p HD"
                height >= 480 -> "480p SD"
                height > 0 -> "${height}p Video"
                formatNote.isNotBlank() -> formatNote
                else -> "Best Video"
            }
        }

    val codecBadge: String
        get() {
            val raw = if (isAudioOnly) acodec else vcodec
            if (raw.isBlank() || raw.equals("none", ignoreCase = true)) return extensionBadge
            return when {
                raw.startsWith("avc1", ignoreCase = true) || raw.equals("h264", ignoreCase = true) -> "H264"
                raw.startsWith("vp9", ignoreCase = true) || raw.startsWith("vp09", ignoreCase = true) -> "VP9"
                raw.startsWith("av01", ignoreCase = true) -> "AV1"
                raw.startsWith("hev1", ignoreCase = true) || raw.startsWith("hvc1", ignoreCase = true) -> "HEVC"
                raw.startsWith("mp4a", ignoreCase = true) -> raw.uppercase(Locale.US)
                raw.equals("opus", ignoreCase = true) -> "OPUS"
                raw.equals("vorbis", ignoreCase = true) -> "VORBIS"
                else -> raw.substringBefore('.').uppercase(Locale.US).take(10)
            }
        }

    val sampleRateLabel: String
        get() = when {
            sampleRateHz >= 1000 -> "${sampleRateHz / 1000} kHz"
            fps > 0 && !isAudioOnly -> "${fps} fps"
            else -> ""
        }

    val rateBadge: String
        get() = if (isAudioOnly) {
            val kbps = (if (abrKbps > 0.0) abrKbps else tbrKbps).roundToInt()
            if (kbps > 0) "${kbps}k" else extensionBadge
        } else {
            if (width > 0 && height > 0) "${width}×${height}" else resolutionLabel
        }

    val sizeLabel: String
        get() = YtDlpManager.formatApproxSize(fileSizeBytes)

    val sortQualityScore: Double
        get() = if (isAudioOnly) {
            (if (abrKbps > 0.0) abrKbps else tbrKbps)
        } else {
            (height * 1000.0) + fps + (if (hasBoth) 10.0 else 0.0)
        }
}

@Immutable
data class YtDlpMediaInfo(
    val sourceUrl: String,
    val id: String,
    val title: String,
    val author: String,
    val durationSec: Long,
    val thumbnailUrl: String,
    val chaptersCount: Int,
    val directStreamUrl: String,
    val videoFormats: List<YtDlpFormat>,
    val audioFormats: List<YtDlpFormat>,
    val bestAudioFormatId: String?,
    val isLive: Boolean,
    val directStreamResult: PlayableStreamResult? = null,
) {
    val durationMs: Long get() = (durationSec * 1000L).coerceAtLeast(0L)

    val formattedDuration: String
        get() = if (isLive) {
            "LIVE"
        } else if (durationSec <= 0L) {
            "00:00"
        } else {
            val hrs = durationSec / 3600L
            val mins = (durationSec % 3600L) / 60L
            val secs = durationSec % 60L
            if (hrs > 0L) {
                String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
            } else {
                String.format(Locale.US, "%02d:%02d", mins, secs)
            }
        }

    val summaryLine: String
        get() {
            val parts = mutableListOf<String>()
            val topVideos = videoFormats
                .filter { it.height > 0 }
                .distinctBy { it.height }
                .take(2)
            topVideos.forEach { fmt ->
                parts.add("${fmt.height}p ${fmt.extensionBadge}")
            }
            if (audioFormats.isNotEmpty()) {
                parts.add("MP3 Audio")
            }
            return if (parts.isNotEmpty()) {
                parts.joinToString(" · ")
            } else {
                "Best available quality"
            }
        }
}

@Immutable
data class YtDlpDownloadConfig(
    val mode: YtDlpDownloadMode,
    val url: String,
    val title: String,
    val author: String,
    val container: String,
    val selectedVideoFormat: YtDlpFormat?,
    val selectedAudioFormat: YtDlpFormat?,
    val audioTrackFormatId: String?,
    val saveDirPath: String,
    val thumbnailUrl: String,
    val embedThumbnail: Boolean = true,
    val embedChapters: Boolean = true,
    val embedMetadata: Boolean = true,
    val embedSubtitles: Boolean = false,
    val includeAudioTrack: Boolean = true,
    val recodeVideo: Boolean = false,
    val liveFromStart: Boolean = false,
    val sponsorBlockRemove: Boolean = false,
    val splitChapters: Boolean = false,
    val cropThumbnail: Boolean = false,
    val filenameTemplate: String = "",
    val extraCommands: String = "",
    val cutRange: String = "",
    val customCommand: String = "",
    val rawFormatSelectorOverride: String? = null,
)

/**
 * Manages bundled yt-dlp + FFmpeg initialization, metadata inspection,
 * direct stream URL resolution, and self-updating off the main thread.
 */
class YtDlpManager(
    private val appContext: Context,
) {
    private val initMutex = Mutex()
    private val updateMutex = Mutex()

    private val _isInitialized = MutableStateFlow(false)
    val isInitialized: StateFlow<Boolean> = _isInitialized.asStateFlow()

    private val _initError = MutableStateFlow<String?>(null)
    val initError: StateFlow<String?> = _initError.asStateFlow()

    private val _isUpdating = MutableStateFlow(false)
    val isUpdating: StateFlow<Boolean> = _isUpdating.asStateFlow()

    fun getInstalledVersion(context: Context = appContext): String? {
        return YtDlpErrorAdvisor.getInstalledVersion(context)
    }

    suspend fun ensureInitialized(context: Context = appContext): Result<Unit> = withContext(Dispatchers.IO) {
        initMutex.withLock {
            if (_isInitialized.value) return@withContext Result.success(Unit)
            return@withContext try {
                val targetCtx = context.applicationContext ?: context
                YoutubeDL.getInstance().init(targetCtx)
                FFmpeg.getInstance().init(targetCtx)
                _isInitialized.value = true
                _initError.value = null
                Result.success(Unit)
            } catch (e: YoutubeDLException) {
                val msg = e.message ?: e.localizedMessage ?: "Failed to initialize yt-dlp engine."
                _initError.value = msg
                Result.failure(e)
            } catch (t: Throwable) {
                val msg = t.message ?: t.localizedMessage ?: "Failed to initialize downloader binaries."
                _initError.value = msg
                Result.failure(t)
            }
        }
    }

    suspend fun fetchMediaInfo(rawUrl: String): Result<YtDlpMediaInfo> = withContext(Dispatchers.IO) {
        val url = extractSupportedUrl(rawUrl)
            ?: return@withContext Result.failure(IllegalArgumentException("Enter a valid video or audio URL."))
        ensureInitialized(appContext).getOrElse { return@withContext Result.failure(it) }

        runCatching {
            val request = YoutubeDLRequest(url).apply {
                addOption("--dump-single-json")
                addOption("--no-playlist")
                addOption("--no-warnings")
                addOption("--socket-timeout", "20")
                addOption("--retries", "3")
            }
            val response = YoutubeDL.getInstance().execute(request)
            val jsonText = response.out.trim()
            if (jsonText.isBlank()) {
                val errMsg = response.err.trim().ifBlank { "No metadata returned for this URL." }
                error(errMsg)
            }
            parseMediaInfoJson(url, JSONObject(jsonText))
        }
    }

    suspend fun resolvePlayableStreamResult(
        rawUrl: String,
        preferredFormatId: String? = null,
    ): Result<PlayableStreamResult> = withContext(Dispatchers.IO) {
        val infoResult = fetchMediaInfo(rawUrl)
        val info = infoResult.getOrElse { return@withContext Result.failure(it) }
        val preferred = if (!preferredFormatId.isNullOrBlank()) {
            info.videoFormats.firstOrNull {
                it.formatId == preferredFormatId &&
                    (it.url.startsWith("http://", true) || it.url.startsWith("https://", true))
            }
        } else {
            null
        }
        val picked = if (preferred != null) {
            val pairedAudioUrl = if (preferred.hasBoth) {
                null
            } else {
                selectBestAudioFormat(info.audioFormats)?.url?.takeIf { it != preferred.url }
            }
            PlayableStreamResult(
                videoUrl = preferred.url,
                audioUrl = pairedAudioUrl,
                httpHeaders = preferred.httpHeaders,
                mimeType = if (isHlsFormat(preferred)) "application/x-mpegURL" else "video/mp4",
            )
        } else {
            info.directStreamResult
        }
        if (picked != null && picked.videoUrl.isNotBlank()) {
            RemoteStreamRegistry.put(picked)
            Result.success(picked)
        } else {
            Result.failure(IllegalStateException("Could not resolve a playable video stream URL."))
        }
    }

    suspend fun resolvePlayableStreamUrl(
        rawUrl: String,
        preferredFormatId: String? = null,
    ): Result<String> = resolvePlayableStreamResult(rawUrl, preferredFormatId).map { it.videoUrl }

    suspend fun updateYtDlp(context: Context = appContext): Result<String> = withContext(Dispatchers.IO) {
        updateMutex.withLock {
            val targetCtx = context.applicationContext ?: context
            ensureInitialized(targetCtx).getOrElse { return@withContext Result.failure(it) }
            _isUpdating.value = true
            try {
                val status = try {
                    YoutubeDL.getInstance()
                        .updateYoutubeDL(targetCtx, YoutubeDL.UpdateChannel.NIGHTLY)
                } catch (_: Throwable) {
                    YoutubeDL.getInstance()
                        .updateYoutubeDL(targetCtx, YoutubeDL.UpdateChannel.STABLE)
                }
                val newVersion = YtDlpErrorAdvisor.getInstalledVersion(targetCtx)
                val versionTag = newVersion?.let { " ($it)" }.orEmpty()
                val message = when (status) {
                    YoutubeDL.UpdateStatus.DONE ->
                        if (newVersion != null) "yt-dlp updated to $newVersion" else "yt-dlp updated successfully"
                    YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "yt-dlp is up to date$versionTag"
                    null -> "yt-dlp update completed$versionTag"
                }
                Result.success(message)
            } catch (t: Throwable) {
                Result.failure(t)
            } finally {
                _isUpdating.value = false
            }
        }
    }

    private fun parseMediaInfoJson(sourceUrl: String, root: JSONObject): YtDlpMediaInfo {
        val rootHeaders = extractHttpHeaders(root.optJSONObject("http_headers"))
        val rawFormats = root.optJSONArray("formats") ?: JSONArray()
        val parsedFormats = mutableListOf<YtDlpFormat>()
        for (i in 0 until rawFormats.length()) {
            val obj = rawFormats.optJSONObject(i) ?: continue
            val formatId = obj.optString("format_id").trim()
            if (formatId.isEmpty()) continue
            val ext = obj.optString("ext").trim()
            if (ext.equals("mhtml", ignoreCase = true)) continue
            val note = obj.optString("format_note").trim()
            if (note.equals("storyboard", ignoreCase = true)) continue

            val exactSize = obj.optLong("filesize", -1L).takeIf { it > 0L }
            val approxSize = obj.optLong("filesize_approx", -1L).takeIf { it > 0L }
            val durationSec = root.optLong("duration", 0L).coerceAtLeast(0L)
            val tbr = obj.optDouble("tbr", 0.0).takeIf { !it.isNaN() && it > 0.0 } ?: 0.0
            val abr = obj.optDouble("abr", 0.0).takeIf { !it.isNaN() && it > 0.0 } ?: 0.0
            val fallbackSize = if (durationSec > 0L && tbr > 0.0) {
                ((tbr * 1000.0 / 8.0) * durationSec).toLong()
            } else {
                0L
            }
            val sizeBytes = exactSize ?: approxSize ?: fallbackSize

            val vcodec = obj.optString("vcodec", "none").trim()
            val acodec = obj.optString("acodec", "none").trim()
            val width = obj.optInt("width", 0).coerceAtLeast(0)
            val height = obj.optInt("height", 0).coerceAtLeast(0)
            val fps = obj.optDouble("fps", 0.0).takeIf { !it.isNaN() && it > 0.0 }?.roundToInt() ?: 0
            val sampleRateHz = obj.optInt("asr", 0).coerceAtLeast(0)
            val channels = obj.optInt("audio_channels", 0).coerceAtLeast(0)
            val streamUrl = obj.optString("url").trim()
            val fmtHeaders = mergeHeaders(
                base = rootHeaders,
                override = extractHttpHeaders(obj.optJSONObject("http_headers")),
            )

            parsedFormats.add(
                YtDlpFormat(
                    formatId = formatId,
                    ext = ext,
                    height = height,
                    width = width,
                    fps = fps,
                    vcodec = vcodec,
                    acodec = acodec,
                    abrKbps = abr,
                    tbrKbps = tbr,
                    sampleRateHz = sampleRateHz,
                    channels = channels,
                    fileSizeBytes = sizeBytes,
                    formatNote = note,
                    url = streamUrl,
                    httpHeaders = fmtHeaders,
                ),
            )
        }

        val videoFormats = parsedFormats
            .filter { !it.isAudioOnly && (it.height > 0 || it.hasBoth || it.isVideoOnly) }
            .sortedWith(
                compareByDescending<YtDlpFormat> { it.height }
                    .thenByDescending { it.hasBoth }
                    .thenByDescending { it.fps }
                    .thenByDescending { it.tbrKbps },
            )
            .distinctBy { "${it.formatId}_${it.ext}_${it.height}" }

        val audioFormats = parsedFormats
            .filter { it.isAudioOnly }
            .sortedWith(
                compareByDescending<YtDlpFormat> { if (it.abrKbps > 0.0) it.abrKbps else it.tbrKbps }
                    .thenByDescending { it.sampleRateHz },
            )
            .distinctBy { "${it.formatId}_${it.ext}" }

        val selectedStream = selectBestPlayableStream(
            root = root,
            parsedFormats = parsedFormats,
            audioFormats = audioFormats,
            rootHeaders = rootHeaders,
        )
        if (selectedStream != null) {
            RemoteStreamRegistry.put(selectedStream)
        }

        val author = root.optString("uploader")
            .ifBlank { root.optString("channel") }
            .ifBlank { root.optString("creator") }
            .ifBlank { root.optString("extractor_key") }
            .trim()

        val chaptersCount = root.optJSONArray("chapters")?.length() ?: 0

        val resolvedSourceUrl = root.optString("webpage_url").trim().ifBlank { sourceUrl }
        val rawTitle = root.optString("title").trim()
        return YtDlpMediaInfo(
            sourceUrl = resolvedSourceUrl,
            id = root.optString("id").trim().ifBlank { sourceUrl.hashCode().toString() },
            title = sanitizeMediaTitle(rawTitle, resolvedSourceUrl),
            author = author.ifBlank { "Unknown creator" },
            durationSec = root.optLong("duration", 0L).coerceAtLeast(0L),
            thumbnailUrl = root.optString("thumbnail").trim(),
            chaptersCount = chaptersCount,
            directStreamUrl = selectedStream?.videoUrl.orEmpty(),
            videoFormats = videoFormats,
            audioFormats = audioFormats,
            bestAudioFormatId = audioFormats.firstOrNull()?.formatId,
            isLive = root.optBoolean("is_live", false),
            directStreamResult = selectedStream,
        )
    }

    private fun extractHttpHeaders(json: JSONObject?): Map<String, String> {
        if (json == null) return emptyMap()
        val map = LinkedHashMap<String, String>()
        val keys = json.keys()
        while (keys.hasNext()) {
            val k = keys.next()?.trim().orEmpty()
            val v = json.optString(k, "").trim()
            if (k.isNotEmpty() && v.isNotEmpty()) {
                map[k] = v
            }
        }
        return map
    }

    private fun mergeHeaders(
        base: Map<String, String>,
        override: Map<String, String>,
    ): Map<String, String> {
        if (override.isEmpty()) return base
        if (base.isEmpty()) return override
        val merged = LinkedHashMap<String, String>(base)
        merged.putAll(override)
        return merged
    }

    private fun isHttpUrl(url: String): Boolean =
        url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)

    private fun isH264Video(fmt: YtDlpFormat): Boolean {
        val vc = fmt.vcodec.lowercase(Locale.US)
        return vc.startsWith("avc") || vc.startsWith("h264")
    }

    private fun isAvoidedCodec(fmt: YtDlpFormat): Boolean {
        val vc = fmt.vcodec.lowercase(Locale.US)
        return vc.startsWith("av01") || vc.startsWith("av1")
    }

    private fun isHlsFormat(fmt: YtDlpFormat): Boolean {
        return fmt.url.substringBefore('?').endsWith(".m3u8", ignoreCase = true) ||
            fmt.ext.equals("m3u8", ignoreCase = true) ||
            fmt.ext.equals("m3u8_native", ignoreCase = true)
    }

    private fun hasVideoTrack(fmt: YtDlpFormat): Boolean {
        return fmt.vcodec.isNotBlank() && !fmt.vcodec.equals("none", ignoreCase = true)
    }

    private fun selectBestAudioFormat(audioFormats: List<YtDlpFormat>): YtDlpFormat? {
        val httpAudio = audioFormats.filter { isHttpUrl(it.url) && it.isAudioOnly }
        if (httpAudio.isEmpty()) return null
        return httpAudio.sortedWith(
            compareByDescending<YtDlpFormat> {
                val ac = it.acodec.lowercase(Locale.US)
                it.ext.equals("m4a", ignoreCase = true) || ac.startsWith("mp4a") || ac.startsWith("aac")
            }
                .thenByDescending { if (it.abrKbps > 0.0) it.abrKbps else it.tbrKbps }
                .thenByDescending { it.sampleRateHz },
        ).firstOrNull()
    }

    private fun selectBestPlayableStream(
        root: JSONObject,
        parsedFormats: List<YtDlpFormat>,
        audioFormats: List<YtDlpFormat>,
        rootHeaders: Map<String, String>,
    ): PlayableStreamResult? {
        val httpFormats = parsedFormats.filter { isHttpUrl(it.url) }
        val videoRank = compareByDescending<YtDlpFormat> { it.height in 1..1080 }
            .thenByDescending { if (it.height in 1..1080) it.height else 0 }
            .thenByDescending { isH264Video(it) }
            .thenByDescending { !isAvoidedCodec(it) }
            .thenByDescending { it.ext.equals("mp4", ignoreCase = true) }
            .thenByDescending { it.fps }
            .thenByDescending { it.tbrKbps }

        // Priority 1: Best Progressive / Muxed MP4 with H.264 (up to 1080p)
        val progressive = httpFormats.filter { it.hasBoth }
        if (progressive.isNotEmpty()) {
            val picked = progressive.sortedWith(
                compareByDescending<YtDlpFormat> {
                    it.ext.equals("mp4", ignoreCase = true) && isH264Video(it) && it.height in 1..1080
                }
                    .thenByDescending { it.ext.equals("mp4", ignoreCase = true) && isH264Video(it) }
                    .thenByDescending { it.ext.equals("mp4", ignoreCase = true) }
                    .then(videoRank),
            ).first()
            return PlayableStreamResult(
                videoUrl = picked.url,
                audioUrl = null,
                httpHeaders = picked.httpHeaders.ifEmpty { rootHeaders },
                mimeType = if (isHlsFormat(picked)) "application/x-mpegURL" else "video/mp4",
            )
        }

        // Priority 2: HLS / Combined Manifest URL that includes video
        val hlsVideo = httpFormats.filter { isHlsFormat(it) && (hasVideoTrack(it) || it.height > 0) }
        if (hlsVideo.isNotEmpty()) {
            val picked = hlsVideo.sortedWith(videoRank).first()
            return PlayableStreamResult(
                videoUrl = picked.url,
                audioUrl = null,
                httpHeaders = picked.httpHeaders.ifEmpty { rootHeaders },
                mimeType = "application/x-mpegURL",
            )
        }

        // Priority 3: Split Video-Only + Audio-Only Streams (common on Instagram / Facebook / Reddit)
        val videoCandidates = httpFormats.filter { hasVideoTrack(it) }
        if (videoCandidates.isNotEmpty()) {
            val bestVideo = videoCandidates.sortedWith(
                compareByDescending<YtDlpFormat> {
                    isH264Video(it) && it.ext.equals("mp4", ignoreCase = true) && it.height in 1..1080
                }
                    .thenByDescending { it.ext.equals("mp4", ignoreCase = true) && it.height in 1..1080 }
                    .thenByDescending { isH264Video(it) }
                    .thenByDescending { !isAvoidedCodec(it) }
                    .then(videoRank),
            ).first()
            val bestAudio = selectBestAudioFormat(audioFormats)
            val audioUrl = bestAudio?.url?.takeIf { it != bestVideo.url }
            val mergedHeaders = mergeHeaders(
                base = rootHeaders,
                override = bestVideo.httpHeaders,
            )
            return PlayableStreamResult(
                videoUrl = bestVideo.url,
                audioUrl = audioUrl,
                httpHeaders = mergedHeaders,
                mimeType = if (isHlsFormat(bestVideo)) "application/x-mpegURL" else "video/mp4",
            )
        }

        // Root URL fallback only when it is NOT explicitly audio-only
        val rootUrl = root.optString("url").trim()
        val rootVcodec = root.optString("vcodec", "").trim()
        val isRootAudioOnly = rootVcodec.equals("none", ignoreCase = true)
        if (isHttpUrl(rootUrl) && !isRootAudioOnly) {
            val isHls = rootUrl.substringBefore('?').endsWith(".m3u8", ignoreCase = true)
            return PlayableStreamResult(
                videoUrl = rootUrl,
                audioUrl = null,
                httpHeaders = rootHeaders,
                mimeType = if (isHls) "application/x-mpegURL" else "video/mp4",
            )
        }
        return null
    }

    companion object {
        private val SUPPORTED_HOST_HINTS = listOf(
            "http://",
            "https://",
            "youtu.be/",
            "youtube.com/",
            "music.youtube.com/",
            "instagram.com/",
            "fb.watch/",
            "facebook.com/",
            "x.com/",
            "twitter.com/",
            "tiktok.com/",
            "vimeo.com/",
            "reddit.com/",
            "dailymotion.com/",
            "soundcloud.com/",
            "twitch.tv/",
            "bilibili.com/",
            "pin.it/",
            "pinterest.com/",
        )

        fun isLikelyUrl(input: String): Boolean = extractSupportedUrl(input) != null

        fun extractSupportedUrl(input: String): String? {
            val trimmed = input.trim()
            if (trimmed.isEmpty()) return null
            // Extract first URL-like token if user pasted surrounding share text.
            val tokens = trimmed.split(Regex("\\s+"))
            for (token in tokens) {
                val cleaned = token.trim('(', ')', '[', ']', '"', '\'', ',', ';')
                val lower = cleaned.lowercase(Locale.US)
                if (lower.startsWith("http://") || lower.startsWith("https://")) {
                    if (cleaned.length > 10 && cleaned.contains('.')) return cleaned
                } else if (SUPPORTED_HOST_HINTS.any { lower.startsWith(it) || lower.startsWith("www.$it") }) {
                    return "https://$cleaned"
                }
            }
            return null
        }

        private val SOCIAL_NOISE_SEGMENT_REGEX = Regex(
            """(?i)^\s*[\d.,]+\s*[KMB]?\s*(views?|reactions?|likes?|shares?|comments?|plays?|replies|reposts?|retweets?|saves?|bookmarks?|followers?|watchers?)\s*$""",
        )
        private val SOCIAL_INLINE_STATS_REGEX = Regex(
            """(?i)\b[\d.,]+\s*[KMB]?\s*(views?|reactions?|likes?|shares?|comments?|plays?|replies|reposts?|retweets?)\b(\s*[·•,|–—-]\s*)?""",
        )
        private val SOCIAL_LEADING_NOISE_REGEX = Regex("""^[\s·•,|–—\-:]+""")
        private val SOCIAL_TRAILING_NOISE_REGEX = Regex("""[\s·•,|–—\-:]+$""")

        fun sanitizeMediaTitle(rawTitle: String, sourceUrl: String): String {
            val lowerUrl = sourceUrl.lowercase(Locale.US)
            val fallback = when {
                lowerUrl.contains("instagram.com") -> when {
                    lowerUrl.contains("/reel") -> "Instagram Reel"
                    else -> "Instagram Video"
                }
                lowerUrl.contains("facebook.com") || lowerUrl.contains("fb.watch") -> when {
                    lowerUrl.contains("/reel") -> "Facebook Reel"
                    else -> "Facebook Video"
                }
                else -> "Untitled media"
            }

            val trimmed = rawTitle.trim()
            if (trimmed.isEmpty()) return fallback

            val isSocialSource = lowerUrl.contains("facebook.com") ||
                lowerUrl.contains("fb.watch") ||
                lowerUrl.contains("instagram.com")
            if (!isSocialSource && !SOCIAL_INLINE_STATS_REGEX.containsMatchIn(trimmed)) {
                return trimmed
            }

            // Split on common social separator pipes / bullets and drop pure stats chunks
            val segments = trimmed.split(Regex("""\s*[|·•]\s*"""))
                .map { it.trim() }
                .filter { segment ->
                    segment.isNotEmpty() && !SOCIAL_NOISE_SEGMENT_REGEX.matches(segment)
                }

            val joined = segments.joinToString(" · ")
                .replace(SOCIAL_INLINE_STATS_REGEX, " ")
                .replace(Regex("""\s{2,}"""), " ")
                .replace(SOCIAL_LEADING_NOISE_REGEX, "")
                .replace(SOCIAL_TRAILING_NOISE_REGEX, "")
                .trim()

            // Remove bare site suffix left behind by extractors
            val withoutSiteSuffix = joined
                .replace(Regex("""(?i)\s*[|·•–—-]\s*(facebook|instagram)\s*$"""), "")
                .trim()
                .replace(SOCIAL_TRAILING_NOISE_REGEX, "")
                .trim()

            val looksMeaningful = withoutSiteSuffix.any { it.isLetter() } &&
                withoutSiteSuffix.length >= 2 &&
                !withoutSiteSuffix.equals("facebook", ignoreCase = true) &&
                !withoutSiteSuffix.equals("instagram", ignoreCase = true)

            return if (looksMeaningful) {
                if (withoutSiteSuffix.length > 100) {
                    withoutSiteSuffix.take(100).trimEnd() + "…"
                } else {
                    withoutSiteSuffix
                }
            } else {
                fallback
            }
        }

        fun formatApproxSize(bytes: Long): String {
            if (bytes <= 0L) return "Unknown size"
            val kb = bytes / 1024.0
            val mb = kb / 1024.0
            val gb = mb / 1024.0
            return when {
                gb >= 1.0 -> String.format(Locale.US, "~ %.2f GB", gb)
                mb >= 1.0 -> String.format(Locale.US, "~ %.1f MB", mb)
                else -> String.format(Locale.US, "~ %.0f KB", kb.coerceAtLeast(1.0))
            }
        }
    }
}
