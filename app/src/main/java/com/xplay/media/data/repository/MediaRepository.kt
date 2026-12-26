package com.xplay.media.data.repository

import android.content.Context
import com.xplay.media.data.db.MediaMetadataEntity
import com.xplay.media.data.db.PlaybackProgressEntity
import com.xplay.media.data.db.PlaylistEntity
import com.xplay.media.data.db.PlaylistItemCrossRef
import com.xplay.media.data.db.PlaylistWithItems
import com.xplay.media.data.db.UserPrefsEntity
import com.xplay.media.data.db.XPlayDatabase
import com.xplay.media.data.mediastore.MediaStoreScanner
import com.xplay.media.data.model.AudioItem
import com.xplay.media.data.model.MediaKind
import com.xplay.media.data.model.MediaScanState
import com.xplay.media.data.model.VideoItem
import com.xplay.media.data.permission.MediaPermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Single source of truth combining real MediaStore scans with Room DB state.
 */
@OptIn(FlowPreview::class)
class MediaRepository(
    private val appContext: Context,
    private val database: XPlayDatabase,
    private val scanner: MediaStoreScanner,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val scanMutex = Mutex()

    private val rawVideos = MutableStateFlow<List<VideoItem>>(emptyList())
    private val rawAudio = MutableStateFlow<List<AudioItem>>(emptyList())
    private val metaState = MutableStateFlow(ScanMeta())

    private val _state = MutableStateFlow(MediaScanState())
    val state: StateFlow<MediaScanState> = _state.asStateFlow()

    private var observerJob: Job? = null

    init {
        scope.launch {
            ensureDefaultPrefs()
        }

        // Reactively merge raw MediaStore results with Room playback progress.
        scope.launch {
            combine(
                rawVideos,
                rawAudio,
                database.playbackProgressDao().observeAll(),
                metaState,
            ) { videos, audio, progressList, meta ->
                val progressByKey = progressList.associateBy { it.mediaKey }

                val mergedVideos = videos.map { video ->
                    val progress = progressByKey[video.mediaKey]
                    if (progress != null) {
                        video.copy(
                            progressMs = progress.lastPositionMs,
                            lastPlayedAtMs = progress.lastPlayedAtMs,
                            isWatched = progress.isWatched,
                        )
                    } else {
                        video
                    }
                }

                val mergedAudio = audio.map { track ->
                    val progress = progressByKey[track.mediaKey]
                    if (progress != null) {
                        track.copy(
                            progressMs = progress.lastPositionMs,
                            lastPlayedAtMs = progress.lastPlayedAtMs,
                        )
                    } else {
                        track
                    }
                }

                val lastWatched = mergedVideos
                    .filter { it.isResumable }
                    .maxByOrNull { it.lastPlayedAtMs }
                    ?: mergedVideos.firstOrNull()

                MediaScanState(
                    hasVideoPermission = meta.hasVideoPermission,
                    hasAudioPermission = meta.hasAudioPermission,
                    isScanning = meta.isScanning,
                    videos = mergedVideos,
                    audioTracks = mergedAudio,
                    videoFolders = scanner.groupVideoFolders(mergedVideos),
                    lastWatchedVideo = lastWatched,
                    lastScannedAtMs = meta.lastScannedAtMs,
                    isDbSynced = meta.isDbSynced,
                    errorMessage = meta.errorMessage,
                )
            }.collect { combined ->
                _state.value = combined
            }
        }

        refreshPermissionStatus()
    }

    fun refreshPermissionStatus(triggerScanIfGranted: Boolean = true) {
        val hasVideo = MediaPermissionHelper.hasVideoPermission(appContext)
        val hasAudio = MediaPermissionHelper.hasAudioPermission(appContext)
        metaState.update {
            it.copy(
                hasVideoPermission = hasVideo,
                hasAudioPermission = hasAudio,
            )
        }
        if (hasVideo || hasAudio) {
            startObservingChanges()
            if (triggerScanIfGranted) {
                rescan()
            }
        } else {
            stopObservingChanges()
            rawVideos.value = emptyList()
            rawAudio.value = emptyList()
            metaState.update {
                it.copy(
                    isScanning = false,
                    isDbSynced = false,
                )
            }
        }
    }

    fun rescan() {
        scope.launch {
            performScan()
        }
    }

    private fun startObservingChanges() {
        if (observerJob?.isActive == true) return
        observerJob = scope.launch {
            scanner.observeMediaChanges()
                .debounce(650L)
                .collect {
                    performScan()
                }
        }
    }

    private fun stopObservingChanges() {
        observerJob?.cancel()
        observerJob = null
    }

    private suspend fun performScan() = scanMutex.withLock {
        val hasVideo = MediaPermissionHelper.hasVideoPermission(appContext)
        val hasAudio = MediaPermissionHelper.hasAudioPermission(appContext)

        metaState.update {
            it.copy(
                hasVideoPermission = hasVideo,
                hasAudioPermission = hasAudio,
                isScanning = true,
                errorMessage = null,
            )
        }

        try {
            val nowMs = System.currentTimeMillis()
            val scannedVideos = if (hasVideo) scanner.scanVideos() else emptyList()
            val scannedAudio = if (hasAudio) scanner.scanAudio() else emptyList()

            rawVideos.value = scannedVideos
            rawAudio.value = scannedAudio

            syncMetadataToRoom(
                videos = scannedVideos,
                audioTracks = scannedAudio,
                hasVideo = hasVideo,
                hasAudio = hasAudio,
                timestampMs = nowMs,
            )

            metaState.update {
                it.copy(
                    isScanning = false,
                    lastScannedAtMs = nowMs,
                    isDbSynced = true,
                    errorMessage = null,
                )
            }
        } catch (t: Throwable) {
            metaState.update {
                it.copy(
                    isScanning = false,
                    errorMessage = t.localizedMessage ?: "Failed to scan local media",
                )
            }
        }
    }

    private suspend fun syncMetadataToRoom(
        videos: List<VideoItem>,
        audioTracks: List<AudioItem>,
        hasVideo: Boolean,
        hasAudio: Boolean,
        timestampMs: Long,
    ) {
        val metadataDao = database.mediaMetadataDao()

        if (hasVideo) {
            val videoEntities = videos.map { v ->
                MediaMetadataEntity(
                    mediaKey = v.mediaKey,
                    mediaStoreId = v.mediaStoreId,
                    mediaType = MediaKind.VIDEO.name,
                    contentUri = v.contentUri,
                    displayName = v.displayName,
                    title = v.title,
                    bucketId = v.bucketId,
                    bucketName = v.bucketName,
                    relativePath = v.relativePath,
                    sizeBytes = v.sizeBytes,
                    durationMs = v.durationMs,
                    width = v.width,
                    height = v.height,
                    mimeType = v.mimeType,
                    dateModifiedSec = v.dateModifiedSec,
                    dateAddedSec = v.dateAddedSec,
                    lastScannedAtMs = timestampMs,
                )
            }
            if (videoEntities.isNotEmpty()) {
                metadataDao.upsertAll(videoEntities)
                metadataDao.deleteMissingKeys(
                    MediaKind.VIDEO.name,
                    videoEntities.map { it.mediaKey },
                )
            } else {
                metadataDao.clearByType(MediaKind.VIDEO.name)
            }
        }

        if (hasAudio) {
            val audioEntities = audioTracks.map { a ->
                MediaMetadataEntity(
                    mediaKey = a.mediaKey,
                    mediaStoreId = a.mediaStoreId,
                    mediaType = MediaKind.AUDIO.name,
                    contentUri = a.contentUri,
                    displayName = a.displayName,
                    title = a.title,
                    artist = a.artist,
                    album = a.album,
                    bucketId = a.bucketName.lowercase(),
                    bucketName = a.bucketName,
                    sizeBytes = a.sizeBytes,
                    durationMs = a.durationMs,
                    mimeType = a.mimeType,
                    dateModifiedSec = a.dateModifiedSec,
                    lastScannedAtMs = timestampMs,
                )
            }
            if (audioEntities.isNotEmpty()) {
                metadataDao.upsertAll(audioEntities)
                metadataDao.deleteMissingKeys(
                    MediaKind.AUDIO.name,
                    audioEntities.map { it.mediaKey },
                )
            } else {
                metadataDao.clearByType(MediaKind.AUDIO.name)
            }
        }
    }

    suspend fun savePlaybackProgress(
        mediaKey: String,
        mediaStoreId: Long,
        mediaType: MediaKind,
        contentUri: String,
        positionMs: Long,
        durationMs: Long,
    ) {
        val nowMs = System.currentTimeMillis()
        val dao = database.playbackProgressDao()
        val existing = dao.getByKey(mediaKey)
        val fraction = if (durationMs > 0L) {
            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        val watched = fraction >= 0.95f
        dao.upsert(
            PlaybackProgressEntity(
                mediaKey = mediaKey,
                mediaStoreId = mediaStoreId,
                mediaType = mediaType.name,
                contentUri = contentUri,
                lastPositionMs = if (watched) durationMs else positionMs.coerceAtLeast(0L),
                durationMs = durationMs.coerceAtLeast(0L),
                progressFraction = if (watched) 1f else fraction,
                playCount = (existing?.playCount ?: 0) + if (existing == null) 1 else 0,
                isWatched = watched,
                lastPlayedAtMs = nowMs,
                updatedAtMs = nowMs,
            ),
        )
    }

    val playlists: Flow<List<PlaylistWithItems>> =
        database.playlistDao().observePlaylistsWithItems()

    suspend fun createPlaylist(
        name: String,
        mediaType: MediaKind = MediaKind.VIDEO,
    ): Long {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return -1L
        val nowMs = System.currentTimeMillis()
        return database.playlistDao().insertPlaylist(
            PlaylistEntity(
                name = trimmed,
                mediaType = mediaType.name,
                createdAtMs = nowMs,
                updatedAtMs = nowMs,
            ),
        )
    }

    suspend fun renamePlaylist(playlistId: Long, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        database.playlistDao().renamePlaylist(playlistId, trimmed, System.currentTimeMillis())
    }

    suspend fun deletePlaylist(playlist: PlaylistEntity) {
        database.playlistDao().deletePlaylist(playlist)
    }

    suspend fun addVideoToPlaylist(playlistId: Long, video: VideoItem) {
        val dao = database.playlistDao()
        val nextIndex = dao.nextPositionIndex(playlistId)
        dao.addItemToPlaylist(
            PlaylistItemCrossRef(
                playlistId = playlistId,
                mediaKey = video.mediaKey,
                positionIndex = nextIndex,
                addedAtMs = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun removeItemFromPlaylist(playlistId: Long, mediaKey: String) {
        database.playlistDao().removeItemFromPlaylist(playlistId, mediaKey)
    }

    val userPrefs: Flow<UserPrefsEntity?> =
        database.userPrefsDao().observePrefs()

    suspend fun setAutoResumeEnabled(enabled: Boolean) {
        ensureDefaultPrefs()
        database.userPrefsDao().setAutoResume(enabled, System.currentTimeMillis())
    }

    suspend fun setDefaultPlaybackSpeed(speed: Float) {
        ensureDefaultPrefs()
        database.userPrefsDao().setDefaultSpeed(speed, System.currentTimeMillis())
    }

    suspend fun setAutoEnterPip(enabled: Boolean) {
        ensureDefaultPrefs()
        database.userPrefsDao().setAutoEnterPip(enabled, System.currentTimeMillis())
    }

    suspend fun setPreferHardwareDecoding(preferHardware: Boolean) {
        ensureDefaultPrefs()
        database.userPrefsDao().setPreferHardwareDecoding(preferHardware, System.currentTimeMillis())
    }

    suspend fun setSubtitleStyle(fontSizeSp: Float, colorHex: String) {
        ensureDefaultPrefs()
        database.userPrefsDao().setSubtitleStyle(fontSizeSp, colorHex, System.currentTimeMillis())
    }

    suspend fun setSleepTimerDefaultMinutes(minutes: Int) {
        ensureDefaultPrefs()
        database.userPrefsDao().setSleepTimerDefault(minutes, System.currentTimeMillis())
    }

    private suspend fun ensureDefaultPrefs() {
        val dao = database.userPrefsDao()
        if (dao.getPrefs() == null) {
            dao.upsert(UserPrefsEntity(updatedAtMs = System.currentTimeMillis()))
        }
    }

    private data class ScanMeta(
        val hasVideoPermission: Boolean = false,
        val hasAudioPermission: Boolean = false,
        val isScanning: Boolean = false,
        val lastScannedAtMs: Long = 0L,
        val isDbSynced: Boolean = false,
        val errorMessage: String? = null,
    )
}
