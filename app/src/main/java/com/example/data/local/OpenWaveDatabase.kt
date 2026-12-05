package com.example.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [DownloadedTrackEntity::class, SubscribedFeedEntity::class],
    version = 1,
    exportSchema = false
)
abstract class OpenWaveDatabase : RoomDatabase() {
    abstract fun openWaveDao(): OpenWaveDao
}
