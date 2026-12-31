package com.xplay.media.ui.components

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import coil.ImageLoader
import coil.decode.DataSource
import coil.decode.ImageSource
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.request.Options
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.Buffer
import java.util.Locale

/**
 * Coil request key for loading per-file embedded album art via [MediaMetadataRetriever]
 * rather than MediaStore's shared `albumart/$albumId` URI (which repeats one cover across
 * unrelated songs sharing a generic folder album like Download or Music).
 */
data class EmbeddedAudioArtRequest(
    val contentUri: String,
)

private val GENERIC_ALBUM_NAMES = setOf(
    "",
    "<unknown>",
    "unknown",
    "unknown album",
    "download",
    "downloads",
    "music",
    "audio",
    "recordings",
    "notifications",
    "ringtones",
    "alarms",
    "whatsapp audio",
    "telegram audio",
    "telegram",
    "whatsapp",
    "xplay",
    "mp3",
    "songs",
    "sounds",
    "voice recorder",
    "media",
    "storage",
)

fun isGenericAlbumName(album: String?): Boolean {
    val normalized = album?.trim()?.lowercase(Locale.US).orEmpty()
    return normalized in GENERIC_ALBUM_NAMES
}

object EmbeddedAudioArtCache {
    // Cap embedded artwork byte cache at ~16 MB
    private val pictureCache = object : LruCache<String, ByteArray>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ByteArray): Int = value.size.coerceAtLeast(1)
    }

    // Track URIs that have no embedded picture so scrolling never re-opens MediaMetadataRetriever
    private val missingCache = LruCache<String, Boolean>(512)

    fun get(uri: String): ByteArray? = synchronized(pictureCache) { pictureCache.get(uri) }

    fun isKnownMissing(uri: String): Boolean = synchronized(missingCache) { missingCache.get(uri) == true }

    fun put(uri: String, bytes: ByteArray) {
        synchronized(pictureCache) { pictureCache.put(uri, bytes) }
        synchronized(missingCache) { missingCache.remove(uri) }
    }

    fun markMissing(uri: String) {
        synchronized(missingCache) { missingCache.put(uri, true) }
    }
}

class EmbeddedAudioArtFetcher(
    private val context: Context,
    private val data: EmbeddedAudioArtRequest,
) : Fetcher {

    override suspend fun fetch(): FetchResult? {
        val uriString = data.contentUri.trim()
        if (uriString.isEmpty()) return null

        EmbeddedAudioArtCache.get(uriString)?.let { cached ->
            return SourceResult(
                source = ImageSource(source = Buffer().write(cached), context = context),
                mimeType = null,
                dataSource = DataSource.MEMORY,
            )
        }
        if (EmbeddedAudioArtCache.isKnownMissing(uriString)) {
            return null
        }

        val bytes = withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, Uri.parse(uriString))
                retriever.embeddedPicture
            } catch (_: Throwable) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }

        if (bytes == null || bytes.isEmpty()) {
            EmbeddedAudioArtCache.markMissing(uriString)
            return null
        }

        EmbeddedAudioArtCache.put(uriString, bytes)
        return SourceResult(
            source = ImageSource(source = Buffer().write(bytes), context = context),
            mimeType = null,
            dataSource = DataSource.DISK,
        )
    }

    class Factory : Fetcher.Factory<EmbeddedAudioArtRequest> {
        override fun create(
            data: EmbeddedAudioArtRequest,
            options: Options,
            imageLoader: ImageLoader,
        ): Fetcher = EmbeddedAudioArtFetcher(options.context, data)
    }
}
