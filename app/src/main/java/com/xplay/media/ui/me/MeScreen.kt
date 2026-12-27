package com.xplay.media.ui.me

import android.os.Environment
import android.os.StatFs
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xplay.media.data.model.MediaFormatters
import com.xplay.media.data.model.MediaScanState
import com.xplay.media.ui.components.XPlayWordmark
import com.xplay.media.ui.components.pressScale
import com.xplay.media.ui.theme.MatteHairline
import com.xplay.media.ui.theme.MatteSurface
import com.xplay.media.ui.theme.MatteTrack
import com.xplay.media.ui.theme.PrimaryWhite
import com.xplay.media.ui.theme.TextMuted
import com.xplay.media.ui.theme.TextSecondary
import com.xplay.media.ui.theme.XPlayThemeValues

enum class MeAction {
    DOWNLOADS,
    MP3_CONVERTER,
    PRIVACY,
    FILE_TRANSFER,
    MEDIA_MANAGE,
    THEME,
    HISTORY,
    CLEAN,
    PLAYLISTS,
    NETWORK_STREAM,
    WIFI_DROP,
    SETTINGS,
    RECYCLE_BIN,
    HELP_FEEDBACK,
    ABOUT,
}

/**
 * Strict Matte OLED Dark Me tab matching design_refs/05_me_screen.png.
 * ZERO glassmorphism, ZERO blur, ZERO glossy borders.
 */
@Composable
fun MeScreen(
    scanState: MediaScanState,
    storageStats: DeviceStorageStats,
    onRescanClick: () -> Unit,
    onAction: (MeAction) -> Unit,
    isTabActive: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val canvas = XPlayThemeValues.tokens.canvas
    val accent = XPlayThemeValues.tokens.accent

    val videoBytes = scanState.totalVideoBytes
    val audioBytes = scanState.totalAudioBytes
    val totalMediaBytes = scanState.totalMediaBytes
    val denom = totalMediaBytes.coerceAtLeast(1L).toFloat()
    val videoFrac = if (totalMediaBytes > 0L) (videoBytes.toFloat() / denom).coerceIn(0.03f, 0.97f) else 0f
    val audioFrac = if (totalMediaBytes > 0L) (audioBytes.toFloat() / denom).coerceIn(0f, 1f - videoFrac) else 0f

    val spinAngle = if (isTabActive && scanState.isScanning) {
        val infiniteTransition = rememberInfiniteTransition(label = "rescanSpin")
        val animated by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "rescanAngle",
        )
        animated
    } else {
        0f
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(canvas)
            .statusBarsPadding(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        // Top Bar: XPlay• left, borderless Rescan + Gear right
        item(key = "me_top_bar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                XPlayWordmark()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    IconButton(onClick = onRescanClick) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "Rescan local media",
                            tint = PrimaryWhite,
                            modifier = Modifier
                                .size(23.dp)
                                .rotate(spinAngle),
                        )
                    }
                    IconButton(onClick = { onAction(MeAction.SETTINGS) }) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Settings",
                            tint = PrimaryWhite,
                            modifier = Modifier.size(23.dp),
                        )
                    }
                }
            }
        }

        // Hairline under top bar matching 05_me_screen.png
        item(key = "me_top_divider") {
            HorizontalDivider(thickness = 1.dp, color = MatteHairline)
        }

        // Editorial Library Header + real proportional segmented bar
        item(key = "me_library_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "My Library",
                            color = PrimaryWhite,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.5).sp,
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MatteHairline)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = "Local",
                                color = TextSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }

                    Text(
                        text = MediaFormatters.formatBytes(totalMediaBytes),
                        color = TextMuted,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "${scanState.videos.size} Videos · ${scanState.audioTracks.size} Audio · ${scanState.totalFolderCount} Folders",
                    color = TextMuted,
                    fontSize = 13.5.sp,
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Proportional segmented bar: accent video + white audio on #232329 track
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(MatteTrack),
                ) {
                    if (videoFrac > 0f) {
                        Box(
                            modifier = Modifier
                                .weight(videoFrac)
                                .fillMaxHeight()
                                .background(accent),
                        )
                    }
                    if (audioFrac > 0f) {
                        Box(
                            modifier = Modifier
                                .weight(audioFrac)
                                .fillMaxHeight()
                                .background(PrimaryWhite),
                        )
                    }
                    val remaining = (1f - videoFrac - audioFrac).coerceAtLeast(0f)
                    if (remaining > 0.01f) {
                        Spacer(modifier = Modifier.weight(remaining))
                    }
                }
            }
        }

        // 3x3 Flat Matte Grid (NO glass, NO blur, NO glossy border)
        item(key = "me_grid") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MeGridTile(
                        icon = Icons.Outlined.Download,
                        label = "Downloads",
                        onClick = { onAction(MeAction.DOWNLOADS) },
                        modifier = Modifier.weight(1f),
                    )
                    MeGridTile(
                        icon = Icons.Outlined.Headphones,
                        label = "MP3 Converter",
                        onClick = { onAction(MeAction.MP3_CONVERTER) },
                        modifier = Modifier.weight(1f),
                    )
                    MeGridTile(
                        icon = Icons.Outlined.Lock,
                        label = "Privacy",
                        onClick = { onAction(MeAction.PRIVACY) },
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MeGridTile(
                        icon = Icons.Outlined.SwapHoriz,
                        label = "File Transfer",
                        onClick = { onAction(MeAction.FILE_TRANSFER) },
                        modifier = Modifier.weight(1f),
                    )
                    MeGridTile(
                        icon = Icons.Outlined.Folder,
                        label = "Media Manage",
                        onClick = { onAction(MeAction.MEDIA_MANAGE) },
                        modifier = Modifier.weight(1f),
                    )
                    MeGridTile(
                        icon = Icons.Outlined.Checkroom,
                        label = "Theme",
                        onClick = { onAction(MeAction.THEME) },
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MeGridTile(
                        icon = Icons.Outlined.History,
                        label = "History",
                        onClick = { onAction(MeAction.HISTORY) },
                        modifier = Modifier.weight(1f),
                    )
                    MeCleanRingTile(
                        usedPercent = storageStats.usedPercent,
                        accentColor = accent,
                        onClick = { onAction(MeAction.CLEAN) },
                        modifier = Modifier.weight(1f),
                    )
                    MeGridTile(
                        icon = Icons.AutoMirrored.Outlined.QueueMusic,
                        label = "Playlists",
                        onClick = { onAction(MeAction.PLAYLISTS) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        item(key = "me_rows_spacer") {
            Spacer(modifier = Modifier.height(18.dp))
        }

        // Flat Divider-Separated List Rows
        item(key = "me_list_rows") {
            Column(modifier = Modifier.fillMaxWidth()) {
                MeListRow(
                    icon = Icons.Outlined.Link,
                    label = "Network & Stream",
                    onClick = { onAction(MeAction.NETWORK_STREAM) },
                )
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MatteHairline,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                MeListRow(
                    icon = Icons.Outlined.Wifi,
                    label = "Wi-Fi Drop",
                    onClick = { onAction(MeAction.WIFI_DROP) },
                )
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MatteHairline,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                MeListRow(
                    icon = Icons.Outlined.Settings,
                    label = "Settings",
                    onClick = { onAction(MeAction.SETTINGS) },
                )
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MatteHairline,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                MeListRow(
                    icon = Icons.Outlined.DeleteOutline,
                    label = "Recycle Bin",
                    onClick = { onAction(MeAction.RECYCLE_BIN) },
                )
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MatteHairline,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                MeListRow(
                    icon = Icons.Outlined.HelpOutline,
                    label = "Help & Feedback",
                    onClick = { onAction(MeAction.HELP_FEEDBACK) },
                )
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MatteHairline,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                MeListRow(
                    icon = Icons.Outlined.Info,
                    label = "About",
                    onClick = { onAction(MeAction.ABOUT) },
                )
            }
        }
    }
}

@Composable
private fun MeGridTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .aspectRatio(1.06f)
            .pressScale(interaction, pressedScale = 0.96f)
            .clip(RoundedCornerShape(14.dp))
            .background(MatteSurface)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 8.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = TextSecondary,
            modifier = Modifier.size(28.dp),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = label,
            color = PrimaryWhite,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MeCleanRingTile(
    usedPercent: Int,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val clamped = usedPercent.coerceIn(0, 100)
    val sweep = (clamped / 100f) * 360f
    val accentSweep = (sweep * 0.58f)
    val whiteSweep = (sweep - accentSweep).coerceAtLeast(0f)

    Column(
        modifier = modifier
            .aspectRatio(1.06f)
            .pressScale(interaction, pressedScale = 0.96f)
            .clip(RoundedCornerShape(14.dp))
            .background(MatteSurface)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 8.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier.size(42.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
                drawArc(
                    color = MatteTrack,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = stroke,
                )
                if (accentSweep > 0f) {
                    drawArc(
                        color = accentColor,
                        startAngle = 140f,
                        sweepAngle = accentSweep,
                        useCenter = false,
                        style = stroke,
                    )
                }
                if (whiteSweep > 0f) {
                    drawArc(
                        color = PrimaryWhite,
                        startAngle = 140f + accentSweep,
                        sweepAngle = whiteSweep,
                        useCenter = false,
                        style = stroke,
                    )
                }
            }
            Text(
                text = "$clamped%",
                color = PrimaryWhite,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Clean",
            color = PrimaryWhite,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun MeListRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interaction, pressedScale = 0.99f)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 20.dp, vertical = 17.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = TextMuted,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = label,
            color = PrimaryWhite,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = TextMuted,
            modifier = Modifier.size(20.dp),
        )
    }
}

data class DeviceStorageStats(
    val totalBytes: Long,
    val usedBytes: Long,
    val freeBytes: Long,
    val usedPercent: Int,
)

fun readDeviceStorageStats(): DeviceStorageStats {
    return runCatching {
        val stat = StatFs(Environment.getDataDirectory().path)
        val total = stat.totalBytes.coerceAtLeast(1L)
        val free = stat.availableBytes.coerceAtLeast(0L)
        val used = (total - free).coerceAtLeast(0L)
        val pct = ((used.toDouble() / total.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        DeviceStorageStats(total, used, free, pct)
    }.getOrDefault(DeviceStorageStats(1L, 0L, 0L, 0))
}
