package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import xxx.yyy.zzz.core.ui.DramaColors
import xxx.yyy.zzz.core.ui.DramaShapes
import xxx.yyy.zzz.core.ui.DramaSpacing
import xxx.yyy.zzz.core.ui.DramaStrokes
import xxx.yyy.zzz.core.ui.DramaTypeTokens

/**
 * 青少年模式开启时对受限剧集旧入口（详情页 / 历史跳转播放）的统一拦截页面，明确说明原因并提供返回按钮。
 */
@Composable
internal fun DramaGuardBlockedView(
    dramaTitle: String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val targetLabel = dramaTitle?.takeIf { it.isNotBlank() }?.let { "《$it》" } ?: "当前剧集"
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(DramaColors.PanelSurface)
                .padding(DramaSpacing.Xl)
                .testTag("drama_guard_blocked_view"),
        contentAlignment = Alignment.Center,
    ) {
        Card(
            shape = DramaShapes.Large,
            border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
            colors = CardDefaults.cardColors(containerColor = DramaColors.CardSurface),
            elevation = CardDefaults.cardElevation(defaultElevation = DramaStrokes.CardElevation),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(DramaSpacing.Xl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(DramaSpacing.Md),
            ) {
                Text(
                    text = "青少年模式已开启",
                    color = DramaColors.TextPrimary,
                    fontSize = DramaTypeTokens.SheetTitleSize,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "${targetLabel}在青少年模式下暂不可查看或播放。如需解锁完整目录，请前往「我的 → 设置」输入 PIN 关闭青少年模式。",
                    color = DramaColors.TextSecondary,
                    fontSize = DramaTypeTokens.BodySize,
                    lineHeight = DramaTypeTokens.BodyLineHeight,
                    textAlign = TextAlign.Center,
                )
                DramaGuardBlockedBackButton(onBack = onBack)
            }
        }
    }
}

@Composable
private fun DramaGuardBlockedBackButton(onBack: () -> Unit) {
    Surface(
        shape = DramaShapes.Pill,
        color = DramaColors.AccentBrand,
        modifier =
            Modifier
                .defaultMinSize(minWidth = MIN_INTERACTIVE_TARGET_DP.dp, minHeight = MIN_INTERACTIVE_TARGET_DP.dp)
                .testTag("drama_guard_blocked_back")
                .clickable(onClick = onBack),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = DramaSpacing.Xl, vertical = DramaSpacing.Sm),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "返回上一页",
                color = DramaColors.TextPrimary,
                fontSize = DramaTypeTokens.BodySize,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
