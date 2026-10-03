package com.auralis.music.data.source.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.auralis.music.data.source.local.dao.FavoriteDao
import com.auralis.music.data.source.local.dao.HistoryDao
import com.auralis.music.data.source.local.dao.PlaylistDao
import com.auralis.music.data.source.local.entity.FavoriteTrackEntity
import com.auralis.music.data.source.local.entity.PlaybackHistoryEntity
import com.auralis.music.data.source.local.entity.PlaylistEntity
import com.auralis.music.data.source.local.entity.PlaylistTrackCrossRef

@Database(
    entities = [
        PlaylistEntity::class,
        PlaylistTrackCrossRef::class,
        FavoriteTrackEntity::class,
        PlaybackHistoryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AuralisDatabase : RoomDatabase() {

    abstract fun playlistDao(): PlaylistDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun historyDao(): HistoryDao

    companion object {
        @Volatile
        private var INSTANCE: AuralisDatabase? = null

        fun getInstance(context: Context): AuralisDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AuralisDatabase::class.java,
                    "auralis_music.db"
                ).fallbackToDestructiveMigration().build()
                INSTANCE = instance
                instance
            }
        }
    }
}
