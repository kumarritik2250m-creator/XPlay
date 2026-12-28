package com.xplay.media.data.repository

import android.content.Context
import android.os.Environment
import com.xplay.media.data.db.BookmarkEntity
import com.xplay.media.data.db.FavoriteEntity
import com.xplay.media.data.db.MediaMetadataEntity
import com.xplay.media.data.db.PlaybackProgressEntity
import com.xplay.media.data.db.PlaylistEntity
import com.xplay.media.data.db.PlaylistItemCrossRef
import com.xplay.media.data.db.PlaylistWithItems
import com.xplay.media.data.db.TrashItemEntity
import com.xplay.media.data.db.UserPrefsEntity
import com.xplay.media.data.db.VaultItemEntity
import com.xplay.media.data.db.XPlayDatabase
import com.xplay.media.data.mediastore.MediaStoreScanner
import com.xplay.media.data.model.AudioAlbumGroup
import com.xplay.media.data.model.AudioArtistGroup
import com.xplay.media.data.model.AudioItem
import com.xplay.media.data.model.ManagedFolderEntry
import com.xplay.media.data.model.MediaKind
import com.xplay.media.data.model.MediaScanState
import com.xplay.media.data.model.VideoItem
import com.xplay.media.data.model.VideoMonthGroup
import com.xplay.media.data.model.VideoSortOrder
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Single source of truth combining real MediaStore scans with Room DB progress,
 * Recycle Bin soft-deletes, hidden folders, audio filters, playlists, Vault, and UserPrefs.
 * Heavy sorting, month grouping, folder aggregation, and StatFs run off the main thread.
 */
@OptIn(FlowPreview::class)
class MediaRepository(
    private val appContext: Context,
    private val database: XPlayDatabase,
    private val scanner: MediaStoreScanner,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val scanMutex = Mutex()
    private val prefsMutex = Mutex()
    private val uiPrefs = appContext.getSharedPreferences("xplay_ui_prefs", Context.MODE_PRIVATE)

    private val rawVideos = MutableStateFlow<List<VideoItem>>(emptyList())
    private val rawAudio = MutableStateFlow<List<AudioItem>>(emptyList())
    private val metaState = MutableStateFlow(ScanMeta())

    private val _videoSortOrder = MutableStateFlow(
        VideoSortOrder.fromKey(uiPrefs.getString(KEY_VIDEO_SORT_ORDER, null)),
    )
    val videoSortOrder: StateFlow<VideoSortOrder> = _videoSortOrder.asStateFlow()

    private val _videoGridLayout = MutableStateFlow(
        uiPrefs.getBoolean(KEY_VIDEO_GRID_LAYOUT, false),
    )
    val videoGridLayout: StateFlow<Boolean> = _videoGridLayout.asStateFlow()

    private val _state = MutableStateFlow(MediaScanState())
    val state: StateFlow<MediaScanState> = _state.asStateFlow()

    private val _storageStats = MutableStateFlow(com.xplay.media.ui.me.DeviceStorageStats(1L, 0L, 0L, 0))
    val storageStats: StateFlow<com.xplay.media.ui.me.DeviceStorageStats> = _storageStats.asStateFlow()

    val playlists: Flow<List<PlaylistWithItems>> =
        database.playlistDao().observePlaylistsWithItems()

    val trashItems: Flow<List<TrashItemEntity>> =
        database.trashDao().observeAll()

    val vaultItems: Flow<List<VaultItemEntity>> =
        database.vaultDao().observeAll()

    val historyItems: Flow<List<PlaybackProgressEntity>> =
        database.playbackProgressDao().observeAll()

    val favoriteKeys: Flow<Set<String>> =
        database.favoriteDao().observeAllKeys().map { it.toSet() }

    val userPrefs: Flow<UserPrefsEntity?> =
        database.userPrefsDao().observePrefs()

    private var observerJob: Job? = null

    fun setVideoSortOrder(order: VideoSortOrder) {
        if (_videoSortOrder.value == order) return
        uiPrefs.edit().putString(KEY_VIDEO_SORT_ORDER, order.key).apply()
        _videoSortOrder.value = order
    }

    fun setVideoGridLayout(isGrid: Boolean) {
        if (_videoGridLayout.value == isGrid) return
        uiPrefs.edit().putBoolean(KEY_VIDEO_GRID_LAYOUT, isGrid).apply()
        _videoGridLayout.value = isGrid
    }

    init {
        scope.launch {
            ensureDefaultPrefs()
            _storageStats.value = com.xplay.media.ui.me.readDeviceStorageStats()
        }

        scope.launch {
            combine(
                rawVideos,
                rawAudio,
                database.playbackProgressDao().observeAll(),
                database.trashDao().observeAll(),
                database.userPrefsDao().observePrefs(),
                metaState,
                _videoSortOrder,
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                val videos = values[0] as List<VideoItem>
                @Suppress("UNCHECKED_CAST")
                val audio = values[1] as List<AudioItem>
                @Suppress("UNCHECKED_CAST")
                val progressList = values[2] as List<PlaybackProgressEntity>
                @Suppress("UNCHECKED_CAST")
                val trashed = values[3] as List<TrashItemEntity>
                val prefs = (values[4] as UserPrefsEntity?) ?: UserPrefsEntity()
                val meta = values[5] as ScanMeta
                val sortOrder = values[6] as VideoSortOrder

                withContext(Dispatchers.Default) {
                    val progressByKey = progressList.associateBy { it.mediaKey }
                    val trashedKeys = trashed.mapTo(mutableSetOf()) { it.mediaKey }
                    val hiddenFolders = prefs.hiddenFolderSet

                    val mergedAllVideos = videos.map { video ->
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
                    }.filter { it.mediaKey !in trashedKeys }

                    val mergedAllAudio = audio.map { track ->
                        val progress = progressByKey[track.mediaKey]
                        if (progress != null) {
                            track.copy(
                                progressMs = progress.lastPositionMs,
                                lastPlayedAtMs = progress.lastPlayedAtMs,
                            )
                        } else {
                            track
                        }
                    }.filter { it.mediaKey !in trashedKeys }

                    // O(V + A) Media Manage folder list across ALL non-trashed media
                    val videosByBucket = mergedAllVideos.groupBy { it.bucketName }
                    val audioByBucket = mergedAllAudio.groupBy { it.bucketName }
                    val folderNames = (videosByBucket.keys + audioByBucket.keys)
                        .distinct()
                        .sortedBy { it.lowercase() }
                    val managedFolders = folderNames.map { name ->
                        val fv = videosByBucket[name].orEmpty()
                        val fa = audioByBucket[name].orEmpty()
                        ManagedFolderEntry(
                            bucketName = name,
                            videoCount = fv.size,
                            audioCount = fa.size,
                            totalSizeBytes = fv.sumOf { it.sizeBytes } + fa.sumOf { it.sizeBytes },
                            isHidden = name in hiddenFolders,
                        )
                    }

                    val visibleVideos = mergedAllVideos.filter { it.bucketName !in hiddenFolders }
                    val sortedVideos = sortVideos(visibleVideos, sortOrder)
                    val monthGroups = groupVideosByMonth(sortedVideos)

                    val extFilter = prefs.audioFormatFilter.uppercase()
                    val minAudioMs = prefs.ignoreShortAudioSeconds * 1_000L
                    val noMediaCache = HashMap<String, Boolean>()
                    val visibleAudio = withContext(Dispatchers.IO) {
                        mergedAllAudio.filter { track ->
                            val notHidden = track.bucketName !in hiddenFolders
                            val matchesFormat = extFilter == "ALL" || track.formatBadge == extFilter
                            val matchesDuration = minAudioMs <= 0L || track.durationMs >= minAudioMs
                            val passesNoMedia = !prefs.ignoreNoMediaFolders ||
                                !noMediaCache.getOrPut(track.relativePath) {
                                    hasNoMediaMarker(track.relativePath)
                                }
                            notHidden && matchesFormat && matchesDuration && passesNoMedia
                        }
                    }

                    val audioFolders = visibleAudio.map { it.bucketName }.distinct().sorted()
                    val audioArtistGroups = visibleAudio
                        .groupBy { it.artist }
                        .map { (artist, items) ->
                            AudioArtistGroup(
                                name = artist,
                                artworkAlbumId = items.firstOrNull { it.albumId > 0L }?.albumId ?: 0L,
                                tracks = items,
                            )
                        }
                        .sortedBy { it.name.lowercase(Locale.US) }
                    val audioAlbumGroups = visibleAudio
                        .groupBy { "${it.albumId}_${it.album}" }
                        .map { (_, items) ->
                            val first = items.first()
                            AudioAlbumGroup(
                                albumId = first.albumId,
                                name = first.album,
                                artist = first.artist,
                                tracks = items,
                            )
                        }
                        .sortedBy { it.name.lowercase(Locale.US) }

                    val lastWatched = if (prefs.hideHistory) {
                        visibleVideos.firstOrNull()
                    } else {
                        visibleVideos
                            .filter { it.isResumable }
                            .maxByOrNull { it.lastPlayedAtMs }
                            ?: visibleVideos.firstOrNull()
                    }

                    val totalVideoBytes = visibleVideos.sumOf { it.sizeBytes }
                    val totalAudioBytes = visibleAudio.sumOf { it.sizeBytes }
                    val totalFolderCount = buildSet {
                        visibleVideos.forEach { add(it.bucketName) }
                        visibleAudio.forEach { add(it.bucketName) }
                    }.size

                    MediaScanState(
                        hasVideoPermission = meta.hasVideoPermission,
                        hasAudioPermission = meta.hasAudioPermission,
                        isScanning = meta.isScanning,
                        videos = visibleVideos,
                        sortedVideos = sortedVideos,
                        sortedVideoMonthGroups = monthGroups,
                        audioTracks = visibleAudio,
                        audioFolders = audioFolders,
                        audioArtistGroups = audioArtistGroups,
                        audioAlbumGroups = audioAlbumGroups,
                        allVideosRaw = mergedAllVideos,
                        allAudioRaw = mergedAllAudio,
                        videoFolders = scanner.groupVideoFolders(visibleVideos),
                        managedFolders = managedFolders,
                        lastWatchedVideo = lastWatched,
                        lastScannedAtMs = meta.lastScannedAtMs,
                        isDbSynced = meta.isDbSynced,
                        errorMessage = meta.errorMessage,
                        totalVideoBytes = totalVideoBytes,
                        totalAudioBytes = totalAudioBytes,
                        totalFolderCount = totalFolderCount,
                    )
                }
            }.collect { combined ->
                _state.value = combined
            }
        }

        refreshPermissionStatus()
    }

    private fun sortVideos(videos: List<VideoItem>, order: VideoSortOrder): List<VideoItem> =
        when (order) {
            VideoSortOrder.DATE_NEWEST -> videos.sortedByDescending { videoTimestampSec(it) }
            VideoSortOrder.DATE_OLDEST -> videos.sortedBy { videoTimestampSec(it) }
            VideoSortOrder.NAME_ASC -> videos.sortedBy { it.displayName.lowercase(Locale.US) }
            VideoSortOrder.SIZE_DESC -> videos.sortedByDescending { it.sizeBytes }
            VideoSortOrder.DURATION_DESC -> videos.sortedByDescending { it.durationMs }
        }

    private fun videoTimestampSec(video: VideoItem): Long =
        video.dateAddedSec.takeIf { it > 0L } ?: video.dateModifiedSec

    private fun groupVideosByMonth(videos: List<VideoItem>): List<VideoMonthGroup> {
        if (videos.isEmpty()) return emptyList()
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        val monthShortFmt = SimpleDateFormat("MMM", Locale.US)
        val monthYearFmt = SimpleDateFormat("MMM yyyy", Locale.US)
        val keyFmt = SimpleDateFormat("yyyy-MM", Locale.US)
        val cal = Calendar.getInstance()

        val grouped = LinkedHashMap<String, MutableList<VideoItem>>()
        val labels = HashMap<String, String>()

        videos.forEach { video ->
            val sec = videoTimestampSec(video)
            val date = Date(sec.coerceAtLeast(0L) * 1_000L)
            cal.time = date
            val key = keyFmt.format(date)
            val label = if (cal.get(Calendar.YEAR) == currentYear) {
                monthShortFmt.format(date)
            } else {
                monthYearFmt.format(date)
            }
            grouped.getOrPut(key) { ArrayList() }.add(video)
            labels[key] = label
        }

        return grouped.entries.map { (key, list) ->
            VideoMonthGroup(
                monthKey = key,
                label = labels[key] ?: key,
                videos = list,
            )
        }
    }

    companion object {
        private const val KEY_VIDEO_SORT_ORDER = "home_video_sort_order"
        private const val KEY_VIDEO_GRID_LAYOUT = "home_video_grid_layout"
    }

    private fun hasNoMediaMarker(relativePath: String): Boolean {
        if (relativePath.isBlank()) return false
        return runCatching {
            val root = Environment.getExternalStorageDirectory()
            val marker = File(root, "${relativePath.trimEnd('/')}/.nomedia")
            marker.exists()
        }.getOrDefault(false)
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

    fun refreshAllMedia() = rescan()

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
            _storageStats.value = com.xplay.media.ui.me.readDeviceStorageStats()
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
                    relativePath = a.relativePath,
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

    suspend fun deleteHistoryItem(mediaKey: String) {
        database.playbackProgressDao().deleteByKey(mediaKey)
    }

    suspend fun clearHistory() {
        database.playbackProgressDao().clearAll()
    }

    // Recycle Bin (soft-delete) operations
    suspend fun moveVideoToTrash(video: VideoItem) {
        database.trashDao().upsert(
            TrashItemEntity(
                mediaKey = video.mediaKey,
                mediaStoreId = video.mediaStoreId,
                mediaType = MediaKind.VIDEO.name,
                contentUri = video.contentUri,
                displayName = video.displayName,
                title = video.title,
                bucketName = video.bucketName,
                sizeBytes = video.sizeBytes,
                durationMs = video.durationMs,
                width = video.width,
                height = video.height,
                mimeType = video.mimeType,
                trashedAtMs = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun moveAudioToTrash(track: AudioItem) {
        database.trashDao().upsert(
            TrashItemEntity(
                mediaKey = track.mediaKey,
                mediaStoreId = track.mediaStoreId,
                mediaType = MediaKind.AUDIO.name,
                contentUri = track.contentUri,
                displayName = track.displayName,
                title = track.title,
                artist = track.artist,
                bucketName = track.bucketName,
                sizeBytes = track.sizeBytes,
                durationMs = track.durationMs,
                mimeType = track.mimeType,
                trashedAtMs = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun restoreFromTrash(mediaKey: String) {
        database.trashDao().deleteByKey(mediaKey)
    }

    suspend fun removeTrashRecord(mediaKey: String) {
        database.trashDao().deleteByKey(mediaKey)
        database.playbackProgressDao().deleteByKey(mediaKey)
        rescan()
    }

    // Playlists CRUD
    suspend fun createPlaylist(
        name: String,
        mediaType: String = "MIXED",
    ): Long {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return -1L
        val nowMs = System.currentTimeMillis()
        return database.playlistDao().insertPlaylist(
            PlaylistEntity(
                name = trimmed,
                mediaType = mediaType,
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

    suspend fun addAudioToPlaylist(playlistId: Long, track: AudioItem) {
        val dao = database.playlistDao()
        val nextIndex = dao.nextPositionIndex(playlistId)
        dao.addItemToPlaylist(
            PlaylistItemCrossRef(
                playlistId = playlistId,
                mediaKey = track.mediaKey,
                positionIndex = nextIndex,
                addedAtMs = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun removeItemFromPlaylist(playlistId: Long, mediaKey: String) {
        database.playlistDao().removeItemFromPlaylist(playlistId, mediaKey)
    }

    // Favorites CRUD
    suspend fun toggleFavorite(mediaKey: String, mediaType: MediaKind): Boolean {
        val dao = database.favoriteDao()
        return if (dao.isFavorite(mediaKey)) {
            dao.deleteByKey(mediaKey)
            false
        } else {
            dao.upsert(
                FavoriteEntity(
                    mediaKey = mediaKey,
                    mediaType = mediaType.name,
                    addedAtMs = System.currentTimeMillis(),
                ),
            )
            true
        }
    }

    // Bookmarks CRUD
    fun observeBookmarks(mediaKey: String): Flow<List<BookmarkEntity>> =
        database.bookmarkDao().observeForMedia(mediaKey)

    suspend fun addBookmark(mediaKey: String, positionMs: Long, label: String): Long =
        database.bookmarkDao().insert(
            BookmarkEntity(
                mediaKey = mediaKey,
                positionMs = positionMs.coerceAtLeast(0L),
                label = label.trim().ifBlank { "Bookmark" },
                createdAtMs = System.currentTimeMillis(),
            ),
        )

    suspend fun deleteBookmark(bookmarkId: Long) {
        database.bookmarkDao().deleteById(bookmarkId)
    }

    // Preferences updates (single safe serialized path)
    suspend fun updatePrefs(transform: (UserPrefsEntity) -> UserPrefsEntity) {
        prefsMutex.withLock {
            val dao = database.userPrefsDao()
            val current = dao.getPrefs() ?: UserPrefsEntity()
            dao.upsert(transform(current).copy(id = 1, updatedAtMs = System.currentTimeMillis()))
        }
    }

    suspend fun toggleFolderHidden(bucketName: String) {
        updatePrefs { current ->
            val set = current.hiddenFolderSet.toMutableSet()
            if (!set.add(bucketName)) {
                set.remove(bucketName)
            }
            current.copy(hiddenFoldersSerialized = set.sorted().joinToString("\n"))
        }
    }

    suspend fun showAllFolders() {
        updatePrefs { current ->
            current.copy(hiddenFoldersSerialized = "")
        }
    }

    private suspend fun ensureDefaultPrefs() {
        prefsMutex.withLock {
            val dao = database.userPrefsDao()
            if (dao.getPrefs() == null) {
                dao.upsert(UserPrefsEntity(updatedAtMs = System.currentTimeMillis()))
            }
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
