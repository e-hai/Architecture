package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.collections.immutable.ImmutableList
import org.koin.compose.koinInject
import xxx.yyy.zzz.core.ui.DramaColors
import xxx.yyy.zzz.core.ui.DramaShapes
import xxx.yyy.zzz.core.ui.DramaSpacing
import xxx.yyy.zzz.core.ui.DramaStatusChip
import xxx.yyy.zzz.core.ui.DramaStatusTone
import xxx.yyy.zzz.core.ui.DramaStrokes
import xxx.yyy.zzz.core.ui.DramaTypeTokens
import xxx.yyy.zzz.feature.drama.api.DramaEpisode

private const val TOP_BAR_SPACER_WIDTH_DP = 56
private const val RANK_BADGE_SIZE_DP = 36
private const val TOP_THREE_RANK_LIMIT = 3
private const val CHART_TAB_VERTICAL_PADDING_DP = 8

/**
 * 剧场发现域独立榜单页（热播榜 / 飙升榜），排序规则与指标均基于本地目录真实字段实时计算。
 */
@Composable
fun DramaChartsScreen(
    onBack: () -> Unit,
    onOpenDramaInfo: (String) -> Unit,
    modifier: Modifier = Modifier,
    episodes: ImmutableList<DramaEpisode> = DramaSampleCatalog.defaultEpisodes,
    guardRepository: ContentGuardRepository = koinInject(),
) {
    val guardState by guardRepository.guardStateFlow.collectAsStateWithLifecycle(
        initialValue = ContentGuardState(enabled = guardRepository.isGuardEnabledSync()),
    )
    val visibleEpisodes = remember(episodes, guardState.enabled) { filterVisibleEpisodes(episodes, guardState.enabled) }
    var selectedChart by rememberSaveable { mutableStateOf(DramaChartType.HOT) }
    val chartEntries =
        remember(selectedChart, visibleEpisodes) {
            buildDramaChartEntries(chartType = selectedChart, episodes = visibleEpisodes)
        }

    Column(modifier = modifier.fillMaxSize().background(DramaColors.PanelSurface)) {
        DramaChartsTopBar(onBack = onBack)
        DramaChartsTabRow(
            selectedChart = selectedChart,
            onSelectChart = { selectedChart = it },
        )
        DramaChartsRuleBanner(ruleDescription = selectedChart.ruleDescription)
        LazyColumn(
            contentPadding = PaddingValues(DramaSpacing.Lg),
            verticalArrangement = Arrangement.spacedBy(DramaSpacing.Md),
            modifier = Modifier.fillMaxSize().testTag("drama_charts_list"),
        ) {
            items(chartEntries, key = { item -> "${selectedChart.name}_${item.series.dramaId}" }) { entry ->
                DramaChartRankCard(
                    entry = entry,
                    onClick = { onOpenDramaInfo(entry.series.dramaId) },
                )
            }
        }
    }
}

@Composable
private fun DramaChartsTopBar(onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = DramaSpacing.Sm, vertical = DramaSpacing.Xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(
            modifier =
                Modifier
                    .defaultMinSize(
                        minWidth = MIN_INTERACTIVE_TARGET_DP.dp,
                        minHeight = MIN_INTERACTIVE_TARGET_DP.dp,
                    ).testTag("drama_charts_back")
                    .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "← 返回",
                fontSize = DramaTypeTokens.BodySize,
                fontWeight = FontWeight.SemiBold,
                color = DramaColors.TextPrimary,
            )
        }
        Text(
            text = "短剧榜单",
            fontSize = DramaTypeTokens.SheetTitleSize,
            fontWeight = FontWeight.Bold,
            color = DramaColors.TextPrimary,
        )
        Spacer(modifier = Modifier.width(TOP_BAR_SPACER_WIDTH_DP.dp))
    }
}

@Composable
private fun DramaChartsTabRow(
    selectedChart: DramaChartType,
    onSelectChart: (DramaChartType) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = DramaSpacing.Lg, vertical = DramaSpacing.Xs),
        horizontalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
    ) {
        DramaChartType.entries.forEach { chartType ->
            val selected = selectedChart == chartType
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = MIN_INTERACTIVE_TARGET_DP.dp)
                        .testTag("drama_chart_tab_${chartType.name}")
                        .clickable { onSelectChart(chartType) },
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = DramaShapes.Pill,
                    color = if (selected) DramaColors.AccentSurfaceTint else DramaColors.CardSurface,
                    border =
                        BorderStroke(
                            DramaStrokes.Hairline,
                            if (selected) DramaColors.AccentBrand else DramaColors.BorderHairline,
                        ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = CHART_TAB_VERTICAL_PADDING_DP.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = chartType.tabTitle,
                            color = if (selected) DramaColors.AccentBrand else DramaColors.TextSecondary,
                            fontSize = DramaTypeTokens.BodySize,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DramaChartsRuleBanner(ruleDescription: String) {
    Surface(
        shape = DramaShapes.Small,
        color = DramaColors.CardSurface,
        border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderSubtle),
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = DramaSpacing.Lg, vertical = DramaSpacing.Sm)
                .testTag("drama_chart_rule_banner"),
    ) {
        Text(
            text = "排序依据：$ruleDescription",
            color = DramaColors.TextSecondary,
            fontSize = DramaTypeTokens.ChipSize,
            modifier = Modifier.padding(horizontal = DramaSpacing.Md, vertical = DramaSpacing.Sm),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DramaChartRankCard(
    entry: DramaChartEntry,
    onClick: () -> Unit,
) {
    val series = entry.series
    val isTopThree = entry.rank <= TOP_THREE_RANK_LIMIT
    Card(
        shape = DramaShapes.Medium,
        border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
        colors = CardDefaults.cardColors(containerColor = DramaColors.CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = DramaStrokes.CardElevation),
        modifier =
            Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = MIN_INTERACTIVE_TARGET_DP.dp)
                .testTag("drama_chart_item_${entry.rank}")
                .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(DramaSpacing.Lg),
            horizontalArrangement = Arrangement.spacedBy(DramaSpacing.Md),
            verticalAlignment = Alignment.Top,
        ) {
            DramaChartRankBadge(rank = entry.rank, isTopThree = isTopThree)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(DramaSpacing.Xs),
            ) {
                Text(
                    text = "《${series.dramaTitle}》",
                    color = DramaColors.TextPrimary,
                    fontSize = DramaTypeTokens.FeedTitleSize,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "全 ${series.totalEpisodes} 集 · ${series.updateStatusLabel}",
                    color = DramaColors.TextSecondary,
                    fontSize = DramaTypeTokens.ChipSize,
                )
                DramaStatusChip(label = entry.metricLabel, tone = DramaStatusTone.ACCENT)
                if (series.genres.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(DramaSpacing.Xs),
                        verticalArrangement = Arrangement.spacedBy(DramaSpacing.Xs),
                    ) {
                        series.genres.forEach { genre ->
                            DramaStatusChip(label = genre, tone = DramaStatusTone.NEUTRAL)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DramaChartRankBadge(
    rank: Int,
    isTopThree: Boolean,
) {
    Surface(
        shape = DramaShapes.Small,
        color = if (isTopThree) DramaColors.AccentSurfaceTint else DramaColors.CardSurfaceElevated,
        border =
            BorderStroke(
                DramaStrokes.Hairline,
                if (isTopThree) DramaColors.AccentBrand else DramaColors.BorderHairline,
            ),
        modifier = Modifier.size(RANK_BADGE_SIZE_DP.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = "#$rank",
                color = if (isTopThree) DramaColors.AccentBrand else DramaColors.TextSecondary,
                fontSize = DramaTypeTokens.BodySize,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
