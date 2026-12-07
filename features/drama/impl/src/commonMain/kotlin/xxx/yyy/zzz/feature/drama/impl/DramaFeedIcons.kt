package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import xxx.yyy.zzz.core.ui.DramaColors
import kotlin.math.roundToInt

private const val RAIL_ICON_BOX_DP = 26
private const val DOUBLE_TAP_HEART_SIZE_DP = 64
private const val DOUBLE_TAP_HEART_START_SCALE = 0.65f
private const val DOUBLE_TAP_HEART_PEAK_SCALE = 1.25f
private const val DOUBLE_TAP_HEART_EXPAND_MS = 160
private const val DOUBLE_TAP_HEART_SETTLE_MS = 110
private const val DOUBLE_TAP_HEART_HOLD_MS = 120L
private const val DOUBLE_TAP_HEART_FADE_MS = 180
private const val STROKE_WIDTH_DP = 2.0f
private const val HALO_STROKE_WIDTH_DP = 3.2f
private const val HALO_ALPHA = 0.38f
private const val LINE_START_X = 0.32f
private const val LINE_TOP_Y = 0.39f
private const val LINE_TOP_END_X = 0.68f
private const val LINE_BOTTOM_Y = 0.52f
private const val LINE_BOTTOM_END_X = 0.56f
private const val STAR_OUTER_POINTS = 5
private const val STAR_HALF_TURN_RADIANS = kotlin.math.PI / 5.0
private const val STAR_START_ANGLE = -kotlin.math.PI / 2.0
private const val STAR_OUTER_RATIO = 0.42f
private const val STAR_INNER_RATIO = 0.20f

/**
 * 右侧操作栏统一矢量图标类型，替代跨平台样式不一致的系统 Emoji。
 */
internal enum class DramaRailIconType {
    FOLLOW,
    LIKE,
    COMMENT,
    SHARE,
}

/**
 * 统一单色矢量操作图标：双端采用同一套路径与圆角描边规范，并叠加轻微深色轮廓保证亮背景可见性。
 */
@Composable
internal fun DramaRailVectorIcon(
    type: DramaRailIconType,
    modifier: Modifier = Modifier,
    isActive: Boolean = false,
) {
    Canvas(modifier = modifier.size(RAIL_ICON_BOX_DP.dp)) {
        val strokePx = STROKE_WIDTH_DP.dp.toPx()
        val haloPx = HALO_STROKE_WIDTH_DP.dp.toPx()
        val fgColor = if (isActive) DramaColors.AccentBrand else DramaColors.TextPrimary
        val haloColor = Color.Black.copy(alpha = HALO_ALPHA)
        when (type) {
            DramaRailIconType.FOLLOW -> drawFollowStar(isActive, fgColor, haloColor, strokePx, haloPx)
            DramaRailIconType.LIKE -> drawHeart(isActive, fgColor, haloColor, strokePx, haloPx)
            DramaRailIconType.COMMENT -> drawCommentBubble(fgColor, haloColor, strokePx, haloPx)
            DramaRailIconType.SHARE -> drawShareArrow(fgColor, haloColor, strokePx, haloPx)
        }
    }
}

private fun DrawScope.drawFollowStar(
    filled: Boolean,
    fgColor: Color,
    haloColor: Color,
    strokePx: Float,
    haloPx: Float,
) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val outerRadius = size.minDimension * STAR_OUTER_RATIO
    val innerRadius = size.minDimension * STAR_INNER_RATIO
    val star =
        Path().apply {
            for (step in 0 until STAR_OUTER_POINTS * 2) {
                val radius = if (step % 2 == 0) outerRadius else innerRadius
                val angle = STAR_START_ANGLE + step * STAR_HALF_TURN_RADIANS
                val px = cx + (radius * kotlin.math.cos(angle)).toFloat()
                val py = cy + (radius * kotlin.math.sin(angle)).toFloat()
                if (step == 0) moveTo(px, py) else lineTo(px, py)
            }
            close()
        }
    drawPath(path = star, color = haloColor, style = Stroke(width = haloPx, join = StrokeJoin.Round))
    if (filled) {
        drawPath(path = star, color = fgColor, style = Fill)
    } else {
        drawPath(
            path = star,
            color = fgColor,
            style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

private fun DrawScope.drawHeart(
    filled: Boolean,
    fgColor: Color,
    haloColor: Color,
    strokePx: Float,
    haloPx: Float,
) {
    val w = size.width
    val h = size.height
    val path =
        Path().apply {
            moveTo(w * 0.50f, h * 0.85f)
            cubicTo(w * 0.12f, h * 0.62f, w * 0.08f, h * 0.34f, w * 0.24f, h * 0.21f)
            cubicTo(w * 0.35f, h * 0.13f, w * 0.47f, h * 0.19f, w * 0.50f, h * 0.30f)
            cubicTo(w * 0.53f, h * 0.19f, w * 0.65f, h * 0.13f, w * 0.76f, h * 0.21f)
            cubicTo(w * 0.92f, h * 0.34f, w * 0.88f, h * 0.62f, w * 0.50f, h * 0.85f)
            close()
        }
    drawPath(path = path, color = haloColor, style = Stroke(width = haloPx, join = StrokeJoin.Round))
    if (filled) {
        drawPath(path = path, color = fgColor, style = Fill)
    } else {
        drawPath(
            path = path,
            color = fgColor,
            style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

private fun DrawScope.drawCommentBubble(
    fgColor: Color,
    haloColor: Color,
    strokePx: Float,
    haloPx: Float,
) {
    val w = size.width
    val h = size.height
    val bubble =
        Path().apply {
            moveTo(w * 0.22f, h * 0.18f)
            lineTo(w * 0.78f, h * 0.18f)
            quadraticTo(w * 0.88f, h * 0.18f, w * 0.88f, h * 0.29f)
            lineTo(w * 0.88f, h * 0.61f)
            quadraticTo(w * 0.88f, h * 0.72f, w * 0.78f, h * 0.72f)
            lineTo(w * 0.42f, h * 0.72f)
            lineTo(w * 0.23f, h * 0.85f)
            lineTo(w * 0.26f, h * 0.72f)
            lineTo(w * 0.22f, h * 0.72f)
            quadraticTo(w * 0.12f, h * 0.72f, w * 0.12f, h * 0.61f)
            lineTo(w * 0.12f, h * 0.29f)
            quadraticTo(w * 0.12f, h * 0.18f, w * 0.22f, h * 0.18f)
            close()
        }
    drawPath(path = bubble, color = haloColor, style = Stroke(width = haloPx, join = StrokeJoin.Round))
    drawPath(
        path = bubble,
        color = fgColor,
        style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    drawLine(
        color = fgColor,
        start = Offset(w * LINE_START_X, h * LINE_TOP_Y),
        end = Offset(w * LINE_TOP_END_X, h * LINE_TOP_Y),
        strokeWidth = strokePx,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = fgColor,
        start = Offset(w * LINE_START_X, h * LINE_BOTTOM_Y),
        end = Offset(w * LINE_BOTTOM_END_X, h * LINE_BOTTOM_Y),
        strokeWidth = strokePx,
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawShareArrow(
    fgColor: Color,
    haloColor: Color,
    strokePx: Float,
    haloPx: Float,
) {
    val w = size.width
    val h = size.height
    val arrow =
        Path().apply {
            moveTo(w * 0.16f, h * 0.76f)
            quadraticTo(w * 0.22f, h * 0.42f, w * 0.62f, h * 0.42f)
            lineTo(w * 0.82f, h * 0.42f)
            moveTo(w * 0.61f, h * 0.23f)
            lineTo(w * 0.83f, h * 0.42f)
            lineTo(w * 0.61f, h * 0.61f)
        }
    drawPath(
        path = arrow,
        color = haloColor,
        style = Stroke(width = haloPx, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    drawPath(
        path = arrow,
        color = fgColor,
        style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}

/**
 * 双击点赞坐标处的红心弹跳消散动效，复用心形矢量图标与统一状态回调封装。
 */
@Composable
internal fun DramaDoubleTapHeartBurst(
    burstSeq: Long,
    position: Offset,
    onFinish: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestOnFinish by rememberUpdatedState(onFinish)
    val scale = remember(burstSeq) { Animatable(DOUBLE_TAP_HEART_START_SCALE) }
    val alpha = remember(burstSeq) { Animatable(1f) }
    val heartHalfPx = with(LocalDensity.current) { (DOUBLE_TAP_HEART_SIZE_DP.dp / 2).toPx() }

    LaunchedEffect(burstSeq) {
        val expandJob =
            launch {
                scale.animateTo(DOUBLE_TAP_HEART_PEAK_SCALE, tween(durationMillis = DOUBLE_TAP_HEART_EXPAND_MS))
                scale.animateTo(1f, tween(durationMillis = DOUBLE_TAP_HEART_SETTLE_MS))
            }
        delay(DOUBLE_TAP_HEART_HOLD_MS)
        alpha.animateTo(0f, tween(durationMillis = DOUBLE_TAP_HEART_FADE_MS))
        expandJob.join()
        latestOnFinish(burstSeq)
    }

    Box(
        modifier =
            modifier
                .offset {
                    IntOffset(
                        x = (position.x - heartHalfPx).roundToInt(),
                        y = (position.y - heartHalfPx).roundToInt(),
                    )
                }.size(DOUBLE_TAP_HEART_SIZE_DP.dp)
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                    this.alpha = alpha.value
                }.testTag("drama_double_tap_heart"),
        contentAlignment = Alignment.Center,
    ) {
        DramaRailVectorIcon(
            type = DramaRailIconType.LIKE,
            isActive = true,
            modifier = Modifier.size(DOUBLE_TAP_HEART_SIZE_DP.dp),
        )
    }
}
