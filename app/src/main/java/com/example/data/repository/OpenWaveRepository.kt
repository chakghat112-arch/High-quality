package com.example.data.repository

import com.example.data.download.AudioDownloadManager
import com.example.data.local.DownloadedTrackEntity
import com.example.data.local.OpenWaveDao
import com.example.data.local.SubscribedFeedEntity
import com.example.data.model.ArchiveAudioFile
import com.example.data.model.ArchiveItemDetail
import com.example.data.model.ArchiveItemSummary
import com.example.data.model.DownloadTaskState
import com.example.data.model.PodcastEpisode
import com.example.data.model.PodcastFeedDetail
import com.example.data.model.PodcastSearchItem
import com.example.data.remote.ArchiveApi
import com.example.data.remote.ItunesPodcastApi
import com.example.data.remote.RssFeedParser
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.net.URLEncoder

enum class ArchiveCollectionFilter(val label: String, val queryFilter: String) {
    ALL("All Audio", "mediatype:(audio)"),
    CC_MUSIC("CC Music", "mediatype:(audio) AND (collection:(opensource_audio) OR collection:(netlabels) OR collection:(audio_music))"),
    CLASSICAL("Classical", "mediatype:(audio) AND (subject:(classical) OR creator:(Mozart) OR creator:(Beethoven) OR creator:(Bach))"),
    JAZZ_BLUES("Jazz & Blues", "mediatype:(audio) AND (subject:(jazz) OR subject:(blues) OR collection:(georgeblood))"),
    AUDIOBOOKS("Audiobooks", "mediatype:(audio) AND (collection:(librivoxaudio))"),
    OLD_RADIO("Radio & Spoken", "mediatype:(audio) AND (collection:(oldtimeradio) OR collection:(podcasts))")
}

data class CuratedPodcastPreset(
    val title: String,
    val author: String,
    val feedUrl: String,
    val genre: String
)

class OpenWaveRepository(
    private val archiveApi: ArchiveApi,
    private val itunesPodcastApi: ItunesPodcastApi,
    private val rssFeedParser: RssFeedParser,
    private val dao: OpenWaveDao,
    private val downloadManager: AudioDownloadManager
) {
    val downloadedTracks: Flow<List<DownloadedTrackEntity>> = dao.observeDownloadedTracks()
    val totalStorageBytes: Flow<Long> = dao.observeTotalStorageBytes()
    val subscribedFeeds: Flow<List<SubscribedFeedEntity>> = dao.observeSubscribedFeeds()
    val activeDownloads: StateFlow<Map<String, DownloadTaskState>> = downloadManager.downloads

    val curatedOpenPodcasts: List<CuratedPodcastPreset> = listOf(
        CuratedPodcastPreset(
            title = "NASA's Curious Universe",
            author = "NASA",
            feedUrl = "https://feeds.megaphone.fm/NASA7779871485",
            genre = "Science"
        ),
        CuratedPodcastPreset(
            title = "99% Invisible",
            author = "Roman Mars",
            feedUrl = "https://feeds.simplecast.com/BqbsxVfO",
            genre = "Design & Culture"
        ),
        CuratedPodcastPreset(
            title = "Hardcore History",
            author = "Dan Carlin",
            feedUrl = "https://feeds.feedburner.com/dancarlin/history?format=xml",
            genre = "History"
        ),
        CuratedPodcastPreset(
            title = "TED Talks Daily",
            author = "TED",
            feedUrl = "https://feeds.feedburner.com/TEDTalks_audio",
            genre = "Education"
        )
    )

    suspend fun searchArchiveAudio(
        query: String,
        filter: ArchiveCollectionFilter
    ): Result<List<ArchiveItemSummary>> = runCatching {
        val trimmed = query.trim()
        val luceneQuery = if (trimmed.isBlank()) {
            filter.queryFilter
        } else {
            val escaped = trimmed.replace("\"", "")
            "${filter.queryFilter} AND (title:($escaped) OR creator:($escaped) OR subject:($escaped))"
        }
        val response = archiveApi.searchAudio(query = luceneQuery, rows = 30)
        val docs = response.response?.docs.orEmpty()
        docs.filter { it.identifier.isNotBlank() }.map { doc ->
            val rawDesc = RssFeedParser.cleanHtml(doc.description?.text.orEmpty())
            ArchiveItemSummary(
                identifier = doc.identifier,
                title = doc.title?.text?.takeIf { it.isNotBlank() } ?: doc.identifier,
                creator = doc.creator?.text?.takeIf { it.isNotBlank() } ?: "Internet Archive Contributor",
                description = rawDesc,
                downloads = doc.downloads ?: 0L,
                date = doc.publicdate?.text?.take(10).orEmpty(),
                artworkUrl = "https://archive.org/services/img/${doc.identifier}",
                formats = doc.format?.items.orEmpty()
            )
        }
    }

    suspend fun getArchiveItemDetail(identifier: String): Result<ArchiveItemDetail> = runCatching {
        val response = archiveApi.getItemMetadata(identifier)
        val meta = response.metadata
        val title = meta?.title?.text?.takeIf { it.isNotBlank() } ?: identifier
        val creator = meta?.creator?.text?.takeIf { it.isNotBlank() } ?: "Internet Archive"
        val description = RssFeedParser.cleanHtml(meta?.description?.text.orEmpty())
        val licenseUrl = meta?.licenseUrl?.text?.takeIf { it.isNotBlank() }

        val supportedFiles = response.files.mapNotNull { file ->
            val lowerName = file.name.lowercase()
            val ext = lowerName.substringAfterLast('.', "")
            if (ext !in setOf("flac", "mp3", "m4a", "ogg", "opus", "wav")) {
                return@mapNotNull null
            }
            val (badge, rank) = classifyArchiveQuality(ext, file.format, file.bitrate)
            val encodedPath = file.name.split("/").joinToString("/") { segment ->
                URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
            }
            val downloadUrl = "https://archive.org/download/$identifier/$encodedPath"
            ArchiveAudioFile(
                fileName = file.name,
                title = file.title?.takeIf { it.isNotBlank() }
                    ?: file.name.substringAfterLast('/').substringBeforeLast('.'),
                format = file.format ?: ext.uppercase(),
                qualityBadge = badge,
                qualityRank = rank,
                sizeBytes = file.size?.toLongOrNull() ?: 0L,
                durationSeconds = RssFeedParser.parseDurationSeconds(file.length.orEmpty()),
                downloadUrl = downloadUrl,
                bitrateKbps = file.bitrate
            )
        }.sortedWith(compareByDescending<ArchiveAudioFile> { it.qualityRank }.thenBy { it.fileName })

        ArchiveItemDetail(
            identifier = identifier,
            title = title,
            creator = creator,
            description = description,
            licenseUrl = licenseUrl,
            artworkUrl = "https://archive.org/services/img/$identifier",
            audioFiles = supportedFiles
        )
    }

    suspend fun searchPodcasts(query: String): Result<List<PodcastSearchItem>> = runCatching {
        val term = query.trim().ifBlank { "science technology music history" }
        val response = itunesPodcastApi.searchPodcasts(term = term, limit = 25)
        response.results.mapNotNull { dto ->
            val feedUrl = dto.feedUrl?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            PodcastSearchItem(
                id = dto.collectionId,
                title = dto.collectionName ?: "Podcast",
                author = dto.artistName ?: "Independent Publisher",
                feedUrl = feedUrl,
                artworkUrl = dto.artworkUrl600 ?: dto.artworkUrl100,
                genre = dto.primaryGenreName ?: "Podcast",
                episodeCount = dto.trackCount ?: 0
            )
        }
    }

    suspend fun loadRssFeed(feedUrl: String): Result<PodcastFeedDetail> = runCatching {
        rssFeedParser.fetchAndParse(feedUrl)
    }

    fun observeIsSubscribed(feedUrl: String): Flow<Boolean> = dao.observeIsSubscribed(feedUrl)

    suspend fun toggleSubscribe(feed: PodcastFeedDetail, subscribe: Boolean) {
        if (subscribe) {
            dao.upsertFeed(
                SubscribedFeedEntity(
                    feedUrl = feed.feedUrl,
                    title = feed.title,
                    author = feed.author,
                    description = feed.description,
                    artworkUrl = feed.artworkUrl
                )
            )
        } else {
            dao.deleteFeed(feed.feedUrl)
        }
    }

    suspend fun removeSubscription(feedUrl: String) {
        dao.deleteFeed(feedUrl)
    }

    fun downloadArchiveFile(item: ArchiveItemDetail, file: ArchiveAudioFile) {
        val trackId = archiveTrackId(item.identifier, file.fileName)
        downloadManager.startDownload(
            trackId = trackId,
            title = file.title,
            artistOrShow = item.creator,
            sourceType = "ARCHIVE",
            sourceId = item.identifier,
            remoteUrl = file.downloadUrl,
            artworkUrl = item.artworkUrl,
            formatLabel = file.qualityBadge,
            expectedSizeBytes = file.sizeBytes,
            durationSeconds = file.durationSeconds
        )
    }

    fun downloadPodcastEpisode(feed: PodcastFeedDetail, episode: PodcastEpisode) {
        downloadManager.startDownload(
            trackId = episode.id,
            title = episode.title,
            artistOrShow = feed.title,
            sourceType = "PODCAST",
            sourceId = feed.feedUrl,
            remoteUrl = episode.audioUrl,
            artworkUrl = episode.artworkUrl ?: feed.artworkUrl,
            formatLabel = episode.formatLabel,
            expectedSizeBytes = episode.sizeBytes,
            durationSeconds = episode.durationSeconds
        )
    }

    fun cancelDownload(trackId: String) {
        downloadManager.cancelOrDismissDownload(trackId)
    }

    suspend fun deleteDownloadedTrack(track: DownloadedTrackEntity) {
        downloadManager.deleteDownloadedTrack(track)
    }

    suspend fun exportToDeviceMusic(track: DownloadedTrackEntity): Result<String> {
        return downloadManager.exportToDeviceMusic(track)
    }

    suspend fun savePlaybackPosition(trackId: String, positionMs: Long) {
        dao.updatePlaybackPosition(trackId, positionMs)
    }

    companion object {
        fun archiveTrackId(identifier: String, fileName: String): String {
            return "arch_${RssFeedParser.sha1Short("$identifier/$fileName")}"
        }

        fun classifyArchiveQuality(
            ext: String,
            formatField: String?,
            bitrate: String?
        ): Pair<String, Int> {
            val lowerFormat = formatField?.lowercase().orEmpty()
            val bitrateNum = bitrate?.toDoubleOrNull()?.toInt()
            return when (ext.lowercase()) {
                "flac" -> "FLAC Lossless" to 100
                "wav" -> "WAV Lossless" to 95
                "m4a" -> {
                    val label = if (bitrateNum != null && bitrateNum > 0) "M4A ${bitrateNum}k" else "M4A AAC"
                    label to 85
                }
                "mp3" -> {
                    val label = when {
                        bitrateNum != null && bitrateNum >= 256 -> "MP3 ${bitrateNum}k"
                        lowerFormat.contains("vbr") -> "VBR MP3"
                        bitrateNum != null && bitrateNum > 0 -> "MP3 ${bitrateNum}k"
                        else -> "MP3 High"
                    }
                    val rank = if (bitrateNum != null && bitrateNum >= 256) 90 else 80
                    label to rank
                }
                "opus" -> "OPUS High" to 75
                "ogg" -> "OGG Vorbis" to 70
                else -> ext.uppercase() to 50
            }
        }
    }
}
