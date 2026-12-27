package com.xplay.media.ui.me

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.xplay.media.data.model.AudioItem
import com.xplay.media.data.model.MediaFormatters
import com.xplay.media.data.model.VideoItem
import com.xplay.media.network.WiFiDropDirection
import com.xplay.media.network.WiFiDropServer
import com.xplay.media.network.WiFiDropTransfer
import com.xplay.media.network.WiFiDropTransferStatus
import com.xplay.media.ui.theme.MatteSurface
import com.xplay.media.ui.theme.PrimaryWhite
import com.xplay.media.ui.theme.TextMuted
import com.xplay.media.ui.theme.TextSecondary
import com.xplay.media.ui.theme.XPlayThemeValues
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Flat matte OLED dark Wi-Fi Drop screen matching design_refs/14_wifi_drop.png.
 * Hosts a pure-Kotlin local HTTP server on ports 8080..8090 with live QR code,
 * 1-tap address copy, and streaming upload/download transfer history.
 */
@Composable
fun WiFiDropScreen(
    videos: List<VideoItem>,
    audioTracks: List<AudioItem>,
    onMediaUploaded: () -> Unit,
    onShowMessage: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val accent = XPlayThemeValues.tokens.accent

    val videosRef = remember { mutableStateOf(videos) }
    val audioRef = remember { mutableStateOf(audioTracks) }
    videosRef.value = videos
    audioRef.value = audioTracks

    val server = remember(context) {
        WiFiDropServer(
            context = context.applicationContext,
            videosProvider = { videosRef.value },
            audioProvider = { audioRef.value },
            onMediaUploaded = onMediaUploaded,
        )
    }

    DisposableEffect(server) {
        onDispose { server.stop() }
    }

    val state by server.state.collectAsStateWithLifecycle()

    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(state.qrUrl, state.isRunning) {
        qrBitmap = if (state.isRunning && state.qrUrl.isNotBlank()) {
            withContext(Dispatchers.Default) {
                generateQrBitmap(state.qrUrl, 512)
            }
        } else {
            null
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Top bar matching 14_wifi_drop.png
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back",
                    tint = PrimaryWhite,
                    modifier = Modifier.size(24.dp),
                )
            }
            Text(
                text = "Wi-Fi Drop",
                color = PrimaryWhite,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp),
            )
            Icon(
                imageVector = Icons.Outlined.Wifi,
                contentDescription = null,
                tint = if (state.isRunning) Color(0xFF34D399) else TextSecondary,
                modifier = Modifier
                    .padding(end = 16.dp)
                    .size(22.dp),
            )
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        ) {
            // Main flat matte QR card
            item(key = "wifi_drop_card") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(MatteSurface)
                        .padding(horizontal = 24.dp, vertical = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Status pill
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(
                                if (state.isRunning) Color(0xFF14261B) else Color(0xFF1F1F26),
                            )
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (state.isRunning) Color(0xFF34D399) else TextMuted,
                                ),
                        )
                        Text(
                            text = if (state.isRunning) "Server Running" else "Server Stopped",
                            color = if (state.isRunning) Color(0xFF34D399) else TextSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    Spacer(modifier = Modifier.height(22.dp))

                    // QR Code white card
                    Box(
                        modifier = Modifier
                            .size(204.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (state.isRunning) Color.White else Color(0xFF1F1F26))
                            .padding(14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val bmp = qrBitmap
                        when {
                            state.isRunning && bmp != null -> {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "QR code for ${state.url}",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            state.isRunning -> {
                                CircularProgressIndicator(
                                    color = Color.Black,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                            else -> {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Wifi,
                                        contentDescription = "Server stopped",
                                        tint = TextMuted,
                                        modifier = Modifier.size(44.dp),
                                    )
                                    Text(
                                        text = "Tap Start Server\nto generate QR",
                                        color = TextMuted,
                                        fontSize = 12.5.sp,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    if (state.isRunning && state.displayAddress.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = state.displayAddress,
                                color = PrimaryWhite,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                            )
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(state.url))
                                    onShowMessage("Copied ${state.url}")
                                },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ContentCopy,
                                    contentDescription = "Copy server URL",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        if (state.accessPin.isNotBlank()) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF1F1F26))
                                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "Access PIN:",
                                    color = TextSecondary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = state.accessPin,
                                    color = PrimaryWhite,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    letterSpacing = 2.sp,
                                )
                                IconButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(state.accessPin))
                                        onShowMessage("Copied Access PIN: ${state.accessPin}")
                                    },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ContentCopy,
                                        contentDescription = "Copy Access PIN",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        server.regeneratePin()
                                        onShowMessage("New Access PIN generated · old sessions revoked")
                                    },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Refresh,
                                        contentDescription = "Regenerate Access PIN",
                                        tint = accent,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Scan the QR for instant sign-in, or open this address and enter the Access PIN",
                            color = TextMuted,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            lineHeight = 19.sp,
                        )
                    } else {
                        Text(
                            text = state.errorMessage
                                ?: "Share videos and audio wirelessly over your local Wi-Fi with zero cables or cloud uploads.",
                            color = if (state.errorMessage != null) accent else TextMuted,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            lineHeight = 19.sp,
                        )
                    }
                }
            }

            item(key = "wifi_drop_transfers_header") {
                Spacer(modifier = Modifier.height(26.dp))
                Text(
                    text = "Recent Transfers",
                    color = PrimaryWhite,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (state.transfers.isEmpty()) {
                item(key = "wifi_drop_transfers_empty") {
                    Text(
                        text = "No transfers yet in this session",
                        color = TextMuted,
                        fontSize = 13.5.sp,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
            } else {
                items(
                    items = state.transfers,
                    key = { it.id },
                ) { transfer ->
                    WiFiDropTransferRow(transfer = transfer, accent = accent)
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }

        // Bottom full-width flat Start / Stop Server pill button
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            Button(
                onClick = {
                    if (state.isRunning) server.stop() else server.start()
                },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (state.isRunning) Color(0xFF1F1F26) else accent,
                    contentColor = if (state.isRunning) accent else PrimaryWhite,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Text(
                    text = if (state.isRunning) "Stop Server" else "Start Server",
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun WiFiDropTransferRow(
    transfer: WiFiDropTransfer,
    accent: Color,
) {
    val statusLabel = when (transfer.status) {
        WiFiDropTransferStatus.IN_PROGRESS -> {
            if (transfer.direction == WiFiDropDirection.UPLOAD) "Uploading…" else "Sending…"
        }
        WiFiDropTransferStatus.COMPLETED -> "Completed"
        WiFiDropTransferStatus.FAILED -> "Failed"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MatteSurface)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(Color(0xFF232329)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (transfer.isVideo) Icons.Outlined.Videocam else Icons.Outlined.MusicNote,
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(21.dp),
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = transfer.fileName,
                color = PrimaryWhite,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${MediaFormatters.formatBytes(transfer.sizeBytes)} · $statusLabel",
                color = TextMuted,
                fontSize = 12.5.sp,
                maxLines = 1,
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        when (transfer.status) {
            WiFiDropTransferStatus.IN_PROGRESS -> CircularProgressIndicator(
                color = accent,
                strokeWidth = 2.dp,
                modifier = Modifier.size(20.dp),
            )
            WiFiDropTransferStatus.COMPLETED -> Icon(
                imageVector = Icons.Outlined.CheckCircle,
                contentDescription = "Completed",
                tint = Color(0xFF22C55E),
                modifier = Modifier.size(24.dp),
            )
            WiFiDropTransferStatus.FAILED -> Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = "Failed",
                tint = accent,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

private fun generateQrBitmap(content: String, sizePx: Int): Bitmap? {
    return runCatching {
        val hints = mapOf(EncodeHintType.MARGIN to 1)
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val pixels = IntArray(sizePx * sizePx)
        for (y in 0 until sizePx) {
            val rowOffset = y * sizePx
            for (x in 0 until sizePx) {
                pixels[rowOffset + x] = if (matrix.get(x, y)) AndroidColor.BLACK else AndroidColor.WHITE
            }
        }
        Bitmap.createBitmap(pixels, sizePx, sizePx, Bitmap.Config.ARGB_8888)
    }.getOrNull()
}
