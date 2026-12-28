package com.xplay.media.ui.downloader

import android.os.Environment
import android.os.StatFs
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xplay.media.network.YtDlpDownloadConfig
import com.xplay.media.network.YtDlpDownloadMode
import com.xplay.media.network.YtDlpFormat
import com.xplay.media.network.YtDlpFormatSort
import com.xplay.media.network.YtDlpMediaInfo
import com.xplay.media.network.YtDlpPaths
import com.xplay.media.ui.theme.PrimaryWhite
import com.xplay.media.ui.theme.TextMuted
import com.xplay.media.ui.theme.TextSecondary
import com.xplay.media.ui.theme.XPlayThemeValues
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

// Pure Google Material Design 3 Dark flat tonal surface palette (zero glassmorphism / blur / borders)
internal val M3Base = Color(0xFF121316)
internal val M3Card = Color(0xFF1C1D23)
internal val M3SurfaceHigh = Color(0xFF23252E)
internal val M3BadgeMuted = Color(0xFF313540)

internal fun accentTonalContainer(accent: Color, base: Color = M3Card): Color =
    accent.copy(alpha = 0.22f).compositeOver(base)

internal fun accentTonalText(accent: Color): Color =
    accent.copy(alpha = 0.88f).compositeOver(PrimaryWhite)

internal fun onAccentColor(accent: Color): Color =
    if (accent.luminance() > 0.45f) Color(0xFF121316) else Color.White

private val VIDEO_CONTAINERS = listOf("Default", "mp4", "mkv", "webm")
private val AUDIO_CONTAINERS = listOf("Default", "mp3", "m4a", "opus", "flac")

/**
 * Pure Google Material Design 3 Dark download configuration overlay matching
 * the Audio, Video, Command tabs and Format Picker ModalBottomSheet references.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YtDlpDownloadSheet(
    mediaInfo: YtDlpMediaInfo,
    initialMode: YtDlpDownloadMode = YtDlpDownloadMode.VIDEO,
    onDismiss: () -> Unit,
    onStartDownload: (YtDlpDownloadConfig) -> Unit,
    onShowMessage: (String) -> Unit,
) {
    BackHandler(onBack = onDismiss)

    val accent = XPlayThemeValues.tokens.accent
    val accentContainer = remember(accent) { accentTonalContainer(accent, M3Base) }
    val accentSoftText = remember(accent) { accentTonalText(accent) }
    val onAccent = remember(accent) { onAccentColor(accent) }
    val appFont = XPlayThemeValues.tokens.appFontFamily

    var activeMode by remember(mediaInfo.id) { mutableStateOf(initialMode) }
    var title by remember(mediaInfo.id) { mutableStateOf(mediaInfo.title) }
    var author by remember(mediaInfo.id) { mutableStateOf(mediaInfo.author) }
    var videoContainer by remember(mediaInfo.id) { mutableStateOf("Default") }
    var audioContainer by remember(mediaInfo.id) { mutableStateOf("mp3") }

    var selectedVideoFormat by remember(mediaInfo.id) {
        mutableStateOf(mediaInfo.videoFormats.firstOrNull())
    }
    var selectedAudioFormat by remember(mediaInfo.id) {
        mutableStateOf(mediaInfo.audioFormats.firstOrNull())
    }
    var selectedAudioTrackId by remember(mediaInfo.id) {
        mutableStateOf(mediaInfo.bestAudioFormatId)
    }

    var videoSubfolder by remember(mediaInfo.id) { mutableStateOf(YtDlpPaths.VIDEO_SUBFOLDER) }
    var audioSubfolder by remember(mediaInfo.id) { mutableStateOf(YtDlpPaths.AUDIO_SUBFOLDER) }

    // Shared & mode-specific adjust toggles
    var vEmbedThumbnail by remember(mediaInfo.id) { mutableStateOf(true) }
    var vEmbedChapters by remember(mediaInfo.id) { mutableStateOf(mediaInfo.chaptersCount > 0) }
    var vEmbedSubtitles by remember(mediaInfo.id) { mutableStateOf(false) }
    var vIncludeAudio by remember(mediaInfo.id) { mutableStateOf(true) }
    var vRecodeVideo by remember(mediaInfo.id) { mutableStateOf(false) }
    var vLiveFromStart by remember(mediaInfo.id) { mutableStateOf(mediaInfo.isLive) }
    var vSponsorBlock by remember(mediaInfo.id) { mutableStateOf(false) }
    var vCropThumbnail by remember(mediaInfo.id) { mutableStateOf(false) }

    var aEmbedThumbnail by remember(mediaInfo.id) { mutableStateOf(true) }
    var aEmbedMetadata by remember(mediaInfo.id) { mutableStateOf(true) }
    var aEmbedChapters by remember(mediaInfo.id) { mutableStateOf(false) }
    var aSplitTracks by remember(mediaInfo.id) { mutableStateOf(false) }
    var aSponsorBlock by remember(mediaInfo.id) { mutableStateOf(false) }
    var aCropThumbnail by remember(mediaInfo.id) { mutableStateOf(false) }

    var filenameTemplate by remember(mediaInfo.id) { mutableStateOf("") }
    var extraCommands by remember(mediaInfo.id) { mutableStateOf("") }
    var cutRange by remember(mediaInfo.id) { mutableStateOf("") }
    var customCommand by remember(mediaInfo.id) {
        mutableStateOf("yt-dlp -f \"bestvideo+bestaudio/best\" \"${mediaInfo.sourceUrl}\"")
    }

    var showFormatPickerForVideo by remember { mutableStateOf<Boolean?>(null) }
    var showAudioTrackDialog by remember { mutableStateOf(false) }
    var showContainerMenu by remember { mutableStateOf(false) }
    var showSaveDirDialog by remember { mutableStateOf(false) }
    var showFilenameDialog by remember { mutableStateOf(false) }
    var showExtraCommandsDialog by remember { mutableStateOf(false) }
    var showCutDialog by remember { mutableStateOf(false) }

    var freeSpaceText by remember { mutableStateOf("") }
    val activeSaveDir = if (activeMode == YtDlpDownloadMode.AUDIO) audioSubfolder else videoSubfolder
    LaunchedEffect(activeSaveDir) {
        freeSpaceText = withContext(Dispatchers.IO) {
            readFreeSpaceLabel(activeSaveDir)
        }
    }

    fun buildConfig(): YtDlpDownloadConfig {
        val fullDir = if (activeSaveDir.startsWith("/")) {
            activeSaveDir
        } else {
            File(Environment.getExternalStorageDirectory(), activeSaveDir).absolutePath
        }
        return YtDlpDownloadConfig(
            mode = activeMode,
            url = mediaInfo.sourceUrl,
            title = title.ifBlank { mediaInfo.title },
            author = author.ifBlank { mediaInfo.author },
            container = if (activeMode == YtDlpDownloadMode.AUDIO) audioContainer else videoContainer,
            selectedVideoFormat = selectedVideoFormat,
            selectedAudioFormat = selectedAudioFormat,
            audioTrackFormatId = selectedAudioTrackId,
            saveDirPath = fullDir,
            thumbnailUrl = mediaInfo.thumbnailUrl,
            embedThumbnail = if (activeMode == YtDlpDownloadMode.AUDIO) aEmbedThumbnail else vEmbedThumbnail,
            embedChapters = if (activeMode == YtDlpDownloadMode.AUDIO) aEmbedChapters else vEmbedChapters,
            embedMetadata = if (activeMode == YtDlpDownloadMode.AUDIO) aEmbedMetadata else true,
            embedSubtitles = vEmbedSubtitles,
            includeAudioTrack = vIncludeAudio,
            recodeVideo = vRecodeVideo,
            liveFromStart = vLiveFromStart,
            sponsorBlockRemove = if (activeMode == YtDlpDownloadMode.AUDIO) aSponsorBlock else vSponsorBlock,
            splitChapters = aSplitTracks,
            cropThumbnail = if (activeMode == YtDlpDownloadMode.AUDIO) aCropThumbnail else vCropThumbnail,
            filenameTemplate = filenameTemplate,
            extraCommands = extraCommands,
            cutRange = cutRange,
            customCommand = customCommand,
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(M3Base)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 10.dp, top = 16.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Download",
                        color = PrimaryWhite,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                        fontFamily = appFont,
                    )
                    Text(
                        text = "Adjust download",
                        color = TextMuted,
                        fontSize = 14.sp,
                        fontFamily = appFont,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close download sheet",
                        tint = PrimaryWhite,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            // Segmented tonal pill tab bar (Audio | Video | Command)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
                    .clip(CircleShape)
                    .background(M3Card)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                YtDlpDownloadMode.entries.forEach { mode ->
                    val selected = activeMode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(CircleShape)
                            .background(if (selected) accentContainer else Color.Transparent)
                            .clickable { activeMode = mode },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = mode.label,
                            color = if (selected) accentSoftText else TextSecondary,
                            fontSize = 14.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            fontFamily = appFont,
                        )
                    }
                }
            }

            // Scrollable form body with generous bottom padding above docked bar
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(top = 14.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (activeMode == YtDlpDownloadMode.COMMAND) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(M3Card)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Custom yt-dlp command",
                            color = PrimaryWhite,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = appFont,
                        )
                        Text(
                            text = "Edit flags freely. Output directory is applied automatically when downloading.",
                            color = TextMuted,
                            fontSize = 12.5.sp,
                            fontFamily = appFont,
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(M3SurfaceHigh)
                                .padding(14.dp),
                        ) {
                            BasicTextField(
                                value = customCommand,
                                onValueChange = { customCommand = it },
                                textStyle = TextStyle(
                                    color = PrimaryWhite,
                                    fontSize = 13.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    lineHeight = 20.sp,
                                ),
                                cursorBrush = SolidColor(accent),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp),
                            )
                        }
                    }
                } else {
                    // Unified Details Card (Title + Author + Container)
                    val isAudioTab = activeMode == YtDlpDownloadMode.AUDIO
                    val containers = if (isAudioTab) AUDIO_CONTAINERS else VIDEO_CONTAINERS
                    val currentContainer = if (isAudioTab) audioContainer else videoContainer

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(M3Card)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        M3TonalField(
                            label = "Title",
                            value = title,
                            onValueChange = { title = it },
                            accent = accent,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            M3TonalField(
                                label = "Author",
                                value = author,
                                onValueChange = { author = it },
                                accent = accent,
                                modifier = Modifier.weight(1.1f),
                            )
                            Box(modifier = Modifier.weight(0.9f)) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(M3SurfaceHigh)
                                        .clickable { showContainerMenu = true }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                ) {
                                    Text(
                                        text = "Container",
                                        color = TextMuted,
                                        fontSize = 11.5.sp,
                                        fontFamily = appFont,
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = if (isAudioTab && currentContainer != "Default") {
                                                currentContainer.uppercase(Locale.US)
                                            } else {
                                                currentContainer
                                            },
                                            color = PrimaryWhite,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                            fontFamily = appFont,
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.ArrowDropDown,
                                            contentDescription = "Choose container format",
                                            tint = TextSecondary,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                }
                                DropdownMenu(
                                    expanded = showContainerMenu,
                                    onDismissRequest = { showContainerMenu = false },
                                    containerColor = M3SurfaceHigh,
                                ) {
                                    containers.forEach { option ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = if (isAudioTab && option != "Default") {
                                                        option.uppercase(Locale.US)
                                                    } else {
                                                        option
                                                    },
                                                    color = if (option == currentContainer) accent else PrimaryWhite,
                                                    fontWeight = if (option == currentContainer) FontWeight.Bold else FontWeight.Normal,
                                                )
                                            },
                                            onClick = {
                                                if (isAudioTab) audioContainer = option else videoContainer = option
                                                showContainerMenu = false
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Quality Card (clickable -> Format Picker ModalBottomSheet)
                    if (isAudioTab) {
                        QualitySummaryCard(
                            header = "Audio quality",
                            formatId = selectedAudioFormat?.formatId ?: "best",
                            formatBadge = if (audioContainer != "Default") {
                                audioContainer.uppercase(Locale.US)
                            } else {
                                selectedAudioFormat?.extensionBadge ?: "MP3"
                            },
                            primaryLabel = selectedAudioFormat?.resolutionLabel ?: "Best Audio",
                            secondaryLabel = selectedAudioFormat?.dimensionsLabel ?: "Stereo",
                            pills = listOfNotNull(
                                selectedAudioFormat?.codecBadge,
                                selectedAudioFormat?.sampleRateLabel?.takeIf { it.isNotBlank() },
                                selectedAudioFormat?.sizeLabel?.takeIf { it.isNotBlank() },
                            ),
                            onClick = { showFormatPickerForVideo = false },
                        )
                    } else {
                        QualitySummaryCard(
                            header = "Video quality",
                            formatId = selectedVideoFormat?.formatId ?: "best",
                            formatBadge = selectedVideoFormat?.extensionBadge ?: "MP4",
                            primaryLabel = selectedVideoFormat?.resolutionLabel ?: "Best Video",
                            secondaryLabel = selectedVideoFormat?.dimensionsLabel.orEmpty(),
                            pills = listOfNotNull(
                                selectedAudioTrackId.takeIf { !it.isNullOrBlank() && vIncludeAudio },
                                selectedVideoFormat?.codecBadge,
                                selectedVideoFormat?.sizeLabel?.takeIf { it.isNotBlank() },
                            ),
                            onClick = { showFormatPickerForVideo = true },
                        )
                    }

                    // Save dir card with real StatFs free space
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(M3Card)
                            .clickable { showSaveDirDialog = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = "Save directory",
                            tint = TextSecondary,
                            modifier = Modifier.size(22.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Save dir",
                                color = TextMuted,
                                fontSize = 12.sp,
                                fontFamily = appFont,
                            )
                            Text(
                                text = activeSaveDir,
                                color = PrimaryWhite,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontFamily = appFont,
                            )
                            if (freeSpaceText.isNotBlank()) {
                                Text(
                                    text = freeSpaceText,
                                    color = TextMuted,
                                    fontSize = 11.5.sp,
                                    fontFamily = appFont,
                                )
                            }
                        }
                    }

                    // Adjust section with FlowRow tonal filter chips (zero clipping)
                    Text(
                        text = if (isAudioTab) "Adjust audio" else "Adjust video",
                        color = TextSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(top = 4.dp),
                        fontFamily = appFont,
                    )

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (isAudioTab) {
                            M3AdjustChip("Thumbnail", aEmbedThumbnail, accent) { aEmbedThumbnail = !aEmbedThumbnail }
                            M3AdjustChip("Metadata", aEmbedMetadata, accent) { aEmbedMetadata = !aEmbedMetadata }
                            M3AdjustChip("Chapters", aEmbedChapters, accent) { aEmbedChapters = !aEmbedChapters }
                            M3AdjustChip("Split tracks", aSplitTracks, accent) { aSplitTracks = !aSplitTracks }
                            M3AdjustChip("SponsorBlock", aSponsorBlock, accent) { aSponsorBlock = !aSponsorBlock }
                            M3AdjustChip(
                                label = if (cutRange.isNotBlank()) "Cut: $cutRange" else "Cut",
                                selected = cutRange.isNotBlank(),
                                accent = accent,
                            ) { showCutDialog = true }
                            M3AdjustChip("Crop", aCropThumbnail, accent) { aCropThumbnail = !aCropThumbnail }
                            M3AdjustChip(
                                label = if (filenameTemplate.isNotBlank()) "Template ✓" else "Filename template",
                                selected = filenameTemplate.isNotBlank(),
                                accent = accent,
                            ) { showFilenameDialog = true }
                        } else {
                            M3AdjustChip("Thumbnail", vEmbedThumbnail, accent) { vEmbedThumbnail = !vEmbedThumbnail }
                            M3AdjustChip("Chapters", vEmbedChapters, accent) { vEmbedChapters = !vEmbedChapters }
                            M3AdjustChip("Subtitles", vEmbedSubtitles, accent) { vEmbedSubtitles = !vEmbedSubtitles }
                            M3AdjustChip(
                                label = if (!vIncludeAudio) "Audio: Off" else "Audio",
                                selected = vIncludeAudio,
                                accent = accent,
                            ) {
                                if (mediaInfo.audioFormats.isNotEmpty()) {
                                    showAudioTrackDialog = true
                                } else {
                                    vIncludeAudio = !vIncludeAudio
                                }
                            }
                            M3AdjustChip("Recode video", vRecodeVideo, accent) { vRecodeVideo = !vRecodeVideo }
                            M3AdjustChip("Live stream", vLiveFromStart, accent) { vLiveFromStart = !vLiveFromStart }
                            M3AdjustChip("SponsorBlock", vSponsorBlock, accent) { vSponsorBlock = !vSponsorBlock }
                            M3AdjustChip(
                                label = if (filenameTemplate.isNotBlank()) "Template ✓" else "Filename template",
                                selected = filenameTemplate.isNotBlank(),
                                accent = accent,
                            ) { showFilenameDialog = true }
                            M3AdjustChip(
                                label = if (extraCommands.isNotBlank()) "Extra cmds ✓" else "Add extra commands",
                                selected = extraCommands.isNotBlank(),
                                accent = accent,
                            ) { showExtraCommandsDialog = true }
                            M3AdjustChip(
                                label = if (cutRange.isNotBlank()) "Cut: $cutRange" else "Cut",
                                selected = cutRange.isNotBlank(),
                                accent = accent,
                            ) { showCutDialog = true }
                            M3AdjustChip("Crop", vCropThumbnail, accent) { vCropThumbnail = !vCropThumbnail }
                        }
                    }
                }
            }
        }

        // Docked Bottom Action Bar (#121316)
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(M3Base)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(M3SurfaceHigh)
                    .clickable {
                        onStartDownload(buildConfig())
                        onShowMessage("Added to download queue")
                        onDismiss()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = "Queue download",
                    tint = PrimaryWhite,
                    modifier = Modifier.size(24.dp),
                )
            }
            Button(
                onClick = {
                    onStartDownload(buildConfig())
                    onDismiss()
                },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = onAccent,
                ),
                contentPadding = PaddingValues(vertical = 14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = "Start download",
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Download",
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = appFont,
                )
            }
        }
    }

    // Format Picker Modal Bottom Sheet (Audio or Video)
    val pickerIsVideo = showFormatPickerForVideo
    if (pickerIsVideo != null) {
        val formats = if (pickerIsVideo) mediaInfo.videoFormats else mediaInfo.audioFormats
        val selectedId = if (pickerIsVideo) selectedVideoFormat?.formatId else selectedAudioFormat?.formatId
        YtDlpFormatPickerSheet(
            formats = formats,
            selectedFormatId = selectedId,
            onSelectFormat = { fmt ->
                if (pickerIsVideo) {
                    selectedVideoFormat = fmt
                } else {
                    selectedAudioFormat = fmt
                    if (fmt.ext.lowercase(Locale.US) in listOf("m4a", "opus", "mp3", "flac")) {
                        audioContainer = fmt.ext.lowercase(Locale.US)
                    }
                }
                showFormatPickerForVideo = null
            },
            onDismiss = { showFormatPickerForVideo = null },
        )
    }

    if (showAudioTrackDialog) {
        AlertDialog(
            onDismissRequest = { showAudioTrackDialog = false },
            containerColor = M3Card,
            title = { Text("Audio track", color = PrimaryWhite, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (!vIncludeAudio) accentContainer else M3SurfaceHigh)
                            .clickable {
                                vIncludeAudio = false
                                showAudioTrackDialog = false
                            }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("No audio (mute video)", color = PrimaryWhite, modifier = Modifier.weight(1f))
                        if (!vIncludeAudio) {
                            Icon(Icons.Rounded.Check, "Selected", tint = accent)
                        }
                    }
                    mediaInfo.audioFormats.take(6).forEach { fmt ->
                        val active = vIncludeAudio && selectedAudioTrackId == fmt.formatId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) accentContainer else M3SurfaceHigh)
                                .clickable {
                                    vIncludeAudio = true
                                    selectedAudioTrackId = fmt.formatId
                                    showAudioTrackDialog = false
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${fmt.extensionBadge} · ${fmt.resolutionLabel}",
                                    color = PrimaryWhite,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                )
                                Text(
                                    text = "id: ${fmt.formatId} · ${fmt.codecBadge} · ${fmt.sizeLabel}",
                                    color = TextMuted,
                                    fontSize = 12.sp,
                                )
                            }
                            if (active) {
                                Icon(Icons.Rounded.Check, "Selected", tint = accent)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAudioTrackDialog = false }) {
                    Text("Close", color = accent)
                }
            },
        )
    }

    if (showSaveDirDialog) {
        M3InputDialog(
            title = "Save folder",
            label = "Path relative to internal storage",
            initialValue = activeSaveDir,
            placeholder = "Download/XPlay/Video",
            onConfirm = { newPath ->
                val cleaned = newPath.trim().ifBlank {
                    if (activeMode == YtDlpDownloadMode.AUDIO) {
                        YtDlpPaths.AUDIO_SUBFOLDER
                    } else {
                        YtDlpPaths.VIDEO_SUBFOLDER
                    }
                }
                if (activeMode == YtDlpDownloadMode.AUDIO) {
                    audioSubfolder = cleaned
                } else {
                    videoSubfolder = cleaned
                }
                showSaveDirDialog = false
            },
            onDismiss = { showSaveDirDialog = false },
        )
    }

    if (showFilenameDialog) {
        M3InputDialog(
            title = "Filename template",
            label = "yt-dlp output template (-o)",
            initialValue = filenameTemplate,
            placeholder = "%(title)s.%(ext)s",
            onConfirm = {
                filenameTemplate = it.trim()
                showFilenameDialog = false
            },
            onDismiss = { showFilenameDialog = false },
        )
    }

    if (showExtraCommandsDialog) {
        M3InputDialog(
            title = "Extra yt-dlp flags",
            label = "Additional arguments",
            initialValue = extraCommands,
            placeholder = "--limit-rate 5M --no-check-certificates",
            onConfirm = {
                extraCommands = it.trim()
                showExtraCommandsDialog = false
            },
            onDismiss = { showExtraCommandsDialog = false },
        )
    }

    if (showCutDialog) {
        M3InputDialog(
            title = "Cut section",
            label = "Start-End (leave blank to download full)",
            initialValue = cutRange,
            placeholder = "00:00:15-00:01:45",
            onConfirm = {
                cutRange = it.trim()
                showCutDialog = false
            },
            onDismiss = { showCutDialog = false },
        )
    }
}

/**
 * Pure Google Material Design 3 Dark Format Picker ModalBottomSheet.
 * Solid #1C1D23 surface, 28dp top corners, centered drag handle, zero blur/borders.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YtDlpFormatPickerSheet(
    formats: List<YtDlpFormat>,
    selectedFormatId: String?,
    onSelectFormat: (YtDlpFormat) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val accent = XPlayThemeValues.tokens.accent
    val accentContainer = remember(accent) { accentTonalContainer(accent, M3Card) }
    val onAccent = remember(accent) { onAccentColor(accent) }
    val appFont = XPlayThemeValues.tokens.appFontFamily

    var sortMode by remember { mutableStateOf(YtDlpFormatSort.QUALITY) }
    val sortedFormats = remember(formats, sortMode) {
        when (sortMode) {
            YtDlpFormatSort.QUALITY -> formats.sortedByDescending { it.sortQualityScore }
            YtDlpFormatSort.SIZE -> formats.sortedByDescending { it.fileSizeBytes }
            YtDlpFormatSort.FORMAT_ID -> formats.sortedBy { it.formatId.toIntOrNull() ?: Int.MAX_VALUE }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = M3Card,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .width(38.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF474954)),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Format",
                        color = PrimaryWhite,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = appFont,
                    )
                    Text(
                        text = "Select format · Sorted by ${sortMode.label}",
                        color = TextMuted,
                        fontSize = 13.5.sp,
                        fontFamily = appFont,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(accentContainer)
                        .clickable {
                            val all = YtDlpFormatSort.entries
                            sortMode = all[(sortMode.ordinal + 1) % all.size]
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Sort,
                        contentDescription = "Sort formats",
                        tint = accentTonalText(accent),
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            if (sortedFormats.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No selectable formats returned for this link.",
                        color = TextMuted,
                        fontSize = 14.sp,
                        fontFamily = appFont,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 22.dp),
                ) {
                    items(
                        items = sortedFormats,
                        key = { "${it.formatId}_${it.ext}_${it.height}" },
                    ) { fmt ->
                        val isSelected = fmt.formatId == selectedFormatId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (isSelected) accentContainer else M3SurfaceHigh)
                                .clickable { onSelectFormat(fmt) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isSelected) accent.copy(alpha = 0.25f).compositeOver(M3Card) else M3BadgeMuted),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = fmt.extensionBadge.take(4),
                                    color = if (isSelected) PrimaryWhite else PrimaryWhite.copy(alpha = 0.92f),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = appFont,
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = fmt.qualityTitle,
                                        color = PrimaryWhite,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                        fontFamily = appFont,
                                    )
                                    Text(
                                        text = "id: ${fmt.formatId}",
                                        color = TextSecondary,
                                        fontSize = 12.5.sp,
                                        fontFamily = appFont,
                                    )
                                    if (isSelected) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Selected format",
                                            tint = accent,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    FormatInfoPill(
                                        text = fmt.codecBadge,
                                        bg = if (isSelected) Color(0xFF2F323E) else M3BadgeMuted,
                                        fg = PrimaryWhite,
                                    )
                                    FormatInfoPill(
                                        text = fmt.sizeLabel,
                                        bg = if (isSelected) Color(0xFF2F323E) else M3BadgeMuted,
                                        fg = PrimaryWhite,
                                    )
                                    FormatInfoPill(
                                        text = fmt.rateBadge,
                                        bg = if (isSelected) accent else M3BadgeMuted,
                                        fg = if (isSelected) onAccent else PrimaryWhite,
                                        bold = isSelected,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun M3TonalField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val appFont = XPlayThemeValues.tokens.appFontFamily
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(M3SurfaceHigh)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(
            text = label,
            color = TextMuted,
            fontSize = 11.5.sp,
            fontFamily = appFont,
        )
        Spacer(modifier = Modifier.height(2.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(
                color = PrimaryWhite,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = appFont,
            ),
            cursorBrush = SolidColor(accent),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun QualitySummaryCard(
    header: String,
    formatId: String,
    formatBadge: String,
    primaryLabel: String,
    secondaryLabel: String,
    pills: List<String>,
    onClick: () -> Unit,
) {
    val appFont = XPlayThemeValues.tokens.appFontFamily
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(M3Card)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = header,
                color = TextSecondary,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f),
                fontFamily = appFont,
            )
            Text(
                text = "id: $formatId",
                color = TextMuted,
                fontSize = 13.sp,
                fontFamily = appFont,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FormatInfoPill(
                text = formatBadge,
                bg = M3BadgeMuted,
                fg = PrimaryWhite,
                bold = true,
            )
            Text(
                text = primaryLabel,
                color = PrimaryWhite,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = appFont,
            )
            if (secondaryLabel.isNotBlank()) {
                Text(
                    text = secondaryLabel,
                    color = TextSecondary,
                    fontSize = 15.sp,
                    fontFamily = appFont,
                )
            }
        }
        if (pills.isNotEmpty()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                pills.forEach { pill ->
                    FormatInfoPill(
                        text = pill,
                        bg = M3SurfaceHigh,
                        fg = TextSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun M3AdjustChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    val bg = if (selected) accentTonalContainer(accent, M3Base) else M3SurfaceHigh
    val fg = if (selected) accentTonalText(accent) else PrimaryWhite
    val appFont = XPlayThemeValues.tokens.appFontFamily

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = label,
            color = fg,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = appFont,
        )
    }
}

@Composable
private fun FormatInfoPill(
    text: String,
    bg: Color,
    fg: Color,
    bold: Boolean = false,
) {
    val appFont = XPlayThemeValues.tokens.appFontFamily
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 12.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            fontFamily = appFont,
        )
    }
}

@Composable
private fun M3InputDialog(
    title: String,
    label: String,
    initialValue: String,
    placeholder: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = XPlayThemeValues.tokens.accent
    var text by remember { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = M3Card,
        title = { Text(title, color = PrimaryWhite, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(label, color = TextMuted, fontSize = 12.5.sp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(M3SurfaceHigh)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    if (text.isEmpty()) {
                        Text(placeholder, color = TextMuted, fontSize = 14.sp)
                    }
                    BasicTextField(
                        value = text,
                        onValueChange = { text = it },
                        singleLine = true,
                        textStyle = TextStyle(color = PrimaryWhite, fontSize = 14.sp),
                        cursorBrush = SolidColor(accent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }) {
                Text("Save", color = accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        },
    )
}

private fun readFreeSpaceLabel(relativeOrAbs: String): String {
    return runCatching {
        val target = if (relativeOrAbs.startsWith("/")) {
            File(relativeOrAbs)
        } else {
            File(Environment.getExternalStorageDirectory(), relativeOrAbs.trimStart('/'))
        }
        val probe = generateSequence(target) { it.parentFile }.firstOrNull { it.exists() }
            ?: Environment.getExternalStorageDirectory()
        val stat = StatFs(probe.absolutePath)
        val freeGb = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
        String.format(Locale.US, "Free space: %.1f GB", freeGb)
    }.getOrDefault("")
}
