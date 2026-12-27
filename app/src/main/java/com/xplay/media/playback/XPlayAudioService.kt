package com.xplay.media.playback

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.xplay.media.MainActivity
import com.xplay.media.XPlayApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persisted queue item used by both XPlayAudioService (onPlaybackResumption)
 * and AudioPlaybackController (cold-start restore).
 */
data class SavedAudioQueueEntry(
    val uri: String,
    val mediaId: String,
    val title: String,
    val artist: String,
    val artUri: String?,
) {
    fun toMediaItem(): MediaItem =
        MediaItem.Builder()
            .setMediaId(mediaId.ifBlank { uri })
            .setUri(Uri.parse(uri))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title.ifBlank { "Audio" })
                    .setArtist(artist)
                    .setArtworkUri(artUri?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) })
                    .build(),
            )
            .build()
}

data class SavedAudioSession(
    val entries: List<SavedAudioQueueEntry>,
    val startIndex: Int,
    val startPositionMs: Long,
)

internal object SavedAudioQueueCodec {
    private const val MAX_ITEMS = 25

    fun encode(entries: List<SavedAudioQueueEntry>): String {
        val arr = JSONArray()
        entries.take(MAX_ITEMS).forEach { entry ->
            arr.put(
                JSONObject().apply {
                    put("uri", entry.uri)
                    put("mediaId", entry.mediaId)
                    put("title", entry.title)
                    put("artist", entry.artist)
                    put("artUri", entry.artUri ?: "")
                },
            )
        }
        return arr.toString()
    }

    fun decode(json: String): List<SavedAudioQueueEntry> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val uri = obj.optString("uri").trim()
                    if (uri.isEmpty() || uri.contains("vault_play")) continue
                    add(
                        SavedAudioQueueEntry(
                            uri = uri,
                            mediaId = obj.optString("mediaId"),
                            title = obj.optString("title"),
                            artist = obj.optString("artist"),
                            artUri = obj.optString("artUri").takeIf { it.isNotBlank() },
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun loadSavedSession(app: XPlayApp): SavedAudioSession? {
        val prefs = app.mediaRepository.userPrefs.first() ?: return null
        val lastUri = prefs.lastMusicUri?.takeIf {
            it.isNotBlank() && !it.contains("vault_play")
        }
        val savedQueue = decode(prefs.lastMusicQueueJson)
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
        if (entries.isEmpty()) return null
        val byIndex = prefs.lastMusicIndex.takeIf { it in entries.indices }
        val byUri = lastUri?.let { target -> entries.indexOfFirst { it.uri == target }.takeIf { it >= 0 } }
        val startIndex = when {
            byIndex != null && (lastUri == null || entries[byIndex].uri == lastUri) -> byIndex
            byUri != null -> byUri
            byIndex != null -> byIndex
            else -> 0
        }
        return SavedAudioSession(
            entries = entries,
            startIndex = startIndex,
            startPositionMs = prefs.lastMusicPositionMs.coerceAtLeast(0L),
        )
    }
}

private data class AudioSnapshot(
    val uri: String,
    val mediaId: String,
    val title: String,
    val artist: String,
    val artUri: String?,
    val positionMs: Long,
    val relativeIndex: Int,
    val queueJson: String,
)

/**
 * Foreground Media3 MediaSessionService powering background Music & Video-as-Audio playback.
 * - Single source of truth for audio focus, becoming-noisy auto-pause, and notifications.
 * - ForwardingPlayer ensures notification Play always calls prepare() when IDLE/ENDED
 *   and reloads persisted queue if empty (fixes 1s Play -> Pause revert).
 * - Persists last played track, index, queue, and exact timestamp every 3s, on transition,
 *   pause, seek, task removal, and destroy for instant cold-start restore.
 */
@OptIn(UnstableApi::class)
class XPlayAudioService : MediaSessionService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var snapshotLoopJob: Job? = null
    private var player: ExoPlayer? = null
    private var mediaSession: MediaSession? = null
    private var isRestoringSaved = false

    override fun onCreate() {
        super.onCreate()
        val app = application as XPlayApp

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val exoPlayer = ExoPlayer.Builder(
            this,
            XPlayRenderersFactory.create(this, decoderMode = "FFMPEG"),
        )
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setSeekBackIncrementMs(10_000L)
            .setSeekForwardIncrementMs(10_000L)
            .build()

        exoPlayer.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    SleepTimerManager.onTrackEnded()
                    persistSnapshot(exoPlayer)
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    startSnapshotLoop(exoPlayer)
                } else {
                    stopSnapshotLoop()
                    persistSnapshot(exoPlayer)
                }
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK ||
                    reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT
                ) {
                    persistSnapshot(exoPlayer)
                }
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                app.equalizerManager.attachToSession(audioSessionId)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    if (SleepTimerManager.onTrackEnded()) {
                        exoPlayer.pause()
                    }
                }
                persistSnapshot(exoPlayer)
            }

            override fun onPlayerError(error: PlaybackException) {
                // Keep service alive cleanly; avoid tight retry loops on deleted/corrupt files
                stopSnapshotLoop()
                exoPlayer.pause()
            }
        })

        // Attach EQ immediately if session ID already assigned
        if (exoPlayer.audioSessionId > 0) {
            app.equalizerManager.attachToSession(exoPlayer.audioSessionId)
        }

        // Reactively honor pauseOnHeadphoneUnplug and skipSilenceEnabled from Room UserPrefs
        serviceScope.launch {
            app.mediaRepository.userPrefs.collectLatest { prefs ->
                exoPlayer.setHandleAudioBecomingNoisy(prefs?.pauseOnHeadphoneUnplug ?: true)
                exoPlayer.skipSilenceEnabled = prefs?.skipSilenceEnabled ?: false
            }
        }

        SleepTimerManager.attachExpireCallback {
            exoPlayer.pause()
            persistSnapshot(exoPlayer)
        }

        // ForwardingPlayer guarantees notification/headset Play prepares IDLE/ENDED players
        // and reloads the saved session if mediaItemCount == 0.
        val sessionPlayer = object : ForwardingPlayer(exoPlayer) {
            override fun play() {
                when {
                    exoPlayer.mediaItemCount == 0 -> {
                        if (!isRestoringSaved) {
                            isRestoringSaved = true
                            serviceScope.launch {
                                try {
                                    val saved = withContext(Dispatchers.IO) {
                                        SavedAudioQueueCodec.loadSavedSession(app)
                                    }
                                    if (saved != null && exoPlayer.mediaItemCount == 0) {
                                        exoPlayer.setMediaItems(
                                            saved.entries.map { it.toMediaItem() },
                                            saved.startIndex,
                                            saved.startPositionMs,
                                        )
                                        exoPlayer.prepare()
                                        exoPlayer.playWhenReady = true
                                    }
                                } finally {
                                    isRestoringSaved = false
                                }
                            }
                        }
                    }
                    exoPlayer.playbackState == Player.STATE_ENDED -> {
                        exoPlayer.seekTo(0L)
                        exoPlayer.prepare()
                        super.play()
                    }
                    exoPlayer.playbackState == Player.STATE_IDLE -> {
                        exoPlayer.prepare()
                        super.play()
                    }
                    else -> {
                        super.play()
                    }
                }
            }
        }

        val sessionIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val immutableFlag = PendingIntent.FLAG_IMMUTABLE
        val pendingIntent = PendingIntent.getActivity(
            this,
            1001,
            sessionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or immutableFlag,
        )

        val callback = object : MediaSession.Callback {
            override fun onPlaybackResumption(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo,
            ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                val future = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
                serviceScope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            val saved = SavedAudioQueueCodec.loadSavedSession(app)
                                ?: throw IllegalStateException("No saved playback session to resume")
                            MediaSession.MediaItemsWithStartPosition(
                                saved.entries.map { it.toMediaItem() },
                                saved.startIndex,
                                saved.startPositionMs,
                            )
                        }
                    }
                    result.onSuccess { future.set(it) }
                        .onFailure { future.setException(it) }
                }
                return future
            }
        }

        val session = MediaSession.Builder(this, sessionPlayer)
            .setSessionActivity(pendingIntent)
            .setCallback(callback)
            .build()

        player = exoPlayer
        mediaSession = session
    }

    private fun startSnapshotLoop(exoPlayer: ExoPlayer) {
        if (snapshotLoopJob?.isActive == true) return
        snapshotLoopJob = serviceScope.launch {
            while (true) {
                delay(3_000L)
                if (exoPlayer.isPlaying) {
                    persistSnapshot(exoPlayer)
                }
            }
        }
    }

    private fun stopSnapshotLoop() {
        snapshotLoopJob?.cancel()
        snapshotLoopJob = null
    }

    private fun captureSnapshot(exoPlayer: ExoPlayer): AudioSnapshot? {
        val currentItem = exoPlayer.currentMediaItem ?: return null
        val currentUri = currentItem.localConfiguration?.uri?.toString() ?: return null
        // Never persist temporary decrypted Private Vault files
        if (currentUri.contains("vault_play")) return null

        val meta = currentItem.mediaMetadata
        val positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
        val currentIndex = exoPlayer.currentMediaItemIndex.coerceAtLeast(0)
        val totalCount = exoPlayer.mediaItemCount
        val windowStart = (currentIndex - 10).coerceAtLeast(0)
        val windowEnd = (windowStart + 25).coerceAtMost(totalCount)
        var relativeIndex = 0
        val queueEntries = buildList {
            for (i in windowStart until windowEnd) {
                val item = exoPlayer.getMediaItemAt(i)
                val itemUri = item.localConfiguration?.uri?.toString() ?: continue
                if (itemUri.contains("vault_play")) continue
                if (i == currentIndex) relativeIndex = size
                val md = item.mediaMetadata
                add(
                    SavedAudioQueueEntry(
                        uri = itemUri,
                        mediaId = item.mediaId,
                        title = md.title?.toString().orEmpty(),
                        artist = md.artist?.toString().orEmpty(),
                        artUri = md.artworkUri?.toString(),
                    ),
                )
            }
        }
        return AudioSnapshot(
            uri = currentUri,
            mediaId = currentItem.mediaId,
            title = meta.title?.toString().orEmpty(),
            artist = meta.artist?.toString().orEmpty(),
            artUri = meta.artworkUri?.toString(),
            positionMs = positionMs,
            relativeIndex = relativeIndex.coerceAtLeast(0),
            queueJson = SavedAudioQueueCodec.encode(queueEntries),
        )
    }

    private fun persistSnapshot(exoPlayer: ExoPlayer) {
        val snapshot = captureSnapshot(exoPlayer) ?: return
        val app = application as XPlayApp
        persistScope.launch {
            runCatching {
                app.mediaRepository.updatePrefs { prefs ->
                    prefs.copy(
                        lastMusicUri = snapshot.uri,
                        lastMusicMediaId = snapshot.mediaId,
                        lastMusicTitle = snapshot.title,
                        lastMusicArtist = snapshot.artist,
                        lastMusicArtUri = snapshot.artUri,
                        lastMusicPositionMs = snapshot.positionMs,
                        lastMusicIndex = snapshot.relativeIndex,
                        lastMusicQueueJson = snapshot.queueJson,
                    )
                }
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val currentPlayer = player
        if (currentPlayer != null && currentPlayer.mediaItemCount > 0) {
            persistSnapshot(currentPlayer)
        }
        if (currentPlayer == null || !currentPlayer.playWhenReady || currentPlayer.mediaItemCount == 0) {
            pauseAllPlayersAndStopSelf()
        }
    }

    override fun onDestroy() {
        player?.let { persistSnapshot(it) }
        stopSnapshotLoop()
        SleepTimerManager.attachExpireCallback(null)
        serviceScope.cancel()
        (application as XPlayApp).equalizerManager.release()
        mediaSession?.release()
        player?.release()
        mediaSession = null
        player = null
        super.onDestroy()
    }
}
