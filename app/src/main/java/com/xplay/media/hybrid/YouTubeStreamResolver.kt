package com.xplay.media.hybrid

import android.net.Uri
import android.util.Log
import com.xplay.media.browser.XPlayWebDebugLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.extractor.stream.VideoStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

data class StreamQualityOption(
    val label: String,
    val height: Int,
    val videoUrl: String,
    val audioUrl: String? = null,
    val isMuxed: Boolean = false,
    val isHls: Boolean = false,
    val isDash: Boolean = false,
    val isAudioOnly: Boolean = false,
    val mimeType: String? = null,
    val bitrate: Int = 0,
)

data class VideoChapter(
    val title: String,
    val startTimeMs: Long,
)

data class ResolvedYouTubeStream(
    val videoId: String,
    val originalUrl: String,
    val title: String,
    val channel: String,
    val thumbnailUrl: String?,
    val durationMs: Long,
    val isLive: Boolean,
    val hlsUrl: String?,
    val dashUrl: String?,
    val bestAudioUrl: String?,
    val qualityOptions: List<StreamQualityOption>,
    val chapters: List<VideoChapter>,
) {
    fun pickDefaultOption(): StreamQualityOption? =
        qualityOptions.firstOrNull { it.label == "Auto" }
            ?: qualityOptions.firstOrNull { !it.isAudioOnly }
            ?: qualityOptions.firstOrNull()

    fun findOption(label: String): StreamQualityOption? =
        qualityOptions.firstOrNull { it.label.equals(label, ignoreCase = true) }
            ?: pickDefaultOption()
}

/**
 * Resolves playable YouTube streams, metadata, chapters, and quality options via NewPipeExtractor.
 * All extraction runs off the main thread on Dispatchers.IO with strict timeouts and diagnostic logging.
 */
object YouTubeStreamResolver {
    private const val TAG = "XPlayHybrid"
    private const val RESOLVE_TIMEOUT_MS = 15_000L
    private const val HTTP_TIMEOUT_MS = 10_000
    private const val DEFAULT_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private val initLock = Any()
    private val initialized = AtomicBoolean(false)
    private val VIDEO_ID_REGEX = Regex("""^[A-Za-z0-9_-]{6,15}$""")

    private val STANDARD_HEIGHTS = listOf(1080, 720, 480, 360)

    private fun ensureInitialized(): Boolean {
        if (initialized.get()) return true
        synchronized(initLock) {
            if (initialized.get()) return true
            return try {
                val existing = runCatching { NewPipe.getDownloader() }.getOrNull()
                if (existing == null) {
                    NewPipe.init(HttpUrlConnectionDownloader, Localization.DEFAULT)
                }
                initialized.set(true)
                XPlayWebDebugLog.log("hybrid: NewPipeExtractor initialized")
                true
            } catch (err: Throwable) {
                initialized.set(false)
                val frame = err.stackTrace.firstOrNull()?.toString().orEmpty()
                XPlayWebDebugLog.log("hybrid: NewPipe init FAIL ${err::class.java.simpleName}: ${err.message} @ $frame")
                Log.e(TAG, "NewPipe init failed", err)
                false
            }
        }
    }

    /**
     * Extracts a clean YouTube video ID from /watch?v=..., /shorts/..., /live/..., or youtu.be/...
     * Returns null for Home feeds, Search pages, Channels, Playlists, and Google Login URLs.
     */
    fun extractYouTubeVideoId(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val parsed = runCatching { Uri.parse(url.trim()) }.getOrNull() ?: return null
        val host = parsed.host?.lowercase(Locale.US).orEmpty()
        val path = parsed.path.orEmpty()

        val candidate = when {
            host == "youtu.be" -> path.trim('/').substringBefore('/').substringBefore('?')
            host == "youtube.com" || host.endsWith(".youtube.com") -> when {
                path.equals("/watch", ignoreCase = true) || path.startsWith("/watch/", ignoreCase = true) -> {
                    parsed.getQueryParameter("v")
                }
                path.startsWith("/shorts/", ignoreCase = true) -> {
                    path.removePrefix("/shorts/").removePrefix("/SHORTS/").substringBefore('/')
                }
                path.startsWith("/live/", ignoreCase = true) -> {
                    path.removePrefix("/live/").removePrefix("/LIVE/").substringBefore('/')
                }
                else -> null
            }
            else -> null
        }?.trim()

        return candidate?.takeIf { VIDEO_ID_REGEX.matches(it) }
    }

    fun canonicalWatchUrl(videoId: String): String = "https://www.youtube.com/watch?v=$videoId"

    suspend fun resolve(
        url: String,
        clientHints: String = "",
    ): Result<ResolvedYouTubeStream> = withContext(Dispatchers.IO) {
        val videoId = extractYouTubeVideoId(url)
            ?: return@withContext Result.failure(IllegalArgumentException("Not a YouTube video URL"))
        val watchUrl = canonicalWatchUrl(videoId)

        XPlayWebDebugLog.log("hybrid: resolve start id=$videoId hints=${clientHints.ifBlank { "-" }}")
        if (!ensureInitialized()) {
            return@withContext Result.failure(IllegalStateException("NewPipeExtractor failed to initialize"))
        }

        try {
            val resolved = withTimeout(RESOLVE_TIMEOUT_MS) {
                val info = StreamInfo.getInfo(ServiceList.YouTube, watchUrl)
                buildResolvedStream(videoId = videoId, originalUrl = watchUrl, info = info, clientHints = clientHints)
            }
            XPlayWebDebugLog.log(
                "hybrid: resolve ok id=$videoId opts=${resolved.qualityOptions.joinToString(",") { it.label }} live=${resolved.isLive}",
            )
            Result.success(resolved)
        } catch (err: Throwable) {
            val topFrame = err.stackTrace.firstOrNull()?.let { " @ ${it.fileName}:${it.lineNumber}" }.orEmpty()
            val msg = "${err::class.java.simpleName}: ${err.message ?: "error"}$topFrame"
            XPlayWebDebugLog.log("hybrid: resolve FAIL id=$videoId err=${msg.take(180)}")
            Log.w(TAG, "Native stream resolution failed for $videoId: $msg", err)
            Result.failure(err)
        }
    }

    private fun buildResolvedStream(
        videoId: String,
        originalUrl: String,
        info: StreamInfo,
        clientHints: String,
    ): ResolvedYouTubeStream {
        val streamType = info.streamType
        val isLive = streamType == StreamType.LIVE_STREAM ||
            streamType == StreamType.AUDIO_LIVE_STREAM ||
            streamType == StreamType.POST_LIVE_STREAM

        val hlsUrl = info.hlsUrl?.takeIf { it.isNotBlank() }
        val dashUrl = info.dashMpdUrl?.takeIf { it.isNotBlank() }

        val bestAudio = pickBestAudioStream(info.audioStreams)
        val bestAudioUrl = bestAudio?.content?.takeIf { it.isNotBlank() }

        val muxedStreams = info.videoStreams
            .filter { it.isUrl && it.content.isNotBlank() }
        val videoOnlyStreams = info.videoOnlyStreams
            .filter { it.isUrl && it.content.isNotBlank() }

        val qualityOptions = ArrayList<StreamQualityOption>()
        val preferHls = clientHints.contains("hls", ignoreCase = true)

        // 1. Auto option: prefer HLS for live or hinted streams, DASH if manifest present, else best <= 720p/1080p muxed/merged
        val autoOption = when {
            isLive && hlsUrl != null -> StreamQualityOption(
                label = "Auto",
                height = 720,
                videoUrl = hlsUrl,
                isHls = true,
                mimeType = "application/x-mpegURL",
            )
            preferHls && hlsUrl != null -> StreamQualityOption(
                label = "Auto",
                height = 720,
                videoUrl = hlsUrl,
                isHls = true,
                mimeType = "application/x-mpegURL",
            )
            !isLive && dashUrl != null -> StreamQualityOption(
                label = "Auto",
                height = 1080,
                videoUrl = dashUrl,
                isDash = true,
                mimeType = "application/dash+xml",
            )
            hlsUrl != null -> StreamQualityOption(
                label = "Auto",
                height = 720,
                videoUrl = hlsUrl,
                isHls = true,
                mimeType = "application/x-mpegURL",
            )
            else -> {
                val merged720 = pickVideoForHeight(videoOnlyStreams, 720)
                val muxed720 = pickVideoForHeight(muxedStreams, 720)
                when {
                    muxed720 != null -> StreamQualityOption(
                        label = "Auto",
                        height = muxed720.height.coerceAtLeast(360),
                        videoUrl = muxed720.content,
                        isMuxed = true,
                        mimeType = muxed720.format?.mimeType,
                        bitrate = muxed720.bitrate,
                    )
                    merged720 != null && bestAudioUrl != null -> StreamQualityOption(
                        label = "Auto",
                        height = merged720.height.coerceAtLeast(360),
                        videoUrl = merged720.content,
                        audioUrl = bestAudioUrl,
                        isMuxed = false,
                        mimeType = merged720.format?.mimeType,
                        bitrate = merged720.bitrate,
                    )
                    else -> null
                }
            }
        }
        if (autoOption != null) {
            qualityOptions.add(autoOption)
        }

        // 2. Explicit resolution options (1080p, 720p, 480p, 360p)
        if (!isLive) {
            for (targetH in STANDARD_HEIGHTS) {
                val muxed = muxedStreams
                    .filter { it.height in (targetH - 40)..(targetH + 40) }
                    .sortedWith(compareByDescending<VideoStream> { isMp4(it) }.thenByDescending { it.bitrate })
                    .firstOrNull()

                val videoOnly = if (bestAudioUrl != null) {
                    videoOnlyStreams
                        .filter { it.height in (targetH - 40)..(targetH + 40) }
                        .sortedWith(compareByDescending<VideoStream> { isMp4(it) }.thenByDescending { it.bitrate })
                        .firstOrNull()
                } else {
                    null
                }

                // Prefer muxed when available at exact height (fast startup, lower failure rate);
                // use adaptive video-only + merged audio for 1080p / 480p / higher quality.
                val chosenOption = when {
                    muxed != null && targetH <= 720 -> StreamQualityOption(
                        label = "${targetH}p",
                        height = targetH,
                        videoUrl = muxed.content,
                        isMuxed = true,
                        mimeType = muxed.format?.mimeType,
                        bitrate = muxed.bitrate,
                    )
                    videoOnly != null && bestAudioUrl != null -> StreamQualityOption(
                        label = "${targetH}p",
                        height = targetH,
                        videoUrl = videoOnly.content,
                        audioUrl = bestAudioUrl,
                        isMuxed = false,
                        mimeType = videoOnly.format?.mimeType,
                        bitrate = videoOnly.bitrate,
                    )
                    muxed != null -> StreamQualityOption(
                        label = "${targetH}p",
                        height = targetH,
                        videoUrl = muxed.content,
                        isMuxed = true,
                        mimeType = muxed.format?.mimeType,
                        bitrate = muxed.bitrate,
                    )
                    else -> null
                }
                if (chosenOption != null) {
                    qualityOptions.add(chosenOption)
                }
            }
        }

        // 3. Audio-Only option
        if (bestAudioUrl != null) {
            qualityOptions.add(
                StreamQualityOption(
                    label = "Audio-Only",
                    height = 0,
                    videoUrl = bestAudioUrl,
                    audioUrl = null,
                    isAudioOnly = true,
                    mimeType = bestAudio.format?.mimeType,
                    bitrate = bestAudio.averageBitrate,
                ),
            )
        }

        if (qualityOptions.isEmpty()) {
            throw IOException("No playable streams found (live=$isLive, muxed=${muxedStreams.size}, videoOnly=${videoOnlyStreams.size}, audio=${info.audioStreams.size})")
        }

        val thumbnail = info.thumbnails
            .maxByOrNull { it.width * it.height }
            ?.url
            ?.takeIf { it.isNotBlank() }

        val chapters = info.streamSegments.mapNotNull { seg ->
            val t = seg.title?.trim().orEmpty()
            val sec = seg.startTimeSeconds
            if (t.isNotEmpty() && sec >= 0) {
                VideoChapter(title = t, startTimeMs = sec * 1000L)
            } else {
                null
            }
        }.sortedBy { it.startTimeMs }

        return ResolvedYouTubeStream(
            videoId = videoId,
            originalUrl = originalUrl,
            title = info.name?.trim().orEmpty().ifEmpty { "YouTube" },
            channel = info.uploaderName?.trim().orEmpty().ifEmpty { "YouTube" },
            thumbnailUrl = thumbnail,
            durationMs = if (isLive || info.duration < 0L) 0L else info.duration * 1000L,
            isLive = isLive,
            hlsUrl = hlsUrl,
            dashUrl = dashUrl,
            bestAudioUrl = bestAudioUrl,
            qualityOptions = qualityOptions,
            chapters = chapters,
        )
    }

    private fun isMp4(stream: VideoStream): Boolean {
        val mime = stream.format?.mimeType?.lowercase(Locale.US).orEmpty()
        return mime.contains("mp4") || mime.contains("avc")
    }

    private fun pickVideoForHeight(streams: List<VideoStream>, maxPreferredHeight: Int): VideoStream? {
        if (streams.isEmpty()) return null
        val withinCap = streams.filter { it.height in 1..maxPreferredHeight }
        val pool = withinCap.ifEmpty { streams }
        return pool.sortedWith(
            compareByDescending<VideoStream> { it.height }
                .thenByDescending { isMp4(it) }
                .thenByDescending { it.bitrate },
        ).firstOrNull()
    }

    private fun pickBestAudioStream(streams: List<AudioStream>): AudioStream? {
        val valid = streams.filter { it.isUrl && it.content.isNotBlank() }
        if (valid.isEmpty()) return null
        return valid.sortedWith(
            compareByDescending<AudioStream> {
                val mime = it.format?.mimeType?.lowercase(Locale.US).orEmpty()
                mime.contains("mp4") || mime.contains("m4a") || mime.contains("aac")
            }.thenByDescending { it.averageBitrate },
        ).firstOrNull()
    }

    /**
     * Lightweight HttpURLConnection Downloader for NewPipeExtractor (zero extra HTTP library deps).
     */
    private object HttpUrlConnectionDownloader : Downloader() {
        override fun execute(request: Request): Response {
            val method = request.httpMethod()
            val urlStr = request.url()
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = HTTP_TIMEOUT_MS
                readTimeout = HTTP_TIMEOUT_MS
                instanceFollowRedirects = true
                useCaches = false
                setRequestProperty("User-Agent", DEFAULT_USER_AGENT)
                request.headers().forEach { (headerName, values) ->
                    if (values.isNotEmpty()) {
                        setRequestProperty(headerName, values.joinToString(", "))
                    }
                }
                val data = request.dataToSend()
                if (data != null && data.isNotEmpty()) {
                    doOutput = true
                    outputStream.use { it.write(data) }
                }
            }
            return try {
                val status = conn.responseCode
                val message = conn.responseMessage.orEmpty()
                val bodyStream = if (status in 200..399) conn.inputStream else conn.errorStream
                val body = bodyStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                val latestUrl = conn.url?.toString() ?: urlStr
                if (status == 429) {
                    throw ReCaptchaException("HTTP 429 Too Many Requests / reCaptcha required", latestUrl)
                }
                Response(status, message, conn.headerFields, body, latestUrl)
            } finally {
                runCatching { conn.disconnect() }
            }
        }
    }
}
