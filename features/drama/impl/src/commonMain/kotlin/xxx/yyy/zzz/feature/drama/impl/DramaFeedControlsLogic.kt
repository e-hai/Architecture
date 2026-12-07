package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import xxx.yyy.zzz.core.ui.DramaMotion

internal const val DEFAULT_CONTROLS_AUTO_HIDE_DELAY_MS: Long = 3_000L
internal const val CONTROLS_FADE_DURATION_MS: Int = DramaMotion.DURATION_STANDARD_MS
internal const val MIN_INTERACTIVE_TARGET_DP: Int = 48
internal const val DOUBLE_TAP_TIMEOUT_MS: Long = 280L
internal const val LONG_PRESS_TIMEOUT_MS: Long = 400L

/**
 * 纯点击后的交互分发判定结果。
 */
internal enum class DramaTapResolution {
    NONE,
    SCHEDULE_SINGLE_TAP,
    DOUBLE_TAP,
}

private data class SurfacePressOutcome(
    val releasedCleanly: Boolean,
    val releaseUptimeMs: Long,
    val maxDragDistancePx: Float,
    val consumedByOther: Boolean,
    val canceled: Boolean,
)

/**
 * 纯函数判断是否应启动或保持播放控件 3 秒自动隐藏倒计时。
 * 仅当控件当前可见、视频处于活跃播放态（非手动暂停、非完播停驻）、宿主允许播放且无遮挡浮层打开时返回 `true`。
 */
@Suppress("LongParameterList")
internal fun shouldAutoHideControls(
    controlsVisible: Boolean,
    isPlaying: Boolean,
    isManuallyPaused: Boolean,
    isCompleted: Boolean,
    isPlaybackAllowed: Boolean,
    hasBlockingModal: Boolean,
): Boolean =
    controlsVisible &&
        isPlaying &&
        !isManuallyPaused &&
        !isCompleted &&
        isPlaybackAllowed &&
        !hasBlockingModal

/**
 * 纯函数计算画面单击后的控件显隐目标态：
 * 手动暂停或已播完停驻时强制保持常驻可见（返回 `true`），其余场景在显隐间切换。
 */
internal fun resolveControlsVisibleOnTap(
    currentVisible: Boolean,
    isManuallyPaused: Boolean,
    isCompleted: Boolean,
): Boolean =
    if (isManuallyPaused || isCompleted) {
        true
    } else {
        !currentVisible
    }

/**
 * 纯函数判定手指抬起是否属于画面单击手势（而非拖动或被 `VerticalPager` 等父容器消费的滑动手势）。
 *
 * @param maxDragDistancePx 按压至抬起过程中的最大位移像素距离
 * @param touchSlopPx 系统最小滑动判定阈值
 * @param consumedByAncestorOrChild 是否已被祖先或子组件消费（如竖滑切集）
 * @param canceled 是否被系统或多指打断取消
 */
internal fun isPureTapRelease(
    maxDragDistancePx: Float,
    touchSlopPx: Float,
    consumedByAncestorOrChild: Boolean,
    canceled: Boolean = false,
): Boolean = !canceled && !consumedByAncestorOrChild && maxDragDistancePx <= touchSlopPx

/**
 * 纯函数根据上一次纯点击抬起时间与当前双击等待窗口，决定本次点击应当分发双击还是延迟单击。
 */
internal fun resolvePureTapAction(
    pendingSingleTapActive: Boolean,
    lastTapReleaseUptimeMs: Long,
    currentDownUptimeMs: Long,
    doubleTapTimeoutMs: Long = DOUBLE_TAP_TIMEOUT_MS,
): DramaTapResolution {
    val deltaMs = currentDownUptimeMs - lastTapReleaseUptimeMs
    return if (pendingSingleTapActive && deltaMs in 0L..doubleTapTimeoutMs) {
        DramaTapResolution.DOUBLE_TAP
    } else {
        DramaTapResolution.SCHEDULE_SINGLE_TAP
    }
}

/**
 * 在背景层统一监听单击（切换控件显隐）、双击（幂等点赞）与长按（临时 `2.0x` 速播）：
 * 全程在 `PointerEventPass.Final` 读取而不主动 `consume()` 移动事件，确保外层 `VerticalPager` 竖滑切集 100% 优先响应。
 */
internal suspend fun PointerInputScope.detectDramaSurfaceGestures(
    onSingleTap: () -> Unit,
    onDoubleTap: (Offset) -> Unit,
    onLongPressStart: () -> Unit,
    onLongPressEnd: () -> Unit,
) {
    coroutineScope {
        val gestureScope = this
        var lastTapReleaseUptimeMs = Long.MIN_VALUE / 2
        var singleTapJob: Job? = null

        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = true)
            val touchSlop = viewConfiguration.touchSlop
            val tapResolution =
                resolvePureTapAction(
                    pendingSingleTapActive = singleTapJob?.isActive == true,
                    lastTapReleaseUptimeMs = lastTapReleaseUptimeMs,
                    currentDownUptimeMs = down.uptimeMillis,
                )
            if (tapResolution == DramaTapResolution.DOUBLE_TAP) {
                singleTapJob?.cancel()
                singleTapJob = null
            }

            val pressOutcome = awaitPressWithinLongPressWindow(down = down, touchSlop = touchSlop)
            if (pressOutcome == null) {
                singleTapJob?.cancel()
                singleTapJob = null
                lastTapReleaseUptimeMs = Long.MIN_VALUE / 2
                handleLongPressHold(
                    pointerId = down.id,
                    onLongPressStart = onLongPressStart,
                    onLongPressEnd = onLongPressEnd,
                )
            } else if (pressOutcome.releasedCleanly &&
                isPureTapRelease(
                    maxDragDistancePx = pressOutcome.maxDragDistancePx,
                    touchSlopPx = touchSlop,
                    consumedByAncestorOrChild = pressOutcome.consumedByOther,
                    canceled = pressOutcome.canceled,
                )
            ) {
                if (tapResolution == DramaTapResolution.DOUBLE_TAP) {
                    lastTapReleaseUptimeMs = Long.MIN_VALUE / 2
                    onDoubleTap(down.position)
                } else {
                    lastTapReleaseUptimeMs = pressOutcome.releaseUptimeMs
                    singleTapJob?.cancel()
                    singleTapJob =
                        gestureScope.launch {
                            delay(DOUBLE_TAP_TIMEOUT_MS)
                            onSingleTap()
                        }
                }
            }
        }
    }
}

private suspend fun AwaitPointerEventScope.awaitPressWithinLongPressWindow(
    down: PointerInputChange,
    touchSlop: Float,
): SurfacePressOutcome? =
    withTimeoutOrNull(LONG_PRESS_TIMEOUT_MS) {
        var maxDrag = 0f
        var consumedByOther = down.isConsumed
        var canceled = false
        var releasedCleanly = false
        var releaseUptimeMs = down.uptimeMillis
        var keepPolling = true

        while (keepPolling) {
            val event = awaitPointerEvent(PointerEventPass.Final)
            val activeChange = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
            if (activeChange == null || event.changes.count { it.pressed } > 1) {
                canceled = true
                keepPolling = false
            } else {
                releaseUptimeMs = activeChange.uptimeMillis
                maxDrag = maxOf(maxDrag, (activeChange.position - down.position).getDistance())
                consumedByOther = activeChange.isConsumed
                val exceededSlop = maxDrag > touchSlop
                releasedCleanly = !activeChange.pressed
                keepPolling = !releasedCleanly && !exceededSlop && !consumedByOther
            }
        }

        SurfacePressOutcome(
            releasedCleanly = releasedCleanly,
            releaseUptimeMs = releaseUptimeMs,
            maxDragDistancePx = maxDrag,
            consumedByOther = consumedByOther,
            canceled = canceled,
        )
    }

private suspend fun AwaitPointerEventScope.handleLongPressHold(
    pointerId: androidx.compose.ui.input.pointer.PointerId,
    onLongPressStart: () -> Unit,
    onLongPressEnd: () -> Unit,
) {
    onLongPressStart()
    try {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Final)
            val activeChange = event.changes.firstOrNull { it.id == pointerId } ?: event.changes.firstOrNull()
            if (activeChange == null || !activeChange.pressed) {
                break
            }
        }
    } finally {
        onLongPressEnd()
    }
}
