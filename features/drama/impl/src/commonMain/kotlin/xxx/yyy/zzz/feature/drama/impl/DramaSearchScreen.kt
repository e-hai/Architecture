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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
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
private const val CLEAR_CHIP_VERTICAL_PADDING_DP = 10

/**
 * 剧场发现域独立搜索页：支持按剧名/题材关键词实时筛选本地目录、显式空态与一键清空、
 * 点击结果压栈进入 D-19 剧集详情页，并与系统 IME 候选栏留出安全间距。
 */
@Composable
fun DramaSearchScreen(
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
    var query by rememberSaveable { mutableStateOf("") }
    val results = remember(query, visibleEpisodes) { searchLocalCatalogSeries(query = query, episodes = visibleEpisodes) }

    Column(modifier = modifier.fillMaxSize().background(DramaColors.PanelSurface)) {
        DramaSearchTopBar(onBack = onBack)
        DramaSearchInputBar(
            query = query,
            onQueryChange = { query = it },
            onClear = { query = "" },
        )
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (query.isNotBlank() && results.isEmpty()) {
                DramaSearchEmptyState(
                    query = query.trim(),
                    onClear = { query = "" },
                )
            } else {
                DramaSearchResultsColumn(
                    query = query,
                    results = results,
                    onOpenDramaInfo = onOpenDramaInfo,
                )
            }
        }
    }
}

@Composable
private fun DramaSearchTopBar(onBack: () -> Unit) {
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
                    ).testTag("drama_search_back")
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
            text = "搜索短剧",
            fontSize = DramaTypeTokens.SheetTitleSize,
            fontWeight = FontWeight.Bold,
            color = DramaColors.TextPrimary,
        )
        Spacer(modifier = Modifier.width(TOP_BAR_SPACER_WIDTH_DP.dp))
    }
}

@Composable
private fun DramaSearchInputBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = DramaSpacing.Lg, vertical = DramaSpacing.Sm),
        horizontalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            placeholder = {
                Text(
                    text = "输入剧名或题材（如 星夜 / 悬疑）",
                    color = DramaColors.TextTertiary,
                    fontSize = DramaTypeTokens.BodySize,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
            shape = DramaShapes.Pill,
            colors =
                OutlinedTextFieldDefaults.colors(
                    focusedTextColor = DramaColors.TextPrimary,
                    unfocusedTextColor = DramaColors.TextPrimary,
                    cursorColor = DramaColors.AccentBrand,
                    focusedContainerColor = DramaColors.CardSurface,
                    unfocusedContainerColor = DramaColors.CardSurface,
                    focusedBorderColor = DramaColors.AccentBrand,
                    unfocusedBorderColor = DramaColors.BorderHairline,
                ),
            modifier = Modifier.weight(1f).testTag("drama_search_input"),
        )
        if (query.isNotEmpty()) {
            Box(
                modifier =
                    Modifier
                        .defaultMinSize(
                            minWidth = MIN_INTERACTIVE_TARGET_DP.dp,
                            minHeight = MIN_INTERACTIVE_TARGET_DP.dp,
                        ).testTag("drama_search_clear")
                        .clickable(onClick = onClear),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "清空",
                    color = DramaColors.AccentBrand,
                    fontSize = DramaTypeTokens.BodySize,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun DramaSearchResultsColumn(
    query: String,
    results: ImmutableList<DramaSearchResultItem>,
    onOpenDramaInfo: (String) -> Unit,
) {
    val countText =
        if (query.isBlank()) {
            "全部本地目录（共 ${results.size} 部 · 输入即刻筛选）"
        } else {
            "找到 ${results.size} 部匹配短剧"
        }
    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = countText,
            color = DramaColors.TextSecondary,
            fontSize = DramaTypeTokens.ChipSize,
            modifier =
                Modifier
                    .padding(horizontal = DramaSpacing.Lg, vertical = DramaSpacing.Xs)
                    .testTag("drama_search_count"),
        )
        LazyColumn(
            contentPadding = PaddingValues(DramaSpacing.Lg),
            verticalArrangement = Arrangement.spacedBy(DramaSpacing.Md),
            modifier = Modifier.fillMaxSize().testTag("drama_search_result_list"),
        ) {
            items(results, key = { item -> item.series.dramaId }) { item ->
                DramaSearchResultCard(
                    item = item,
                    onClick = { onOpenDramaInfo(item.series.dramaId) },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DramaSearchResultCard(
    item: DramaSearchResultItem,
    onClick: () -> Unit,
) {
    val series = item.series
    Card(
        shape = DramaShapes.Medium,
        border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
        colors = CardDefaults.cardColors(containerColor = DramaColors.CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = DramaStrokes.CardElevation),
        modifier =
            Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = MIN_INTERACTIVE_TARGET_DP.dp)
                .testTag("drama_search_result_${series.dramaId}")
                .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(DramaSpacing.Lg),
            verticalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "《${series.dramaTitle}》",
                    color = DramaColors.TextPrimary,
                    fontSize = DramaTypeTokens.FeedTitleSize,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(DramaSpacing.Sm))
                DramaStatusChip(label = item.matchedReason, tone = DramaStatusTone.ACCENT)
            }
            Text(
                text = "全 ${series.totalEpisodes} 集 · ${series.updateStatusLabel}",
                color = DramaColors.TextSecondary,
                fontSize = DramaTypeTokens.ChipSize,
            )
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
            Text(
                text = series.synopsis,
                color = DramaColors.TextSecondary,
                fontSize = DramaTypeTokens.BodySize,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DramaSearchEmptyState(
    query: String,
    onClear: () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxSize().padding(DramaSpacing.Lg),
        contentAlignment = Alignment.TopCenter,
    ) {
        Card(
            shape = DramaShapes.Large,
            border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
            colors = CardDefaults.cardColors(containerColor = DramaColors.CardSurface),
            elevation = CardDefaults.cardElevation(defaultElevation = DramaStrokes.CardElevation),
            modifier = Modifier.fillMaxWidth().testTag("drama_search_empty"),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(DramaSpacing.Xl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(DramaSpacing.Md),
            ) {
                Text(
                    text = "未找到与「$query」匹配的短剧",
                    color = DramaColors.TextPrimary,
                    fontSize = DramaTypeTokens.SheetTitleSize,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "请尝试输入剧名关键词（如「星夜」）或题材词（如「悬疑」「反转」）",
                    color = DramaColors.TextSecondary,
                    fontSize = DramaTypeTokens.BodySize,
                    textAlign = TextAlign.Center,
                )
                Box(
                    modifier =
                        Modifier
                            .defaultMinSize(minWidth = MIN_INTERACTIVE_TARGET_DP.dp, minHeight = MIN_INTERACTIVE_TARGET_DP.dp)
                            .testTag("drama_search_empty_clear")
                            .clickable(onClick = onClear),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(color = DramaColors.AccentBrand, shape = DramaShapes.Pill) {
                        Text(
                            text = "清空关键词",
                            color = DramaColors.TextPrimary,
                            fontSize = DramaTypeTokens.BodySize,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = DramaSpacing.Lg, vertical = CLEAR_CHIP_VERTICAL_PADDING_DP.dp),
                        )
                    }
                }
            }
        }
    }
}
