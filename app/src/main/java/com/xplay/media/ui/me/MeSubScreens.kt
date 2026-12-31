@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package com.xplay.media.ui.me

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.Coil
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.xplay.media.BuildConfig
import com.xplay.media.data.db.PlaybackProgressEntity
import com.xplay.media.data.db.PlaylistEntity
import com.xplay.media.data.db.PlaylistWithItems
import com.xplay.media.data.db.TrashItemEntity
import com.xplay.media.data.db.UserPrefsEntity
import com.xplay.media.data.db.YtDlpDownloadEntity
import com.xplay.media.data.model.AudioItem
import com.xplay.media.data.model.ManagedFolderEntry
import com.xplay.media.data.model.MediaFormatters
import com.xplay.media.data.model.MediaKind
import com.xplay.media.data.model.MediaScanState
import com.xplay.media.data.model.VideoItem
import com.xplay.media.network.ErrorFixAction
import com.xplay.media.network.YtDlpDownloadManager
import com.xplay.media.network.YtDlpErrorAdvisor
import com.xplay.media.network.YtDlpErrorDiagnosis
import com.xplay.media.network.YtDlpLiveTaskState
import com.xplay.media.network.YtDlpPaths
import com.xplay.media.playback.ExtractionStatus
import com.xplay.media.playback.ExtractionTask
import com.xplay.media.ui.components.FastScrollerLabels
import com.xplay.media.ui.components.XPlayFastScroller
import com.xplay.media.ui.components.shareVideo
import com.xplay.media.ui.downloader.M3Base
import com.xplay.media.ui.downloader.M3Card
import com.xplay.media.ui.downloader.M3SurfaceHigh
import com.xplay.media.ui.downloader.accentTonalContainer
import com.xplay.media.ui.downloader.accentTonalText
import com.xplay.media.ui.music.shareAudio
import com.xplay.media.ui.theme.AccentAmber
import com.xplay.media.ui.theme.AccentEmerald
import com.xplay.media.ui.theme.AccentIceBlue
import com.xplay.media.ui.theme.AccentRed
import com.xplay.media.ui.theme.InterFontFamily
import com.xplay.media.ui.theme.MatteHairline
import com.xplay.media.ui.theme.MatteSurface
import com.xplay.media.ui.theme.MatteTrack
import com.xplay.media.ui.theme.OnPrimaryBlack
import com.xplay.media.ui.theme.PrimaryWhite
import com.xplay.media.ui.theme.SurfaceGlassSheet
import com.xplay.media.ui.theme.TextMuted
import com.xplay.media.ui.theme.TextSecondary
import com.xplay.media.ui.theme.XPlayThemeValues
import com.xplay.media.update.AppUpdateManager
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun MatteSubScreenScaffold(
    title: String,
    onBack: () -> Unit,
    backgroundColor: Color = XPlayThemeValues.tokens.canvas,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    BackHandler(onBack = onBack)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundColor)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = PrimaryWhite,
                )
            }
            Text(
                text = title,
                color = PrimaryWhite,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            trailing?.invoke()
        }
        HorizontalDivider(thickness = 1.dp, color = MatteHairline)
        Box(modifier = Modifier.weight(1f)) {
            content()
        }
    }
}

private enum class DownloadsFilter(val label: String) {
    ALL("All"),
    VIDEOS("Videos"),
    AUDIO("Audio"),
}

private data class CompletedDownloadDisplay(
    val key: String,
    val title: String,
    val subtitle: String,
    val isVideo: Boolean,
    val thumbnailModel: Any?,
    val videoItem: VideoItem? = null,
    val audioItem: AudioItem? = null,
    val recordId: String? = null,
    val filePathOrUri: String? = null,
    val displayName: String = title,
    val dateModifiedMs: Long = 0L,
)

private data class VerifiedDownloadTarget(
    val pathOrUri: String,
    val displayName: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val localFile: File? = null,
)

private fun verifyDownloadRecordTarget(
    context: android.content.Context,
    rec: YtDlpDownloadEntity,
): VerifiedDownloadTarget? {
    val raw = rec.outputFilePath?.trim().orEmpty()
    if (raw.isEmpty()) return null
    val isVideo = rec.mediaType == "VIDEO"
    return if (raw.startsWith("content://", ignoreCase = true)) {
        val uri = runCatching { Uri.parse(raw) }.getOrNull() ?: return null
        val queried = runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val name = cursor.getString(0).orEmpty()
                    val size = if (!cursor.isNull(1)) cursor.getLong(1) else -1L
                    name to size
                } else {
                    null
                }
            }
        }.getOrNull() ?: return null
        val size = if (queried.second > 0L) {
            queried.second
        } else {
            runCatching {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
            }.getOrDefault(-1L)
        }
        val name = queried.first.ifBlank { rec.title }
        if (!YtDlpPaths.isValidCompletedMediaName(name, size, isVideo)) return null
        VerifiedDownloadTarget(
            pathOrUri = raw,
            displayName = name,
            sizeBytes = size,
            lastModifiedMs = rec.createdAtMs,
        )
    } else {
        val file = File(raw)
        if (!YtDlpPaths.isValidCompletedMediaFile(file, isVideo)) return null
        VerifiedDownloadTarget(
            pathOrUri = file.absolutePath,
            displayName = file.name,
            sizeBytes = file.length(),
            lastModifiedMs = file.lastModified(),
            localFile = file,
        )
    }
}

@Composable
fun DownloadsSubScreen(
    scanState: MediaScanState,
    ytDlpDownloads: List<YtDlpDownloadEntity> = emptyList(),
    liveStates: Map<String, YtDlpLiveTaskState> = emptyMap(),
    onOpenDownloadsCleanup: () -> Unit = {},
    onCancelDownload: (String) -> Unit = {},
    onRetryDownload: (YtDlpDownloadEntity) -> Unit = {},
    onErrorFixAction: (YtDlpDownloadEntity, ErrorFixAction) -> Unit = { job, action ->
        if (action == ErrorFixAction.RETRY) onRetryDownload(job)
    },
    onRemoveDownloadRecord: (String) -> Unit = {},
    onDeleteCompleted: (filePathOrUri: String?, displayName: String, isVideo: Boolean, recordId: String?) -> Unit = { _, _, _, _ -> },
    onShowMessage: (String) -> Unit = {},
    onPlayVideo: (VideoItem) -> Unit,
    onPlayAudio: (AudioItem, List<AudioItem>) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val accent = XPlayThemeValues.tokens.accent
    val accentContainer = remember(accent) { accentTonalContainer(accent, M3Base) }
    val accentText = remember(accent) { accentTonalText(accent) }
    val appFont = XPlayThemeValues.tokens.appFontFamily

    var selectedFilter by remember { mutableStateOf(DownloadsFilter.ALL) }
    var logDialogJob by remember { mutableStateOf<YtDlpDownloadEntity?>(null) }
    var pendingDeleteTarget by remember { mutableStateOf<CompletedDownloadDisplay?>(null) }
    var installedYtDlpVersion by remember { mutableStateOf<String?>(null) }

    // Clean orphaned .part / .ytdl / .webp / fragment junk inside Download/XPlay/ on entry
    LaunchedEffect(Unit) {
        onOpenDownloadsCleanup()
    }

    // Refresh installed yt-dlp version off main thread whenever jobs/updates change
    LaunchedEffect(ytDlpDownloads.size, liveStates.values.any { it.isUpdatingEngine }) {
        installedYtDlpVersion = withContext(Dispatchers.IO) {
            YtDlpErrorAdvisor.getInstalledVersion(context)
        }
    }

    // Verify completed DB records and scan strictly Download/XPlay/{Video,Audio} off main thread
    var directFolderFiles by remember { mutableStateOf<Pair<List<File>, List<File>>>(emptyList<File>() to emptyList()) }
    var verifiedCompletedRecords by remember { mutableStateOf<Map<String, VerifiedDownloadTarget>>(emptyMap()) }
    LaunchedEffect(ytDlpDownloads, scanState.allVideosRaw.size, scanState.allAudioRaw.size) {
        val result = withContext(Dispatchers.IO) {
            val vFiles = YtDlpPaths.defaultVideoDir().listFiles()
                ?.filter { YtDlpPaths.isValidCompletedMediaFile(it, isVideo = true) }
                ?.sortedByDescending { it.lastModified() }
                .orEmpty()
            val aFiles = YtDlpPaths.defaultAudioDir().listFiles()
                ?.filter { YtDlpPaths.isValidCompletedMediaFile(it, isVideo = false) }
                ?.sortedByDescending { it.lastModified() }
                .orEmpty()
            val verified = buildMap<String, VerifiedDownloadTarget> {
                ytDlpDownloads
                    .asSequence()
                    .filter { it.status == YtDlpDownloadManager.STATUS_COMPLETED }
                    .forEach { rec ->
                        verifyDownloadRecordTarget(context, rec)?.let { target ->
                            put(rec.id, target)
                        }
                    }
            }
            Triple(vFiles, aFiles, verified)
        }
        directFolderFiles = result.first to result.second
        verifiedCompletedRecords = result.third
    }

    val activeJobs = remember(ytDlpDownloads, selectedFilter) {
        ytDlpDownloads.filter { item ->
            val isActiveOrFailed = item.status == YtDlpDownloadManager.STATUS_QUEUED ||
                item.status == YtDlpDownloadManager.STATUS_DOWNLOADING ||
                item.status == YtDlpDownloadManager.STATUS_MERGING ||
                item.status == YtDlpDownloadManager.STATUS_FAILED
            val matchesFilter = when (selectedFilter) {
                DownloadsFilter.ALL -> true
                DownloadsFilter.VIDEOS -> item.mediaType == "VIDEO"
                DownloadsFilter.AUDIO -> item.mediaType == "AUDIO"
            }
            isActiveOrFailed && matchesFilter
        }
    }

    // Strict allowlist: ONLY Download/XPlay/Audio/ for audio queue
    val allAudioForQueue = remember(scanState.allAudioRaw, directFolderFiles.second) {
        val mediaAudio = scanState.allAudioRaw.filter {
            YtDlpPaths.isExactXPlayRelativePath(it.relativePath, isVideo = false) &&
                YtDlpPaths.isValidCompletedMediaName(it.displayName, it.sizeBytes, isVideo = false)
        }
        val mediaNames = mediaAudio.mapTo(mutableSetOf()) { it.displayName.lowercase() }
        val extraFromDir = directFolderFiles.second
            .filter { it.name.lowercase() !in mediaNames }
            .mapIndexed { idx, f ->
                AudioItem(
                    mediaStoreId = -(200_000L + idx),
                    contentUri = Uri.fromFile(f).toString(),
                    displayName = f.name,
                    title = f.nameWithoutExtension,
                    artist = "XPlay Downloads",
                    album = "Downloads",
                    albumId = 0L,
                    bucketName = "Audio",
                    relativePath = YtDlpPaths.AUDIO_SUBFOLDER,
                    sizeBytes = f.length(),
                    durationMs = 0L,
                    mimeType = resolveDownloadMime(f.name, isVideo = false),
                    dateModifiedSec = f.lastModified() / 1000L,
                )
            }
        mediaAudio + extraFromDir
    }

    val completedItems = remember(
        ytDlpDownloads,
        verifiedCompletedRecords,
        scanState.allVideosRaw,
        allAudioForQueue,
        directFolderFiles,
        selectedFilter,
    ) {
        val list = mutableListOf<CompletedDownloadDisplay>()
        val seenKeys = mutableSetOf<String>()

        fun addIfNew(entry: CompletedDownloadDisplay, dedupToken: String) {
            if (dedupToken in seenKeys) return
            if (selectedFilter == DownloadsFilter.VIDEOS && !entry.isVideo) return
            if (selectedFilter == DownloadsFilter.AUDIO && entry.isVideo) return
            seenKeys.add(dedupToken)
            list.add(entry)
        }

        val mediaVideosStrict = scanState.allVideosRaw.filter {
            YtDlpPaths.isExactXPlayRelativePath(it.relativePath, isVideo = true) &&
                YtDlpPaths.isValidCompletedMediaName(it.displayName, it.sizeBytes, isVideo = true)
        }
        val mediaVideosByName = mediaVideosStrict.associateBy { it.displayName.lowercase() }
        val mediaAudioByName = allAudioForQueue.associateBy { it.displayName.lowercase() }

        // 1. Verified COMPLETED Room yt-dlp records only (existing target > 1024 bytes)
        ytDlpDownloads
            .filter { it.status == YtDlpDownloadManager.STATUS_COMPLETED }
            .forEach { rec ->
                val verified = verifiedCompletedRecords[rec.id] ?: return@forEach
                val isVideo = rec.mediaType == "VIDEO"
                val fileName = verified.displayName
                val file = verified.localFile
                val folderLabel = if (isVideo) YtDlpPaths.VIDEO_SUBFOLDER else YtDlpPaths.AUDIO_SUBFOLDER
                val sizeStr = MediaFormatters.formatBytes(verified.sizeBytes)
                val metaParts = listOfNotNull(
                    rec.qualityLabel.takeIf { it.isNotBlank() },
                    sizeStr.takeIf { it.isNotBlank() },
                    folderLabel,
                )
                if (isVideo) {
                    val matchedVideo = mediaVideosByName[fileName.lowercase()]
                        ?: VideoItem(
                            mediaStoreId = -(300_000L + rec.id.hashCode().toLong().coerceAtLeast(0L)),
                            contentUri = if (verified.pathOrUri.startsWith("content://", ignoreCase = true)) {
                                verified.pathOrUri
                            } else {
                                Uri.fromFile(file ?: File(verified.pathOrUri)).toString()
                            },
                            displayName = fileName,
                            title = rec.title,
                            bucketId = "ytdlp_video",
                            bucketName = "Video",
                            relativePath = YtDlpPaths.VIDEO_SUBFOLDER,
                            sizeBytes = verified.sizeBytes,
                            durationMs = 0L,
                            width = 0,
                            height = 0,
                            mimeType = resolveDownloadMime(fileName, isVideo = true),
                            dateModifiedSec = verified.lastModifiedMs / 1000L,
                            dateAddedSec = verified.lastModifiedMs / 1000L,
                        )
                    addIfNew(
                        CompletedDownloadDisplay(
                            key = "rec_${rec.id}",
                            title = fileName,
                            subtitle = metaParts.joinToString(" · "),
                            isVideo = true,
                            thumbnailModel = Uri.parse(matchedVideo.contentUri),
                            videoItem = matchedVideo,
                            recordId = rec.id,
                            filePathOrUri = verified.pathOrUri,
                            displayName = fileName,
                            dateModifiedMs = verified.lastModifiedMs,
                        ),
                        dedupToken = "v_${fileName.lowercase()}",
                    )
                } else {
                    val matchedAudio = mediaAudioByName[fileName.lowercase()]
                        ?: AudioItem(
                            mediaStoreId = -(400_000L + rec.id.hashCode().toLong().coerceAtLeast(0L)),
                            contentUri = if (verified.pathOrUri.startsWith("content://", ignoreCase = true)) {
                                verified.pathOrUri
                            } else {
                                Uri.fromFile(file ?: File(verified.pathOrUri)).toString()
                            },
                            displayName = fileName,
                            title = rec.title,
                            artist = rec.author.ifBlank { "XPlay Downloads" },
                            album = "Downloads",
                            albumId = 0L,
                            bucketName = "Audio",
                            relativePath = YtDlpPaths.AUDIO_SUBFOLDER,
                            sizeBytes = verified.sizeBytes,
                            durationMs = 0L,
                            mimeType = resolveDownloadMime(fileName, isVideo = false),
                            dateModifiedSec = verified.lastModifiedMs / 1000L,
                        )
                    addIfNew(
                        CompletedDownloadDisplay(
                            key = "rec_${rec.id}",
                            title = fileName,
                            subtitle = metaParts.joinToString(" · "),
                            isVideo = false,
                            thumbnailModel = null,
                            audioItem = matchedAudio,
                            recordId = rec.id,
                            filePathOrUri = verified.pathOrUri,
                            displayName = fileName,
                            dateModifiedMs = verified.lastModifiedMs,
                        ),
                        dedupToken = "a_${fileName.lowercase()}",
                    )
                }
            }

        // 2. Direct valid media files strictly inside Download/XPlay/Video/
        directFolderFiles.first.forEachIndexed { idx, f ->
            val matchedVideo = mediaVideosByName[f.name.lowercase()] ?: VideoItem(
                mediaStoreId = -(100_000L + idx),
                contentUri = Uri.fromFile(f).toString(),
                displayName = f.name,
                title = f.nameWithoutExtension,
                bucketId = "ytdlp_video",
                bucketName = "Video",
                relativePath = YtDlpPaths.VIDEO_SUBFOLDER,
                sizeBytes = f.length(),
                durationMs = 0L,
                width = 0,
                height = 0,
                mimeType = resolveDownloadMime(f.name, isVideo = true),
                dateModifiedSec = f.lastModified() / 1000L,
                dateAddedSec = f.lastModified() / 1000L,
            )
            addIfNew(
                CompletedDownloadDisplay(
                    key = "dirv_${f.absolutePath}",
                    title = f.name,
                    subtitle = "${matchedVideo.resolutionBadge ?: "Video"} · ${MediaFormatters.formatBytes(f.length())} · ${YtDlpPaths.VIDEO_SUBFOLDER}",
                    isVideo = true,
                    thumbnailModel = Uri.parse(matchedVideo.contentUri),
                    videoItem = matchedVideo,
                    filePathOrUri = f.absolutePath,
                    displayName = f.name,
                    dateModifiedMs = f.lastModified(),
                ),
                dedupToken = "v_${f.name.lowercase()}",
            )
        }

        // 3. MediaStore videos strictly inside Download/XPlay/Video/
        mediaVideosStrict.forEach { video ->
            val folder = YtDlpPaths.VIDEO_SUBFOLDER
            val name = video.displayName.ifBlank { video.title }
            addIfNew(
                CompletedDownloadDisplay(
                    key = "msv_${video.mediaKey}",
                    title = name,
                    subtitle = listOfNotNull(video.resolutionBadge, video.formattedSize, folder).joinToString(" · "),
                    isVideo = true,
                    thumbnailModel = Uri.parse(video.contentUri),
                    videoItem = video,
                    filePathOrUri = video.contentUri,
                    displayName = name,
                    dateModifiedMs = video.dateModifiedSec * 1000L,
                ),
                dedupToken = "v_${name.lowercase()}",
            )
        }

        // 4. Audio files strictly inside Download/XPlay/Audio/
        allAudioForQueue.forEach { track ->
            val folder = YtDlpPaths.AUDIO_SUBFOLDER
            val name = track.displayName.ifBlank { track.title }
            val pathOrUri = if (track.contentUri.startsWith("file://", ignoreCase = true)) {
                Uri.parse(track.contentUri).path ?: track.contentUri
            } else {
                track.contentUri
            }
            addIfNew(
                CompletedDownloadDisplay(
                    key = "msa_${track.mediaKey}_$name",
                    title = name,
                    subtitle = "${track.formatBadge} · ${track.formattedSize} · $folder",
                    isVideo = false,
                    thumbnailModel = null,
                    audioItem = track,
                    filePathOrUri = pathOrUri,
                    displayName = name,
                    dateModifiedMs = track.dateModifiedSec * 1000L,
                ),
                dedupToken = "a_${name.lowercase()}",
            )
        }
        list
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(M3Base)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Pure Material 3 Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = PrimaryWhite,
                    modifier = Modifier.size(24.dp),
                )
            }
            Text(
                text = "Downloads",
                color = PrimaryWhite,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
                fontFamily = appFont,
            )
            IconButton(
                onClick = {
                    onShowMessage("Saved in /storage/emulated/0/Download/XPlay/")
                },
            ) {
                Icon(
                    imageVector = Icons.Rounded.FolderOpen,
                    contentDescription = "Download folder info",
                    tint = PrimaryWhite,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        // Borderless Material 3 filter chips (All | Videos | Audio)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DownloadsFilter.entries.forEach { filter ->
                val active = selectedFilter == filter
                Box(
                    modifier = Modifier
                        .height(38.dp)
                        .clip(CircleShape)
                        .background(if (active) accentContainer else M3SurfaceHigh)
                        .clickable { selectedFilter = filter }
                        .padding(horizontal = 18.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = filter.label,
                        color = if (active) accentText else PrimaryWhite,
                        fontSize = 14.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        fontFamily = appFont,
                    )
                }
            }
        }

        if (activeJobs.isEmpty() && completedItems.isEmpty()) {
            EmptyMatteState("No downloads yet. Paste any link in Search to download videos or audio.")
        } else {
            val downloadsListState = rememberLazyListState()
            val downloadLabelsByIndex = remember(activeJobs, completedItems) {
                val labels = HashMap<Int, String>()
                var idx = 0
                if (activeJobs.isNotEmpty()) {
                    idx++ // active_downloads_header
                    activeJobs.forEach { job ->
                        val lbl = FastScrollerLabels.formatMonthYearMs(job.createdAtMs)
                            ?: FastScrollerLabels.firstLetter(job.title)
                        if (lbl != null) labels[idx] = lbl
                        idx++
                    }
                }
                if (completedItems.isNotEmpty()) {
                    idx++ // completed_downloads_header
                    completedItems.forEach { item ->
                        val lbl = FastScrollerLabels.formatMonthYearMs(item.dateModifiedMs)
                            ?: FastScrollerLabels.firstLetter(item.title)
                        if (lbl != null) labels[idx] = lbl
                        idx++
                    }
                }
                labels
            }
            XPlayFastScroller(
                state = downloadsListState,
                modifier = Modifier.weight(1f),
                labelProvider = { firstIdx -> downloadLabelsByIndex[firstIdx] },
            ) {
                LazyColumn(
                    state = downloadsListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (activeJobs.isNotEmpty()) {
                        item(key = "active_downloads_header") {
                            Text(
                                text = "Active downloads",
                                color = TextSecondary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = appFont,
                            )
                        }
                        items(
                            items = activeJobs,
                            key = { "act_${it.id}" },
                            contentType = { if (it.status == YtDlpDownloadManager.STATUS_FAILED) "dl_failed" else "dl_active" },
                        ) { job ->
                            val live = liveStates[job.id]
                            if (job.status == YtDlpDownloadManager.STATUS_FAILED) {
                                val diagnosis = remember(
                                    job.id,
                                    job.errorMessage,
                                    job.mediaType,
                                    job.qualityLabel,
                                    live?.fullError,
                                    live?.recentLogs,
                                    installedYtDlpVersion,
                                ) {
                                    YtDlpErrorAdvisor.diagnose(
                                        fullError = live?.fullError ?: job.errorMessage,
                                        recentLogs = live?.recentLogs.orEmpty(),
                                        installedVersion = installedYtDlpVersion,
                                        mediaType = job.mediaType,
                                        qualityLabel = job.qualityLabel,
                                    )
                                }
                                FailedDownloadCard(
                                    job = job,
                                    diagnosis = diagnosis,
                                    isUpdatingEngine = live?.isUpdatingEngine == true,
                                    updatingStatusText = live?.statusText?.takeIf { it.isNotBlank() } ?: "Updating yt-dlp…",
                                    onOpenDetails = { logDialogJob = job },
                                    onPrimaryAction = { onErrorFixAction(job, diagnosis.primaryAction) },
                                    onDismissRemove = { onRemoveDownloadRecord(job.id) },
                                )
                            } else {
                                ActiveDownloadCard(
                                    job = job,
                                    live = live,
                                    accent = accent,
                                    accentContainer = accentContainer,
                                    onOpenLogs = { logDialogJob = job },
                                    onCancel = { onCancelDownload(job.id) },
                                )
                            }
                        }
                    }

                    if (completedItems.isNotEmpty()) {
                        item(key = "completed_downloads_header") {
                            Text(
                                text = "Completed",
                                color = TextSecondary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(top = if (activeJobs.isNotEmpty()) 8.dp else 0.dp),
                                fontFamily = appFont,
                            )
                        }
                        items(
                            items = completedItems,
                            key = { it.key },
                            contentType = { if (it.isVideo) "dl_done_video" else "dl_done_audio" },
                        ) { item ->
                            CompletedDownloadCard(
                                item = item,
                                accent = accent,
                                accentContainer = accentContainer,
                                onClick = {
                                    if (item.isVideo) {
                                        item.videoItem?.let(onPlayVideo)
                                            ?: onShowMessage("File is no longer available on device.")
                                    } else {
                                        item.audioItem?.let { onPlayAudio(it, allAudioForQueue) }
                                            ?: onShowMessage("Audio file is no longer available on device.")
                                    }
                                },
                                onShare = {
                                    if (item.isVideo) {
                                        item.videoItem?.let { shareVideo(context, it) }
                                    } else {
                                        item.audioItem?.let { shareAudio(context, it) }
                                    }
                                },
                                onDeleteClick = { pendingDeleteTarget = item },
                            )
                        }
                    }
                }
            }
        }
    }

    // Smart Error & Solution Modal Dialog for failed jobs; simple log dialog for running jobs
    logDialogJob?.let { job ->
        val freshJob = ytDlpDownloads.firstOrNull { it.id == job.id } ?: job
        val live = liveStates[freshJob.id]
        val isFailed = freshJob.status == YtDlpDownloadManager.STATUS_FAILED
        if (isFailed) {
            val diagnosis = remember(
                freshJob.id,
                freshJob.errorMessage,
                freshJob.mediaType,
                freshJob.qualityLabel,
                live?.fullError,
                live?.recentLogs,
                installedYtDlpVersion,
            ) {
                YtDlpErrorAdvisor.diagnose(
                    fullError = live?.fullError ?: freshJob.errorMessage,
                    recentLogs = live?.recentLogs.orEmpty(),
                    installedVersion = installedYtDlpVersion,
                    mediaType = freshJob.mediaType,
                    qualityLabel = freshJob.qualityLabel,
                )
            }
            SmartErrorSolutionDialog(
                diagnosis = diagnosis,
                isUpdatingEngine = live?.isUpdatingEngine == true,
                onDismiss = { logDialogJob = null },
                onAction = { action ->
                    logDialogJob = null
                    onErrorFixAction(freshJob, action)
                },
                onCopyLog = {
                    clipboard.setText(AnnotatedString(diagnosis.fullTechnicalLog))
                    onShowMessage("Technical log copied to clipboard")
                },
            )
        } else {
            val logText = remember(live?.fullError, live?.recentLogs, live?.statusText) {
                buildString {
                    val lines = live?.recentLogs.orEmpty()
                    if (lines.isNotEmpty()) {
                        lines.forEach { appendLine(it) }
                    } else {
                        appendLine(live?.statusText ?: "Waiting for downloader output…")
                    }
                }.trim()
            }
            AlertDialog(
                onDismissRequest = { logDialogJob = null },
                containerColor = ErrorCardSurface,
                titleContentColor = PrimaryWhite,
                title = {
                    Text(
                        text = "Download log",
                        fontWeight = FontWeight.Bold,
                        fontFamily = appFont,
                    )
                },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = freshJob.title,
                            color = TextSecondary,
                            fontSize = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            fontFamily = appFont,
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .clip(RoundedCornerShape(14.dp))
                                .background(ErrorTechLogBg)
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp),
                        ) {
                            Text(
                                text = logText,
                                color = Color(0xFFD4D4DC),
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(logText))
                            onShowMessage("Log copied to clipboard")
                        },
                    ) {
                        Text("Copy", color = ErrorCoralSoft, fontWeight = FontWeight.SemiBold, fontFamily = appFont)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { logDialogJob = null }) {
                        Text("Close", color = TextSecondary, fontFamily = appFont)
                    }
                },
            )
        }
    }

    // Destructive Delete Confirmation Dialog for Completed Downloads
    pendingDeleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteTarget = null },
            containerColor = ErrorCardSurface,
            titleContentColor = PrimaryWhite,
            title = {
                Text(
                    text = "Delete download?",
                    fontWeight = FontWeight.Bold,
                    fontFamily = appFont,
                )
            },
            text = {
                Text(
                    text = "\"${target.title}\" will be permanently deleted from this device.",
                    color = TextSecondary,
                    fontSize = 14.sp,
                    fontFamily = appFont,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteTarget = null
                        onDeleteCompleted(
                            target.filePathOrUri,
                            target.displayName,
                            target.isVideo,
                            target.recordId,
                        )
                    },
                ) {
                    Text(
                        text = "Delete",
                        color = ErrorCoralPrimary,
                        fontWeight = FontWeight.Bold,
                        fontFamily = appFont,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTarget = null }) {
                    Text("Cancel", color = TextSecondary, fontFamily = appFont)
                }
            },
        )
    }
}

private val ErrorCardSurface = Color(0xFF1C1D23)
private val ErrorNeutralPill = Color(0xFF23252E)
private val ErrorSolutionSurface = Color(0xFF261C1E)
private val ErrorIconBadgeBg = Color(0xFF3A1E22)
private val ErrorTechLogBg = Color(0xFF14151A)
private val ErrorCoralPrimary = Color(0xFFF28B82)
private val ErrorOnCoral = Color(0xFF3E0407)
private val ErrorCoralSoft = Color(0xFFFFB4AB)

@Composable
private fun FailedDownloadCard(
    job: YtDlpDownloadEntity,
    diagnosis: YtDlpErrorDiagnosis,
    isUpdatingEngine: Boolean,
    updatingStatusText: String,
    onOpenDetails: () -> Unit,
    onPrimaryAction: () -> Unit,
    onDismissRemove: () -> Unit,
) {
    val context = LocalContext.current
    val appFont = XPlayThemeValues.tokens.appFontFamily

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(ErrorCardSurface)
            .clickable(onClick = onOpenDetails)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Top row: thumbnail + title + concise error line + dismiss X
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (job.mediaType == "AUDIO") ErrorIconBadgeBg else ErrorNeutralPill),
                contentAlignment = Alignment.Center,
            ) {
                if (job.thumbnailUrl.isNotBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(job.thumbnailUrl)
                            .size(160, 160)
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .diskCachePolicy(CachePolicy.ENABLED)
                            .crossfade(false)
                            .build(),
                        contentDescription = job.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = if (job.mediaType == "AUDIO") Icons.Rounded.MusicNote else Icons.Outlined.Videocam,
                        contentDescription = job.title,
                        tint = if (job.mediaType == "AUDIO") ErrorCoralSoft else TextSecondary,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = job.title,
                    color = PrimaryWhite,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 20.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    fontFamily = appFont,
                )
                Text(
                    text = if (isUpdatingEngine) updatingStatusText else diagnosis.cardErrorLine,
                    color = ErrorCoralSoft,
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    fontFamily = appFont,
                )
            }
            IconButton(
                onClick = onDismissRemove,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Remove failed download",
                    tint = TextSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        if (isUpdatingEngine) {
            LinearProgressIndicator(
                color = ErrorCoralPrimary,
                trackColor = ErrorNeutralPill,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CircleShape),
            )
        } else {
            // Inline solution box (borderless #261C1E)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ErrorSolutionSurface)
                    .clickable(onClick = onOpenDetails)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lightbulb,
                    contentDescription = "Suggested fix",
                    tint = ErrorCoralSoft,
                    modifier = Modifier
                        .padding(top = 1.dp)
                        .size(18.dp),
                )
                Text(
                    text = diagnosis.inlineFixHint,
                    color = Color(0xFFE8DCE0),
                    fontSize = 13.5.sp,
                    lineHeight = 18.sp,
                    fontFamily = appFont,
                )
            }
        }

        // Action pills row: coral primary action + neutral Details pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onPrimaryAction,
                enabled = !isUpdatingEngine,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ErrorCoralPrimary,
                    contentColor = ErrorOnCoral,
                    disabledContainerColor = ErrorCoralPrimary.copy(alpha = 0.45f),
                    disabledContentColor = ErrorOnCoral.copy(alpha = 0.7f),
                ),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = diagnosis.primaryAction.label,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isUpdatingEngine) "Updating yt-dlp…" else diagnosis.primaryAction.label,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontFamily = appFont,
                )
            }
            Box(
                modifier = Modifier
                    .height(46.dp)
                    .clip(CircleShape)
                    .background(ErrorNeutralPill)
                    .clickable(onClick = onOpenDetails)
                    .padding(horizontal = 22.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Details",
                    color = PrimaryWhite,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = appFont,
                )
            }
        }
    }
}

@Composable
private fun SmartErrorSolutionDialog(
    diagnosis: YtDlpErrorDiagnosis,
    isUpdatingEngine: Boolean,
    onDismiss: () -> Unit,
    onAction: (ErrorFixAction) -> Unit,
    onCopyLog: () -> Unit,
) {
    val appFont = XPlayThemeValues.tokens.appFontFamily
    var logExpanded by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(ErrorCardSurface)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1. Header: circular error icon badge + title/subtitle + X close button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(ErrorIconBadgeBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = "Download error",
                        tint = ErrorCoralSoft,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = diagnosis.shortTitle,
                        color = PrimaryWhite,
                        fontSize = 18.5.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 22.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        fontFamily = appFont,
                    )
                    Text(
                        text = diagnosis.subtitle,
                        color = Color(0xFF9D9DA8),
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontFamily = appFont,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close dialog",
                        tint = TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // 2. Recommended fix card (#261C1E borderless)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(ErrorSolutionSurface)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lightbulb,
                        contentDescription = "Recommended fix",
                        tint = ErrorCoralSoft,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Recommended fix",
                        color = ErrorCoralSoft,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = appFont,
                    )
                }
                Text(
                    text = diagnosis.explanation,
                    color = Color(0xFFEAE3E4),
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                    fontFamily = appFont,
                )
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    diagnosis.steps.forEach { step ->
                        Text(
                            text = step,
                            color = Color(0xFFB7ABB0),
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                            fontFamily = appFont,
                        )
                    }
                }
            }

            // 3. Action buttons row: coral primary + optional secondary tonal pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = { onAction(diagnosis.primaryAction) },
                    enabled = !isUpdatingEngine,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ErrorCoralPrimary,
                        contentColor = ErrorOnCoral,
                        disabledContainerColor = ErrorCoralPrimary.copy(alpha = 0.45f),
                        disabledContentColor = ErrorOnCoral.copy(alpha = 0.7f),
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = diagnosis.primaryAction.label,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isUpdatingEngine) "Updating yt-dlp…" else diagnosis.primaryAction.label,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontFamily = appFont,
                    )
                }
                diagnosis.secondaryAction?.let { secondary ->
                    Box(
                        modifier = Modifier
                            .height(48.dp)
                            .clip(CircleShape)
                            .background(ErrorNeutralPill)
                            .clickable(enabled = !isUpdatingEngine) { onAction(secondary) }
                            .padding(horizontal = 20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = secondary.label,
                            color = PrimaryWhite,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            fontFamily = appFont,
                        )
                    }
                }
            }

            // 4. Expandable Technical log box (#14151A borderless)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ErrorTechLogBg)
                    .clickable { logExpanded = !logExpanded }
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (logExpanded) "Technical log (tap to collapse)" else "Technical log",
                        color = Color(0xFF9D9DA8),
                        fontSize = 13.sp,
                        fontFamily = appFont,
                    )
                    Text(
                        text = "Copy log",
                        color = ErrorCoralSoft,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable(onClick = onCopyLog),
                        fontFamily = appFont,
                    )
                }
                if (logExpanded) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Text(
                            text = diagnosis.fullTechnicalLog,
                            color = Color(0xFFDCDCE2),
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                } else {
                    Text(
                        text = diagnosis.primaryErrorPreview,
                        color = Color(0xFFDCDCE2),
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }

            // 5. Footer Close button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onDismiss) {
                    Text(
                        text = "Close",
                        color = Color(0xFFD8D8E0),
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = appFont,
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveDownloadCard(
    job: YtDlpDownloadEntity,
    live: YtDlpLiveTaskState?,
    accent: Color,
    accentContainer: Color,
    onOpenLogs: () -> Unit,
    onCancel: () -> Unit,
) {
    val context = LocalContext.current
    val appFont = XPlayThemeValues.tokens.appFontFamily
    val effectiveProgress = if (live != null && live.progressPercent >= 0f) {
        live.progressPercent
    } else {
        job.progressPercent
    }
    val statusText = when (job.status) {
        YtDlpDownloadManager.STATUS_QUEUED -> {
            live?.statusText?.takeIf { it.isNotBlank() } ?: "Queued…"
        }
        YtDlpDownloadManager.STATUS_MERGING -> {
            live?.statusText?.takeIf { it.isNotBlank() } ?: "Merging with FFmpeg…"
        }
        else -> {
            val base = live?.statusText?.takeIf { it.isNotBlank() }
            if (base != null) {
                base
            } else if (effectiveProgress > 0f) {
                val pct = effectiveProgress.toInt().coerceIn(0, 100)
                val eta = live?.etaSeconds?.takeIf { it > 0L } ?: job.etaSeconds
                if (eta > 0L) "Downloading · $pct% · ${eta}s left" else "Downloading · $pct%"
            } else {
                "Connecting…"
            }
        }
    }
    val showIndeterminate = job.status == YtDlpDownloadManager.STATUS_QUEUED ||
        job.status == YtDlpDownloadManager.STATUS_MERGING ||
        effectiveProgress <= 0f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(M3Card)
            .clickable(onClick = onOpenLogs)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (job.mediaType == "AUDIO") accentContainer else M3SurfaceHigh),
            contentAlignment = Alignment.Center,
        ) {
            if (job.thumbnailUrl.isNotBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(job.thumbnailUrl)
                        .size(160, 160)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .crossfade(false)
                        .build(),
                    contentDescription = job.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = if (job.mediaType == "AUDIO") Icons.Rounded.MusicNote else Icons.Outlined.Videocam,
                    contentDescription = job.title,
                    tint = if (job.mediaType == "AUDIO") accentTonalText(accent) else TextSecondary,
                    modifier = Modifier.size(26.dp),
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = job.title,
                color = PrimaryWhite,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                fontFamily = appFont,
            )
            Text(
                text = statusText,
                color = TextSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                fontFamily = appFont,
            )
            if (showIndeterminate) {
                LinearProgressIndicator(
                    color = accent,
                    trackColor = M3SurfaceHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape),
                )
            } else {
                LinearProgressIndicator(
                    progress = { (effectiveProgress / 100f).coerceIn(0f, 1f) },
                    color = accent,
                    trackColor = M3SurfaceHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape),
                )
            }
        }
        IconButton(onClick = onCancel, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Cancel download",
                tint = PrimaryWhite,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun CompletedDownloadCard(
    item: CompletedDownloadDisplay,
    accent: Color,
    accentContainer: Color,
    onClick: () -> Unit,
    onShare: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    val context = LocalContext.current
    val appFont = XPlayThemeValues.tokens.appFontFamily
    var showMenu by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(M3Card)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (item.isVideo) M3SurfaceHigh else accentContainer),
            contentAlignment = Alignment.Center,
        ) {
            if (item.isVideo && item.thumbnailModel != null) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(item.thumbnailModel)
                        .size(160, 160)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .crossfade(false)
                        .build(),
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = if (item.isVideo) Icons.Outlined.Videocam else Icons.Rounded.MusicNote,
                    contentDescription = item.title,
                    tint = if (item.isVideo) TextSecondary else accentTonalText(accent),
                    modifier = Modifier.size(28.dp),
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = item.title,
                color = PrimaryWhite,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontFamily = appFont,
            )
            Text(
                text = item.subtitle,
                color = TextMuted,
                fontSize = 12.5.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                fontFamily = appFont,
            )
        }
        Box {
            IconButton(
                onClick = { showMenu = true },
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Options for ${item.title}",
                    tint = PrimaryWhite,
                    modifier = Modifier.size(20.dp),
                )
            }
            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false },
                containerColor = M3SurfaceHigh,
            ) {
                DropdownMenuItem(
                    text = { Text("Share", color = PrimaryWhite, fontFamily = appFont) },
                    leadingIcon = { Icon(Icons.Outlined.Share, "Share", tint = TextSecondary) },
                    onClick = {
                        showMenu = false
                        onShare()
                    },
                )
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MatteHairline,
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Delete",
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = appFont,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Delete download",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    },
                    onClick = {
                        showMenu = false
                        onDeleteClick()
                    },
                )
            }
        }
    }
}

private fun resolveDownloadMime(fileName: String, isVideo: Boolean): String {
    return when (fileName.substringAfterLast('.', "").lowercase()) {
        "mp4", "m4v" -> "video/mp4"
        "mkv" -> "video/x-matroska"
        "webm" -> "video/webm"
        "mov" -> "video/quicktime"
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "opus" -> "audio/opus"
        "ogg" -> "audio/ogg"
        "flac" -> "audio/flac"
        "wav" -> "audio/wav"
        else -> if (isVideo) "video/mp4" else "audio/mpeg"
    }
}

@Composable
fun Mp3ConverterSubScreen(
    videos: List<VideoItem>,
    extractedAudio: List<AudioItem>,
    tasks: List<ExtractionTask>,
    onExtractVideo: (VideoItem) -> Unit,
    onPlayAudio: (AudioItem, List<AudioItem>) -> Unit,
    onBack: () -> Unit,
) {
    val accent = XPlayThemeValues.tokens.accent
    var showVideoPicker by remember { mutableStateOf(false) }

    MatteSubScreenScaffold(
        title = "MP3 Converter",
        onBack = onBack,
        trailing = {
            TextButton(onClick = { showVideoPicker = true }) {
                Text("Select Video", color = accent, fontWeight = FontWeight.SemiBold)
            }
        },
    ) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MatteSurface)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Outlined.Headphones, null, tint = accent, modifier = Modifier.size(22.dp))
                        Text(
                            text = "Extract Audio from Local Video",
                            color = PrimaryWhite,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        text = "Saves lossless-muxed M4A audio into Music/XPlay/ and adds it straight to your Music tab.",
                        color = TextMuted,
                        fontSize = 12.5.sp,
                    )
                    Button(
                        onClick = { showVideoPicker = true },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrimaryWhite,
                            contentColor = OnPrimaryBlack,
                        ),
                        modifier = Modifier.height(46.dp),
                    ) {
                        Icon(Icons.Outlined.AudioFile, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pick Local Video", fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (tasks.isNotEmpty()) {
                item { MatteSectionLabel("CONVERSION TASKS") }
                items(tasks, key = { it.id }) { task ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MatteSurface)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(task.outputName, color = PrimaryWhite, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = when (task.status) {
                                ExtractionStatus.QUEUED -> "Queued..."
                                ExtractionStatus.EXTRACTING -> "Extracting ${(task.progress * 100).toInt()}%"
                                ExtractionStatus.COMPLETED -> "Completed · Saved to Music/XPlay"
                                ExtractionStatus.FAILED -> task.error ?: "Conversion failed"
                            },
                            color = if (task.status == ExtractionStatus.FAILED) accent else TextMuted,
                            fontSize = 12.sp,
                        )
                        if (task.status == ExtractionStatus.EXTRACTING) {
                            LinearProgressIndicator(
                                progress = { task.progress.coerceIn(0f, 1f) },
                                color = accent,
                                trackColor = MatteTrack,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(CircleShape),
                            )
                        }
                    }
                }
            }

            item { MatteSectionLabel("EXTRACTED AUDIO (${extractedAudio.size})") }
            if (extractedAudio.isEmpty()) {
                item {
                    Text(
                        text = "No extracted audio files yet. Pick a local video above to extract its audio track.",
                        color = TextMuted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
            } else {
                items(extractedAudio, key = { it.mediaKey }) { track ->
                    SimpleMediaRow(
                        title = track.title,
                        subtitle = "${track.formattedDuration} · ${track.formattedSize} · ${track.formatBadge}",
                        isVideo = false,
                        onClick = { onPlayAudio(track, extractedAudio) },
                    )
                }
            }
        }
    }

    if (showVideoPicker) {
        ModalBottomSheet(
            onDismissRequest = { showVideoPicker = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SurfaceGlassSheet,
            contentColor = PrimaryWhite,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Select Video to Extract", color = PrimaryWhite, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                HorizontalDivider(color = MatteHairline)
                LazyColumn(
                    modifier = Modifier.heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(videos, key = { it.mediaKey }) { video ->
                        SimpleMediaRow(
                            title = video.title,
                            subtitle = "${video.bucketName} · ${video.formattedDuration} · ${video.formattedSize}",
                            isVideo = true,
                            onClick = {
                                showVideoPicker = false
                                onExtractVideo(video)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FileTransferSubScreen(
    scanState: MediaScanState,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val accent = XPlayThemeValues.tokens.accent
    val selectedKeys = remember { mutableStateListOf<String>() }

    val allEntries = remember(scanState.allVideosRaw, scanState.allAudioRaw) {
        scanState.allVideosRaw.map {
            TransferCandidate(
                key = it.mediaKey,
                title = it.title,
                uri = it.contentUri,
                mimeType = it.mimeType,
                isVideo = true,
                formattedSize = it.formattedSize,
                dateModifiedSec = it.dateModifiedSec,
            )
        } + scanState.allAudioRaw.map {
            TransferCandidate(
                key = it.mediaKey,
                title = it.title,
                uri = it.contentUri,
                mimeType = it.mimeType,
                isVideo = false,
                formattedSize = it.formattedSize,
                dateModifiedSec = it.dateModifiedSec,
                albumArtUri = it.contentUri,
            )
        }
    }
    val transferListState = rememberLazyListState()

    MatteSubScreenScaffold(
        title = "File Transfer",
        onBack = onBack,
        trailing = {
            if (selectedKeys.isNotEmpty()) {
                TextButton(onClick = { selectedKeys.clear() }) {
                    Text("Clear", color = TextSecondary)
                }
            }
        },
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            XPlayFastScroller(
                state = transferListState,
                modifier = Modifier.weight(1f),
                labelProvider = { idx ->
                    allEntries.getOrNull(idx)?.let {
                        FastScrollerLabels.formatMonthYear(it.dateModifiedSec)
                            ?: FastScrollerLabels.firstLetter(it.title)
                    }
                },
            ) {
                LazyColumn(
                    state = transferListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (allEntries.isEmpty()) {
                        item { EmptyMatteState("No local media files available to share.") }
                    } else {
                        items(
                            items = allEntries,
                            key = { it.key },
                            contentType = { if (it.isVideo) "transfer_video" else "transfer_audio" },
                        ) { item ->
                            val checked = item.key in selectedKeys
                            val thumbModel: Any? = remember(item.isVideo, item.uri, item.albumArtUri) {
                                if (item.isVideo) {
                                    item.uri.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                                } else {
                                    item.albumArtUri?.takeIf { it.isNotBlank() }?.let {
                                        com.xplay.media.ui.components.EmbeddedAudioArtRequest(it)
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MatteSurface)
                                    .clickable {
                                        if (checked) selectedKeys.remove(item.key) else selectedKeys.add(item.key)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = if (checked) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                    contentDescription = if (checked) "Selected" else "Not selected",
                                    tint = if (checked) accent else TextMuted,
                                    modifier = Modifier.size(22.dp),
                                )
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF23252E)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = if (item.isVideo) Icons.Outlined.Videocam else Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        tint = TextMuted,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    if (thumbModel != null) {
                                        AsyncImage(
                                            model = remember(thumbModel) {
                                                ImageRequest.Builder(context)
                                                    .data(thumbModel)
                                                    .size(160)
                                                    .memoryCachePolicy(CachePolicy.ENABLED)
                                                    .diskCachePolicy(CachePolicy.ENABLED)
                                                    .crossfade(false)
                                                    .build()
                                            },
                                            contentDescription = item.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.title, color = PrimaryWhite, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${if (item.isVideo) "Video" else "Audio"} · ${item.formattedSize}", color = TextMuted, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = MatteHairline)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            ) {
                Button(
                    onClick = {
                        val chosen = allEntries.filter { it.key in selectedKeys }
                        if (chosen.size == 1) {
                            val single = chosen.first()
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = single.mimeType.ifBlank { if (single.isVideo) "video/*" else "audio/*" }
                                putExtra(Intent.EXTRA_STREAM, Uri.parse(single.uri))
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(intent, "Share ${single.title}"))
                        } else if (chosen.size > 1) {
                            val uris = ArrayList(chosen.map { Uri.parse(it.uri) })
                            val allVid = chosen.all { it.isVideo }
                            val allAud = chosen.none { it.isVideo }
                            val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                                type = when {
                                    allVid -> "video/*"
                                    allAud -> "audio/*"
                                    else -> "*/*"
                                }
                                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(intent, "Share ${chosen.size} files"))
                        }
                    },
                    enabled = selectedKeys.isNotEmpty(),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryWhite,
                        contentColor = OnPrimaryBlack,
                        disabledContainerColor = MatteTrack,
                        disabledContentColor = TextMuted,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                ) {
                    Icon(Icons.Outlined.Share, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (selectedKeys.isEmpty()) "Select files to share" else "Share Selected (${selectedKeys.size})",
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

private data class TransferCandidate(
    val key: String,
    val title: String,
    val uri: String,
    val mimeType: String,
    val isVideo: Boolean,
    val formattedSize: String,
    val dateModifiedSec: Long = 0L,
    val albumArtUri: String? = null,
)

@Composable
fun MediaManageSubScreen(
    folders: List<ManagedFolderEntry>,
    onToggleFolderHidden: (String) -> Unit,
    onBack: () -> Unit,
    onShowAllFolders: () -> Unit = {},
) {
    val accent = XPlayThemeValues.tokens.accent
    val hiddenCount = remember(folders) { folders.count { it.isHidden } }
    MatteSubScreenScaffold(title = "Media Manage", onBack = onBack) {
        if (folders.isEmpty()) {
            EmptyMatteState("No local folders scanned yet.")
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Hidden & Visible Folders",
                                color = accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.4.sp,
                            )
                            if (hiddenCount > 0) {
                                TextButton(onClick = onShowAllFolders) {
                                    Text(
                                        text = "Show all ($hiddenCount)",
                                        color = PrimaryWhite,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                        Text(
                            text = "Toggle folders off to hide them from Videos and Music tabs without deleting any files.",
                            color = TextMuted,
                            fontSize = 12.5.sp,
                        )
                    }
                }
                items(folders, key = { it.bucketName }) { folder ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MatteSurface)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Folder,
                            contentDescription = null,
                            tint = if (folder.isHidden) TextMuted else PrimaryWhite,
                            modifier = Modifier.size(22.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = folder.bucketName,
                                color = if (folder.isHidden) TextMuted else PrimaryWhite,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(folder.summary, color = TextMuted, fontSize = 12.sp)
                        }
                        Switch(
                            checked = !folder.isHidden,
                            onCheckedChange = { onToggleFolderHidden(folder.bucketName) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = PrimaryWhite,
                                checkedTrackColor = accent,
                                uncheckedThumbColor = PrimaryWhite,
                                uncheckedTrackColor = MatteTrack,
                                uncheckedBorderColor = Color.Transparent,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ThemePickerSheet(
    prefs: UserPrefsEntity,
    onUpdatePrefs: ((UserPrefsEntity) -> UserPrefsEntity) -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = XPlayThemeValues.tokens.accent
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MatteSurface,
        contentColor = PrimaryWhite,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text("Theme & Appearance", color = PrimaryWhite, fontSize = 18.sp, fontWeight = FontWeight.Bold)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MatteSectionLabel("SURFACE")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ChoiceChipPill(
                        label = "Pitch Black",
                        selected = prefs.themeSurfaceMode == "PITCH_BLACK",
                        onClick = { onUpdatePrefs { it.copy(themeSurfaceMode = "PITCH_BLACK") } },
                    )
                    ChoiceChipPill(
                        label = "Obsidian",
                        selected = prefs.themeSurfaceMode == "OBSIDIAN",
                        onClick = { onUpdatePrefs { it.copy(themeSurfaceMode = "OBSIDIAN") } },
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MatteSectionLabel("ACCENT COLOR")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    listOf(
                        Triple("CRIMSON", "Crimson", AccentRed),
                        Triple("AMBER", "Amber", AccentAmber),
                        Triple("EMERALD", "Emerald", AccentEmerald),
                        Triple("ICE_BLUE", "Ice Blue", AccentIceBlue),
                    ).forEach { (key, label, swatch) ->
                        val selected = prefs.themeAccentKey == key
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (selected) MatteTrack else Color(0xFF0E0E12))
                                .border(1.dp, if (selected) swatch else MatteHairline, CircleShape)
                                .clickable { onUpdatePrefs { it.copy(themeAccentKey = key) } }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(swatch),
                            )
                            Text(
                                text = label,
                                color = if (selected) PrimaryWhite else TextSecondary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MatteSectionLabel("LIST DENSITY")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ChoiceChipPill(
                        label = "Comfortable",
                        selected = prefs.listDensity == "COMFORTABLE",
                        onClick = { onUpdatePrefs { it.copy(listDensity = "COMFORTABLE") } },
                    )
                    ChoiceChipPill(
                        label = "Compact",
                        selected = prefs.listDensity == "COMPACT",
                        onClick = { onUpdatePrefs { it.copy(listDensity = "COMPACT") } },
                    )
                }
            }

            Button(
                onClick = onDismiss,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = PrimaryWhite),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
            ) {
                Text("Done", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun HistorySubScreen(
    history: List<PlaybackProgressEntity>,
    scanState: MediaScanState,
    onResumeVideo: (VideoItem) -> Unit,
    onResumeAudio: (AudioItem) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onClearAll: () -> Unit,
    onBack: () -> Unit,
) {
    val accent = XPlayThemeValues.tokens.accent
    var showClearDialog by remember { mutableStateOf(false) }

    val videosByKey = remember(scanState.allVideosRaw) { scanState.allVideosRaw.associateBy { it.mediaKey } }
    val audioByKey = remember(scanState.allAudioRaw) { scanState.allAudioRaw.associateBy { it.mediaKey } }

    MatteSubScreenScaffold(
        title = "History",
        onBack = onBack,
        trailing = {
            if (history.isNotEmpty()) {
                TextButton(onClick = { showClearDialog = true }) {
                    Text("Clear All", color = accent, fontWeight = FontWeight.SemiBold)
                }
            }
        },
    ) {
        if (history.isEmpty()) {
            EmptyMatteState("Your watch and listen history is empty.")
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(history, key = { it.mediaKey }) { entry ->
                    val video = videosByKey[entry.mediaKey]
                    val audio = audioByKey[entry.mediaKey]
                    val title = video?.title ?: audio?.title ?: entry.mediaKey
                    val isVideo = entry.mediaType == MediaKind.VIDEO.name
                    val progressText = "${MediaFormatters.formatTimestamp(entry.lastPositionMs)} / ${MediaFormatters.formatTimestamp(entry.durationMs)}"

                    SimpleMediaRow(
                        title = title,
                        subtitle = "${if (isVideo) "Video" else "Audio"} · $progressText",
                        isVideo = isVideo,
                        onClick = {
                            if (video != null) onResumeVideo(video)
                            else if (audio != null) onResumeAudio(audio)
                        },
                        trailingIcon = Icons.Outlined.DeleteOutline,
                        onTrailingClick = { onDeleteEntry(entry.mediaKey) },
                    )
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = MatteSurface,
            titleContentColor = PrimaryWhite,
            textContentColor = TextSecondary,
            title = { Text("Clear all history?", fontWeight = FontWeight.Bold) },
            text = { Text("This removes all saved resume positions and watch history from Room DB.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        onClearAll()
                    },
                ) {
                    Text("Clear", color = accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            },
        )
    }
}

@Composable
fun CleanSubScreen(
    scanState: MediaScanState,
    onMoveVideoToTrash: (VideoItem) -> Unit,
    onMoveAudioToTrash: (AudioItem) -> Unit,
    onMessage: (String) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val accent = XPlayThemeValues.tokens.accent
    var storage by remember { mutableStateOf(DeviceStorageStats(1L, 0L, 0L, 0)) }
    var cacheBytes by remember { mutableLongStateOf(0L) }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        val loadedStorage = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            readDeviceStorageStats()
        }
        val loadedCache = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            measureCoilCacheBytes(context.cacheDir)
        }
        storage = loadedStorage
        cacheBytes = loadedCache
    }

    var largeVideos by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var largeAudio by remember { mutableStateOf<List<AudioItem>>(emptyList()) }
    var duplicateVideos by remember { mutableStateOf<List<VideoItem>>(emptyList()) }

    LaunchedEffect(scanState.allVideosRaw, scanState.allAudioRaw) {
        val (lv, la, dv) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val lVid = scanState.allVideosRaw
                .filter { it.sizeBytes >= 100L * 1024L * 1024L }
                .sortedByDescending { it.sizeBytes }
            val lAud = scanState.allAudioRaw
                .filter { it.sizeBytes >= 100L * 1024L * 1024L }
                .sortedByDescending { it.sizeBytes }
            val dVid = scanState.allVideosRaw
                .groupBy { "${it.sizeBytes}_${it.durationMs / 1000L}" }
                .values
                .filter { it.size > 1 }
                .flatten()
            Triple(lVid, lAud, dVid)
        }
        largeVideos = lv
        largeAudio = la
        duplicateVideos = dv
    }

    MatteSubScreenScaffold(title = "Clean Storage", onBack = onBack) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MatteSurface)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Device Storage", color = PrimaryWhite, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = "${MediaFormatters.formatBytes(storage.usedBytes)} used of ${MediaFormatters.formatBytes(storage.totalBytes)} (${storage.usedPercent}%)",
                        color = TextSecondary,
                        fontSize = 13.sp,
                    )
                    LinearProgressIndicator(
                        progress = { (storage.usedPercent / 100f).coerceIn(0f, 1f) },
                        color = accent,
                        trackColor = MatteTrack,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MatteSurface)
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Thumbnail & Image Cache", color = PrimaryWhite, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                        Text(MediaFormatters.formatBytes(cacheBytes), color = TextMuted, fontSize = 12.5.sp)
                    }
                    Button(
                        onClick = {
                            val before = measureCoilCacheBytes(context.cacheDir)
                            val loader = Coil.imageLoader(context)
                            loader.memoryCache?.clear()
                            runCatching { loader.diskCache?.clear() }
                            runCatching { File(context.cacheDir, "image_cache").deleteRecursively() }
                            val after = measureCoilCacheBytes(context.cacheDir)
                            val freed = (before - after).coerceAtLeast(0L)
                            cacheBytes = after
                            onMessage("Freed ${MediaFormatters.formatBytes(freed)} of thumbnail cache")
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryWhite, contentColor = OnPrimaryBlack),
                    ) {
                        Icon(Icons.Outlined.CleaningServices, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Clear", fontWeight = FontWeight.Bold)
                    }
                }
            }

            item { MatteSectionLabel("LARGE MEDIA > 100 MB (${largeVideos.size + largeAudio.size})") }
            if (largeVideos.isEmpty() && largeAudio.isEmpty()) {
                item { Text("No files larger than 100 MB found.", color = TextMuted, fontSize = 13.sp) }
            } else {
                items(largeVideos, key = { "lg_${it.mediaKey}" }) { video ->
                    SimpleMediaRow(
                        title = video.title,
                        subtitle = "${video.formattedSize} · ${video.bucketName}",
                        isVideo = true,
                        onClick = { onMoveVideoToTrash(video) },
                        trailingIcon = Icons.Outlined.DeleteOutline,
                        onTrailingClick = { onMoveVideoToTrash(video) },
                    )
                }
                items(largeAudio, key = { "lga_${it.mediaKey}" }) { track ->
                    SimpleMediaRow(
                        title = track.title,
                        subtitle = "${track.formattedSize} · ${track.bucketName}",
                        isVideo = false,
                        onClick = { onMoveAudioToTrash(track) },
                        trailingIcon = Icons.Outlined.DeleteOutline,
                        onTrailingClick = { onMoveAudioToTrash(track) },
                    )
                }
            }

            item { MatteSectionLabel("POSSIBLE DUPLICATES (${duplicateVideos.size})") }
            if (duplicateVideos.isEmpty()) {
                item { Text("No duplicate videos detected.", color = TextMuted, fontSize = 13.sp) }
            } else {
                items(duplicateVideos, key = { "dup_${it.mediaKey}" }) { video ->
                    SimpleMediaRow(
                        title = video.title,
                        subtitle = "${video.formattedSize} · ${video.formattedDuration} · ${video.bucketName}",
                        isVideo = true,
                        onClick = { onMoveVideoToTrash(video) },
                        trailingIcon = Icons.Outlined.DeleteOutline,
                        onTrailingClick = { onMoveVideoToTrash(video) },
                    )
                }
            }
        }
    }
}

private fun measureCoilCacheBytes(cacheDir: File): Long {
    val target = File(cacheDir, "image_cache")
    if (!target.exists()) return 0L
    return runCatching {
        target.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }.getOrDefault(0L)
}

@Composable
fun PlaylistsManagerSubScreen(
    playlists: List<PlaylistWithItems>,
    scanState: MediaScanState,
    onCreatePlaylist: (String) -> Unit,
    onRenamePlaylist: (Long, String) -> Unit,
    onDeletePlaylist: (PlaylistEntity) -> Unit,
    onAddVideoToPlaylist: (Long, VideoItem) -> Unit,
    onAddAudioToPlaylist: (Long, AudioItem) -> Unit,
    onRemoveFromPlaylist: (Long, String) -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    onPlayAudio: (AudioItem, List<AudioItem>) -> Unit,
    onBack: () -> Unit,
) {
    val accent = XPlayThemeValues.tokens.accent
    var showCreateDialog by remember { mutableStateOf(false) }
    var openedPlaylistId by remember { mutableStateOf<Long?>(null) }
    var renameTarget by remember { mutableStateOf<PlaylistEntity?>(null) }
    var addMediaPlaylistId by remember { mutableStateOf<Long?>(null) }

    val opened = playlists.firstOrNull { it.playlist.id == openedPlaylistId }
    val videosByKey = remember(scanState.allVideosRaw) { scanState.allVideosRaw.associateBy { it.mediaKey } }
    val audioByKey = remember(scanState.allAudioRaw) { scanState.allAudioRaw.associateBy { it.mediaKey } }

    MatteSubScreenScaffold(
        title = opened?.playlist?.name ?: "Playlists",
        onBack = {
            if (opened != null) openedPlaylistId = null else onBack()
        },
        trailing = {
            IconButton(
                onClick = {
                    if (opened != null) addMediaPlaylistId = opened.playlist.id
                    else showCreateDialog = true
                },
            ) {
                Icon(Icons.Outlined.Add, contentDescription = "Add", tint = PrimaryWhite)
            }
        },
    ) {
        if (opened != null) {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                val firstVideo = opened.items.firstNotNullOfOrNull { videosByKey[it.mediaKey] }
                                val audioList = opened.items.mapNotNull { audioByKey[it.mediaKey] }
                                when {
                                    firstVideo != null -> onPlayVideo(firstVideo)
                                    audioList.isNotEmpty() -> onPlayAudio(audioList.first(), audioList)
                                }
                            },
                            enabled = opened.items.isNotEmpty(),
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryWhite, contentColor = OnPrimaryBlack),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Play All", fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = { addMediaPlaylistId = opened.playlist.id }) {
                            Text("+ Add Media", color = accent, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                if (opened.items.isEmpty()) {
                    item { EmptyMatteState("No items in this playlist yet. Tap + to add videos or audio.") }
                } else {
                    items(opened.items, key = { it.mediaKey }) { entity ->
                        val isVideo = entity.mediaType == MediaKind.VIDEO.name
                        SimpleMediaRow(
                            title = entity.title,
                            subtitle = "${if (isVideo) "Video" else "Audio"} · ${MediaFormatters.formatDurationOrZero(entity.durationMs)}",
                            isVideo = isVideo,
                            onClick = {
                                if (isVideo) videosByKey[entity.mediaKey]?.let(onPlayVideo)
                                else audioByKey[entity.mediaKey]?.let { onPlayAudio(it, listOf(it)) }
                            },
                            trailingIcon = Icons.Outlined.DeleteOutline,
                            onTrailingClick = { onRemoveFromPlaylist(opened.playlist.id, entity.mediaKey) },
                        )
                    }
                }
            }
        } else {
            if (playlists.isEmpty()) {
                EmptyMatteState("No playlists created yet. Tap + to create your first local playlist.")
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(playlists, key = { it.playlist.id }) { pl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MatteSurface)
                                .clickable { openedPlaylistId = pl.playlist.id }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(pl.playlist.name, color = PrimaryWhite, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                Text("${pl.items.size} ${if (pl.items.size == 1) "item" else "items"}", color = TextMuted, fontSize = 12.sp)
                            }
                            IconButton(onClick = { renameTarget = pl.playlist }) {
                                Icon(Icons.Outlined.Edit, "Rename", tint = TextSecondary, modifier = Modifier.size(19.dp))
                            }
                            IconButton(onClick = { onDeletePlaylist(pl.playlist) }) {
                                Icon(Icons.Outlined.DeleteOutline, "Delete", tint = accent, modifier = Modifier.size(19.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        TextInputDialog(
            title = "New Playlist",
            initialValue = "",
            confirmLabel = "Create",
            onConfirm = {
                onCreatePlaylist(it)
                showCreateDialog = false
            },
            onDismiss = { showCreateDialog = false },
        )
    }

    renameTarget?.let { target ->
        TextInputDialog(
            title = "Rename Playlist",
            initialValue = target.name,
            confirmLabel = "Save",
            onConfirm = {
                onRenamePlaylist(target.id, it)
                renameTarget = null
            },
            onDismiss = { renameTarget = null },
        )
    }

    addMediaPlaylistId?.let { plId ->
        var showVideos by remember { mutableStateOf(true) }
        ModalBottomSheet(
            onDismissRequest = { addMediaPlaylistId = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SurfaceGlassSheet,
            contentColor = PrimaryWhite,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Add to Playlist", color = PrimaryWhite, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ChoiceChipPill("Videos", showVideos) { showVideos = true }
                    ChoiceChipPill("Audio", !showVideos) { showVideos = false }
                }
                HorizontalDivider(color = MatteHairline)
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (showVideos) {
                        items(scanState.allVideosRaw, key = { it.mediaKey }) { video ->
                            SimpleMediaRow(video.title, video.formattedSize, true, onClick = {
                                onAddVideoToPlaylist(plId, video)
                                addMediaPlaylistId = null
                            })
                        }
                    } else {
                        items(scanState.allAudioRaw, key = { it.mediaKey }) { track ->
                            SimpleMediaRow(track.title, "${track.artist} · ${track.formattedSize}", false, onClick = {
                                onAddAudioToPlaylist(plId, track)
                                addMediaPlaylistId = null
                            })
                        }
                    }
                }
            }
        }
    }
}

private fun MediaFormatters.formatDurationOrZero(ms: Long): String = formatTimestamp(ms)

@Composable
fun RecycleBinSubScreen(
    trashItems: List<TrashItemEntity>,
    onRestore: (TrashItemEntity) -> Unit,
    onDeletePermanently: (TrashItemEntity) -> Unit,
    onBack: () -> Unit,
) {
    val accent = XPlayThemeValues.tokens.accent
    var deleteCandidate by remember { mutableStateOf<TrashItemEntity?>(null) }

    MatteSubScreenScaffold(title = "Recycle Bin", onBack = onBack) {
        if (trashItems.isEmpty()) {
            EmptyMatteState("Recycle Bin is empty. Items moved here stay hidden from Videos and Music until restored or deleted permanently.")
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(trashItems, key = { it.mediaKey }) { item ->
                    val isVideo = item.mediaType == MediaKind.VIDEO.name
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MatteSurface)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = if (isVideo) Icons.Outlined.Videocam else Icons.Outlined.MusicNote,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, color = PrimaryWhite, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${item.bucketName} · ${MediaFormatters.formatBytes(item.sizeBytes)}", color = TextMuted, fontSize = 12.sp)
                        }
                        IconButton(onClick = { onRestore(item) }) {
                            Icon(Icons.Outlined.RestoreFromTrash, "Restore", tint = PrimaryWhite, modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = { deleteCandidate = item }) {
                            Icon(Icons.Outlined.DeleteOutline, "Delete permanently", tint = accent, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }

    deleteCandidate?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            containerColor = MatteSurface,
            titleContentColor = PrimaryWhite,
            textContentColor = TextSecondary,
            title = { Text("Delete permanently?", fontWeight = FontWeight.Bold) },
            text = { Text("\"${target.title}\" will be permanently removed from your device storage.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteCandidate = null
                        onDeletePermanently(target)
                    },
                ) {
                    Text("Delete", color = accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            },
        )
    }
}

@Composable
fun HelpFeedbackSubScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val accent = XPlayThemeValues.tokens.accent
    val guides = remember {
        listOf(
            "Left Vertical Swipe" to "Adjust screen brightness smoothly with instant minimal OSD.",
            "Right Vertical Swipe" to "Adjust media volume with instant percentage feedback.",
            "Horizontal Swipe" to "Frame-accurate seek forward or backward with time delta preview.",
            "Double-Tap Left / Right" to "Skip backward or forward by your configured seek duration.",
            "Press & Hold Screen" to "Temporary speed boost (1.5x–3.0x) with optional haptic vibration.",
            "Pinch to Zoom & Drag" to "Zoom directly into any frame and pan around seamlessly.",
            "Swipe Up on Video Detail" to "Morph hero preview into the blurred mini-player detail sheet.",
        )
    }

    MatteSubScreenScaffold(title = "Help & Feedback", onBack = onBack) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { MatteSectionLabel("GESTURES & CONTROLS") }
            items(guides) { (title, desc) ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MatteSurface)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(title, color = PrimaryWhite, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(desc, color = TextMuted, fontSize = 12.5.sp)
                }
            }
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = {
                        val intent = Intent(Intent.ACTION_SENDTO).apply {
                            data = Uri.parse("mailto:feedback@xplay.app")
                            putExtra(Intent.EXTRA_SUBJECT, "XPlay Android Feedback")
                        }
                        runCatching { context.startActivity(intent) }
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = PrimaryWhite),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Icon(Icons.Outlined.MailOutline, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Send Feedback", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun AboutSubScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val updateState = rememberAppUpdateUiState()
    var showLicenses by remember { mutableStateOf(false) }

    val pageBg = Color(0xFF121316)
    val cardBg = Color(0xFF1C1D23)
    val pillBg = Color(0xFF23252E)
    val secondaryText = Color(0xFFB0B3BE)
    val accentCrimson = Color(0xFFE53935)
    val rowDivider = Color.White.copy(alpha = 0.08f)

    MatteSubScreenScaffold(
        title = "About XPlay",
        onBack = onBack,
        backgroundColor = pageBg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(pageBg)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Centered Hero Section
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.size(88.dp)) {
                    val s = size.minDimension / 108f
                    val trianglePath = Path().apply {
                        moveTo(44.5f * s, 38.5f * s)
                        lineTo(68.5f * s, 54f * s)
                        lineTo(44.5f * s, 69.5f * s)
                        close()
                    }
                    drawPath(path = trianglePath, color = Color.White)
                    drawPath(
                        path = trianglePath,
                        color = Color.White,
                        style = Stroke(
                            width = 6.2f * s,
                            join = StrokeJoin.Round,
                            cap = StrokeCap.Round,
                        ),
                    )
                    val dotCenter = Offset(73f * s, 34f * s)
                    val dotRadius = 5.4f * s
                    val glowRadius = dotRadius * 3.6f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0x66FF1717), Color.Transparent),
                            center = dotCenter,
                            radius = glowRadius,
                        ),
                        radius = glowRadius,
                        center = dotCenter,
                    )
                    drawCircle(
                        color = Color(0xFFFF1717),
                        radius = dotRadius,
                        center = dotCenter,
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "XPlay",
                color = PrimaryWhite,
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = InterFontFamily,
                letterSpacing = (-0.6).sp,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "video, music & more",
                color = secondaryText,
                fontSize = 13.5.sp,
                letterSpacing = 0.4.sp,
            )
            Spacer(modifier = Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(pillBg)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Text(
                    text = "Version ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                    color = PrimaryWhite,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            // Card 1: POWERED BY (borderless M3 tonal card)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(cardBg)
                    .padding(vertical = 16.dp),
            ) {
                Text(
                    text = "POWERED BY",
                    color = accentCrimson,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.0.sp,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
                )
                Spacer(modifier = Modifier.height(4.dp))
                AboutInfoRow(
                    icon = Icons.Outlined.PlayCircleOutline,
                    title = "Media3 ExoPlayer",
                    subtitle = "Hardware-accelerated video & audio",
                    subtitleColor = secondaryText,
                )
                HorizontalDivider(
                    thickness = 1.dp,
                    color = rowDivider,
                    modifier = Modifier.padding(horizontal = 18.dp),
                )
                AboutInfoRow(
                    icon = Icons.Outlined.Download,
                    title = "yt-dlp & FFmpeg",
                    subtitle = "Stream resolver & media downloader",
                    subtitleColor = secondaryText,
                )
                HorizontalDivider(
                    thickness = 1.dp,
                    color = rowDivider,
                    modifier = Modifier.padding(horizontal = 18.dp),
                )
                AboutInfoRow(
                    icon = Icons.Outlined.Lock,
                    title = "Privacy Vault",
                    subtitle = "Encrypted on-device storage",
                    subtitleColor = secondaryText,
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Card 2: Actions (borderless M3 tonal card with chevrons)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(cardBg),
            ) {
                AboutActionRow(
                    icon = Icons.Outlined.SystemUpdate,
                    title = "Check for Updates",
                    subtitle = if (updateState.isCheckingUpdate) {
                        "Checking…"
                    } else {
                        "Current · v${BuildConfig.VERSION_NAME}"
                    },
                    subtitleColor = secondaryText,
                    isLoading = updateState.isCheckingUpdate,
                    onClick = { updateState.triggerCheck() },
                )
                HorizontalDivider(
                    thickness = 1.dp,
                    color = rowDivider,
                    modifier = Modifier.padding(horizontal = 18.dp),
                )
                AboutActionRow(
                    icon = Icons.Outlined.Code,
                    title = "Source Code on GitHub",
                    subtitle = "kumarritik2250m-creator/XPlay",
                    subtitleColor = secondaryText,
                    onClick = {
                        AppUpdateManager.openInBrowser(
                            context,
                            "https://github.com/kumarritik2250m-creator/XPlay",
                        )
                    },
                )
                HorizontalDivider(
                    thickness = 1.dp,
                    color = rowDivider,
                    modifier = Modifier.padding(horizontal = 18.dp),
                )
                AboutActionRow(
                    icon = Icons.Outlined.Description,
                    title = "Open-Source Licenses",
                    subtitle = "Third-party libraries & notices",
                    subtitleColor = secondaryText,
                    onClick = { showLicenses = true },
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            Text(
                text = "Made with care by Ritik",
                color = secondaryText.copy(alpha = 0.72f),
                fontSize = 12.5.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    AppUpdateDialogs(state = updateState)

    if (showLicenses) {
        ModalBottomSheet(
            onDismissRequest = { showLicenses = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = cardBg,
            contentColor = PrimaryWhite,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Open-Source Licenses", color = PrimaryWhite, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                HorizontalDivider(color = rowDivider)
                listOf(
                    "AndroidX Media3" to "Apache License 2.0",
                    "Jellyfin Media3 FFmpeg Decoder" to "GPL-3.0 / LGPL FFmpeg",
                    "Jetpack Compose & Material 3" to "Apache License 2.0",
                    "Room Persistence Library" to "Apache License 2.0",
                    "Coil Image Loader" to "Apache License 2.0",
                    "Inter Font Family" to "SIL Open Font License 1.1",
                ).forEach { (lib, lic) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(lib, color = PrimaryWhite, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Text(lic, color = secondaryText, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun AboutInfoRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    subtitleColor: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = subtitleColor,
            modifier = Modifier.size(21.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = PrimaryWhite,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = subtitleColor,
                fontSize = 12.5.sp,
            )
        }
    }
}

@Composable
private fun AboutActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    subtitleColor: Color,
    isLoading: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = subtitleColor,
            modifier = Modifier.size(21.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = PrimaryWhite,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = subtitleColor,
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isLoading) {
            CircularProgressIndicator(
                color = PrimaryWhite,
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp),
            )
        } else {
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = subtitleColor,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
internal fun MatteSectionLabel(text: String) {
    Text(
        text = text,
        color = XPlayThemeValues.tokens.accent,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
    )
}

@Composable
internal fun ChoiceChipPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) PrimaryWhite else MatteSurface)
            .border(1.dp, if (selected) PrimaryWhite else MatteHairline, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            color = if (selected) OnPrimaryBlack else TextSecondary,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        )
    }
}

@Composable
private fun SimpleMediaRow(
    title: String,
    subtitle: String,
    isVideo: Boolean,
    onClick: () -> Unit,
    trailingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onTrailingClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MatteSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = if (isVideo) Icons.Outlined.Videocam else Icons.Outlined.MusicNote,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = PrimaryWhite, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = TextMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (trailingIcon != null && onTrailingClick != null) {
            IconButton(onClick = onTrailingClick, modifier = Modifier.size(36.dp)) {
                Icon(trailingIcon, null, tint = TextSecondary, modifier = Modifier.size(19.dp))
            }
        }
    }
}

@Composable
private fun EmptyMatteState(message: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = message,
            color = TextMuted,
            fontSize = 13.5.sp,
            lineHeight = 20.sp,
        )
    }
}

@Composable
private fun TextInputDialog(
    title: String,
    initialValue: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var value by remember { mutableStateOf(initialValue) }
    val accent = XPlayThemeValues.tokens.accent
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MatteSurface,
        titleContentColor = PrimaryWhite,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PrimaryWhite,
                    unfocusedBorderColor = MatteHairline,
                    focusedTextColor = PrimaryWhite,
                    unfocusedTextColor = PrimaryWhite,
                    cursorColor = accent,
                ),
            )
        },
        confirmButton = {
            TextButton(
                enabled = value.isNotBlank(),
                onClick = { onConfirm(value.trim()) },
            ) {
                Text(confirmLabel, color = accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        },
    )
}
