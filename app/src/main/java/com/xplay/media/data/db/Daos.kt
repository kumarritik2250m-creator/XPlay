package com.xplay.media.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaMetadataDao {

    @Upsert
    suspend fun upsertAll(items: List<MediaMetadataEntity>)

    @Query("SELECT * FROM media_metadata WHERE mediaType = :mediaType ORDER BY dateModifiedSec DESC")
    fun observeByType(mediaType: String): Flow<List<MediaMetadataEntity>>

    @Query("SELECT * FROM media_metadata WHERE mediaType = 'VIDEO' AND bucketId = :bucketId ORDER BY dateModifiedSec DESC")
    fun observeVideosInFolder(bucketId: String): Flow<List<MediaMetadataEntity>>

    @Query("SELECT * FROM media_metadata WHERE mediaKey = :mediaKey LIMIT 1")
    suspend fun getByKey(mediaKey: String): MediaMetadataEntity?

    @Query("SELECT COUNT(*) FROM media_metadata WHERE mediaType = :mediaType")
    fun observeCountByType(mediaType: String): Flow<Int>

    @Query("DELETE FROM media_metadata WHERE mediaType = :mediaType AND mediaKey NOT IN (:activeKeys)")
    suspend fun deleteMissingKeys(mediaType: String, activeKeys: List<String>)

    @Query("DELETE FROM media_metadata WHERE mediaType = :mediaType")
    suspend fun clearByType(mediaType: String)
}

@Dao
interface PlaybackProgressDao {

    @Upsert
    suspend fun upsert(progress: PlaybackProgressEntity)

    @Query("SELECT * FROM playback_progress ORDER BY lastPlayedAtMs DESC")
    fun observeAll(): Flow<List<PlaybackProgressEntity>>

    @Query("SELECT * FROM playback_progress WHERE mediaType = :mediaType ORDER BY lastPlayedAtMs DESC")
    fun observeByType(mediaType: String): Flow<List<PlaybackProgressEntity>>

    @Query("SELECT * FROM playback_progress WHERE mediaType = 'VIDEO' AND isWatched = 0 AND lastPositionMs > 0 ORDER BY lastPlayedAtMs DESC LIMIT 1")
    fun observeLastWatchedVideo(): Flow<PlaybackProgressEntity?>

    @Query("SELECT * FROM playback_progress WHERE mediaKey = :mediaKey LIMIT 1")
    suspend fun getByKey(mediaKey: String): PlaybackProgressEntity?

    @Query("DELETE FROM playback_progress WHERE mediaKey = :mediaKey")
    suspend fun deleteByKey(mediaKey: String)

    @Query("DELETE FROM playback_progress")
    suspend fun clearAll()
}

@Dao
interface PlaylistDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name, updatedAtMs = :updatedAtMs WHERE id = :playlistId")
    suspend fun renamePlaylist(playlistId: Long, name: String, updatedAtMs: Long)

    @Delete
    suspend fun deletePlaylist(playlist: PlaylistEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addItemToPlaylist(crossRef: PlaylistItemCrossRef)

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId AND mediaKey = :mediaKey")
    suspend fun removeItemFromPlaylist(playlistId: Long, mediaKey: String)

    @Query("SELECT COALESCE(MAX(positionIndex), -1) + 1 FROM playlist_items WHERE playlistId = :playlistId")
    suspend fun nextPositionIndex(playlistId: Long): Int

    @Transaction
    @Query("SELECT * FROM playlists ORDER BY updatedAtMs DESC")
    fun observePlaylistsWithItems(): Flow<List<PlaylistWithItems>>

    @Transaction
    @Query("SELECT * FROM playlists WHERE mediaType = :mediaType ORDER BY updatedAtMs DESC")
    fun observePlaylistsByType(mediaType: String): Flow<List<PlaylistWithItems>>
}

@Dao
interface VaultDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: VaultItemEntity): Long

    @Delete
    suspend fun delete(item: VaultItemEntity)

    @Query("SELECT * FROM vault_items ORDER BY lockedAtMs DESC")
    fun observeAll(): Flow<List<VaultItemEntity>>

    @Query("SELECT * FROM vault_items WHERE mediaType = :mediaType ORDER BY lockedAtMs DESC")
    fun observeByType(mediaType: String): Flow<List<VaultItemEntity>>

    @Query("SELECT COUNT(*) FROM vault_items")
    fun observeCount(): Flow<Int>
}

@Dao
interface TrashDao {

    @Upsert
    suspend fun upsert(item: TrashItemEntity)

    @Query("SELECT * FROM trash_items ORDER BY trashedAtMs DESC")
    fun observeAll(): Flow<List<TrashItemEntity>>

    @Query("SELECT COUNT(*) FROM trash_items")
    fun observeCount(): Flow<Int>

    @Query("DELETE FROM trash_items WHERE mediaKey = :mediaKey")
    suspend fun deleteByKey(mediaKey: String)

    @Query("DELETE FROM trash_items")
    suspend fun clearAll()
}

@Dao
interface UserPrefsDao {

    @Query("SELECT * FROM user_prefs WHERE id = 1 LIMIT 1")
    fun observePrefs(): Flow<UserPrefsEntity?>

    @Query("SELECT * FROM user_prefs WHERE id = 1 LIMIT 1")
    suspend fun getPrefs(): UserPrefsEntity?

    @Upsert
    suspend fun upsert(prefs: UserPrefsEntity)
}

@Dao
interface FavoriteDao {

    @Query("SELECT mediaKey FROM favorites")
    fun observeAllKeys(): Flow<List<String>>

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE mediaKey = :mediaKey)")
    suspend fun isFavorite(mediaKey: String): Boolean

    @Upsert
    suspend fun upsert(entity: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE mediaKey = :mediaKey")
    suspend fun deleteByKey(mediaKey: String)
}

@Dao
interface BookmarkDao {

    @Query("SELECT * FROM bookmarks WHERE mediaKey = :mediaKey ORDER BY positionMs ASC")
    fun observeForMedia(mediaKey: String): Flow<List<BookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: BookmarkEntity): Long

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface YtDlpDownloadDao {

    @Query("SELECT * FROM ytdlp_downloads ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<YtDlpDownloadEntity>>

    @Query("SELECT * FROM ytdlp_downloads WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): YtDlpDownloadEntity?

    @Upsert
    suspend fun upsert(entity: YtDlpDownloadEntity)

    @Query(
        "UPDATE ytdlp_downloads SET status = :status, progressPercent = :progress, etaSeconds = :etaSeconds " +
            "WHERE id = :id",
    )
    suspend fun updateProgress(id: String, status: String, progress: Float, etaSeconds: Long)

    @Query(
        "UPDATE ytdlp_downloads SET status = :status, progressPercent = :progress, etaSeconds = -1, " +
            "outputFilePath = :filePath, totalSizeBytes = :sizeBytes, errorMessage = :errorMessage, " +
            "completedAtMs = :completedAtMs WHERE id = :id",
    )
    suspend fun updateFinished(
        id: String,
        status: String,
        progress: Float,
        filePath: String?,
        sizeBytes: Long,
        errorMessage: String?,
        completedAtMs: Long,
    )

    @Query("DELETE FROM ytdlp_downloads WHERE id = :id")
    suspend fun deleteById(id: String)
}
