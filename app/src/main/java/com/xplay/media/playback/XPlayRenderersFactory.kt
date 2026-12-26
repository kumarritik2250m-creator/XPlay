package com.xplay.media.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.ffmpeg.FfmpegLibrary
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.RenderersFactory

/**
 * Shared Media3 RenderersFactory configured with FFmpeg audio decoding:
 * - preferHardware = false (default): EXTENSION_RENDERER_MODE_PREFER ensures
 *   FFmpeg decodes AC3/EAC3/DTS/TrueHD/FLAC reliably with zero silent-audio bugs.
 * - preferHardware = true: EXTENSION_RENDERER_MODE_ON uses hardware MediaCodec first
 *   and falls back to FFmpeg when unsupported or failing.
 */
object XPlayRenderersFactory {

    @OptIn(UnstableApi::class)
    fun create(
        context: Context,
        preferHardware: Boolean = false,
    ): RenderersFactory {
        val mode = if (preferHardware) {
            DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
        } else {
            DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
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
