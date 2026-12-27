package com.xplay.media.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.ffmpeg.FfmpegLibrary
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.RenderersFactory

/**
 * Shared Media3 RenderersFactory honoring UserPrefs decoderMode:
 * - "FFMPEG" (default): EXTENSION_RENDERER_MODE_PREFER (rock-solid AC3/EAC3/DTS/FLAC parity)
 * - "HARDWARE": EXTENSION_RENDERER_MODE_OFF/ON (platform MediaCodec first, FFmpeg fallback)
 * - "AUTO": EXTENSION_RENDERER_MODE_ON (platform when reliable, FFmpeg extension fallback)
 */
object XPlayRenderersFactory {

    @OptIn(UnstableApi::class)
    fun create(
        context: Context,
        decoderMode: String = "FFMPEG",
    ): RenderersFactory {
        val mode = when (decoderMode.uppercase()) {
            "HARDWARE", "AUTO" -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
            else -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
        }
        return DefaultRenderersFactory(context.applicationContext)
            .setExtensionRendererMode(mode)
            .setEnableDecoderFallback(true)
    }

    @OptIn(UnstableApi::class)
    fun isFfmpegAudioAvailable(): Boolean = try {
        FfmpegLibrary.isAvailable()
    } catch (_: Throwable) {
        false
    }
}
