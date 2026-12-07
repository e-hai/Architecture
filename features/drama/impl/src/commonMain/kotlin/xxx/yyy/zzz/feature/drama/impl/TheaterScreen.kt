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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import xxx.yyy.zzz.core.log.CoreLog
import xxx.yyy.zzz.core.log.LogTags
import xxx.yyy.zzz.core.ui.DramaColors
import xxx.yyy.zzz.core.ui.DramaShapes
import xxx.yyy.zzz.core.ui.DramaSpacing
import xxx.yyy.zzz.core.ui.DramaStatusChip
import xxx.yyy.zzz.core.ui.DramaStatusTone
import xxx.yyy.zzz.core.ui.DramaStrokes
import xxx.yyy.zzz.core.ui.DramaTypeTokens
import xxx.yyy.zzz.core.video.CoreVideo
import xxx.yyy.zzz.feature.drama.api.DEFAULT_DRAMA_ID
import xxx.yyy.zzz.feature.drama.api.DramaEpisode

private const val GRID_COLUMNS = 2
private const val POSTER_ASPECT_RATIO = 0.78f
private const val PERCENT_MAX = 100
private const val SUBTITLE_WHITE_ALPHA = 0.86f

private val posterPalettes: List<Pair<Color, Color>> =
    listOf(
        Color(0xFF1E2433) to Color(0xFF121620),
        Color(0xFF22243A) to Color(0xFF141624),
        Color(0xFF2D2134) to Color(0xFF19131F),
        Color(0xFF1A2C30) to Color(0xFF101B1E),
        Color(0xFF28262A) to Color(0xFF161518),
    )

/**
 * 剧场选集网格页（3 Tab 中的「剧场」Tab 根视图）。
 * 展示《星夜契约》全集网格封面、集数、缓存状态与断点进度；点击单集压栈进入沉浸式播放页。
 *
 * @param onEpisodeClick 点击剧集卡片回调，传入目标剧集索引
 * @param modifier Compose 布局修饰符
 * @param episodes 可选剧集数据源（默认使用示例片单）
 */
@Composable
fun TheaterScreen(
    onEpisodeClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    episodes: ImmutableList<DramaEpisode> = DramaSampleCatalog.defaultEpisodes,
    userStateRepository: DramaUserStateRepository = koinInject(),
) {
    var refreshTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        refreshTick += 1
    }
    val followedDramaIds by userStateRepository.followedDramaIdsFlow.collectAsStateWithLifecycle(
        initialValue = persistentSetOf(),
    )
    val coroutineScope = rememberCoroutineScope()
    val targetDramaId = episodes.firstOrNull()?.dramaId ?: DEFAULT_DRAMA_ID
    val isFollowed = targetDramaId in followedDramaIds

    Column(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    ) {
        TheaterHeaderBar(
            episodeCount = episodes.size,
            isFollowed = isFollowed,
            onToggleFollow = {
                coroutineScope.launch {
                    val nextFollowed = userStateRepository.toggleFollowDrama(targetDramaId)
                    CoreLog.i(
                        LogTags.VIDEO,
                        "DramaFeed toggled follow dramaId=$targetDramaId followed=$nextFollowed (theater)",
                    )
                }
            },
        )

        LazyVerticalGrid(
            columns = GridCells.Fixed(GRID_COLUMNS),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize().testTag("theater_episode_grid"),
        ) {
            itemsIndexed(episodes, key = { _, episode -> "${episode.id}_$refreshTick" }) { index, episode ->
                val isCached = CoreVideo.isCached(episode.videoUrl)
                val progressPercent = resolveEpisodeWatchPercent(episode)
                TheaterEpisodeCard(
                    episode = episode,
                    palette = posterPalettes[index % posterPalettes.size],
                    isCached = isCached,
                    progressPercent = progressPercent,
                    onClick = { onEpisodeClick(index) },
                )
            }
        }
    }
}

@Composable
private fun TheaterHeaderBar(
    episodeCount: Int,
    isFollowed: Boolean,
    onToggleFollow: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(DramaSpacing.Lg),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(DramaSpacing.Xs),
        ) {
            Text(
                text = "剧场选集 · 《星夜契约》",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("theater_header_title"),
            )
            Text(
                text = "共 $episodeCount 集 · 点击任意集数压栈进入播放页",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(DramaSpacing.Sm))
        TheaterFollowPill(
            isFollowed = isFollowed,
            onClick = onToggleFollow,
        )
    }
}

@Composable
private fun TheaterFollowPill(
    isFollowed: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .defaultMinSize(
                    minWidth = MIN_INTERACTIVE_TARGET_DP.dp,
                    minHeight = MIN_INTERACTIVE_TARGET_DP.dp,
                ).testTag("theater_follow_button")
                .semantics { contentDescription = if (isFollowed) "已追" else "追剧" }
                .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = if (isFollowed) DramaColors.AccentSurfaceTint else DramaColors.CardSurfaceElevated,
            shape = DramaShapes.Pill,
            border =
                BorderStroke(
                    DramaStrokes.Hairline,
                    if (isFollowed) DramaColors.AccentBrand else DramaColors.BorderHairline,
                ),
        ) {
            Text(
                text = if (isFollowed) "★ 已追" else "+ 追剧",
                color = if (isFollowed) DramaColors.AccentBrand else DramaColors.TextPrimary,
                fontSize = DramaTypeTokens.ChipSize,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = DramaSpacing.Md, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun TheaterEpisodeCard(
    episode: DramaEpisode,
    palette: Pair<Color, Color>,
    isCached: Boolean,
    progressPercent: Int,
    onClick: () -> Unit,
) {
    Card(
        shape = DramaShapes.Medium,
        border = BorderStroke(DramaStrokes.Hairline, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = DramaStrokes.CardElevation),
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag("theater_episode_card_${episode.episodeNumber}")
                .clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            TheaterCardPoster(
                episode = episode,
                palette = palette,
                isCached = isCached,
                progressPercent = progressPercent,
            )
            TheaterCardMeta(episode = episode)
        }
    }
}

@Composable
private fun TheaterCardPoster(
    episode: DramaEpisode,
    palette: Pair<Color, Color>,
    isCached: Boolean,
    progressPercent: Int,
) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .aspectRatio(POSTER_ASPECT_RATIO)
                .background(Brush.verticalGradient(listOf(palette.first, palette.second)))
                .padding(DramaSpacing.Md),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().align(Alignment.TopStart),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DramaStatusChip(
                label = "第 ${episode.episodeNumber} 集",
                tone = DramaStatusTone.NEUTRAL,
            )
            DramaStatusChip(
                label = if (isCached) "已缓存" else "未缓存",
                tone = if (isCached) DramaStatusTone.CACHED else DramaStatusTone.NEUTRAL,
                showDot = isCached,
            )
        }

        Column(
            modifier = Modifier.align(Alignment.BottomStart),
            verticalArrangement = Arrangement.spacedBy(DramaSpacing.Xs),
        ) {
            if (progressPercent > 0) {
                DramaStatusChip(label = "已看 $progressPercent%", tone = DramaStatusTone.NEUTRAL)
            }
            Text(
                text = "EP ${episode.episodeNumber}",
                color = Color.White.copy(alpha = SUBTITLE_WHITE_ALPHA),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = episode.episodeTitle,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TheaterCardMeta(episode: DramaEpisode) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(DramaSpacing.Md),
    ) {
        Text(
            text = episode.synopsis,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(DramaSpacing.Xs))
        Text(
            text = episode.dramaTitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

internal fun computeWatchPercent(
    positionMs: Long,
    durationMs: Long,
): Int {
    if (positionMs <= 0L || durationMs <= 0L) return 0
    return ((positionMs * PERCENT_MAX) / durationMs).toInt().coerceIn(1, PERCENT_MAX)
}

/**
 * 复用 [CoreVideo] 持久化断点计算指定剧集的观看进度百分比（0 表示未看过）。
 */
internal fun resolveEpisodeWatchPercent(episode: DramaEpisode): Int {
    val savedPosMs = CoreVideo.getProgress(episode.id).coerceAtLeast(0L)
    return computeWatchPercent(savedPosMs, episode.durationMs)
}
