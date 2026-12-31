package com.xplay.media.network

import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.runtime.Immutable
import com.xplay.media.data.db.XPlayDatabase
import com.xplay.media.data.db.YtDlpDownloadEntity
import com.xplay.media.data.repository.MediaRepository
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

sealed interface DownloadDeleteOutcome {
    data object Deleted : DownloadDeleteOutcome
    data class NeedsConfirmation(val intentSender: IntentSender) : DownloadDeleteOutcome
    data class Failed(val message: String) : DownloadDeleteOutcome
}

@Immutable
data class YtDlpLiveTaskState(
    val statusText: String = "Connecting…",
    val progressPercent: Float = -1f, // < 0f means indeterminate
    val etaSeconds: Long = -1L,
    val speedText: String = "",
    val recentLogs: List<String> = emptyList(),
    val fullError: String? = null,
    val isUpdatingEngine: Boolean = false,
)

object YtDlpPaths {
    const val VIDEO_SUBFOLDER = "Download/XPlay/Video"
    const val AUDIO_SUBFOLDER = "Download/XPlay/Audio"
    const val MIN_VALID_MEDIA_BYTES = 1024L

    val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "webm", "mov", "m4v", "3gp")
    val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "opus", "ogg", "flac", "wav", "aac")
    val BLOCKED_EXTENSIONS = setOf(
        "part", "ytdl", "temp", "tmp", "aria2",
        "webp", "jpg", "jpeg", "png",
        "json", "srt", "vtt", "ass",
    )
    private val JUNK_CLEANUP_EXTENSIONS = setOf("part", "ytdl", "temp", "tmp", "aria2", "webp")
    val FRAGMENT_REGEX = Regex("""\.f\d+\.(mp4|m4a|webm|mkv)$""", RegexOption.IGNORE_CASE)

    fun defaultVideoDir(): File {
        val base = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        return File(base, "XPlay/Video")
    }

    fun defaultAudioDir(): File {
        val base = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        return File(base, "XPlay/Audio")
    }

    fun ensureWritableNoHidden(dir: File): File {
        if (!dir.exists()) {
            dir.mkdirs()
        }
        // Never leave a .nomedia marker inside XPlay download folders so Android Gallery/Music index them.
        val nomedia = File(dir, ".nomedia")
        if (nomedia.exists()) {
            runCatching { nomedia.delete() }
        }
        return dir
    }

    fun sanitizeFileName(raw: String, fallback: String): String {
        val cleaned = raw
            .replace(Regex("[\\\\/:*?\"<>|\\r\\n\\u0000-\\u001F]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trimEnd('.', ' ')
            .take(120)
            .trimEnd('.', ' ')
        return cleaned.ifBlank { fallback }
    }

    fun resolveDisplayPath(file: File): String {
        val abs = file.absolutePath.replace('\\', '/')
        val marker = "/Download/"
        val idx = abs.indexOf(marker, ignoreCase = true)
        return if (idx >= 0) abs.substring(idx + 1) else abs
    }

    /**
     * Exact directory segment check for `Download/XPlay/Video` or `Download/XPlay/Audio`.
     */
    fun isExactXPlayRelativePath(relativePath: String?, isVideo: Boolean): Boolean {
        if (relativePath.isNullOrBlank()) return false
        val normalized = relativePath.replace('\\', '/').trim().trim('/')
        val expected = if (isVideo) VIDEO_SUBFOLDER else AUDIO_SUBFOLDER
        return normalized.equals(expected, ignoreCase = true)
    }

    fun isInsideXPlayDownloadDir(path: String): Boolean {
        val normalized = path.replace('\\', '/').lowercase(Locale.US)
        return normalized.contains("/download/xplay/video/") ||
            normalized.contains("/download/xplay/audio/") ||
            normalized.endsWith("/download/xplay/video") ||
            normalized.endsWith("/download/xplay/audio")
    }

    fun isBlockedOrFragmentName(fileName: String): Boolean {
        val lower = fileName.lowercase(Locale.US)
        if (lower.startsWith(".")) return true
        if (lower.contains(".part-frag")) return true
        if (FRAGMENT_REGEX.containsMatchIn(lower)) return true
        val ext = lower.substringAfterLast('.', "")
        if (ext.isNotEmpty() && ext in BLOCKED_EXTENSIONS) return true
        return false
    }

    fun isValidCompletedMediaFile(file: File, isVideo: Boolean? = null): Boolean {
        if (!file.exists() || !file.isFile || file.length() <= MIN_VALID_MEDIA_BYTES) return false
        val name = file.name
        if (isBlockedOrFragmentName(name)) return false
        val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
        return when (isVideo) {
            true -> ext in VIDEO_EXTENSIONS
            false -> ext in AUDIO_EXTENSIONS
            null -> ext in VIDEO_EXTENSIONS || ext in AUDIO_EXTENSIONS
        }
    }

    fun isValidCompletedMediaName(fileName: String, sizeBytes: Long, isVideo: Boolean): Boolean {
        if (sizeBytes <= MIN_VALID_MEDIA_BYTES) return false
        if (isBlockedOrFragmentName(fileName)) return false
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        return if (isVideo) ext in VIDEO_EXTENSIONS else ext in AUDIO_EXTENSIONS
    }

    fun isOrphanedJunkFile(file: File): Boolean {
        if (!file.isFile) return false
        val lower = file.name.lowercase(Locale.US)
        if (lower.contains(".part-frag")) return true
        if (FRAGMENT_REGEX.containsMatchIn(lower)) return true
        val ext = lower.substringAfterLast('.', "")
        return ext in JUNK_CLEANUP_EXTENSIONS
    }

    /**
     * Strictly removes leftover temp/partial/fragment/webp junk inside
     * `Download/XPlay/Video/` and `Download/XPlay/Audio/` ONLY.
     * Never touches valid completed media or files outside `Download/XPlay/`.
     */
    fun cleanOrphanedTempFiles(): Int {
        var removed = 0
        listOf(defaultVideoDir(), defaultAudioDir()).forEach { dir ->
            if (!dir.exists() || !dir.isDirectory) return@forEach
            val children = dir.listFiles() ?: return@forEach
            for (child in children) {
                if (isOrphanedJunkFile(child)) {
                    if (runCatching { child.delete() }.getOrDefault(false)) {
                        removed++
                    }
                }
            }
        }
        return removed
    }
}

/**
 * Executes yt-dlp downloads inside app-private temp storage (Scoped Storage & emoji-safe),
 * moves verified outputs into `Download/XPlay/Video` or `Download/XPlay/Audio` via MediaStore,
 * keeps live throttled progress + logs, handles cancel/retry, and provides Scoped-Storage-safe deletion.
 */
class YtDlpDownloadManager(
    private val appContext: Context,
    private val database: XPlayDatabase,
    private val ytDlpManager: YtDlpManager,
    private val mediaRepository: MediaRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val semaphore = Semaphore(permits = 2)
    private val activeIds = ConcurrentHashMap.newKeySet<String>()
    private val cancelledIds = ConcurrentHashMap.newKeySet<String>()
    private val lastProgressWriteMs = ConcurrentHashMap<String, Long>()
    private val logBuffers = ConcurrentHashMap<String, ArrayDeque<String>>()

    private val _liveStates = MutableStateFlow<Map<String, YtDlpLiveTaskState>>(emptyMap())
    val liveStates: StateFlow<Map<String, YtDlpLiveTaskState>> = _liveStates.asStateFlow()

    val downloads: Flow<List<YtDlpDownloadEntity>> = database.ytDlpDownloadDao().observeAll()

    fun enqueueDownload(config: YtDlpDownloadConfig): String {
        val id = "dl_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val isAudio = config.mode == YtDlpDownloadMode.AUDIO
        val mediaType = if (isAudio) "AUDIO" else "VIDEO"
        val resolvedDir = if (isAudio) YtDlpPaths.defaultAudioDir() else YtDlpPaths.defaultVideoDir()
        val qualityLabel = when (config.mode) {
            YtDlpDownloadMode.AUDIO -> {
                val fmt = config.selectedAudioFormat
                val container = config.container.ifBlank { fmt?.ext ?: "mp3" }.uppercase(Locale.US)
                val br = fmt?.resolutionLabel?.takeIf { it.isNotBlank() } ?: "Best"
                "$container $br"
            }
            YtDlpDownloadMode.VIDEO -> {
                config.selectedVideoFormat?.resolutionLabel ?: "Best"
            }
            YtDlpDownloadMode.COMMAND -> "Custom"
        }
        val formatId = when (config.mode) {
            YtDlpDownloadMode.AUDIO -> config.selectedAudioFormat?.formatId.orEmpty()
            YtDlpDownloadMode.VIDEO -> config.selectedVideoFormat?.formatId.orEmpty()
            YtDlpDownloadMode.COMMAND -> ""
        }
        val approxSize = when (config.mode) {
            YtDlpDownloadMode.AUDIO -> config.selectedAudioFormat?.fileSizeBytes ?: 0L
            YtDlpDownloadMode.VIDEO -> config.selectedVideoFormat?.fileSizeBytes ?: 0L
            YtDlpDownloadMode.COMMAND -> 0L
        }

        val entity = YtDlpDownloadEntity(
            id = id,
            url = config.url.trim(),
            title = YtDlpManager.sanitizeMediaTitle(config.title, config.url),
            author = config.author.trim(),
            mediaType = mediaType,
            thumbnailUrl = config.thumbnailUrl,
            qualityLabel = qualityLabel,
            formatId = formatId,
            container = config.container,
            outputDir = resolvedDir.absolutePath,
            totalSizeBytes = approxSize,
            progressPercent = 0f,
            etaSeconds = -1L,
            status = STATUS_QUEUED,
            configJson = serializeConfig(config),
            createdAtMs = System.currentTimeMillis(),
        )

        cancelledIds.remove(id)
        activeIds.add(id)
        setLiveState(
            id,
            YtDlpLiveTaskState(
                statusText = "Queued…",
                progressPercent = -1f,
            ),
        )
        scope.launch {
            database.ytDlpDownloadDao().upsert(entity)
            YtDlpDownloadService.updateNotification(
                context = appContext,
                downloadId = id,
                title = entity.title,
                statusText = "Queued…",
                progress = -1,
            )
            runDownloadJob(id, entity, config)
        }
        return id
    }

    fun cancelDownload(downloadId: String) {
        cancelledIds.add(downloadId)
        activeIds.remove(downloadId)
        runCatching { YoutubeDL.getInstance().destroyProcessById(downloadId) }
        appendLog(downloadId, "Cancelled by user.")
        scope.launch {
            database.ytDlpDownloadDao().deleteById(downloadId)
            removeLiveState(downloadId)
            YtDlpPaths.cleanOrphanedTempFiles()
            if (activeIds.isEmpty()) {
                YtDlpDownloadService.stopService(appContext)
            }
        }
    }

    fun retryDownload(entity: YtDlpDownloadEntity) {
        val restored = deserializeConfig(entity.configJson, entity)
        cancelledIds.remove(entity.id)
        activeIds.add(entity.id)
        logBuffers.remove(entity.id)
        setLiveState(
            entity.id,
            YtDlpLiveTaskState(
                statusText = "Connecting…",
                progressPercent = -1f,
            ),
        )
        scope.launch {
            database.ytDlpDownloadDao().upsert(
                entity.copy(
                    status = STATUS_QUEUED,
                    progressPercent = 0f,
                    etaSeconds = -1L,
                    errorMessage = null,
                ),
            )
            runDownloadJob(entity.id, entity, restored)
        }
    }

    fun applyErrorFixAction(
        entity: YtDlpDownloadEntity,
        action: ErrorFixAction,
        onMessage: (String) -> Unit = {},
    ) {
        val currentLive = _liveStates.value[entity.id]
        if (currentLive?.isUpdatingEngine == true) {
            onMessage("yt-dlp update already running…")
            return
        }

        val tempRoot = appContext.getExternalFilesDir(null) ?: appContext.cacheDir
        val tempDir = File(tempRoot, "xplay_tmp/${entity.id}")

        when (action) {
            ErrorFixAction.UPDATE_AND_RETRY -> {
                if (activeIds.any { it != entity.id }) {
                    onMessage("Finish active downloads before updating")
                    return
                }
                val previousError = currentLive?.fullError ?: entity.errorMessage
                val previousLogs = getRecentLogs(entity.id)
                activeIds.add(entity.id)
                cancelledIds.remove(entity.id)
                setLiveState(
                    entity.id,
                    YtDlpLiveTaskState(
                        statusText = "Updating yt-dlp…",
                        progressPercent = -1f,
                        recentLogs = previousLogs,
                        fullError = previousError,
                        isUpdatingEngine = true,
                    ),
                )
                scope.launch {
                    val updateRes = ytDlpManager.updateYtDlp(appContext)
                    if (updateRes.isSuccess) {
                        val msg = updateRes.getOrNull() ?: "yt-dlp updated successfully"
                        withContext(Dispatchers.Main) { onMessage(msg) }
                        if (entity.id in cancelledIds) {
                            cancelledIds.remove(entity.id)
                            activeIds.remove(entity.id)
                            removeLiveState(entity.id)
                            return@launch
                        }
                        runCatching { tempDir.deleteRecursively() }
                        val restored = deserializeConfig(entity.configJson, entity)
                        logBuffers.remove(entity.id)
                        setLiveState(
                            entity.id,
                            YtDlpLiveTaskState(
                                statusText = "Connecting…",
                                progressPercent = -1f,
                                isUpdatingEngine = false,
                            ),
                        )
                        database.ytDlpDownloadDao().upsert(
                            entity.copy(
                                status = STATUS_QUEUED,
                                progressPercent = 0f,
                                etaSeconds = -1L,
                                errorMessage = null,
                            ),
                        )
                        runDownloadJob(entity.id, entity, restored)
                    } else {
                        val err = updateRes.exceptionOrNull()
                        val errMsg = err?.message?.takeIf { it.isNotBlank() }
                            ?: err?.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: "yt-dlp update failed"
                        appendLog(entity.id, "UPDATE ERROR: $errMsg")
                        activeIds.remove(entity.id)
                        setLiveState(
                            entity.id,
                            YtDlpLiveTaskState(
                                statusText = errMsg,
                                progressPercent = 0f,
                                recentLogs = getRecentLogs(entity.id),
                                fullError = previousError ?: errMsg,
                                isUpdatingEngine = false,
                            ),
                        )
                        withContext(Dispatchers.Main) {
                            onMessage("Update failed: $errMsg")
                        }
                    }
                }
            }

            ErrorFixAction.RETRY -> {
                scope.launch { runCatching { tempDir.deleteRecursively() } }
                retryDownload(entity)
            }

            ErrorFixAction.TRY_720P -> {
                val baseConfig = deserializeConfig(entity.configJson, entity)
                val overrideSelector = "best[height<=720][ext=mp4]/bestvideo[height<=720]+bestaudio/best[height<=720]/best"
                val updatedConfig = baseConfig.copy(
                    mode = YtDlpDownloadMode.VIDEO,
                    container = "mp4",
                    saveDirPath = YtDlpPaths.defaultVideoDir().absolutePath,
                    rawFormatSelectorOverride = overrideSelector,
                    includeAudioTrack = true,
                )
                val updatedEntity = entity.copy(
                    mediaType = "VIDEO",
                    container = "mp4",
                    qualityLabel = "720p MP4",
                    outputDir = YtDlpPaths.defaultVideoDir().absolutePath,
                    configJson = serializeConfig(updatedConfig),
                    status = STATUS_QUEUED,
                    progressPercent = 0f,
                    etaSeconds = -1L,
                    errorMessage = null,
                )
                launchReconfiguredTask(updatedEntity, updatedConfig, tempDir)
            }

            ErrorFixAction.TRY_AUTO_MP4 -> {
                val baseConfig = deserializeConfig(entity.configJson, entity)
                val updatedConfig = baseConfig.copy(
                    mode = YtDlpDownloadMode.VIDEO,
                    container = "mp4",
                    saveDirPath = YtDlpPaths.defaultVideoDir().absolutePath,
                    rawFormatSelectorOverride = "best[ext=mp4]/best",
                    includeAudioTrack = true,
                )
                val updatedEntity = entity.copy(
                    mediaType = "VIDEO",
                    container = "mp4",
                    qualityLabel = "Auto MP4",
                    outputDir = YtDlpPaths.defaultVideoDir().absolutePath,
                    configJson = serializeConfig(updatedConfig),
                    status = STATUS_QUEUED,
                    progressPercent = 0f,
                    etaSeconds = -1L,
                    errorMessage = null,
                )
                launchReconfiguredTask(updatedEntity, updatedConfig, tempDir)
            }

            ErrorFixAction.TRY_AUDIO -> {
                val baseConfig = deserializeConfig(entity.configJson, entity)
                val updatedConfig = baseConfig.copy(
                    mode = YtDlpDownloadMode.AUDIO,
                    container = "mp3",
                    selectedVideoFormat = null,
                    selectedAudioFormat = null,
                    audioTrackFormatId = null,
                    rawFormatSelectorOverride = null,
                    saveDirPath = YtDlpPaths.defaultAudioDir().absolutePath,
                )
                val updatedEntity = entity.copy(
                    mediaType = "AUDIO",
                    container = "mp3",
                    qualityLabel = "MP3 Best",
                    formatId = "",
                    outputDir = YtDlpPaths.defaultAudioDir().absolutePath,
                    configJson = serializeConfig(updatedConfig),
                    status = STATUS_QUEUED,
                    progressPercent = 0f,
                    etaSeconds = -1L,
                    errorMessage = null,
                )
                launchReconfiguredTask(updatedEntity, updatedConfig, tempDir)
            }
        }
    }

    private fun launchReconfiguredTask(
        updatedEntity: YtDlpDownloadEntity,
        updatedConfig: YtDlpDownloadConfig,
        tempDir: File,
    ) {
        cancelledIds.remove(updatedEntity.id)
        activeIds.add(updatedEntity.id)
        logBuffers.remove(updatedEntity.id)
        setLiveState(
            updatedEntity.id,
            YtDlpLiveTaskState(
                statusText = "Connecting…",
                progressPercent = -1f,
            ),
        )
        scope.launch {
            runCatching { tempDir.deleteRecursively() }
            database.ytDlpDownloadDao().upsert(updatedEntity)
            runDownloadJob(updatedEntity.id, updatedEntity, updatedConfig)
        }
    }

    fun removeRecord(downloadId: String) {
        if (downloadId in activeIds) {
            cancelDownload(downloadId)
            return
        }
        scope.launch {
            database.ytDlpDownloadDao().deleteById(downloadId)
            removeLiveState(downloadId)
            logBuffers.remove(downloadId)
        }
    }

    fun cleanOrphanedTempFilesAsync() {
        scope.launch {
            YtDlpPaths.cleanOrphanedTempFiles()
        }
    }

    private suspend fun runDownloadJob(
        id: String,
        entity: YtDlpDownloadEntity,
        config: YtDlpDownloadConfig,
    ) {
        val tempRoot = appContext.getExternalFilesDir(null) ?: appContext.cacheDir
        val tempDir = File(tempRoot, "xplay_tmp/$id")
        semaphore.withPermit {
            if (id in cancelledIds) {
                cancelledIds.remove(id)
                activeIds.remove(id)
                removeLiveState(id)
                if (activeIds.isEmpty()) YtDlpDownloadService.stopService(appContext)
                return@withPermit
            }

            var lastOutputLine = ""
            try {
                tempDir.deleteRecursively()
                if (!tempDir.mkdirs() && !tempDir.exists()) {
                    error("Could not create private temp folder for download.")
                }

                setLiveState(id, YtDlpLiveTaskState(statusText = "Connecting…", progressPercent = -1f))
                database.ytDlpDownloadDao().updateProgress(
                    id = id,
                    status = STATUS_DOWNLOADING,
                    progress = 0f,
                    etaSeconds = -1L,
                )
                YtDlpDownloadService.updateNotification(
                    context = appContext,
                    downloadId = id,
                    title = entity.title,
                    statusText = "Connecting…",
                    progress = -1,
                )

                val initResult = ytDlpManager.ensureInitialized(appContext)
                if (initResult.isFailure) {
                    val cause = initResult.exceptionOrNull()
                    val msg = cause?.message ?: cause?.localizedMessage ?: "Failed to initialize yt-dlp engine."
                    appendLog(id, "INIT ERROR: $msg")
                    throw IllegalStateException(msg, cause)
                }

                val request = buildRequest(config, tempDir)
                appendLog(id, "Starting yt-dlp in app-private temp folder…")
                setLiveState(
                    id,
                    YtDlpLiveTaskState(
                        statusText = "Fetching stream…",
                        progressPercent = -1f,
                        recentLogs = getRecentLogs(id),
                    ),
                )

                var lastReportedInt = -1
                var lastStatus = STATUS_DOWNLOADING

                val response = YoutubeDL.getInstance().execute(request, id) { progress, etaInSeconds, line ->
                    if (id in cancelledIds) return@execute
                    val cleanLine = line.trim()
                    if (cleanLine.isNotEmpty()) {
                        lastOutputLine = cleanLine
                        appendLog(id, cleanLine)
                    }

                    val isMerging = cleanLine.contains("[Merger]", ignoreCase = true) ||
                        cleanLine.contains("[ExtractAudio]", ignoreCase = true) ||
                        cleanLine.contains("[VideoConvertor]", ignoreCase = true) ||
                        cleanLine.contains("[EmbedThumbnail]", ignoreCase = true) ||
                        cleanLine.contains("[Fixup", ignoreCase = true)

                    val parsedPct = when {
                        progress >= 0f && progress <= 100f -> progress
                        else -> REGEX_PERCENT.find(cleanLine)?.groupValues?.getOrNull(1)?.toFloatOrNull() ?: -1f
                    }
                    val rawSpeedText = REGEX_SPEED.find(cleanLine)?.groupValues?.getOrNull(1).orEmpty()
                    val speedText = rawSpeedText
                        .replace("KiB/s", "KB/s", ignoreCase = true)
                        .replace("MiB/s", "MB/s", ignoreCase = true)
                        .replace("GiB/s", "GB/s", ignoreCase = true)
                        .replace(" ", "")
                    val bytesText = REGEX_BYTES.find(cleanLine)?.groupValues?.getOrNull(1).orEmpty()
                    val currentStatus = if (isMerging) STATUS_MERGING else STATUS_DOWNLOADING

                    val now = System.currentTimeMillis()
                    val lastWrite = lastProgressWriteMs[id] ?: 0L
                    val roundedInt = parsedPct.toInt()
                    val shouldEmit = currentStatus != lastStatus ||
                        (roundedInt in 0..100 && roundedInt != lastReportedInt) ||
                        now - lastWrite >= 280L

                    if (shouldEmit) {
                        lastProgressWriteMs[id] = now
                        lastStatus = currentStatus
                        if (roundedInt in 0..100) lastReportedInt = roundedInt

                        val statusText = when {
                            isMerging -> "Merging with FFmpeg…"
                            parsedPct > 0f -> {
                                val parts = mutableListOf<String>()
                                parts.add("Downloading · ${parsedPct.toInt()}%")
                                if (speedText.isNotBlank()) parts.add(speedText)
                                if (etaInSeconds > 0L && speedText.isBlank()) parts.add("${etaInSeconds}s left")
                                parts.joinToString(" · ")
                            }
                            speedText.isNotBlank() || bytesText.isNotBlank() -> {
                                listOfNotNull(
                                    "Downloading",
                                    bytesText.takeIf { it.isNotBlank() },
                                    speedText.takeIf { it.isNotBlank() },
                                ).joinToString(" · ")
                            }
                            cleanLine.isNotEmpty() -> cleanLine.take(64)
                            else -> "Fetching stream…"
                        }

                        setLiveState(
                            id,
                            YtDlpLiveTaskState(
                                statusText = statusText,
                                progressPercent = if (parsedPct > 0f && !isMerging) parsedPct else -1f,
                                etaSeconds = etaInSeconds,
                                speedText = speedText,
                                recentLogs = getRecentLogs(id),
                            ),
                        )

                        YtDlpDownloadService.updateNotification(
                            context = appContext,
                            downloadId = id,
                            title = entity.title,
                            statusText = statusText,
                            progress = if (parsedPct > 0f && !isMerging) parsedPct.toInt() else -1,
                        )

                        val dbProgress = if (parsedPct > 0f) parsedPct.coerceIn(0f, 100f) else 0f
                        scope.launch {
                            database.ytDlpDownloadDao().updateProgress(
                                id = id,
                                status = currentStatus,
                                progress = dbProgress,
                                etaSeconds = etaInSeconds,
                            )
                        }
                    }
                }

                if (id in cancelledIds) {
                    cancelledIds.remove(id)
                    return@withPermit
                }

                val isAudioMode = config.mode == YtDlpDownloadMode.AUDIO
                val isVideoFilter: Boolean? = when (config.mode) {
                    YtDlpDownloadMode.VIDEO -> true
                    YtDlpDownloadMode.AUDIO -> false
                    YtDlpDownloadMode.COMMAND -> null
                }

                val tempMergedFile = findValidDownloadedFile(tempDir, isVideoFilter)
                if (tempMergedFile == null) {
                    val stderr = response.err.trim()
                    val stdoutTail = response.out.trim().lines().takeLast(6).joinToString("\n")
                    val detail = buildString {
                        append("No valid completed media file was produced.")
                        if (stderr.isNotBlank()) {
                            append("\n\n").append(stderr)
                        } else if (stdoutTail.isNotBlank()) {
                            append("\n\n").append(stdoutTail)
                        }
                    }
                    error(detail)
                }

                val finalIsVideo = tempMergedFile.extension.lowercase(Locale.US) in YtDlpPaths.VIDEO_EXTENSIONS ||
                    !isAudioMode
                val ext = tempMergedFile.extension.lowercase(Locale.US).ifBlank {
                    if (finalIsVideo) "mp4" else "mp3"
                }
                val safeTitle = YtDlpPaths.sanitizeFileName(config.title, tempMergedFile.nameWithoutExtension)
                val finalDisplayName = "$safeTitle.$ext"
                val mimeType = resolveMimeType(finalDisplayName, finalIsVideo)

                setLiveState(
                    id,
                    YtDlpLiveTaskState(
                        statusText = "Saving to library…",
                        progressPercent = 100f,
                        recentLogs = getRecentLogs(id),
                    ),
                )

                val savedRef = moveTempFileToPublicStorage(
                    sourceFile = tempMergedFile,
                    displayName = finalDisplayName,
                    mimeType = mimeType,
                    isVideo = finalIsVideo,
                )

                val finalSize = tempMergedFile.length()
                // Notify MediaScanner & XPlay library so Gallery / Music / Videos update immediately.
                val publicFileForScan = File(
                    if (finalIsVideo) YtDlpPaths.defaultVideoDir() else YtDlpPaths.defaultAudioDir(),
                    finalDisplayName,
                )
                if (publicFileForScan.exists()) {
                    MediaScannerConnection.scanFile(
                        appContext,
                        arrayOf(publicFileForScan.absolutePath),
                        arrayOf(mimeType),
                        null,
                    )
                } else if (!savedRef.startsWith("content://")) {
                    MediaScannerConnection.scanFile(
                        appContext,
                        arrayOf(savedRef),
                        arrayOf(mimeType),
                        null,
                    )
                }
                mediaRepository.refreshAllMedia()

                database.ytDlpDownloadDao().updateFinished(
                    id = id,
                    status = STATUS_COMPLETED,
                    progress = 100f,
                    filePath = savedRef,
                    sizeBytes = finalSize,
                    errorMessage = null,
                    completedAtMs = System.currentTimeMillis(),
                )
                removeLiveState(id)
                logBuffers.remove(id)
            } catch (t: Throwable) {
                if (id in cancelledIds) {
                    cancelledIds.remove(id)
                    removeLiveState(id)
                } else {
                    val rawError = t.message?.takeIf { it.isNotBlank() }
                        ?: t.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: t.toString()
                    val fullErrorText = buildString {
                        append(rawError)
                        if (lastOutputLine.isNotBlank() && !rawError.contains(lastOutputLine)) {
                            append("\n\nLast output: ").append(lastOutputLine)
                        }
                    }
                    appendLog(id, "ERROR: $rawError")
                    setLiveState(
                        id,
                        YtDlpLiveTaskState(
                            statusText = rawError.lineSequence().firstOrNull()?.take(80) ?: "Download failed",
                            progressPercent = 0f,
                            recentLogs = getRecentLogs(id),
                            fullError = fullErrorText,
                        ),
                    )
                    database.ytDlpDownloadDao().updateFinished(
                        id = id,
                        status = STATUS_FAILED,
                        progress = 0f,
                        filePath = null,
                        sizeBytes = entity.totalSizeBytes,
                        errorMessage = fullErrorText,
                        completedAtMs = System.currentTimeMillis(),
                    )
                    YtDlpPaths.cleanOrphanedTempFiles()
                }
            } finally {
                // Always clean up app-private temp folder on success, error, or cancel.
                runCatching { tempDir.deleteRecursively() }
                activeIds.remove(id)
                lastProgressWriteMs.remove(id)
                if (activeIds.isEmpty()) {
                    YtDlpDownloadService.stopService(appContext)
                }
            }
        }
    }

    private fun buildRequest(config: YtDlpDownloadConfig, tempDir: File): YoutubeDLRequest {
        val request = YoutubeDLRequest(config.url.trim())
        // Required resilient options — NO --print, NO -q/--quiet, NO --simulate, NO forced IPv4
        request.addOption("--newline")
        request.addOption("--progress")
        request.addOption("--no-playlist")
        request.addOption("--no-mtime")
        request.addOption("--socket-timeout", "20")
        request.addOption("--retries", "3")
        request.addOption("--fragment-retries", "3")
        request.addOption("-o", "${tempDir.absolutePath}/%(id)s.%(ext)s")

        when (config.mode) {
            YtDlpDownloadMode.COMMAND -> {
                tokenizeArgs(config.customCommand).forEach { token ->
                    if (token != config.url.trim() && token != "yt-dlp" &&
                        token != "--simulate" && token != "-s" &&
                        token != "-q" && token != "--quiet" &&
                        token != "--print"
                    ) {
                        request.addOption(token)
                    }
                }
            }

            YtDlpDownloadMode.AUDIO -> {
                val fmtId = config.selectedAudioFormat?.formatId?.takeIf { it.isNotBlank() }
                val selector = if (fmtId != null) "$fmtId/bestaudio/best" else "bestaudio/best"
                request.addOption("-f", selector)
                request.addOption("-x")
                val targetContainer = config.container.lowercase(Locale.US).ifBlank { "mp3" }
                if (targetContainer != "default") {
                    request.addOption("--audio-format", targetContainer)
                } else {
                    request.addOption("--audio-format", "mp3")
                }
                request.addOption("--audio-quality", "0")
                if (config.embedThumbnail) {
                    request.addOption("--embed-thumbnail")
                }
                if (config.cropThumbnail) {
                    request.addOption(
                        "--ppa",
                        "ThumbnailsConvertor+FFmpeg_o:-c:v mjpeg -vf crop='min(iw,ih)':'min(iw,ih)'",
                    )
                }
                if (config.embedMetadata) {
                    request.addOption("--embed-metadata")
                }
                if (config.embedChapters) {
                    request.addOption("--embed-chapters")
                }
                if (config.splitChapters) {
                    request.addOption("--split-chapters")
                }
                if (config.sponsorBlockRemove) {
                    request.addOption("--sponsorblock-remove", "all")
                }
                if (config.cutRange.isNotBlank()) {
                    request.addOption("--download-sections", "*${config.cutRange.trim()}")
                }
                appendExtraCommands(request, config.extraCommands)
            }

            YtDlpDownloadMode.VIDEO -> {
                val vFmt = config.selectedVideoFormat
                val aFmtId = config.audioTrackFormatId?.takeIf { it.isNotBlank() }
                val overrideSelector = config.rawFormatSelectorOverride?.takeIf { it.isNotBlank() }
                val formatSelector = when {
                    overrideSelector != null -> overrideSelector
                    vFmt != null && vFmt.hasBoth -> "${vFmt.formatId}/best[ext=mp4]/best"
                    vFmt != null && config.includeAudioTrack && aFmtId != null ->
                        "${vFmt.formatId}+$aFmtId/${vFmt.formatId}+bestaudio/best[ext=mp4]/best"
                    vFmt != null && config.includeAudioTrack ->
                        "${vFmt.formatId}+bestaudio/best[ext=mp4]/best"
                    vFmt != null -> "${vFmt.formatId}/best[ext=mp4]/best"
                    else -> "bestvideo+bestaudio/best[ext=mp4]/best"
                }
                request.addOption("-f", formatSelector)

                val container = config.container.lowercase(Locale.US).ifBlank { "default" }
                val mergeFormat = if (container == "default") "mp4" else container
                request.addOption("--merge-output-format", mergeFormat)

                if (config.recodeVideo) {
                    request.addOption("--recode-video", mergeFormat)
                }
                if (config.embedThumbnail) {
                    request.addOption("--embed-thumbnail")
                }
                if (config.cropThumbnail) {
                    request.addOption(
                        "--ppa",
                        "ThumbnailsConvertor+FFmpeg_o:-c:v mjpeg -vf crop='min(iw,ih)':'min(iw,ih)'",
                    )
                }
                if (config.embedChapters) {
                    request.addOption("--embed-chapters")
                }
                if (config.embedMetadata) {
                    request.addOption("--embed-metadata")
                }
                if (config.embedSubtitles) {
                    request.addOption("--embed-subs")
                    request.addOption("--write-auto-subs")
                }
                if (config.liveFromStart) {
                    request.addOption("--live-from-start")
                }
                if (config.sponsorBlockRemove) {
                    request.addOption("--sponsorblock-remove", "all")
                }
                if (config.cutRange.isNotBlank()) {
                    request.addOption("--download-sections", "*${config.cutRange.trim()}")
                }
                appendExtraCommands(request, config.extraCommands)
            }
        }
        return request
    }

    private fun findValidDownloadedFile(tempDir: File, isVideo: Boolean?): File? {
        val candidates = tempDir.listFiles()
            ?.filter { YtDlpPaths.isValidCompletedMediaFile(it, isVideo) }
            ?: return null
        if (candidates.isNotEmpty()) {
            return candidates.maxByOrNull { it.length() }
        }
        // Fallback: if mode asked for video/audio and yt-dlp returned the alternate valid media container
        return tempDir.listFiles()
            ?.filter { YtDlpPaths.isValidCompletedMediaFile(it, null) }
            ?.maxByOrNull { it.length() }
    }

    private fun moveTempFileToPublicStorage(
        sourceFile: File,
        displayName: String,
        mimeType: String,
        isVideo: Boolean,
    ): String {
        val relPath = if (isVideo) YtDlpPaths.VIDEO_SUBFOLDER else YtDlpPaths.AUDIO_SUBFOLDER
        val targetDir = YtDlpPaths.ensureWritableNoHidden(
            if (isVideo) YtDlpPaths.defaultVideoDir() else YtDlpPaths.defaultAudioDir(),
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = appContext.contentResolver
            val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(collection, values)
                ?: throw IllegalStateException("Could not create destination entry in $relPath.")
            try {
                val outStream = resolver.openOutputStream(uri)
                    ?: throw IllegalStateException("Could not open output stream for $displayName.")
                FileInputStream(sourceFile).use { input ->
                    outStream.use { out ->
                        input.copyTo(out, bufferSize = 64 * 1024)
                        out.flush()
                    }
                }
                val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
                return uri.toString()
            } catch (t: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw t
            }
        } else {
            val baseName = displayName.substringBeforeLast('.')
            val ext = displayName.substringAfterLast('.', "")
            var destFile = File(targetDir, displayName)
            var counter = 1
            while (destFile.exists()) {
                val candidate = if (ext.isNotEmpty()) "$baseName ($counter).$ext" else "$baseName ($counter)"
                destFile = File(targetDir, candidate)
                counter++
            }
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(destFile).use { out ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                    out.flush()
                }
            }
            if (!destFile.exists() || destFile.length() <= YtDlpPaths.MIN_VALID_MEDIA_BYTES) {
                runCatching { destFile.delete() }
                error("Copied output file is empty or incomplete.")
            }
            return destFile.absolutePath
        }
    }

    /**
     * Scoped-Storage-safe deletion restricted strictly to `Download/XPlay/Video`,
     * `Download/XPlay/Audio`, or explicit DB-tracked XPlay download records.
     */
    suspend fun deleteDownloadedItem(
        filePathOrUri: String?,
        displayName: String,
        isVideo: Boolean,
        recordId: String?,
    ): DownloadDeleteOutcome = withContext(Dispatchers.IO) {
        val hasValidTarget = !filePathOrUri.isNullOrBlank()
        val isAllowedByPath = filePathOrUri != null && (
            filePathOrUri.startsWith("content://", ignoreCase = true) ||
                YtDlpPaths.isInsideXPlayDownloadDir(filePathOrUri)
            )
        if (hasValidTarget && !isAllowedByPath && recordId.isNullOrBlank()) {
            return@withContext DownloadDeleteOutcome.Failed("Refused to delete file outside Download/XPlay/.")
        }

        val resolver = appContext.contentResolver
        var targetUri: Uri? = filePathOrUri
            ?.takeIf { it.startsWith("content://", ignoreCase = true) }
            ?.let { Uri.parse(it) }
        val localFile: File? = filePathOrUri
            ?.takeIf { it.isNotBlank() && !it.startsWith("content://", ignoreCase = true) }
            ?.let { File(it) }
            ?: if (displayName.isNotBlank()) {
                val baseDir = if (isVideo) YtDlpPaths.defaultVideoDir() else YtDlpPaths.defaultAudioDir()
                File(baseDir, displayName).takeIf { it.exists() }
            } else null

        if (targetUri == null) {
            targetUri = findMediaStoreUriForXPlayFile(displayName, localFile?.absolutePath, isVideo)
        }

        var physicalRemoved = false
        var scannedPath: String? = null

        // 1. Attempt ContentResolver.delete on MediaStore URI
        if (targetUri != null) {
            try {
                val rows = resolver.delete(targetUri, null, null)
                if (rows > 0) physicalRemoved = true
            } catch (e: RecoverableSecurityException) {
                return@withContext DownloadDeleteOutcome.NeedsConfirmation(
                    e.userAction.actionIntent.intentSender,
                )
            } catch (_: SecurityException) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val pending = runCatching {
                        MediaStore.createDeleteRequest(resolver, listOf(targetUri))
                    }.getOrNull()
                    if (pending != null) {
                        return@withContext DownloadDeleteOutcome.NeedsConfirmation(pending.intentSender)
                    }
                }
            } catch (_: Exception) {
                // Fall through to direct file delete attempt
            }
        }

        // 2. Fallback direct File.delete if file still exists and is writable inside Download/XPlay
        if (localFile != null && localFile.exists() && YtDlpPaths.isInsideXPlayDownloadDir(localFile.absolutePath)) {
            if (runCatching { localFile.delete() }.getOrDefault(false)) {
                physicalRemoved = true
                scannedPath = localFile.absolutePath
            }
        }

        if (scannedPath != null) {
            MediaScannerConnection.scanFile(appContext, arrayOf(scannedPath), null, null)
        }

        // 3. Always remove DB record (even if file was already deleted externally)
        if (!recordId.isNullOrBlank()) {
            database.ytDlpDownloadDao().deleteById(recordId)
            removeLiveState(recordId)
            logBuffers.remove(recordId)
        }
        mediaRepository.refreshAllMedia()

        if (physicalRemoved || localFile == null || !localFile.exists()) {
            DownloadDeleteOutcome.Deleted
        } else {
            DownloadDeleteOutcome.Failed("Could not delete \"$displayName\".")
        }
    }

    suspend fun finalizeDeleteAfterGrant(recordId: String?, scannedPath: String? = null) = withContext(Dispatchers.IO) {
        if (!scannedPath.isNullOrBlank()) {
            MediaScannerConnection.scanFile(appContext, arrayOf(scannedPath), null, null)
        }
        if (!recordId.isNullOrBlank()) {
            database.ytDlpDownloadDao().deleteById(recordId)
            removeLiveState(recordId)
            logBuffers.remove(recordId)
        }
        mediaRepository.refreshAllMedia()
    }

    @Suppress("DEPRECATION")
    private fun findMediaStoreUriForXPlayFile(
        displayName: String,
        absPath: String?,
        isVideo: Boolean,
    ): Uri? {
        if (displayName.isBlank()) return null
        val resolver = appContext.contentResolver
        val collections = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Downloads.EXTERNAL_CONTENT_URI)
            }
            add(
                if (isVideo) {
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                } else {
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                },
            )
        }
        val relTarget = if (isVideo) YtDlpPaths.VIDEO_SUBFOLDER else YtDlpPaths.AUDIO_SUBFOLDER
        for (collection in collections) {
            val found = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    resolver.query(
                        collection,
                        arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.RELATIVE_PATH),
                        "${MediaStore.MediaColumns.DISPLAY_NAME} = ?",
                        arrayOf(displayName),
                        null,
                    )?.use { cursor ->
                        while (cursor.moveToNext()) {
                            val id = cursor.getLong(0)
                            val rel = cursor.getString(1).orEmpty()
                            if (YtDlpPaths.isExactXPlayRelativePath(rel, isVideo)) {
                                return@use ContentUris.withAppendedId(collection, id)
                            }
                        }
                        null
                    }
                } else if (!absPath.isNullOrBlank()) {
                    resolver.query(
                        collection,
                        arrayOf(MediaStore.MediaColumns._ID),
                        "${MediaStore.MediaColumns.DATA} = ?",
                        arrayOf(absPath),
                        null,
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            ContentUris.withAppendedId(collection, cursor.getLong(0))
                        } else {
                            null
                        }
                    }
                } else {
                    null
                }
            }.getOrNull()
            if (found != null) return found
        }
        return null
    }

    private fun appendLog(id: String, line: String) {
        val buf = logBuffers.getOrPut(id) { ArrayDeque() }
        synchronized(buf) {
            if (buf.size >= 30) buf.removeFirst()
            buf.addLast(line)
        }
    }

    private fun getRecentLogs(id: String): List<String> {
        val buf = logBuffers[id] ?: return emptyList()
        return synchronized(buf) { buf.toList() }
    }

    private fun setLiveState(id: String, state: YtDlpLiveTaskState) {
        _liveStates.update { current -> current + (id to state) }
    }

    private fun removeLiveState(id: String) {
        _liveStates.update { current -> if (id in current) current - id else current }
    }

    private fun appendExtraCommands(request: YoutubeDLRequest, extra: String) {
        if (extra.isBlank()) return
        tokenizeArgs(extra).forEach { token ->
            if (token != "--simulate" && token != "-s" &&
                token != "-q" && token != "--quiet" &&
                token != "--print"
            ) {
                request.addOption(token)
            }
        }
    }

    private fun tokenizeArgs(raw: String): List<String> {
        val result = mutableListOf<String>()
        val matcher = Regex("\"([^\"]*)\"|'([^']*)'|(\\S+)")
        matcher.findAll(raw.trim()).forEach { match ->
            val token = match.groupValues[1].ifEmpty {
                match.groupValues[2].ifEmpty { match.groupValues[3] }
            }
            if (token.isNotBlank()) result.add(token)
        }
        return result
    }

    private fun resolveMimeType(fileName: String, isVideo: Boolean): String {
        return when (fileName.substringAfterLast('.', "").lowercase(Locale.US)) {
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            "3gp" -> "video/3gpp"
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "opus" -> "audio/opus"
            "ogg" -> "audio/ogg"
            "flac" -> "audio/flac"
            "wav" -> "audio/wav"
            "aac" -> "audio/aac"
            else -> if (isVideo) "video/mp4" else "audio/mpeg"
        }
    }

    private fun serializeConfig(config: YtDlpDownloadConfig): String {
        return JSONObject().apply {
            put("mode", config.mode.name)
            put("url", config.url)
            put("title", config.title)
            put("author", config.author)
            put("container", config.container)
            put("saveDirPath", config.saveDirPath)
            put("thumbnailUrl", config.thumbnailUrl)
            put("videoFmtId", config.selectedVideoFormat?.formatId.orEmpty())
            put("audioFmtId", config.selectedAudioFormat?.formatId.orEmpty())
            put("audioTrackFmtId", config.audioTrackFormatId.orEmpty())
            put("embedThumbnail", config.embedThumbnail)
            put("embedChapters", config.embedChapters)
            put("embedMetadata", config.embedMetadata)
            put("embedSubtitles", config.embedSubtitles)
            put("includeAudioTrack", config.includeAudioTrack)
            put("recodeVideo", config.recodeVideo)
            put("liveFromStart", config.liveFromStart)
            put("sponsorBlockRemove", config.sponsorBlockRemove)
            put("splitChapters", config.splitChapters)
            put("cropThumbnail", config.cropThumbnail)
            put("filenameTemplate", config.filenameTemplate)
            put("extraCommands", config.extraCommands)
            put("cutRange", config.cutRange)
            put("customCommand", config.customCommand)
            put("rawFormatSelectorOverride", config.rawFormatSelectorOverride.orEmpty())
        }.toString()
    }

    private fun deserializeConfig(json: String, fallback: YtDlpDownloadEntity): YtDlpDownloadConfig {
        val modeDefault = if (fallback.mediaType == "AUDIO") YtDlpDownloadMode.AUDIO else YtDlpDownloadMode.VIDEO
        return runCatching {
            val o = JSONObject(json)
            val mode = runCatching { YtDlpDownloadMode.valueOf(o.optString("mode")) }.getOrDefault(modeDefault)
            val vId = o.optString("videoFmtId").ifBlank { fallback.formatId }
            val aId = o.optString("audioFmtId").ifBlank { fallback.formatId }
            YtDlpDownloadConfig(
                mode = mode,
                url = o.optString("url", fallback.url),
                title = o.optString("title", fallback.title),
                author = o.optString("author", fallback.author),
                container = o.optString("container", fallback.container),
                selectedVideoFormat = if (mode == YtDlpDownloadMode.VIDEO && vId.isNotBlank()) {
                    YtDlpFormat(vId, fallback.container.ifBlank { "mp4" }, 0, 0, 0, "", "", 0.0, 0.0, 0, 0, fallback.totalSizeBytes, "", "")
                } else null,
                selectedAudioFormat = if (mode == YtDlpDownloadMode.AUDIO && aId.isNotBlank()) {
                    YtDlpFormat(aId, fallback.container.ifBlank { "mp3" }, 0, 0, 0, "none", "mp3", 0.0, 0.0, 0, 2, fallback.totalSizeBytes, "", "")
                } else null,
                audioTrackFormatId = o.optString("audioTrackFmtId").takeIf { it.isNotBlank() },
                saveDirPath = o.optString("saveDirPath", fallback.outputDir),
                thumbnailUrl = o.optString("thumbnailUrl", fallback.thumbnailUrl),
                embedThumbnail = o.optBoolean("embedThumbnail", true),
                embedChapters = o.optBoolean("embedChapters", true),
                embedMetadata = o.optBoolean("embedMetadata", true),
                embedSubtitles = o.optBoolean("embedSubtitles", false),
                includeAudioTrack = o.optBoolean("includeAudioTrack", true),
                recodeVideo = o.optBoolean("recodeVideo", false),
                liveFromStart = o.optBoolean("liveFromStart", false),
                sponsorBlockRemove = o.optBoolean("sponsorBlockRemove", false),
                splitChapters = o.optBoolean("splitChapters", false),
                cropThumbnail = o.optBoolean("cropThumbnail", false),
                filenameTemplate = o.optString("filenameTemplate", ""),
                extraCommands = o.optString("extraCommands", ""),
                cutRange = o.optString("cutRange", ""),
                customCommand = o.optString("customCommand", ""),
                rawFormatSelectorOverride = o.optString("rawFormatSelectorOverride").takeIf { it.isNotBlank() },
            )
        }.getOrElse {
            YtDlpDownloadConfig(
                mode = modeDefault,
                url = fallback.url,
                title = fallback.title,
                author = fallback.author,
                container = fallback.container,
                selectedVideoFormat = null,
                selectedAudioFormat = null,
                audioTrackFormatId = null,
                saveDirPath = fallback.outputDir,
                thumbnailUrl = fallback.thumbnailUrl,
            )
        }
    }

    companion object {
        const val STATUS_QUEUED = "QUEUED"
        const val STATUS_DOWNLOADING = "DOWNLOADING"
        const val STATUS_MERGING = "MERGING"
        const val STATUS_COMPLETED = "COMPLETED"
        const val STATUS_FAILED = "FAILED"
        const val STATUS_CANCELLED = "CANCELLED"

        private val REGEX_PERCENT = Regex("""(\d+(?:\.\d+)?)%""")
        private val REGEX_SPEED = Regex("""at\s+([\d.]+\s*[KMGTP]?i?B/s)""", RegexOption.IGNORE_CASE)
        private val REGEX_BYTES = Regex("""of\s+~?\s*([\d.]+\s*[KMGTP]?i?B)""", RegexOption.IGNORE_CASE)
    }
}
