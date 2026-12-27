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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer

data class TrimResult(
    val success: Boolean,
    val outputName: String,
    val outputUri: String? = null,
    val message: String,
)

/**
 * Real local video trimmer using Android MediaExtractor + MediaMuxer.
 * Copies video and audio tracks cleanly between keyframe-aligned [startMs, endMs]
 * into Movies/XPlay/ and registers with MediaStore so the clip immediately shows in Videos.
 */
object VideoTrimmer {

    suspend fun trimVideo(
        context: Context,
        video: VideoItem,
        startMs: Long,
        endMs: Long,
        onProgress: (Float) -> Unit = {},
    ): TrimResult = withContext(Dispatchers.IO) {
        val safeStartMs = startMs.coerceAtLeast(0L)
        val safeEndMs = endMs.coerceAtLeast(safeStartMs + 500L)
        val safeBase = video.title
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .trim()
            .ifBlank { "XPlay_Clip_${video.mediaStoreId}" }
        val outputName = "${safeBase}_trim_${safeStartMs / 1000}_${safeEndMs / 1000}.mp4"
        val tempFile = File(context.cacheDir, "trim_${System.currentTimeMillis()}.mp4")

        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null

        try {
            extractor.setDataSource(context, Uri.parse(video.contentUri), null)
            val trackIndexMap = HashMap<Int, Int>()
            var maxBufferSize = 1024 * 1024 // 1 MB fallback
            var videoSourceTrack = -1

            muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                    if (mime.startsWith("video/") && videoSourceTrack < 0) {
                        videoSourceTrack = i
                        if (format.containsKey(MediaFormat.KEY_ROTATION)) {
                            val rotation = runCatching { format.getInteger(MediaFormat.KEY_ROTATION) }.getOrDefault(0)
                            muxer.setOrientationHint(rotation)
                        }
                    }
                    if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                        val size = runCatching { format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) }.getOrDefault(0)
                        if (size > maxBufferSize) maxBufferSize = size
                    }
                    extractor.selectTrack(i)
                    val dstTrack = runCatching { muxer.addTrack(format) }.getOrDefault(-1)
                    if (dstTrack >= 0) {
                        trackIndexMap[i] = dstTrack
                    }
                }
            }

            if (trackIndexMap.isEmpty()) {
                return@withContext TrimResult(
                    success = false,
                    outputName = outputName,
                    message = "This video format cannot be stream-copied directly.",
                )
            }

            val startUs = safeStartMs * 1_000L
            val endUs = safeEndMs * 1_000L
            val spanUs = (endUs - startUs).coerceAtLeast(1L)

            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            muxer.start()

            val buffer = ByteBuffer.allocate(maxBufferSize.coerceAtLeast(512 * 1024))
            val bufferInfo = MediaCodec.BufferInfo()
            var baseOffsetUs: Long? = null

            while (true) {
                buffer.clear()
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break

                val sampleTimeUs = extractor.sampleTime
                if (sampleTimeUs > endUs) break

                val srcTrack = extractor.sampleTrackIndex
                val dstTrack = trackIndexMap[srcTrack]
                if (dstTrack != null) {
                    val base = baseOffsetUs ?: sampleTimeUs.also { baseOffsetUs = it }
                    val adjustedUs = (sampleTimeUs - base).coerceAtLeast(0L)
                    bufferInfo.offset = 0
                    bufferInfo.size = sampleSize
                    bufferInfo.presentationTimeUs = adjustedUs
                    val sampleFlags = extractor.sampleFlags
                    bufferInfo.flags = if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                        MediaCodec.BUFFER_FLAG_KEY_FRAME
                    } else {
                        0
                    }
                    muxer.writeSampleData(dstTrack, buffer, bufferInfo)
                    onProgress(((sampleTimeUs - startUs).toFloat() / spanUs.toFloat()).coerceIn(0.05f, 0.92f))
                }

                if (!extractor.advance()) break
            }

            muxer.stop()
            muxer.release()
            muxer = null

            val savedUri = publishTrimmedVideo(context, tempFile, outputName)
            onProgress(1f)
            TrimResult(
                success = true,
                outputName = outputName,
                outputUri = savedUri?.toString(),
                message = "Saved trimmed clip to Movies/XPlay/$outputName",
            )
        } catch (t: Throwable) {
            TrimResult(
                success = false,
                outputName = outputName,
                message = t.localizedMessage ?: "Trim failed (unsupported codec/container).",
            )
        } finally {
            runCatching { extractor.release() }
            runCatching { muxer?.release() }
            runCatching { if (tempFile.exists()) tempFile.delete() }
        }
    }

    private fun publishTrimmedVideo(
        context: Context,
        sourceFile: File,
        outputName: String,
    ): Uri? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, outputName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/XPlay")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            resolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        } else {
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                "XPlay",
            ).apply { mkdirs() }
            val dest = File(dir, outputName)
            sourceFile.copyTo(dest, overwrite = true)
            MediaScannerConnection.scanFile(
                context,
                arrayOf(dest.absolutePath),
                arrayOf("video/mp4"),
                null,
            )
            Uri.fromFile(dest)
        }
    }
}
