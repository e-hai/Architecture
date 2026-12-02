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
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.collections.immutable.ImmutableList
import xxx.yyy.zzz.core.ui.DramaColors
import xxx.yyy.zzz.core.ui.DramaShapes
import xxx.yyy.zzz.core.ui.DramaSpacing
import xxx.yyy.zzz.core.ui.DramaStrokes
import xxx.yyy.zzz.core.ui.DramaTypeTokens
import xxx.yyy.zzz.feature.drama.api.DramaEpisode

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

/**
 * 播放页半屏选集面板（`ModalBottomSheet`）：
 * 顶部展示剧名与「第 N/M 集」，以 5 列网格呈现来自 [DramaFeedViewModel] 的全部剧集，
 * 对当前播放集高亮描边并复用 [resolveEpisodeWatchPercent] 显示已看角标。
 *
 * @param episodes 当前剧集列表（来自 [DramaFeedViewModel] 状态）
 * @param activeIndex 当前播放集索引
 * @param onSelectEpisode 点击剧集回调，内部走与上下滑相同的 `switchToIndex` 链路
 * @param onDismiss 关闭面板回调
 * @param modifier Compose 布局修饰符
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EpisodePickerSheet(
    episodes: ImmutableList<DramaEpisode>,
    activeIndex: Int,
    onSelectEpisode: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val currentEpisode = episodes.getOrNull(activeIndex)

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
                contentPadding = PaddingValues(bottom = DramaSpacing.Xl),
                horizontalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
                verticalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = GRID_MIN_HEIGHT_DP.dp, max = GRID_MAX_HEIGHT_DP.dp)
                        .testTag("episode_picker_grid"),
            ) {
                itemsIndexed(episodes, key = { _, episode -> episode.id }) { index, episode ->
                    val isSelected = index == activeIndex
                    val isWatched = resolveEpisodeWatchPercent(episode) > 0
                    EpisodePickerCell(
                        episode = episode,
                        isSelected = isSelected,
                        isWatched = isWatched,
                        onClick = { onSelectEpisode(index) },
                    )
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
            Modifier
                .fillMaxWidth()
                .height(CELL_HEIGHT_DP.dp)
                .testTag("episode_picker_item_${episode.episodeNumber}")
                .clickable(onClick = onClick),
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(DramaSpacing.Xs)) {
            if (isWatched && isSelected) {
                Column(modifier = Modifier.fillMaxSize()) {
                    EpisodeWatchedBadge(
                        episodeNumber = episode.episodeNumber,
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
) {
    Surface(
        shape = DramaShapes.Small,
        color = DramaColors.CardSurfaceElevated,
        border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderSubtle),
        modifier = modifier.testTag("episode_picker_watched_$episodeNumber"),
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
