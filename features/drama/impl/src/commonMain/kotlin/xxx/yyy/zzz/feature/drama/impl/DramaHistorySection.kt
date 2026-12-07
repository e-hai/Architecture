package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import xxx.yyy.zzz.core.ui.DramaColors
import xxx.yyy.zzz.core.ui.DramaShapes
import xxx.yyy.zzz.core.ui.DramaSpacing
import xxx.yyy.zzz.core.ui.DramaStrokes
import xxx.yyy.zzz.core.ui.DramaTypeTokens
import xxx.yyy.zzz.feature.drama.api.DramaEpisode
import xxx.yyy.zzz.feature.drama.api.DramaWatchHistoryRecord

private const val HISTORY_ACTION_VERTICAL_PADDING_DP = 6
private const val PROGRESS_DIVISOR_FLOAT = 100f

/**
 * D-08 「我的 → 历史」列表展示项（按集聚合、按最近观看时间倒序）。
 */
internal data class WatchHistoryDisplayItem(
    val index: Int,
    val episode: DramaEpisode,
    val record: DramaWatchHistoryRecord,
    val progressLabel: String,
    val progressFraction: Float,
)

/**
 * 基于统一仓库 [DramaUserStateRepository.watchHistoryFlow] 构造历史列表展示项，确保与追剧进度完全同源。
 */
internal fun buildWatchHistoryDisplayItems(
    episodes: ImmutableList<DramaEpisode>,
    historyRecords: List<DramaWatchHistoryRecord>,
): ImmutableList<WatchHistoryDisplayItem> {
    val indexedByEpisodeId = episodes.withIndex().associateBy { it.value.id }
    return historyRecords
        .asSequence()
        .sortedByDescending { it.watchedAtMs }
        .distinctBy { it.episodeId }
        .mapNotNull { record ->
            val matched = indexedByEpisodeId[record.episodeId] ?: return@mapNotNull null
            val effectiveDuration = maxOf(record.durationMs, matched.value.durationMs)
            val percent = computeWatchPercent(record.positionMs, effectiveDuration)
            WatchHistoryDisplayItem(
                index = matched.index,
                episode = matched.value,
                record = record,
                progressLabel = formatDramaWatchProgressLabel(record),
                progressFraction =
                    if (record.isCompleted) {
                        1f
                    } else {
                        (percent / PROGRESS_DIVISOR_FLOAT).coerceIn(0f, 1f)
                    },
            )
        }.toImmutableList()
}

/**
 * D-08 观看历史二级页正文：支持按集时间倒序展示、单条删除与整体清空（30 秒内防正在播的集写回）。
 */
@Composable
internal fun HistoryDetailContent(
    historyItems: ImmutableList<WatchHistoryDisplayItem>,
    onOpenEpisode: (Int) -> Unit,
    onDeleteEpisode: (String) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (historyItems.isEmpty()) {
        PlaceholderSectionContent(
            headline = "暂无观看历史",
            description = "播放超过 3 秒并在切换页面或暂停时会自动记录；不到 3 秒或清空后 30 秒内不会生成记录。",
        )
        return
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = DramaSpacing.Lg, vertical = DramaSpacing.Sm),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "共 ${historyItems.size} 条观看记录（按最近观看倒序）",
                fontSize = DramaTypeTokens.BodySize,
                color = DramaColors.TextSecondary,
            )
            HistoryActionChip(
                label = "清空",
                description = "清空观看历史",
                testTag = "mine_history_clear_all",
                onClick = onClearAll,
            )
        }

        LazyColumn(
            contentPadding = PaddingValues(DramaSpacing.Lg),
            verticalArrangement = Arrangement.spacedBy(DramaSpacing.Md),
            modifier = Modifier.fillMaxSize().testTag("mine_history_list"),
        ) {
            items(historyItems, key = { item -> item.episode.id }) { item ->
                WatchHistoryCard(
                    item = item,
                    onOpen = { onOpenEpisode(item.index) },
                    onDelete = { onDeleteEpisode(item.episode.id) },
                )
            }
        }
    }
}

@Composable
private fun WatchHistoryCard(
    item: WatchHistoryDisplayItem,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        shape = DramaShapes.Medium,
        border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
        colors = CardDefaults.cardColors(containerColor = DramaColors.CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = DramaStrokes.CardElevation),
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag("mine_history_card_${item.episode.id}")
                .clickable(onClick = onOpen),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(DramaSpacing.Lg),
            horizontalArrangement = Arrangement.spacedBy(DramaSpacing.Md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(DramaSpacing.Xs),
            ) {
                Text(
                    text = "《${item.episode.dramaTitle}》· ${item.episode.episodeTitle}",
                    fontSize = DramaTypeTokens.CardTitleSize,
                    fontWeight = FontWeight.Bold,
                    color = DramaColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.progressLabel,
                    fontSize = DramaTypeTokens.BodySize,
                    color = DramaColors.AccentBrand,
                    modifier = Modifier.testTag("mine_history_progress_${item.episode.id}"),
                )
                LinearProgressIndicator(
                    progress = { item.progressFraction },
                    color = DramaColors.AccentBrand,
                    trackColor = DramaColors.CardSurfaceElevated,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            HistoryActionChip(
                label = "删除",
                description = "删除 ${item.episode.episodeTitle}",
                testTag = "mine_history_delete_${item.episode.id}",
                onClick = onDelete,
            )
        }
    }
}

@Composable
private fun HistoryActionChip(
    label: String,
    description: String,
    testTag: String,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .defaultMinSize(
                    minWidth = MIN_INTERACTIVE_TARGET_DP.dp,
                    minHeight = MIN_INTERACTIVE_TARGET_DP.dp,
                ).testTag(testTag)
                .semantics { contentDescription = description }
                .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = DramaShapes.Pill,
            color = DramaColors.CardSurfaceElevated,
            border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
        ) {
            Text(
                text = label,
                fontSize = DramaTypeTokens.ChipSize,
                color = DramaColors.TextSecondary,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = DramaSpacing.Md, vertical = HISTORY_ACTION_VERTICAL_PADDING_DP.dp),
            )
        }
    }
}
