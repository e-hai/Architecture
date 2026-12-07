package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import xxx.yyy.zzz.core.ui.DramaColors
import xxx.yyy.zzz.core.ui.DramaShapes
import xxx.yyy.zzz.core.ui.DramaSpacing
import xxx.yyy.zzz.core.ui.DramaStrokes
import xxx.yyy.zzz.core.ui.DramaTypeTokens

/**
 * D-12「我的 → 下载」明确未开放占位页（无伪造下载进度与占位按钮）。
 */
@Composable
internal fun DownloadsPlaceholderContent(modifier: Modifier = Modifier) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .padding(DramaSpacing.Xl)
                .testTag("mine_downloads_placeholder"),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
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
                verticalArrangement = Arrangement.spacedBy(DramaSpacing.Md),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Surface(
                    shape = DramaShapes.Pill,
                    color = DramaColors.AccentSurfaceTint,
                    border = BorderStroke(DramaStrokes.Hairline, DramaColors.AccentBrand),
                ) {
                    Text(
                        text = "未开放",
                        fontSize = DramaTypeTokens.ChipSize,
                        fontWeight = FontWeight.SemiBold,
                        color = DramaColors.AccentBrand,
                        modifier =
                            Modifier
                                .padding(horizontal = DramaSpacing.Md, vertical = DramaSpacing.Xs)
                                .testTag("mine_downloads_status_badge"),
                    )
                }
                Text(
                    text = "离线下载未开放",
                    fontSize = DramaTypeTokens.SheetTitleSize,
                    fontWeight = FontWeight.Bold,
                    color = DramaColors.TextPrimary,
                )
                Spacer(modifier = Modifier.height(DramaSpacing.Xs))
                Text(
                    text = "当前版本暂不提供剧集离线缓存与管理，播放时请保持网络连接。",
                    fontSize = DramaTypeTokens.BodySize,
                    color = DramaColors.TextSecondary,
                )
            }
        }
    }
}
