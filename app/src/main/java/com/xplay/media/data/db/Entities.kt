package com.xplay.media.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation

/**
 * Cached metadata from real device MediaStore entries.
 */
@Entity(
    tableName = "media_metadata",
    indices = [
        Index(value = ["mediaType", "dateModifiedSec"]),
        Index(value = ["mediaType", "bucketId"]),
    ],
)
data class MediaMetadataEntity(
    @PrimaryKey
    val mediaKey: String, // e.g., "VIDEO:12345" or "AUDIO:67890"
    val mediaStoreId: Long,
    val mediaType: String, // "VIDEO" or "AUDIO"
    val contentUri: String,
    val displayName: String,
    val title: String,
    val artist: String = "",
    val album: String = "",
    val bucketId: String,
    val bucketName: String,
    val relativePath: String = "",
    val sizeBytes: Long,
    val durationMs: Long,
    val width: Int = 0,
    val height: Int = 0,
    val mimeType: String,
    val audioTrackCount: Int = 0,
    val subtitleTrackCount: Int = 0,
    val dateModifiedSec: Long,
    val dateAddedSec: Long = 0L,
    val lastScannedAtMs: Long,
)

/**
 * Tracks real auto-resume playback progress and watch history per media item.
 */
@Entity(
    tableName = "playback_progress",
    indices = [Index(value = ["mediaType", "lastPlayedAtMs"])],
)
data class PlaybackProgressEntity(
    @PrimaryKey
    val mediaKey: String,
    val mediaStoreId: Long,
    val mediaType: String,
    val contentUri: String,
    val lastPositionMs: Long,
    val durationMs: Long,
    val progressFraction: Float,
    val playCount: Int = 1,
    val isWatched: Boolean = false,
    val lastPlayedAtMs: Long,
    val updatedAtMs: Long,
)

/**
 * User-created local playlist.
 */
@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val mediaType: String, // "VIDEO" or "AUDIO"
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

/**
 * Many-to-many cross-reference linking playlists and media items with ordering.
 */
@Entity(
    tableName = "playlist_items",
    primaryKeys = ["playlistId", "mediaKey"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["mediaKey"])],
)
data class PlaylistItemCrossRef(
    val playlistId: Long,
    val mediaKey: String,
    val positionIndex: Int,
    val addedAtMs: Long,
)

data class PlaylistWithItems(
    @Embedded val playlist: PlaylistEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "mediaKey",
        associateBy = Junction(
            value = PlaylistItemCrossRef::class,
            parentColumn = "playlistId",
            entityColumn = "mediaKey",
        ),
    )
    val items: List<MediaMetadataEntity>,
)

/**
 * Encrypted Private Vault entry pointing to app-private storage.
 */
@Entity(
    tableName = "vault_items",
    indices = [Index(value = ["mediaType", "lockedAtMs"])],
)
data class VaultItemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val originalMediaStoreId: Long,
    val originalDisplayName: String,
    val originalRelativePath: String,
    val originalMimeType: String,
    val mediaType: String, // "VIDEO" or "AUDIO"
    val encryptedFilePath: String,
    val encryptedThumbnailPath: String? = null,
    val sizeBytes: Long,
    val durationMs: Long,
    val width: Int = 0,
    val height: Int = 0,
    val ivBase64: String,
    val lockedAtMs: Long,
)

/**
 * Singleton row storing persistent XPlay preferences (id = 1).
 */
@Entity(tableName = "user_prefs")
data class UserPrefsEntity(
    @PrimaryKey
    val id: Int = 1,
    val autoResumeEnabled: Boolean = true,
    val defaultPlaybackSpeed: Float = 1.0f,
    val autoEnterPip: Boolean = true,
    val defaultAspectMode: String = "FIT",
    val preferHardwareDecoding: Boolean = false,
    val subtitleFontSizeSp: Float = 18f,
    val subtitleColorHex: String = "#FFFFFF",
    val sleepTimerDefaultMinutes: Int = 30,
    val vaultPinHash: String? = null,
    val vaultPinSalt: String? = null,
    val vaultAutoLockOnBackground: Boolean = true,
    val lastSelectedFolderId: String? = null,
    val updatedAtMs: Long = 0L,
)
