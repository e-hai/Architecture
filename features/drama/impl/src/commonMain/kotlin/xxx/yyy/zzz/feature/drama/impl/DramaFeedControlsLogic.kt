package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import xxx.yyy.zzz.core.ui.DramaMotion

internal const val DEFAULT_CONTROLS_AUTO_HIDE_DELAY_MS: Long = 3_000L
internal const val CONTROLS_FADE_DURATION_MS: Int = DramaMotion.DURATION_STANDARD_MS
internal const val MIN_INTERACTIVE_TARGET_DP: Int = 48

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
 * 在背景层监听画面纯点击以切换控件显隐：
 * 全程不主动 `consume()` 移动事件，保证外层 `VerticalPager` 竖滑切集手势 100% 优先响应。
 */
internal suspend fun PointerInputScope.detectDramaSurfaceTap(onTap: () -> Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = true)
        val touchSlop = viewConfiguration.touchSlop
        var maxDragDistancePx = 0f
        var consumedByOther = false
        var canceled = false
        var releasedCleanly = false

        while (!releasedCleanly && !canceled) {
            val event = awaitPointerEvent(PointerEventPass.Final)
            val activeChange = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
            if (activeChange == null || event.changes.count { it.pressed } > 1) {
                canceled = true
            } else {
                val dragDistance = (activeChange.position - down.position).getDistance()
                maxDragDistancePx = maxOf(maxDragDistancePx, dragDistance)
                if (activeChange.isConsumed) {
                    consumedByOther = true
                }
                if (!activeChange.pressed) {
                    releasedCleanly = true
                }
            }
        }

        if (releasedCleanly &&
            isPureTapRelease(
                maxDragDistancePx = maxDragDistancePx,
                touchSlopPx = touchSlop,
                consumedByAncestorOrChild = consumedByOther,
                canceled = canceled,
            )
        ) {
            onTap()
        }
    }
}
