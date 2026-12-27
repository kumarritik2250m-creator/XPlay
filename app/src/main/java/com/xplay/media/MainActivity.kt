package com.xplay.media

import android.Manifest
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
import android.media.audiofx.AudioEffect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.Coil
import com.xplay.media.data.db.UserPrefsEntity
import com.xplay.media.data.model.VideoItem
import com.xplay.media.data.permission.MediaPermissionHelper
import com.xplay.media.data.repository.MediaRepository
import com.xplay.media.playback.AudioPlaybackController
import com.xplay.media.ui.components.AddToPlaylistSheet
import com.xplay.media.ui.components.FloatingNavCapsule
import com.xplay.media.ui.components.QuickMenuSheet
import com.xplay.media.ui.components.XPlayDestination
import com.xplay.media.ui.components.XPlayEaseOutStrong
import com.xplay.media.ui.detail.VideoDetailOverlay
import com.xplay.media.ui.home.HomeScreen
import com.xplay.media.ui.music.FloatingAudioMiniPlayer
import com.xplay.media.ui.music.MusicScreen
import com.xplay.media.ui.placeholders.VaultPlaceholderScreen
import com.xplay.media.ui.player.FullScreenVideoPlayer
import com.xplay.media.ui.player.PipCommand
import com.xplay.media.ui.player.PipCommandEvent
import com.xplay.media.ui.settings.SettingsScreen
import com.xplay.media.ui.theme.BorderGlass
import com.xplay.media.ui.theme.CanvasHome
import com.xplay.media.ui.theme.PrimaryWhite
import com.xplay.media.ui.theme.SurfaceGlassSheet
import com.xplay.media.ui.theme.XPlayTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * XPlay root activity hosting:
 * - Home Screen (00_home_screen.png) + floating bottom navigation capsule
 * - Video Preview / Swipe-Up Blurred Detail Sheet (01-03)
 * - Full-Screen FFmpeg Gesture Video Player + Native PiP Floating Window
 * - Background Audio MediaSessionService + Music Tab & Sleep Timer
 * - Settings Tab backed by Room UserPrefs
 */
class MainActivity : ComponentActivity() {

    private val repository by lazy { (application as XPlayApp).mediaRepository }
    private val audioController by lazy { (application as XPlayApp).audioController }

    private val isInPipModeState = mutableStateOf(false)
    private val pipCommandEventState = mutableStateOf<PipCommandEvent?>(null)
    private var pipCommandCounter = 0L

    private var hasActiveVideoPlayer = false
    private var autoEnterPipEnabled = true
    private var currentVideoWidth = 16
    private var currentVideoHeight = 9
    private var currentVideoPlaying = false

    private val pipReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val command = when (intent?.action) {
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
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        val filter = IntentFilter().apply {
            addAction(ACTION_PIP_REWIND)
            addAction(ACTION_PIP_PLAY_PAUSE)
            addAction(ACTION_PIP_FORWARD)
        }
        ContextCompat.registerReceiver(
            this,
            pipReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        setContent {
            XPlayTheme {
                XPlayRootShell(
                    repository = repository,
                    audioController = audioController,
                    isInPipMode = isInPipModeState.value,
                    pipCommandEvent = pipCommandEventState.value,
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

    override fun onResume() {
        super.onResume()
        repository.refreshPermissionStatus(triggerScanIfGranted = true)
        audioController.ensureConnected()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Auto-PiP on Home press (handles API 26–30 reliably alongside setAutoEnterEnabled on API 31+)
        if (hasActiveVideoPlayer && autoEnterPipEnabled && currentVideoPlaying && !isInPictureInPictureMode) {
            enterXPlayPipMode()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState.value = isInPictureInPictureMode
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(pipReceiver) }
        super.onDestroy()
    }

    private fun enterXPlayPipMode() {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        runCatching {
            val params = buildPipParams(
                width = currentVideoWidth,
                height = currentVideoHeight,
                isPlaying = currentVideoPlaying,
            )
            enterPictureInPictureMode(params)
        }
    }

    private fun updateActivityPipParams(width: Int, height: Int, isPlaying: Boolean) {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        runCatching {
            setPictureInPictureParams(buildPipParams(width, height, isPlaying))
        }
    }

    private fun buildPipParams(width: Int, height: Int, isPlaying: Boolean): PictureInPictureParams {
        val rawRatio = if (width > 0 && height > 0) width.toFloat() / height.toFloat() else 16f / 9f
        // Android PiP requires ratio within [0.418410, 2.390000]
        val safeRatio = rawRatio.coerceIn(0.45f, 2.35f)
        val rational = Rational((safeRatio * 1000).toInt(), 1000)

        val immutableFlag = PendingIntent.FLAG_IMMUTABLE
        val rewIntent = PendingIntent.getBroadcast(
            this,
            101,
            Intent(ACTION_PIP_REWIND).setPackage(packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or immutableFlag,
        )
        val playPauseIntent = PendingIntent.getBroadcast(
            this,
            102,
            Intent(ACTION_PIP_PLAY_PAUSE).setPackage(packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or immutableFlag,
        )
        val ffIntent = PendingIntent.getBroadcast(
            this,
            103,
            Intent(ACTION_PIP_FORWARD).setPackage(packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or immutableFlag,
        )

        val actions = listOf(
            RemoteAction(
                Icon.createWithResource(this, R.drawable.ic_pip_rew),
                "Back 10s",
                "Rewind 10 seconds",
                rewIntent,
            ),
            RemoteAction(
                Icon.createWithResource(
                    this,
                    if (isPlaying) R.drawable.ic_pip_pause else R.drawable.ic_pip_play,
                ),
                if (isPlaying) "Pause" else "Play",
                if (isPlaying) "Pause playback" else "Resume playback",
                playPauseIntent,
            ),
            RemoteAction(
                Icon.createWithResource(this, R.drawable.ic_pip_ff),
                "Forward 10s",
                "Forward 10 seconds",
                ffIntent,
            ),
        )

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(rational)
            .setActions(actions)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(hasActiveVideoPlayer && autoEnterPipEnabled && isPlaying)
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    companion object {
        private const val ACTION_PIP_REWIND = "com.xplay.media.PIP_REWIND"
        private const val ACTION_PIP_PLAY_PAUSE = "com.xplay.media.PIP_PLAY_PAUSE"
        private const val ACTION_PIP_FORWARD = "com.xplay.media.PIP_FORWARD"
    }
}

@Composable
private fun XPlayRootShell(
    repository: MediaRepository,
    audioController: AudioPlaybackController,
    isInPipMode: Boolean,
    pipCommandEvent: PipCommandEvent?,
    onActivePlayerChanged: (active: Boolean, autoPip: Boolean) -> Unit,
    onPipStateChanged: (isPlaying: Boolean, width: Int, height: Int) -> Unit,
    onEnterPip: (width: Int, height: Int, isPlaying: Boolean) -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    val context = LocalContext.current
    val scanState by repository.state.collectAsStateWithLifecycle()
    val playlists by repository.playlists.collectAsStateWithLifecycle(initialValue = emptyList())
    val userPrefsOrNull by repository.userPrefs.collectAsStateWithLifecycle(initialValue = null)
    val userPrefs = userPrefsOrNull ?: remember { UserPrefsEntity() }
    val audioState by audioController.state.collectAsStateWithLifecycle()
    val sleepTimerState by audioController.sleepTimerState.collectAsStateWithLifecycle()

    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedDestination by remember { mutableStateOf(XPlayDestination.VIDEOS) }
    var activeDetailVideo by remember { mutableStateOf<VideoItem?>(null) }
    var activePlayerVideo by remember { mutableStateOf<VideoItem?>(null) }
    var enterPipOnLaunch by remember { mutableStateOf(false) }
    var quickMenuVideo by remember { mutableStateOf<VideoItem?>(null) }
    var playlistTargetVideo by remember { mutableStateOf<VideoItem?>(null) }
    var permissionRequested by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        repository.refreshPermissionStatus(triggerScanIfGranted = true)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { /* MediaSession notification gracefully adapts */ }

    fun ensureNotificationPermission() {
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

    LaunchedEffect(Unit) {
        if (!scanState.hasAllPermissions && !permissionRequested) {
            permissionRequested = true
            permissionLauncher.launch(MediaPermissionHelper.requiredPermissions())
        }
    }

    LaunchedEffect(activePlayerVideo, userPrefs.autoEnterPip) {
        onActivePlayerChanged(activePlayerVideo != null, userPrefs.autoEnterPip)
    }

    fun showInfo(message: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    fun launchVideoPlayer(video: VideoItem, startInPip: Boolean = false) {
        // Pause background audio service so sound never overlaps video playback
        if (audioState.isPlaying) {
            audioController.togglePlayPause()
        }
        enterPipOnLaunch = startInPip
        activePlayerVideo = video
    }

    val showMiniPlayer = audioState.hasActiveItem &&
        activeDetailVideo == null &&
        activePlayerVideo == null &&
        !isInPipMode

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasHome),
    ) {
        // Primary tab content behind floating mini-player + bottom navigation capsule
        AnimatedContent(
            targetState = selectedDestination,
            transitionSpec = {
                fadeIn(tween(200, easing = XPlayEaseOutStrong)) togetherWith
                    fadeOut(tween(130, easing = XPlayEaseOutStrong))
            },
            label = "rootDestination",
        ) { destination ->
            when (destination) {
                XPlayDestination.VIDEOS -> {
                    HomeScreen(
                        scanState = scanState,
                        playlists = playlists,
                        onRequestPermission = {
                            permissionLauncher.launch(MediaPermissionHelper.requiredPermissions())
                        },
                        onOpenSettingsForPermission = onOpenAppSettings,
                        onRescan = { repository.rescan() },
                        onOpenVideoDetail = { video -> activeDetailVideo = video },
                        onQuickMenu = { video -> quickMenuVideo = video },
                        onHeroPlayClick = { video -> launchVideoPlayer(video, startInPip = false) },
                        onHeroAudioClick = { video ->
                            ensureNotificationPermission()
                            val startPos = if (userPrefs.autoResumeEnabled && video.isResumable) {
                                video.progressMs
                            } else {
                                0L
                            }
                            audioController.playVideoAsAudio(video, startPos)
                            showInfo("Playing \"${video.title}\" in background audio.")
                        },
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
                    )
                }

                XPlayDestination.MUSIC -> {
                    MusicScreen(
                        scanState = scanState,
                        audioState = audioState,
                        sleepTimerState = sleepTimerState,
                        onRequestPermission = {
                            permissionLauncher.launch(MediaPermissionHelper.requiredPermissions())
                        },
                        onPlayTrack = { track, queue ->
                            ensureNotificationPermission()
                            audioController.playAudioTrack(track, queue)
                        },
                        onTogglePlayPause = { audioController.togglePlayPause() },
                        onToggleShuffle = {
                            audioController.toggleShuffle()
                            showInfo(
                                if (!audioState.isShuffleEnabled) "Shuffle enabled." else "Shuffle off.",
                            )
                        },
                        onEqualizerClick = {
                            val eqIntent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
                                putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
                                putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
                            }
                            runCatching {
                                context.startActivity(eqIntent)
                            }.onFailure {
                                showInfo("System audio equalizer unavailable on this device.")
                            }
                        },
                        onSelectSleepTimer = { option ->
                            audioController.setSleepTimer(option)
                            showInfo(
                                if (option.label == "Off") {
                                    "Sleep timer turned off."
                                } else {
                                    "Sleep timer set: ${option.label}"
                                },
                            )
                        },
                    )
                }

                XPlayDestination.VAULT -> VaultPlaceholderScreen()

                XPlayDestination.SETTINGS -> {
                    SettingsScreen(
                        prefs = userPrefs,
                        scanState = scanState,
                        hasMiniPlayer = audioState.hasActiveItem,
                        onSetAutoResume = { enabled ->
                            scope.launch { repository.setAutoResumeEnabled(enabled) }
                        },
                        onSetDefaultSpeed = { speed ->
                            scope.launch { repository.setDefaultPlaybackSpeed(speed) }
                        },
                        onSetPreferHardware = { preferHw ->
                            scope.launch { repository.setPreferHardwareDecoding(preferHw) }
                        },
                        onSetAutoEnterPip = { enabled ->
                            scope.launch { repository.setAutoEnterPip(enabled) }
                        },
                        onSetSubtitleStyle = { fontSizeSp, colorHex ->
                            scope.launch { repository.setSubtitleStyle(fontSizeSp, colorHex) }
                        },
                        onVaultPinClick = {
                            showInfo("PIN setup & encrypted Vault arrive in Milestone 5.")
                        },
                        onRescanMedia = {
                            repository.rescan()
                            showInfo("Rescanning local MediaStore…")
                        },
                        onClearThumbnailCache = {
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    val loader = Coil.imageLoader(context)
                                    loader.memoryCache?.clear()
                                    loader.diskCache?.clear()
                                }
                                showInfo("Thumbnail cache cleared.")
                            }
                        },
                    )
                }
            }
        }

        // Synced Floating Now-Playing Mini-Player Bar hovering cleanly above the dock
        AnimatedVisibility(
            visible = showMiniPlayer,
            enter = fadeIn(tween(180, easing = XPlayEaseOutStrong)),
            exit = fadeOut(tween(140, easing = XPlayEaseOutStrong)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            FloatingAudioMiniPlayer(
                audioState = audioState,
                onTogglePlayPause = { audioController.togglePlayPause() },
                onNext = { audioController.skipNext() },
                onClickBar = { selectedDestination = XPlayDestination.MUSIC },
            )
        }

        // Floating frosted-glass bottom navigation capsule
        AnimatedVisibility(
            visible = activeDetailVideo == null && activePlayerVideo == null && !isInPipMode,
            enter = fadeIn(tween(180, easing = XPlayEaseOutStrong)) +
                scaleIn(initialScale = 0.95f, animationSpec = tween(220, easing = XPlayEaseOutStrong)),
            exit = fadeOut(tween(120, easing = XPlayEaseOutStrong)) +
                scaleOut(targetScale = 0.95f, animationSpec = tween(140, easing = XPlayEaseOutStrong)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            FloatingNavCapsule(
                selectedDestination = selectedDestination,
                onSelect = { selectedDestination = it },
            )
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
                    onDismiss = { activeDetailVideo = null },
                    onPlayVideo = { target -> launchVideoPlayer(target, startInPip = false) },
                    onExtractMp3 = {
                        showInfo("One-tap MP4-to-MP3 extraction arrives in Milestone 5.")
                    },
                    onMoveToVault = {
                        showInfo("PIN-locked Private Vault arrives in Milestone 5.")
                    },
                    onQuickMenu = { item -> quickMenuVideo = item },
                )
            }
        }

        // Full-Screen FFmpeg Gesture Video Player + Native PiP Window
        AnimatedVisibility(
            visible = activePlayerVideo != null,
            enter = fadeIn(tween(180, easing = XPlayEaseOutStrong)),
            exit = fadeOut(tween(160, easing = XPlayEaseOutStrong)),
        ) {
            activePlayerVideo?.let { video ->
                val freshVideo = scanState.videos.firstOrNull { it.mediaKey == video.mediaKey } ?: video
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
                    onDismiss = {
                        activePlayerVideo = null
                        enterPipOnLaunch = false
                    },
                )
            }
        }

        // Dark obsidian snackbar positioned cleanly above mini-player & floating dock
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(
                    bottom = when {
                        showMiniPlayer -> 164.dp
                        activeDetailVideo == null && activePlayerVideo == null -> 88.dp
                        else -> 20.dp
                    },
                ),
        ) { data ->
            Snackbar(
                containerColor = SurfaceGlassSheet,
                contentColor = PrimaryWhite,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.border(1.dp, BorderGlass, RoundedCornerShape(14.dp)),
            ) {
                Text(
                    text = data.visuals.message,
                    fontSize = 13.sp,
                )
            }
        }

        // Home card "..." Quick Menu Bottom Sheet
        quickMenuVideo?.let { video ->
            QuickMenuSheet(
                video = video,
                onDismiss = { quickMenuVideo = null },
                onExtractMp3 = {
                    showInfo("One-tap MP4-to-MP3 extraction arrives in Milestone 5.")
                },
                onMoveToVault = {
                    showInfo("PIN-locked Private Vault arrives in Milestone 5.")
                },
                onAddToPlaylist = {
                    playlistTargetVideo = video
                },
                onShowInfo = {
                    activeDetailVideo = video
                },
            )
        }

        // Real Room Playlist picker & creator sheet
        playlistTargetVideo?.let { video ->
            AddToPlaylistSheet(
                video = video,
                playlists = playlists,
                onDismiss = { playlistTargetVideo = null },
                onCreateAndAdd = { name ->
                    scope.launch {
                        val id = repository.createPlaylist(name)
                        if (id > 0L) {
                            repository.addVideoToPlaylist(id, video)
                            showInfo("Added to \"$name\".")
                        }
                    }
                },
                onAddToExisting = { playlistId ->
                    scope.launch {
                        repository.addVideoToPlaylist(playlistId, video)
                        val name = playlists.firstOrNull { it.playlist.id == playlistId }?.playlist?.name
                            ?: "playlist"
                        showInfo("Added to \"$name\".")
                    }
                },
            )
        }
    }
}
