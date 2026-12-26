package com.xplay.media

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xplay.media.data.model.VideoItem
import com.xplay.media.data.permission.MediaPermissionHelper
import com.xplay.media.ui.components.AddToPlaylistSheet
import com.xplay.media.ui.components.FloatingNavCapsule
import com.xplay.media.ui.components.QuickMenuSheet
import com.xplay.media.ui.components.XPlayDestination
import com.xplay.media.ui.components.XPlayEaseOutStrong
import com.xplay.media.ui.detail.VideoDetailOverlay
import com.xplay.media.ui.home.HomeScreen
import com.xplay.media.ui.placeholders.MusicPlaceholderScreen
import com.xplay.media.ui.placeholders.SettingsPlaceholderScreen
import com.xplay.media.ui.placeholders.VaultPlaceholderScreen
import com.xplay.media.ui.player.FullScreenVideoPlayer
import com.xplay.media.ui.theme.BorderGlass
import com.xplay.media.ui.theme.CanvasHome
import com.xplay.media.ui.theme.PrimaryWhite
import com.xplay.media.ui.theme.SurfaceGlassSheet
import com.xplay.media.ui.theme.XPlayTheme
import kotlinx.coroutines.launch

/**
 * XPlay root activity hosting the Milestone 2 obsidian shell:
 * Home Screen (00_home_screen.png), floating bottom navigation capsule,
 * and Video Preview / Swipe-Up Blurred Mini-Player Detail Sheet (01-03).
 */
class MainActivity : ComponentActivity() {

    private val repository by lazy { (application as XPlayApp).mediaRepository }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )

        setContent {
            XPlayTheme {
                XPlayRootShell(
                    repository = repository,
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
        // Reflect permission changes granted in system Settings.
        repository.refreshPermissionStatus(triggerScanIfGranted = true)
    }
}

@Composable
private fun XPlayRootShell(
    repository: com.xplay.media.data.repository.MediaRepository,
    onOpenAppSettings: () -> Unit,
) {
    val scanState by repository.state.collectAsStateWithLifecycle()
    val playlists by repository.playlists.collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedDestination by remember { mutableStateOf(XPlayDestination.VIDEOS) }
    var activeDetailVideo by remember { mutableStateOf<VideoItem?>(null) }
    var activePlayerVideo by remember { mutableStateOf<VideoItem?>(null) }
    var quickMenuVideo by remember { mutableStateOf<VideoItem?>(null) }
    var playlistTargetVideo by remember { mutableStateOf<VideoItem?>(null) }
    var permissionRequested by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        repository.refreshPermissionStatus(triggerScanIfGranted = true)
    }

    LaunchedEffect(Unit) {
        if (!scanState.hasAllPermissions && !permissionRequested) {
            permissionRequested = true
            permissionLauncher.launch(MediaPermissionHelper.requiredPermissions())
        }
    }

    fun showInfo(message: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasHome),
    ) {
        // Primary tab content behind the floating bottom navigation capsule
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
                        onHeroPlayClick = { video -> activePlayerVideo = video },
                        onHeroAudioClick = {
                            showInfo("Background Audio service arrives in Milestone 4.")
                        },
                        onHeroPipClick = {
                            showInfo("Floating PiP window arrives in Milestone 4.")
                        },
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

                XPlayDestination.MUSIC -> MusicPlaceholderScreen(scanState = scanState)
                XPlayDestination.VAULT -> VaultPlaceholderScreen()
                XPlayDestination.SETTINGS -> SettingsPlaceholderScreen(scanState = scanState)
            }
        }

        // Floating frosted-glass bottom navigation capsule (hidden inside Video Detail / Player)
        AnimatedVisibility(
            visible = activeDetailVideo == null && activePlayerVideo == null,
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

        // Full-screen Video Preview Reel -> Swipe-Up Blurred Mini-Player Detail Sheet
        // Automatically hidden while FullScreenVideoPlayer runs so hardware decoders never collide.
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
                    onPlayVideo = { target -> activePlayerVideo = target },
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

        // Milestone 3: Full-Screen PLAYit Gesture Video Player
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
                    onDismiss = { activePlayerVideo = null },
                )
            }
        }

        // Dark obsidian snackbar positioned cleanly above the floating dock
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = if (activeDetailVideo == null && activePlayerVideo == null) 88.dp else 20.dp),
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
