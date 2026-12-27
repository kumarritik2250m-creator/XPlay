package com.xplay.media.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.xplay.media.XPlayApp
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class QueueEntry(
    val index: Int,
    val mediaId: String,
    val title: String,
    val artist: String,
    val artworkUri: String?,
)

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
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val playbackSpeed: Float = 1.0f,
    val currentIndex: Int = 0,
    val queue: List<QueueEntry> = emptyList(),
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

/**
 * Singleton MediaController bridge connecting XPlay UI to XPlayAudioService.
 * Supports play queue, Play Next, Repeat/Shuffle, Playback Speed, Seek, and Sleep Timer.
 */
class AudioPlaybackController(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var progressJob: Job? = null
    private var pendingAction: ((MediaController) -> Unit)? = null

    private val _state = MutableStateFlow(AudioPlaybackUiState())
    val state: StateFlow<AudioPlaybackUiState> = _state.asStateFlow()

    private val _hasActiveItem = MutableStateFlow(false)
    val hasActiveItem: StateFlow<Boolean> = _hasActiveItem.asStateFlow()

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
            if (controller?.isPlaying == true) startProgressPolling()
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            syncFromController()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            syncFromController()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            syncFromController()
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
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

    private fun AudioItem.toMediaItem(): MediaItem {
        val artworkUri = if (albumId > 0L) {
            Uri.parse("content://media/external/audio/albumart/$albumId")
        } else {
            null
        }
        return MediaItem.Builder()
            .setMediaId(mediaKey)
            .setUri(Uri.parse(contentUri))
            .setMimeType(mimeType.ifBlank { null })
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .setAlbumTitle(album)
                    .setArtworkUri(artworkUri)
                    .build(),
            )
            .build()
    }

    fun playAudioTrack(selected: AudioItem, queue: List<AudioItem>) {
        val effectiveQueue = queue.ifEmpty { listOf(selected) }
        val startIndex = effectiveQueue.indexOfFirst { it.mediaKey == selected.mediaKey }.coerceAtLeast(0)
        val mediaItems = effectiveQueue.map { it.toMediaItem() }

        ensureConnected { ctrl ->
            ctrl.setMediaItems(mediaItems, startIndex, 0L)
            ctrl.prepare()
            ctrl.play()
            syncFromController()
        }
    }

    fun playNextInQueue(track: AudioItem) {
        val mediaItem = track.toMediaItem()
        ensureConnected { ctrl ->
            if (ctrl.mediaItemCount == 0) {
                ctrl.setMediaItem(mediaItem)
                ctrl.prepare()
                ctrl.play()
            } else {
                val insertIndex = (ctrl.currentMediaItemIndex + 1).coerceAtMost(ctrl.mediaItemCount)
                ctrl.addMediaItem(insertIndex, mediaItem)
            }
            syncFromController()
        }
    }

    fun jumpToQueueIndex(index: Int) {
        controller?.let { ctrl ->
            if (index in 0 until ctrl.mediaItemCount) {
                ctrl.seekToDefaultPosition(index)
                ctrl.play()
                syncFromController()
            }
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
            if (ctrl.isPlaying) {
                ctrl.pause()
                return@ensureConnected
            }
            when {
                ctrl.mediaItemCount == 0 -> {
                    scope.launch {
                        val restored = withContext(Dispatchers.IO) {
                            runCatching {
                                val app = appContext as? XPlayApp ?: return@runCatching null
                                val prefs = app.mediaRepository.userPrefs.first() ?: return@runCatching null
                                val lastUri = prefs.lastMusicUri?.takeIf {
                                    it.isNotBlank() && !it.contains("vault_play")
                                }
                                val savedQueue = SavedAudioQueueCodec.decode(prefs.lastMusicQueueJson)
                                val entries = when {
                                    savedQueue.isNotEmpty() -> savedQueue
                                    lastUri != null -> listOf(
                                        SavedAudioQueueEntry(
                                            uri = lastUri,
                                            mediaId = prefs.lastMusicMediaId.ifBlank { lastUri },
                                            title = prefs.lastMusicTitle.ifBlank { "Audio" },
                                            artist = prefs.lastMusicArtist,
                                            artUri = prefs.lastMusicArtUri,
                                        ),
                                    )
                                    else -> emptyList()
                                }
                                if (entries.isEmpty()) return@runCatching null
                                val startIndex = if (lastUri != null) {
                                    entries.indexOfFirst { it.uri == lastUri }.coerceAtLeast(0)
                                } else {
                                    0
                                }
                                Triple(entries, startIndex, prefs.lastMusicPositionMs.coerceAtLeast(0L))
                            }.getOrNull()
                        }
                        if (restored != null) {
                            val (entries, startIndex, posMs) = restored
                            ctrl.setMediaItems(entries.map { it.toMediaItem() }, startIndex, posMs)
                            ctrl.prepare()
                            ctrl.play()
                            syncFromController()
                        }
                    }
                }
                ctrl.playbackState == Player.STATE_ENDED -> {
                    ctrl.seekTo(0L)
                    ctrl.prepare()
                    ctrl.play()
                }
                ctrl.playbackState == Player.STATE_IDLE -> {
                    ctrl.prepare()
                    ctrl.play()
                }
                else -> {
                    ctrl.play()
                }
            }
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

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 3.0f)
        controller?.playbackParameters = PlaybackParameters(clamped)
        _state.update { it.copy(playbackSpeed = clamped) }
    }

    fun toggleShuffle() {
        ensureConnected { ctrl ->
            ctrl.shuffleModeEnabled = !ctrl.shuffleModeEnabled
            syncFromController()
        }
    }

    fun toggleRepeatMode() {
        ensureConnected { ctrl ->
            ctrl.repeatMode = when (ctrl.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
            syncFromController()
        }
    }

    fun stopAndClear() {
        SleepTimerManager.cancel()
        controller?.let { ctrl ->
            ctrl.stop()
            ctrl.clearMediaItems()
        }
        stopProgressPolling()
        _state.value = AudioPlaybackUiState()
        if (_hasActiveItem.value) _hasActiveItem.value = false
    }

    fun setSleepTimer(option: SleepTimerOption) {
        SleepTimerManager.start(option)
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
            _state.value = AudioPlaybackUiState(
                isShuffleEnabled = ctrl.shuffleModeEnabled,
                repeatMode = ctrl.repeatMode,
            )
            if (_hasActiveItem.value) _hasActiveItem.value = false
            return
        }
        val queueSnapshot = buildList {
            for (i in 0 until ctrl.mediaItemCount) {
                val mi = ctrl.getMediaItemAt(i)
                val md = mi.mediaMetadata
                add(
                    QueueEntry(
                        index = i,
                        mediaId = mi.mediaId,
                        title = md.title?.toString().orEmpty().ifBlank { "Track ${i + 1}" },
                        artist = md.artist?.toString().orEmpty(),
                        artworkUri = md.artworkUri?.toString(),
                    ),
                )
            }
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
            repeatMode = ctrl.repeatMode,
            playbackSpeed = ctrl.playbackParameters.speed,
            currentIndex = ctrl.currentMediaItemIndex,
            queue = queueSnapshot,
        )
        if (!_hasActiveItem.value) _hasActiveItem.value = true
    }
}
