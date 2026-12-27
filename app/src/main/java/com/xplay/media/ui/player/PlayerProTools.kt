package com.xplay.media.ui.player

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume

data class ScreenshotResult(
    val success: Boolean,
    val message: String,
    val outputUri: String? = null,
)

/**
 * Reliable external subtitle validation and timestamp-shift writer (.srt / .vtt / .ass / .ssa)
 * running off the main thread in cacheDir.
 */
object SubtitleSyncHelper {

    private val SUPPORTED_EXTENSIONS = setOf("srt", "vtt", "ass", "ssa", "ttml", "xml")
    private val SRT_ARROW_RE = Regex(
        """(\d{2}):(\d{2}):(\d{2})[,.](\d{3})\s*-->\s*(\d{2}):(\d{2}):(\d{2})[,.](\d{3})""",
    )
    private val VTT_SHORT_ARROW_RE = Regex(
        """(?<!\d:)(\d{2}):(\d{2})\.(\d{3})\s*-->\s*(?!\d+:\d+:)(\d{2}):(\d{2})\.(\d{3})""",
    )
    private val ASS_DIALOGUE_RE = Regex(
        """^(Dialogue:\s*[^,]*,\s*)(\d+):(\d{2}):(\d{2})\.(\d{2})(\s*,\s*)(\d+):(\d{2}):(\d{2})\.(\d{2})(.*)$""",
    )

    fun isSupportedSubtitleFile(displayName: String, mimeType: String?): Boolean {
        val ext = displayName.substringAfterLast('.', "").lowercase(Locale.US)
        if (ext in SUPPORTED_EXTENSIONS) return true
        val mime = mimeType?.lowercase(Locale.US).orEmpty()
        return mime.contains("subrip") ||
            mime.contains("vtt") ||
            mime.contains("ssa") ||
            mime.contains("ass") ||
            mime.contains("ttml")
    }

    suspend fun writeShiftedSubtitleConfig(
        context: Context,
        sourceUri: Uri,
        mimeType: String,
        label: String,
        offsetMs: Long,
        previousTempFile: File?,
    ): Pair<File, MediaItem.SubtitleConfiguration>? = withContext(Dispatchers.IO) {
        runCatching {
            val rawText = context.contentResolver.openInputStream(sourceUri)?.use { input ->
                input.bufferedReader(Charsets.UTF_8).readText()
            } ?: return@withContext null

            val ext = when (mimeType) {
                MimeTypes.TEXT_VTT -> "vtt"
                MimeTypes.TEXT_SSA -> "ass"
                MimeTypes.APPLICATION_TTML -> "ttml"
                else -> "srt"
            }

            val shifted = if (offsetMs == 0L) {
                rawText
            } else {
                when (ext) {
                    "srt" -> shiftSrtOrVtt(rawText, offsetMs, useComma = true)
                    "vtt" -> shiftSrtOrVtt(rawText, offsetMs, useComma = false)
                    "ass" -> shiftAss(rawText, offsetMs)
                    else -> rawText
                }
            }

            val outFile = File(context.cacheDir, "xplay_sub_sync_${System.currentTimeMillis()}.$ext")
            outFile.writeText(shifted, Charsets.UTF_8)
            cleanupTempSubtitle(previousTempFile)

            val config = MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(outFile))
                .setMimeType(mimeType)
                .setLanguage("und")
                .setLabel(label)
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            outFile to config
        }.getOrNull()
    }

    fun cleanupTempSubtitle(file: File?) {
        if (file == null) return
        runCatching {
            if (file.exists()) file.delete()
        }
    }

    private fun shiftSrtOrVtt(content: String, offsetMs: Long, useComma: Boolean): String {
        val sep = if (useComma) "," else "."
        val pass1 = SRT_ARROW_RE.replace(content) { m ->
            val start = hmsMsToLong(m.groupValues[1], m.groupValues[2], m.groupValues[3], m.groupValues[4]) + offsetMs
            val end = hmsMsToLong(m.groupValues[5], m.groupValues[6], m.groupValues[7], m.groupValues[8]) + offsetMs
            "${formatHmsMs(start.coerceAtLeast(0L), sep)} --> ${formatHmsMs(end.coerceAtLeast(0L), sep)}"
        }
        return if (useComma) {
            pass1
        } else {
            VTT_SHORT_ARROW_RE.replace(pass1) { m ->
                val start = msOnlyToLong(m.groupValues[1], m.groupValues[2], m.groupValues[3]) + offsetMs
                val end = msOnlyToLong(m.groupValues[4], m.groupValues[5], m.groupValues[6]) + offsetMs
                "${formatHmsMs(start.coerceAtLeast(0L), ".")} --> ${formatHmsMs(end.coerceAtLeast(0L), ".")}"
            }
        }
    }

    private fun shiftAss(content: String, offsetMs: Long): String {
        return content.lineSequence().joinToString("\n") { line ->
            val match = ASS_DIALOGUE_RE.matchEntire(line)
            if (match == null) {
                line
            } else {
                val start = assToLong(match.groupValues[2], match.groupValues[3], match.groupValues[4], match.groupValues[5]) + offsetMs
                val end = assToLong(match.groupValues[7], match.groupValues[8], match.groupValues[9], match.groupValues[10]) + offsetMs
                buildString {
                    append(match.groupValues[1])
                    append(formatAss(start.coerceAtLeast(0L)))
                    append(match.groupValues[6])
                    append(formatAss(end.coerceAtLeast(0L)))
                    append(match.groupValues[11])
                }
            }
        }
    }

    private fun hmsMsToLong(h: String, m: String, s: String, ms: String): Long =
        h.toLong() * 3_600_000L + m.toLong() * 60_000L + s.toLong() * 1_000L + ms.toLong()

    private fun msOnlyToLong(m: String, s: String, ms: String): Long =
        m.toLong() * 60_000L + s.toLong() * 1_000L + ms.toLong()

    private fun assToLong(h: String, m: String, s: String, cs: String): Long =
        h.toLong() * 3_600_000L + m.toLong() * 60_000L + s.toLong() * 1_000L + cs.toLong() * 10L

    private fun formatHmsMs(totalMs: Long, sep: String): String {
        val hours = totalMs / 3_600_000L
        val mins = (totalMs % 3_600_000L) / 60_000L
        val secs = (totalMs % 60_000L) / 1_000L
        val ms = totalMs % 1_000L
        return String.format(Locale.US, "%02d:%02d:%02d%s%03d", hours, mins, secs, sep, ms)
    }

    private fun formatAss(totalMs: Long): String {
        val hours = totalMs / 3_600_000L
        val mins = (totalMs % 3_600_000L) / 60_000L
        val secs = (totalMs % 60_000L) / 1_000L
        val cs = (totalMs % 1_000L) / 10L
        return String.format(Locale.US, "%d:%02d:%02d.%02d", hours, mins, secs, cs)
    }
}

/**
 * Clean 1-tap raw video frame capture (ZERO HUD, buttons, or overlays).
 * Uses TextureView.bitmap, PixelCopy (API 26+ SurfaceView), or MediaMetadataRetriever fallback,
 * saving PNG into Pictures/XPlay/XPlay_<timestamp>.png.
 */
object PlayerScreenshotHelper {

    @androidx.annotation.OptIn(UnstableApi::class)
    suspend fun captureAndSaveCleanFrame(
        context: Context,
        playerView: PlayerView?,
        videoUri: String,
        positionMs: Long,
    ): ScreenshotResult {
        val rawBitmap = captureFromSurfaceView(playerView)
            ?: captureWithRetriever(context, videoUri, positionMs)

        if (rawBitmap == null) {
            return ScreenshotResult(
                success = false,
                message = "Could not capture video frame",
            )
        }

        return withContext(Dispatchers.IO) {
            try {
                val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val fileName = "XPlay_$ts.png"
                val uri = savePngToPictures(context, rawBitmap, fileName)
                if (!rawBitmap.isRecycled) rawBitmap.recycle()
                if (uri != null) {
                    ScreenshotResult(
                        success = true,
                        message = "Screenshot saved to Pictures/XPlay",
                        outputUri = uri.toString(),
                    )
                } else {
                    ScreenshotResult(
                        success = false,
                        message = "Failed to save screenshot",
                    )
                }
            } catch (t: Throwable) {
                if (!rawBitmap.isRecycled) rawBitmap.recycle()
                ScreenshotResult(
                    success = false,
                    message = t.localizedMessage ?: "Failed to save screenshot",
                )
            }
        }
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private suspend fun captureFromSurfaceView(playerView: PlayerView?): Bitmap? {
        val surface = playerView?.videoSurfaceView ?: return null
        return when (surface) {
            is TextureView -> withContext(Dispatchers.Main) {
                if (surface.isAvailable && surface.width > 0 && surface.height > 0) {
                    runCatching { surface.bitmap }.getOrNull()
                } else {
                    null
                }
            }
            is SurfaceView -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && surface.width > 0 && surface.height > 0) {
                    suspendCancellableCoroutine { cont ->
                        val bitmap = Bitmap.createBitmap(
                            surface.width,
                            surface.height,
                            Bitmap.Config.ARGB_8888,
                        )
                        try {
                            PixelCopy.request(
                                surface,
                                bitmap,
                                { copyResult ->
                                    if (cont.isActive) {
                                        if (copyResult == PixelCopy.SUCCESS) {
                                            cont.resume(bitmap)
                                        } else {
                                            bitmap.recycle()
                                            cont.resume(null)
                                        }
                                    } else {
                                        bitmap.recycle()
                                    }
                                },
                                Handler(Looper.getMainLooper()),
                            )
                        } catch (_: Throwable) {
                            bitmap.recycle()
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                } else {
                    null
                }
            }
            else -> null
        }
    }

    private suspend fun captureWithRetriever(
        context: Context,
        videoUri: String,
        positionMs: Long,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, Uri.parse(videoUri))
            retriever.getFrameAtTime(
                positionMs.coerceAtLeast(0L) * 1_000L,
                MediaMetadataRetriever.OPTION_CLOSEST,
            )
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun savePngToPictures(
        context: Context,
        bitmap: Bitmap,
        fileName: String,
    ): Uri? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/XPlay")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            val ok = resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            } ?: false
            if (!ok) {
                resolver.delete(uri, null, null)
                return null
            }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        } else {
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "XPlay",
            ).apply { mkdirs() }
            val dest = File(dir, fileName)
            val ok = dest.outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            if (!ok) return null
            MediaScannerConnection.scanFile(
                context,
                arrayOf(dest.absolutePath),
                arrayOf("image/png"),
                null,
            )
            Uri.fromFile(dest)
        }
    }
}
