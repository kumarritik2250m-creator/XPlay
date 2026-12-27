@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package com.xplay.media.ui.me

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.Coil
import com.xplay.media.data.db.PlaybackProgressEntity
import com.xplay.media.data.db.PlaylistEntity
import com.xplay.media.data.db.PlaylistWithItems
import com.xplay.media.data.db.TrashItemEntity
import com.xplay.media.data.db.UserPrefsEntity
import com.xplay.media.data.model.AudioItem
import com.xplay.media.data.model.ManagedFolderEntry
import com.xplay.media.data.model.MediaFormatters
import com.xplay.media.data.model.MediaKind
import com.xplay.media.data.model.MediaScanState
import com.xplay.media.data.model.VideoItem
import com.xplay.media.playback.ExtractionStatus
import com.xplay.media.playback.ExtractionTask
import com.xplay.media.ui.components.shareVideo
import com.xplay.media.ui.music.shareAudio
import com.xplay.media.ui.theme.AccentAmber
import com.xplay.media.ui.theme.AccentEmerald
import com.xplay.media.ui.theme.AccentIceBlue
import com.xplay.media.ui.theme.AccentRed
import com.xplay.media.ui.theme.MatteHairline
import com.xplay.media.ui.theme.MatteSurface
import com.xplay.media.ui.theme.MatteTrack
import com.xplay.media.ui.theme.OnPrimaryBlack
import com.xplay.media.ui.theme.PrimaryWhite
import com.xplay.media.ui.theme.SurfaceGlassSheet
import com.xplay.media.ui.theme.TextMuted
import com.xplay.media.ui.theme.TextSecondary
import com.xplay.media.ui.theme.XPlayThemeValues
import java.io.File

@Composable
fun MatteSubScreenScaffold(
    title: String,
    onBack: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    BackHandler(onBack = onBack)
    val canvas = XPlayThemeValues.tokens.canvas
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(canvas)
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

@Composable
fun DownloadsSubScreen(
    scanState: MediaScanState,
    onPlayVideo: (VideoItem) -> Unit,
    onPlayAudio: (AudioItem, List<AudioItem>) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val downloadVideos = remember(scanState.allVideosRaw) {
        scanState.allVideosRaw.filter {
            it.relativePath.contains("Download", ignoreCase = true) ||
                it.bucketName.contains("Download", ignoreCase = true)
        }
    }
    val downloadAudio = remember(scanState.allAudioRaw) {
        scanState.allAudioRaw.filter {
            it.relativePath.contains("Download", ignoreCase = true) ||
                it.relativePath.contains("Music/XPlay", ignoreCase = true) ||
                it.bucketName.contains("Download", ignoreCase = true) ||
                it.isExtracted
        }
    }

    MatteSubScreenScaffold(title = "Downloads", onBack = onBack) {
        if (downloadVideos.isEmpty() && downloadAudio.isEmpty()) {
            EmptyMatteState("No downloaded or extracted files found in Download/ or Music/XPlay/.")
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (downloadVideos.isNotEmpty()) {
                    item { MatteSectionLabel("VIDEOS (${downloadVideos.size})") }
                    items(downloadVideos, key = { it.mediaKey }) { video ->
                        SimpleMediaRow(
                            title = video.title,
                            subtitle = "${video.bucketName} · ${video.formattedSize} · ${video.formattedDuration}",
                            isVideo = true,
                            onClick = { onPlayVideo(video) },
                            trailingIcon = Icons.Outlined.Share,
                            onTrailingClick = { shareVideo(context, video) },
                        )
                    }
                }
                if (downloadAudio.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                        MatteSectionLabel("AUDIO & EXTRACTED (${downloadAudio.size})")
                    }
                    items(downloadAudio, key = { it.mediaKey }) { track ->
                        SimpleMediaRow(
                            title = track.title,
                            subtitle = "${track.artist} · ${track.formattedSize} · ${track.formatBadge}",
                            isVideo = false,
                            onClick = { onPlayAudio(track, downloadAudio) },
                            trailingIcon = Icons.Outlined.Share,
                            onTrailingClick = { shareAudio(context, track) },
                        )
                    }
                }
            }
        }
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
        scanState.allVideosRaw.map { TransferCandidate(it.mediaKey, it.title, it.contentUri, it.mimeType, true, it.formattedSize) } +
            scanState.allAudioRaw.map { TransferCandidate(it.mediaKey, it.title, it.contentUri, it.mimeType, false, it.formattedSize) }
    }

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
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (allEntries.isEmpty()) {
                    item { EmptyMatteState("No local media files available to share.") }
                } else {
                    items(allEntries, key = { it.key }) { item ->
                        val checked = item.key in selectedKeys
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
                                contentDescription = null,
                                tint = if (checked) accent else TextMuted,
                                modifier = Modifier.size(22.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, color = PrimaryWhite, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${if (item.isVideo) "Video" else "Audio"} · ${item.formattedSize}", color = TextMuted, fontSize = 12.sp)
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
    var showLicenses by remember { mutableStateOf(false) }

    val versionInfo = remember(context) {
        runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0),
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
            "${info.versionName ?: "1.0"} (build $code)"
        }.getOrDefault("0.1.0")
    }

    MatteSubScreenScaffold(title = "About XPlay", onBack = onBack) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MatteSurface)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("XPlay Local Media Player", color = PrimaryWhite, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("Version $versionInfo", color = TextSecondary, fontSize = 13.sp)
                Text("Android API ${Build.VERSION.SDK_INT} · ${Build.MANUFACTURER} ${Build.MODEL}", color = TextMuted, fontSize = 12.5.sp)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MatteSurface)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MatteSectionLabel("MEDIA ENGINE")
                Text("AndroidX Media3 ExoPlayer + MediaSessionService", color = PrimaryWhite, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                Text("Jellyfin Media3 FFmpeg Audio Decoder (MKV / AC3 / EAC3 / DTS / FLAC)", color = TextMuted, fontSize = 12.5.sp)
                Text("Android Keystore AES-256-GCM Private Vault", color = TextMuted, fontSize = 12.5.sp)
            }

            Button(
                onClick = { showLicenses = true },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = MatteSurface, contentColor = PrimaryWhite),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .border(1.dp, MatteHairline, CircleShape),
            ) {
                Text("Open-Source Licenses", fontWeight = FontWeight.SemiBold)
            }
        }
    }

    if (showLicenses) {
        ModalBottomSheet(
            onDismissRequest = { showLicenses = false },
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
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Open-Source Licenses", color = PrimaryWhite, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                HorizontalDivider(color = MatteHairline)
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
                        Text(lic, color = TextMuted, fontSize = 12.sp)
                    }
                }
            }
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
