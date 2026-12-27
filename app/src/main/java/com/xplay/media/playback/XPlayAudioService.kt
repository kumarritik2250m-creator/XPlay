package com.xplay.media.playback

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.xplay.media.MainActivity
import com.xplay.media.XPlayApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Foreground Media3 MediaSessionService powering background Music & Video-as-Audio playback.
 * Attaches AudioEqualizerManager directly to the live ExoPlayer audioSessionId and honors
 * UserPrefs.pauseOnHeadphoneUnplug.
 */
@OptIn(UnstableApi::class)
class XPlayAudioService : MediaSessionService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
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
        }

        val sessionIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val immutableFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_IMMUTABLE
        } else {
            0
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            1001,
            sessionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or immutableFlag,
        )

        val session = MediaSession.Builder(this, exoPlayer)
            .setSessionActivity(pendingIntent)
            .build()

        player = exoPlayer
        mediaSession = session
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val currentPlayer = player
        if (currentPlayer == null || !currentPlayer.playWhenReady || currentPlayer.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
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
