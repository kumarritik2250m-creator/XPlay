package com.xplay.media.data.mediastore

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.xplay.media.data.model.AudioItem
import com.xplay.media.data.model.VideoFolderSummary
import com.xplay.media.data.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext

/**
 * Real device MediaStore scanner for local videos and audio.
 * Zero mock, dummy, or hardcoded media entries.
 */
class MediaStoreScanner(context: Context) {

    private val resolver: ContentResolver = context.applicationContext.contentResolver

    suspend fun scanVideos(): List<VideoItem> = withContext(Dispatchers.IO) {
        val results = mutableListOf<VideoItem>()
        val hasRelativePath = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

        val projection = buildList {
            add(MediaStore.Video.Media._ID)
            add(MediaStore.Video.Media.DISPLAY_NAME)
            add(MediaStore.Video.Media.TITLE)
            add(MediaStore.Video.Media.BUCKET_ID)
            add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            if (hasRelativePath) {
                add(MediaStore.Video.Media.RELATIVE_PATH)
            }
            add(MediaStore.Video.Media.SIZE)
            add(MediaStore.Video.Media.DURATION)
            add(MediaStore.Video.Media.WIDTH)
            add(MediaStore.Video.Media.HEIGHT)
            add(MediaStore.Video.Media.MIME_TYPE)
            add(MediaStore.Video.Media.DATE_MODIFIED)
            add(MediaStore.Video.Media.DATE_ADDED)
        }.toTypedArray()

        val sortOrder = "${MediaStore.Video.Media.DATE_MODIFIED} DESC"
        val collectionUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        resolver.query(
            collectionUri,
            projection,
            null,
            null,
            sortOrder,
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val displayNameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.TITLE)
            val bucketIdCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_ID)
            val bucketNameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            val relativePathCol = if (hasRelativePath) {
                cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
            } else {
                -1
            }
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
            val widthCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
            val heightCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
            val mimeTypeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
            val dateModifiedCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
            val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val size = cursor.getLong(sizeCol)
                if (size <= 0L) continue

                val displayName = cursor.getString(displayNameCol)?.takeIf { it.isNotBlank() }
                    ?: "Video $id"
                val rawTitle = cursor.getString(titleCol)?.takeIf { it.isNotBlank() }
                    ?: displayName.substringBeforeLast('.')
                val relativePath = if (relativePathCol >= 0) {
                    cursor.getString(relativePathCol).orEmpty()
                } else {
                    ""
                }
                val bucketName = cursor.getString(bucketNameCol)?.takeIf { it.isNotBlank() }
                    ?: relativePath.trimEnd('/').substringAfterLast('/').takeIf { it.isNotBlank() }
                    ?: "Internal"
                val bucketId = cursor.getString(bucketIdCol)?.takeIf { it.isNotBlank() }
                    ?: bucketName.lowercase()

                val contentUri = ContentUris.withAppendedId(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    id,
                ).toString()

                results += VideoItem(
                    mediaStoreId = id,
                    contentUri = contentUri,
                    displayName = displayName,
                    title = rawTitle,
                    bucketId = bucketId,
                    bucketName = bucketName,
                    relativePath = relativePath,
                    sizeBytes = size,
                    durationMs = cursor.getLong(durationCol).coerceAtLeast(0L),
                    width = cursor.getInt(widthCol).coerceAtLeast(0),
                    height = cursor.getInt(heightCol).coerceAtLeast(0),
                    mimeType = cursor.getString(mimeTypeCol).orEmpty().ifBlank { "video/*" },
                    dateModifiedSec = cursor.getLong(dateModifiedCol).coerceAtLeast(0L),
                    dateAddedSec = cursor.getLong(dateAddedCol).coerceAtLeast(0L),
                )
            }
        }

        results
    }

    suspend fun scanAudio(): List<AudioItem> = withContext(Dispatchers.IO) {
        val results = mutableListOf<AudioItem>()
        val hasRelativePath = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            if (hasRelativePath) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
            }
            add(MediaStore.Audio.Media.SIZE)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.MIME_TYPE)
            add(MediaStore.Audio.Media.DATE_MODIFIED)
        }.toTypedArray()

        val selection = "${MediaStore.Audio.Media.DURATION} > 0"
        val sortOrder = "${MediaStore.Audio.Media.DATE_MODIFIED} DESC"
        val collectionUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        resolver.query(
            collectionUri,
            projection,
            selection,
            null,
            sortOrder,
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val displayNameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val relativePathCol = if (hasRelativePath) {
                cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
            } else {
                -1
            }
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val mimeTypeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
            val dateModifiedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val size = cursor.getLong(sizeCol)
                if (size <= 0L) continue

                val displayName = cursor.getString(displayNameCol)?.takeIf { it.isNotBlank() }
                    ?: "Audio $id"
                val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() }
                    ?: displayName.substringBeforeLast('.')
                val rawArtist = cursor.getString(artistCol).orEmpty()
                val artist = if (rawArtist.isBlank() || rawArtist == MediaStore.UNKNOWN_STRING) {
                    "Unknown artist"
                } else {
                    rawArtist
                }
                val rawAlbum = cursor.getString(albumCol).orEmpty()
                val album = if (rawAlbum.isBlank() || rawAlbum == MediaStore.UNKNOWN_STRING) {
                    "Unknown album"
                } else {
                    rawAlbum
                }
                val relativePath = if (relativePathCol >= 0) {
                    cursor.getString(relativePathCol).orEmpty()
                } else {
                    ""
                }
                val bucketName = relativePath.trimEnd('/').substringAfterLast('/')
                    .takeIf { it.isNotBlank() } ?: "Audio"

                val contentUri = ContentUris.withAppendedId(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    id,
                ).toString()

                results += AudioItem(
                    mediaStoreId = id,
                    contentUri = contentUri,
                    displayName = displayName,
                    title = title,
                    artist = artist,
                    album = album,
                    albumId = cursor.getLong(albumIdCol).coerceAtLeast(0L),
                    bucketName = bucketName,
                    relativePath = relativePath,
                    sizeBytes = size,
                    durationMs = cursor.getLong(durationCol).coerceAtLeast(0L),
                    mimeType = cursor.getString(mimeTypeCol).orEmpty().ifBlank { "audio/*" },
                    dateModifiedSec = cursor.getLong(dateModifiedCol).coerceAtLeast(0L),
                )
            }
        }

        results
    }

    fun groupVideoFolders(videos: List<VideoItem>): List<VideoFolderSummary> =
        videos
            .groupBy { it.bucketId }
            .map { (bucketId, items) ->
                val sorted = items.sortedByDescending { it.dateModifiedSec }
                VideoFolderSummary(
                    bucketId = bucketId,
                    bucketName = sorted.first().bucketName,
                    videoCount = sorted.size,
                    totalSizeBytes = sorted.sumOf { it.sizeBytes },
                    previewUris = sorted.take(4).map { it.contentUri },
                    latestModifiedSec = sorted.maxOf { it.dateModifiedSec },
                )
            }
            .sortedByDescending { it.latestModifiedSec }

    /**
     * Emits whenever MediaStore Video or Audio content changes on device.
     */
    fun observeMediaChanges(): Flow<Unit> = callbackFlow {
        val handler = Handler(Looper.getMainLooper())
        val observer = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                trySend(Unit)
            }
        }

        resolver.registerContentObserver(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            true,
            observer,
        )
        resolver.registerContentObserver(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            true,
            observer,
        )

        awaitClose {
            resolver.unregisterContentObserver(observer)
        }
    }
}
