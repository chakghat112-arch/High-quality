package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.DownloadedTrackEntity
import com.example.data.model.DownloadTaskState
import com.example.data.model.PodcastEpisode
import com.example.data.model.PodcastFeedDetail
import com.example.player.PlaybackUiState
import com.example.ui.ResourceState
import com.example.ui.components.AnimatedEqualizerBars
import com.example.ui.components.CoverArtwork
import com.example.ui.components.DownloadActionWidget
import com.example.ui.components.LoadingStateBox
import com.example.ui.components.QualityBadge
import com.example.ui.components.StateErrorCard
import com.example.util.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PodcastDetailScreen(
    feedState: ResourceState<PodcastFeedDetail>,
    isSubscribed: Boolean,
    downloadedTracks: List<DownloadedTrackEntity>,
    activeDownloads: Map<String, DownloadTaskState>,
    playbackState: PlaybackUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onToggleSubscribe: (PodcastFeedDetail, Boolean) -> Unit,
    onPlayEpisode: (PodcastFeedDetail, PodcastEpisode) -> Unit,
    onTogglePlayPause: () -> Unit,
    onDownloadEpisode: (PodcastFeedDetail, PodcastEpisode) -> Unit,
    onCancelDownload: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val downloadedIds = remember(downloadedTracks) {
        downloadedTracks.map { it.id }.toSet()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = (feedState as? ResourceState.Success)?.data?.title ?: "Podcast Feed",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("podcast_detail_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (feedState) {
                is ResourceState.Loading -> LoadingStateBox()
                is ResourceState.Error -> {
                    StateErrorCard(
                        message = feedState.message,
                        onRetry = onRetry,
                        modifier = Modifier.padding(16.dp)
                    )
                }
                is ResourceState.Success -> {
                    val feed = feedState.data
                    LazyColumn(
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = 112.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 840.dp)
                    ) {
                        item {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                CoverArtwork(
                                    artworkUrl = feed.artworkUrl,
                                    modifier = Modifier.size(104.dp),
                                    cornerRadius = 18.dp
                                )
                                Spacer(modifier = Modifier.width(16.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = feed.title,
                                        style = MaterialTheme.typography.headlineSmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = feed.author,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    if (isSubscribed) {
                                        FilledTonalButton(
                                            onClick = { onToggleSubscribe(feed, false) },
                                            modifier = Modifier.testTag("subscribe_toggle_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.BookmarkAdded,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(stringResource(R.string.action_subscribed))
                                        }
                                    } else {
                                        Button(
                                            onClick = { onToggleSubscribe(feed, true) },
                                            modifier = Modifier.testTag("subscribe_toggle_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.BookmarkAdd,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(stringResource(R.string.action_subscribe))
                                        }
                                    }
                                }
                            }
                        }

                        if (feed.description.isNotBlank()) {
                            item {
                                Text(
                                    text = feed.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        item {
                            Text(
                                text = "Episodes (${feed.episodes.size})",
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }

                        if (feed.episodes.isEmpty()) {
                            item {
                                Text(
                                    text = "No audio episodes found in this RSS feed.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            items(feed.episodes, key = { it.id }) { episode ->
                                val isDownloaded = episode.id in downloadedIds
                                val downloadState = activeDownloads[episode.id]
                                val isCurrent = playbackState.currentTrack?.id == episode.id
                                val isPlaying = isCurrent && playbackState.isPlaying

                                PodcastEpisodeRow(
                                    episode = episode,
                                    isDownloaded = isDownloaded,
                                    downloadState = downloadState,
                                    isCurrent = isCurrent,
                                    isPlaying = isPlaying,
                                    onPlay = {
                                        if (isCurrent) onTogglePlayPause() else onPlayEpisode(feed, episode)
                                    },
                                    onDownload = { onDownloadEpisode(feed, episode) },
                                    onCancelDownload = { onCancelDownload(episode.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PodcastEpisodeRow(
    episode: PodcastEpisode,
    isDownloaded: Boolean,
    downloadState: DownloadTaskState?,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit
) {
    ElevatedCard(
        onClick = onPlay,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("podcast_episode_${episode.id}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(12.dp)
        ) {
            FilledIconButton(
                onClick = onPlay,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = if (isCurrent) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = if (isCurrent) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("play_episode_${episode.id}")
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(R.string.cd_play_pause)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isCurrent) {
                        AnimatedEqualizerBars(isPlaying = isPlaying)
                    }
                    Text(
                        text = episode.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (episode.description.isNotBlank()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = episode.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    QualityBadge(label = episode.formatLabel, isOffline = isDownloaded)
                    if (episode.pubDate.isNotBlank()) {
                        Text(
                            text = episode.pubDate,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (episode.durationSeconds > 0L) {
                        Text(
                            text = Formatters.formatDuration(episode.durationSeconds),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (episode.sizeBytes > 0L) {
                        Text(
                            text = Formatters.formatBytes(episode.sizeBytes),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            DownloadActionWidget(
                isDownloaded = isDownloaded,
                downloadState = downloadState,
                onDownloadClick = onDownload,
                onCancelClick = onCancelDownload,
                testTagPrefix = "episode_${episode.id}"
            )
        }
    }
}
