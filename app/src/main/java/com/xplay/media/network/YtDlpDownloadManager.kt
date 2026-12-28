package com.xplay.media.network

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import com.xplay.media.data.db.XPlayDatabase
import com.xplay.media.data.db.YtDlpDownloadEntity
import com.xplay.media.data.repository.MediaRepository
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

object YtDlpPaths {
    const val VIDEO_SUBFOLDER = "Download/XPlay/Video"
    const val AUDIO_SUBFOLDER = "Download/XPlay/Audio"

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

    fun resolveDisplayPath(file: File): String {
        val abs = file.absolutePath
        val marker = "/Download/"
        val idx = abs.indexOf(marker)
        return if (idx >= 0) abs.substring(idx + 1) else abs
    }
}

/**
 * Executes yt-dlp downloads in the background, persists queue/history in Room DB,
 * manages cancellation via process IDs, and immediately indexes finished files
 * into Android MediaStore + XPlay's Videos/Music tabs.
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

    val downloads: Flow<List<YtDlpDownloadEntity>> = database.ytDlpDownloadDao().observeAll()

    fun enqueueDownload(config: YtDlpDownloadConfig): String {
        val id = "dl_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val isAudio = config.mode == YtDlpDownloadMode.AUDIO
        val mediaType = if (isAudio) "AUDIO" else "VIDEO"
        val resolvedDir = resolveTargetDirectory(config)
        val qualityLabel = when (config.mode) {
            YtDlpDownloadMode.AUDIO -> {
                val fmt = config.selectedAudioFormat
                val container = config.container.ifBlank { fmt?.ext ?: "mp3" }.uppercase()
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
            title = config.title.trim().ifBlank { "Untitled download" },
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

        activeIds.add(id)
        scope.launch {
            database.ytDlpDownloadDao().upsert(entity)
            YtDlpDownloadService.updateNotification(
                context = appContext,
                downloadId = id,
                title = entity.title,
                statusText = "Queued…",
                progress = -1,
            )
            runDownloadJob(id, entity, config, resolvedDir)
        }
        return id
    }

    fun cancelDownload(downloadId: String) {
        cancelledIds.add(downloadId)
        activeIds.remove(downloadId)
        runCatching { YoutubeDL.getInstance().destroyProcessById(downloadId) }
        scope.launch {
            database.ytDlpDownloadDao().updateFinished(
                id = downloadId,
                status = STATUS_CANCELLED,
                progress = 0f,
                filePath = null,
                sizeBytes = 0L,
                errorMessage = "Cancelled by user",
                completedAtMs = System.currentTimeMillis(),
            )
            if (activeIds.isEmpty()) {
                YtDlpDownloadService.stopService(appContext)
            }
        }
    }

    fun retryDownload(entity: YtDlpDownloadEntity) {
        val restored = deserializeConfig(entity.configJson, entity)
        cancelledIds.remove(entity.id)
        activeIds.add(entity.id)
        scope.launch {
            database.ytDlpDownloadDao().upsert(
                entity.copy(
                    status = STATUS_QUEUED,
                    progressPercent = 0f,
                    etaSeconds = -1L,
                    errorMessage = null,
                ),
            )
            val targetDir = File(entity.outputDir)
            runDownloadJob(entity.id, entity, restored, targetDir)
        }
    }

    fun removeRecord(downloadId: String) {
        if (downloadId in activeIds) {
            cancelDownload(downloadId)
        }
        scope.launch {
            database.ytDlpDownloadDao().deleteById(downloadId)
        }
    }

    private suspend fun runDownloadJob(
        id: String,
        entity: YtDlpDownloadEntity,
        config: YtDlpDownloadConfig,
        outputDir: File,
    ) {
        semaphore.withPermit {
            if (id in cancelledIds) {
                cancelledIds.remove(id)
                activeIds.remove(id)
                if (activeIds.isEmpty()) YtDlpDownloadService.stopService(appContext)
                return@withPermit
            }

            try {
                ytDlpManager.ensureInitialized().getOrThrow()
                val safeDir = YtDlpPaths.ensureWritableNoHidden(outputDir)
                val beforeFiles = safeDir.listFiles()?.mapTo(mutableSetOf()) { it.absolutePath }.orEmpty()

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
                    statusText = "Preparing download…",
                    progress = 0,
                )

                val request = buildRequest(config, safeDir)
                val response = YoutubeDL.getInstance().execute(request, id) { progress, etaInSeconds, line ->
                    if (id in cancelledIds) return@execute
                    val now = System.currentTimeMillis()
                    val last = lastProgressWriteMs[id] ?: 0L
                    val isMerging = line.contains("[Merger]", ignoreCase = true) ||
                        line.contains("[ExtractAudio]", ignoreCase = true) ||
                        line.contains("[VideoConvertor]", ignoreCase = true) ||
                        line.contains("[EmbedThumbnail]", ignoreCase = true)
                    val safeProg = progress.coerceIn(0f, 100f)
                    if (isMerging || now - last >= 350L || safeProg >= 100f) {
                        lastProgressWriteMs[id] = now
                        val st = if (isMerging) STATUS_MERGING else STATUS_DOWNLOADING
                        val notifText = when {
                            isMerging -> "Processing with FFmpeg…"
                            etaInSeconds > 0L -> "${safeProg.toInt()}% · ${etaInSeconds}s left"
                            else -> "${safeProg.toInt()}%"
                        }
                        YtDlpDownloadService.updateNotification(
                            context = appContext,
                            downloadId = id,
                            title = entity.title,
                            statusText = notifText,
                            progress = safeProg.toInt(),
                        )
                        scope.launch {
                            database.ytDlpDownloadDao().updateProgress(
                                id = id,
                                status = st,
                                progress = safeProg,
                                etaSeconds = etaInSeconds,
                            )
                        }
                    }
                }

                if (id in cancelledIds) {
                    cancelledIds.remove(id)
                    return@withPermit
                }

                val savedFilePath = resolveSavedFilePath(response.out, safeDir, beforeFiles)
                val finalSize = savedFilePath?.let { File(it).takeIf { f -> f.exists() }?.length() }
                    ?: entity.totalSizeBytes

                if (savedFilePath != null) {
                    // Index immediately so Android Gallery / Music & XPlay tabs show the file right away.
                    MediaScannerConnection.scanFile(
                        appContext,
                        arrayOf(savedFilePath),
                        null,
                        null,
                    )
                } else {
                    val scannedPaths = safeDir.listFiles()
                        ?.filter { it.isFile && !it.name.startsWith('.') }
                        ?.map { it.absolutePath }
                        ?.toTypedArray()
                    if (!scannedPaths.isNullOrEmpty()) {
                        MediaScannerConnection.scanFile(appContext, scannedPaths, null, null)
                    }
                }
                mediaRepository.refreshAllMedia()

                database.ytDlpDownloadDao().updateFinished(
                    id = id,
                    status = STATUS_COMPLETED,
                    progress = 100f,
                    filePath = savedFilePath,
                    sizeBytes = finalSize,
                    errorMessage = null,
                    completedAtMs = System.currentTimeMillis(),
                )
            } catch (t: Throwable) {
                if (id in cancelledIds) {
                    cancelledIds.remove(id)
                } else {
                    val errText = t.localizedMessage?.take(240) ?: "Download failed."
                    database.ytDlpDownloadDao().updateFinished(
                        id = id,
                        status = STATUS_FAILED,
                        progress = 0f,
                        filePath = null,
                        sizeBytes = entity.totalSizeBytes,
                        errorMessage = errText,
                        completedAtMs = System.currentTimeMillis(),
                    )
                }
            } finally {
                activeIds.remove(id)
                lastProgressWriteMs.remove(id)
                if (activeIds.isEmpty()) {
                    YtDlpDownloadService.stopService(appContext)
                }
            }
        }
    }

    private fun buildRequest(config: YtDlpDownloadConfig, outputDir: File): YoutubeDLRequest {
        val request = YoutubeDLRequest(config.url.trim())
        request.addOption("--no-mtime")
        request.addOption("--no-warnings")
        request.addOption("--print", "after_move:filepath")

        val sanitizedBase = config.title
            .replace(Regex("[\\\\/:*?\"<>|\\r\\n]"), "_")
            .trim()
            .take(80)
        val template = config.filenameTemplate.trim().ifBlank {
            if (sanitizedBase.isNotBlank()) "$sanitizedBase.%(ext)s" else "%(title)s.%(ext)s"
        }
        request.addOption("-o", "${outputDir.absolutePath}/$template")

        when (config.mode) {
            YtDlpDownloadMode.COMMAND -> {
                tokenizeArgs(config.customCommand).forEach { token ->
                    // Skip duplicating the URL if user left it inside the command text
                    if (token != config.url.trim()) {
                        request.addOption(token)
                    }
                }
            }

            YtDlpDownloadMode.AUDIO -> {
                val fmtId = config.selectedAudioFormat?.formatId
                if (!fmtId.isNullOrBlank()) {
                    request.addOption("-f", "$fmtId/bestaudio/best")
                } else {
                    request.addOption("-f", "bestaudio/best")
                }
                request.addOption("-x")
                val targetContainer = config.container.lowercase().ifBlank { "mp3" }
                if (targetContainer != "default") {
                    request.addOption("--audio-format", targetContainer)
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
                val aFmtId = config.audioTrackFormatId
                val formatSelector = when {
                    vFmt != null && vFmt.hasBoth -> "${vFmt.formatId}/best"
                    vFmt != null && config.includeAudioTrack && !aFmtId.isNullOrBlank() ->
                        "${vFmt.formatId}+$aFmtId/${vFmt.formatId}+bestaudio/best"
                    vFmt != null && config.includeAudioTrack ->
                        "${vFmt.formatId}+bestaudio/best"
                    vFmt != null -> vFmt.formatId
                    else -> "bestvideo+bestaudio/best"
                }
                request.addOption("-f", formatSelector)

                val container = config.container.lowercase().ifBlank { "default" }
                if (container != "default") {
                    request.addOption("--merge-output-format", container)
                }
                if (config.recodeVideo) {
                    val recodeExt = if (container != "default") container else "mp4"
                    request.addOption("--recode-video", recodeExt)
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

    private fun appendExtraCommands(request: YoutubeDLRequest, extra: String) {
        if (extra.isBlank()) return
        tokenizeArgs(extra).forEach { token ->
            request.addOption(token)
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

    private fun resolveTargetDirectory(config: YtDlpDownloadConfig): File {
        val raw = config.saveDirPath.trim()
        if (raw.isNotBlank()) {
            val file = if (raw.startsWith("/")) {
                File(raw)
            } else {
                File(Environment.getExternalStorageDirectory(), raw.trimStart('/'))
            }
            return YtDlpPaths.ensureWritableNoHidden(file)
        }
        val fallback = if (config.mode == YtDlpDownloadMode.AUDIO) {
            YtDlpPaths.defaultAudioDir()
        } else {
            YtDlpPaths.defaultVideoDir()
        }
        return YtDlpPaths.ensureWritableNoHidden(fallback)
    }

    private fun resolveSavedFilePath(
        stdout: String,
        dir: File,
        beforeFiles: Set<String>,
    ): String? {
        val printed = stdout
            .lineSequence()
            .map { it.trim() }
            .filter { it.startsWith("/") }
            .lastOrNull { File(it).exists() }
        if (printed != null) return printed

        val newFiles = dir.listFiles()
            ?.filter { it.isFile && !it.name.startsWith('.') && it.absolutePath !in beforeFiles }
            ?.sortedByDescending { it.lastModified() }
        return newFiles?.firstOrNull()?.absolutePath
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
    }
}
