package com.xplay.media.ui.player

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xplay.media.data.model.MediaFormatters
import com.xplay.media.ui.theme.PrimaryWhite
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

private const val SCRUB_THUMB_WIDTH = 320
private const val SCRUB_THUMB_HEIGHT = 180
private const val SCRUB_CACHE_MAX_ITEMS = 20

/**
 * Returns true if the URI points to a remote HTTP/HTTPS stream where
 * local [MediaMetadataRetriever] scrubbing should be skipped.
 */
fun isNetworkStreamUri(uriString: String): Boolean {
    val lower = uriString.trim().lowercase()
    return lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("smb://")
}

/**
 * Reusable background thumbnail extractor for live seek-bar scrubbing.
 * Keeps a single [MediaMetadataRetriever] opened on [Dispatchers.IO] and caches
 * up to 20 scaled 320×180 frames bucketed to 1s (short clips) or 2s (long videos).
 */
class VideoScrubThumbnailExtractor(
    context: Context,
    private val uriString: String,
    durationMs: Long,
) {
    private val appContext = context.applicationContext
    val isNetworkStream: Boolean = isNetworkStreamUri(uriString)
    private val bucketStepMs: Long = if (durationMs > 15L * 60L * 1000L) 2_000L else 1_000L

    private val mutex = Mutex()
    private val released = AtomicBoolean(false)
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var retriever: MediaMetadataRetriever? = null
    private var openFailed: Boolean = false

    private val cache = object : LruCache<Long, Bitmap>(SCRUB_CACHE_MAX_ITEMS) {}

    suspend fun getThumbnail(positionMs: Long): Bitmap? {
        if (isNetworkStream || released.get()) return null
        val bucketKey = (positionMs.coerceAtLeast(0L) / bucketStepMs) * bucketStepMs
        cache.get(bucketKey)?.let { return it }

        return withContext(Dispatchers.IO) {
            mutex.withLock {
                if (released.get()) return@withLock null
                cache.get(bucketKey)?.let { return@withLock it }
                val activeRetriever = ensureRetrieverLocked() ?: return@withLock null
                val timeUs = bucketKey * 1_000L
                val frame = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                        activeRetriever.getScaledFrameAtTime(
                            timeUs,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                            SCRUB_THUMB_WIDTH,
                            SCRUB_THUMB_HEIGHT,
                        )
                    } else {
                        val raw = activeRetriever.getFrameAtTime(
                            timeUs,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        ) ?: return@runCatching null
                        if (raw.width > SCRUB_THUMB_WIDTH || raw.height > SCRUB_THUMB_HEIGHT) {
                            val ratio = minOf(
                                SCRUB_THUMB_WIDTH.toFloat() / raw.width.toFloat(),
                                SCRUB_THUMB_HEIGHT.toFloat() / raw.height.toFloat(),
                            )
                            val targetW = (raw.width * ratio).toInt().coerceAtLeast(1)
                            val targetH = (raw.height * ratio).toInt().coerceAtLeast(1)
                            Bitmap.createScaledBitmap(raw, targetW, targetH, true).also { scaled ->
                                if (scaled !== raw) raw.recycle()
                            }
                        } else {
                            raw
                        }
                    }
                }.getOrNull()

                if (frame != null && !released.get()) {
                    cache.put(bucketKey, frame)
                }
                frame
            }
        }
    }

    private fun ensureRetrieverLocked(): MediaMetadataRetriever? {
        if (openFailed || released.get()) return null
        retriever?.let { return it }
        return runCatching {
            MediaMetadataRetriever().apply {
                setDataSource(appContext, Uri.parse(uriString))
            }
        }.onFailure {
            openFailed = true
        }.getOrNull().also { created ->
            retriever = created
        }
    }

    /**
     * Evicts cached bitmaps immediately and releases the underlying [MediaMetadataRetriever]
     * off the main thread. Safe to call multiple times.
     */
    fun release() {
        if (!released.compareAndSet(false, true)) return
        cache.evictAll()
        cleanupScope.launch {
            mutex.withLock {
                val r = retriever
                retriever = null
                runCatching { r?.release() }
            }
            cleanupScope.cancel()
        }
    }
}

/**
 * Isolated state holder read ONLY inside the leaf [VideoScrubPreviewOverlay] composable
 * so rapid scrubbing and frame updates never recompose [androidx.media3.ui.PlayerView].
 */
@Stable
class ScrubPreviewState {
    var isVisible by mutableStateOf(false)
    var positionMs by mutableLongStateOf(0L)
    var fraction by mutableFloatStateOf(0f)
    var thumbnail by mutableStateOf<Bitmap?>(null)
    var isNetworkStream by mutableStateOf(false)
}

/**
 * Floating 16:9 scrub-preview card (or compact timestamp-only pill for HTTP/HTTPS streams)
 * positioned above the seek bar thumb and clamped cleanly within horizontal screen bounds.
 */
@Composable
fun VideoScrubPreviewOverlay(
    state: ScrubPreviewState,
    modifier: Modifier = Modifier,
) {
    val visible = state.isVisible
    val previewAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
        label = "scrubPreviewAlpha",
    )
    if (!visible && previewAlpha <= 0.01f) return

    val timestampText = MediaFormatters.formatTimestamp(state.positionMs.coerceAtLeast(0L))
    val thumb = state.thumbnail
    val showFrameCard = !state.isNetworkStream && thumb != null

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = previewAlpha },
    ) {
        val edgeMargin = 8.dp
        val cardWidth = if (showFrameCard) 156.dp else 76.dp
        val usableWidth = (maxWidth - cardWidth - edgeMargin * 2).coerceAtLeast(0.dp)
        val rawCenter = maxWidth * state.fraction.coerceIn(0f, 1f)
        val clampedX = (rawCenter - cardWidth / 2).coerceIn(edgeMargin, edgeMargin + usableWidth)

        if (showFrameCard && thumb != null) {
            Box(
                modifier = Modifier
                    .offset(x = clampedX)
                    .width(cardWidth)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF141418))
                    .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(10.dp)),
            ) {
                Image(
                    bitmap = thumb.asImageBitmap(),
                    contentDescription = "Scrub preview at $timestampText",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 5.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xCC09090B))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = timestampText,
                        color = PrimaryWhite,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .offset(x = clampedX)
                    .width(cardWidth)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF141418))
                    .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = timestampText,
                    color = PrimaryWhite,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}
