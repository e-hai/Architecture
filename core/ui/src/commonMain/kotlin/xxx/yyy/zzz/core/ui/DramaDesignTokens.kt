package xxx.yyy.zzz.core.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val OVERLAY_GLASS_HEX = 0xFF121218
private const val PANEL_SURFACE_HEX = 0xFF181820
private const val CARD_SURFACE_HEX = 0xFF23232E
private const val CARD_ELEVATED_HEX = 0xFF2D2D3B
private const val ACCENT_BRAND_HEX = 0xFFE84D6F
private const val STATUS_CACHED_DOT_HEX = 0xFF63D49E
private const val STATUS_STREAMING_DOT_HEX = 0xFFA0A8BA
private const val STATUS_ERROR_HEX = 0xFFF0717E
private const val TEXT_PRIMARY_HEX = 0xFFFAFAFC

private const val OVERLAY_GLASS_ALPHA = 0.56f
private const val PANEL_SURFACE_ALPHA = 0.94f
private const val BORDER_HAIRLINE_ALPHA = 0.16f
private const val BORDER_SUBTLE_ALPHA = 0.10f
private const val ACCENT_TINT_ALPHA = 0.14f
private const val TEXT_SECONDARY_ALPHA = 0.76f
private const val TEXT_TERTIARY_ALPHA = 0.62f
private const val SHADOW_ALPHA = 0.58f
private const val SHADOW_OFFSET_Y = 1.5f
private const val SHADOW_BLUR_RADIUS = 5f
private const val STATUS_DOT_SIZE_DP = 5
private const val CHIP_HORIZONTAL_PADDING_DP = 10
private const val CHIP_VERTICAL_PADDING_DP = 6
private const val CHIP_DOT_GAP_DP = 5

/**
 * 短剧与深色沉浸式播放器共享色彩令牌：
 * 以中性深灰玻璃材质为基底，严格限制高饱和强调色，仅保留单一品牌强调色用于主突出控件。
 */
object DramaColors {
    val OverlayGlass: Color = Color(OVERLAY_GLASS_HEX)
    val OverlayGlassTranslucent: Color = OverlayGlass.copy(alpha = OVERLAY_GLASS_ALPHA)
    val PanelSurface: Color = Color(PANEL_SURFACE_HEX)
    val PanelSurfaceTranslucent: Color = PanelSurface.copy(alpha = PANEL_SURFACE_ALPHA)
    val CardSurface: Color = Color(CARD_SURFACE_HEX)
    val CardSurfaceElevated: Color = Color(CARD_ELEVATED_HEX)
    val BorderHairline: Color = Color.White.copy(alpha = BORDER_HAIRLINE_ALPHA)
    val BorderSubtle: Color = Color.White.copy(alpha = BORDER_SUBTLE_ALPHA)
    val AccentBrand: Color = Color(ACCENT_BRAND_HEX)
    val AccentSurfaceTint: Color = AccentBrand.copy(alpha = ACCENT_TINT_ALPHA)
    val StatusCachedDot: Color = Color(STATUS_CACHED_DOT_HEX)
    val StatusStreamingDot: Color = Color(STATUS_STREAMING_DOT_HEX)
    val StatusError: Color = Color(STATUS_ERROR_HEX)
    val TextPrimary: Color = Color(TEXT_PRIMARY_HEX)
    val TextSecondary: Color = Color.White.copy(alpha = TEXT_SECONDARY_ALPHA)
    val TextTertiary: Color = Color.White.copy(alpha = TEXT_TERTIARY_ALPHA)
}

/**
 * 统一 4dp 栅格间距刻度，辅以阶段 A 校验通过的防误触保护间距常量。
 */
object DramaSpacing {
    val Xs: Dp = 4.dp
    val Sm: Dp = 8.dp
    val Md: Dp = 12.dp
    val Lg: Dp = 16.dp
    val Xl: Dp = 24.dp

    /** 阶段 A 实测验证的选集栏与微进度条防误触上间隔。 */
    val ProgressTopGap: Dp = 10.dp

    /** 微进度条与底栏/底部安全区之间的防误触下间隔。 */
    val ProgressBottomGap: Dp = 8.dp
}

/**
 * 统一圆角尺度体系：浮动胶囊与主按钮统一 `Pill`，卡片/网格用 `Medium`，面板/浮窗用 `Large`。
 */
object DramaShapes {
    val Pill = CircleShape
    val Small = RoundedCornerShape(8.dp)
    val Medium = RoundedCornerShape(12.dp)
    val Large = RoundedCornerShape(16.dp)
}

/**
 * 统一描边与阴影高度规范：深色覆盖层统一细描边（Hairline），不叠加杂乱立体阴影。
 */
object DramaStrokes {
    val Hairline: Dp = 1.dp
    val Active: Dp = 1.5.dp
    val CardElevation: Dp = 0.dp
}

/**
 * 统一字号与排版层级：确保标题 > 简介/正文 > 辅助信息/角标，并复用单一投影规范。
 */
object DramaTypeTokens {
    val FeedTitleSize: TextUnit = 17.sp
    val FeedTitleLineHeight: TextUnit = 24.sp
    val SheetTitleSize: TextUnit = 17.sp
    val CardTitleSize: TextUnit = 14.sp
    val BodySize: TextUnit = 13.sp
    val BodyLineHeight: TextUnit = 19.sp
    val ChipSize: TextUnit = 12.sp
    val MicroBadgeSize: TextUnit = 10.sp
    val MicroBadgeLineHeight: TextUnit = 12.sp

    val TextShadow: Shadow =
        Shadow(
            color = Color.Black.copy(alpha = SHADOW_ALPHA),
            offset = Offset(0f, SHADOW_OFFSET_Y),
            blurRadius = SHADOW_BLUR_RADIUS,
        )
}

/**
 * 统一动效时长与缓动规格：所有显隐、浮窗弹出、切集与颜色微状态共用一套节奏。
 */
object DramaMotion {
    const val DURATION_FAST_MS: Int = 150
    const val DURATION_STANDARD_MS: Int = 240
    const val SCALE_ENTER: Float = 0.94f
    val Easing: Easing = FastOutSlowInEasing
    val StandardCurve: CubicBezierEasing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)
}

/**
 * 统一状态徽章语义：让集数、缓冲中、已缓存、加载、提示共用同一套家族语言。
 */
enum class DramaStatusTone {
    NEUTRAL,
    CACHED,
    STREAMING,
    ACCENT,
}

/**
 * 统一深色毛玻璃语义状态胶囊：采用全圆角与 `1dp` 细描边，以低饱和圆点区分状态而不滥用刺眼底色。
 */
@Composable
fun DramaStatusChip(
    label: String,
    tone: DramaStatusTone,
    modifier: Modifier = Modifier,
    showDot: Boolean = false,
) {
    val containerColor =
        when (tone) {
            DramaStatusTone.ACCENT -> DramaColors.AccentSurfaceTint
            else -> DramaColors.OverlayGlassTranslucent
        }
    val borderColor =
        when (tone) {
            DramaStatusTone.ACCENT -> DramaColors.AccentBrand.copy(alpha = 0.6f)
            else -> DramaColors.BorderHairline
        }
    val textColor =
        when (tone) {
            DramaStatusTone.NEUTRAL -> DramaColors.TextPrimary
            DramaStatusTone.CACHED -> DramaColors.TextPrimary
            DramaStatusTone.STREAMING -> DramaColors.TextSecondary
            DramaStatusTone.ACCENT -> DramaColors.AccentBrand
        }
    val dotColor =
        when (tone) {
            DramaStatusTone.CACHED -> DramaColors.StatusCachedDot
            DramaStatusTone.STREAMING -> DramaColors.StatusStreamingDot
            DramaStatusTone.ACCENT -> DramaColors.AccentBrand
            DramaStatusTone.NEUTRAL -> DramaColors.TextSecondary
        }

    Surface(
        color = containerColor,
        shape = DramaShapes.Pill,
        border = BorderStroke(DramaStrokes.Hairline, borderColor),
        modifier = modifier,
    ) {
        Row(
            modifier =
                Modifier.padding(
                    horizontal = CHIP_HORIZONTAL_PADDING_DP.dp,
                    vertical = CHIP_VERTICAL_PADDING_DP.dp,
                ),
            horizontalArrangement = Arrangement.spacedBy(CHIP_DOT_GAP_DP.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showDot) {
                Box(
                    modifier =
                        Modifier
                            .size(STATUS_DOT_SIZE_DP.dp)
                            .background(dotColor, DramaShapes.Pill),
                )
            }
            Text(
                text = label,
                color = textColor,
                fontSize = DramaTypeTokens.ChipSize,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
