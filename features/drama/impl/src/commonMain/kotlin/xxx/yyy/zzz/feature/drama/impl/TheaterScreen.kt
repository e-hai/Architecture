package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.collections.immutable.ImmutableList
import xxx.yyy.zzz.core.video.CoreVideo
import xxx.yyy.zzz.feature.drama.api.DramaEpisode

private const val GRID_COLUMNS = 2
private const val POSTER_ASPECT_RATIO = 0.78f
private const val PERCENT_MAX = 100
private const val CACHED_BADGE_COLOR = 0xFF2E7D32
private const val UNCACHED_BADGE_ALPHA = 0.56f
private const val PROGRESS_BADGE_COLOR = 0xFF1565C0
private const val SUBTITLE_WHITE_ALPHA = 0.86f
private const val CARD_CORNER_DP = 14
private const val BADGE_CORNER_DP = 8

private val posterPalettes: List<Pair<Color, Color>> =
    listOf(
        Color(0xFF1A237E) to Color(0xFF4A148C),
        Color(0xFF004D40) to Color(0xFF01579B),
        Color(0xFF880E4F) to Color(0xFF311B92),
        Color(0xFFBF360C) to Color(0xFF4E342E),
        Color(0xFF263238) to Color(0xFF1B5E20),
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
) {
    var refreshTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        refreshTick += 1
    }

    Column(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "剧场选集 · 《星夜契约》",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("theater_header_title"),
            )
            Text(
                text = "共 ${episodes.size} 集 · 点击任意集数压栈进入播放页",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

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
private fun TheaterEpisodeCard(
    episode: DramaEpisode,
    palette: Pair<Color, Color>,
    isCached: Boolean,
    progressPercent: Int,
    onClick: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(CARD_CORNER_DP.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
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
                .padding(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().align(Alignment.TopStart),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TheaterPosterTag(text = "第 ${episode.episodeNumber} 集", containerColor = Color.Black.copy(alpha = UNCACHED_BADGE_ALPHA))
            TheaterPosterTag(
                text = if (isCached) "已缓存" else "未缓存",
                containerColor = if (isCached) Color(CACHED_BADGE_COLOR) else Color.Black.copy(alpha = UNCACHED_BADGE_ALPHA),
            )
        }

        Column(
            modifier = Modifier.align(Alignment.BottomStart),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (progressPercent > 0) {
                TheaterPosterTag(text = "已看 $progressPercent%", containerColor = Color(PROGRESS_BADGE_COLOR))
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
private fun TheaterPosterTag(
    text: String,
    containerColor: Color,
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(BADGE_CORNER_DP.dp),
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun TheaterCardMeta(episode: DramaEpisode) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(10.dp),
    ) {
        Text(
            text = episode.synopsis,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(4.dp))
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
