package com.example.data.model

data class ArchiveItemSummary(
    val identifier: String,
    val title: String,
    val creator: String,
    val description: String,
    val downloads: Long,
    val date: String,
    val artworkUrl: String,
    val formats: List<String>
)

data class ArchiveAudioFile(
    val fileName: String,
    val title: String,
    val format: String,
    val qualityBadge: String,
    val qualityRank: Int,
    val sizeBytes: Long,
    val durationSeconds: Long,
    val downloadUrl: String,
    val bitrateKbps: String?
)

data class ArchiveItemDetail(
    val identifier: String,
    val title: String,
    val creator: String,
    val description: String,
    val licenseUrl: String?,
    val artworkUrl: String,
    val audioFiles: List<ArchiveAudioFile>
)

data class PodcastSearchItem(
    val id: Long,
    val title: String,
    val author: String,
    val feedUrl: String,
    val artworkUrl: String?,
    val genre: String,
    val episodeCount: Int
)

data class PodcastEpisode(
    val id: String,
    val title: String,
    val description: String,
    val pubDate: String,
    val audioUrl: String,
    val mimeType: String,
    val formatLabel: String,
    val sizeBytes: Long,
    val durationSeconds: Long,
    val artworkUrl: String?
)

data class PodcastFeedDetail(
    val feedUrl: String,
    val title: String,
    val author: String,
    val description: String,
    val artworkUrl: String?,
    val episodes: List<PodcastEpisode>
)

data class PlayableTrack(
    val id: String,
    val title: String,
    val artistOrShow: String,
    val artworkUrl: String?,
    val mediaUri: String,
    val isOffline: Boolean,
    val formatLabel: String,
    val durationSeconds: Long,
    val startPositionMs: Long = 0L
)

data class DownloadTaskState(
    val trackId: String,
    val title: String,
    val artistOrShow: String,
    val formatLabel: String,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val status: DownloadStatus,
    val errorMessage: String? = null
) {
    val progress: Float
        get() = if (totalBytes > 0L) {
            (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}

enum class DownloadStatus {
    DOWNLOADING,
    COMPLETED,
    FAILED
}
