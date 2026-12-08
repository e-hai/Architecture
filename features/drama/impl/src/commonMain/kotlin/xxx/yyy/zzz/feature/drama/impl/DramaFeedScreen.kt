@file:Suppress("LongParameterList")

package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.flow.distinctUntilChanged
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import xxx.yyy.zzz.core.ui.DramaColors
import xxx.yyy.zzz.core.ui.DramaMotion
import xxx.yyy.zzz.core.ui.DramaShapes
import xxx.yyy.zzz.core.ui.DramaSpacing
import xxx.yyy.zzz.core.ui.DramaStatusChip
import xxx.yyy.zzz.core.ui.DramaStatusTone
import xxx.yyy.zzz.core.ui.DramaStrokes
import xxx.yyy.zzz.core.ui.DramaTypeTokens
import xxx.yyy.zzz.core.video.DramaFeedMicroProgressBar
import xxx.yyy.zzz.core.video.DramaFeedPlayer
import xxx.yyy.zzz.core.video.DramaFeedPlayerHandle
import xxx.yyy.zzz.core.video.DramaPlaybackProgress
import xxx.yyy.zzz.core.video.rememberDramaFeedPlayerHandle
import xxx.yyy.zzz.feature.drama.api.DramaEpisode

private const val PAGE_OFFSCREEN_PRELOAD_COUNT = 1
private const val BOTTOM_SCRIM_HEADROOM_DP = 56
private const val RIGHT_RAIL_BOTTOM_OFFSET_DP = 64
private const val END_RAIL_RESERVE_DP = 76
private const val RESUME_PROMPT_END_RESERVE_DP = 60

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
@Suppress("LongParameterList")
@Composable
fun DramaFeedScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    initialEpisodeIndex: Int = 0,
    showBackButton: Boolean = true,
    instanceKeyPrefix: String = "feed",
    isPlaybackAllowed: Boolean = true,
    onOpenDramaInfo: ((String) -> Unit)? = null,
    viewModel: DramaFeedViewModel = koinViewModel(parameters = { parametersOf(initialEpisodeIndex) }),
    commentRepository: DramaCommentRepository = koinInject(),
    guardRepository: ContentGuardRepository = koinInject(),
) {
    val guardState by guardRepository.guardStateFlow.collectAsStateWithLifecycle(
        ContentGuardState(enabled = guardRepository.isGuardEnabledSync()),
    )
    val requestedEpisode = remember(initialEpisodeIndex) { DramaSampleCatalog.defaultEpisodes.getOrNull(initialEpisodeIndex) }
    if (showBackButton && isEpisodeBlocked(requestedEpisode, guardState.enabled)) {
        DramaGuardBlockedView(dramaTitle = requestedEpisode?.dramaTitle, onBack = onBack, modifier = modifier)
        return
    }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val commentStoreState by commentRepository.commentStateFlow.collectAsStateWithLifecycle(DramaCommentStoreState())
    val pagerState = rememberPagerState(initialPage = uiState.activeIndex) { uiState.episodes.size }
    val overlayState = rememberDramaOverlayState(viewModel)
    val activeEpisodeId = uiState.episodes.getOrNull(uiState.activeIndex)?.id
    val eventSink =
        rememberDramaFeedEventSink(
            onBack,
            viewModel,
            overlayState::openEpisodePicker,
            overlayState::toggleSpeedPanel,
            overlayState::openActionSheet,
            onOpenDramaInfo,
        )
    LaunchedEffect(overlayState.hasVisibleModal) { viewModel.onModalOverlayVisibilityChanged(overlayState.hasVisibleModal) }
    DramaFeedLifecycleEffects(
        pagerState,
        uiState.episodes.size,
        uiState.activeIndex,
        activeEpisodeId,
        instanceKeyPrefix,
        isPlaybackAllowed,
        guardState.enabled,
        viewModel::applyVisibleEpisodes,
        viewModel::onPageSettled,
        viewModel::onHostResumed,
        viewModel::onHostPaused,
    )
    DramaFeedViewport(
        uiState,
        pagerState,
        overlayState,
        viewModel::switchToIndex,
        viewModel::onSelectPlaybackSpeed,
        commentStoreState,
        commentRepository,
        activeEpisodeId,
        instanceKeyPrefix,
        isPlaybackAllowed,
        showBackButton,
        eventSink,
        modifier,
    )
}

@Suppress("LongParameterList")
@Composable
private fun DramaFeedViewport(
    uiState: DramaFeedUiState,
    pagerState: androidx.compose.foundation.pager.PagerState,
    overlayState: DramaOverlayState,
    onSwitchToIndex: (Int) -> Unit,
    onSelectPlaybackSpeed: (Float, DramaFeedPlayerHandle?) -> Unit,
    commentStoreState: DramaCommentStoreState,
    commentRepository: DramaCommentRepository,
    activeEpisodeId: String?,
    instanceKeyPrefix: String,
    isPlaybackAllowed: Boolean,
    showBackButton: Boolean,
    eventSink: DramaFeedEventSink,
    modifier: Modifier = Modifier,
) {
    val activeHandle = activeEpisodeId?.let { rememberDramaFeedPlayerHandle("${instanceKeyPrefix}_$it") }
    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        VerticalPager(
            state = pagerState,
            beyondViewportPageCount = PAGE_OFFSCREEN_PRELOAD_COUNT,
            modifier = Modifier.fillMaxSize().testTag("drama_feed_pager"),
        ) { pageIndex ->
            val hold = pageIndex == pagerState.settledPage && pagerState.settledPage != uiState.activeIndex
            val epCommentCount =
                remember(uiState.episodes[pageIndex].id, commentStoreState) {
                    computeEpisodeCommentCount(uiState.episodes[pageIndex].id, commentStoreState)
                }
            DramaFeedPagerItem(pageIndex, uiState, epCommentCount, instanceKeyPrefix, isPlaybackAllowed, hold, showBackButton, eventSink)
        }
        DramaFeedModalStack(
            uiState,
            pagerState,
            activeHandle,
            overlayState,
            onSwitchToIndex,
            onSelectPlaybackSpeed,
            commentStoreState,
            commentRepository,
        )
        DramaSpeedBoostBadge(visible = uiState.isLongPressBoostActive, modifier = Modifier.align(Alignment.TopCenter))
    }
}

@Suppress("LongParameterList")
@Composable
private fun DramaFeedPagerItem(
    pageIndex: Int,
    uiState: DramaFeedUiState,
    episodeCommentCount: Int,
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
                onDoubleTapLike = { eventSink.onDoubleTapLike(episode.id) },
                onToggleFollow = { eventSink.onToggleFollow(episode.dramaId) },
                onLongPressBoostStart = { eventSink.onLongPressBoostStart(handle) },
                onLongPressBoostEnd = { eventSink.onLongPressBoostEnd(handle) },
                onProgress = { snapshot -> eventSink.onProgress(episode.id, snapshot) },
                onScrubStart = { eventSink.onScrubStart(episode.id, handle) },
                onScrubPreview = { previewMs -> eventSink.onScrubPreview(episode.id, previewMs, handle) },
                onScrubEnd = { targetMs -> eventSink.onScrubEnd(episode.id, targetMs, handle) },
                onConfirmResume = { eventSink.onConfirmResume(episode.id, handle) },
                onSeekTo = { targetMs -> eventSink.onSeekTo(episode.id, targetMs, handle) },
                onCompleted = { eventSink.onComplete(episode.id) },
                onToggleAutoPlayNext = eventSink.onToggleAutoPlayNext,
                onOpenEpisodePicker = eventSink.onOpenEpisodePicker,
                onOpenSpeedPanel = eventSink.onOpenSpeedPanel,
                onOpenActionSheet = eventSink.onOpenActionSheet,
                onOpenDramaInfo = eventSink.onOpenDramaInfo?.let { handler -> { handler(episode.dramaId) } },
            )
        }

    DramaFeedPage(
        episode = episode,
        episodeCommentCount = episodeCommentCount,
        instanceKey = instanceKey,
        isActive = (pageIndex == uiState.activeIndex || holdDuringTransition) && isPlaybackAllowed,
        isPaused = episode.id in uiState.pausedIds,
        isCompleted = episode.id in uiState.completedEpisodeIds,
        isLastEpisode = pageIndex == uiState.episodes.lastIndex,
        isLiked = episode.id in uiState.likedIds,
        isFollowed = episode.dramaId in uiState.followedDramaIds,
        isCached = episode.id in uiState.cachedIds,
        showBackButton = showBackButton,
        controlsVisible = uiState.controlsVisible,
        playbackSpeed = uiState.effectivePlaybackSpeed,
        persistedPlaybackSpeed = uiState.playbackSpeed,
        autoPlayNext = uiState.autoPlayNext,
        progress = uiState.progressMap[episode.id] ?: DramaPlaybackProgress(),
        initialPositionMs = uiState.initialPositionsMs[episode.id] ?: 0L,
        resumePositionMs = uiState.resumePrompt?.takeIf { it.episodeId == episode.id }?.positionMs,
        handle = handle,
        prevVideoUrl = uiState.episodes.getOrNull(pageIndex - 1)?.videoUrl,
        nextVideoUrl = uiState.episodes.getOrNull(pageIndex + 1)?.videoUrl,
        actions = pageActions,
    )
}

@Suppress("LongParameterList")
@Composable
private fun DramaFeedLifecycleEffects(
    pagerState: androidx.compose.foundation.pager.PagerState,
    episodeCount: Int,
    activeIndex: Int,
    activeEpisodeId: String?,
    instanceKeyPrefix: String,
    isPlaybackAllowed: Boolean,
    guardEnabled: Boolean,
    onSyncVisibleEpisodes: (ImmutableList<DramaEpisode>) -> Unit,
    onPageSettle: (Int) -> Unit,
    onHostResume: () -> Unit,
    onHostPause: (DramaFeedPlayerHandle?) -> Unit,
) {
    val latestOnSyncVisible by androidx.compose.runtime.rememberUpdatedState(onSyncVisibleEpisodes)
    val latestOnPageSettle by androidx.compose.runtime.rememberUpdatedState(onPageSettle)
    val latestOnHostResume by androidx.compose.runtime.rememberUpdatedState(onHostResume)
    val latestOnHostPause by androidx.compose.runtime.rememberUpdatedState(onHostPause)
    val latestActiveEpisodeId by androidx.compose.runtime.rememberUpdatedState(activeEpisodeId)

    LaunchedEffect(guardEnabled) {
        latestOnSyncVisible(filterVisibleEpisodes(DramaSampleCatalog.defaultEpisodes, guardEnabled))
    }

    LaunchedEffect(pagerState, episodeCount) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { settled ->
                latestOnPageSettle(settled)
            }
    }

    LaunchedEffect(activeIndex, episodeCount) {
        if (activeIndex in 0 until episodeCount && pagerState.currentPage != activeIndex) {
            pagerState.animateScrollToPage(
                page = activeIndex,
                animationSpec = tween(durationMillis = CONTROLS_FADE_DURATION_MS, easing = DramaMotion.Easing),
            )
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
    val onDoubleTapLike: () -> Unit,
    val onToggleFollow: () -> Unit,
    val onLongPressBoostStart: () -> Unit,
    val onLongPressBoostEnd: () -> Unit,
    val onProgress: (DramaPlaybackProgress) -> Unit,
    val onScrubStart: () -> Unit,
    val onScrubPreview: (Long) -> Unit,
    val onScrubEnd: (Long) -> Unit,
    val onConfirmResume: () -> Unit,
    val onSeekTo: (Long) -> Unit,
    val onCompleted: () -> Unit,
    val onToggleAutoPlayNext: () -> Unit,
    val onOpenEpisodePicker: () -> Unit,
    val onOpenSpeedPanel: () -> Unit,
    val onOpenActionSheet: (DramaActionSheetType) -> Unit,
    val onOpenDramaInfo: (() -> Unit)? = null,
)

@Suppress("LongParameterList")
@Composable
private fun DramaFeedPage(
    episode: DramaEpisode,
    episodeCommentCount: Int,
    instanceKey: String,
    isActive: Boolean,
    isPaused: Boolean,
    isCompleted: Boolean,
    isLastEpisode: Boolean,
    isLiked: Boolean,
    isFollowed: Boolean,
    isCached: Boolean,
    showBackButton: Boolean,
    controlsVisible: Boolean,
    playbackSpeed: Float,
    persistedPlaybackSpeed: Float,
    autoPlayNext: Boolean,
    progress: DramaPlaybackProgress,
    initialPositionMs: Long,
    resumePositionMs: Long?,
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
            onDoubleTapLike = actions.onDoubleTapLike,
            onLongPressBoostStart = actions.onLongPressBoostStart,
            onLongPressBoostEnd = actions.onLongPressBoostEnd,
            onReplay = actions.onTogglePlayPause,
        )

        DramaFeedControlsOverlay(
            episode = episode,
            episodeCommentCount = episodeCommentCount,
            instanceKey = instanceKey,
            isPaused = isPaused,
            isCompleted = isCompleted,
            isLiked = isLiked,
            isFollowed = isFollowed,
            isCached = isCached,
            showBackButton = showBackButton,
            controlsVisible = controlsVisible,
            playbackSpeed = persistedPlaybackSpeed,
            autoPlayNext = autoPlayNext,
            progress = progress,
            resumePositionMs = resumePositionMs,
            actions = actions,
        )
    }
}

@Suppress("LongParameterList")
@Composable
private fun DramaFeedControlsOverlay(
    episode: DramaEpisode,
    episodeCommentCount: Int,
    instanceKey: String,
    isPaused: Boolean,
    isCompleted: Boolean,
    isLiked: Boolean,
    isFollowed: Boolean,
    isCached: Boolean,
    showBackButton: Boolean,
    controlsVisible: Boolean,
    playbackSpeed: Float,
    autoPlayNext: Boolean,
    progress: DramaPlaybackProgress,
    resumePositionMs: Long?,
    actions: DramaPageActions,
) {
    AnimatedVisibility(
        visible = controlsVisible,
        enter = fadeIn(animationSpec = tween(durationMillis = CONTROLS_FADE_DURATION_MS, easing = DramaMotion.Easing)),
        exit = fadeOut(animationSpec = tween(durationMillis = CONTROLS_FADE_DURATION_MS, easing = DramaMotion.Easing)),
    ) {
        Box(modifier = Modifier.fillMaxSize().testTag("drama_controls_layer_${episode.id}")) {
            DramaTopOverlay(
                episode = episode,
                isCached = isCached,
                showBackButton = showBackButton,
                playbackSpeed = playbackSpeed,
                resumePositionMs = resumePositionMs,
                onConfirmResume = actions.onConfirmResume,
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
            DramaBottomInfoOverlay(
                episode = episode,
                instanceKey = instanceKey,
                applyBottomInsets = showBackButton,
                progress = progress,
                autoPlayNext = autoPlayNext,
                onScrubStart = actions.onScrubStart,
                onScrubPreview = actions.onScrubPreview,
                onScrubEnd = actions.onScrubEnd,
                onSeekTo = actions.onSeekTo,
                onToggleAutoPlayNext = actions.onToggleAutoPlayNext,
                onOpenEpisodePicker = actions.onOpenEpisodePicker,
                onOpenDramaInfo = actions.onOpenDramaInfo,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
            DramaRightActionRail(
                episode = episode,
                commentCount = episodeCommentCount,
                isLiked = isLiked,
                isFollowed = isFollowed,
                applyBottomInsets = showBackButton,
                onToggleFollow = actions.onToggleFollow,
                onToggleLike = actions.onToggleLike,
                onOpenComment = { actions.onOpenActionSheet(DramaActionSheetType.COMMENT) },
                onOpenShare = { actions.onOpenActionSheet(DramaActionSheetType.SHARE) },
                modifier = Modifier.align(Alignment.BottomEnd),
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
    resumePositionMs: Long?,
    onConfirmResume: () -> Unit,
    onOpenSpeedPanel: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
                .padding(start = DramaSpacing.Lg, end = DramaSpacing.Lg, top = DramaSpacing.Lg, bottom = DramaSpacing.Sm),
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
                            .defaultMinSize(minWidth = MIN_INTERACTIVE_TARGET_DP.dp, minHeight = MIN_INTERACTIVE_TARGET_DP.dp)
                            .testTag("drama_back_button")
                            .clickable(onClick = onBack),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Surface(
                        color = DramaColors.OverlayGlassTranslucent,
                        shape = DramaShapes.Pill,
                        border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
                    ) {
                        Text(
                            text = "← 返回",
                            color = DramaColors.TextPrimary,
                            fontSize = DramaTypeTokens.BodySize,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = DramaSpacing.Md, vertical = 6.dp),
                        )
                    }
                }
            } else {
                DramaTopStatusBadges(episode = episode, isCached = isCached)
            }
            PlaybackSpeedCapsule(playbackSpeed = playbackSpeed, onClick = onOpenSpeedPanel)
        }
        if (showBackButton) {
            DramaTopStatusBadges(episode = episode, isCached = isCached, modifier = Modifier.padding(top = DramaSpacing.Xs))
        }
        DramaResumePromptBanner(
            resumePositionMs = resumePositionMs,
            onConfirm = onConfirmResume,
            modifier = Modifier.padding(top = DramaSpacing.Sm, end = RESUME_PROMPT_END_RESERVE_DP.dp),
        )
    }
}

@Suppress("LongParameterList")
@Composable
private fun DramaRightActionRail(
    episode: DramaEpisode,
    commentCount: Int,
    isLiked: Boolean,
    isFollowed: Boolean,
    applyBottomInsets: Boolean,
    onToggleFollow: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenComment: () -> Unit,
    onOpenShare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val displayedLikes = episode.metrics.likeCount + if (isLiked) 1 else 0
    val bottomSafeInsets =
        WindowInsets.navigationBars.union(
            WindowInsets.mandatorySystemGestures.only(WindowInsetsSides.Bottom),
        )
    val insetsModifier = if (applyBottomInsets) modifier.windowInsetsPadding(bottomSafeInsets) else modifier
    Column(
        modifier = insetsModifier.padding(end = DramaSpacing.Md, bottom = RIGHT_RAIL_BOTTOM_OFFSET_DP.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DramaSpacing.Xs),
    ) {
        val followLabel = if (isFollowed) "已追" else "追剧"
        val likeLabel = formatCompactCount(displayedLikes.toLong())
        val commentLabel = formatCompactCount(commentCount.toLong())
        val shareLabel = formatCompactCount(episode.metrics.shareCount.toLong())
        DramaActionItem(
            iconType = DramaRailIconType.FOLLOW,
            isActive = isFollowed,
            label = followLabel,
            modifier =
                Modifier
                    .testTag("drama_follow_button_${episode.dramaId}")
                    .semantics { contentDescription = if (isFollowed) "已追剧" else "追剧" }
                    .clickable(onClick = onToggleFollow),
        )
        DramaActionItem(
            iconType = DramaRailIconType.LIKE,
            isActive = isLiked,
            label = likeLabel,
            modifier =
                Modifier
                    .testTag("drama_like_button_${episode.id}")
                    .semantics { contentDescription = if (isLiked) "已赞 $likeLabel" else "点赞 $likeLabel" }
                    .clickable(onClick = onToggleLike),
        )
        DramaActionItem(
            iconType = DramaRailIconType.COMMENT,
            isActive = false,
            label = commentLabel,
            modifier =
                Modifier
                    .testTag("drama_comment_button_${episode.id}")
                    .semantics { contentDescription = "评论 $commentLabel" }
                    .clickable(onClick = onOpenComment),
        )
        DramaActionItem(
            iconType = DramaRailIconType.SHARE,
            isActive = false,
            label = shareLabel,
            modifier =
                Modifier
                    .testTag("drama_share_button_${episode.id}")
                    .semantics { contentDescription = "分享 $shareLabel" }
                    .clickable(onClick = onOpenShare),
        )
        DramaStatusChip(label = "EP ${episode.episodeNumber}", tone = DramaStatusTone.NEUTRAL)
    }
}

@Composable
private fun DramaActionItem(
    iconType: DramaRailIconType,
    isActive: Boolean,
    label: String,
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
        DramaRailVectorIcon(type = iconType, isActive = isActive)
        Spacer(modifier = Modifier.height(DramaSpacing.Xs))
        Text(
            text = label,
            color = DramaColors.TextPrimary,
            fontSize = DramaTypeTokens.ChipSize,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            style = LocalTextStyle.current.copy(shadow = DramaTypeTokens.TextShadow),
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
    onScrubStart: () -> Unit,
    onScrubPreview: (Long) -> Unit,
    onScrubEnd: (Long) -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleAutoPlayNext: () -> Unit,
    onOpenEpisodePicker: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenDramaInfo: (() -> Unit)? = null,
) {
    val bottomSafeInsets =
        WindowInsets.navigationBars.union(
            WindowInsets.mandatorySystemGestures.only(WindowInsetsSides.Bottom),
        )
    Box(modifier = modifier.fillMaxWidth()) {
        DramaBottomScrimLayer(modifier = Modifier.matchParentSize())
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .let { base -> if (applyBottomInsets) base.windowInsetsPadding(bottomSafeInsets) else base }
                    .padding(top = BOTTOM_SCRIM_HEADROOM_DP.dp),
        ) {
            DramaBottomTextColumn(episode = episode, onClick = onOpenDramaInfo)

            DramaEpisodePickerBar(
                episodeNumber = episode.episodeNumber,
                totalEpisodes = episode.totalEpisodes,
                autoPlayNext = autoPlayNext,
                onToggleAutoPlayNext = onToggleAutoPlayNext,
                onOpenEpisodePicker = onOpenEpisodePicker,
            )

            Spacer(modifier = Modifier.height(DramaSpacing.ProgressTopGap))

            val effectiveDurationMs = if (progress.durationMs > 0L) progress.durationMs else episode.durationMs
            DramaFeedMicroProgressBar(
                positionMs = progress.positionMs,
                bufferedMs = progress.bufferedMs,
                durationMs = effectiveDurationMs,
                onSeekTo = onSeekTo,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(MIN_INTERACTIVE_TARGET_DP.dp)
                        .testTag("drama_micro_progress_${episode.id}"),
                instanceKey = instanceKey,
                onScrubStart = onScrubStart,
                onScrubChange = onScrubPreview,
                onScrubEnd = onScrubEnd,
            )

            Spacer(modifier = Modifier.height(DramaSpacing.ProgressBottomGap))
        }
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
        modifier = Modifier.fillMaxWidth().padding(start = DramaSpacing.Lg, end = END_RAIL_RESERVE_DP.dp),
        verticalArrangement = Arrangement.spacedBy(DramaSpacing.Xs),
        horizontalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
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
                color = DramaColors.OverlayGlassTranslucent,
                shape = DramaShapes.Pill,
                border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
            ) {
                Text(
                    text = "≡ 选集 · 第 $episodeNumber/$totalEpisodes 集 ▾",
                    color = DramaColors.TextPrimary,
                    fontSize = DramaTypeTokens.ChipSize,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = DramaSpacing.Md, vertical = 6.dp),
                )
            }
        }
        AutoPlayToggleChip(enabled = autoPlayNext, onToggle = onToggleAutoPlayNext)
    }
}
