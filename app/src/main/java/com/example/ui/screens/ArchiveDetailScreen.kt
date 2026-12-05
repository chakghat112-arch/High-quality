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
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import com.example.data.model.ArchiveAudioFile
import com.example.data.model.ArchiveItemDetail
import com.example.data.model.DownloadTaskState
import com.example.data.repository.OpenWaveRepository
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
fun ArchiveDetailScreen(
    detailState: ResourceState<ArchiveItemDetail>,
    downloadedTracks: List<DownloadedTrackEntity>,
    activeDownloads: Map<String, DownloadTaskState>,
    playbackState: PlaybackUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPlayFile: (ArchiveItemDetail, ArchiveAudioFile) -> Unit,
    onTogglePlayPause: () -> Unit,
    onDownloadFile: (ArchiveItemDetail, ArchiveAudioFile) -> Unit,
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
                        text = (detailState as? ResourceState.Success)?.data?.title ?: "Audio Collection",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("archive_detail_back")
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
            when (detailState) {
                is ResourceState.Loading -> LoadingStateBox()
                is ResourceState.Error -> {
                    StateErrorCard(
                        message = detailState.message,
                        onRetry = onRetry,
                        modifier = Modifier.padding(16.dp)
                    )
                }
                is ResourceState.Success -> {
                    val item = detailState.data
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
                                    artworkUrl = item.artworkUrl,
                                    modifier = Modifier.size(104.dp),
                                    cornerRadius = 18.dp
                                )
                                Spacer(modifier = Modifier.width(16.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.headlineSmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = item.creator,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Surface(
                                        color = MaterialTheme.colorScheme.tertiaryContainer,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.VerifiedUser,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.tertiary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text(
                                                text = "Internet Archive Open Audio",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.tertiary
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (item.description.isNotBlank()) {
                            item {
                                Text(
                                    text = item.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        item {
                            Text(
                                text = "Available Audio Formats (${item.audioFiles.size})",
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }

                        if (item.audioFiles.isEmpty()) {
                            item {
                                Text(
                                    text = "No compatible audio files (FLAC, MP3, M4A, OGG) were found in this item.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            items(item.audioFiles, key = { it.fileName }) { audioFile ->
                                val trackId = OpenWaveRepository.archiveTrackId(
                                    item.identifier,
                                    audioFile.fileName
                                )
                                val isDownloaded = trackId in downloadedIds
                                val downloadState = activeDownloads[trackId]
                                val isCurrent = playbackState.currentTrack?.id == trackId
                                val isPlaying = isCurrent && playbackState.isPlaying

                                ArchiveAudioFileRow(
                                    file = audioFile,
                                    isDownloaded = isDownloaded,
                                    downloadState = downloadState,
                                    isCurrent = isCurrent,
                                    isPlaying = isPlaying,
                                    onPlay = {
                                        if (isCurrent) onTogglePlayPause() else onPlayFile(item, audioFile)
                                    },
                                    onDownload = { onDownloadFile(item, audioFile) },
                                    onCancelDownload = { onCancelDownload(trackId) },
                                    trackId = trackId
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
private fun ArchiveAudioFileRow(
    file: ArchiveAudioFile,
    isDownloaded: Boolean,
    downloadState: DownloadTaskState?,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    trackId: String
) {
    ElevatedCard(
        onClick = onPlay,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("archive_file_row_$trackId")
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
                    .testTag("play_archive_file_$trackId")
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
                        text = file.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    QualityBadge(label = file.qualityBadge, isOffline = isDownloaded)
                    if (file.sizeBytes > 0L) {
                        Text(
                            text = Formatters.formatBytes(file.sizeBytes),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (file.durationSeconds > 0L) {
                        Text(
                            text = Formatters.formatDuration(file.durationSeconds),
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
                testTagPrefix = "archive_$trackId"
            )
        }
    }
}
