@file:Suppress("LongParameterList")

package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.mandatorySystemGestures
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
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
import org.koin.core.parameter.parametersOf
import xxx.yyy.zzz.core.video.DramaFeedMicroProgressBar
import xxx.yyy.zzz.core.video.DramaFeedPlayer
import xxx.yyy.zzz.core.video.DramaFeedPlayerHandle
import xxx.yyy.zzz.core.video.DramaPlaybackProgress
import xxx.yyy.zzz.core.video.rememberDramaFeedPlayerHandle
import xxx.yyy.zzz.feature.drama.api.DramaEpisode

private const val PAGE_OFFSCREEN_PRELOAD_COUNT = 1
private const val TOP_CHIP_ALPHA = 0.48f
private const val BOTTOM_SCRIM_ALPHA = 0.72f
private const val SUBTITLE_TEXT_ALPHA = 0.85f
private const val PICKER_BUTTON_BG_ALPHA = 0.16f
private const val LIKE_ACTIVE_COLOR = 0xFFFF3868
private const val THOUSAND_THRESHOLD = 1000
private const val TENTH_MOD = 10
private const val HUNDRED_DIVISOR = 100

/**
 * 短剧竖滑 Feed 全屏页面。
 * 集成 `VerticalPager` 上下滑切集、双端原生播放器、右侧信息栏、底部微型拖拽进度条与切 Tab 自动暂停/续播。
 *
 * @param onBack 返回上一页回调
 * @param modifier Compose 布局修饰符
 * @param initialEpisodeIndex 起始定位的剧集索引（从 0 开始）
 * @param showBackButton 是否显示左上角返回按钮（首页推荐 Tab 为 false，剧场压栈详情页为 true）
 * @param instanceKeyPrefix 播放器实例前缀，区分首页推荐与剧场详情堆栈
 * @param isPlaybackAllowed 当前是否允许播放（被顶层浮层遮挡时自动暂停并保存断点）
 * @param viewModel 短剧 Feed 状态管理 ViewModel
 */
@Composable
fun DramaFeedScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    initialEpisodeIndex: Int = 0,
    showBackButton: Boolean = true,
    instanceKeyPrefix: String = "feed",
    isPlaybackAllowed: Boolean = true,
    viewModel: DramaFeedViewModel = koinViewModel(parameters = { parametersOf(initialEpisodeIndex) }),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pagerState = rememberPagerState(initialPage = uiState.activeIndex) { uiState.episodes.size }
    var isEpisodePickerOpen by rememberSaveable { mutableStateOf(false) }
    var isSpeedPanelOpen by rememberSaveable { mutableStateOf(false) }
    val activeEpisodeId = uiState.episodes.getOrNull(uiState.activeIndex)?.id
    val activeHandle = activeEpisodeId?.let { rememberDramaFeedPlayerHandle("${instanceKeyPrefix}_$it") }
    val eventSink =
        rememberDramaFeedEventSink(
            onBack = onBack,
            viewModel = viewModel,
            onOpenEpisodePicker = {
                viewModel.flushActiveProgress()
                viewModel.onControlsInteraction()
                isSpeedPanelOpen = false
                isEpisodePickerOpen = true
            },
            onOpenSpeedPanel = {
                viewModel.onControlsInteraction()
                isSpeedPanelOpen = !isSpeedPanelOpen
            },
        )
    LaunchedEffect(isEpisodePickerOpen, isSpeedPanelOpen) {
        viewModel.onModalOverlayVisibilityChanged(isEpisodePickerOpen || isSpeedPanelOpen)
    }
    DramaFeedLifecycleEffects(
        pagerState,
        uiState.episodes.size,
        uiState.activeIndex,
        activeEpisodeId,
        instanceKeyPrefix,
        isPlaybackAllowed,
        viewModel::onPageSettled,
        viewModel::onHostResumed,
        viewModel::onHostPaused,
    )
    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        VerticalPager(
            state = pagerState,
            beyondViewportPageCount = PAGE_OFFSCREEN_PRELOAD_COUNT,
            modifier = Modifier.fillMaxSize().testTag("drama_feed_pager"),
        ) { pageIndex ->
            val hold = pageIndex == pagerState.settledPage && pagerState.settledPage != uiState.activeIndex
            DramaFeedPagerItem(pageIndex, uiState, instanceKeyPrefix, isPlaybackAllowed, hold, showBackButton, eventSink)
        }
        DramaFeedOverlays(
            uiState,
            pagerState,
            activeHandle,
            isEpisodePickerOpen,
            isSpeedPanelOpen,
            onSwitchToIndex = viewModel::switchToIndex,
            onDismissEpisodePicker = { isEpisodePickerOpen = false },
            onSelectSpeed = viewModel::onSelectPlaybackSpeed,
            onDismissSpeedPanel = { isSpeedPanelOpen = false },
        )
    }
}

@Composable
private fun DramaFeedPagerItem(
    pageIndex: Int,
    uiState: DramaFeedUiState,
    instanceKeyPrefix: String,
    isPlaybackAllowed: Boolean,
    holdDuringTransition: Boolean,
    showBackButton: Boolean,
    eventSink: DramaFeedEventSink,
) {
    val episode = uiState.episodes[pageIndex]
    val instanceKey = "${instanceKeyPrefix}_${episode.id}"
    val handle = rememberDramaFeedPlayerHandle(instanceKey)
    val pageActions =
        remember(episode.id, handle, eventSink) {
            DramaPageActions(
                onBack = eventSink.onBack,
                onToggleControls = eventSink.onToggleControls,
                onTogglePlayPause = { eventSink.onTogglePlayPause(episode.id, handle) },
                onToggleLike = { eventSink.onToggleLike(episode.id) },
                onProgress = { snapshot -> eventSink.onProgress(episode.id, snapshot) },
                onSeekTo = { targetMs -> eventSink.onSeekTo(episode.id, targetMs, handle) },
                onCompleted = { eventSink.onComplete(episode.id) },
                onToggleAutoPlayNext = eventSink.onToggleAutoPlayNext,
                onOpenEpisodePicker = eventSink.onOpenEpisodePicker,
                onOpenSpeedPanel = eventSink.onOpenSpeedPanel,
            )
        }

    DramaFeedPage(
        episode = episode,
        instanceKey = instanceKey,
        isActive = (pageIndex == uiState.activeIndex || holdDuringTransition) && isPlaybackAllowed,
        isPaused = episode.id in uiState.pausedIds,
        isCompleted = episode.id in uiState.completedEpisodeIds,
        isLastEpisode = pageIndex == uiState.episodes.lastIndex,
        isLiked = episode.id in uiState.likedIds,
        isCached = episode.id in uiState.cachedIds,
        showBackButton = showBackButton,
        controlsVisible = uiState.controlsVisible,
        playbackSpeed = uiState.playbackSpeed,
        autoPlayNext = uiState.autoPlayNext,
        progress = uiState.progressMap[episode.id] ?: DramaPlaybackProgress(),
        initialPositionMs = uiState.initialPositionsMs[episode.id] ?: 0L,
        handle = handle,
        prevVideoUrl = uiState.episodes.getOrNull(pageIndex - 1)?.videoUrl,
        nextVideoUrl = uiState.episodes.getOrNull(pageIndex + 1)?.videoUrl,
        actions = pageActions,
    )
}

@Composable
private fun DramaFeedLifecycleEffects(
    pagerState: androidx.compose.foundation.pager.PagerState,
    episodeCount: Int,
    activeIndex: Int,
    activeEpisodeId: String?,
    instanceKeyPrefix: String,
    isPlaybackAllowed: Boolean,
    onPageSettle: (Int) -> Unit,
    onHostResume: () -> Unit,
    onHostPause: (DramaFeedPlayerHandle?) -> Unit,
) {
    val latestOnPageSettle by androidx.compose.runtime.rememberUpdatedState(onPageSettle)
    val latestOnHostResume by androidx.compose.runtime.rememberUpdatedState(onHostResume)
    val latestOnHostPause by androidx.compose.runtime.rememberUpdatedState(onHostPause)
    val latestActiveEpisodeId by androidx.compose.runtime.rememberUpdatedState(activeEpisodeId)

    LaunchedEffect(pagerState, episodeCount) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { settled ->
                latestOnPageSettle(settled)
            }
    }

    LaunchedEffect(activeIndex, episodeCount) {
        if (activeIndex in 0 until episodeCount && pagerState.currentPage != activeIndex) {
            pagerState.animateScrollToPage(activeIndex)
        }
    }

    LaunchedEffect(Unit) {
        latestOnHostResume()
    }

    LaunchedEffect(isPlaybackAllowed, activeIndex) {
        val epId = latestActiveEpisodeId ?: return@LaunchedEffect
        val handle = DramaFeedPlayerHandle("${instanceKeyPrefix}_$epId")
        if (isPlaybackAllowed) {
            latestOnHostResume()
        } else {
            latestOnHostPause(handle)
        }
    }

    DisposableEffect(instanceKeyPrefix) {
        onDispose {
            val handle = latestActiveEpisodeId?.let { DramaFeedPlayerHandle("${instanceKeyPrefix}_$it") }
            latestOnHostPause(handle)
        }
    }
}

private data class DramaPageActions(
    val onBack: () -> Unit,
    val onToggleControls: () -> Unit,
    val onTogglePlayPause: () -> Unit,
    val onToggleLike: () -> Unit,
    val onProgress: (DramaPlaybackProgress) -> Unit,
    val onSeekTo: (Long) -> Unit,
    val onCompleted: () -> Unit,
    val onToggleAutoPlayNext: () -> Unit,
    val onOpenEpisodePicker: () -> Unit,
    val onOpenSpeedPanel: () -> Unit,
)

@Composable
private fun DramaFeedPage(
    episode: DramaEpisode,
    instanceKey: String,
    isActive: Boolean,
    isPaused: Boolean,
    isCompleted: Boolean,
    isLastEpisode: Boolean,
    isLiked: Boolean,
    isCached: Boolean,
    showBackButton: Boolean,
    controlsVisible: Boolean,
    playbackSpeed: Float,
    autoPlayNext: Boolean,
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
            modifier = Modifier.fillMaxSize().clipToBounds(),
            instanceKey = instanceKey,
            isActive = isActive,
            initialPositionMs = initialPositionMs,
            playbackSpeed = playbackSpeed,
            onComplete = actions.onCompleted,
        )

        DramaTapGestureLayer(
            episode = episode,
            isCompleted = isCompleted,
            isLastEpisode = isLastEpisode,
            onToggleControls = actions.onToggleControls,
            onReplay = actions.onTogglePlayPause,
        )

        DramaFeedControlsOverlay(
            episode = episode,
            instanceKey = instanceKey,
            isPaused = isPaused,
            isCompleted = isCompleted,
            isLiked = isLiked,
            isCached = isCached,
            showBackButton = showBackButton,
            controlsVisible = controlsVisible,
            playbackSpeed = playbackSpeed,
            autoPlayNext = autoPlayNext,
            progress = progress,
            actions = actions,
        )
    }
}

@Composable
private fun DramaFeedControlsOverlay(
    episode: DramaEpisode,
    instanceKey: String,
    isPaused: Boolean,
    isCompleted: Boolean,
    isLiked: Boolean,
    isCached: Boolean,
    showBackButton: Boolean,
    controlsVisible: Boolean,
    playbackSpeed: Float,
    autoPlayNext: Boolean,
    progress: DramaPlaybackProgress,
    actions: DramaPageActions,
) {
    AnimatedVisibility(
        visible = controlsVisible,
        enter = fadeIn(animationSpec = tween(durationMillis = CONTROLS_FADE_DURATION_MS)),
        exit = fadeOut(animationSpec = tween(durationMillis = CONTROLS_FADE_DURATION_MS)),
    ) {
        Box(modifier = Modifier.fillMaxSize().testTag("drama_controls_layer_${episode.id}")) {
            DramaTopOverlay(
                episode = episode,
                isCached = isCached,
                showBackButton = showBackButton,
                playbackSpeed = playbackSpeed,
                onOpenSpeedPanel = actions.onOpenSpeedPanel,
                onBack = actions.onBack,
                modifier = Modifier.align(Alignment.TopCenter),
            )
            if (!isCompleted) {
                DramaCenterPlayPauseButton(
                    isPaused = isPaused,
                    onTogglePlayPause = actions.onTogglePlayPause,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            DramaRightActionRail(
                episode = episode,
                isLiked = isLiked,
                applyBottomInsets = showBackButton,
                onToggleLike = actions.onToggleLike,
                modifier = Modifier.align(Alignment.BottomEnd),
            )
            DramaBottomInfoOverlay(
                episode = episode,
                instanceKey = instanceKey,
                applyBottomInsets = showBackButton,
                progress = progress,
                autoPlayNext = autoPlayNext,
                onSeekTo = actions.onSeekTo,
                onToggleAutoPlayNext = actions.onToggleAutoPlayNext,
                onOpenEpisodePicker = actions.onOpenEpisodePicker,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

@Composable
private fun DramaTopOverlay(
    episode: DramaEpisode,
    isCached: Boolean,
    showBackButton: Boolean,
    playbackSpeed: Float,
    onOpenSpeedPanel: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showBackButton) {
                Box(
                    modifier =
                        Modifier
                            .defaultMinSize(
                                minWidth = MIN_INTERACTIVE_TARGET_DP.dp,
                                minHeight = MIN_INTERACTIVE_TARGET_DP.dp,
                            ).testTag("drama_back_button")
                            .clickable(onClick = onBack),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Surface(
                        color = Color.Black.copy(alpha = TOP_CHIP_ALPHA),
                        shape = CircleShape,
                    ) {
                        Text(
                            text = "← 返回",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            } else {
                DramaTopStatusBadges(episode = episode, isCached = isCached)
            }
            PlaybackSpeedCapsule(playbackSpeed = playbackSpeed, onClick = onOpenSpeedPanel)
        }
        if (showBackButton) {
            DramaTopStatusBadges(
                episode = episode,
                isCached = isCached,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun DramaRightActionRail(
    episode: DramaEpisode,
    isLiked: Boolean,
    applyBottomInsets: Boolean,
    onToggleLike: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val displayedLikes = episode.metrics.likeCount + if (isLiked) 1 else 0
    val bottomSafeInsets =
        WindowInsets.navigationBars.union(
            WindowInsets.mandatorySystemGestures.only(WindowInsetsSides.Bottom),
        )
    val insetsModifier = if (applyBottomInsets) modifier.windowInsetsPadding(bottomSafeInsets) else modifier
    Column(
        modifier = insetsModifier.padding(end = 12.dp, bottom = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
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
                maxLines = 1,
                softWrap = false,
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
        modifier =
            modifier.defaultMinSize(
                minWidth = MIN_INTERACTIVE_TARGET_DP.dp,
                minHeight = MIN_INTERACTIVE_TARGET_DP.dp,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = icon,
            color = iconTint,
            fontSize = 24.sp,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun DramaBottomInfoOverlay(
    episode: DramaEpisode,
    instanceKey: String,
    applyBottomInsets: Boolean,
    progress: DramaPlaybackProgress,
    autoPlayNext: Boolean,
    onSeekTo: (Long) -> Unit,
    onToggleAutoPlayNext: () -> Unit,
    onOpenEpisodePicker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bottomSafeInsets =
        WindowInsets.navigationBars.union(
            WindowInsets.mandatorySystemGestures.only(WindowInsetsSides.Bottom),
        )
    val insetsModifier =
        modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = BOTTOM_SCRIM_ALPHA)),
                ),
            ).let { base -> if (applyBottomInsets) base.windowInsetsPadding(bottomSafeInsets) else base }

    Column(
        modifier = insetsModifier.padding(top = 16.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 76.dp, bottom = 4.dp),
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

        DramaEpisodePickerBar(
            episodeNumber = episode.episodeNumber,
            totalEpisodes = episode.totalEpisodes,
            autoPlayNext = autoPlayNext,
            onToggleAutoPlayNext = onToggleAutoPlayNext,
            onOpenEpisodePicker = onOpenEpisodePicker,
        )

        DramaFeedMicroProgressBar(
            positionMs = progress.positionMs,
            bufferedMs = progress.bufferedMs,
            durationMs = progress.durationMs,
            onSeekTo = onSeekTo,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(MIN_INTERACTIVE_TARGET_DP.dp)
                    .testTag("drama_micro_progress_${episode.id}"),
            instanceKey = instanceKey,
        )
    }
}

@Composable
private fun DramaEpisodePickerBar(
    episodeNumber: Int,
    totalEpisodes: Int,
    autoPlayNext: Boolean,
    onToggleAutoPlayNext: () -> Unit,
    onOpenEpisodePicker: () -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 76.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .defaultMinSize(
                        minWidth = MIN_INTERACTIVE_TARGET_DP.dp,
                        minHeight = MIN_INTERACTIVE_TARGET_DP.dp,
                    ).testTag("drama_episode_picker_button")
                    .clickable(onClick = onOpenEpisodePicker),
            contentAlignment = Alignment.CenterStart,
        ) {
            Surface(
                color = Color.White.copy(alpha = PICKER_BUTTON_BG_ALPHA),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(
                    text = "≡ 选集 · 第 $episodeNumber/$totalEpisodes 集 ▾",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
        AutoPlayToggleChip(enabled = autoPlayNext, onToggle = onToggleAutoPlayNext)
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
