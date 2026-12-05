package com.example.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.model.PlayableTrack
import com.example.data.repository.OpenWaveRepository
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlaybackUiState(
    val currentTrack: PlayableTrack? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val sleepTimerMinutesLeft: Int? = null,
    val errorMessage: String? = null
)

class PlayerController(
    private val context: Context,
    private val repository: OpenWaveRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var pendingTrack: PlayableTrack? = null

    private var progressJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var lastSavedPosTick = 0L

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) {
                startProgressLoop()
            } else {
                saveCurrentTrackPosition()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val buffering = playbackState == Player.STATE_BUFFERING
            val controller = mediaController
            val duration = controller?.duration?.takeIf { it > 0L }
                ?: (_state.value.currentTrack?.durationSeconds?.times(1000L) ?: 0L)
            _state.update {
                it.copy(
                    isBuffering = buffering,
                    durationMs = duration,
                    errorMessage = if (playbackState == Player.STATE_READY) null else it.errorMessage
                )
            }
            if (playbackState == Player.STATE_ENDED) {
                _state.update { it.copy(isPlaying = false, positionMs = 0L) }
                saveCurrentTrackPosition(forceZero = true)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = error.localizedMessage ?: "Audio playback failed"
                )
            }
        }
    }

    fun connect() {
        if (controllerFuture != null) return
        val token = SessionToken(context, ComponentName(context, OpenWavePlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                try {
                    val controller = future.get()
                    mediaController = controller
                    controller.addListener(playerListener)
                    pendingTrack?.let { track ->
                        pendingTrack = null
                        startTrackOnController(controller, track)
                    }
                } catch (e: Exception) {
                    _state.update {
                        it.copy(errorMessage = e.localizedMessage ?: "Failed to connect audio service")
                    }
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    fun playTrack(track: PlayableTrack) {
        _state.update {
            it.copy(
                currentTrack = track,
                isBuffering = true,
                positionMs = track.startPositionMs,
                durationMs = track.durationSeconds * 1000L,
                errorMessage = null
            )
        }
        val controller = mediaController
        if (controller == null) {
            pendingTrack = track
            connect()
        } else {
            startTrackOnController(controller, track)
        }
    }

    private fun startTrackOnController(controller: MediaController, track: PlayableTrack) {
        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artistOrShow)
            .apply {
                track.artworkUrl?.let { setArtworkUri(Uri.parse(it)) }
            }
            .build()

        val mediaItem = MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(track.mediaUri)
            .setMediaMetadata(metadata)
            .build()

        controller.setMediaItem(mediaItem)
        if (track.startPositionMs > 0L) {
            controller.seekTo(track.startPositionMs)
        }
        controller.playbackParameters = PlaybackParameters(_state.value.playbackSpeed)
        controller.prepare()
        controller.play()
        startProgressLoop()
    }

    fun togglePlayPause() {
        val controller = mediaController ?: return
        if (controller.isPlaying) {
            controller.pause()
        } else {
            if (controller.playbackState == Player.STATE_ENDED) {
                controller.seekTo(0L)
            }
            controller.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val controller = mediaController ?: return
        val clamped = positionMs.coerceAtLeast(0L)
        controller.seekTo(clamped)
        _state.update { it.copy(positionMs = clamped) }
    }

    fun skipBy(deltaMs: Long) {
        val controller = mediaController ?: return
        val duration = controller.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
        val target = (controller.currentPosition + deltaMs).coerceIn(0L, duration)
        seekTo(target)
    }

    fun setSpeed(speed: Float) {
        _state.update { it.copy(playbackSpeed = speed) }
        mediaController?.playbackParameters = PlaybackParameters(speed)
    }

    fun setSleepTimer(minutes: Int?) {
        sleepTimerJob?.cancel()
        if (minutes == null || minutes <= 0) {
            _state.update { it.copy(sleepTimerMinutesLeft = null) }
            return
        }
        _state.update { it.copy(sleepTimerMinutesLeft = minutes) }
        sleepTimerJob = scope.launch {
            var remaining = minutes
            while (remaining > 0 && isActive) {
                delay(60_000L)
                remaining -= 1
                _state.update { it.copy(sleepTimerMinutesLeft = if (remaining > 0) remaining else null) }
            }
            if (isActive) {
                mediaController?.pause()
            }
        }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                val controller = mediaController
                if (controller != null) {
                    val pos = controller.currentPosition.coerceAtLeast(0L)
                    val dur = controller.duration.takeIf { it > 0L } ?: _state.value.durationMs
                    _state.update {
                        it.copy(
                            positionMs = pos,
                            durationMs = dur,
                            isPlaying = controller.isPlaying
                        )
                    }
                    val now = System.currentTimeMillis()
                    if (controller.isPlaying && now - lastSavedPosTick >= 5000L) {
                        lastSavedPosTick = now
                        saveCurrentTrackPosition()
                    }
                }
                delay(400L)
            }
        }
    }

    private fun saveCurrentTrackPosition(forceZero: Boolean = false) {
        val track = _state.value.currentTrack ?: return
        if (!track.isOffline) return
        val pos = if (forceZero) 0L else (mediaController?.currentPosition ?: _state.value.positionMs)
        scope.launch(Dispatchers.IO) {
            repository.savePlaybackPosition(track.id, pos)
        }
    }

    fun release() {
        progressJob?.cancel()
        sleepTimerJob?.cancel()
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
    }
}
