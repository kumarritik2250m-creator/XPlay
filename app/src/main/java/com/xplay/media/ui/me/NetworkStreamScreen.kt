package com.xplay.media.ui.me

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xplay.media.ui.components.pressScale
import com.xplay.media.ui.theme.MatteHairline
import com.xplay.media.ui.theme.MatteSurface
import com.xplay.media.ui.theme.PrimaryWhite
import com.xplay.media.ui.theme.TextMuted
import com.xplay.media.ui.theme.TextSecondary
import com.xplay.media.ui.theme.InterFontFamily
import com.xplay.media.ui.theme.XPlayThemeValues
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class RecentStreamEntry(
    val url: String,
    val title: String,
    val formatTag: String,
    val playedAtMs: Long,
)

object RecentStreamsCodec {
    private const val MAX_RECENT_STREAMS = 20

    fun parse(json: String): List<RecentStreamEntry> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val url = obj.optString("url").trim()
                    if (url.isEmpty()) continue
                    add(
                        RecentStreamEntry(
                            url = url,
                            title = obj.optString("title").ifBlank { deriveStreamTitle(url) },
                            formatTag = obj.optString("formatTag").ifBlank { deriveStreamFormatTag(url) },
                            playedAtMs = obj.optLong("playedAtMs", 0L),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun serialize(entries: List<RecentStreamEntry>): String {
        val arr = JSONArray()
        entries.take(MAX_RECENT_STREAMS).forEach { entry ->
            arr.put(
                JSONObject().apply {
                    put("url", entry.url)
                    put("title", entry.title)
                    put("formatTag", entry.formatTag)
                    put("playedAtMs", entry.playedAtMs)
                },
            )
        }
        return arr.toString()
    }

    fun addOrBump(existingJson: String, url: String, nowMs: Long = System.currentTimeMillis()): String {
        val cleaned = url.trim()
        val entry = RecentStreamEntry(
            url = cleaned,
            title = deriveStreamTitle(cleaned),
            formatTag = deriveStreamFormatTag(cleaned),
            playedAtMs = nowMs,
        )
        val updated = (listOf(entry) + parse(existingJson).filterNot { it.url == cleaned })
            .take(MAX_RECENT_STREAMS)
        return serialize(updated)
    }

    fun remove(existingJson: String, url: String): String {
        val updated = parse(existingJson).filterNot { it.url == url }
        return serialize(updated)
    }
}

fun isValidStreamUrl(rawUrl: String): Boolean {
    val trimmed = rawUrl.trim()
    val lower = trimmed.lowercase(Locale.US)
    if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
    val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return false
    val host = uri.host
    return !host.isNullOrBlank() && (
        host.contains('.') ||
            host.equals("localhost", ignoreCase = true) ||
            host.matches(Regex("^\\d{1,3}(\\.\\d{1,3}){3}$"))
        )
}

fun deriveStreamTitle(rawUrl: String): String {
    val uri = runCatching { Uri.parse(rawUrl.trim()) }.getOrNull()
    val segment = uri?.lastPathSegment
        ?.substringAfterLast('/')
        ?.substringBefore('?')
        ?.substringBeforeLast('.')
        ?.replace('_', ' ')
        ?.replace('-', ' ')
        ?.trim()
    if (!segment.isNullOrBlank() && segment.length >= 2) {
        return segment.replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(Locale.US) else ch.toString()
        }
    }
    return uri?.host?.takeIf { it.isNotBlank() } ?: "Network Stream"
}

fun deriveStreamFormatTag(rawUrl: String): String {
    val cleanPath = rawUrl.trim().substringBefore('?').substringBefore('#').lowercase(Locale.US)
    return when {
        cleanPath.endsWith(".m3u8") || cleanPath.contains(".m3u8") -> "HLS · M3U8"
        cleanPath.endsWith(".mp4") -> "MP4 · Direct"
        cleanPath.endsWith(".mkv") -> "MKV · Direct"
        cleanPath.endsWith(".webm") -> "WEBM · Direct"
        cleanPath.endsWith(".mov") -> "MOV · Direct"
        cleanPath.endsWith(".ts") -> "TS · Stream"
        else -> "STREAM"
    }
}

fun deriveStreamMimeType(rawUrl: String): String {
    val cleanPath = rawUrl.trim().substringBefore('?').substringBefore('#').lowercase(Locale.US)
    return when {
        cleanPath.endsWith(".m3u8") || cleanPath.contains(".m3u8") -> "application/x-mpegURL"
        cleanPath.endsWith(".mp4") -> "video/mp4"
        cleanPath.endsWith(".mkv") -> "video/x-matroska"
        cleanPath.endsWith(".webm") -> "video/webm"
        cleanPath.endsWith(".mov") -> "video/quicktime"
        cleanPath.endsWith(".ts") -> "video/mp2t"
        else -> "video/*"
    }
}

/**
 * Flat matte OLED dark Network & Stream screen matching design_refs/13_network_stream_flat.png.
 * Supports HTTP/HTTPS direct video links and HLS (.m3u8) streams with persisted Recent Streams.
 * Zero glassmorphism, zero mock entries, zero bottom navigation bar.
 */
@Composable
fun NetworkStreamScreen(
    recentStreams: List<RecentStreamEntry>,
    onPlayStream: (url: String, title: String, mimeType: String) -> Unit,
    onRemoveRecent: (url: String) -> Unit,
    onClearRecent: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = XPlayThemeValues.tokens.accent
    val clipboard = LocalClipboardManager.current
    var urlInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    fun submitUrl(raw: String) {
        val trimmed = raw.trim()
        if (!isValidStreamUrl(trimmed)) {
            errorText = "Enter a valid http:// or https:// video or .m3u8 URL."
            return
        }
        errorText = null
        onPlayStream(trimmed, deriveStreamTitle(trimmed), deriveStreamMimeType(trimmed))
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Top bar matching 13_network_stream_flat.png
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
                text = "Network & Stream",
                color = PrimaryWhite,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp),
            )
            IconButton(
                onClick = {
                    errorText = null
                    urlInput = ""
                },
            ) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = "Clear input and reset",
                    tint = PrimaryWhite,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        ) {
            // Stream URL section
            item(key = "stream_url_header") {
                Text(
                    text = "Stream URL",
                    color = PrimaryWhite,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            item(key = "stream_url_card") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MatteSurface)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Flat borderless #09090B URL field with 1-tap clipboard Paste button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF09090B))
                            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            if (urlInput.isEmpty()) {
                                Text(
                                    text = "Paste .m3u8 or direct video link",
                                    color = TextMuted,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = urlInput,
                                onValueChange = {
                                    urlInput = it
                                    if (errorText != null) errorText = null
                                },
                                singleLine = true,
                                cursorBrush = SolidColor(accent),
                                textStyle = TextStyle(
                                    color = PrimaryWhite,
                                    fontSize = 14.sp,
                                    fontFamily = InterFontFamily,
                                ),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Uri,
                                    imeAction = ImeAction.Go,
                                ),
                                keyboardActions = KeyboardActions(
                                    onGo = { submitUrl(urlInput) },
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                            )
                        }
                        IconButton(
                            onClick = {
                                val pasted = clipboard.getText()?.text?.trim().orEmpty()
                                if (pasted.isNotEmpty()) {
                                    urlInput = pasted
                                    errorText = null
                                }
                            },
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentPaste,
                                contentDescription = "Paste stream URL from clipboard",
                                tint = TextSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    if (errorText != null) {
                        Text(
                            text = errorText.orEmpty(),
                            color = accent,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }

                    // Full-width flat solid active-accent Play Stream pill
                    Button(
                        onClick = { submitUrl(urlInput) },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent,
                            contentColor = PrimaryWhite,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                    ) {
                        Text(
                            text = "Play Stream",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            item(key = "recent_streams_header") {
                Spacer(modifier = Modifier.height(28.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Recent Streams",
                        color = PrimaryWhite,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (recentStreams.isNotEmpty()) {
                        TextButton(onClick = onClearRecent) {
                            Text(
                                text = "Clear",
                                color = TextSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (recentStreams.isEmpty()) {
                item(key = "recent_streams_empty") {
                    Text(
                        text = "No recent streams yet",
                        color = TextMuted,
                        fontSize = 13.5.sp,
                        modifier = Modifier.padding(vertical = 18.dp),
                    )
                }
            } else {
                items(
                    items = recentStreams,
                    key = { it.url },
                ) { entry ->
                    RecentStreamRow(
                        entry = entry,
                        onPlay = { submitUrl(entry.url) },
                        onRemove = { onRemoveRecent(entry.url) },
                    )
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MatteHairline,
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentStreamRow(
    entry: RecentStreamEntry,
    onPlay: () -> Unit,
    onRemove: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interaction, pressedScale = 0.99f)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onPlay,
            )
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.PlayCircleOutline,
            contentDescription = "Play stream",
            tint = TextSecondary,
            modifier = Modifier.size(26.dp),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.title,
                color = PrimaryWhite,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = entry.formatTag,
                color = TextMuted,
                fontSize = 12.sp,
                maxLines = 1,
            )
        }
        IconButton(
            onClick = onRemove,
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = "Remove from recent streams",
                tint = TextMuted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
