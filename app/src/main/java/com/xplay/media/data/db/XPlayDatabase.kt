package com.xplay.media.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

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
        YtDlpDownloadEntity::class,
    ],
    version = 10,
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
    abstract fun ytDlpDownloadDao(): YtDlpDownloadDao

    companion object {
        private const val DB_NAME = "xplay.db"

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ytdlp_downloads` (
                        `id` TEXT NOT NULL,
                        `url` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `author` TEXT NOT NULL,
                        `mediaType` TEXT NOT NULL,
                        `thumbnailUrl` TEXT NOT NULL,
                        `qualityLabel` TEXT NOT NULL,
                        `formatId` TEXT NOT NULL,
                        `container` TEXT NOT NULL,
                        `outputDir` TEXT NOT NULL,
                        `outputFilePath` TEXT,
                        `totalSizeBytes` INTEGER NOT NULL,
                        `progressPercent` REAL NOT NULL,
                        `etaSeconds` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `errorMessage` TEXT,
                        `configJson` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        `completedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_ytdlp_downloads_status_createdAtMs` " +
                        "ON `ytdlp_downloads` (`status`, `createdAtMs`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_ytdlp_downloads_mediaType_createdAtMs` " +
                        "ON `ytdlp_downloads` (`mediaType`, `createdAtMs`)",
                )
            }
        }

        @Volatile
        private var instance: XPlayDatabase? = null

        fun getInstance(context: Context): XPlayDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    XPlayDatabase::class.java,
                    DB_NAME,
                )
                    .addMigrations(MIGRATION_9_10)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
    }
}
