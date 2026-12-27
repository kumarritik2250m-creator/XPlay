package com.xplay.media.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.xplay.media.data.model.AudioItem
import com.xplay.media.data.model.VideoItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AudioPlaybackUiState(
    val hasActiveItem: Boolean = false,
    val mediaId: String = "",
    val title: String = "",
    val artist: String = "",
    val artworkUri: String? = null,
    val isVideoAsAudio: Boolean = false,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
    val isShuffleEnabled: Boolean = false,
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

/**
 * Singleton MediaController bridge connecting XPlay UI (Home Headphones button,
 * Player "Play as Audio", and Music tab mini-player) to XPlayAudioService.
 */
class AudioPlaybackController(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var progressJob: Job? = null
    private var pendingAction: ((MediaController) -> Unit)? = null

    private val _state = MutableStateFlow(AudioPlaybackUiState())
    val state: StateFlow<AudioPlaybackUiState> = _state.asStateFlow()

    val sleepTimerState: StateFlow<SleepTimerState> = SleepTimerManager.state

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            syncFromController()
            if (isPlaying) startProgressPolling() else stopProgressPolling()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            syncFromController()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            syncFromController()
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            syncFromController()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            syncFromController()
        }
    }

    fun ensureConnected(onReady: ((MediaController) -> Unit)? = null) {
        val existing = controller
        if (existing != null) {
            onReady?.invoke(existing)
            return
        }
        if (onReady != null) {
            pendingAction = onReady
        }
        if (controllerFuture != null) return

        val token = SessionToken(
            appContext,
            ComponentName(appContext, XPlayAudioService::class.java),
        )
        val future = MediaController.Builder(appContext, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching {
                    val built = future.get()
                    controller = built
                    built.addListener(playerListener)
                    syncFromController()
                    if (built.isPlaying) startProgressPolling()
                    pendingAction?.invoke(built)
                    pendingAction = null
                }.onFailure {
                    controllerFuture = null
                    pendingAction = null
                }
            },
            ContextCompat.getMainExecutor(appContext),
        )
    }

    fun playAudioTrack(selected: AudioItem, queue: List<AudioItem>) {
        val effectiveQueue = queue.ifEmpty { listOf(selected) }
        val startIndex = effectiveQueue.indexOfFirst { it.mediaKey == selected.mediaKey }.coerceAtLeast(0)
        val mediaItems = effectiveQueue.map { track ->
            val artworkUri = if (track.albumId > 0L) {
                Uri.parse("content://media/external/audio/albumart/${track.albumId}")
            } else {
                null
            }
            MediaItem.Builder()
                .setMediaId(track.mediaKey)
                .setUri(Uri.parse(track.contentUri))
                .setMimeType(track.mimeType.ifBlank { null })
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(track.title)
                        .setArtist(track.artist)
                        .setAlbumTitle(track.album)
                        .setArtworkUri(artworkUri)
                        .build(),
                )
                .build()
        }

        ensureConnected { ctrl ->
            ctrl.setMediaItems(mediaItems, startIndex, 0L)
            ctrl.prepare()
            ctrl.play()
            syncFromController()
        }
    }

    fun playVideoAsAudio(video: VideoItem, startPositionMs: Long = 0L) {
        val mediaItem = MediaItem.Builder()
            .setMediaId("BG_VIDEO:${video.mediaStoreId}")
            .setUri(Uri.parse(video.contentUri))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(video.title)
                    .setArtist("${video.bucketName} · Background Audio")
                    .setArtworkUri(Uri.parse(video.contentUri))
                    .build(),
            )
            .build()

        ensureConnected { ctrl ->
            ctrl.setMediaItem(mediaItem, startPositionMs.coerceAtLeast(0L))
            ctrl.prepare()
            ctrl.play()
            syncFromController()
        }
    }

    fun togglePlayPause() {
        ensureConnected { ctrl ->
            if (ctrl.isPlaying) ctrl.pause() else ctrl.play()
        }
    }

    fun skipNext() {
        controller?.let { ctrl ->
            if (ctrl.hasNextMediaItem()) ctrl.seekToNextMediaItem()
        }
    }

    fun skipPrevious() {
        controller?.let { ctrl ->
            if (ctrl.hasPreviousMediaItem()) ctrl.seekToPreviousMediaItem() else ctrl.seekTo(0L)
        }
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs.coerceAtLeast(0L))
        _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun stopAndClear() {
        SleepTimerManager.cancel()
        controller?.let { ctrl ->
            ctrl.stop()
            ctrl.clearMediaItems()
        }
        stopProgressPolling()
        _state.value = AudioPlaybackUiState()
    }

    fun setSleepTimer(option: SleepTimerOption) {
        SleepTimerManager.start(option)
    }

    fun toggleShuffle() {
        ensureConnected { ctrl ->
            ctrl.shuffleModeEnabled = !ctrl.shuffleModeEnabled
            syncFromController()
        }
    }

    private fun startProgressPolling() {
        if (progressJob?.isActive == true) return
        progressJob = scope.launch {
            while (true) {
                syncFromController()
                delay(500L)
            }
        }
    }

    private fun stopProgressPolling() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun syncFromController() {
        val ctrl = controller ?: return
        val item = ctrl.currentMediaItem
        if (item == null || ctrl.mediaItemCount == 0) {
            _state.value = AudioPlaybackUiState(isShuffleEnabled = ctrl.shuffleModeEnabled)
            return
        }
        val meta = item.mediaMetadata
        _state.value = AudioPlaybackUiState(
            hasActiveItem = true,
            mediaId = item.mediaId,
            title = meta.title?.toString().orEmpty().ifBlank { "Playing" },
            artist = meta.artist?.toString().orEmpty(),
            artworkUri = meta.artworkUri?.toString(),
            isVideoAsAudio = item.mediaId.startsWith("BG_VIDEO:"),
            isPlaying = ctrl.isPlaying,
            positionMs = ctrl.currentPosition.coerceAtLeast(0L),
            durationMs = ctrl.duration.coerceAtLeast(0L),
            hasNext = ctrl.hasNextMediaItem(),
            hasPrevious = ctrl.hasPreviousMediaItem(),
            isShuffleEnabled = ctrl.shuffleModeEnabled,
        )
    }
}
