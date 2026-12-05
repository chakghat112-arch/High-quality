package com.example.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.DownloadedTrackEntity
import com.example.data.local.SubscribedFeedEntity
import com.example.data.model.ArchiveAudioFile
import com.example.data.model.ArchiveItemDetail
import com.example.data.model.ArchiveItemSummary
import com.example.data.model.DownloadTaskState
import com.example.data.model.PlayableTrack
import com.example.data.model.PodcastEpisode
import com.example.data.model.PodcastFeedDetail
import com.example.data.model.PodcastSearchItem
import com.example.data.repository.ArchiveCollectionFilter
import com.example.data.repository.CuratedPodcastPreset
import com.example.data.repository.OpenWaveRepository
import com.example.player.PlaybackUiState
import com.example.player.PlayerController
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

sealed interface ResourceState<out T> {
    data object Loading : ResourceState<Nothing>
    data class Success<T>(val data: T) : ResourceState<T>
    data class Error(val message: String) : ResourceState<Nothing>
}

enum class DiscoverSource {
    ARCHIVE,
    PODCASTS
}

data class DiscoverUiState(
    val source: DiscoverSource = DiscoverSource.ARCHIVE,
    val query: String = "",
    val selectedArchiveFilter: ArchiveCollectionFilter = ArchiveCollectionFilter.CC_MUSIC,
    val archiveItems: ResourceState<List<ArchiveItemSummary>> = ResourceState.Loading,
    val podcastItems: ResourceState<List<PodcastSearchItem>> = ResourceState.Loading
)

class OpenWaveViewModel(
    private val repository: OpenWaveRepository,
    val playerController: PlayerController
) : ViewModel() {

    private val _discoverState = MutableStateFlow(DiscoverUiState())
    val discoverState: StateFlow<DiscoverUiState> = _discoverState.asStateFlow()

    private val _archiveDetailState =
        MutableStateFlow<ResourceState<ArchiveItemDetail>>(ResourceState.Loading)
    val archiveDetailState: StateFlow<ResourceState<ArchiveItemDetail>> =
        _archiveDetailState.asStateFlow()

    private val _podcastDetailState =
        MutableStateFlow<ResourceState<PodcastFeedDetail>>(ResourceState.Loading)
    val podcastDetailState: StateFlow<ResourceState<PodcastFeedDetail>> =
        _podcastDetailState.asStateFlow()

    private val _isDarkTheme = MutableStateFlow(true)
    val isDarkTheme: StateFlow<Boolean> = _isDarkTheme.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    val curatedPodcasts: List<CuratedPodcastPreset> = repository.curatedOpenPodcasts

    val downloadedTracks: StateFlow<List<DownloadedTrackEntity>> =
        repository.downloadedTracks.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val totalStorageBytes: StateFlow<Long> =
        repository.totalStorageBytes.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 0L
        )

    val subscribedFeeds: StateFlow<List<SubscribedFeedEntity>> =
        repository.subscribedFeeds.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val activeDownloads: StateFlow<Map<String, DownloadTaskState>> = repository.activeDownloads
    val playbackState: StateFlow<PlaybackUiState> = playerController.state

    private var lastLoadedArchiveId: String? = null
    private var lastLoadedFeedUrl: String? = null

    init {
        playerController.connect()
        loadArchiveResults()
        loadPodcastResults()
    }

    fun toggleTheme() {
        _isDarkTheme.update { !it }
    }

    fun selectDiscoverSource(source: DiscoverSource) {
        _discoverState.update { it.copy(source = source) }
    }

    fun updateSearchQuery(query: String) {
        _discoverState.update { it.copy(query = query) }
    }

    fun submitSearch() {
        when (_discoverState.value.source) {
            DiscoverSource.ARCHIVE -> loadArchiveResults()
            DiscoverSource.PODCASTS -> loadPodcastResults()
        }
    }

    fun selectArchiveFilter(filter: ArchiveCollectionFilter) {
        _discoverState.update { it.copy(selectedArchiveFilter = filter) }
        loadArchiveResults()
    }

    fun loadArchiveResults() {
        val current = _discoverState.value
        _discoverState.update { it.copy(archiveItems = ResourceState.Loading) }
        viewModelScope.launch {
            repository.searchArchiveAudio(current.query, current.selectedArchiveFilter)
                .onSuccess { items ->
                    _discoverState.update { it.copy(archiveItems = ResourceState.Success(items)) }
                }
                .onFailure { err ->
                    _discoverState.update {
                        it.copy(
                            archiveItems = ResourceState.Error(
                                err.localizedMessage ?: "Unable to reach Internet Archive"
                            )
                        )
                    }
                }
        }
    }

    fun loadPodcastResults() {
        val query = _discoverState.value.query
        _discoverState.update { it.copy(podcastItems = ResourceState.Loading) }
        viewModelScope.launch {
            repository.searchPodcasts(query)
                .onSuccess { items ->
                    _discoverState.update { it.copy(podcastItems = ResourceState.Success(items)) }
                }
                .onFailure { err ->
                    _discoverState.update {
                        it.copy(
                            podcastItems = ResourceState.Error(
                                err.localizedMessage ?: "Unable to search podcast directory"
                            )
                        )
                    }
                }
        }
    }

    fun loadArchiveDetail(identifier: String, forceRefresh: Boolean = false) {
        if (!forceRefresh && lastLoadedArchiveId == identifier &&
            _archiveDetailState.value is ResourceState.Success
        ) {
            return
        }
        lastLoadedArchiveId = identifier
        _archiveDetailState.value = ResourceState.Loading
        viewModelScope.launch {
            repository.getArchiveItemDetail(identifier)
                .onSuccess { detail ->
                    _archiveDetailState.value = ResourceState.Success(detail)
                }
                .onFailure { err ->
                    _archiveDetailState.value = ResourceState.Error(
                        err.localizedMessage ?: "Could not load audio files"
                    )
                }
        }
    }

    fun loadPodcastFeed(feedUrl: String, forceRefresh: Boolean = false) {
        if (!forceRefresh && lastLoadedFeedUrl == feedUrl &&
            _podcastDetailState.value is ResourceState.Success
        ) {
            return
        }
        lastLoadedFeedUrl = feedUrl
        _podcastDetailState.value = ResourceState.Loading
        viewModelScope.launch {
            repository.loadRssFeed(feedUrl)
                .onSuccess { feed ->
                    _podcastDetailState.value = ResourceState.Success(feed)
                }
                .onFailure { err ->
                    _podcastDetailState.value = ResourceState.Error(
                        err.localizedMessage ?: "Failed to parse podcast RSS feed"
                    )
                }
        }
    }

    fun isSubscribed(feedUrl: String) = repository.observeIsSubscribed(feedUrl)

    fun toggleSubscribe(feed: PodcastFeedDetail, subscribe: Boolean) {
        viewModelScope.launch {
            repository.toggleSubscribe(feed, subscribe)
            _snackbarEvents.tryEmit(
                if (subscribe) "Subscribed to ${feed.title}" else "Unsubscribed from ${feed.title}"
            )
        }
    }

    fun removeSubscription(feedUrl: String) {
        viewModelScope.launch {
            repository.removeSubscription(feedUrl)
        }
    }

    fun downloadArchiveFile(item: ArchiveItemDetail, file: ArchiveAudioFile) {
        repository.downloadArchiveFile(item, file)
        _snackbarEvents.tryEmit("Downloading ${file.title} (${file.qualityBadge})")
    }

    fun downloadPodcastEpisode(feed: PodcastFeedDetail, episode: PodcastEpisode) {
        repository.downloadPodcastEpisode(feed, episode)
        _snackbarEvents.tryEmit("Downloading ${episode.title}")
    }

    fun cancelDownload(trackId: String) {
        repository.cancelDownload(trackId)
    }

    fun playArchiveFile(item: ArchiveItemDetail, file: ArchiveAudioFile) {
        val trackId = OpenWaveRepository.archiveTrackId(item.identifier, file.fileName)
        val offlineMatch = downloadedTracks.value.firstOrNull { it.id == trackId }
        if (offlineMatch != null && File(offlineMatch.localPath).exists()) {
            playOfflineTrack(offlineMatch)
        } else {
            playerController.playTrack(
                PlayableTrack(
                    id = trackId,
                    title = file.title,
                    artistOrShow = item.creator,
                    artworkUrl = item.artworkUrl,
                    mediaUri = file.downloadUrl,
                    isOffline = false,
                    formatLabel = file.qualityBadge,
                    durationSeconds = file.durationSeconds
                )
            )
        }
    }

    fun playPodcastEpisode(feed: PodcastFeedDetail, episode: PodcastEpisode) {
        val offlineMatch = downloadedTracks.value.firstOrNull { it.id == episode.id }
        if (offlineMatch != null && File(offlineMatch.localPath).exists()) {
            playOfflineTrack(offlineMatch)
        } else {
            playerController.playTrack(
                PlayableTrack(
                    id = episode.id,
                    title = episode.title,
                    artistOrShow = feed.title,
                    artworkUrl = episode.artworkUrl ?: feed.artworkUrl,
                    mediaUri = episode.audioUrl,
                    isOffline = false,
                    formatLabel = episode.formatLabel,
                    durationSeconds = episode.durationSeconds
                )
            )
        }
    }

    fun playOfflineTrack(track: DownloadedTrackEntity) {
        val file = File(track.localPath)
        if (!file.exists()) {
            _snackbarEvents.tryEmit("Local file missing. Try downloading again.")
            return
        }
        playerController.playTrack(
            PlayableTrack(
                id = track.id,
                title = track.title,
                artistOrShow = track.artistOrShow,
                artworkUrl = track.artworkUrl,
                mediaUri = Uri.fromFile(file).toString(),
                isOffline = true,
                formatLabel = track.formatLabel,
                durationSeconds = track.durationSeconds,
                startPositionMs = track.lastPositionMs
            )
        )
    }

    fun deleteTrack(track: DownloadedTrackEntity) {
        viewModelScope.launch {
            repository.deleteDownloadedTrack(track)
            _snackbarEvents.tryEmit("Removed ${track.title} from offline library")
        }
    }

    fun exportTrackToMusic(track: DownloadedTrackEntity) {
        viewModelScope.launch {
            repository.exportToDeviceMusic(track)
                .onSuccess { message -> _snackbarEvents.tryEmit(message) }
                .onFailure { err ->
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "Export failed")
                }
        }
    }

    override fun onCleared() {
        playerController.release()
        super.onCleared()
    }

    class Factory(
        private val repository: OpenWaveRepository,
        private val playerController: PlayerController
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return OpenWaveViewModel(repository, playerController) as T
        }
    }
}
