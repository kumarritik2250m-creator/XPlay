package com.xplay.media.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import coil.Coil
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.xplay.media.data.db.PlaylistWithItems
import com.xplay.media.data.model.VideoFolderSummary
import com.xplay.media.data.model.VideoItem
import com.xplay.media.ui.theme.BorderGlass
import com.xplay.media.ui.theme.BorderGlassBadge
import com.xplay.media.ui.theme.BorderGlassControl
import com.xplay.media.ui.theme.CanvasDetail
import com.xplay.media.ui.theme.InterFontFamily
import com.xplay.media.ui.theme.DividerSubtle
import com.xplay.media.ui.theme.MatteBar
import com.xplay.media.ui.theme.MatteHairline
import com.xplay.media.ui.theme.MatteNavInactive
import com.xplay.media.ui.theme.OnPrimaryBlack
import com.xplay.media.ui.theme.PrimaryWhite
import com.xplay.media.ui.theme.ProgressTrack
import com.xplay.media.ui.theme.SurfaceGlassBadge
import com.xplay.media.ui.theme.SurfaceGlassControl
import com.xplay.media.ui.theme.SurfaceGlassOverlay
import com.xplay.media.ui.theme.SurfaceGlassSheet
import com.xplay.media.ui.theme.SurfaceGlassSubtle
import com.xplay.media.ui.theme.TextMuted
import com.xplay.media.ui.theme.TextSecondary
import com.xplay.media.ui.theme.XPlayThemeValues
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Primary app destinations shown in the universal flat matte bottom navigation bar.
 */
enum class XPlayDestination(
    val label: String,
    val icon: ImageVector,
    val activeIcon: ImageVector = icon,
) {
    VIDEOS("Videos", Icons.Outlined.SmartDisplay),
    MUSIC("Music", Icons.Outlined.MusicNote),
    VAULT("Vault", Icons.Outlined.Lock),
    ME("Me", Icons.Outlined.Person, Icons.Rounded.Person),
}

/**
 * Crisp white XPlay wordmark with signature raised accent dot.
 */
@Composable
fun XPlayWordmark(modifier: Modifier = Modifier) {
    val accent = XPlayThemeValues.tokens.accent
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "XPlay",
            color = PrimaryWhite,
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = InterFontFamily,
            letterSpacing = (-0.6).sp,
        )
        Box(
            modifier = Modifier
                .offset(x = 2.dp, y = (-7).dp)
                .size(6.dp)
                .background(accent, CircleShape),
        )
    }
}

/**
 * Circular frosted-glass control enforcing a 48dp minimum touch target.
 */
@Composable
fun GlassCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    visualSize: Dp = 42.dp,
    iconSize: Dp = 20.dp,
    containerColor: Color = SurfaceGlassControl,
    borderColor: Color = BorderGlassControl,
    iconTint: Color = PrimaryWhite,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(maxOf(48.dp, visualSize))
            .pressScale(interactionSource, pressedScale = 0.94f)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(visualSize)
                .clip(CircleShape)
                .background(containerColor)
                .border(1.dp, borderColor, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = iconTint,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

/**
 * Compact dark frosted metadata badge (4K, MKV, Dual Audio, CC Subtitles).
 */
@Composable
fun GlassBadge(
    text: String,
    modifier: Modifier = Modifier,
    backgroundColor: Color = SurfaceGlassBadge,
    borderColor: Color = BorderGlassBadge,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(backgroundColor)
            .border(1.dp, borderColor, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/**
 * Right-aligned capsule folder dropdown pill matching design_refs/00_home_screen.png
 * and design_refs/02_swipe_blur_sheet.png.
 */
@Composable
fun FolderDropdownPill(
    selectedLabel: String,
    folders: List<VideoFolderSummary>,
    selectedFolderId: String?,
    onSelectFolder: (String?) -> Unit,
    modifier: Modifier = Modifier,
    allLabel: String = "All Folders",
) {
    var expanded by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }

    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .heightIn(min = 34.dp)
                .pressScale(interactionSource, pressedScale = 0.96f)
                .clip(CircleShape)
                .background(SurfaceGlassSubtle)
                .border(1.dp, BorderGlassControl, CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = { expanded = true },
                )
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = selectedLabel,
                color = PrimaryWhite,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 104.dp),
            )
            Icon(
                imageVector = Icons.Outlined.KeyboardArrowDown,
                contentDescription = "Choose folder",
                tint = TextSecondary,
                modifier = Modifier.size(16.dp),
            )
        }

        val accent = XPlayThemeValues.tokens.accent
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier
                .background(SurfaceGlassSheet)
                .border(1.dp, BorderGlass, RoundedCornerShape(12.dp)),
        ) {
            DropdownMenuItem(
                text = {
                    Text(
                        text = allLabel,
                        color = if (selectedFolderId == null) accent else PrimaryWhite,
                        fontSize = 13.sp,
                        fontWeight = if (selectedFolderId == null) FontWeight.SemiBold else FontWeight.Normal,
                    )
                },
                trailingIcon = if (selectedFolderId == null) {
                    {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                } else {
                    null
                },
                onClick = {
                    expanded = false
                    onSelectFolder(null)
                },
            )
            if (folders.isNotEmpty()) {
                HorizontalDivider(color = DividerSubtle)
            }
            folders.forEach { folder ->
                val isSelected = selectedFolderId == folder.bucketId
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                text = folder.bucketName,
                                color = if (isSelected) accent else PrimaryWhite,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = folder.formattedSummary,
                                color = TextMuted,
                                fontSize = 11.sp,
                            )
                        }
                    },
                    trailingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    } else {
                        null
                    },
                    onClick = {
                        expanded = false
                        onSelectFolder(folder.bucketId)
                    },
                )
            }
        }
    }
}

/**
 * Horizontal 16:9 video card matching design_refs/00_home_screen.png (inset red bar + ... button)
 * and reusable inside the Swipe-Up Detail Sheet (flush red bar + optional quick action).
 */
@Composable
fun VideoCarouselCard(
    video: VideoItem,
    onClick: () -> Unit,
    onQuickMenuClick: () -> Unit,
    modifier: Modifier = Modifier,
    cardWidth: Dp = 176.dp,
    insetProgressBar: Boolean = true,
    showQuickMenu: Boolean = true,
    showTitle: Boolean = true,
) {
    val context = LocalContext.current
    val accent = XPlayThemeValues.tokens.accent
    val cardInteraction = remember { MutableInteractionSource() }
    val menuInteraction = remember { MutableInteractionSource() }
    val progress = video.progressFraction.coerceIn(0f, 1f)

    val imageRequest = remember(video.contentUri) {
        ImageRequest.Builder(context)
            .data(Uri.parse(video.contentUri))
            .crossfade(true)
            .build()
    }

    Column(
        modifier = modifier
            .width(cardWidth)
            .pressScale(cardInteraction, pressedScale = 0.975f)
            .clickable(
                interactionSource = cardInteraction,
                indication = null,
                onClick = onClick,
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF16161A))
                .border(0.75.dp, DividerSubtle, RoundedCornerShape(12.dp)),
        ) {
            AsyncImage(
                model = imageRequest,
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )

            // Subtle bottom gradient so the progress bar stays legible on bright frames
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(34.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0x99000000)),
                        ),
                    ),
            )

            if (showQuickMenu) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(40.dp)
                        .pressScale(menuInteraction, pressedScale = 0.92f)
                        .clickable(
                            interactionSource = menuInteraction,
                            indication = null,
                            onClick = onQuickMenuClick,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(SurfaceGlassOverlay)
                            .border(0.75.dp, BorderGlassBadge, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MoreHoriz,
                            contentDescription = "Quick actions for ${video.title}",
                            tint = PrimaryWhite,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            if (progress > 0f) {
                if (insetProgressBar) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 7.dp)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(ProgressTrack),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progress.coerceAtLeast(0.05f))
                                .clip(CircleShape)
                                .background(accent),
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(ProgressTrack),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progress.coerceAtLeast(0.05f))
                                .background(accent),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (showTitle) {
            Text(
                text = video.title,
                color = PrimaryWhite,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
        }

        Text(
            text = "${video.formattedSize} · ${video.formattedDuration}",
            color = TextMuted,
            fontSize = 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Frosted-glass Folder card featuring a rounded 2x2 mini video thumbnail mosaic
 * on the left and folder name + "X videos · Y GB" on the right.
 */
@Composable
fun FolderMosaicCard(
    folder: VideoFolderSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .widthIn(min = 192.dp, max = 236.dp)
            .pressScale(interactionSource, pressedScale = 0.975f)
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceGlassSubtle)
            .border(1.dp, BorderGlass, RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FolderMosaicThumbnail(
            previewUris = folder.previewUris,
            contentDescription = folder.bucketName,
            size = 54.dp,
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = folder.bucketName,
                color = PrimaryWhite,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = folder.formattedSummary,
                color = TextMuted,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun FolderMosaicThumbnail(
    previewUris: List<String>,
    contentDescription: String,
    size: Dp = 54.dp,
    modifier: Modifier = Modifier,
) {
    val uris = previewUris.take(4)
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF1A1A20)),
    ) {
        when (uris.size) {
            0 -> Unit
            1 -> {
                AsyncImage(
                    model = Uri.parse(uris[0]),
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            else -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        MosaicCell(uri = uris.getOrNull(0), modifier = Modifier.weight(1f).fillMaxHeight())
                        MosaicCell(uri = uris.getOrNull(1), modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        MosaicCell(uri = uris.getOrNull(2), modifier = Modifier.weight(1f).fillMaxHeight())
                        MosaicCell(
                            uri = uris.getOrNull(3) ?: uris.getOrNull(0),
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MosaicCell(uri: String?, modifier: Modifier = Modifier) {
    if (uri != null) {
        AsyncImage(
            model = Uri.parse(uri),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.background(Color(0xFF202026)),
        )
    } else {
        Box(modifier = modifier.background(Color(0xFF202026)))
    }
}

/**
 * Universal edge-to-edge flat matte bottom navigation bar matching design_refs/05_me_screen.png.
 * Solid #111116 surface extends seamlessly behind the system gesture bar with a crisp 1.dp
 * #1C1C22 top hairline divider. No pill, no side margins, no blur, no shadow.
 */
@Composable
fun XPlayBottomBar(
    selectedDestination: XPlayDestination,
    onSelect: (XPlayDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = XPlayThemeValues.tokens.accent
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MatteBar),
    ) {
        HorizontalDivider(thickness = 1.dp, color = MatteHairline)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(60.dp)
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            XPlayDestination.entries.forEach { destination ->
                val isSelected = destination == selectedDestination
                val interactionSource = remember { MutableInteractionSource() }
                val tint by animateColorAsState(
                    targetValue = if (isSelected) PrimaryWhite else MatteNavInactive,
                    animationSpec = tween(160, easing = XPlayEaseOutStrong),
                    label = "navTint",
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pressScale(interactionSource, pressedScale = 0.94f)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = { onSelect(destination) },
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = if (isSelected) destination.activeIcon else destination.icon,
                        contentDescription = destination.label,
                        tint = tint,
                        modifier = Modifier.size(22.dp),
                    )

                    Spacer(modifier = Modifier.height(3.dp))

                    Text(
                        text = destination.label,
                        color = tint,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                    )

                    Spacer(modifier = Modifier.height(3.dp))

                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) accent else Color.Transparent),
                    )
                }
            }
        }
    }
}

/**
 * Dynamic blurred backdrop derived from the active video frame.
 * Uses hardware RenderEffect blur on API 31+ and a downscaled fast box blur on API 26–30.
 */
@Composable
fun BlurredBackdropImage(
    contentUri: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(Uri.parse(contentUri))
                .size(480)
                .crossfade(true)
                .build(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.blur(radius = 40.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded),
        )
    } else {
        var blurredBitmap by remember(contentUri) { mutableStateOf<Bitmap?>(null) }

        LaunchedEffect(contentUri) {
            blurredBitmap = withContext(Dispatchers.IO) {
                try {
                    val loader = Coil.imageLoader(context)
                    val request = ImageRequest.Builder(context)
                        .data(Uri.parse(contentUri))
                        .size(96)
                        .allowHardware(false)
                        .build()
                    val result = loader.execute(request)
                    val raw = (result as? SuccessResult)?.drawable?.toBitmap() ?: return@withContext null
                    val small = Bitmap.createScaledBitmap(
                        raw,
                        48,
                        maxOf(48, (48f * raw.height / raw.width.coerceAtLeast(1)).toInt()),
                        true,
                    )
                    withContext(Dispatchers.Default) {
                        fastBoxBlur(small, radius = 6)
                    }
                } catch (_: Throwable) {
                    null
                }
            }
        }

        val bitmap = blurredBitmap
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = modifier,
            )
        } else {
            Box(modifier = modifier.background(Color(0xFF1A1618)))
        }
    }
}

private fun fastBoxBlur(source: Bitmap, radius: Int): Bitmap {
    val width = source.width
    val height = source.height
    val output = source.copy(Bitmap.Config.ARGB_8888, true)
    val pixels = IntArray(width * height)
    val temp = IntArray(width * height)
    output.getPixels(pixels, 0, width, 0, 0, width, height)

    repeat(2) {
        // Horizontal pass
        for (y in 0 until height) {
            val rowOffset = y * width
            for (x in 0 until width) {
                var r = 0
                var g = 0
                var b = 0
                var count = 0
                for (dx in -radius..radius) {
                    val sx = (x + dx).coerceIn(0, width - 1)
                    val color = pixels[rowOffset + sx]
                    r += (color shr 16) and 0xFF
                    g += (color shr 8) and 0xFF
                    b += color and 0xFF
                    count++
                }
                temp[rowOffset + x] = (0xFF shl 24) or ((r / count) shl 16) or ((g / count) shl 8) or (b / count)
            }
        }
        // Vertical pass
        for (x in 0 until width) {
            for (y in 0 until height) {
                var r = 0
                var g = 0
                var b = 0
                var count = 0
                for (dy in -radius..radius) {
                    val sy = (y + dy).coerceIn(0, height - 1)
                    val color = temp[sy * width + x]
                    r += (color shr 16) and 0xFF
                    g += (color shr 8) and 0xFF
                    b += color and 0xFF
                    count++
                }
                pixels[y * width + x] = (0xFF shl 24) or ((r / count) shl 16) or ((g / count) shl 8) or (b / count)
            }
        }
    }

    output.setPixels(pixels, 0, width, 0, 0, width, height)
    return output
}

/**
 * Dark glass bottom sheet for the "..." quick-menu on Home video cards.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickMenuSheet(
    video: VideoItem,
    onDismiss: () -> Unit,
    onExtractMp3: () -> Unit,
    onMoveToVault: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onShowInfo: () -> Unit,
    onMoveToRecycleBin: () -> Unit,
    onPlay: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF16161B),
        contentColor = PrimaryWhite,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(BorderGlassBadge),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(Uri.parse(video.contentUri))
                        .size(216, 122)
                        .crossfade(120)
                        .build(),
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(72.dp)
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF1A1A20)),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = video.title,
                        color = PrimaryWhite,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${video.bucketName} · ${video.formattedSize} · ${video.formattedDuration}",
                        color = TextMuted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MatteHairline)
            Spacer(modifier = Modifier.height(6.dp))

            if (onPlay != null) {
                QuickActionRow(
                    icon = Icons.Rounded.PlayArrow,
                    label = "Play",
                    subtitle = if (video.isResumable) "Resume from ${video.formattedResumeAt}" else "Open full-screen video player",
                    onClick = {
                        onDismiss()
                        onPlay()
                    },
                )
            }
            QuickActionRow(
                icon = Icons.Outlined.AudioFile,
                label = "Extract MP3",
                subtitle = "Save audio track to Music/XPlay",
                onClick = {
                    onDismiss()
                    onExtractMp3()
                },
            )
            QuickActionRow(
                icon = Icons.Outlined.PlaylistAdd,
                label = "Add to Playlist",
                subtitle = "Save to a local Room playlist",
                onClick = {
                    onDismiss()
                    onAddToPlaylist()
                },
            )
            QuickActionRow(
                icon = Icons.Outlined.Lock,
                label = "Move to Vault",
                subtitle = "Encrypt and hide behind PIN",
                onClick = {
                    onDismiss()
                    onMoveToVault()
                },
            )
            QuickActionRow(
                icon = Icons.Outlined.Share,
                label = "Share",
                subtitle = "Send video via Android Share Sheet",
                onClick = {
                    onDismiss()
                    if (onShare != null) onShare() else shareVideo(context, video)
                },
            )
            QuickActionRow(
                icon = Icons.Outlined.Info,
                label = "Details",
                subtitle = "Open preview & technical metadata sheet",
                onClick = {
                    onDismiss()
                    onShowInfo()
                },
            )
            QuickActionRow(
                icon = Icons.Outlined.DeleteOutline,
                label = "Move to Recycle Bin",
                subtitle = "Hide from library until restored or deleted",
                onClick = {
                    onDismiss()
                    onMoveToRecycleBin()
                },
            )
        }
    }
}

@Composable
private fun QuickActionRow(
    icon: ImageVector,
    label: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .pressScale(interactionSource, pressedScale = 0.985f)
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(SurfaceGlassControl)
                .border(1.dp, BorderGlass, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = PrimaryWhite,
                modifier = Modifier.size(19.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = PrimaryWhite,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                color = TextMuted,
                fontSize = 12.sp,
            )
        }
    }
}

/**
 * Real Room playlist picker sheet with inline playlist creation (zero mock playlists).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistSheet(
    targetTitle: String,
    playlists: List<PlaylistWithItems>,
    onDismiss: () -> Unit,
    onCreateAndAdd: (String) -> Unit,
    onAddToExisting: (Long) -> Unit,
) {
    val accent = XPlayThemeValues.tokens.accent
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var newName by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceGlassSheet,
        contentColor = PrimaryWhite,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Add to Playlist",
                color = PrimaryWhite,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = targetTitle,
                color = TextMuted,
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    placeholder = { Text("New playlist name", color = TextMuted, fontSize = 13.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PrimaryWhite,
                        unfocusedBorderColor = BorderGlassControl,
                        focusedTextColor = PrimaryWhite,
                        unfocusedTextColor = PrimaryWhite,
                        cursorColor = accent,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        if (newName.isNotBlank()) {
                            onCreateAndAdd(newName.trim())
                            onDismiss()
                        }
                    },
                    enabled = newName.isNotBlank(),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryWhite,
                        contentColor = OnPrimaryBlack,
                        disabledContainerColor = SurfaceGlassControl,
                        disabledContentColor = TextMuted,
                    ),
                    modifier = Modifier.height(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Create playlist",
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            if (playlists.isNotEmpty()) {
                HorizontalDivider(color = DividerSubtle)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(playlists, key = { it.playlist.id }) { item ->
                        val count = item.items.size
                        Surface(
                            color = SurfaceGlassSubtle,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, BorderGlass, RoundedCornerShape(12.dp))
                                .clickable {
                                    onAddToExisting(item.playlist.id)
                                    onDismiss()
                                },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.playlist.name,
                                        color = PrimaryWhite,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = if (count == 1) "1 item" else "$count items",
                                        color = TextMuted,
                                        fontSize = 11.5.sp,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "Add",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = "No playlists yet. Create one above.",
                    color = TextMuted,
                    fontSize = 12.5.sp,
                )
            }
        }
    }
}

fun shareVideo(context: Context, video: VideoItem) {
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = video.mimeType.ifBlank { "video/*" }
        putExtra(Intent.EXTRA_STREAM, Uri.parse(video.contentUri))
        putExtra(Intent.EXTRA_TITLE, video.title)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(shareIntent, "Share ${video.title}"))
}
