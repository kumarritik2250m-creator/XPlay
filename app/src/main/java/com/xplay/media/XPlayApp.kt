package com.xplay.media

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.xplay.media.config.RemoteConfigManager
import com.xplay.media.data.db.XPlayDatabase
import com.xplay.media.data.mediastore.MediaStoreScanner
import com.xplay.media.data.repository.MediaRepository
import com.xplay.media.data.vault.VaultManager
import com.xplay.media.network.YtDlpDownloadManager
import com.xplay.media.network.YtDlpManager
import com.xplay.media.playback.AudioEqualizerManager
import com.xplay.media.playback.AudioExtractor
import com.xplay.media.playback.AudioPlaybackController
import com.xplay.media.ui.components.EmbeddedAudioArtFetcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class XPlayApp : Application(), ImageLoaderFactory {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: XPlayDatabase by lazy { XPlayDatabase.getInstance(this) }
    val remoteConfigManager: RemoteConfigManager by lazy { RemoteConfigManager(this) }
    val mediaStoreScanner: MediaStoreScanner by lazy { MediaStoreScanner(this) }
    val mediaRepository: MediaRepository by lazy {
        MediaRepository(
            appContext = this,
            database = database,
            scanner = mediaStoreScanner,
        )
    }
    val audioController: AudioPlaybackController by lazy { AudioPlaybackController(this) }
    val equalizerManager: AudioEqualizerManager by lazy { AudioEqualizerManager() }
    val audioExtractor: AudioExtractor by lazy { AudioExtractor(this) }
    val vaultManager: VaultManager by lazy { VaultManager(this, database) }
    val ytDlpManager: YtDlpManager by lazy { YtDlpManager(this) }
    val ytDlpDownloadManager: YtDlpDownloadManager by lazy {
        YtDlpDownloadManager(
            appContext = this,
            database = database,
            ytDlpManager = ytDlpManager,
            mediaRepository = mediaRepository,
        )
    }

    override fun onCreate() {
        super.onCreate()
        // Record fatal crashes synchronously before chaining to Android's default handler.
        com.xplay.media.crash.LastCrashRecorder.install(this)
        // Fetch offline-first remote config once on startup off the main thread.
        remoteConfigManager.refreshOnceAsync()
        // Initialize bundled yt-dlp + FFmpeg binaries safely off the main thread.
        appScope.launch {
            ytDlpManager.ensureInitialized()
        }
    }

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components {
                add(VideoFrameDecoder.Factory())
                add(EmbeddedAudioArtFetcher.Factory())
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_thumbnails"))
                    .maxSizePercent(0.05)
                    .build()
            }
            .crossfade(true)
            .build()
}
