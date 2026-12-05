package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface OpenWaveDao {

    @Query("SELECT * FROM downloaded_tracks ORDER BY downloadedAt DESC")
    fun observeDownloadedTracks(): Flow<List<DownloadedTrackEntity>>

    @Query("SELECT * FROM downloaded_tracks WHERE id = :id LIMIT 1")
    suspend fun getTrackById(id: String): DownloadedTrackEntity?

    @Query("SELECT * FROM downloaded_tracks WHERE remoteUrl = :remoteUrl LIMIT 1")
    suspend fun getTrackByRemoteUrl(remoteUrl: String): DownloadedTrackEntity?

    @Query("SELECT COALESCE(SUM(fileSizeBytes), 0) FROM downloaded_tracks")
    fun observeTotalStorageBytes(): Flow<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTrack(track: DownloadedTrackEntity)

    @Query("UPDATE downloaded_tracks SET lastPositionMs = :positionMs WHERE id = :id")
    suspend fun updatePlaybackPosition(id: String, positionMs: Long)

    @Query("DELETE FROM downloaded_tracks WHERE id = :id")
    suspend fun deleteTrackById(id: String)

    @Query("SELECT * FROM subscribed_feeds ORDER BY subscribedAt DESC")
    fun observeSubscribedFeeds(): Flow<List<SubscribedFeedEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM subscribed_feeds WHERE feedUrl = :feedUrl)")
    fun observeIsSubscribed(feedUrl: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFeed(feed: SubscribedFeedEntity)

    @Query("DELETE FROM subscribed_feeds WHERE feedUrl = :feedUrl")
    suspend fun deleteFeed(feedUrl: String)
}
