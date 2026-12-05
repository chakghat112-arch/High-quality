package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "downloaded_tracks")
data class DownloadedTrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artistOrShow: String,
    val sourceType: String, // "ARCHIVE" or "PODCAST"
    val sourceId: String,   // Archive identifier or RSS feedUrl
    val remoteUrl: String,
    val localPath: String,
    val artworkUrl: String?,
    val formatLabel: String,
    val fileSizeBytes: Long,
    val durationSeconds: Long,
    val lastPositionMs: Long = 0L,
    val downloadedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "subscribed_feeds")
data class SubscribedFeedEntity(
    @PrimaryKey val feedUrl: String,
    val title: String,
    val author: String,
    val description: String,
    val artworkUrl: String?,
    val subscribedAt: Long = System.currentTimeMillis()
)
