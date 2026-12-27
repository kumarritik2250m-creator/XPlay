package com.xplay.media.playback

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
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
import kotlinx.coroutines.NonCancellable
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
 * and AudioPlaybackController (cold-start resume).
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
}

/**
 * Foreground Media3 MediaSessionService powering background Music & Video-as-Audio playback.
 * - Single source of truth for audio focus, becoming-noisy auto-pause, and notifications.
 * - Persists last played track/queue/position to Room UserPrefs for reliable notification resumption.
 * - Attaches AudioEqualizerManager directly to the live ExoPlayer audioSessionId.
 */
@OptIn(UnstableApi::class)
class XPlayAudioService : MediaSessionService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var snapshotLoopJob: Job? = null
    private var player: ExoPlayer? = null
    private var mediaSession: MediaSession? = null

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
                            val prefs = app.mediaRepository.userPrefs.first()
                                ?: throw IllegalStateException("No saved playback session to resume")
                            val lastUri = prefs.lastMusicUri?.takeIf {
                                it.isNotBlank() && !it.contains("vault_play")
                            }
                            val savedQueue = SavedAudioQueueCodec.decode(prefs.lastMusicQueueJson)
                            val effectiveEntries = when {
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
                            if (effectiveEntries.isEmpty()) {
                                throw IllegalStateException("No saved playback session to resume")
                            }
                            val startIndex = if (lastUri != null) {
                                effectiveEntries.indexOfFirst { it.uri == lastUri }.coerceAtLeast(0)
                            } else {
                                0
                            }
                            val startPosMs = prefs.lastMusicPositionMs.coerceAtLeast(0L)
                            MediaSession.MediaItemsWithStartPosition(
                                effectiveEntries.map { it.toMediaItem() },
                                startIndex,
                                startPosMs,
                            )
                        }
                    }
                    result.onSuccess { future.set(it) }
                        .onFailure { future.setException(it) }
                }
                return future
            }
        }

        val session = MediaSession.Builder(this, exoPlayer)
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
                delay(5_000L)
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

    private fun persistSnapshot(exoPlayer: ExoPlayer) {
        val currentItem = exoPlayer.currentMediaItem ?: return
        val currentUri = currentItem.localConfiguration?.uri?.toString() ?: return
        // Never persist temporary decrypted Private Vault files
        if (currentUri.contains("vault_play")) return

        val meta = currentItem.mediaMetadata
        val positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
        val currentIndex = exoPlayer.currentMediaItemIndex.coerceAtLeast(0)
        val totalCount = exoPlayer.mediaItemCount
        val windowStart = (currentIndex - 10).coerceAtLeast(0)
        val windowEnd = (windowStart + 25).coerceAtMost(totalCount)
        val queueEntries = buildList {
            for (i in windowStart until windowEnd) {
                val item = exoPlayer.getMediaItemAt(i)
                val itemUri = item.localConfiguration?.uri?.toString() ?: continue
                if (itemUri.contains("vault_play")) continue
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
        val queueJson = SavedAudioQueueCodec.encode(queueEntries)
        val app = application as XPlayApp
        serviceScope.launch(Dispatchers.IO + NonCancellable) {
            app.mediaRepository.updatePrefs { prefs ->
                prefs.copy(
                    lastMusicUri = currentUri,
                    lastMusicMediaId = currentItem.mediaId,
                    lastMusicTitle = meta.title?.toString().orEmpty(),
                    lastMusicArtist = meta.artist?.toString().orEmpty(),
                    lastMusicArtUri = meta.artworkUri?.toString(),
                    lastMusicPositionMs = positionMs,
                    lastMusicQueueJson = queueJson,
                )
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
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        player = null
        super.onDestroy()
    }
}
