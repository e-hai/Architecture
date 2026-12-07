package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import xxx.yyy.zzz.feature.drama.api.DramaEpisode

private const val FAVORITE_POSTER_WIDTH_DP = 64
private const val FAVORITE_POSTER_HEIGHT_DP = 84
private const val FAVORITE_POSTER_TOP_HEX = 0xFF232B3E
private const val FAVORITE_POSTER_BOTTOM_HEX = 0xFF131823
private const val UNFOLLOW_CHIP_VERTICAL_PADDING_DP = 6

/**
 * 「我的收藏」列表中展示的已追短剧摘要项。
 */
internal data class FollowedDramaItem(
    val dramaId: String,
    val dramaTitle: String,
    val episodeCount: Int,
    val targetEpisodeIndex: Int,
    val latestWatchedEpisodeNumber: Int?,
    val latestProgressPercent: Int?,
)

/**
 * 将剧集目录按 `dramaId` 聚合筛选出已追剧单，并自动定位每部剧的最近观看集数（无记录则回落第 1 集）。
 */
internal fun buildFollowedDramaItems(
    episodes: ImmutableList<DramaEpisode>,
    followedDramaIds: Set<String>,
    watchedRecords: List<WatchedEpisodeRecord>,
): ImmutableList<FollowedDramaItem> {
    if (followedDramaIds.isEmpty()) return emptyList<FollowedDramaItem>().toImmutableList()
    return episodes
        .withIndex()
        .groupBy { it.value.dramaId }
        .entries
        .filter { (dramaId, _) -> dramaId in followedDramaIds }
        .map { (dramaId, indexedEpisodes) ->
            val firstEntry = indexedEpisodes.first()
            val latestWatched =
                watchedRecords
                    .filter { it.episode.dramaId == dramaId }
                    .maxByOrNull { it.episode.episodeNumber }
            FollowedDramaItem(
                dramaId = dramaId,
                dramaTitle = firstEntry.value.dramaTitle,
                episodeCount = indexedEpisodes.size,
                targetEpisodeIndex = latestWatched?.index ?: firstEntry.index,
                latestWatchedEpisodeNumber = latestWatched?.episode?.episodeNumber,
                latestProgressPercent = latestWatched?.progressPercent,
            )
        }.toImmutableList()
}

/**
 * 「我的收藏」二级页正文：空态提示或已追剧集卡片列表。
 */
@Composable
internal fun FavoritesDetailContent(
    followedItems: ImmutableList<FollowedDramaItem>,
    onOpenEpisode: (Int) -> Unit,
    onUnfollow: (String) -> Unit,
) {
    if (followedItems.isEmpty()) {
        PlaceholderSectionContent(
            headline = "暂无已追剧集",
            description = "在推荐流右侧或剧场顶部点击「追剧」后，追剧清单会实时同步到这里。",
        )
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(DramaSpacing.Lg),
        verticalArrangement = Arrangement.spacedBy(DramaSpacing.Md),
        modifier = Modifier.fillMaxSize().testTag("mine_favorites_list"),
    ) {
        itemsIndexed(followedItems, key = { _, item -> item.dramaId }) { _, item ->
            FavoriteDramaCard(
                item = item,
                onOpen = { onOpenEpisode(item.targetEpisodeIndex) },
                onUnfollow = { onUnfollow(item.dramaId) },
            )
        }
    }
}

@Composable
private fun FavoriteDramaCard(
    item: FollowedDramaItem,
    onOpen: () -> Unit,
    onUnfollow: () -> Unit,
) {
    Card(
        shape = DramaShapes.Medium,
        border = BorderStroke(DramaStrokes.Hairline, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = DramaStrokes.CardElevation),
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag("mine_favorite_card_${item.dramaId}")
                .clickable(onClick = onOpen),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(DramaSpacing.Md),
            horizontalArrangement = Arrangement.spacedBy(DramaSpacing.Md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FavoritePosterThumb(episodeCount = item.episodeCount)
            FavoriteDramaMeta(
                dramaTitle = item.dramaTitle,
                latestWatchedEpisodeNumber = item.latestWatchedEpisodeNumber,
                latestProgressPercent = item.latestProgressPercent,
                modifier = Modifier.weight(1f),
            )
            FavoriteUnfollowButton(dramaId = item.dramaId, onUnfollow = onUnfollow)
        }
    }
}

@Composable
private fun FavoritePosterThumb(episodeCount: Int) {
    Surface(
        shape = DramaShapes.Small,
        modifier = Modifier.size(width = FAVORITE_POSTER_WIDTH_DP.dp, height = FAVORITE_POSTER_HEIGHT_DP.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(FAVORITE_POSTER_TOP_HEX),
                                Color(FAVORITE_POSTER_BOTTOM_HEX),
                            ),
                        ),
                    ).padding(DramaSpacing.Xs),
            contentAlignment = Alignment.BottomStart,
        ) {
            Text(
                text = "共 $episodeCount 集",
                style = MaterialTheme.typography.labelSmall,
                color = DramaColors.TextPrimary,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun FavoriteDramaMeta(
    dramaTitle: String,
    latestWatchedEpisodeNumber: Int?,
    latestProgressPercent: Int?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(DramaSpacing.Xs),
    ) {
        Text(
            text = "《$dramaTitle》",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val progressText =
            if (latestWatchedEpisodeNumber != null && latestProgressPercent != null) {
                "看到第 $latestWatchedEpisodeNumber 集 / 进度 $latestProgressPercent%"
            } else {
                "尚未观看 · 点击从第 1 集开看"
            }
        Text(
            text = progressText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun FavoriteUnfollowButton(
    dramaId: String,
    onUnfollow: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .defaultMinSize(
                    minWidth = MIN_INTERACTIVE_TARGET_DP.dp,
                    minHeight = MIN_INTERACTIVE_TARGET_DP.dp,
                ).testTag("mine_unfollow_button_$dramaId")
                .semantics { contentDescription = "取消追剧" }
                .clickable(onClick = onUnfollow),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = DramaShapes.Pill,
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(DramaStrokes.Hairline, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Text(
                text = "取消追剧",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = DramaSpacing.Md, vertical = UNFOLLOW_CHIP_VERTICAL_PADDING_DP.dp),
            )
        }
    }
}
