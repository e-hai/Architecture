package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import xxx.yyy.zzz.core.ui.DramaColors

private const val RAIL_ICON_BOX_DP = 26
private const val STROKE_WIDTH_DP = 2.0f
private const val HALO_STROKE_WIDTH_DP = 3.2f
private const val HALO_ALPHA = 0.38f
private const val LINE_START_X = 0.32f
private const val LINE_TOP_Y = 0.39f
private const val LINE_TOP_END_X = 0.68f
private const val LINE_BOTTOM_Y = 0.52f
private const val LINE_BOTTOM_END_X = 0.56f

/**
 * 右侧操作栏统一矢量图标类型，替代跨平台样式不一致的系统 Emoji。
 */
internal enum class DramaRailIconType {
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
            DramaRailIconType.LIKE -> drawHeart(isActive, fgColor, haloColor, strokePx, haloPx)
            DramaRailIconType.COMMENT -> drawCommentBubble(fgColor, haloColor, strokePx, haloPx)
            DramaRailIconType.SHARE -> drawShareArrow(fgColor, haloColor, strokePx, haloPx)
        }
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
