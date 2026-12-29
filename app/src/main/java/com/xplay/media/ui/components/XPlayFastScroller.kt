package com.xplay.media.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xplay.media.ui.theme.PrimaryWhite
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val FastScrollerHandleBg = Color(0xFF2A2D37)
private val FastScrollerBubbleBg = Color(0xFF23252E)
private val FastScrollerChevronTint = Color(0xFFE3E5EC)
private val FastScrollerHandleShape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp)
private val FastScrollerBubbleShape = RoundedCornerShape(50)

/**
 * Lightweight, thread-safe label formatters for [XPlayFastScroller] bubbles.
 */
object FastScrollerLabels {
    private val monthYearFormatter = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat =
            SimpleDateFormat("MMM yyyy", Locale.getDefault())
    }

    fun formatMonthYear(epochSec: Long): String? {
        if (epochSec <= 0L) return null
        return runCatching { monthYearFormatter.get()?.format(Date(epochSec * 1000L)) }.getOrNull()
    }

    fun formatMonthYearMs(epochMs: Long): String? {
        if (epochMs <= 0L) return null
        return runCatching { monthYearFormatter.get()?.format(Date(epochMs)) }.getOrNull()
    }

    fun firstLetter(text: String?): String? {
        val ch = text?.trim()?.firstOrNull { it.isLetterOrDigit() } ?: return null
        return ch.uppercaseChar().toString()
    }
}

/**
 * Files by Google–style interactive right-edge fast scroller for [LazyListState] media lists.
 * Completely hidden when the list fits on screen; auto-hides 1500ms after scrolling/dragging stops.
 */
@Composable
fun XPlayFastScroller(
    state: LazyListState,
    modifier: Modifier = Modifier,
    labelProvider: ((firstVisibleIndex: Int) -> String?)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val canScroll by remember(state) {
        derivedStateOf { state.canScrollForward || state.canScrollBackward }
    }
    val totalItems by remember(state) {
        derivedStateOf { state.layoutInfo.totalItemsCount }
    }
    val visibleItems by remember(state) {
        derivedStateOf { state.layoutInfo.visibleItemsInfo.size }
    }
    val firstVisibleIndex by remember(state) {
        derivedStateOf { state.firstVisibleItemIndex }
    }

    XPlayFastScrollerContainer(
        canScroll = canScroll,
        isScrollInProgress = state.isScrollInProgress,
        totalItemsCount = totalItems,
        visibleItemsCount = visibleItems,
        firstVisibleIndex = firstVisibleIndex,
        onScrollToIndex = { idx -> state.scrollToItem(idx) },
        labelProvider = labelProvider,
        modifier = modifier,
        content = content,
    )
}

/**
 * Files by Google–style interactive right-edge fast scroller for [LazyGridState] media grids.
 * Completely hidden when the grid fits on screen; auto-hides 1500ms after scrolling/dragging stops.
 */
@Composable
fun XPlayFastScroller(
    state: LazyGridState,
    modifier: Modifier = Modifier,
    labelProvider: ((firstVisibleIndex: Int) -> String?)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val canScroll by remember(state) {
        derivedStateOf { state.canScrollForward || state.canScrollBackward }
    }
    val totalItems by remember(state) {
        derivedStateOf { state.layoutInfo.totalItemsCount }
    }
    val visibleItems by remember(state) {
        derivedStateOf { state.layoutInfo.visibleItemsInfo.size }
    }
    val firstVisibleIndex by remember(state) {
        derivedStateOf { state.firstVisibleItemIndex }
    }

    XPlayFastScrollerContainer(
        canScroll = canScroll,
        isScrollInProgress = state.isScrollInProgress,
        totalItemsCount = totalItems,
        visibleItemsCount = visibleItems,
        firstVisibleIndex = firstVisibleIndex,
        onScrollToIndex = { idx -> state.scrollToItem(idx) },
        labelProvider = labelProvider,
        modifier = modifier,
        content = content,
    )
}

@Composable
private fun XPlayFastScrollerContainer(
    canScroll: Boolean,
    isScrollInProgress: Boolean,
    totalItemsCount: Int,
    visibleItemsCount: Int,
    firstVisibleIndex: Int,
    onScrollToIndex: suspend (Int) -> Unit,
    labelProvider: ((firstVisibleIndex: Int) -> String?)?,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var containerHeightPx by remember { mutableIntStateOf(0) }
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var isHandleVisible by remember { mutableStateOf(false) }

    val latestTotal by rememberUpdatedState(totalItemsCount)
    val latestVisible by rememberUpdatedState(visibleItemsCount)
    val latestOnScroll by rememberUpdatedState(onScrollToIndex)
    val latestLabelProvider by rememberUpdatedState(labelProvider)

    // Auto-show on scroll/drag; auto-hide 1500ms after both stop; always hidden when list fits.
    LaunchedEffect(canScroll, isScrollInProgress, isDragging) {
        if (!canScroll) {
            isHandleVisible = false
            isDragging = false
            return@LaunchedEffect
        }
        if (isScrollInProgress || isDragging) {
            isHandleVisible = true
        } else if (isHandleVisible) {
            delay(1500L)
            isHandleVisible = false
        }
    }

    val handleAlpha by animateFloatAsState(
        targetValue = if (canScroll && isHandleVisible) 1f else 0f,
        animationSpec = tween(durationMillis = if (isHandleVisible) 160 else 220),
        label = "fastScrollAlpha",
    )
    val hiddenOffsetPx = with(density) { 42.dp.toPx() }
    val handleSlidePx by animateFloatAsState(
        targetValue = if (canScroll && isHandleVisible) 0f else hiddenOffsetPx,
        animationSpec = tween(durationMillis = if (isHandleVisible) 180 else 220),
        label = "fastScrollSlide",
    )

    val verticalPaddingPx = with(density) { 12.dp.roundToPx() }
    val handleHeightPx = with(density) { 48.dp.roundToPx() }
    val maxScrollIndex = (totalItemsCount - visibleItemsCount).coerceAtLeast(1)
    val scrollFraction = (firstVisibleIndex.toFloat() / maxScrollIndex.toFloat()).coerceIn(0f, 1f)
    val activeFraction = if (isDragging) dragFraction else scrollFraction

    val usableTrackPx = (containerHeightPx - handleHeightPx - (verticalPaddingPx * 2)).coerceAtLeast(1)
    val thumbOffsetY = verticalPaddingPx + (activeFraction * usableTrackPx).roundToInt()
    val latestThumbOffsetY by rememberUpdatedState(thumbOffsetY)

    val bubbleLabel = remember(isDragging, firstVisibleIndex, dragFraction, totalItemsCount) {
        if (!isDragging) null else latestLabelProvider?.invoke(firstVisibleIndex)
    }

    Box(
        modifier = modifier.onSizeChanged { containerHeightPx = it.height },
    ) {
        content()

        if (canScroll && (isHandleVisible || handleAlpha > 0.01f)) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset { IntOffset(x = 0, y = thumbOffsetY) }
                    .graphicsLayer {
                        alpha = handleAlpha
                        translationX = handleSlidePx
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AnimatedVisibility(
                    visible = isDragging && !bubbleLabel.isNullOrBlank(),
                    enter = fadeIn(tween(110)),
                    exit = fadeOut(tween(90)),
                ) {
                    Box(
                        modifier = Modifier
                            .clip(FastScrollerBubbleShape)
                            .background(FastScrollerBubbleBg)
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = bubbleLabel.orEmpty(),
                            color = PrimaryWhite,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // 48.dp wide hit area surrounding the 34x48 docked half-pill handle
                Box(
                    modifier = Modifier
                        .width(48.dp)
                        .height(48.dp)
                        .pointerInput(canScroll, containerHeightPx) {
                            detectVerticalDragGestures(
                                onDragStart = {
                                    isDragging = true
                                    isHandleVisible = true
                                    val maxIdx = (latestTotal - latestVisible).coerceAtLeast(1)
                                    val track = (containerHeightPx - handleHeightPx - (verticalPaddingPx * 2))
                                        .coerceAtLeast(1)
                                    dragFraction = ((latestThumbOffsetY - verticalPaddingPx).toFloat() / track.toFloat())
                                        .coerceIn(0f, 1f)
                                    val target = (dragFraction * maxIdx).roundToInt()
                                        .coerceIn(0, (latestTotal - 1).coerceAtLeast(0))
                                    scope.launch { latestOnScroll(target) }
                                },
                                onDragEnd = { isDragging = false },
                                onDragCancel = { isDragging = false },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    val track = (containerHeightPx - handleHeightPx - (verticalPaddingPx * 2))
                                        .coerceAtLeast(1)
                                    val newFraction = (dragFraction + (dragAmount / track.toFloat()))
                                        .coerceIn(0f, 1f)
                                    dragFraction = newFraction
                                    val maxIdx = (latestTotal - latestVisible).coerceAtLeast(1)
                                    val target = (newFraction * maxIdx).roundToInt()
                                        .coerceIn(0, (latestTotal - 1).coerceAtLeast(0))
                                    scope.launch { latestOnScroll(target) }
                                },
                            )
                        },
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Box(
                        modifier = Modifier
                            .width(34.dp)
                            .height(48.dp)
                            .clip(FastScrollerHandleShape)
                            .background(FastScrollerHandleBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowUp,
                                contentDescription = "Scroll up",
                                tint = FastScrollerChevronTint,
                                modifier = Modifier
                                    .size(16.dp)
                                    .offset(y = 3.dp),
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Scroll down",
                                tint = FastScrollerChevronTint,
                                modifier = Modifier
                                    .size(16.dp)
                                    .offset(y = (-3).dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
