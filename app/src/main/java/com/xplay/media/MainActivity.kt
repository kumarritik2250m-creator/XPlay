package com.xplay.media

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings
import android.util.Rational
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.xplay.media.data.db.TrashItemEntity
import com.xplay.media.data.db.UserPrefsEntity
import com.xplay.media.data.db.VaultItemEntity
import com.xplay.media.data.model.AudioItem
import com.xplay.media.data.model.MediaKind
import com.xplay.media.data.model.VideoItem
import com.xplay.media.data.permission.MediaPermissionHelper
import com.xplay.media.data.repository.MediaRepository
import com.xplay.media.data.vault.OriginalDeleteOutcome
import com.xplay.media.data.vault.VaultManager
import com.xplay.media.playback.AudioEqualizerManager
import com.xplay.media.playback.AudioExtractor
import com.xplay.media.playback.AudioPlaybackController
import com.xplay.media.ui.components.AddToPlaylistSheet
import com.xplay.media.ui.components.QuickMenuSheet
import com.xplay.media.ui.components.XPlayBottomBar
import com.xplay.media.ui.components.XPlayDestination
import com.xplay.media.ui.components.XPlayEaseOutStrong
import com.xplay.media.ui.components.XPlaySplashOverlay
import com.xplay.media.ui.components.shareVideo
import com.xplay.media.ui.detail.VideoDetailOverlay
import com.xplay.media.ui.home.HomeScreen
import com.xplay.media.ui.home.HomeSearchOverlay
import com.xplay.media.ui.home.YtDlpSearchState
import com.xplay.media.ui.me.AboutSubScreen
import com.xplay.media.ui.me.AppUpdateDialogs
import com.xplay.media.ui.me.CleanSubScreen
import com.xplay.media.ui.me.DownloadsSubScreen
import com.xplay.media.ui.me.FileTransferSubScreen
import com.xplay.media.ui.me.HelpFeedbackSubScreen
import com.xplay.media.ui.me.HistorySubScreen
import com.xplay.media.ui.me.MeAction
import com.xplay.media.ui.me.MeScreen
import com.xplay.media.ui.me.MediaManageSubScreen
import com.xplay.media.ui.me.Mp3ConverterSubScreen
import com.xplay.media.ui.me.rememberAppUpdateUiState
import com.xplay.media.network.DownloadDeleteOutcome
import com.xplay.media.network.SmbServersCodec
import com.xplay.media.network.SmbSessionRegistry
import com.xplay.media.network.YtDlpDownloadManager
import com.xplay.media.network.YtDlpManager
import com.xplay.media.network.YtDlpMediaInfo
import com.xplay.media.ui.downloader.YtDlpDownloadSheet
import com.xplay.media.ui.me.NetworkStreamScreen
import com.xplay.media.ui.me.PlaylistsManagerSubScreen
import com.xplay.media.ui.me.RecentStreamsCodec
import com.xplay.media.ui.me.RecycleBinSubScreen
import com.xplay.media.ui.me.ThemePickerSheet
import com.xplay.media.ui.me.WiFiDropScreen
import com.xplay.media.ui.music.AudioEqualizerSheet
import com.xplay.media.ui.music.ExpandedNowPlayingSheet
import com.xplay.media.ui.music.FloatingAudioMiniPlayer
import com.xplay.media.ui.music.MusicScreen
import com.xplay.media.ui.player.FullScreenVideoPlayer
import com.xplay.media.ui.player.PipCommand
import com.xplay.media.ui.player.PipCommandEvent
import com.xplay.media.ui.settings.SettingsFlowScreen
import com.xplay.media.ui.settings.SettingsSubRoute
import com.xplay.media.ui.theme.MatteHairline
import com.xplay.media.ui.theme.MatteSurface
import com.xplay.media.ui.theme.PrimaryWhite
import com.xplay.media.ui.theme.XPlayTheme
import com.xplay.media.ui.theme.XPlayThemeValues
import com.xplay.media.ui.vault.VaultScreen
import com.xplay.media.ui.vault.VaultUnlockMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface OverlayRoute {
    data object None : OverlayRoute
    data object Downloads : OverlayRoute
    data object Mp3Converter : OverlayRoute
    data object FileTransfer : OverlayRoute
    data object MediaManage : OverlayRoute
    data object History : OverlayRoute
    data object Clean : OverlayRoute
    data object Playlists : OverlayRoute
    data object NetworkStream : OverlayRoute
    data object WiFiDrop : OverlayRoute
    data object RecycleBin : OverlayRoute
    data object HelpFeedback : OverlayRoute
    data object About : OverlayRoute
    data class Settings(val sub: SettingsSubRoute = SettingsSubRoute.HUB) : OverlayRoute
}

private sealed interface PlaylistTarget {
    data class Video(val item: VideoItem) : PlaylistTarget
    data class Audio(val item: AudioItem) : PlaylistTarget
}

private data class ExternalMediaEvent(
    val uri: Uri,
    val mimeType: String?,
    val titleExtra: String?,
    val positionExtraMs: Long,
    val id: Long,
)

private data class SharedUrlEvent(
    val url: String,
    val id: Long,
)

private data class PendingVaultLock(
    val vaultItem: VaultItemEntity,
    val originalUri: Uri,
    val relativePath: String,
    val displayName: String,
    val title: String,
    val isVideo: Boolean,
)

private data class PendingDownloadDelete(
    val recordId: String?,
    val displayName: String,
    val scannedPath: String? = null,
)

/**
 * XPlay root activity wiring all production surfaces end-to-end:
 * - Universal edge-to-edge flat matte bottom navigation bar (Videos | Music | Vault | Me)
 * - Home Screen (00_home_screen.png) + Video Detail Swipe-Up Sheet (01-03)
 * - Music Screen (04_music_screen.png) + 5-band Equalizer + Expanded Now-Playing Sheet
 * - AES-256-GCM PIN-locked Private Vault
 * - Matte OLED Dark Me Tab (05_me_screen.png) + all 13 real tools & sub-screens
 * - Settings Hub (06_settings_hub.png) + Video Settings (07_video_settings.png) + all sub-screens
 * - Full-Screen FFmpeg Gesture Video Player + Native PiP Floating Window
 */
class MainActivity : FragmentActivity() {

    private val repository by lazy { (application as XPlayApp).mediaRepository }
    private val audioController by lazy { (application as XPlayApp).audioController }
    private val equalizerManager by lazy { (application as XPlayApp).equalizerManager }
    private val audioExtractor by lazy { (application as XPlayApp).audioExtractor }
    private val vaultManager by lazy { (application as XPlayApp).vaultManager }
    private val ytDlpManager by lazy { (application as XPlayApp).ytDlpManager }
    private val ytDlpDownloadManager by lazy { (application as XPlayApp).ytDlpDownloadManager }

    private val isInPipModeState = mutableStateOf(false)
    private val pipCommandEventState = mutableStateOf<PipCommandEvent?>(null)
    private val vaultUnlockModeState = mutableStateOf(VaultUnlockMode.LOCKED)
    private val externalMediaEventState = mutableStateOf<ExternalMediaEvent?>(null)
    private val sharedUrlEventState = mutableStateOf<SharedUrlEvent?>(null)
    private val showSplashState = mutableStateOf(false)
    private var pipCommandCounter = 0L
    private var externalEventCounter = 0L
    private var sharedUrlEventCounter = 0L

    private var hasActiveVideoPlayer = false
    private var autoEnterPipEnabled = false
    private var vaultAutoLockEnabled = true
    private var currentVideoWidth = 16
    private var currentVideoHeight = 9
    private var currentVideoPlaying = false
    private var lastPipSignature: PipParamsSignature? = null

    private data class PipParamsSignature(
        val hasNative: Boolean,
        val width: Int,
        val height: Int,
        val isPlaying: Boolean,
        val autoEnter: Boolean,
        val audioOnly: Boolean,
    )

    private val pipReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            if (!hasActiveVideoPlayer && com.xplay.media.hybrid.NativePlayerBridge.isActive.value) {
                when (action) {
                    ACTION_PIP_REWIND -> com.xplay.media.hybrid.NativePlayerBridge.seekRelative(-10_000L)
                    ACTION_PIP_PLAY_PAUSE -> {
                        com.xplay.media.hybrid.NativePlayerBridge.togglePlayPause()
                        updateActivityPipParams(
                            com.xplay.media.hybrid.NativePlayerBridge.videoWidth.value,
                            com.xplay.media.hybrid.NativePlayerBridge.videoHeight.value,
                            com.xplay.media.hybrid.NativePlayerBridge.isPlaying.value,
                            force = true,
                        )
                    }
                    ACTION_PIP_FORWARD -> com.xplay.media.hybrid.NativePlayerBridge.seekRelative(10_000L)
                    ACTION_PIP_AUDIO_ONLY -> {
                        com.xplay.media.hybrid.NativePlayerBridge.enterAudioOnlyMode(this@MainActivity)
                        updateActivityPipParams(16, 9, com.xplay.media.hybrid.NativePlayerBridge.isPlaying.value, force = true)
                        runCatching { moveTaskToBack(true) }
                    }
                }
                return
            }
            if (!hasActiveVideoPlayer && com.xplay.media.browser.WebMediaBridge.isBrowserActive) {
                when (action) {
                    ACTION_PIP_REWIND -> {
                        com.xplay.media.browser.WebMediaBridge.logDiag("pip-action=REWIND")
                        com.xplay.media.browser.WebMediaBridge.seekRelative(this@MainActivity, -10_000L)
                    }
                    ACTION_PIP_PLAY_PAUSE -> {
                        com.xplay.media.browser.WebMediaBridge.logDiag("pip-action=PLAY_PAUSE")
                        com.xplay.media.browser.WebMediaBridge.togglePlayPause(this@MainActivity, reason = "ACTION_PIP_PLAY_PAUSE")
                        updateActivityPipParams(16, 9, com.xplay.media.browser.WebMediaBridge.isPlaying.value, force = true)
                    }
                    ACTION_PIP_FORWARD -> {
                        com.xplay.media.browser.WebMediaBridge.logDiag("pip-action=FORWARD")
                        com.xplay.media.browser.WebMediaBridge.seekRelative(this@MainActivity, 10_000L)
                    }
                    ACTION_PIP_AUDIO_ONLY -> {
                        com.xplay.media.browser.WebMediaBridge.logDiag("pip-action=AUDIO_ONLY")
                        enterAudioOnlyFromPip()
                    }
                }
                return
            }
            val command = when (action) {
                ACTION_PIP_REWIND -> PipCommand.REWIND_10
                ACTION_PIP_PLAY_PAUSE -> PipCommand.PLAY_PAUSE
                ACTION_PIP_FORWARD -> PipCommand.FORWARD_10
                else -> return
            }
            pipCommandCounter++
            pipCommandEventState.value = PipCommandEvent(command = command, id = pipCommandCounter)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        window.decorView.setBackgroundColor(android.graphics.Color.BLACK)
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.BLACK))
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        val filter = IntentFilter().apply {
            addAction(ACTION_PIP_REWIND)
            addAction(ACTION_PIP_PLAY_PAUSE)
            addAction(ACTION_PIP_FORWARD)
            addAction(ACTION_PIP_AUDIO_ONLY)
        }
        ContextCompat.registerReceiver(
            this,
            pipReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        // Keep API 31+ auto-enter PiP params strictly synced with active confirmed video playback
        lifecycleScope.launch {
            combine(
                com.xplay.media.browser.WebMediaBridge.isBrowserActiveFlow,
                com.xplay.media.browser.WebMediaBridge.isYouTubeActiveFlow,
                com.xplay.media.browser.WebMediaBridge.isPlaying,
                com.xplay.media.browser.WebMediaBridge.isAudioOnlyBackgroundFlow,
            ) { browserActive, ytActive, webPlaying, audioOnly ->
                browserActive && ytActive && webPlaying && !audioOnly
            }.collect { webCanPip ->
                if (!hasActiveVideoPlayer && !com.xplay.media.hybrid.NativePlayerBridge.isActive.value) {
                    if (!isInPictureInPictureMode && !com.xplay.media.browser.WebMediaBridge.isAudioOnlyBackground) {
                        com.xplay.media.browser.WebMediaBridge.wasPlayingBeforePip = webCanPip
                    }
                    updateActivityPipParams(
                        16,
                        9,
                        com.xplay.media.browser.WebMediaBridge.isPlaying.value,
                    )
                }
            }
        }

        // Keep PiP params synced with hybrid native YouTube ExoPlayer
        lifecycleScope.launch {
            combine(
                com.xplay.media.hybrid.NativePlayerBridge.isActive,
                com.xplay.media.hybrid.NativePlayerBridge.isPlaying,
                com.xplay.media.hybrid.NativePlayerBridge.isUiVisible,
                com.xplay.media.hybrid.NativePlayerBridge.videoWidth,
                com.xplay.media.hybrid.NativePlayerBridge.videoHeight,
            ) { active, playing, _, w, h ->
                Triple(active, playing, w to h)
            }.collect { (active, playing, size) ->
                if (!hasActiveVideoPlayer && active) {
                    updateActivityPipParams(size.first, size.second, playing)
                }
            }
        }

        if (savedInstanceState == null) {
            handleIncomingViewIntent(intent)
            handleIncomingShareIntent(intent)
        }

        val launchedViaExternalIntent = externalMediaEventState.value != null ||
            sharedUrlEventState.value != null
        val shouldShowSplash = savedInstanceState == null &&
            !hasShownColdStartSplash &&
            !launchedViaExternalIntent
        if (shouldShowSplash) {
            hasShownColdStartSplash = true
        }
        showSplashState.value = shouldShowSplash

        setContent {
            val userPrefsOrNull by repository.userPrefs.collectAsStateWithLifecycle(initialValue = null)
            val userPrefs = userPrefsOrNull ?: remember { UserPrefsEntity() }

            LaunchedEffect(userPrefs.vaultAutoLockOnBackground) {
                vaultAutoLockEnabled = userPrefs.vaultAutoLockOnBackground
            }
            LaunchedEffect(userPrefs.maxConcurrentTasks) {
                audioExtractor.setMaxConcurrentTasks(userPrefs.maxConcurrentTasks)
            }

            XPlayTheme(
                surfaceMode = userPrefs.themeSurfaceMode,
                accentKey = userPrefs.themeAccentKey,
                listDensity = userPrefs.listDensity,
                appFontMode = userPrefs.appFontMode,
            ) {
                XPlayRootShell(
                    repository = repository,
                    audioController = audioController,
                    equalizerManager = equalizerManager,
                    audioExtractor = audioExtractor,
                    vaultManager = vaultManager,
                    ytDlpManager = ytDlpManager,
                    ytDlpDownloadManager = ytDlpDownloadManager,
                    userPrefs = userPrefs,
                    isInPipMode = isInPipModeState.value,
                    pipCommandEvent = pipCommandEventState.value,
                    externalMediaEvent = externalMediaEventState.value,
                    onExternalMediaConsumed = { externalMediaEventState.value = null },
                    sharedUrlEvent = sharedUrlEventState.value,
                    onSharedUrlConsumed = { sharedUrlEventState.value = null },
                    showSplash = showSplashState.value,
                    onSplashFinished = { showSplashState.value = false },
                    vaultUnlockMode = vaultUnlockModeState.value,
                    onVaultUnlockModeChanged = { mode ->
                        vaultUnlockModeState.value = mode
                        if (mode != VaultUnlockMode.REAL) vaultManager.clearTempDecryptedFiles()
                    },
                    onActivePlayerChanged = { active, autoPip ->
                        hasActiveVideoPlayer = active
                        autoEnterPipEnabled = autoPip
                        updateActivityPipParams(currentVideoWidth, currentVideoHeight, currentVideoPlaying)
                    },
                    onPipStateChanged = { isPlaying, width, height ->
                        currentVideoPlaying = isPlaying
                        if (width > 0 && height > 0) {
                            currentVideoWidth = width
                            currentVideoHeight = height
                        }
                        updateActivityPipParams(currentVideoWidth, currentVideoHeight, isPlaying)
                    },
                    onEnterPip = { width, height, isPlaying ->
                        if (width > 0 && height > 0) {
                            currentVideoWidth = width
                            currentVideoHeight = height
                        }
                        currentVideoPlaying = isPlaying
                        enterXPlayPipMode()
                    },
                    onOpenAppSettings = {
                        startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", packageName, null),
                            ),
                        )
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(com.xplay.media.browser.WebMediaPlaybackService.EXTRA_RESUME_FROM_AUDIO_ONLY, false)) {
            com.xplay.media.browser.WebMediaBridge.exitAudioOnlyBackground()
            intent.removeExtra(com.xplay.media.browser.WebMediaPlaybackService.EXTRA_RESUME_FROM_AUDIO_ONLY)
        }
        handleIncomingViewIntent(intent)
        handleIncomingShareIntent(intent)
        if (externalMediaEventState.value != null || sharedUrlEventState.value != null) {
            showSplashState.value = false
        }
    }

    private fun handleIncomingViewIntent(incoming: Intent?) {
        if (incoming == null || incoming.action != Intent.ACTION_VIEW) return
        val uri = incoming.data ?: return
        val titleExtra = incoming.getStringExtra("title")?.takeIf { it.isNotBlank() }
        val positionExtraMs = incoming.getIntExtra("position", -1)
            .takeIf { it > 0 }?.toLong()
            ?: incoming.getLongExtra("position", 0L).coerceAtLeast(0L)
        externalEventCounter++
        externalMediaEventState.value = ExternalMediaEvent(
            uri = uri,
            mimeType = incoming.type,
            titleExtra = titleExtra,
            positionExtraMs = positionExtraMs,
            id = externalEventCounter,
        )
        // Consume intent action/data so config changes / rotations never replay it
        incoming.action = null
        incoming.data = null
    }

    private fun handleIncomingShareIntent(incoming: Intent?) {
        if (incoming == null || incoming.action != Intent.ACTION_SEND) return
        val mime = incoming.type?.lowercase(java.util.Locale.US) ?: return
        if (!mime.startsWith("text/plain")) return
        val rawText = incoming.getStringExtra(Intent.EXTRA_TEXT)
            ?: incoming.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
        val url = extractFirstHttpUrl(rawText) ?: return
        sharedUrlEventCounter++
        sharedUrlEventState.value = SharedUrlEvent(url = url, id = sharedUrlEventCounter)
        // Consume intent action/extras so config changes / rotations never replay it
        incoming.action = null
        incoming.removeExtra(Intent.EXTRA_TEXT)
        incoming.removeExtra(Intent.EXTRA_SUBJECT)
        incoming.clipData = null
    }

    private fun extractFirstHttpUrl(rawText: String?): String? {
        if (rawText.isNullOrBlank()) return null
        val match = HTTP_URL_REGEX.find(rawText) ?: return null
        val trimmed = match.value.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '"', '\'')
        return trimmed.takeIf { it.length > 10 && it.contains('.') }
    }

    override fun onPause() {
        super.onPause()
        if (com.xplay.media.browser.WebMediaBridge.shouldKeepWebAlive()) {
            com.xplay.media.browser.WebMediaBridge.logDiag(
                "MainActivity.onPause keepAlive=true entering=${com.xplay.media.browser.WebMediaBridge.isEnteringPip} inPip=${com.xplay.media.browser.WebMediaBridge.isInPipMode} audioOnly=${com.xplay.media.browser.WebMediaBridge.isAudioOnlyBackground}",
            )
        }
        com.xplay.media.browser.WebMediaPlaybackService.onHostPaused(this)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus && com.xplay.media.browser.WebMediaBridge.shouldKeepWebAlive()) {
            com.xplay.media.browser.WebMediaBridge.logDiag(
                "MainActivity.onWindowFocusChanged hasFocus=false entering=${com.xplay.media.browser.WebMediaBridge.isEnteringPip} inPip=${com.xplay.media.browser.WebMediaBridge.isInPipMode} audioOnly=${com.xplay.media.browser.WebMediaBridge.isAudioOnlyBackground}",
            )
        }
    }

    override fun onResume() {
        super.onResume()
        if (!isInPictureInPictureMode) {
            com.xplay.media.browser.WebMediaBridge.exitAudioOnlyBackground()
        }
        com.xplay.media.browser.WebMediaPlaybackService.onHostResumed()
        repository.refreshPermissionStatus(triggerScanIfGranted = true)
        audioController.ensureConnected()
    }

    override fun onStop() {
        super.onStop()
        val keepWebAlive = com.xplay.media.browser.WebMediaBridge.shouldKeepWebAlive() ||
            com.xplay.media.hybrid.NativePlayerBridge.shouldKeepAlive()
        if (keepWebAlive) {
            com.xplay.media.browser.WebMediaBridge.logDiag(
                "MainActivity.onStop keepAlive=true entering=${com.xplay.media.browser.WebMediaBridge.isEnteringPip} inPip=${com.xplay.media.browser.WebMediaBridge.isInPipMode} audioOnly=${com.xplay.media.browser.WebMediaBridge.isAudioOnlyBackground} native=${com.xplay.media.hybrid.NativePlayerBridge.isActive.value}",
            )
        }
        if (vaultAutoLockEnabled && !isChangingConfigurations && !hasActiveVideoPlayer && !isInPictureInPictureMode && !keepWebAlive) {
            vaultUnlockModeState.value = VaultUnlockMode.LOCKED
            vaultManager.clearTempDecryptedFiles()
        }
    }

    private fun setPipStatusBarHidden(hidden: Boolean) {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        if (hidden) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.statusBars())
        } else {
            controller.show(WindowInsetsCompat.Type.statusBars())
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (com.xplay.media.browser.WebMediaBridge.isAudioOnlyBackground) return
        if (hasActiveVideoPlayer && autoEnterPipEnabled && currentVideoPlaying && !isInPictureInPictureMode) {
            enterXPlayPipMode()
        } else if (
            !hasActiveVideoPlayer &&
            com.xplay.media.hybrid.NativePlayerBridge.canEnterPip() &&
            !isInPictureInPictureMode
        ) {
            enterNativeHybridPip()
        } else if (
            !hasActiveVideoPlayer &&
            !com.xplay.media.hybrid.NativePlayerBridge.isActive.value &&
            com.xplay.media.browser.WebMediaBridge.canEnterPip() &&
            !isInPictureInPictureMode
        ) {
            com.xplay.media.browser.WebMediaBridge.isEnteringPip = true
            com.xplay.media.browser.WebMediaBridge.wasPlayingBeforePip = true
            com.xplay.media.browser.WebMediaBridge.logDiag("onUserLeaveHint -> enterBrowserPipMode")
            // Inject #xplay-pip-style and __xplayEnteringPip synchronously BEFORE entering PiP
            com.xplay.media.browser.WebMediaBridge.applyPipStyleNow(enter = true, shouldResume = true)
            enterBrowserPipMode()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (isInPictureInPictureMode) {
            window.decorView.setBackgroundColor(android.graphics.Color.BLACK)
            window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.BLACK))
            setPipStatusBarHidden(true)
            isInPipModeState.value = true
            if (com.xplay.media.hybrid.NativePlayerBridge.isActive.value && !hasActiveVideoPlayer) {
                com.xplay.media.hybrid.NativePlayerBridge.setInPipMode(true)
                updateActivityPipParams(
                    com.xplay.media.hybrid.NativePlayerBridge.videoWidth.value,
                    com.xplay.media.hybrid.NativePlayerBridge.videoHeight.value,
                    com.xplay.media.hybrid.NativePlayerBridge.isPlaying.value,
                    force = true,
                )
            } else {
                if (!com.xplay.media.browser.WebMediaBridge.wasPlayingBeforePip) {
                    com.xplay.media.browser.WebMediaBridge.wasPlayingBeforePip =
                        com.xplay.media.browser.WebMediaBridge.isPlaying.value
                }
                com.xplay.media.browser.WebMediaBridge.isInPipMode = true
                com.xplay.media.browser.WebMediaBridge.isEnteringPip = false
                if (!hasActiveVideoPlayer) {
                    val shouldResume = com.xplay.media.browser.WebMediaBridge.wasPlayingBeforePip &&
                        !com.xplay.media.browser.WebMediaBridge.userPaused
                    com.xplay.media.browser.WebMediaBridge.applyPipStyleNow(enter = true, shouldResume = shouldResume)
                    updateActivityPipParams(16, 9, com.xplay.media.browser.WebMediaBridge.isPlaying.value, force = true)
                }
            }
        } else {
            com.xplay.media.hybrid.NativePlayerBridge.setInPipMode(false)
            com.xplay.media.browser.WebMediaBridge.isEnteringPip = false
            com.xplay.media.browser.WebMediaBridge.isInPipMode = false
            isInPipModeState.value = false
            setPipStatusBarHidden(false)
            if (com.xplay.media.hybrid.NativePlayerBridge.isActive.value &&
                com.xplay.media.hybrid.NativePlayerBridge.isAudioOnly.value
            ) {
                // Keep NativePlayerService running in Audio-Only mode
            } else if (com.xplay.media.browser.WebMediaBridge.isAudioOnlyBackground) {
                // Keep foreground notification & WebView playback alive during PiP -> Audio-Only transition
                com.xplay.media.browser.WebMediaPlaybackService.onHostPaused(this)
            } else if (!hasActiveVideoPlayer && !com.xplay.media.hybrid.NativePlayerBridge.isActive.value) {
                // Cleanly remove #xplay-pip-style and dispatch resize on normal PiP exit
                com.xplay.media.browser.WebMediaBridge.applyPipStyleNow(enter = false, shouldResume = false)
            }
        }
    }

    override fun onDestroy() {
        vaultManager.clearTempDecryptedFiles()
        runCatching { unregisterReceiver(pipReceiver) }
        super.onDestroy()
    }

    internal fun enterNativeHybridPip() {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        if (!com.xplay.media.hybrid.NativePlayerBridge.isActive.value) return
        runCatching {
            window.decorView.setBackgroundColor(android.graphics.Color.BLACK)
            window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.BLACK))
            setPipStatusBarHidden(true)
            val w = com.xplay.media.hybrid.NativePlayerBridge.videoWidth.value
            val h = com.xplay.media.hybrid.NativePlayerBridge.videoHeight.value
            val playing = com.xplay.media.hybrid.NativePlayerBridge.isPlaying.value
            val params = buildPipParams(width = w, height = h, isPlaying = playing)
            lastPipSignature = currentPipSignature(w, h, playing)
            val entered = enterPictureInPictureMode(params)
            if (!entered) {
                setPipStatusBarHidden(false)
            }
        }.onFailure { err ->
            setPipStatusBarHidden(false)
            com.xplay.media.browser.XPlayWebDebugLog.log(
                "hybrid: enterNativeHybridPip FAIL ${err::class.java.simpleName}: ${err.message}",
            )
        }
    }

    private fun enterAudioOnlyFromPip() {
        if (!com.xplay.media.browser.WebMediaBridge.isBrowserActive ||
            !com.xplay.media.browser.WebMediaBridge.isYouTubeActive
        ) {
            return
        }
        com.xplay.media.browser.WebMediaBridge.enterAudioOnlyBackground(this)
        updateActivityPipParams(16, 9, com.xplay.media.browser.WebMediaBridge.isPlaying.value, force = true)
        runCatching { moveTaskToBack(true) }
    }

    private fun enterBrowserPipMode() {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            com.xplay.media.browser.WebMediaBridge.isEnteringPip = false
            return
        }
        if (!com.xplay.media.browser.WebMediaBridge.canEnterPip()) {
            com.xplay.media.browser.WebMediaBridge.isEnteringPip = false
            return
        }
        com.xplay.media.browser.WebMediaBridge.isEnteringPip = true
        com.xplay.media.browser.WebMediaBridge.wasPlayingBeforePip = true
        runCatching {
            window.decorView.setBackgroundColor(android.graphics.Color.BLACK)
            window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.BLACK))
            setPipStatusBarHidden(true)
            val isPlayingNow = com.xplay.media.browser.WebMediaBridge.isPlaying.value
            val params = buildPipParams(
                width = 16,
                height = 9,
                isPlaying = isPlayingNow,
            )
            lastPipSignature = currentPipSignature(16, 9, isPlayingNow)
            val entered = enterPictureInPictureMode(params)
            if (!entered) {
                com.xplay.media.browser.WebMediaBridge.isEnteringPip = false
                setPipStatusBarHidden(false)
            }
        }.onFailure { err ->
            com.xplay.media.browser.WebMediaBridge.isEnteringPip = false
            setPipStatusBarHidden(false)
            com.xplay.media.browser.WebMediaBridge.logDiag("enterBrowserPipMode failed: ${err.message}")
        }
    }

    private fun enterXPlayPipMode() {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        runCatching {
            val params = buildPipParams(
                width = currentVideoWidth,
                height = currentVideoHeight,
                isPlaying = currentVideoPlaying,
            )
            lastPipSignature = currentPipSignature(currentVideoWidth, currentVideoHeight, currentVideoPlaying)
            enterPictureInPictureMode(params)
        }
    }

    private fun currentPipSignature(width: Int, height: Int, isPlaying: Boolean): PipParamsSignature {
        val nativeHybridActive = !hasActiveVideoPlayer && com.xplay.media.hybrid.NativePlayerBridge.isActive.value
        val audioOnly = if (nativeHybridActive) {
            com.xplay.media.hybrid.NativePlayerBridge.isAudioOnly.value
        } else {
            com.xplay.media.browser.WebMediaBridge.isAudioOnlyBackground
        }
        val nativeHybridCanPip = nativeHybridActive && com.xplay.media.hybrid.NativePlayerBridge.canEnterPip()
        val browserCanPip = !hasActiveVideoPlayer && !nativeHybridActive && !audioOnly && com.xplay.media.browser.WebMediaBridge.canEnterPip()
        val nativeCanPip = hasActiveVideoPlayer && autoEnterPipEnabled && isPlaying
        return PipParamsSignature(
            hasNative = hasActiveVideoPlayer || nativeHybridActive,
            width = width,
            height = height,
            isPlaying = isPlaying,
            autoEnter = !audioOnly && (nativeCanPip || nativeHybridCanPip || browserCanPip),
            audioOnly = audioOnly,
        )
    }

    private fun updateActivityPipParams(
        width: Int,
        height: Int,
        isPlaying: Boolean,
        force: Boolean = false,
    ) {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        val signature = currentPipSignature(width, height, isPlaying)
        if (!force && signature == lastPipSignature) return
        lastPipSignature = signature
        runCatching {
            setPictureInPictureParams(buildPipParams(width, height, isPlaying))
        }
    }

    private fun buildPipParams(width: Int, height: Int, isPlaying: Boolean): PictureInPictureParams {
        val nativeHybridActive = !hasActiveVideoPlayer && com.xplay.media.hybrid.NativePlayerBridge.isActive.value
        val audioOnly = if (nativeHybridActive) {
            com.xplay.media.hybrid.NativePlayerBridge.isAudioOnly.value
        } else {
            com.xplay.media.browser.WebMediaBridge.isAudioOnlyBackground
        }
        val nativeHybridCanPip = nativeHybridActive && com.xplay.media.hybrid.NativePlayerBridge.canEnterPip()
        val browserCanPip = !hasActiveVideoPlayer && !nativeHybridActive && !audioOnly && com.xplay.media.browser.WebMediaBridge.canEnterPip()
        val nativeCanPip = hasActiveVideoPlayer && autoEnterPipEnabled && isPlaying
        val rational = if (!hasActiveVideoPlayer && !nativeHybridActive) {
            Rational(16, 9)
        } else {
            val rawRatio = if (width > 0 && height > 0) width.toFloat() / height.toFloat() else 16f / 9f
            val safeRatio = rawRatio.coerceIn(0.45f, 2.35f)
            Rational((safeRatio * 1000).toInt(), 1000)
        }

        val immutableFlag = PendingIntent.FLAG_IMMUTABLE
        val playPauseIntent = PendingIntent.getBroadcast(
            this,
            102,
            Intent(ACTION_PIP_PLAY_PAUSE).setPackage(packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or immutableFlag,
        )
        val playPauseAction = RemoteAction(
            Icon.createWithResource(
                this,
                if (isPlaying) R.drawable.ic_pip_pause else R.drawable.ic_pip_play,
            ),
            if (isPlaying) "Pause" else "Play",
            if (isPlaying) "Pause playback" else "Resume playback",
            playPauseIntent,
        )

        val maxActions = runCatching { maxNumPictureInPictureActions }.getOrDefault(3).coerceAtLeast(1)
        val rawActions = if (!hasActiveVideoPlayer) {
            val audioIntent = PendingIntent.getBroadcast(
                this,
                104,
                Intent(ACTION_PIP_AUDIO_ONLY).setPackage(packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or immutableFlag,
            )
            listOf(
                playPauseAction,
                RemoteAction(
                    Icon.createWithResource(this, R.drawable.ic_pip_audio),
                    "Audio",
                    "Switch to background audio",
                    audioIntent,
                ),
            )
        } else {
            val rewIntent = PendingIntent.getBroadcast(
                this,
                101,
                Intent(ACTION_PIP_REWIND).setPackage(packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or immutableFlag,
            )
            val ffIntent = PendingIntent.getBroadcast(
                this,
                103,
                Intent(ACTION_PIP_FORWARD).setPackage(packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or immutableFlag,
            )
            listOf(
                RemoteAction(
                    Icon.createWithResource(this, R.drawable.ic_pip_rew),
                    "Back 10s",
                    "Rewind 10 seconds",
                    rewIntent,
                ),
                playPauseAction,
                RemoteAction(
                    Icon.createWithResource(this, R.drawable.ic_pip_ff),
                    "Forward 10s",
                    "Forward 10 seconds",
                    ffIntent,
                ),
            )
        }
        val actions = rawActions.take(maxActions)

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(rational)
            .setActions(actions)

        if (!hasActiveVideoPlayer && !nativeHybridActive) {
            com.xplay.media.browser.WebMediaBridge.captureSourceRectHint()?.let { hint ->
                builder.setSourceRectHint(hint)
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(!audioOnly && (nativeCanPip || nativeHybridCanPip || browserCanPip))
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    companion object {
        private const val ACTION_PIP_REWIND = "com.xplay.media.PIP_REWIND"
        private const val ACTION_PIP_PLAY_PAUSE = "com.xplay.media.PIP_PLAY_PAUSE"
        private const val ACTION_PIP_FORWARD = "com.xplay.media.PIP_FORWARD"
        private const val ACTION_PIP_AUDIO_ONLY = "com.xplay.media.PIP_AUDIO_ONLY"
        private val HTTP_URL_REGEX = Regex("""https?://[^\s<>"{}|\\^`]+""", RegexOption.IGNORE_CASE)
        private var hasShownColdStartSplash = false
    }
}

@Composable
private fun XPlayRootShell(
    repository: MediaRepository,
    audioController: AudioPlaybackController,
    equalizerManager: AudioEqualizerManager,
    audioExtractor: AudioExtractor,
    vaultManager: VaultManager,
    ytDlpManager: YtDlpManager,
    ytDlpDownloadManager: YtDlpDownloadManager,
    userPrefs: UserPrefsEntity,
    isInPipMode: Boolean,
    pipCommandEvent: PipCommandEvent?,
    externalMediaEvent: ExternalMediaEvent?,
    onExternalMediaConsumed: () -> Unit,
    sharedUrlEvent: SharedUrlEvent?,
    onSharedUrlConsumed: () -> Unit,
    showSplash: Boolean,
    onSplashFinished: () -> Unit,
    vaultUnlockMode: VaultUnlockMode,
    onVaultUnlockModeChanged: (VaultUnlockMode) -> Unit,
    onActivePlayerChanged: (active: Boolean, autoPip: Boolean) -> Unit,
    onPipStateChanged: (isPlaying: Boolean, width: Int, height: Int) -> Unit,
    onEnterPip: (width: Int, height: Int, isPlaying: Boolean) -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    val context = LocalContext.current
    val canvas = XPlayThemeValues.tokens.canvas

    val scanState by repository.state.collectAsStateWithLifecycle()
    val sortOrder by repository.videoSortOrder.collectAsStateWithLifecycle()
    val isGridLayout by repository.videoGridLayout.collectAsStateWithLifecycle()
    val storageStats by repository.storageStats.collectAsStateWithLifecycle()
    val playlists by repository.playlists.collectAsStateWithLifecycle(initialValue = emptyList())
    val trashItems by repository.trashItems.collectAsStateWithLifecycle(initialValue = emptyList())
    val vaultItems by repository.vaultItems.collectAsStateWithLifecycle(initialValue = emptyList())
    val historyItems by repository.historyItems.collectAsStateWithLifecycle(initialValue = emptyList())
    val favoriteKeys by repository.favoriteKeys.collectAsStateWithLifecycle(initialValue = emptySet())
    val ytDlpDownloads by ytDlpDownloadManager.downloads.collectAsStateWithLifecycle(initialValue = emptyList())
    val ytDlpLiveStates by ytDlpDownloadManager.liveStates.collectAsStateWithLifecycle()
    val hasActiveAudio by audioController.hasActiveItem.collectAsStateWithLifecycle()
    val sleepTimerState by audioController.sleepTimerState.collectAsStateWithLifecycle()
    val extractionTasks by audioExtractor.tasks.collectAsStateWithLifecycle()

    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val searchState = remember { YtDlpSearchState() }
    val appUpdateState = rememberAppUpdateUiState()

    var selectedDestination by remember { mutableStateOf(XPlayDestination.VIDEOS) }
    var visitedTabs by remember { mutableStateOf(setOf(XPlayDestination.VIDEOS)) }
    var lastSelectedOrdinal by remember { mutableIntStateOf(XPlayDestination.VIDEOS.ordinal) }
    LaunchedEffect(selectedDestination) {
        if (selectedDestination !in visitedTabs) {
            visitedTabs = visitedTabs + selectedDestination
        }
        lastSelectedOrdinal = selectedDestination.ordinal
    }
    var overlayRoute by remember { mutableStateOf<OverlayRoute>(OverlayRoute.None) }
    var activeDetailVideo by remember { mutableStateOf<VideoItem?>(null) }
    var activePlayerVideo by remember { mutableStateOf<VideoItem?>(null) }

    LaunchedEffect(showSplash, isInPipMode, activePlayerVideo) {
        if (!showSplash && !isInPipMode && activePlayerVideo == null) {
            appUpdateState.checkSilentlyOnStartup()
        }
    }
    var activeDownloadSheetInfo by remember { mutableStateOf<YtDlpMediaInfo?>(null) }
    var enterPipOnLaunch by remember { mutableStateOf(false) }

    var quickMenuVideo by remember { mutableStateOf<VideoItem?>(null) }
    var playlistTarget by remember { mutableStateOf<PlaylistTarget?>(null) }
    var showEqualizerSheet by rememberSaveable { mutableStateOf(false) }
    var showNowPlayingSheet by rememberSaveable { mutableStateOf(false) }
    var showThemeSheet by remember { mutableStateOf(false) }
    var isVaultBusy by remember { mutableStateOf(false) }
    var permissionRequested by remember { mutableStateOf(false) }
    var pendingDeleteTrashItem by remember { mutableStateOf<TrashItemEntity?>(null) }
    var pendingVaultLock by remember { mutableStateOf<PendingVaultLock?>(null) }
    var pendingDownloadDelete by remember { mutableStateOf<PendingDownloadDelete?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        repository.refreshPermissionStatus(triggerScanIfGranted = true)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { }

    val deleteRequestLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        val item = pendingDeleteTrashItem
        pendingDeleteTrashItem = null
        if (result.resultCode == Activity.RESULT_OK && item != null) {
            scope.launch {
                repository.removeTrashRecord(item.mediaKey)
                snackbarHostState.showSnackbar("Deleted \"${item.title}\" permanently.")
            }
        }
    }

    val downloadDeleteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        val pending = pendingDownloadDelete
        pendingDownloadDelete = null
        if (pending == null) return@rememberLauncherForActivityResult
        scope.launch {
            if (result.resultCode == Activity.RESULT_OK) {
                ytDlpDownloadManager.finalizeDeleteAfterGrant(pending.recordId, pending.scannedPath)
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar("Deleted \"${pending.displayName}\".")
            } else {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar("Delete cancelled.")
            }
        }
    }

    val vaultDeleteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        val pending = pendingVaultLock
        pendingVaultLock = null
        if (pending == null) return@rememberLauncherForActivityResult
        scope.launch {
            if (result.resultCode == Activity.RESULT_OK) {
                isVaultBusy = true
                val removed = vaultManager.confirmOriginalDeletedAfterGrant(
                    originalUri = pending.originalUri,
                    relativePath = pending.relativePath,
                    displayName = pending.displayName,
                    isVideo = pending.isVideo,
                )
                isVaultBusy = false
                if (removed) {
                    if (pending.isVideo) activeDetailVideo = null
                    repository.rescan()
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar("Moved \"${pending.title}\" to Private Vault.")
                } else {
                    vaultManager.deletePermanently(pending.vaultItem)
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar("Cancelled: could not remove the original file from Gallery.")
                }
            } else {
                vaultManager.deletePermanently(pending.vaultItem)
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar("Cancelled: permission is needed to remove the original file from Gallery")
            }
        }
    }

    val exportFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            val display = uri.lastPathSegment?.substringAfter(':')?.ifBlank { null } ?: uri.toString()
            scope.launch {
                repository.updatePrefs {
                    it.copy(
                        exportFolderUri = uri.toString(),
                        exportFolderDisplay = display,
                    )
                }
                snackbarHostState.showSnackbar("Export path updated to $display")
            }
        }
    }

    fun showInfo(message: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    fun ensureNotificationPermission() {
        if (!userPrefs.receiveNotifications) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    fun launchVideoPlayer(video: VideoItem, startInPip: Boolean = false) {
        if (audioController.state.value.isPlaying) {
            audioController.togglePlayPause()
        }
        enterPipOnLaunch = startInPip
        activePlayerVideo = video
    }

    fun triggerAudioExtraction(video: VideoItem) {
        showInfo("Extracting audio from \"${video.title}\"…")
        audioExtractor.extractAudio(video) { _, success, message ->
            scope.launch {
                if (success) repository.rescan()
                showInfo(message)
            }
        }
    }

    fun moveVideoToVault(video: VideoItem) {
        if (userPrefs.vaultPinHash == null) {
            selectedDestination = XPlayDestination.VAULT
            overlayRoute = OverlayRoute.None
            activeDetailVideo = null
            showInfo("Create a 4-digit PIN first to lock media in Private Vault.")
            return
        }
        scope.launch {
            isVaultBusy = true
            val result = vaultManager.lockVideo(video)
            val vaultItem = result.getOrElse { err ->
                isVaultBusy = false
                showInfo(err.localizedMessage ?: "Could not lock video.")
                return@launch
            }
            val originalUri = Uri.parse(video.contentUri)
            val deleteOutcome = vaultManager.deleteOriginalMedia(
                originalUri = originalUri,
                relativePath = video.relativePath,
                displayName = video.displayName,
                isVideo = true,
            )
            isVaultBusy = false
            when (deleteOutcome) {
                OriginalDeleteOutcome.Deleted -> {
                    activeDetailVideo = null
                    repository.rescan()
                    showInfo("Moved \"${video.title}\" to Private Vault.")
                }
                is OriginalDeleteOutcome.NeedsConfirmation -> {
                    val pending = PendingVaultLock(
                        vaultItem = vaultItem,
                        originalUri = originalUri,
                        relativePath = video.relativePath,
                        displayName = video.displayName,
                        title = video.title,
                        isVideo = true,
                    )
                    pendingVaultLock = pending
                    runCatching {
                        vaultDeleteLauncher.launch(
                            IntentSenderRequest.Builder(deleteOutcome.intentSender).build(),
                        )
                    }.onFailure {
                        pendingVaultLock = null
                        vaultManager.deletePermanently(vaultItem)
                        showInfo("Cancelled: permission is needed to remove the original file from Gallery")
                    }
                }
                is OriginalDeleteOutcome.Failed -> {
                    vaultManager.deletePermanently(vaultItem)
                    showInfo(deleteOutcome.message)
                }
            }
        }
    }

    fun moveAudioToVault(track: AudioItem) {
        if (userPrefs.vaultPinHash == null) {
            selectedDestination = XPlayDestination.VAULT
            overlayRoute = OverlayRoute.None
            showInfo("Create a 4-digit PIN first to lock media in Private Vault.")
            return
        }
        scope.launch {
            isVaultBusy = true
            val result = vaultManager.lockAudio(track)
            val vaultItem = result.getOrElse { err ->
                isVaultBusy = false
                showInfo(err.localizedMessage ?: "Could not lock audio.")
                return@launch
            }
            val originalUri = Uri.parse(track.contentUri)
            val deleteOutcome = vaultManager.deleteOriginalMedia(
                originalUri = originalUri,
                relativePath = track.relativePath,
                displayName = track.displayName,
                isVideo = false,
            )
            isVaultBusy = false
            when (deleteOutcome) {
                OriginalDeleteOutcome.Deleted -> {
                    repository.rescan()
                    showInfo("Moved \"${track.title}\" to Private Vault.")
                }
                is OriginalDeleteOutcome.NeedsConfirmation -> {
                    val pending = PendingVaultLock(
                        vaultItem = vaultItem,
                        originalUri = originalUri,
                        relativePath = track.relativePath,
                        displayName = track.displayName,
                        title = track.title,
                        isVideo = false,
                    )
                    pendingVaultLock = pending
                    runCatching {
                        vaultDeleteLauncher.launch(
                            IntentSenderRequest.Builder(deleteOutcome.intentSender).build(),
                        )
                    }.onFailure {
                        pendingVaultLock = null
                        vaultManager.deletePermanently(vaultItem)
                        showInfo("Cancelled: permission is needed to remove the original file from Gallery")
                    }
                }
                is OriginalDeleteOutcome.Failed -> {
                    vaultManager.deletePermanently(vaultItem)
                    showInfo(deleteOutcome.message)
                }
            }
        }
    }

    fun playVaultItem(item: VaultItemEntity) {
        scope.launch {
            isVaultBusy = true
            val result = vaultManager.decryptToTempFile(item)
            isVaultBusy = false
            result.onSuccess { tempFile ->
                val uriStr = Uri.fromFile(tempFile).toString()
                if (item.mediaType == MediaKind.VIDEO.name) {
                    launchVideoPlayer(
                        VideoItem(
                            mediaStoreId = -item.id,
                            contentUri = uriStr,
                            displayName = item.originalDisplayName,
                            title = item.originalDisplayName.substringBeforeLast('.'),
                            bucketId = "vault",
                            bucketName = "Private Vault",
                            relativePath = "",
                            sizeBytes = item.sizeBytes,
                            durationMs = item.durationMs,
                            width = item.width,
                            height = item.height,
                            mimeType = item.originalMimeType,
                            dateModifiedSec = item.lockedAtMs / 1000L,
                            dateAddedSec = item.lockedAtMs / 1000L,
                        ),
                    )
                } else {
                    val tempAudio = AudioItem(
                        mediaStoreId = -item.id,
                        contentUri = uriStr,
                        displayName = item.originalDisplayName,
                        title = item.originalDisplayName.substringBeforeLast('.'),
                        artist = "Private Vault",
                        album = "Encrypted",
                        albumId = 0L,
                        bucketName = "Vault",
                        sizeBytes = item.sizeBytes,
                        durationMs = item.durationMs,
                        mimeType = item.originalMimeType,
                        dateModifiedSec = item.lockedAtMs / 1000L,
                    )
                    audioController.playAudioTrack(tempAudio, listOf(tempAudio))
                }
            }.onFailure { err ->
                showInfo(err.localizedMessage ?: "Failed to decrypt Vault item.")
            }
        }
    }

    fun permanentlyDeleteTrashItem(item: TrashItemEntity) {
        val uri = Uri.parse(item.contentUri)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                pendingDeleteTrashItem = item
                val pending = MediaStore.createDeleteRequest(context.contentResolver, listOf(uri))
                deleteRequestLauncher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
            }.onFailure {
                pendingDeleteTrashItem = null
                showInfo("Could not request device delete permission.")
            }
        } else {
            scope.launch {
                val deleted = withContext(Dispatchers.IO) {
                    runCatching { context.contentResolver.delete(uri, null, null) }.getOrDefault(0)
                }
                if (deleted > 0) {
                    repository.removeTrashRecord(item.mediaKey)
                    showInfo("Deleted \"${item.title}\" permanently.")
                } else {
                    repository.removeTrashRecord(item.mediaKey)
                    showInfo("Removed \"${item.title}\" from Recycle Bin.")
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!scanState.hasAllPermissions && !permissionRequested) {
            permissionRequested = true
            permissionLauncher.launch(MediaPermissionHelper.requiredPermissions())
        }
    }

    LaunchedEffect(activePlayerVideo, userPrefs.autoEnterPip) {
        onActivePlayerChanged(activePlayerVideo != null, userPrefs.autoEnterPip)
    }

    LaunchedEffect(externalMediaEvent?.id) {
        val event = externalMediaEvent ?: return@LaunchedEffect
        val resolved = withContext(Dispatchers.IO) {
            val queriedName = runCatching {
                context.contentResolver.query(
                    event.uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx)?.takeIf { it.isNotBlank() } else null
                    } else {
                        null
                    }
                }
            }.getOrNull()

            val fallbackName = event.uri.lastPathSegment
                ?.substringAfterLast('/')
                ?.takeIf { it.isNotBlank() }
                ?: "External Media"
            val displayName = queriedName ?: fallbackName
            val cleanTitle = event.titleExtra
                ?: displayName.substringBeforeLast('.').ifBlank { displayName }

            val mimeFromResolver = runCatching {
                context.contentResolver.getType(event.uri)
            }.getOrNull()
            val candidateMime = (event.mimeType ?: mimeFromResolver)
                ?.lowercase(java.util.Locale.US)
                ?.takeIf { it.isNotBlank() && it != "*/*" }
            val ext = displayName.substringAfterLast('.', "")
                .lowercase(java.util.Locale.US)
            val audioExtensions = setOf(
                "mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "wma", "amr", "alac", "mid", "midi",
            )
            val isAudio = candidateMime?.startsWith("audio/") == true ||
                (candidateMime?.startsWith("video/") != true && ext in audioExtensions)
            val finalMime = candidateMime ?: if (isAudio) "audio/*" else "video/*"
            Triple(isAudio, displayName to cleanTitle, finalMime)
        }

        val (isAudio, names, finalMime) = resolved
        val (displayName, cleanTitle) = names
        val ephemeralId = -(10_000L + event.id)
        val nowSec = System.currentTimeMillis() / 1000L

        if (isAudio) {
            val externalTrack = AudioItem(
                mediaStoreId = ephemeralId,
                contentUri = event.uri.toString(),
                displayName = displayName,
                title = cleanTitle,
                artist = "External",
                album = "Open With",
                albumId = 0L,
                bucketName = "External",
                sizeBytes = 0L,
                durationMs = 0L,
                mimeType = finalMime,
                dateModifiedSec = nowSec,
            )
            overlayRoute = OverlayRoute.None
            activeDetailVideo = null
            activePlayerVideo = null
            if (XPlayDestination.MUSIC !in visitedTabs) {
                visitedTabs = visitedTabs + XPlayDestination.MUSIC
            }
            selectedDestination = XPlayDestination.MUSIC
            ensureNotificationPermission()
            audioController.playAudioTrack(externalTrack, listOf(externalTrack))
            if (event.positionExtraMs > 0L) {
                audioController.seekTo(event.positionExtraMs)
            }
            showNowPlayingSheet = true
        } else {
            val externalVideo = VideoItem(
                mediaStoreId = ephemeralId,
                contentUri = event.uri.toString(),
                displayName = displayName,
                title = cleanTitle,
                bucketId = "external",
                bucketName = "External",
                relativePath = "",
                sizeBytes = 0L,
                durationMs = 0L,
                width = 0,
                height = 0,
                mimeType = finalMime,
                dateModifiedSec = nowSec,
                dateAddedSec = nowSec,
                progressMs = event.positionExtraMs.coerceAtLeast(0L),
            )
            overlayRoute = OverlayRoute.None
            activeDetailVideo = null
            launchVideoPlayer(externalVideo, startInPip = false)
        }
        onExternalMediaConsumed()
    }

    LaunchedEffect(sharedUrlEvent?.id) {
        val event = sharedUrlEvent ?: return@LaunchedEffect
        activePlayerVideo = null
        activeDetailVideo = null
        activeDownloadSheetInfo = null
        quickMenuVideo = null
        showNowPlayingSheet = false
        showEqualizerSheet = false
        showThemeSheet = false
        overlayRoute = OverlayRoute.None
        selectedDestination = XPlayDestination.VIDEOS
        searchState.resetQuery()
        searchState.query = event.url
        searchState.isOpen = true
        searchState.pendingAutoFetchUrl = event.url
        onSharedUrlConsumed()
    }


    val isRootVisible = overlayRoute == OverlayRoute.None &&
        !searchState.isOpen &&
        activeDetailVideo == null &&
        activePlayerVideo == null &&
        !isInPipMode

    val showMiniPlayer = isRootVisible &&
        hasActiveAudio &&
        (selectedDestination == XPlayDestination.VIDEOS || selectedDestination == XPlayDestination.MUSIC)

    val rootSurfaceColor = if (isInPipMode) Color.Black else canvas

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(rootSurfaceColor),
    ) {
        Scaffold(
            containerColor = rootSurfaceColor,
            bottomBar = {
                if (isRootVisible) {
                    XPlayBottomBar(
                        selectedDestination = selectedDestination,
                        onSelect = { dest ->
                            if (dest !in visitedTabs) {
                                visitedTabs = visitedTabs + dest
                            }
                            selectedDestination = dest
                        },
                    )
                }
            },
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .padding(horizontal = 20.dp)
                        .padding(bottom = if (showMiniPlayer) 74.dp else 12.dp),
                ) { data ->
                    Snackbar(
                        containerColor = MatteSurface,
                        contentColor = PrimaryWhite,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.border(1.dp, MatteHairline, RoundedCornerShape(14.dp)),
                        action = data.visuals.actionLabel?.let { label ->
                            {
                                TextButton(onClick = { data.performAction() }) {
                                    Text(
                                        text = label,
                                        color = XPlayThemeValues.tokens.accent,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        },
                    ) {
                        Text(text = data.visuals.message, fontSize = 13.sp)
                    }
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = innerPadding.calculateBottomPadding()),
            ) {
                // Keep-Alive Tab Container: preserves visited Compose trees in memory
                // and switches instantly with zero full-screen animation overdraw.
                val renderedTabs = if (selectedDestination in visitedTabs) visitedTabs else visitedTabs + selectedDestination
                Box(modifier = Modifier.fillMaxSize()) {
                    renderedTabs.forEach { destination ->
                        key(destination) {
                            val isActiveTab = destination == selectedDestination

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .zIndex(if (isActiveTab) 1f else 0f)
                                    .graphicsLayer {
                                        alpha = if (isActiveTab) 1f else 0f
                                    }
                                    .then(
                                        if (!isActiveTab) {
                                            Modifier
                                                .focusProperties { canFocus = false }
                                                .clearAndSetSemantics { }
                                                .pointerInput(Unit) {
                                                    awaitPointerEventScope {
                                                        while (true) {
                                                            awaitPointerEvent().changes.forEach { it.consume() }
                                                        }
                                                    }
                                                }
                                        } else {
                                            Modifier
                                        },
                                    ),
                            ) {
                                when (destination) {
                                    XPlayDestination.VIDEOS -> {
                                        HomeScreen(
                                            scanState = scanState,
                                            playlists = playlists,
                                            sortOrder = sortOrder,
                                            isGridLayout = isGridLayout,
                                            onSelectSortOrder = { repository.setVideoSortOrder(it) },
                                            onToggleGridLayout = { repository.setVideoGridLayout(!isGridLayout) },
                                            showVideoName = userPrefs.showVideoName,
                                            hideHistory = userPrefs.hideHistory,
                                            hasMiniPlayer = showMiniPlayer,
                                            ytDlpManager = ytDlpManager,
                                            onOpenDownloads = { overlayRoute = OverlayRoute.Downloads },
                                            onPlayRemoteStream = { remoteVideo ->
                                                launchVideoPlayer(remoteVideo, startInPip = false)
                                            },
                                            onOpenDownloadSheet = { info ->
                                                activeDownloadSheetInfo = info
                                            },
                                            onShowMessage = { msg -> showInfo(msg) },
                                            onOpenSearch = { searchState.isOpen = true },
                                            onRequestPermission = {
                                                permissionLauncher.launch(MediaPermissionHelper.requiredPermissions())
                                            },
                                            onOpenSettingsForPermission = onOpenAppSettings,
                                            onRescan = { repository.rescan() },
                                            onOpenVideoDetail = { video -> activeDetailVideo = video },
                                            onQuickMenu = { video -> quickMenuVideo = video },
                                            onHeroPlayClick = { video -> launchVideoPlayer(video, startInPip = false) },
                                            onHeroExtractMp3Click = { video -> triggerAudioExtraction(video) },
                                            onHeroPipClick = { video -> launchVideoPlayer(video, startInPip = true) },
                                            onCreatePlaylist = { name ->
                                                scope.launch {
                                                    repository.createPlaylist(name)
                                                    showInfo("Created playlist \"$name\".")
                                                }
                                            },
                                            onDeletePlaylist = { playlist ->
                                                scope.launch {
                                                    repository.deletePlaylist(playlist)
                                                    showInfo("Deleted playlist \"${playlist.name}\".")
                                                }
                                            },
                                            onHideFolder = { bucketName ->
                                                scope.launch {
                                                    repository.toggleFolderHidden(bucketName)
                                                    snackbarHostState.currentSnackbarData?.dismiss()
                                                    val res = snackbarHostState.showSnackbar(
                                                        message = "Hid folder \"$bucketName\"",
                                                        actionLabel = "Undo",
                                                        duration = SnackbarDuration.Short,
                                                    )
                                                    if (res == SnackbarResult.ActionPerformed) {
                                                        repository.toggleFolderHidden(bucketName)
                                                    }
                                                }
                                            },
                                        )
                                    }

                                    XPlayDestination.MUSIC -> {
                                        MusicScreen(
                                            scanState = scanState,
                                            audioStateFlow = audioController.state,
                                            sleepTimerState = sleepTimerState,
                                            isTabActive = isActiveTab,
                                            onRequestPermission = {
                                                permissionLauncher.launch(MediaPermissionHelper.requiredPermissions())
                                            },
                                            onPlayTrack = { track, queue ->
                                                ensureNotificationPermission()
                                                audioController.playAudioTrack(track, queue)
                                            },
                                            onPlayNext = { track ->
                                                ensureNotificationPermission()
                                                audioController.playNextInQueue(track)
                                                showInfo("Queued \"${track.title}\" to play next.")
                                            },
                                            onAddToPlaylist = { track ->
                                                playlistTarget = PlaylistTarget.Audio(track)
                                            },
                                            onMoveToVault = { track -> moveAudioToVault(track) },
                                            onMoveToRecycleBin = { track ->
                                                scope.launch {
                                                    repository.moveAudioToTrash(track)
                                                    showInfo("Moved \"${track.title}\" to Recycle Bin.")
                                                }
                                            },
                                            onTogglePlayPause = { audioController.togglePlayPause() },
                                            onToggleShuffle = {
                                                val wasEnabled = audioController.state.value.isShuffleEnabled
                                                audioController.toggleShuffle()
                                                showInfo(if (!wasEnabled) "Shuffle enabled." else "Shuffle off.")
                                            },
                                            onEqualizerClick = { showEqualizerSheet = true },
                                            onSelectSleepTimer = { option ->
                                                audioController.setSleepTimer(option)
                                                showInfo(
                                                    if (option.label == "Off") "Sleep timer turned off."
                                                    else "Sleep timer set: ${option.label}",
                                                )
                                            },
                                        )
                                    }

                                    XPlayDestination.VAULT -> {
                                        VaultScreen(
                                            isPinConfigured = userPrefs.vaultPinHash != null && userPrefs.vaultPinSalt != null,
                                            unlockMode = vaultUnlockMode,
                                            isTabActive = isActiveTab,
                                            isBusy = isVaultBusy,
                                            vaultItems = vaultItems,
                                            availableVideos = scanState.videos,
                                            availableAudio = scanState.audioTracks,
                                            vaultBiometricEnabled = userPrefs.vaultBiometricEnabled,
                                            isDecoyPinConfigured = userPrefs.vaultDecoyPinHash != null && userPrefs.vaultDecoyPinSalt != null,
                                            onSetPin = { pin ->
                                                val (hash, salt) = vaultManager.hashPin(pin)
                                                scope.launch {
                                                    repository.updatePrefs {
                                                        it.copy(vaultPinHash = hash, vaultPinSalt = salt)
                                                    }
                                                    onVaultUnlockModeChanged(VaultUnlockMode.REAL)
                                                    showInfo("Vault PIN created.")
                                                }
                                            },
                                            onVerifyPin = { pin ->
                                                val h = userPrefs.vaultPinHash
                                                val s = userPrefs.vaultPinSalt
                                                h != null && s != null && vaultManager.verifyPin(pin, h, s)
                                            },
                                            onVerifyDecoyPin = { pin ->
                                                val h = userPrefs.vaultDecoyPinHash
                                                val s = userPrefs.vaultDecoyPinSalt
                                                h != null && s != null && vaultManager.verifyPin(pin, h, s)
                                            },
                                            onSetBiometricEnabled = { enabled ->
                                                scope.launch {
                                                    repository.updatePrefs {
                                                        it.copy(vaultBiometricEnabled = enabled)
                                                    }
                                                }
                                            },
                                            onSetDecoyPin = { pin ->
                                                val (hash, salt) = vaultManager.hashPin(pin)
                                                scope.launch {
                                                    repository.updatePrefs {
                                                        it.copy(vaultDecoyPinHash = hash, vaultDecoyPinSalt = salt)
                                                    }
                                                    showInfo("Decoy PIN saved.")
                                                }
                                            },
                                            onRemoveDecoyPin = {
                                                scope.launch {
                                                    repository.updatePrefs {
                                                        it.copy(vaultDecoyPinHash = null, vaultDecoyPinSalt = null)
                                                    }
                                                    showInfo("Decoy PIN removed.")
                                                }
                                            },
                                            onUnlocked = { onVaultUnlockModeChanged(VaultUnlockMode.REAL) },
                                            onDecoyUnlocked = { onVaultUnlockModeChanged(VaultUnlockMode.DECOY) },
                                            onLockNow = {
                                                onVaultUnlockModeChanged(VaultUnlockMode.LOCKED)
                                                showInfo("Vault locked.")
                                            },
                                            onLockVideo = { video -> moveVideoToVault(video) },
                                            onLockAudio = { track -> moveAudioToVault(track) },
                                            onPlayVaultItem = { item -> playVaultItem(item) },
                                            onRestoreVaultItem = { item ->
                                                scope.launch {
                                                    isVaultBusy = true
                                                    val res = vaultManager.restoreToPublicMedia(item)
                                                    isVaultBusy = false
                                                    res.onSuccess {
                                                        repository.rescan()
                                                        showInfo("Restored \"${item.originalDisplayName}\" to library.")
                                                    }.onFailure { err ->
                                                        showInfo(err.localizedMessage ?: "Failed to restore item.")
                                                    }
                                                }
                                            },
                                            onDeleteVaultItem = { item ->
                                                scope.launch {
                                                    vaultManager.deletePermanently(item)
                                                    showInfo("Deleted \"${item.originalDisplayName}\" permanently.")
                                                }
                                            },
                                        )
                                    }

                                    XPlayDestination.ME -> {
                                        MeScreen(
                                            scanState = scanState,
                                            storageStats = storageStats,
                                            isTabActive = isActiveTab,
                                            onRescanClick = {
                                                repository.rescan()
                                                showInfo("Rescanning local MediaStore…")
                                            },
                                            onAction = { action ->
                                                when (action) {
                                                    MeAction.DOWNLOADS -> overlayRoute = OverlayRoute.Downloads
                                                    MeAction.MP3_CONVERTER -> overlayRoute = OverlayRoute.Mp3Converter
                                                    MeAction.PRIVACY -> {
                                                        visitedTabs = visitedTabs + XPlayDestination.VAULT
                                                        selectedDestination = XPlayDestination.VAULT
                                                    }
                                                    MeAction.FILE_TRANSFER -> overlayRoute = OverlayRoute.FileTransfer
                                                    MeAction.MEDIA_MANAGE -> overlayRoute = OverlayRoute.MediaManage
                                                    MeAction.THEME -> showThemeSheet = true
                                                    MeAction.HISTORY -> overlayRoute = OverlayRoute.History
                                                    MeAction.CLEAN -> overlayRoute = OverlayRoute.Clean
                                                    MeAction.PLAYLISTS -> overlayRoute = OverlayRoute.Playlists
                                                    MeAction.NETWORK_STREAM -> overlayRoute = OverlayRoute.NetworkStream
                                                    MeAction.WIFI_DROP -> overlayRoute = OverlayRoute.WiFiDrop
                                                    MeAction.SETTINGS -> overlayRoute = OverlayRoute.Settings(SettingsSubRoute.HUB)
                                                    MeAction.RECYCLE_BIN -> overlayRoute = OverlayRoute.RecycleBin
                                                    MeAction.HELP_FEEDBACK -> overlayRoute = OverlayRoute.HelpFeedback
                                                    MeAction.ABOUT -> overlayRoute = OverlayRoute.About
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Now-Playing Mini-Player Bar with opaque bottom backdrop down to the bottom navigation bar
                AnimatedVisibility(
                    visible = showMiniPlayer,
                    enter = fadeIn(tween(140, easing = XPlayEaseOutStrong)),
                    exit = fadeOut(tween(100, easing = XPlayEaseOutStrong)),
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color.Transparent,
                                    0.32f to canvas.copy(alpha = 0.92f),
                                    0.55f to canvas,
                                    1.0f to canvas,
                                ),
                            )
                            .padding(top = 10.dp),
                    ) {
                        FloatingAudioMiniPlayer(
                            audioStateFlow = audioController.state,
                            onPrevious = { audioController.skipPrevious() },
                            onTogglePlayPause = { audioController.togglePlayPause() },
                            onNext = { audioController.skipNext() },
                            onClickBar = { showNowPlayingSheet = true },
                        )
                    }
                }
            }
        }

        // Full-screen Me / Settings Sub-screens (docked bar hidden) with smooth slide+fade transitions
        AnimatedContent(
            targetState = overlayRoute,
            transitionSpec = {
                when {
                    targetState != OverlayRoute.None && initialState == OverlayRoute.None -> {
                        (slideInHorizontally(
                            animationSpec = tween(220, easing = FastOutSlowInEasing),
                            initialOffsetX = { it / 4 },
                        ) + fadeIn(tween(180, easing = FastOutSlowInEasing))) togetherWith
                            fadeOut(tween(120, easing = FastOutSlowInEasing))
                    }
                    targetState == OverlayRoute.None -> {
                        fadeIn(tween(120, easing = FastOutSlowInEasing)) togetherWith
                            (slideOutHorizontally(
                                animationSpec = tween(200, easing = FastOutSlowInEasing),
                                targetOffsetX = { it / 4 },
                            ) + fadeOut(tween(150, easing = FastOutSlowInEasing)))
                    }
                    else -> {
                        (slideInHorizontally(
                            animationSpec = tween(200, easing = FastOutSlowInEasing),
                            initialOffsetX = { it / 5 },
                        ) + fadeIn(tween(160, easing = FastOutSlowInEasing))) togetherWith
                            (slideOutHorizontally(
                                animationSpec = tween(180, easing = FastOutSlowInEasing),
                                targetOffsetX = { -it / 5 },
                            ) + fadeOut(tween(120, easing = FastOutSlowInEasing)))
                    }
                }
            },
            label = "overlayRouteTransition",
        ) { route ->
            when (route) {
                OverlayRoute.None -> Unit

            OverlayRoute.Downloads -> DownloadsSubScreen(
                scanState = scanState,
                ytDlpDownloads = ytDlpDownloads,
                liveStates = ytDlpLiveStates,
                onOpenDownloadsCleanup = { ytDlpDownloadManager.cleanOrphanedTempFilesAsync() },
                onCancelDownload = { id ->
                    ytDlpDownloadManager.cancelDownload(id)
                    showInfo("Download cancelled.")
                },
                onRetryDownload = { item ->
                    ensureNotificationPermission()
                    ytDlpDownloadManager.retryDownload(item)
                    showInfo("Retrying \"${item.title}\"…")
                },
                onErrorFixAction = { item, action ->
                    ensureNotificationPermission()
                    ytDlpDownloadManager.applyErrorFixAction(
                        entity = item,
                        action = action,
                        onMessage = { msg -> showInfo(msg) },
                    )
                    when (action) {
                        com.xplay.media.network.ErrorFixAction.UPDATE_AND_RETRY -> Unit
                        com.xplay.media.network.ErrorFixAction.RETRY ->
                            showInfo("Retrying \"${item.title}\"…")
                        com.xplay.media.network.ErrorFixAction.TRY_720P ->
                            showInfo("Retrying in 720p MP4…")
                        com.xplay.media.network.ErrorFixAction.TRY_AUTO_MP4 ->
                            showInfo("Retrying with compatible MP4…")
                        com.xplay.media.network.ErrorFixAction.TRY_AUDIO ->
                            showInfo("Downloading as Audio (MP3)…")
                    }
                },
                onRemoveDownloadRecord = { id ->
                    ytDlpDownloadManager.removeRecord(id)
                },
                onDeleteCompleted = { pathOrUri, displayName, isVideo, recordId ->
                    scope.launch {
                        when (val out = ytDlpDownloadManager.deleteDownloadedItem(pathOrUri, displayName, isVideo, recordId)) {
                            DownloadDeleteOutcome.Deleted -> {
                                showInfo("Deleted \"$displayName\".")
                            }
                            is DownloadDeleteOutcome.NeedsConfirmation -> {
                                pendingDownloadDelete = PendingDownloadDelete(
                                    recordId = recordId,
                                    displayName = displayName,
                                    scannedPath = pathOrUri?.takeIf { !it.startsWith("content://", ignoreCase = true) },
                                )
                                downloadDeleteLauncher.launch(
                                    IntentSenderRequest.Builder(out.intentSender).build(),
                                )
                            }
                            is DownloadDeleteOutcome.Failed -> {
                                showInfo(out.message)
                            }
                        }
                    }
                },
                onShowMessage = { msg -> showInfo(msg) },
                onPlayVideo = { launchVideoPlayer(it) },
                onPlayAudio = { track, queue ->
                    ensureNotificationPermission()
                    audioController.playAudioTrack(track, queue)
                },
                onBack = { overlayRoute = OverlayRoute.None },
            )

            OverlayRoute.Mp3Converter -> Mp3ConverterSubScreen(
                videos = scanState.videos,
                extractedAudio = scanState.allAudioRaw.filter { it.isExtracted },
                tasks = extractionTasks,
                onExtractVideo = { triggerAudioExtraction(it) },
                onPlayAudio = { track, queue ->
                    ensureNotificationPermission()
                    audioController.playAudioTrack(track, queue)
                },
                onBack = { overlayRoute = OverlayRoute.None },
            )

            OverlayRoute.FileTransfer -> FileTransferSubScreen(
                scanState = scanState,
                onBack = { overlayRoute = OverlayRoute.None },
            )

            OverlayRoute.MediaManage -> MediaManageSubScreen(
                folders = scanState.managedFolders,
                onToggleFolderHidden = { bucketName ->
                    scope.launch { repository.toggleFolderHidden(bucketName) }
                },
                onShowAllFolders = {
                    scope.launch {
                        repository.showAllFolders()
                        showInfo("All folders are now visible.")
                    }
                },
                onBack = { overlayRoute = OverlayRoute.None },
            )

            OverlayRoute.History -> HistorySubScreen(
                history = historyItems,
                scanState = scanState,
                onResumeVideo = { launchVideoPlayer(it) },
                onResumeAudio = { track ->
                    ensureNotificationPermission()
                    audioController.playAudioTrack(track, listOf(track))
                },
                onDeleteEntry = { key -> scope.launch { repository.deleteHistoryItem(key) } },
                onClearAll = {
                    scope.launch {
                        repository.clearHistory()
                        showInfo("History cleared.")
                    }
                },
                onBack = { overlayRoute = OverlayRoute.None },
            )

            OverlayRoute.Clean -> CleanSubScreen(
                scanState = scanState,
                onMoveVideoToTrash = { video ->
                    scope.launch {
                        repository.moveVideoToTrash(video)
                        showInfo("Moved \"${video.title}\" to Recycle Bin.")
                    }
                },
                onMoveAudioToTrash = { track ->
                    scope.launch {
                        repository.moveAudioToTrash(track)
                        showInfo("Moved \"${track.title}\" to Recycle Bin.")
                    }
                },
                onMessage = { showInfo(it) },
                onBack = { overlayRoute = OverlayRoute.None },
            )

            OverlayRoute.Playlists -> PlaylistsManagerSubScreen(
                playlists = playlists,
                scanState = scanState,
                onCreatePlaylist = { name ->
                    scope.launch { repository.createPlaylist(name) }
                },
                onRenamePlaylist = { id, name ->
                    scope.launch { repository.renamePlaylist(id, name) }
                },
                onDeletePlaylist = { pl ->
                    scope.launch { repository.deletePlaylist(pl) }
                },
                onAddVideoToPlaylist = { id, video ->
                    scope.launch {
                        repository.addVideoToPlaylist(id, video)
                        showInfo("Added \"${video.title}\" to playlist.")
                    }
                },
                onAddAudioToPlaylist = { id, track ->
                    scope.launch {
                        repository.addAudioToPlaylist(id, track)
                        showInfo("Added \"${track.title}\" to playlist.")
                    }
                },
                onRemoveFromPlaylist = { id, key ->
                    scope.launch { repository.removeItemFromPlaylist(id, key) }
                },
                onPlayVideo = { launchVideoPlayer(it) },
                onPlayAudio = { track, queue ->
                    ensureNotificationPermission()
                    audioController.playAudioTrack(track, queue)
                },
                onBack = { overlayRoute = OverlayRoute.None },
            )

            OverlayRoute.NetworkStream -> {
                val recentStreams = remember(userPrefs.recentStreamsJson) {
                    RecentStreamsCodec.parse(userPrefs.recentStreamsJson)
                }
                val smbServers = remember(userPrefs.smbServersJson) {
                    SmbServersCodec.parse(userPrefs.smbServersJson).also {
                        SmbSessionRegistry.syncServers(it)
                    }
                }
                NetworkStreamScreen(
                    recentStreams = recentStreams,
                    smbServers = smbServers,
                    onPlayStream = { url, title, mimeType ->
                        scope.launch {
                            repository.updatePrefs {
                                it.copy(
                                    recentStreamsJson = RecentStreamsCodec.addOrBump(it.recentStreamsJson, url),
                                )
                            }
                        }
                        val nowSec = System.currentTimeMillis() / 1000L
                        val streamVideo = VideoItem(
                            mediaStoreId = -(20_000L + (System.currentTimeMillis() % 1_000_000L)),
                            contentUri = url,
                            displayName = title,
                            title = title,
                            bucketId = "network_stream",
                            bucketName = "Network Stream",
                            relativePath = "",
                            sizeBytes = 0L,
                            durationMs = 0L,
                            width = 0,
                            height = 0,
                            mimeType = mimeType,
                            dateModifiedSec = nowSec,
                            dateAddedSec = nowSec,
                        )
                        launchVideoPlayer(streamVideo, startInPip = false)
                    },
                    onPlaySmbMedia = { uri, title, mimeType, sizeBytes, isAudio ->
                        val nowSec = System.currentTimeMillis() / 1000L
                        val smbVideo = VideoItem(
                            mediaStoreId = -(30_000L + (System.currentTimeMillis() % 1_000_000L)),
                            contentUri = uri,
                            displayName = title,
                            title = title,
                            bucketId = "smb_lan",
                            bucketName = if (isAudio) "SMB Audio" else "Local Network",
                            relativePath = "",
                            sizeBytes = sizeBytes,
                            durationMs = 0L,
                            width = 0,
                            height = 0,
                            mimeType = mimeType,
                            dateModifiedSec = nowSec,
                            dateAddedSec = nowSec,
                        )
                        launchVideoPlayer(smbVideo, startInPip = false)
                    },
                    onSaveSmbServer = { config ->
                        scope.launch {
                            repository.updatePrefs { prefs ->
                                val updated = SmbServersCodec.parse(prefs.smbServersJson)
                                    .filterNot { it.id == config.id } + config
                                prefs.copy(smbServersJson = SmbServersCodec.serialize(updated))
                            }
                            showInfo("Saved SMB server \"${config.name}\".")
                        }
                    },
                    onDeleteSmbServer = { serverId ->
                        scope.launch {
                            repository.updatePrefs { prefs ->
                                val updated = SmbServersCodec.parse(prefs.smbServersJson)
                                    .filterNot { it.id == serverId }
                                prefs.copy(smbServersJson = SmbServersCodec.serialize(updated))
                            }
                            showInfo("Removed SMB server.")
                        }
                    },
                    onRemoveRecent = { url ->
                        scope.launch {
                            repository.updatePrefs {
                                it.copy(
                                    recentStreamsJson = RecentStreamsCodec.remove(it.recentStreamsJson, url),
                                )
                            }
                        }
                    },
                    onClearRecent = {
                        scope.launch {
                            repository.updatePrefs { it.copy(recentStreamsJson = "") }
                            showInfo("Recent streams cleared.")
                        }
                    },
                    onBack = { overlayRoute = OverlayRoute.None },
                )
            }

            OverlayRoute.WiFiDrop -> WiFiDropScreen(
                videos = scanState.videos,
                audioTracks = scanState.audioTracks,
                onMediaUploaded = { repository.rescan() },
                onShowMessage = { showInfo(it) },
                onBack = { overlayRoute = OverlayRoute.None },
            )

            OverlayRoute.RecycleBin -> RecycleBinSubScreen(
                trashItems = trashItems,
                onRestore = { item ->
                    scope.launch {
                        repository.restoreFromTrash(item.mediaKey)
                        showInfo("Restored \"${item.title}\".")
                    }
                },
                onDeletePermanently = { item -> permanentlyDeleteTrashItem(item) },
                onBack = { overlayRoute = OverlayRoute.None },
            )

            OverlayRoute.HelpFeedback -> HelpFeedbackSubScreen(
                onBack = { overlayRoute = OverlayRoute.None },
            )

            OverlayRoute.About -> AboutSubScreen(
                onBack = { overlayRoute = OverlayRoute.None },
            )

            is OverlayRoute.Settings -> SettingsFlowScreen(
                route = route.sub,
                prefs = userPrefs,
                onNavigate = { nextSub -> overlayRoute = OverlayRoute.Settings(nextSub) },
                onUpdatePrefs = { transform -> scope.launch { repository.updatePrefs(transform) } },
                onClearHistory = {
                    scope.launch {
                        repository.clearHistory()
                        showInfo("Watch history cleared.")
                    }
                },
                onOpenMediaManage = { overlayRoute = OverlayRoute.MediaManage },
                onOpenVault = {
                    overlayRoute = OverlayRoute.None
                    selectedDestination = XPlayDestination.VAULT
                },
                onResetVaultPin = {
                    scope.launch {
                        repository.updatePrefs {
                            it.copy(
                                vaultPinHash = null,
                                vaultPinSalt = null,
                                vaultBiometricEnabled = false,
                                vaultDecoyPinHash = null,
                                vaultDecoyPinSalt = null,
                            )
                        }
                        onVaultUnlockModeChanged(VaultUnlockMode.LOCKED)
                    }
                },
                onOpenClean = { overlayRoute = OverlayRoute.Clean },
                onOpenRecycleBin = { overlayRoute = OverlayRoute.RecycleBin },
                onOpenAbout = { overlayRoute = OverlayRoute.About },
                onPickExportFolder = { exportFolderLauncher.launch(null) },
                onBack = { overlayRoute = OverlayRoute.None },
            )
            }
        }

        // Video Preview Reel -> Swipe-Up Blurred Mini-Player Detail Sheet
        AnimatedVisibility(
            visible = activeDetailVideo != null && activePlayerVideo == null,
            enter = fadeIn(tween(220, easing = XPlayEaseOutStrong)) +
                scaleIn(initialScale = 0.96f, animationSpec = tween(260, easing = XPlayEaseOutStrong)),
            exit = fadeOut(tween(180, easing = XPlayEaseOutStrong)) +
                scaleOut(targetScale = 0.96f, animationSpec = tween(180, easing = XPlayEaseOutStrong)),
        ) {
            activeDetailVideo?.let { video ->
                val freshVideo = scanState.videos.firstOrNull { it.mediaKey == video.mediaKey } ?: video
                VideoDetailOverlay(
                    initialVideo = freshVideo,
                    allVideos = scanState.videos,
                    allAudio = scanState.audioTracks,
                    folders = scanState.videoFolders,
                    vaultCount = vaultItems.size,
                    onDismiss = { activeDetailVideo = null },
                    onPlayVideo = { target -> launchVideoPlayer(target, startInPip = false) },
                    onExtractMp3 = { triggerAudioExtraction(freshVideo) },
                    onMoveToVault = { moveVideoToVault(freshVideo) },
                    onQuickMenu = { item -> quickMenuVideo = item },
                    onPlayAudio = { track, queue ->
                        ensureNotificationPermission()
                        audioController.playAudioTrack(track, queue)
                    },
                    onOpenMusicTab = {
                        activeDetailVideo = null
                        selectedDestination = XPlayDestination.MUSIC
                    },
                    onOpenVaultTab = {
                        activeDetailVideo = null
                        selectedDestination = XPlayDestination.VAULT
                    },
                )
            }
        }

        // Hoisted Material 3 Search & URL Fetch Overlay (preserved across FullScreenVideoPlayer open/close)
        AnimatedVisibility(
            visible = searchState.isOpen &&
                overlayRoute == OverlayRoute.None &&
                activeDetailVideo == null &&
                activePlayerVideo == null,
            enter = fadeIn(tween(160, easing = XPlayEaseOutStrong)),
            exit = fadeOut(tween(120, easing = XPlayEaseOutStrong)),
        ) {
            HomeSearchOverlay(
                state = searchState,
                videos = scanState.sortedVideos,
                ytDlpManager = ytDlpManager,
                onDismiss = { searchState.isOpen = false },
                onVideoClick = { video ->
                    searchState.isOpen = false
                    activeDetailVideo = video
                },
                onQuickMenu = { video -> quickMenuVideo = video },
                onOpenDownloads = {
                    searchState.isOpen = false
                    overlayRoute = OverlayRoute.Downloads
                },
                onPlayRemoteStream = { remoteVideo ->
                    // Keep searchState.isOpen = true and preserve fetchedInfo/query so closing playback returns here
                    launchVideoPlayer(remoteVideo, startInPip = false)
                },
                onOpenDownloadSheet = { info ->
                    activeDownloadSheetInfo = info
                },
                onShowMessage = { msg -> showInfo(msg) },
                isInPipMode = isInPipMode,
            )
        }

        // Full-Screen FFmpeg Gesture Video Player + Native PiP Window
        AnimatedVisibility(
            visible = activePlayerVideo != null,
            enter = fadeIn(tween(180, easing = XPlayEaseOutStrong)),
            exit = fadeOut(tween(160, easing = XPlayEaseOutStrong)),
        ) {
            activePlayerVideo?.let { video ->
                val freshVideo = scanState.videos.firstOrNull { it.mediaKey == video.mediaKey } ?: video
                val folderQueue = remember(freshVideo, scanState.videos) {
                    val sameFolder = scanState.videos.filter { it.bucketId == freshVideo.bucketId }
                    if (sameFolder.size > 1) sameFolder else scanState.videos
                }
                val currentIdx = remember(freshVideo, folderQueue) {
                    folderQueue.indexOfFirst { it.mediaKey == freshVideo.mediaKey }
                }
                val prevFolderVideo = if (currentIdx > 0) folderQueue[currentIdx - 1] else null
                val nextFolderVideo = if (currentIdx >= 0 && currentIdx + 1 < folderQueue.size) {
                    folderQueue[currentIdx + 1]
                } else {
                    null
                }
                FullScreenVideoPlayer(
                    video = freshVideo,
                    repository = repository,
                    userPrefs = userPrefs,
                    isInPipMode = isInPipMode,
                    enterPipOnLaunch = enterPipOnLaunch,
                    pipCommandEvent = pipCommandEvent,
                    onPipStateChanged = onPipStateChanged,
                    onEnterPip = onEnterPip,
                    onPlayAsAudio = { posMs ->
                        ensureNotificationPermission()
                        audioController.playVideoAsAudio(freshVideo, posMs)
                        activePlayerVideo = null
                        enterPipOnLaunch = false
                        showInfo("Switched \"${freshVideo.title}\" to background audio.")
                    },
                    folderQueue = folderQueue,
                    onPlayPrevVideo = if (prevFolderVideo != null) {
                        { launchVideoPlayer(prevFolderVideo, startInPip = false) }
                    } else {
                        null
                    },
                    onPlayNextVideo = if (nextFolderVideo != null) {
                        { launchVideoPlayer(nextFolderVideo, startInPip = false) }
                    } else {
                        null
                    },
                    onSelectQueueVideo = { target ->
                        launchVideoPlayer(target, startInPip = false)
                    },
                    isFavorite = freshVideo.mediaKey in favoriteKeys,
                    onToggleFavorite = {
                        scope.launch {
                            repository.toggleFavorite(freshVideo.mediaKey, MediaKind.VIDEO)
                        }
                    },
                    onDismiss = {
                        activePlayerVideo = null
                        enterPipOnLaunch = false
                    },
                )
            }
        }

        // YTDLnis (yt-dlp + ffmpeg) Material 3 Download Configuration Sheet
        activeDownloadSheetInfo?.let { info ->
            YtDlpDownloadSheet(
                mediaInfo = info,
                onDismiss = { activeDownloadSheetInfo = null },
                onStartDownload = { config ->
                    ensureNotificationPermission()
                    ytDlpDownloadManager.enqueueDownload(config)
                    showInfo("Downloading \"${config.title}\"…")
                    overlayRoute = OverlayRoute.Downloads
                },
                onShowMessage = { msg -> showInfo(msg) },
            )
        }

        // Home card "..." Quick Menu Bottom Sheet (7 real actions)
        quickMenuVideo?.let { video ->
            QuickMenuSheet(
                video = video,
                onDismiss = { quickMenuVideo = null },
                onPlay = { launchVideoPlayer(video, startInPip = false) },
                onExtractMp3 = { triggerAudioExtraction(video) },
                onMoveToVault = { moveVideoToVault(video) },
                onAddToPlaylist = { playlistTarget = PlaylistTarget.Video(video) },
                onShare = { shareVideo(context, video) },
                onShowInfo = { activeDetailVideo = video },
                onMoveToRecycleBin = {
                    scope.launch {
                        repository.moveVideoToTrash(video)
                        showInfo("Moved \"${video.title}\" to Recycle Bin.")
                    }
                },
            )
        }

        // Shared Add to Playlist Sheet (Videos & Audio)
        playlistTarget?.let { target ->
            val title = when (target) {
                is PlaylistTarget.Video -> target.item.title
                is PlaylistTarget.Audio -> target.item.title
            }
            AddToPlaylistSheet(
                targetTitle = title,
                playlists = playlists,
                onDismiss = { playlistTarget = null },
                onCreateAndAdd = { name ->
                    scope.launch {
                        val id = repository.createPlaylist(name)
                        if (id > 0L) {
                            when (target) {
                                is PlaylistTarget.Video -> repository.addVideoToPlaylist(id, target.item)
                                is PlaylistTarget.Audio -> repository.addAudioToPlaylist(id, target.item)
                            }
                            showInfo("Added to \"$name\".")
                        }
                    }
                },
                onAddToExisting = { playlistId ->
                    scope.launch {
                        when (target) {
                            is PlaylistTarget.Video -> repository.addVideoToPlaylist(playlistId, target.item)
                            is PlaylistTarget.Audio -> repository.addAudioToPlaylist(playlistId, target.item)
                        }
                        val name = playlists.firstOrNull { it.playlist.id == playlistId }?.playlist?.name ?: "playlist"
                        showInfo("Added to \"$name\".")
                    }
                },
            )
        }

        // Real 5-band Equalizer & Bass Boost Sheet
        if (showEqualizerSheet) {
            AudioEqualizerSheet(
                eqStateFlow = equalizerManager.state,
                onToggleEnabled = { equalizerManager.setEnabled(it) },
                onSelectPreset = { equalizerManager.applyPreset(it) },
                onBandChange = { idx, frac -> equalizerManager.setBandLevel(idx, frac) },
                onBassBoostChange = { equalizerManager.setBassBoost(it) },
                onDismiss = { showEqualizerSheet = false },
            )
        }

        // Expanded Now-Playing Audio Sheet (Seek, Repeat/Shuffle, Speed, inline Queue & EQ)
        if (showNowPlayingSheet) {
            ExpandedNowPlayingSheet(
                audioStateFlow = audioController.state,
                eqStateFlow = equalizerManager.state,
                skipSilenceEnabled = userPrefs.skipSilenceEnabled,
                onToggleSkipSilence = { enabled ->
                    scope.launch {
                        repository.updatePrefs { it.copy(skipSilenceEnabled = enabled) }
                    }
                },
                onSeekTo = { audioController.seekTo(it) },
                onTogglePlayPause = { audioController.togglePlayPause() },
                onPrevious = { audioController.skipPrevious() },
                onNext = { audioController.skipNext() },
                onToggleShuffle = { audioController.toggleShuffle() },
                onToggleRepeat = { audioController.toggleRepeatMode() },
                onSelectSpeed = { audioController.setPlaybackSpeed(it) },
                onSelectQueueItem = { audioController.jumpToQueueIndex(it) },
                onToggleEqEnabled = { equalizerManager.setEnabled(it) },
                onSelectEqPreset = { equalizerManager.applyPreset(it) },
                onEqBandChange = { idx, frac -> equalizerManager.setBandLevel(idx, frac) },
                onBassBoostChange = { equalizerManager.setBassBoost(it) },
                onDismiss = { showNowPlayingSheet = false },
            )
        }

        // Live Theme & Appearance Picker Sheet
        if (showThemeSheet) {
            ThemePickerSheet(
                prefs = userPrefs,
                onUpdatePrefs = { transform -> scope.launch { repository.updatePrefs(transform) } },
                onDismiss = { showThemeSheet = false },
            )
        }

        // Auto-update ModalBottomSheet & unknown-sources install permission dialog
        AppUpdateDialogs(state = appUpdateState)

        // Seamless pure-black opening splash overlay (plays once per cold start; removed on finish)
        if (showSplash) {
            XPlaySplashOverlay(onFinished = onSplashFinished)
        }
    }
}
