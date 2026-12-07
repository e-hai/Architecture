package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.ImmutableList
import xxx.yyy.zzz.core.ui.DramaColors
import xxx.yyy.zzz.core.ui.DramaShapes
import xxx.yyy.zzz.core.ui.DramaSpacing
import xxx.yyy.zzz.core.ui.DramaStrokes
import xxx.yyy.zzz.core.ui.DramaTypeTokens

private const val GENRE_CHIP_VERTICAL_PADDING_DP = 6
private const val SEARCH_BAR_VERTICAL_PADDING_DP = 10

/**
 * 剧场页顶部独立搜索入口胶囊条，点击压栈进入独立搜索页。
 */
@Composable
internal fun TheaterSearchEntryBar(
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = DramaSpacing.Lg)
                .padding(bottom = DramaSpacing.Sm),
    ) {
        Surface(
            shape = DramaShapes.Pill,
            color = DramaColors.CardSurface,
            border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = MIN_INTERACTIVE_TARGET_DP.dp)
                    .testTag("theater_search_entry")
                    .semantics { contentDescription = "打开短剧搜索" }
                    .clickable(onClick = onOpenSearch),
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = DramaSpacing.Lg,
                            vertical = SEARCH_BAR_VERTICAL_PADDING_DP.dp,
                        ),
                horizontalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "⌕",
                    color = DramaColors.TextSecondary,
                    fontSize = DramaTypeTokens.CardTitleSize,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "搜索剧名或题材关键词",
                    color = DramaColors.TextTertiary,
                    fontSize = DramaTypeTokens.BodySize,
                )
            }
        }
    }
}

/**
 * 剧场页单维题材筛选胶囊条（全部 + 本地目录真实题材，小屏自动换行）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TheaterCategoryFilterBar(
    availableGenres: ImmutableList<String>,
    selectedGenre: String?,
    onSelectGenre: (String?) -> Unit,
) {
    val chips = remember(availableGenres) { listOf(ALL_GENRE_LABEL) + availableGenres }
    FlowRow(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = DramaSpacing.Lg)
                .padding(bottom = DramaSpacing.Sm)
                .testTag("theater_genre_filter_row"),
        horizontalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
        verticalArrangement = Arrangement.spacedBy(DramaSpacing.Xs),
    ) {
        chips.forEach { label ->
            val targetValue = if (label == ALL_GENRE_LABEL) null else label
            val isSelected = selectedGenre == targetValue
            val containerColor =
                if (isSelected) DramaColors.AccentSurfaceTint else DramaColors.CardSurfaceElevated
            val borderColor =
                if (isSelected) DramaColors.AccentBrand else DramaColors.BorderHairline
            val textColor =
                if (isSelected) DramaColors.AccentBrand else DramaColors.TextSecondary
            Box(
                modifier =
                    Modifier
                        .defaultMinSize(
                            minWidth = MIN_INTERACTIVE_TARGET_DP.dp,
                            minHeight = MIN_INTERACTIVE_TARGET_DP.dp,
                        ).testTag("theater_genre_chip_$label")
                        .semantics { contentDescription = "题材筛选 $label" }
                        .clickable { onSelectGenre(targetValue) },
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = DramaShapes.Pill,
                    color = containerColor,
                    border = BorderStroke(DramaStrokes.Hairline, borderColor),
                ) {
                    Column {
                        Text(
                            text = label,
                            color = textColor,
                            fontSize = DramaTypeTokens.ChipSize,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            modifier =
                                Modifier.padding(
                                    horizontal = DramaSpacing.Md,
                                    vertical = GENRE_CHIP_VERTICAL_PADDING_DP.dp,
                                ),
                        )
                    }
                }
            }
        }
    }
}
