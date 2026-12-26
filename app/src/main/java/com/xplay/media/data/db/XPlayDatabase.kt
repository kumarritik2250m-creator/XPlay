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
        UserPrefsEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class XPlayDatabase : RoomDatabase() {

    abstract fun mediaMetadataDao(): MediaMetadataDao
    abstract fun playbackProgressDao(): PlaybackProgressDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun vaultDao(): VaultDao
    abstract fun userPrefsDao(): UserPrefsDao

    companion object {
        private const val DB_NAME = "xplay.db"

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE user_prefs ADD COLUMN subtitleFontSizeSp REAL NOT NULL DEFAULT 18.0",
                )
                db.execSQL(
                    "ALTER TABLE user_prefs ADD COLUMN subtitleColorHex TEXT NOT NULL DEFAULT '#FFFFFF'",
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
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
    }
}
