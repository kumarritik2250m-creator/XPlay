package com.xplay.media.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.ffmpeg.FfmpegLibrary
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.RenderersFactory

/**
 * Shared Media3 RenderersFactory configured with EXTENSION_RENDERER_MODE_PREFER
 * so the bundled Jellyfin FFmpeg audio decoder handles AC3, EAC3, DTS, FLAC,
 * TrueHD, Vorbis, Opus, and MP3/AAC streams reliably in MKV/MP4/AVI containers,
 * with automatic fallback to platform decoders when needed.
 */
object XPlayRenderersFactory {

    @OptIn(UnstableApi::class)
    fun create(context: Context): RenderersFactory =
        DefaultRenderersFactory(context.applicationContext)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
            .setEnableDecoderFallback(true)

    @OptIn(UnstableApi::class)
    fun isFfmpegAudioAvailable(): Boolean = try {
        FfmpegLibrary.isAvailable()
    } catch (_: Throwable) {
        false
    }
}
