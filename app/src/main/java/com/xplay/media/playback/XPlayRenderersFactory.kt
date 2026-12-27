package com.xplay.media.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.ffmpeg.FfmpegLibrary
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector

/**
 * Shared Media3 RenderersFactory honoring UserPrefs decoderMode:
 * - "FFMPEG" / "AUTO": EXTENSION_RENDERER_MODE_PREFER (rock-solid AC3/EAC3/DTS/FLAC parity)
 * - "HARDWARE": platform MediaCodec hardware decoders first, FFmpeg fallback
 * - "SOFTWARE": software MediaCodec decoders (OMX.google/c2.android) + FFmpeg preferred
 */
object XPlayRenderersFactory {

    @OptIn(UnstableApi::class)
    fun create(
        context: Context,
        decoderMode: String = "FFMPEG",
    ): RenderersFactory {
        val normalized = decoderMode.uppercase()
        val mode = when (normalized) {
            "HARDWARE" -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
            "AUTO" -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
            else -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
        }
        val factory = DefaultRenderersFactory(context.applicationContext)
            .setExtensionRendererMode(mode)
            .setEnableDecoderFallback(true)

        if (normalized == "SOFTWARE") {
            factory.setMediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
                val all = MediaCodecSelector.DEFAULT.getDecoderInfos(
                    mimeType,
                    requiresSecureDecoder,
                    requiresTunnelingDecoder,
                )
                val sw = all.filter { info ->
                    val name = info.name.lowercase()
                    name.startsWith("omx.google.") ||
                        name.startsWith("c2.android.") ||
                        info.softwareOnly
                }
                if (sw.isNotEmpty()) sw + all.filterNot { it in sw } else all
            }
        }
        return factory
    }

    @OptIn(UnstableApi::class)
    fun isFfmpegAudioAvailable(): Boolean = try {
        FfmpegLibrary.isAvailable()
    } catch (_: Throwable) {
        false
    }
}
