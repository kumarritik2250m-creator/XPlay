package com.xplay.media.playback

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.xplay.media.data.model.VideoItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.nio.ByteBuffer

enum class ExtractionStatus {
    QUEUED,
    EXTRACTING,
    COMPLETED,
    FAILED,
}

data class ExtractionTask(
    val id: String,
    val videoTitle: String,
    val outputName: String,
    val progress: Float,
    val status: ExtractionStatus,
    val error: String? = null,
    val outputUri: String? = null,
)

/**
 * Real background Video-to-Audio extractor using Android MediaExtractor + MediaMuxer.
 * Copies the embedded audio track cleanly into a .m4a file inside Music/XPlay/
 * and triggers MediaStore registration so it immediately appears in the Music tab
 * with the "Extracted" badge.
 */
class AudioExtractor(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _tasks = MutableStateFlow<List<ExtractionTask>>(emptyList())
    val tasks: StateFlow<List<ExtractionTask>> = _tasks.asStateFlow()

    @Volatile
    private var activeSemaphore = Semaphore(3)

    fun setMaxConcurrentTasks(maxTasks: Int) {
        activeSemaphore = Semaphore(maxTasks.coerceIn(1, 5))
    }

    fun extractAudio(
        video: VideoItem,
        onComplete: ((outputName: String, success: Boolean, message: String) -> Unit)? = null,
    ) {
        val safeBase = video.title
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .trim()
            .ifBlank { "XPlay_Audio_${video.mediaStoreId}" }
        val outputFileName = "${safeBase}_audio.m4a"
        val taskId = "${video.mediaStoreId}_${System.currentTimeMillis()}"

        _tasks.update {
            listOf(
                ExtractionTask(
                    id = taskId,
                    videoTitle = video.title,
                    outputName = outputFileName,
                    progress = 0f,
                    status = ExtractionStatus.QUEUED,
                ),
            ) + it
        }

        scope.launch {
            activeSemaphore.withPermit {
                updateTask(taskId) { it.copy(status = ExtractionStatus.EXTRACTING, progress = 0.02f) }
                val result = runExtraction(
                    taskId = taskId,
                    sourceUri = Uri.parse(video.contentUri),
                    outputFileName = outputFileName,
                    durationMs = video.durationMs,
                )
                result.onSuccess { uri ->
                    updateTask(taskId) {
                        it.copy(
                            status = ExtractionStatus.COMPLETED,
                            progress = 1f,
                            outputUri = uri.toString(),
                        )
                    }
                    onComplete?.invoke(outputFileName, true, "Saved $outputFileName to Music/XPlay")
                }.onFailure { err ->
                    val msg = err.localizedMessage ?: "Unsupported audio codec for direct muxing."
                    updateTask(taskId) {
                        it.copy(
                            status = ExtractionStatus.FAILED,
                            error = msg,
                        )
                    }
                    onComplete?.invoke(outputFileName, false, msg)
                }
            }
        }
    }

    private fun updateTask(id: String, transform: (ExtractionTask) -> ExtractionTask) {
        _tasks.update { list -> list.map { if (it.id == id) transform(it) else it } }
    }

    private fun runExtraction(
        taskId: String,
        sourceUri: Uri,
        outputFileName: String,
        durationMs: Long,
    ): Result<Uri> = runCatching {
        val extractor = MediaExtractor()
        val tempFile = File(appContext.cacheDir, "extract_${System.currentTimeMillis()}.m4a")
        var muxer: MediaMuxer? = null

        try {
            extractor.setDataSource(appContext, sourceUri, null)

            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) {
                error("No audio track found in this video.")
            }

            extractor.selectTrack(audioTrackIndex)
            muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val muxTrackIndex = muxer.addTrack(audioFormat)
            muxer.start()

            val bufferSize = if (audioFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                audioFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(256 * 1024)
            } else {
                256 * 1024
            }
            val buffer = ByteBuffer.allocate(bufferSize)
            val bufferInfo = MediaCodec.BufferInfo()
            val totalDurationUs = (durationMs * 1_000L).coerceAtLeast(1L)
            var lastReported = 0f

            while (true) {
                buffer.clear()
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break

                bufferInfo.offset = 0
                bufferInfo.size = sampleSize
                bufferInfo.presentationTimeUs = extractor.sampleTime.coerceAtLeast(0L)
                bufferInfo.flags = extractor.sampleFlags

                muxer.writeSampleData(muxTrackIndex, buffer, bufferInfo)
                extractor.advance()

                val prog = (bufferInfo.presentationTimeUs.toFloat() / totalDurationUs.toFloat()).coerceIn(0f, 0.99f)
                if (prog - lastReported >= 0.04f) {
                    lastReported = prog
                    updateTask(taskId) { it.copy(progress = prog) }
                }
            }

            muxer.stop()
            muxer.release()
            muxer = null

            publishToMusicXPlay(tempFile, outputFileName)
        } finally {
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
            runCatching { tempFile.delete() }
        }
    }

    private fun publishToMusicXPlay(tempFile: File, outputFileName: String): Uri {
        val resolver = appContext.contentResolver
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, outputFileName)
                put(MediaStore.Audio.Media.TITLE, outputFileName.substringBeforeLast('.'))
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
                put(MediaStore.Audio.Media.IS_MUSIC, 1)
                put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/XPlay")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not save audio to Music/XPlay.")
            resolver.openOutputStream(uri)?.use { out ->
                tempFile.inputStream().use { inp -> inp.copyTo(out) }
            } ?: error("Could not open output stream.")
            resolver.update(
                uri,
                ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) },
                null,
                null,
            )
            uri
        } else {
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                "XPlay",
            ).apply { mkdirs() }
            val dest = File(dir, outputFileName)
            tempFile.copyTo(dest, overwrite = true)
            MediaScannerConnection.scanFile(
                appContext,
                arrayOf(dest.absolutePath),
                arrayOf("audio/mp4"),
                null,
            )
            Uri.fromFile(dest)
        }
    }
}
