@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package com.xplay.media.ui.settings

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xplay.media.data.db.UserPrefsEntity
import com.xplay.media.ui.me.ChoiceChipPill
import com.xplay.media.ui.me.MatteSectionLabel
import com.xplay.media.ui.me.MatteSubScreenScaffold
import com.xplay.media.ui.theme.InterFontFamily
import com.xplay.media.ui.theme.MatteHairline
import com.xplay.media.ui.theme.MatteSurface
import com.xplay.media.ui.theme.MatteTrack
import com.xplay.media.ui.theme.PrimaryWhite
import com.xplay.media.ui.theme.TextMuted
import com.xplay.media.ui.theme.TextSecondary
import com.xplay.media.ui.theme.XPlayThemeValues
import java.util.Locale

enum class SettingsSubRoute {
    HUB,
    GENERAL,
    VIDEO,
    AUDIO,
    FONT,
    DOWNLOADS,
    PRIVACY,
    STORAGE,
}

/**
 * Full Matte OLED Dark Settings Hub (design_refs/06_settings_hub.png)
 * and Video Settings (design_refs/07_video_settings.png) plus all sub-screens.
 */
@Composable
fun SettingsFlowScreen(
    route: SettingsSubRoute,
    prefs: UserPrefsEntity,
    onNavigate: (SettingsSubRoute) -> Unit,
    onUpdatePrefs: ((UserPrefsEntity) -> UserPrefsEntity) -> Unit,
    onClearHistory: () -> Unit,
    onOpenMediaManage: () -> Unit,
    onOpenVault: () -> Unit,
    onResetVaultPin: () -> Unit,
    onOpenClean: () -> Unit,
    onOpenRecycleBin: () -> Unit,
    onOpenAbout: () -> Unit,
    onPickExportFolder: () -> Unit,
    onBack: () -> Unit,
) {
    when (route) {
        SettingsSubRoute.HUB -> SettingsHubScreen(
            appFontMode = prefs.appFontMode,
            onSelect = onNavigate,
            onOpenAbout = onOpenAbout,
            onBack = onBack,
        )
        SettingsSubRoute.GENERAL -> GeneralSettingsScreen(
            prefs = prefs,
            onUpdatePrefs = onUpdatePrefs,
            onClearHistory = onClearHistory,
            onBack = { onNavigate(SettingsSubRoute.HUB) },
        )
        SettingsSubRoute.VIDEO -> VideoSettingsScreen(
            prefs = prefs,
            onUpdatePrefs = onUpdatePrefs,
            onOpenMediaManage = onOpenMediaManage,
            onBack = { onNavigate(SettingsSubRoute.HUB) },
        )
        SettingsSubRoute.AUDIO -> AudioSettingsScreen(
            prefs = prefs,
            onUpdatePrefs = onUpdatePrefs,
            onBack = { onNavigate(SettingsSubRoute.HUB) },
        )
        SettingsSubRoute.FONT -> FontSettingsScreen(
            selectedMode = prefs.appFontMode,
            onSelectMode = { mode -> onUpdatePrefs { it.copy(appFontMode = mode) } },
            onBack = { onNavigate(SettingsSubRoute.HUB) },
        )
        SettingsSubRoute.DOWNLOADS -> DownloadsSettingsScreen(
            prefs = prefs,
            onUpdatePrefs = onUpdatePrefs,
            onPickExportFolder = onPickExportFolder,
            onBack = { onNavigate(SettingsSubRoute.HUB) },
        )
        SettingsSubRoute.PRIVACY -> PrivacySettingsScreen(
            prefs = prefs,
            onUpdatePrefs = onUpdatePrefs,
            onOpenVault = onOpenVault,
            onResetVaultPin = onResetVaultPin,
            onOpenMediaManage = onOpenMediaManage,
            onBack = { onNavigate(SettingsSubRoute.HUB) },
        )
        SettingsSubRoute.STORAGE -> StorageSettingsScreen(
            onOpenClean = onOpenClean,
            onOpenRecycleBin = onOpenRecycleBin,
            onOpenMediaManage = onOpenMediaManage,
            onBack = { onNavigate(SettingsSubRoute.HUB) },
        )
    }
}

@Composable
private fun SettingsHubScreen(
    appFontMode: String,
    onSelect: (SettingsSubRoute) -> Unit,
    onOpenAbout: () -> Unit,
    onBack: () -> Unit,
) {
    val fontSubtitle = if (appFontMode.equals("XPLAY", ignoreCase = true)) {
        "XPlay style"
    } else {
        "System default"
    }

    MatteSubScreenScaffold(title = "Settings", onBack = onBack) {
        LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
            item {
                SettingsHubRow(Icons.Outlined.Smartphone, "General", "Language, History, Notifications") {
                    onSelect(SettingsSubRoute.GENERAL)
                }
                SettingsDivider()
                SettingsHubRow(Icons.Outlined.PlayCircleOutline, "Video", "Pop-up play, Orientation, Gestures, Subtitles") {
                    onSelect(SettingsSubRoute.VIDEO)
                }
                SettingsDivider()
                SettingsHubRow(Icons.Outlined.Headphones, "Audio", "Audio format, Duration filter, Nomedia folders") {
                    onSelect(SettingsSubRoute.AUDIO)
                }
                SettingsDivider()
                SettingsHubRow(Icons.Outlined.TextFields, "Font", fontSubtitle) {
                    onSelect(SettingsSubRoute.FONT)
                }
                SettingsDivider()
                SettingsHubRow(Icons.Outlined.Download, "Downloads", "Save path, Max tasks, Wi-Fi only") {
                    onSelect(SettingsSubRoute.DOWNLOADS)
                }
                SettingsDivider()
                SettingsHubRow(Icons.Outlined.Shield, "Privacy & Vault", "PIN lock, Auto-lock, Hidden folders") {
                    onSelect(SettingsSubRoute.PRIVACY)
                }
                SettingsDivider()
                SettingsHubRow(Icons.Outlined.Folder, "Storage & Clean", "Cache, Recycle Bin, Scan list") {
                    onSelect(SettingsSubRoute.STORAGE)
                }
                SettingsDivider()
                SettingsHubRow(Icons.Outlined.Info, "About XPlay", "Version, Licenses, Feedback") {
                    onOpenAbout()
                }
            }
        }
    }
}

@Composable
private fun FontSettingsScreen(
    selectedMode: String,
    onSelectMode: (String) -> Unit,
    onBack: () -> Unit,
) {
    val accent = XPlayThemeValues.tokens.accent
    val isXPlaySelected = selectedMode.equals("XPLAY", ignoreCase = true)

    MatteSubScreenScaffold(title = "Font", onBack = onBack) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "font_system") {
                FontOptionCard(
                    title = "System default",
                    subtitle = "Uses your phone's Android system font",
                    previewText = "Aa Bb Cc · Now Playing 01:24",
                    previewFontFamily = FontFamily.Default,
                    isSelected = !isXPlaySelected,
                    accent = accent,
                    onClick = { onSelectMode("SYSTEM") },
                )
            }
            item(key = "font_xplay") {
                FontOptionCard(
                    title = "XPlay style",
                    subtitle = "Uses XPlay's custom geometric font",
                    previewText = "Aa Bb Cc · Now Playing 01:24",
                    previewFontFamily = InterFontFamily,
                    isSelected = isXPlaySelected,
                    accent = accent,
                    onClick = { onSelectMode("XPLAY") },
                )
            }
            item(key = "font_note") {
                Text(
                    text = "Changes apply immediately across the app. The XPlay top-bar logo always keeps its signature geometric style.",
                    color = TextMuted,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun FontOptionCard(
    title: String,
    subtitle: String,
    previewText: String,
    previewFontFamily: FontFamily,
    isSelected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MatteSurface)
            .border(
                width = 1.dp,
                color = if (isSelected) accent else MatteHairline,
                shape = RoundedCornerShape(16.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                color = PrimaryWhite,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = subtitle,
                color = TextMuted,
                fontSize = 12.5.sp,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = previewText,
                color = TextSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = previewFontFamily,
            )
        }
        Icon(
            imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
            contentDescription = if (isSelected) "$title selected" else "Select $title",
            tint = if (isSelected) accent else TextMuted,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun GeneralSettingsScreen(
    prefs: UserPrefsEntity,
    onUpdatePrefs: ((UserPrefsEntity) -> UserPrefsEntity) -> Unit,
    onClearHistory: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    val langLabel = when (prefs.appLanguage) {
        "EN" -> "English"
        "HI" -> "Hindi"
        else -> "System default"
    }

    MatteSubScreenScaffold(title = "General", onBack = onBack) {
        LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
            item {
                SettingsNavRow("Language", langLabel) { showLanguageDialog = true }
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Do not show my history",
                    subtitle = "Hide Continue Watching and resume positions on Home",
                    checked = prefs.hideHistory,
                    onCheckedChange = { checked -> onUpdatePrefs { it.copy(hideHistory = checked) } },
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Receive notifications",
                    subtitle = "Allow playback and extraction status alerts",
                    checked = prefs.receiveNotifications,
                    onCheckedChange = { checked -> onUpdatePrefs { it.copy(receiveNotifications = checked) } },
                )
                SettingsDivider()
                SettingsNavRow("Clear watch history", "Remove all saved resume positions") {
                    showClearDialog = true
                }
            }
        }
    }

    if (showLanguageDialog) {
        SingleChoiceDialog(
            title = "Language",
            options = listOf("SYSTEM" to "System default", "EN" to "English", "HI" to "Hindi"),
            selectedKey = prefs.appLanguage,
            onSelect = { code ->
                showLanguageDialog = false
                onUpdatePrefs { it.copy(appLanguage = code) }
                applyAppLanguage(context, code)
            },
            onDismiss = { showLanguageDialog = false },
        )
    }

    if (showClearDialog) {
        ConfirmDialog(
            title = "Clear watch history?",
            message = "All saved resume timestamps and play counts will be removed from Room DB.",
            confirmLabel = "Clear",
            onConfirm = {
                showClearDialog = false
                onClearHistory()
            },
            onDismiss = { showClearDialog = false },
        )
    }
}

@Composable
private fun VideoSettingsScreen(
    prefs: UserPrefsEntity,
    onUpdatePrefs: ((UserPrefsEntity) -> UserPrefsEntity) -> Unit,
    onOpenMediaManage: () -> Unit,
    onBack: () -> Unit,
) {
    var showOrientationDialog by remember { mutableStateOf(false) }
    var showRatioDialog by remember { mutableStateOf(false) }
    var showSubtitleDialog by remember { mutableStateOf(false) }
    var showSeekSecDialog by remember { mutableStateOf(false) }
    var showLongSpeedDialog by remember { mutableStateOf(false) }
    var showDecoderDialog by remember { mutableStateOf(false) }

    val orientationLabel = when (prefs.videoOrientationMode) {
        "LANDSCAPE" -> "Landscape"
        "PORTRAIT" -> "Portrait"
        "SENSOR" -> "Sensor"
        else -> "Auto-rotate"
    }
    val ratioLabel = when (prefs.fixedScreenRatioMode) {
        "FILL" -> "Fill"
        "STRETCH" -> "Stretch"
        "RATIO_16_9" -> "16:9"
        "RATIO_4_3" -> "4:3"
        else -> "Fit"
    }
    val decoderLabel = when (prefs.decoderMode) {
        "HARDWARE" -> "Hardware only"
        "AUTO" -> "Auto (Hardware + FFmpeg fallback)"
        else -> "FFmpeg audio preferred"
    }

    MatteSubScreenScaffold(title = "Video", onBack = onBack) {
        LazyColumn(contentPadding = PaddingValues(bottom = 28.dp)) {
            item {
                Spacer(modifier = Modifier.height(14.dp))
                Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                    MatteSectionLabel("DISPLAY")
                }
                SettingsSwitchRow(
                    title = "Show video name",
                    subtitle = "Display video titles on home",
                    checked = prefs.showVideoName,
                    onCheckedChange = { c -> onUpdatePrefs { it.copy(showVideoName = c) } },
                )
                SettingsDivider()
                SettingsNavRow("Video screen orientation", orientationLabel) {
                    showOrientationDialog = true
                }
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Keep orientation locked",
                    subtitle = "Apply lock status to all videos",
                    checked = prefs.keepOrientationLocked,
                    onCheckedChange = { c -> onUpdatePrefs { it.copy(keepOrientationLocked = c) } },
                )
                SettingsDivider()
                SettingsNavRow("Manage scan list", "Hide or show video folders", onClick = onOpenMediaManage)
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Fixed screen ratio",
                    subtitle = if (prefs.fixedScreenRatioEnabled) "Locked to $ratioLabel" else "Apply screen ratio to all playback",
                    checked = prefs.fixedScreenRatioEnabled,
                    onCheckedChange = { c -> onUpdatePrefs { it.copy(fixedScreenRatioEnabled = c) } },
                )
                if (prefs.fixedScreenRatioEnabled) {
                    SettingsDivider()
                    SettingsNavRow("Default screen ratio", ratioLabel) { showRatioDialog = true }
                }
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Display battery & time",
                    subtitle = "Show when controls are hidden",
                    checked = prefs.displayBatteryAndTime,
                    onCheckedChange = { c -> onUpdatePrefs { it.copy(displayBatteryAndTime = c) } },
                )
            }

            item {
                Spacer(modifier = Modifier.height(20.dp))
                Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                    MatteSectionLabel("PLAYBACK")
                }
                SettingsSwitchRow(
                    title = "Subtitle Customization",
                    subtitle = "${prefs.subtitleFontSizeSp.toInt()}sp · ${prefs.subtitleColorHex}",
                    checked = prefs.subtitleCustomizationEnabled,
                    onCheckedChange = { c -> onUpdatePrefs { it.copy(subtitleCustomizationEnabled = c) } },
                    onRowClick = { showSubtitleDialog = true },
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Auto-Resume",
                    subtitle = "Resume from where you stopped",
                    checked = prefs.autoResumeEnabled,
                    onCheckedChange = { c -> onUpdatePrefs { it.copy(autoResumeEnabled = c) } },
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Gesture operation",
                    subtitle = "Brightness, volume and seek gestures",
                    checked = prefs.gestureOperationEnabled,
                    onCheckedChange = { c -> onUpdatePrefs { it.copy(gestureOperationEnabled = c) } },
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Continuous play",
                    subtitle = "Play next video automatically",
                    checked = prefs.continuousPlayEnabled,
                    onCheckedChange = { c -> onUpdatePrefs { it.copy(continuousPlayEnabled = c) } },
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Auto pop-up play",
                    subtitle = "Continue in floating window",
                    checked = prefs.autoEnterPip,
                    onCheckedChange = { c -> onUpdatePrefs { it.copy(autoEnterPip = c) } },
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Double-tap to seek",
                    subtitle = "Skip ${prefs.doubleTapSeekSeconds}s forward or rewind",
                    checked = prefs.doubleTapSeekEnabled,
                    onCheckedChange = { c -> onUpdatePrefs { it.copy(doubleTapSeekEnabled = c) } },
                    onRowClick = { showSeekSecDialog = true },
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Long press speed",
                    subtitle = "Hold screen for ${prefs.longPressPlaybackSpeed}x boost",
                    checked = prefs.longPressSpeedEnabled,
                    onCheckedChange = { c -> onUpdatePrefs { it.copy(longPressSpeedEnabled = c) } },
                    onRowClick = { showLongSpeedDialog = true },
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Long press vibration",
                    subtitle = "Haptic pulse when speed boost engages",
                    checked = prefs.longPressVibration,
                    onCheckedChange = { c -> onUpdatePrefs { it.copy(longPressVibration = c) } },
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Zoom & pan",
                    subtitle = "Pinch to zoom and drag video",
                    checked = prefs.zoomAndPanEnabled,
                    onCheckedChange = { c -> onUpdatePrefs { it.copy(zoomAndPanEnabled = c) } },
                )
                SettingsDivider()
                SettingsNavRow("Decoder & Audio", decoderLabel) { showDecoderDialog = true }
            }
        }
    }

    if (showOrientationDialog) {
        SingleChoiceDialog(
            title = "Video screen orientation",
            options = listOf(
                "AUTO" to "Auto-rotate",
                "LANDSCAPE" to "Landscape",
                "PORTRAIT" to "Portrait",
                "SENSOR" to "Sensor",
            ),
            selectedKey = prefs.videoOrientationMode,
            onSelect = { mode ->
                showOrientationDialog = false
                onUpdatePrefs { it.copy(videoOrientationMode = mode) }
            },
            onDismiss = { showOrientationDialog = false },
        )
    }

    if (showRatioDialog) {
        SingleChoiceDialog(
            title = "Fixed screen ratio",
            options = listOf(
                "FIT" to "Fit",
                "FILL" to "Fill (Crop)",
                "STRETCH" to "Stretch",
                "RATIO_16_9" to "16:9",
                "RATIO_4_3" to "4:3",
            ),
            selectedKey = prefs.fixedScreenRatioMode,
            onSelect = { mode ->
                showRatioDialog = false
                onUpdatePrefs { it.copy(fixedScreenRatioMode = mode, defaultAspectMode = mode) }
            },
            onDismiss = { showRatioDialog = false },
        )
    }

    if (showSeekSecDialog) {
        SingleChoiceDialog(
            title = "Double-tap seek time",
            options = listOf("5" to "5 seconds", "10" to "10 seconds", "15" to "15 seconds", "30" to "30 seconds"),
            selectedKey = prefs.doubleTapSeekSeconds.toString(),
            onSelect = { sec ->
                showSeekSecDialog = false
                onUpdatePrefs { it.copy(doubleTapSeekSeconds = sec.toIntOrNull() ?: 10) }
            },
            onDismiss = { showSeekSecDialog = false },
        )
    }

    if (showLongSpeedDialog) {
        SingleChoiceDialog(
            title = "Long press playback speed",
            options = listOf("1.5" to "1.5x", "2.0" to "2.0x", "2.5" to "2.5x", "3.0" to "3.0x"),
            selectedKey = String.format(Locale.US, "%.1f", prefs.longPressPlaybackSpeed),
            onSelect = { sp ->
                showLongSpeedDialog = false
                onUpdatePrefs { it.copy(longPressPlaybackSpeed = sp.toFloatOrNull() ?: 2.0f) }
            },
            onDismiss = { showLongSpeedDialog = false },
        )
    }

    if (showDecoderDialog) {
        SingleChoiceDialog(
            title = "Decoder & Audio",
            options = listOf(
                "AUTO" to "Auto (Hardware + FFmpeg fallback)",
                "HARDWARE" to "Hardware decoder only",
                "FFMPEG" to "FFmpeg audio preferred (MKV/AC3/DTS)",
            ),
            selectedKey = prefs.decoderMode,
            onSelect = { mode ->
                showDecoderDialog = false
                onUpdatePrefs {
                    it.copy(
                        decoderMode = mode,
                        preferHardwareDecoding = mode == "HARDWARE",
                    )
                }
            },
            onDismiss = { showDecoderDialog = false },
        )
    }

    if (showSubtitleDialog) {
        SubtitleCustomizationDialog(
            initialSizeSp = prefs.subtitleFontSizeSp,
            initialColorHex = prefs.subtitleColorHex,
            onSave = { size, colorHex ->
                showSubtitleDialog = false
                onUpdatePrefs {
                    it.copy(
                        subtitleCustomizationEnabled = true,
                        subtitleFontSizeSp = size,
                        subtitleColorHex = colorHex,
                    )
                }
            },
            onDismiss = { showSubtitleDialog = false },
        )
    }
}

@Composable
private fun AudioSettingsScreen(
    prefs: UserPrefsEntity,
    onUpdatePrefs: ((UserPrefsEntity) -> UserPrefsEntity) -> Unit,
    onBack: () -> Unit,
) {
    var showFormatDialog by remember { mutableStateOf(false) }
    var showDurationDialog by remember { mutableStateOf(false) }
    val shortLabel = when (prefs.ignoreShortAudioSeconds) {
        30 -> "Under 30s"
        60 -> "Under 60s"
        else -> "Off"
    }

    MatteSubScreenScaffold(title = "Audio", onBack = onBack) {
        LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
            item {
                SettingsNavRow("Audio format filter", prefs.audioFormatFilter) { showFormatDialog = true }
                SettingsDivider()
                SettingsNavRow("Ignore short audio", shortLabel) { showDurationDialog = true }
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Ignore .nomedia folders",
                    subtitle = "Skip audio inside folders marked with .nomedia",
                    checked = prefs.ignoreNoMediaFolders,
                    onCheckedChange = { c -> onUpdatePrefs { it.copy(ignoreNoMediaFolders = c) } },
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Pause on headphone unplug",
                    subtitle = "Stop background audio when disconnected",
                    checked = prefs.pauseOnHeadphoneUnplug,
                    onCheckedChange = { c -> onUpdatePrefs { it.copy(pauseOnHeadphoneUnplug = c) } },
                )
            }
        }
    }

    if (showFormatDialog) {
        SingleChoiceDialog(
            title = "Audio format filter",
            options = listOf("ALL" to "All", "MP3" to "MP3", "M4A" to "M4A", "FLAC" to "FLAC", "WAV" to "WAV"),
            selectedKey = prefs.audioFormatFilter,
            onSelect = { fmt ->
                showFormatDialog = false
                onUpdatePrefs { it.copy(audioFormatFilter = fmt) }
            },
            onDismiss = { showFormatDialog = false },
        )
    }

    if (showDurationDialog) {
        SingleChoiceDialog(
            title = "Ignore short audio",
            options = listOf("0" to "Off", "30" to "Under 30s", "60" to "Under 60s"),
            selectedKey = prefs.ignoreShortAudioSeconds.toString(),
            onSelect = { sec ->
                showDurationDialog = false
                onUpdatePrefs { it.copy(ignoreShortAudioSeconds = sec.toIntOrNull() ?: 0) }
            },
            onDismiss = { showDurationDialog = false },
        )
    }
}

@Composable
private fun DownloadsSettingsScreen(
    prefs: UserPrefsEntity,
    onUpdatePrefs: ((UserPrefsEntity) -> UserPrefsEntity) -> Unit,
    onPickExportFolder: () -> Unit,
    onBack: () -> Unit,
) {
    var showTasksDialog by remember { mutableStateOf(false) }

    MatteSubScreenScaffold(title = "Downloads", onBack = onBack) {
        LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
            item {
                SettingsNavRow("Save / Export path", prefs.exportFolderDisplay, onClick = onPickExportFolder)
                SettingsDivider()
                SettingsNavRow("Max concurrent tasks", "${prefs.maxConcurrentTasks}") { showTasksDialog = true }
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Download over Wi-Fi only",
                    subtitle = "Pause network tasks while on mobile data",
                    checked = prefs.downloadWifiOnly,
                    onCheckedChange = { c -> onUpdatePrefs { it.copy(downloadWifiOnly = c) } },
                )
            }
        }
    }

    if (showTasksDialog) {
        SingleChoiceDialog(
            title = "Max concurrent tasks",
            options = (1..5).map { "$it" to "$it ${if (it == 1) "task" else "tasks"}" },
            selectedKey = prefs.maxConcurrentTasks.toString(),
            onSelect = { count ->
                showTasksDialog = false
                onUpdatePrefs { it.copy(maxConcurrentTasks = count.toIntOrNull() ?: 3) }
            },
            onDismiss = { showTasksDialog = false },
        )
    }
}

@Composable
private fun PrivacySettingsScreen(
    prefs: UserPrefsEntity,
    onUpdatePrefs: ((UserPrefsEntity) -> UserPrefsEntity) -> Unit,
    onOpenVault: () -> Unit,
    onResetVaultPin: () -> Unit,
    onOpenMediaManage: () -> Unit,
    onBack: () -> Unit,
) {
    var showResetPinDialog by remember { mutableStateOf(false) }
    val hasPin = prefs.vaultPinHash != null

    MatteSubScreenScaffold(title = "Privacy & Vault", onBack = onBack) {
        LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
            item {
                SettingsNavRow(
                    title = if (hasPin) "Change Vault PIN" else "Set up Vault PIN",
                    subtitle = if (hasPin) "Reset PIN to choose a new 4-digit passcode" else "Protect private videos and audio",
                ) {
                    if (hasPin) showResetPinDialog = true else onOpenVault()
                }
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Auto-lock on background",
                    subtitle = "Lock Private Vault whenever you leave XPlay",
                    checked = prefs.vaultAutoLockOnBackground,
                    onCheckedChange = { c -> onUpdatePrefs { it.copy(vaultAutoLockOnBackground = c) } },
                )
                SettingsDivider()
                SettingsNavRow("Open Private Vault", "Browse encrypted local files", onClick = onOpenVault)
                SettingsDivider()
                SettingsNavRow("Hidden folders", "${prefs.hiddenFolderSet.size} hidden", onClick = onOpenMediaManage)
            }
        }
    }

    if (showResetPinDialog) {
        ConfirmDialog(
            title = "Change Vault PIN?",
            message = "Your current PIN will be cleared and Private Vault will open so you can set a new 4-digit PIN.",
            confirmLabel = "Continue",
            onConfirm = {
                showResetPinDialog = false
                onResetVaultPin()
                onOpenVault()
            },
            onDismiss = { showResetPinDialog = false },
        )
    }
}

@Composable
private fun StorageSettingsScreen(
    onOpenClean: () -> Unit,
    onOpenRecycleBin: () -> Unit,
    onOpenMediaManage: () -> Unit,
    onBack: () -> Unit,
) {
    MatteSubScreenScaffold(title = "Storage & Clean", onBack = onBack) {
        LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
            item {
                SettingsNavRow("Cache & Storage Cleaner", "Clear Coil cache, find large & duplicate files", onClick = onOpenClean)
                SettingsDivider()
                SettingsNavRow("Recycle Bin", "Restore or permanently delete trashed items", onClick = onOpenRecycleBin)
                SettingsDivider()
                SettingsNavRow("Scan list", "Hide or show device media folders", onClick = onOpenMediaManage)
            }
        }
    }
}

@Composable
private fun SettingsHubRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = TextMuted,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = PrimaryWhite, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(2.dp))
            Text(subtitle, color = TextMuted, fontSize = 12.5.sp)
        }
        Icon(Icons.Outlined.ChevronRight, null, tint = TextMuted, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun SettingsNavRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = PrimaryWhite, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(2.dp))
            Text(subtitle, color = TextMuted, fontSize = 12.5.sp)
        }
        Icon(Icons.Outlined.ChevronRight, null, tint = TextMuted, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onRowClick: (() -> Unit)? = null,
) {
    val accent = XPlayThemeValues.tokens.accent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                if (onRowClick != null) onRowClick() else onCheckedChange(!checked)
            }
            .padding(horizontal = 20.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = PrimaryWhite, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(2.dp))
            Text(subtitle, color = TextMuted, fontSize = 12.5.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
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

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        thickness = 1.dp,
        color = MatteHairline,
        modifier = Modifier.padding(horizontal = 20.dp),
    )
}

@Composable
private fun SingleChoiceDialog(
    title: String,
    options: List<Pair<String, String>>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = XPlayThemeValues.tokens.accent
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MatteSurface,
        titleContentColor = PrimaryWhite,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                options.forEach { (key, label) ->
                    val selected = key == selectedKey
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) MatteTrack else Color.Transparent)
                            .clickable { onSelect(key) }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = label,
                            color = if (selected) accent else PrimaryWhite,
                            fontSize = 14.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = TextSecondary)
            }
        },
    )
}

@Composable
private fun SubtitleCustomizationDialog(
    initialSizeSp: Float,
    initialColorHex: String,
    onSave: (Float, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = XPlayThemeValues.tokens.accent
    var sizeSp by remember { mutableFloatStateOf(initialSizeSp.coerceIn(12f, 32f)) }
    var colorHex by remember { mutableStateOf(initialColorHex) }
    val previewColor = remember(colorHex) {
        runCatching { Color(android.graphics.Color.parseColor(colorHex)) }.getOrDefault(Color.White)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MatteSurface,
        titleContentColor = PrimaryWhite,
        title = { Text("Subtitle Customization", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black)
                        .padding(vertical = 16.dp, horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Sample subtitle preview",
                        color = previewColor,
                        fontSize = sizeSp.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }

                Column {
                    Text("Size: ${sizeSp.toInt()}sp", color = TextSecondary, fontSize = 12.5.sp)
                    Slider(
                        value = sizeSp,
                        onValueChange = { sizeSp = it },
                        valueRange = 12f..32f,
                        colors = SliderDefaults.colors(
                            thumbColor = PrimaryWhite,
                            activeTrackColor = accent,
                            inactiveTrackColor = MatteTrack,
                        ),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Color", color = TextSecondary, fontSize = 12.5.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("#FFFFFF" to "White", "#FACC15" to "Yellow", "#38BDF8" to "Cyan", "#4ADE80" to "Green").forEach { (hex, label) ->
                            ChoiceChipPill(label = label, selected = colorHex.equals(hex, ignoreCase = true)) {
                                colorHex = hex
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(sizeSp, colorHex) }) {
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

@Composable
private fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = XPlayThemeValues.tokens.accent
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MatteSurface,
        titleContentColor = PrimaryWhite,
        textContentColor = TextSecondary,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = { Text(message, fontSize = 13.5.sp) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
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

private fun applyAppLanguage(context: Context, code: String) {
    val tag = when (code.uppercase()) {
        "EN" -> "en"
        "HI" -> "hi"
        else -> ""
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val manager = context.getSystemService(LocaleManager::class.java)
        manager?.applicationLocales = if (tag.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
    } else {
        val locale = if (tag.isEmpty()) Locale.getDefault() else Locale(tag)
        Locale.setDefault(locale)
        @Suppress("DEPRECATION")
        val config = context.resources.configuration
        config.setLocale(locale)
        @Suppress("DEPRECATION")
        context.resources.updateConfiguration(config, context.resources.displayMetrics)
        (context as? Activity)?.recreate()
    }
}
