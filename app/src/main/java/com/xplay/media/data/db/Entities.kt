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
    val mediaKey: String,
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
 * Tracks real auto-resume playback progress and watch/listen history per media item.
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
    val mediaType: String, // "VIDEO", "AUDIO", or "MIXED"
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
 * Soft-deleted Recycle Bin entry hiding trashed local items from Home/Music
 * until restored or permanently deleted from device storage.
 */
@Entity(
    tableName = "trash_items",
    indices = [Index(value = ["trashedAtMs"])],
)
data class TrashItemEntity(
    @PrimaryKey
    val mediaKey: String,
    val mediaStoreId: Long,
    val mediaType: String, // "VIDEO" or "AUDIO"
    val contentUri: String,
    val displayName: String,
    val title: String,
    val artist: String = "",
    val bucketName: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val width: Int = 0,
    val height: Int = 0,
    val mimeType: String,
    val trashedAtMs: Long,
)

/**
 * Singleton row storing all persistent XPlay production preferences (id = 1).
 */
@Entity(tableName = "user_prefs")
data class UserPrefsEntity(
    @PrimaryKey
    val id: Int = 1,
    // Theme
    val themeSurfaceMode: String = "PITCH_BLACK", // PITCH_BLACK, OBSIDIAN
    val themeAccentKey: String = "CRIMSON",       // CRIMSON, AMBER, EMERALD, ICE_BLUE
    val listDensity: String = "COMFORTABLE",      // COMFORTABLE, COMPACT
    val appFontMode: String = "SYSTEM",           // SYSTEM, XPLAY
    // General
    val appLanguage: String = "SYSTEM",           // SYSTEM, EN, HI
    val hideHistory: Boolean = false,
    val receiveNotifications: Boolean = true,
    // Video Display (07_video_settings.png)
    val showVideoName: Boolean = true,
    val videoOrientationMode: String = "AUTO",    // AUTO, LANDSCAPE, PORTRAIT, SENSOR
    val keepOrientationLocked: Boolean = false,
    val fixedScreenRatioEnabled: Boolean = false,
    val fixedScreenRatioMode: String = "FIT",     // FIT, FILL, STRETCH, RATIO_16_9, RATIO_4_3
    val displayBatteryAndTime: Boolean = false,
    // Video Playback (07_video_settings.png)
    val subtitleCustomizationEnabled: Boolean = true,
    val subtitleFontSizeSp: Float = 18f,
    val subtitleColorHex: String = "#FFFFFF",
    val subtitleBgOpacity: Float = 0.40f,         // 0f, 0.40f, 0.75f
    val subtitleBottomMarginFraction: Float = 0.08f, // 0.04f..0.40f
    val autoResumeEnabled: Boolean = true,
    val gestureOperationEnabled: Boolean = true,
    val continuousPlayEnabled: Boolean = true,
    val autoEnterPip: Boolean = false,
    val doubleTapSeekEnabled: Boolean = true,
    val doubleTapSeekSeconds: Int = 10,
    val longPressSpeedEnabled: Boolean = true,
    val longPressPlaybackSpeed: Float = 2.0f,
    val longPressVibration: Boolean = true,
    val zoomAndPanEnabled: Boolean = true,
    val volumeBoostEnabled: Boolean = true,
    val decoderMode: String = "FFMPEG",           // AUTO, HARDWARE, FFMPEG
    val defaultPlaybackSpeed: Float = 1.0f,
    val defaultAspectMode: String = "FIT",
    val preferHardwareDecoding: Boolean = false,
    // Audio
    val audioFormatFilter: String = "ALL",        // ALL, MP3, M4A, FLAC, WAV
    val ignoreShortAudioSeconds: Int = 0,         // 0, 30, 60
    val ignoreNoMediaFolders: Boolean = true,
    val pauseOnHeadphoneUnplug: Boolean = true,
    val skipSilenceEnabled: Boolean = false,
    val sleepTimerDefaultMinutes: Int = 30,
    // Downloads / Export
    val exportFolderUri: String? = null,
    val exportFolderDisplay: String = "Music/XPlay",
    val maxConcurrentTasks: Int = 3,
    val downloadWifiOnly: Boolean = true,
    // Media Manage (hidden folder bucket names separated by \n)
    val hiddenFoldersSerialized: String = "",
    // Privacy & Vault
    val vaultPinHash: String? = null,
    val vaultPinSalt: String? = null,
    val vaultBiometricEnabled: Boolean = false,
    val vaultDecoyPinHash: String? = null,
    val vaultDecoyPinSalt: String? = null,
    val vaultAutoLockOnBackground: Boolean = true,
    // Background Audio Resumption (MediaSessionService)
    val lastMusicUri: String? = null,
    val lastMusicMediaId: String = "",
    val lastMusicTitle: String = "",
    val lastMusicArtist: String = "",
    val lastMusicArtUri: String? = null,
    val lastMusicPositionMs: Long = 0L,
    val lastMusicIndex: Int = 0,
    val lastMusicQueueJson: String = "",
    // Network & Stream recent URLs (JSON array, max 20) & saved SMB servers
    val recentStreamsJson: String = "",
    val smbServersJson: String = "",
    // Edit Player overlay customization (09_video_player_drawer.png)
    val playerShowSubtitleButton: Boolean = true,
    val playerShowAudioButton: Boolean = true,
    val playerShowQueueButton: Boolean = true,
    val playerShowMuteButton: Boolean = true,
    val playerShowLockButton: Boolean = true,
    val playerShowCutButton: Boolean = true,
    val playerShowRotateButton: Boolean = true,
    val playerShowScreenshotButton: Boolean = true,
    val playerShowSpeedPill: Boolean = true,
    val playerShowAspectButton: Boolean = true,
    val playerShowPipButton: Boolean = true,
    val lastSelectedFolderId: String? = null,
    val updatedAtMs: Long = 0L,
) {
    val hiddenFolderSet: Set<String>
        get() = hiddenFoldersSerialized
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()
}

/**
 * Favorited local videos or audio tracks stored in Room DB.
 */
@Entity(
    tableName = "favorites",
    indices = [Index(value = ["mediaType", "addedAtMs"])],
)
data class FavoriteEntity(
    @PrimaryKey
    val mediaKey: String,
    val mediaType: String, // "VIDEO" or "AUDIO"
    val addedAtMs: Long,
)

/**
 * User-created timestamp bookmarks inside local videos.
 */
@Entity(
    tableName = "bookmarks",
    indices = [Index(value = ["mediaKey", "positionMs"])],
)
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val mediaKey: String,
    val positionMs: Long,
    val label: String,
    val createdAtMs: Long,
)

/**
 * Persisted YTDLnis (yt-dlp + ffmpeg) download job and completed media record.
 */
@Entity(
    tableName = "ytdlp_downloads",
    indices = [
        Index(value = ["status", "createdAtMs"]),
        Index(value = ["mediaType", "createdAtMs"]),
    ],
)
data class YtDlpDownloadEntity(
    @PrimaryKey
    val id: String,
    val url: String,
    val title: String,
    val author: String = "",
    val mediaType: String, // "VIDEO" or "AUDIO"
    val thumbnailUrl: String = "",
    val qualityLabel: String = "",
    val formatId: String = "",
    val container: String = "",
    val outputDir: String,
    val outputFilePath: String? = null,
    val totalSizeBytes: Long = 0L,
    val progressPercent: Float = 0f,
    val etaSeconds: Long = -1L,
    val status: String, // "QUEUED", "DOWNLOADING", "MERGING", "COMPLETED", "FAILED", "CANCELLED"
    val errorMessage: String? = null,
    val configJson: String = "",
    val createdAtMs: Long,
    val completedAtMs: Long = 0L,
)
