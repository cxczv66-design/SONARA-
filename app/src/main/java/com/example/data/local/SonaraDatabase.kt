package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        LikedTrackEntity::class,
        PlaylistEntity::class,
        PlaylistTrackCrossRef::class,
        FollowedArtistEntity::class,
        RecentSearchEntity::class,
        QueueItemEntity::class,
        DownloadEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class SonaraDatabase : RoomDatabase() {
    abstract fun likedTrackDao(): LikedTrackDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun followedArtistDao(): FollowedArtistDao
    abstract fun recentSearchDao(): RecentSearchDao
    abstract fun queueDao(): QueueDao
    abstract fun downloadDao(): DownloadDao

    companion object {
        @Volatile
        private var INSTANCE: SonaraDatabase? = null

        fun getInstance(context: Context): SonaraDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SonaraDatabase::class.java,
                    "sonara_local.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
