package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.distinctUntilChanged
import org.koin.compose.viewmodel.koinViewModel
import xxx.yyy.zzz.core.video.DramaFeedMicroProgressBar
import xxx.yyy.zzz.core.video.DramaFeedPlayer
import xxx.yyy.zzz.core.video.DramaFeedPlayerHandle
import xxx.yyy.zzz.core.video.DramaPlaybackProgress
import xxx.yyy.zzz.core.video.rememberDramaFeedPlayerHandle
import xxx.yyy.zzz.feature.drama.api.DramaEpisode

private const val PAGE_OFFSCREEN_PRELOAD_COUNT = 1
private const val TOP_CHIP_ALPHA = 0.48f
private const val PAUSE_CIRCLE_ALPHA = 0.56f
private const val BOTTOM_SCRIM_ALPHA = 0.72f
private const val SUBTITLE_TEXT_ALPHA = 0.85f
private const val LIKE_ACTIVE_COLOR = 0xFFFF3868
private const val CACHED_CHIP_COLOR = 0xFF2E7D32
private const val THOUSAND_THRESHOLD = 1000
private const val TENTH_MOD = 10
private const val HUNDRED_DIVISOR = 100

/**
 * 短剧竖滑 Feed 全屏页面（P0 骨架）。
 * 集成 `VerticalPager` 上下滑切集、双端原生播放器、右侧信息栏与底部微型拖拽进度条。
 *
 * @param onBack 返回上一页回调
 * @param modifier Compose 布局修饰符
 * @param viewModel 短剧 Feed 状态管理 ViewModel
 */
@Composable
fun DramaFeedScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DramaFeedViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pagerState = rememberPagerState(initialPage = uiState.activeIndex) { uiState.episodes.size }

    LaunchedEffect(pagerState, uiState.episodes.size) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { settled ->
                viewModel.onPageSettled(settled)
            }
    }

    Box(
        modifier = modifier.fillMaxSize().background(Color.Black),
    ) {
        VerticalPager(
            state = pagerState,
            beyondViewportPageCount = PAGE_OFFSCREEN_PRELOAD_COUNT,
            modifier = Modifier.fillMaxSize().testTag("drama_feed_pager"),
        ) { pageIndex ->
            val episode = uiState.episodes[pageIndex]
            val handle = rememberDramaFeedPlayerHandle(episode.id)
            val progress = uiState.progressMap[episode.id] ?: DramaPlaybackProgress()
            val isPaused = episode.id in uiState.pausedIds
            val isLiked = episode.id in uiState.likedIds
            val isCached = episode.id in uiState.cachedIds
            val initialPosMs = uiState.initialPositionsMs[episode.id] ?: 0L

            val nextUrl = uiState.episodes.getOrNull(pageIndex + 1)?.videoUrl
            val prevUrl = uiState.episodes.getOrNull(pageIndex - 1)?.videoUrl
            val pageActions =
                remember(episode.id, handle, onBack) {
                    DramaPageActions(
                        onBack = onBack,
                        onTogglePlayPause = { viewModel.onTogglePlayPause(episode.id, handle) },
                        onToggleLike = { viewModel.onToggleLike(episode.id) },
                        onProgress = { snapshot -> viewModel.onProgressUpdate(episode.id, snapshot) },
                        onSeekTo = { targetMs -> viewModel.onSeekTo(episode.id, targetMs, handle) },
                    )
                }

            DramaFeedPage(
                episode = episode,
                isActive = pageIndex == uiState.activeIndex,
                isPaused = isPaused,
                isLiked = isLiked,
                isCached = isCached,
                progress = progress,
                initialPositionMs = initialPosMs,
                handle = handle,
                prevVideoUrl = prevUrl,
                nextVideoUrl = nextUrl,
                actions = pageActions,
            )
        }
    }
}

private data class DramaPageActions(
    val onBack: () -> Unit,
    val onTogglePlayPause: () -> Unit,
    val onToggleLike: () -> Unit,
    val onProgress: (DramaPlaybackProgress) -> Unit,
    val onSeekTo: (Long) -> Unit,
)

@Suppress("LongParameterList")
@Composable
private fun DramaFeedPage(
    episode: DramaEpisode,
    isActive: Boolean,
    isPaused: Boolean,
    isLiked: Boolean,
    isCached: Boolean,
    progress: DramaPlaybackProgress,
    initialPositionMs: Long,
    handle: DramaFeedPlayerHandle,
    prevVideoUrl: String?,
    nextVideoUrl: String?,
    actions: DramaPageActions,
) {
    LaunchedEffect(isActive, handle, prevVideoUrl, nextVideoUrl) {
        if (isActive) {
            handle.preloadNext(nextUrl = nextVideoUrl, prevUrl = prevVideoUrl)
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        DramaFeedPlayer(
            videoUrl = episode.videoUrl,
            onProgress = actions.onProgress,
            modifier = Modifier.fillMaxSize(),
            instanceKey = episode.id,
            isActive = isActive,
            initialPositionMs = initialPositionMs,
        )

        DramaTapGestureLayer(
            episodeId = episode.id,
            isPaused = isPaused,
            onTogglePlayPause = actions.onTogglePlayPause,
        )

        DramaTopOverlay(
            episode = episode,
            isCached = isCached,
            onBack = actions.onBack,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        DramaRightActionRail(
            episode = episode,
            isLiked = isLiked,
            onToggleLike = actions.onToggleLike,
            modifier = Modifier.align(Alignment.BottomEnd),
        )

        DramaBottomInfoOverlay(
            episode = episode,
            progress = progress,
            onSeekTo = actions.onSeekTo,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

@Composable
private fun DramaTapGestureLayer(
    episodeId: String,
    isPaused: Boolean,
    onTogglePlayPause: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .testTag("drama_tap_layer_$episodeId")
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onTogglePlayPause,
                ),
        contentAlignment = Alignment.Center,
    ) {
        if (isPaused) {
            Box(
                modifier =
                    Modifier
                        .size(72.dp)
                        .background(Color.Black.copy(alpha = PAUSE_CIRCLE_ALPHA), CircleShape)
                        .testTag("drama_pause_indicator"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "▶",
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun DramaTopOverlay(
    episode: DramaEpisode,
    isCached: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            color = Color.Black.copy(alpha = TOP_CHIP_ALPHA),
            shape = CircleShape,
            modifier = Modifier.testTag("drama_back_button").clickable(onClick = onBack),
        ) {
            Text(
                text = "← 返回",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                color = Color.Black.copy(alpha = TOP_CHIP_ALPHA),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("drama_episode_badge"),
            ) {
                Text(
                    text = "第 ${episode.episodeNumber}/${episode.totalEpisodes} 集",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
            Surface(
                color =
                    if (isCached) {
                        Color(CACHED_CHIP_COLOR).copy(alpha = TOP_CHIP_ALPHA)
                    } else {
                        Color.Black.copy(alpha = TOP_CHIP_ALPHA)
                    },
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(
                    text = if (isCached) "已缓存" else "流式缓冲",
                    color = Color.White,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
    }
}

@Composable
private fun DramaRightActionRail(
    episode: DramaEpisode,
    isLiked: Boolean,
    onToggleLike: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val displayedLikes = episode.metrics.likeCount + if (isLiked) 1 else 0
    Column(
        modifier =
            modifier
                .navigationBarsPadding()
                .padding(end = 14.dp, bottom = 76.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        DramaActionItem(
            icon = if (isLiked) "♥" else "♡",
            label = formatActionCount(displayedLikes),
            iconTint = if (isLiked) Color(LIKE_ACTIVE_COLOR) else Color.White,
            modifier = Modifier.testTag("drama_like_button_${episode.id}").clickable(onClick = onToggleLike),
        )
        DramaActionItem(
            icon = "💬",
            label = formatActionCount(episode.metrics.commentCount),
            iconTint = Color.White,
        )
        DramaActionItem(
            icon = "↗",
            label = formatActionCount(episode.metrics.shareCount),
            iconTint = Color.White,
        )
        Surface(
            color = Color.Black.copy(alpha = TOP_CHIP_ALPHA),
            shape = RoundedCornerShape(10.dp),
        ) {
            Text(
                text = "EP ${episode.episodeNumber}",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            )
        }
    }
}

@Composable
private fun DramaActionItem(
    icon: String,
    label: String,
    iconTint: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = icon,
            color = iconTint,
            fontSize = 26.sp,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun DramaBottomInfoOverlay(
    episode: DramaEpisode,
    progress: DramaPlaybackProgress,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = BOTTOM_SCRIM_ALPHA)),
                    ),
                ).navigationBarsPadding()
                .padding(top = 24.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 84.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "《${episode.dramaTitle}》 · ${episode.episodeTitle}",
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = episode.synopsis,
                color = Color.White.copy(alpha = SUBTITLE_TEXT_ALPHA),
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        DramaFeedMicroProgressBar(
            positionMs = progress.positionMs,
            bufferedMs = progress.bufferedMs,
            durationMs = progress.durationMs,
            onSeekTo = onSeekTo,
            modifier = Modifier.fillMaxWidth().height(36.dp).testTag("drama_micro_progress_${episode.id}"),
            instanceKey = episode.id,
        )
    }
}

private fun formatActionCount(count: Int): String =
    if (count >= THOUSAND_THRESHOLD) {
        val whole = count / THOUSAND_THRESHOLD
        val decimal = (count % THOUSAND_THRESHOLD) / HUNDRED_DIVISOR
        if (decimal % TENTH_MOD == 0) "${whole}k" else "$whole.${decimal}k"
    } else {
        count.toString()
    }
