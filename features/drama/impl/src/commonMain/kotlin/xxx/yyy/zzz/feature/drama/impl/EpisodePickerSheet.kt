package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import xxx.yyy.zzz.core.ui.DramaColors
import xxx.yyy.zzz.core.ui.DramaShapes
import xxx.yyy.zzz.core.ui.DramaSpacing
import xxx.yyy.zzz.core.ui.DramaStrokes
import xxx.yyy.zzz.core.ui.DramaTypeTokens
import xxx.yyy.zzz.feature.drama.api.DramaEpisode
import xxx.yyy.zzz.feature.drama.api.DramaWatchHistoryRecord

private const val PICKER_GRID_COLUMNS = 5
private const val CELL_HEIGHT_DP = 64
private const val BADGE_FONT_SIZE_SP = 8
private const val BADGE_LINE_HEIGHT_SP = 10
private const val NUMBER_FONT_SIZE_SP = 16
private const val NUMBER_LINE_HEIGHT_SP = 18
private const val WATCHED_DOT_DP = 4
private const val CLOSE_VERTICAL_PADDING_DP = 6
private const val NUMBER_OFFSET_WITH_BADGE_DP = 6
private const val GRID_MIN_HEIGHT_DP = 160
private const val GRID_MAX_HEIGHT_DP = 320
private const val DEFAULT_PICKER_TAG_PREFIX = "episode_picker"

/**
 * 选集面板与剧集详情页选集区共用的单集展示项状态（同源于 `DramaUserStateRepository`）。
 *
 * @property globalIndex 该集在全局片单中的下标索引（直接作为播放页 `DramaDetailNavKey` 入参）
 * @property episode 剧集领域模型
 * @property isPlaying 当前是否正处于播放器活跃播放中状态
 * @property isWatched 是否存在有效观看历史记录
 */
@Immutable
internal data class EpisodeSelectionItem(
    val globalIndex: Int,
    val episode: DramaEpisode,
    val isPlaying: Boolean,
    val isWatched: Boolean,
)

/**
 * 从统一观看历史流中提取已看单集 ID 集合（与「我的 → 历史」过滤规则严格一致）。
 */
internal fun buildWatchedEpisodeIdSet(historyRecords: List<DramaWatchHistoryRecord>): ImmutableSet<String> =
    historyRecords
        .asSequence()
        .filter { it.episodeId.isNotBlank() && it.positionMs > MIN_VALID_BREAKPOINT_MS }
        .map { it.episodeId }
        .toImmutableSet()

/**
 * 构建选集格子标准状态模型：播放中高亮、已看角标与全局播放索引均由此统一映射。
 */
internal fun buildEpisodeSelectionItems(
    episodes: List<IndexedValue<DramaEpisode>>,
    activeEpisodeId: String?,
    watchedEpisodeIds: Set<String>,
): ImmutableList<EpisodeSelectionItem> =
    episodes
        .map { (globalIndex, episode) ->
            EpisodeSelectionItem(
                globalIndex = globalIndex,
                episode = episode,
                isPlaying = !activeEpisodeId.isNullOrBlank() && episode.id == activeEpisodeId,
                isWatched = episode.id in watchedEpisodeIds,
            )
        }.toImmutableList()

/**
 * 播放页半屏选集面板（`ModalBottomSheet`）：
 * 顶部展示剧名与「第 N/M 集」，以 5 列网格呈现来自 [DramaFeedViewModel] 的全部剧集，
 * 对当前播放集高亮描边并消费与详情页、历史页完全同源的 `watchedEpisodeIds` 显示已看角标。
 *
 * @param episodes 当前剧集列表（来自 [DramaFeedViewModel] 状态）
 * @param activeIndex 当前播放集索引
 * @param watchedEpisodeIds 已看剧集 ID 集合（来自 [DramaUserStateRepository.watchHistoryFlow]）
 * @param onSelectEpisode 点击剧集回调，内部走与上下滑相同的 `switchToIndex` 链路
 * @param onDismiss 关闭面板回调
 * @param modifier Compose 布局修饰符
 */
@Suppress("LongParameterList")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EpisodePickerSheet(
    episodes: ImmutableList<DramaEpisode>,
    activeIndex: Int,
    onSelectEpisode: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    watchedEpisodeIds: ImmutableSet<String> = persistentSetOf(),
    commentCount: Int? = null,
    onOpenComment: (() -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val currentEpisode = episodes.getOrNull(activeIndex)
    val selectionItems =
        remember(episodes, activeIndex, watchedEpisodeIds) {
            buildEpisodeSelectionItems(
                episodes = episodes.withIndex().toList(),
                activeEpisodeId = currentEpisode?.id,
                watchedEpisodeIds = watchedEpisodeIds,
            )
        }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DramaColors.PanelSurface,
        contentColor = DramaColors.TextPrimary,
        modifier = modifier.testTag("episode_picker_sheet"),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = DramaSpacing.Lg, vertical = DramaSpacing.Sm),
        ) {
            EpisodePickerHeader(
                dramaTitle = currentEpisode?.dramaTitle.orEmpty(),
                episodeNumber = currentEpisode?.episodeNumber ?: 0,
                totalEpisodes = episodes.size,
                onDismiss = onDismiss,
            )

            Spacer(modifier = Modifier.height(DramaSpacing.Lg))

            LazyVerticalGrid(
                columns = GridCells.Fixed(PICKER_GRID_COLUMNS),
                contentPadding = PaddingValues(bottom = if (onOpenComment != null) DramaSpacing.Md else DramaSpacing.Xl),
                horizontalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
                verticalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = GRID_MIN_HEIGHT_DP.dp, max = GRID_MAX_HEIGHT_DP.dp)
                        .testTag("episode_picker_grid"),
            ) {
                items(selectionItems, key = { item -> item.episode.id }) { item ->
                    EpisodePickerCell(
                        episode = item.episode,
                        isSelected = item.isPlaying,
                        isWatched = item.isWatched,
                        testTagPrefix = DEFAULT_PICKER_TAG_PREFIX,
                        onClick = { onSelectEpisode(item.globalIndex) },
                    )
                }
            }
            if (commentCount != null && onOpenComment != null) {
                EpisodePickerCommentFooter(commentCount = commentCount, onOpenComment = onOpenComment)
            }
        }
    }
}

@Composable
private fun EpisodePickerCommentFooter(
    commentCount: Int,
    onOpenComment: () -> Unit,
) {
    Surface(
        color = DramaColors.CardSurface,
        shape = DramaShapes.Medium,
        border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(bottom = DramaSpacing.Lg)
                .defaultMinSize(minHeight = MIN_INTERACTIVE_TARGET_DP.dp)
                .testTag("episode_picker_comment_entry")
                .clickable(onClick = onOpenComment),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = DramaSpacing.Md, vertical = DramaSpacing.Sm),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "本集评论 · $commentCount 条",
                color = DramaColors.TextPrimary,
                fontSize = DramaTypeTokens.BodySize,
                fontWeight = FontWeight.Medium,
            )
            Text("进入讨论 ▸", color = DramaColors.AccentBrand, fontSize = DramaTypeTokens.ChipSize, fontWeight = FontWeight.SemiBold)
        }
    }
}

/**
 * 可嵌入纵向滚动详情页的 5 列选集网格组件，复用与半屏选集面板完全一致的 [EpisodePickerCell] 交互与状态表达。
 */
@Composable
internal fun EpisodeSelectionGrid(
    items: ImmutableList<EpisodeSelectionItem>,
    onSelectEpisode: (Int) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = DEFAULT_PICKER_TAG_PREFIX,
) {
    val rows = remember(items) { items.chunked(PICKER_GRID_COLUMNS) }
    Column(
        modifier = modifier.fillMaxWidth().testTag("${testTagPrefix}_grid"),
        verticalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
    ) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
            ) {
                rowItems.forEach { item ->
                    EpisodePickerCell(
                        episode = item.episode,
                        isSelected = item.isPlaying,
                        isWatched = item.isWatched,
                        testTagPrefix = testTagPrefix,
                        onClick = { onSelectEpisode(item.globalIndex) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(PICKER_GRID_COLUMNS - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun EpisodePickerHeader(
    dramaTitle: String,
    episodeNumber: Int,
    totalEpisodes: Int,
    onDismiss: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(DramaSpacing.Xs),
        ) {
            Text(
                text = "《$dramaTitle》 · 选集",
                color = DramaColors.TextPrimary,
                fontSize = DramaTypeTokens.SheetTitleSize,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "第 $episodeNumber/$totalEpisodes 集",
                color = DramaColors.TextSecondary,
                fontSize = DramaTypeTokens.ChipSize,
                modifier = Modifier.testTag("episode_picker_progress_label"),
            )
        }

        Box(
            modifier =
                Modifier
                    .defaultMinSize(
                        minWidth = MIN_INTERACTIVE_TARGET_DP.dp,
                        minHeight = MIN_INTERACTIVE_TARGET_DP.dp,
                    ).testTag("episode_picker_close")
                    .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                color = DramaColors.CardSurface,
                shape = DramaShapes.Pill,
                border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
            ) {
                Text(
                    text = "关闭",
                    color = DramaColors.TextPrimary,
                    fontSize = DramaTypeTokens.ChipSize,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = DramaSpacing.Md, vertical = CLOSE_VERTICAL_PADDING_DP.dp),
                )
            }
        }
    }
}

@Composable
private fun EpisodePickerCell(
    episode: DramaEpisode,
    isSelected: Boolean,
    isWatched: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = DEFAULT_PICKER_TAG_PREFIX,
) {
    val containerColor = if (isSelected) DramaColors.AccentSurfaceTint else DramaColors.CardSurface
    val borderStroke =
        if (isSelected) {
            BorderStroke(DramaStrokes.Active, DramaColors.AccentBrand)
        } else {
            BorderStroke(DramaStrokes.Hairline, DramaColors.BorderSubtle)
        }

    Surface(
        shape = DramaShapes.Medium,
        color = containerColor,
        border = borderStroke,
        modifier =
            modifier
                .fillMaxWidth()
                .height(CELL_HEIGHT_DP.dp)
                .testTag("${testTagPrefix}_item_${episode.episodeNumber}")
                .clickable(onClick = onClick),
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(DramaSpacing.Xs)) {
            if (isWatched && isSelected) {
                Column(modifier = Modifier.fillMaxSize()) {
                    EpisodeWatchedBadge(
                        episodeNumber = episode.episodeNumber,
                        testTagPrefix = testTagPrefix,
                        modifier = Modifier.align(Alignment.End),
                    )
                    Spacer(modifier = Modifier.height(DramaSpacing.Xs))
                    EpisodeCellLabelColumn(
                        episodeNumber = episode.episodeNumber,
                        isSelected = true,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    )
                }
            } else {
                if (isWatched) {
                    EpisodeWatchedBadge(
                        episodeNumber = episode.episodeNumber,
                        testTagPrefix = testTagPrefix,
                        modifier = Modifier.align(Alignment.TopEnd),
                    )
                }

                EpisodeCellLabelColumn(
                    episodeNumber = episode.episodeNumber,
                    isSelected = isSelected,
                    modifier =
                        Modifier
                            .align(Alignment.Center)
                            .padding(top = if (isWatched) NUMBER_OFFSET_WITH_BADGE_DP.dp else 0.dp),
                )
            }
        }
    }
}

@Composable
private fun EpisodeCellLabelColumn(
    episodeNumber: Int,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "$episodeNumber",
            color = if (isSelected) DramaColors.AccentBrand else DramaColors.TextPrimary,
            fontSize = NUMBER_FONT_SIZE_SP.sp,
            lineHeight = NUMBER_LINE_HEIGHT_SP.sp,
            fontWeight = FontWeight.Bold,
        )
        if (isSelected) {
            Text(
                text = "播放中",
                color = DramaColors.AccentBrand,
                fontSize = DramaTypeTokens.MicroBadgeSize,
                lineHeight = DramaTypeTokens.MicroBadgeLineHeight,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun EpisodeWatchedBadge(
    episodeNumber: Int,
    modifier: Modifier = Modifier,
    testTagPrefix: String = DEFAULT_PICKER_TAG_PREFIX,
) {
    Surface(
        shape = DramaShapes.Small,
        color = DramaColors.CardSurfaceElevated,
        border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderSubtle),
        modifier = modifier.testTag("${testTagPrefix}_watched_$episodeNumber"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = DramaSpacing.Xs, vertical = 1.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(WATCHED_DOT_DP.dp)
                        .background(DramaColors.StatusCachedDot, DramaShapes.Pill),
            )
            Text(
                text = "已看",
                color = DramaColors.TextSecondary,
                fontSize = BADGE_FONT_SIZE_SP.sp,
                lineHeight = BADGE_LINE_HEIGHT_SP.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
