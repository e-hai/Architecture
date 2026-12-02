package xxx.yyy.zzz.core.video

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import xxx.yyy.zzz.core.ui.DramaColors
import xxx.yyy.zzz.core.ui.DramaShapes
import xxx.yyy.zzz.core.ui.DramaSpacing
import xxx.yyy.zzz.core.ui.DramaStrokes
import xxx.yyy.zzz.core.ui.DramaTypeTokens
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private const val DEFAULT_MICRO_BAR_HEIGHT_DP = 2
private const val DRAGGING_MICRO_BAR_HEIGHT_DP = 6
private const val SCRUB_THUMB_SIZE_DP = 12
private const val SCRUB_BUBBLE_VERTICAL_PADDING_DP = 2
private const val SCRUB_BUBBLE_ESTIMATED_WIDTH_DP = 96
private const val PROGRESS_FULL_PERCENT = 1.0f
private const val MICRO_BAR_TRACK_ALPHA = 0.25f
private const val MICRO_BAR_BUFFER_ALPHA = 0.45f
private const val MICRO_BAR_FILL_ALPHA = 0.95f
private const val SECONDS_PER_MINUTE = 60L
private const val MILLIS_PER_SECOND = 1000L
private const val TWO_DIGITS_PAD_LENGTH = 2

/**
 * 将播放毫秒数格式化为 `MM:SS`（例如 `5000ms -> "00:05"`、`435000ms -> "07:15"`）。
 */
fun formatDramaTimestamp(positionMs: Long): String {
    val totalSeconds = (positionMs.coerceAtLeast(0L)) / MILLIS_PER_SECOND
    val minutes = totalSeconds / SECONDS_PER_MINUTE
    val seconds = totalSeconds % SECONDS_PER_MINUTE
    return "${minutes.toString().padStart(TWO_DIGITS_PAD_LENGTH, '0')}:" +
        seconds.toString().padStart(TWO_DIGITS_PAD_LENGTH, '0')
}

/**
 * 根据水平触摸坐标与轨道宽度线性换算并夹紧目标 Seek 毫秒位置。
 */
fun calculateScrubPositionMs(
    touchX: Float,
    widthPx: Float,
    durationMs: Long,
): Long {
    if (durationMs <= 0L || widthPx <= 0f) return 0L
    val ratio = (touchX / widthPx).coerceIn(0f, PROGRESS_FULL_PERCENT)
    return (ratio.toDouble() * durationMs.toDouble()).roundToLong().coerceIn(0L, durationMs)
}

/**
 * 跨平台短剧底部微型可拖拽进度条组件（纯 `commonMain` 手势驱动，保持 `48.dp` 触控热区与底部 `2.dp` 极简线）。
 * 水平拖拽期间实时触发 [onScrubChange] 预览目标画面而不写断点；垂直手势自动让渡给外层 `VerticalPager`；松手回调 [onScrubEnd]。
 */
@Suppress("LongParameterList")
@Composable
fun DramaFeedMicroProgressBar(
    positionMs: Long,
    bufferedMs: Long,
    durationMs: Long,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
    instanceKey: String = "default",
    onScrubStart: () -> Unit = {},
    onScrubChange: (Long) -> Unit = {},
    onScrubEnd: (Long) -> Unit = onSeekTo,
) {
    val safeDuration = durationMs.coerceAtLeast(0L)
    var isDragging by remember(instanceKey) { mutableStateOf(false) }
    var dragPositionMs by remember(instanceKey) { mutableLongStateOf(0L) }
    var touchXPx by remember(instanceKey) { mutableIntStateOf(0) }
    var barWidthPx by remember(instanceKey) { mutableIntStateOf(0) }

    val latestDurationMs by rememberUpdatedState(safeDuration)
    val latestOnScrubStart by rememberUpdatedState(onScrubStart)
    val latestOnScrubChange by rememberUpdatedState(onScrubChange)
    val latestOnScrubEnd by rememberUpdatedState(onScrubEnd)

    DisposableEffect(instanceKey, onSeekTo) {
        DramaFeedPlayerRegistry.registerSeekListener(instanceKey, onSeekTo)
        onDispose {
            DramaFeedPlayerRegistry.unregisterSeekListener(instanceKey)
        }
    }

    val displayedMs = if (isDragging) dragPositionMs else positionMs.coerceAtLeast(0L)

    BoxWithConstraints(
        modifier =
            modifier
                .onSizeChanged { barWidthPx = it.width }
                .pointerInput(instanceKey) {
                    detectHorizontalScrubGesture(
                        resolveDurationMs = { latestDurationMs },
                        resolveWidthPx = { size.width.toFloat().takeIf { it > 0f } ?: barWidthPx.toFloat() },
                        onStart = {
                            isDragging = true
                            latestOnScrubStart()
                        },
                        onMove = { posX, targetMs ->
                            touchXPx = posX.roundToInt()
                            dragPositionMs = targetMs
                            latestOnScrubChange(targetMs)
                        },
                        onFinish = { finalMs ->
                            isDragging = false
                            latestOnScrubEnd(finalMs)
                        },
                        onCancel = { isDragging = false },
                    )
                },
    ) {
        if (isDragging && safeDuration > 0L) {
            ScrubTimeBubble(
                displayedMs = displayedMs,
                durationMs = safeDuration,
                touchXPx = touchXPx,
                maxWidthPx = with(LocalDensity.current) { maxWidth.toPx() },
                modifier = Modifier.align(Alignment.TopStart),
            )
        }

        MicroProgressTrack(
            positionMs = displayedMs,
            bufferedMs = bufferedMs,
            durationMs = safeDuration,
            isDragging = isDragging,
            modifier = Modifier.align(Alignment.BottomStart),
        )
    }
}

@Composable
private fun ScrubTimeBubble(
    displayedMs: Long,
    durationMs: Long,
    touchXPx: Int,
    maxWidthPx: Float,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val marginPx = with(density) { DramaSpacing.Lg.toPx() }
    val defaultBubbleWidthPx = with(density) { SCRUB_BUBBLE_ESTIMATED_WIDTH_DP.dp.toPx() }
    var bubbleWidthPx by remember { mutableIntStateOf(defaultBubbleWidthPx.roundToInt()) }
    val halfWidth = bubbleWidthPx / 2f
    val maxLeft = (maxWidthPx - marginPx - bubbleWidthPx).coerceAtLeast(marginPx)
    val offsetXPx = (touchXPx - halfWidth).coerceIn(marginPx, maxLeft).roundToInt()

    Surface(
        color = DramaColors.PanelSurfaceTranslucent,
        shape = DramaShapes.Pill,
        border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
        modifier =
            modifier
                .onSizeChanged { if (it.width > 0) bubbleWidthPx = it.width }
                .offset { IntOffset(x = offsetXPx, y = 0) }
                .testTag("drama_scrub_time_bubble"),
    ) {
        Text(
            text = "${formatDramaTimestamp(displayedMs)} / ${formatDramaTimestamp(durationMs)}",
            color = DramaColors.TextPrimary,
            fontSize = DramaTypeTokens.ChipSize,
            fontWeight = FontWeight.SemiBold,
            modifier =
                Modifier.padding(
                    horizontal = DramaSpacing.Md,
                    vertical = SCRUB_BUBBLE_VERTICAL_PADDING_DP.dp,
                ),
        )
    }
}

@Composable
private fun MicroProgressTrack(
    positionMs: Long,
    bufferedMs: Long,
    durationMs: Long,
    isDragging: Boolean,
    modifier: Modifier = Modifier,
) {
    val safeDuration = durationMs.coerceAtLeast(1L).toFloat()
    val progressRatio = (positionMs.toFloat() / safeDuration).coerceIn(0f, PROGRESS_FULL_PERCENT)
    val bufferRatio = (bufferedMs.toFloat() / safeDuration).coerceIn(0f, PROGRESS_FULL_PERCENT)
    val trackHeight = if (isDragging) DRAGGING_MICRO_BAR_HEIGHT_DP.dp else DEFAULT_MICRO_BAR_HEIGHT_DP.dp

    BoxWithConstraints(
        modifier =
            modifier
                .fillMaxWidth()
                .height(if (isDragging) SCRUB_THUMB_SIZE_DP.dp else DEFAULT_MICRO_BAR_HEIGHT_DP.dp)
                .testTag("drama_micro_bar_fallback"),
        contentAlignment = Alignment.BottomStart,
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(trackHeight)
                    .background(Color.White.copy(alpha = MICRO_BAR_TRACK_ALPHA)),
        )
        Box(
            modifier =
                Modifier
                    .width(maxWidth * bufferRatio)
                    .height(trackHeight)
                    .background(Color.White.copy(alpha = MICRO_BAR_BUFFER_ALPHA)),
        )
        Box(
            modifier =
                Modifier
                    .width(maxWidth * progressRatio)
                    .height(trackHeight)
                    .background(Color.White.copy(alpha = MICRO_BAR_FILL_ALPHA)),
        )
        if (isDragging) {
            val thumbSize = SCRUB_THUMB_SIZE_DP.dp
            val thumbOffsetX = ((maxWidth - thumbSize) * progressRatio).coerceIn(0.dp, (maxWidth - thumbSize).coerceAtLeast(0.dp))
            Box(
                modifier =
                    Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = thumbOffsetX)
                        .size(thumbSize)
                        .background(DramaColors.TextPrimary, DramaShapes.Pill),
            )
        }
    }
}

@Suppress("LongParameterList", "CyclomaticComplexMethod")
private suspend fun PointerInputScope.detectHorizontalScrubGesture(
    resolveDurationMs: () -> Long,
    resolveWidthPx: () -> Float,
    onStart: () -> Unit,
    onMove: (Float, Long) -> Unit,
    onFinish: (Long) -> Unit,
    onCancel: () -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = true)
        val durationMs = resolveDurationMs()
        if (durationMs <= 0L) return@awaitEachGesture

        val widthPx = resolveWidthPx()
        val touchSlop = viewConfiguration.touchSlop
        var startedDrag = false
        var decidedVertical = false
        var finished = false
        var lastX = down.position.x

        while (!finished && !decidedVertical) {
            val event = awaitPointerEvent(PointerEventPass.Main)
            val active = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
            if (active == null || event.changes.count { it.pressed } > 1) {
                if (startedDrag) onFinish(calculateScrubPositionMs(lastX, widthPx, durationMs)) else onCancel()
                finished = true
            } else {
                lastX = active.position.x
                val totalDx = abs(active.position.x - down.position.x)
                val totalDy = abs(active.position.y - down.position.y)

                if (!startedDrag && totalDy > touchSlop && totalDy > totalDx) {
                    // 垂直滑动优先让渡给外层 VerticalPager，不消费事件
                    decidedVertical = true
                } else if (!startedDrag && totalDx > touchSlop && totalDx >= totalDy) {
                    startedDrag = true
                    down.consume()
                    active.consume()
                    onStart()
                    onMove(lastX, calculateScrubPositionMs(lastX, widthPx, durationMs))
                } else if (!active.pressed) {
                    active.consume()
                    val tapMs = calculateScrubPositionMs(lastX, widthPx, durationMs)
                    if (!startedDrag) onStart()
                    onFinish(tapMs)
                    finished = true
                } else if (startedDrag && active.positionChange() != Offset.Zero) {
                    active.consume()
                    onMove(lastX, calculateScrubPositionMs(lastX, widthPx, durationMs))
                }
            }
        }
    }
}
