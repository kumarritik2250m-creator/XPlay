package com.xplay.media.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.ffmpeg.FfmpegLibrary
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector

/**
 * Shared Media3 RenderersFactory powered by org.jellyfin.media3:media3-ffmpeg-decoder (1.5.0+1)
 * for AC-3, E-AC-3, DTS (dca), TrueHD (mlp), FLAC, ALAC, and AAC software audio decoding:
 * - "SOFTWARE" / "FFMPEG": EXTENSION_RENDERER_MODE_PREFER (FFmpeg prioritized + software MediaCodec fallback)
 * - "HARDWARE" / "AUTO": EXTENSION_RENDERER_MODE_ON (hardware H.264/HEVC video, FFmpeg decodes unsupported audio)
 */
object XPlayRenderersFactory {

    @OptIn(UnstableApi::class)
    fun create(
        context: Context,
        decoderMode: String = "FFMPEG",
    ): RenderersFactory {
        val normalized = decoderMode.uppercase()
        val mode = when (normalized) {
            "HARDWARE", "AUTO" -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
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

    /**
     * Returns true when a media item contains at least one audio track, yet no renderer
     * (platform MediaCodec or Jellyfin FFmpeg extension) can decode any audio track.
     */
    fun hasOnlyUnsupportedAudioTracks(tracks: Tracks): Boolean {
        val audioGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO && it.length > 0 }
        if (audioGroups.isEmpty()) return false
        return audioGroups.none { group ->
            (0 until group.length).any { idx -> group.isTrackSupported(idx) }
        }
    }
}
