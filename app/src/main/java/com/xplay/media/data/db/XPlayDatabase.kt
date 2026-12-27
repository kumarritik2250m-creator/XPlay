package com.xplay.media.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        MediaMetadataEntity::class,
        PlaybackProgressEntity::class,
        PlaylistEntity::class,
        PlaylistItemCrossRef::class,
        VaultItemEntity::class,
        TrashItemEntity::class,
        UserPrefsEntity::class,
        FavoriteEntity::class,
        BookmarkEntity::class,
    ],
    version = 6,
    exportSchema = false,
)
abstract class XPlayDatabase : RoomDatabase() {

    abstract fun mediaMetadataDao(): MediaMetadataDao
    abstract fun playbackProgressDao(): PlaybackProgressDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun vaultDao(): VaultDao
    abstract fun trashDao(): TrashDao
    abstract fun userPrefsDao(): UserPrefsDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun bookmarkDao(): BookmarkDao

    companion object {
        private const val DB_NAME = "xplay.db"

        @Volatile
        private var instance: XPlayDatabase? = null

        fun getInstance(context: Context): XPlayDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    XPlayDatabase::class.java,
                    DB_NAME,
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
    }
}
