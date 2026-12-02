package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.collections.immutable.ImmutableList
import xxx.yyy.zzz.feature.drama.api.DramaEpisode

private const val PICKER_GRID_COLUMNS = 5
private const val SHEET_BG_COLOR = 0xFF1A1A22
private const val CELL_BG_COLOR = 0xFF282834
private const val ACTIVE_ACCENT_COLOR = 0xFFFF3868
private const val ACTIVE_CELL_BG_ALPHA = 0.22f
private const val WATCHED_BADGE_COLOR = 0xFF1565C0
private const val SUBTLE_WHITE_ALPHA = 0.72f
private const val CELL_BORDER_WIDTH_DP = 2
private const val CELL_CORNER_DP = 10
private const val CELL_HEIGHT_DP = 64
private const val BADGE_FONT_SIZE_SP = 8
private const val BADGE_LINE_HEIGHT_SP = 10
private const val NUMBER_FONT_SIZE_SP = 16
private const val NUMBER_LINE_HEIGHT_SP = 18
private const val ACTIVE_LABEL_LINE_HEIGHT_SP = 11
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
        containerColor = Color(SHEET_BG_COLOR),
        contentColor = Color.White,
        modifier = modifier.testTag("episode_picker_sheet"),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            EpisodePickerHeader(
                dramaTitle = currentEpisode?.dramaTitle.orEmpty(),
                episodeNumber = currentEpisode?.episodeNumber ?: 0,
                totalEpisodes = episodes.size,
                onDismiss = onDismiss,
            )

            Spacer(modifier = Modifier.height(14.dp))

            LazyVerticalGrid(
                columns = GridCells.Fixed(PICKER_GRID_COLUMNS),
                contentPadding = PaddingValues(bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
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
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "《$dramaTitle》 · 选集",
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "第 $episodeNumber/$totalEpisodes 集",
                color = Color.White.copy(alpha = SUBTLE_WHITE_ALPHA),
                fontSize = 12.sp,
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
                color = Color(CELL_BG_COLOR),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(
                    text = "关闭",
                    color = Color.White,
                    fontSize = 12.sp,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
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
    val accent = Color(ACTIVE_ACCENT_COLOR)
    val containerColor =
        if (isSelected) accent.copy(alpha = ACTIVE_CELL_BG_ALPHA) else Color(CELL_BG_COLOR)
    val borderStroke = if (isSelected) BorderStroke(CELL_BORDER_WIDTH_DP.dp, accent) else null

    Surface(
        shape = RoundedCornerShape(CELL_CORNER_DP.dp),
        color = containerColor,
        border = borderStroke,
        modifier =
            Modifier
                .fillMaxWidth()
                .height(CELL_HEIGHT_DP.dp)
                .testTag("episode_picker_item_${episode.episodeNumber}")
                .clickable(onClick = onClick),
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(4.dp)) {
            if (isWatched) {
                EpisodeWatchedBadge(
                    episodeNumber = episode.episodeNumber,
                    modifier = Modifier.align(Alignment.TopEnd),
                )
            }

            Column(
                modifier =
                    Modifier
                        .align(Alignment.Center)
                        .padding(top = if (isWatched) 6.dp else 0.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "${episode.episodeNumber}",
                    color = if (isSelected) accent else Color.White,
                    fontSize = NUMBER_FONT_SIZE_SP.sp,
                    lineHeight = NUMBER_LINE_HEIGHT_SP.sp,
                    fontWeight = FontWeight.Bold,
                )
                if (isSelected) {
                    Text(
                        text = "播放中",
                        color = accent,
                        fontSize = BADGE_FONT_SIZE_SP.sp,
                        lineHeight = ACTIVE_LABEL_LINE_HEIGHT_SP.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun EpisodeWatchedBadge(
    episodeNumber: Int,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = Color(WATCHED_BADGE_COLOR),
        modifier = modifier.testTag("episode_picker_watched_$episodeNumber"),
    ) {
        Text(
            text = "已看",
            color = Color.White,
            fontSize = BADGE_FONT_SIZE_SP.sp,
            lineHeight = BADGE_LINE_HEIGHT_SP.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
        )
    }
}
