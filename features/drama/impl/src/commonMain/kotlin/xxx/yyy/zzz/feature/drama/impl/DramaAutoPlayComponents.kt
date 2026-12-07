package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import xxx.yyy.zzz.core.ui.DramaColors
import xxx.yyy.zzz.core.ui.DramaMotion
import xxx.yyy.zzz.core.ui.DramaShapes
import xxx.yyy.zzz.core.ui.DramaSpacing
import xxx.yyy.zzz.core.ui.DramaStatusChip
import xxx.yyy.zzz.core.ui.DramaStatusTone
import xxx.yyy.zzz.core.ui.DramaStrokes
import xxx.yyy.zzz.core.ui.DramaTypeTokens
import xxx.yyy.zzz.core.video.DramaFeedPlayerHandle
import xxx.yyy.zzz.core.video.DramaPlaybackProgress
import xxx.yyy.zzz.core.video.formatDramaTimestamp
import xxx.yyy.zzz.feature.drama.api.DramaEpisode

private const val TOGGLE_ON_ALPHA = 0.88f
private const val OVERLAY_MAX_WIDTH_DP = 280
private const val PLAY_PAUSE_BG_ALPHA = 0.58f
private const val PLAY_PAUSE_BUTTON_SIZE_DP = 72
private const val PLAY_PAUSE_ICON_SP = 24
private const val PAUSE_BAR_GAP_DP = 6
private const val PAUSE_BAR_WIDTH_DP = 5
private const val PAUSE_BAR_HEIGHT_DP = 22
private const val PAUSE_BAR_CORNER_DP = 2
private const val SCRIM_RAIL_CLEARANCE_DP = 48
private const val SCRIM_HORIZONTAL_FEATHER_DP = 68
private const val SCRIM_MIN_FADE_END_RATIO = 0.55f
private const val SCRIM_MIN_FADE_START_RATIO = 0.40f
private const val SCRIM_QUARTER = 0.25f
private const val SCRIM_HALF = 0.50f
private const val SCRIM_THREE_QUARTERS = 0.75f
private const val SCRIM_MASK_ALPHA_Q1 = 0.85f
private const val SCRIM_MASK_ALPHA_Q3 = 0.15f
private const val BOTTOM_TEXT_END_DP = 76
private const val RESUME_CONFIRM_MIN_HEIGHT_DP = 48
private const val RESUME_CTA_BG_ALPHA = 0.92f

private val VERTICAL_SCRIM_STOPS =
    arrayOf(
        0.00f to Color.Transparent,
        0.06f to Color.Black.copy(alpha = 0.015f),
        0.12f to Color.Black.copy(alpha = 0.070f),
        0.18f to Color.Black.copy(alpha = 0.190f),
        0.24f to Color.Black.copy(alpha = 0.360f),
        0.32f to Color.Black.copy(alpha = 0.520f),
        0.42f to Color.Black.copy(alpha = 0.580f),
        0.52f to Color.Black.copy(alpha = 0.540f),
        0.64f to Color.Black.copy(alpha = 0.380f),
        0.78f to Color.Black.copy(alpha = 0.220f),
        0.90f to Color.Black.copy(alpha = 0.140f),
        1.00f to Color.Black.copy(alpha = 0.120f),
    )

/**
 * 打包传给单个 Pager 页面的业务交互回调，避免在多层 Composable 间重复透传零散参数。
 */
internal data class DramaFeedEventSink(
    val onBack: () -> Unit,
    val onToggleControls: () -> Unit,
    val onTogglePlayPause: (String, DramaFeedPlayerHandle) -> Unit,
    val onToggleLike: (String) -> Unit,
    val onDoubleTapLike: (String) -> Unit,
    val onToggleFollow: (String) -> Unit,
    val onLongPressBoostStart: (DramaFeedPlayerHandle) -> Unit,
    val onLongPressBoostEnd: (DramaFeedPlayerHandle) -> Unit,
    val onProgress: (String, DramaPlaybackProgress) -> Unit,
    val onScrubStart: (String, DramaFeedPlayerHandle) -> Unit,
    val onScrubPreview: (String, Long, DramaFeedPlayerHandle) -> Unit,
    val onScrubEnd: (String, Long, DramaFeedPlayerHandle) -> Unit,
    val onConfirmResume: (String, DramaFeedPlayerHandle) -> Unit,
    val onSeekTo: (String, Long, DramaFeedPlayerHandle) -> Unit,
    val onComplete: (String) -> Unit,
    val onToggleAutoPlayNext: () -> Unit,
    val onOpenEpisodePicker: () -> Unit,
    val onOpenSpeedPanel: () -> Unit,
    val onOpenActionSheet: (DramaActionSheetType) -> Unit,
    val onOpenDramaInfo: ((String) -> Unit)? = null,
)

@Composable
internal fun rememberDramaFeedEventSink(
    onBack: () -> Unit,
    viewModel: DramaFeedViewModel,
    onOpenEpisodePicker: () -> Unit,
    onOpenSpeedPanel: () -> Unit,
    onOpenActionSheet: (DramaActionSheetType) -> Unit,
    onOpenDramaInfo: ((String) -> Unit)? = null,
): DramaFeedEventSink =
    remember(onBack, viewModel, onOpenEpisodePicker, onOpenSpeedPanel, onOpenActionSheet, onOpenDramaInfo) {
        DramaFeedEventSink(
            onBack = onBack,
            onToggleControls = viewModel::onToggleControlsVisibility,
            onTogglePlayPause = viewModel::onTogglePlayPause,
            onToggleLike = viewModel::onToggleLike,
            onDoubleTapLike = viewModel::onDoubleTapLike,
            onToggleFollow = viewModel::onToggleFollowDrama,
            onLongPressBoostStart = viewModel::onLongPressBoostStart,
            onLongPressBoostEnd = viewModel::onLongPressBoostEnd,
            onProgress = viewModel::onProgressUpdate,
            onScrubStart = viewModel::onScrubStart,
            onScrubPreview = viewModel::onScrubPreview,
            onScrubEnd = viewModel::onScrubEnd,
            onConfirmResume = viewModel::onConfirmResumePrompt,
            onSeekTo = viewModel::onSeekTo,
            onComplete = viewModel::onEpisodeCompleted,
            onToggleAutoPlayNext = viewModel::onToggleAutoPlayNext,
            onOpenEpisodePicker = onOpenEpisodePicker,
            onOpenSpeedPanel = onOpenSpeedPanel,
            onOpenActionSheet = onOpenActionSheet,
            onOpenDramaInfo = onOpenDramaInfo,
        )
    }

/**
 * 底部控制条右侧的「自动连播」开关胶囊，切换时不销毁或重建播放会话。
 */
@Composable
internal fun AutoPlayToggleChip(
    enabled: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bgColor by animateColorAsState(
        targetValue =
            if (enabled) {
                DramaColors.AccentBrand.copy(alpha = TOGGLE_ON_ALPHA)
            } else {
                DramaColors.OverlayGlassTranslucent
            },
        animationSpec = tween(durationMillis = DramaMotion.DURATION_FAST_MS, easing = DramaMotion.Easing),
    )
    val borderColor by animateColorAsState(
        targetValue = if (enabled) DramaColors.AccentBrand else DramaColors.BorderHairline,
        animationSpec = tween(durationMillis = DramaMotion.DURATION_FAST_MS, easing = DramaMotion.Easing),
    )

    Box(
        modifier =
            modifier
                .defaultMinSize(
                    minWidth = MIN_INTERACTIVE_TARGET_DP.dp,
                    minHeight = MIN_INTERACTIVE_TARGET_DP.dp,
                ).testTag("drama_autoplay_toggle")
                .clickable(onClick = onToggle),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = bgColor,
            shape = DramaShapes.Pill,
            border = BorderStroke(DramaStrokes.Hairline, borderColor),
        ) {
            Text(
                text = if (enabled) "连播 开" else "连播 关",
                color = DramaColors.TextPrimary,
                fontSize = DramaTypeTokens.ChipSize,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = DramaSpacing.Md, vertical = 6.dp),
            )
        }
    }
}

/**
 * 单集停止在结尾时的居中提示卡片：
 * 大结局展示「已看完」，非大结局（自动连播关闭）展示「本集已播完」，并提供显式「↻ 重播本集」入口。
 */
@Composable
internal fun DramaCompletionOverlay(
    dramaTitle: String,
    totalEpisodes: Int,
    isLastEpisode: Boolean,
    onReplay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val headlineTag = if (isLastEpisode) "drama_all_watched_label" else "drama_episode_ended_label"
    val headlineText = if (isLastEpisode) "已看完" else "本集已播完"
    val subtitleText =
        if (isLastEpisode) {
            "《$dramaTitle》全 $totalEpisodes 集已播完"
        } else {
            "自动连播已关闭 · 上滑看下一集"
        }
    val cardInteraction = remember { MutableInteractionSource() }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Surface(
            color = DramaColors.PanelSurfaceTranslucent,
            shape = DramaShapes.Large,
            border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
            modifier =
                Modifier
                    .widthIn(max = OVERLAY_MAX_WIDTH_DP.dp)
                    .padding(horizontal = DramaSpacing.Xl)
                    .testTag("drama_completed_banner")
                    .clickable(interactionSource = cardInteraction, indication = null, onClick = {}),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = DramaSpacing.Xl, vertical = DramaSpacing.Lg),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
            ) {
                Text(
                    text = headlineText,
                    color = DramaColors.TextPrimary,
                    fontSize = DramaTypeTokens.SheetTitleSize,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag(headlineTag),
                )
                Text(
                    text = subtitleText,
                    color = DramaColors.TextSecondary,
                    fontSize = DramaTypeTokens.BodySize,
                    textAlign = TextAlign.Center,
                )
                DramaReplayButton(onReplay = onReplay)
            }
        }
    }
}

@Composable
private fun DramaReplayButton(onReplay: () -> Unit) {
    Box(
        modifier =
            Modifier
                .padding(top = DramaSpacing.Xs)
                .defaultMinSize(
                    minWidth = MIN_INTERACTIVE_TARGET_DP.dp,
                    minHeight = MIN_INTERACTIVE_TARGET_DP.dp,
                ).testTag("drama_replay_button")
                .clickable(onClick = onReplay),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = DramaColors.AccentBrand,
            shape = DramaShapes.Pill,
            border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
        ) {
            Text(
                text = "↻ 重播本集",
                color = DramaColors.TextPrimary,
                fontSize = DramaTypeTokens.BodySize,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = DramaSpacing.Lg, vertical = DramaSpacing.Sm),
            )
        }
    }
}

private data class DoubleTapHeartBurst(
    val seq: Long,
    val position: Offset,
)

/**
 * 全屏手势识别层：支持单击切换控件显隐、双击幂等点赞与长按 2.0x 临时倍速，且不消费滑动事件以保留竖滑切集流畅度。
 */
@Suppress("LongParameterList")
@Composable
internal fun DramaTapGestureLayer(
    episode: DramaEpisode,
    isCompleted: Boolean,
    isLastEpisode: Boolean,
    onToggleControls: () -> Unit,
    onDoubleTapLike: () -> Unit,
    onLongPressBoostStart: () -> Unit,
    onLongPressBoostEnd: () -> Unit,
    onReplay: () -> Unit,
) {
    val standardTween = tween<Float>(durationMillis = DramaMotion.DURATION_STANDARD_MS, easing = DramaMotion.Easing)
    val latestOnToggleControls by rememberUpdatedState(onToggleControls)
    val latestOnDoubleTapLike by rememberUpdatedState(onDoubleTapLike)
    val latestOnLongPressStart by rememberUpdatedState(onLongPressBoostStart)
    val latestOnLongPressEnd by rememberUpdatedState(onLongPressBoostEnd)
    var heartSeq by remember(episode.id) { mutableLongStateOf(0L) }
    var activeHeartBurst by remember(episode.id) { mutableStateOf<DoubleTapHeartBurst?>(null) }

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .testTag("drama_tap_layer_${episode.id}")
                .semantics {
                    onClick(label = "切换播放控件显示") {
                        latestOnToggleControls()
                        true
                    }
                }.pointerInput(episode.id) {
                    detectDramaSurfaceGestures(
                        onSingleTap = { latestOnToggleControls() },
                        onDoubleTap = { tapOffset ->
                            heartSeq += 1L
                            activeHeartBurst = DoubleTapHeartBurst(seq = heartSeq, position = tapOffset)
                            latestOnDoubleTapLike()
                        },
                        onLongPressStart = { latestOnLongPressStart() },
                        onLongPressEnd = { latestOnLongPressEnd() },
                    )
                },
        contentAlignment = Alignment.Center,
    ) {
        activeHeartBurst?.let { burst ->
            DramaDoubleTapHeartBurst(
                burstSeq = burst.seq,
                position = burst.position,
                onFinish = { finishedSeq ->
                    if (activeHeartBurst?.seq == finishedSeq) {
                        activeHeartBurst = null
                    }
                },
                modifier = Modifier.align(Alignment.TopStart),
            )
        }
        AnimatedVisibility(
            visible = isCompleted,
            enter = fadeIn(standardTween) + scaleIn(initialScale = DramaMotion.SCALE_ENTER, animationSpec = standardTween),
            exit = fadeOut(standardTween) + scaleOut(targetScale = DramaMotion.SCALE_ENTER, animationSpec = standardTween),
        ) {
            DramaCompletionOverlay(
                dramaTitle = episode.dramaTitle,
                totalEpisodes = episode.totalEpisodes,
                isLastEpisode = isLastEpisode,
                onReplay = onReplay,
            )
        }
    }
}

/**
 * 控件层居中播放/暂停按钮：播放态显示双竖杠暂停标识，暂停态显示三角播放标识。
 */
@Composable
internal fun DramaCenterPlayPauseButton(
    isPaused: Boolean,
    onTogglePlayPause: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = DramaColors.OverlayGlass.copy(alpha = PLAY_PAUSE_BG_ALPHA),
        shape = DramaShapes.Pill,
        border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
        modifier =
            modifier
                .size(PLAY_PAUSE_BUTTON_SIZE_DP.dp)
                .testTag("drama_play_pause_button")
                .semantics {
                    contentDescription = if (isPaused) "播放" else "暂停"
                }.clickable(onClick = onTogglePlayPause),
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (isPaused) {
                Text(
                    text = "▶\uFE0E",
                    color = DramaColors.TextPrimary,
                    fontSize = PLAY_PAUSE_ICON_SP.sp,
                    fontWeight = FontWeight.Bold,
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(PAUSE_BAR_GAP_DP.dp)) {
                    Box(
                        modifier =
                            Modifier
                                .width(PAUSE_BAR_WIDTH_DP.dp)
                                .height(PAUSE_BAR_HEIGHT_DP.dp)
                                .background(DramaColors.TextPrimary, RoundedCornerShape(PAUSE_BAR_CORNER_DP.dp)),
                    )
                    Box(
                        modifier =
                            Modifier
                                .width(PAUSE_BAR_WIDTH_DP.dp)
                                .height(PAUSE_BAR_HEIGHT_DP.dp)
                                .background(DramaColors.TextPrimary, RoundedCornerShape(PAUSE_BAR_CORNER_DP.dp)),
                    )
                }
            }
        }
    }
}

/**
 * 顶部状态徽章组（当前集数 + 缓存状态），统一采用中性玻璃胶囊与语义圆点家族，克制不抢画面焦点。
 */
@Composable
internal fun DramaTopStatusBadges(
    episode: DramaEpisode,
    isCached: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DramaStatusChip(
            label = "第 ${episode.episodeNumber}/${episode.totalEpisodes} 集",
            tone = DramaStatusTone.NEUTRAL,
            modifier = Modifier.testTag("drama_episode_badge"),
        )
        DramaStatusChip(
            label = if (isCached) "已缓存" else "流式缓冲",
            tone = if (isCached) DramaStatusTone.CACHED else DramaStatusTone.STREAMING,
            showDot = true,
        )
    }
}

/**
 * 底部文案区二维平滑渐变保护层（无点击拦截）：
 * 纵向采用 C1 多停靠点缓入曲线，峰值覆盖剧名与简介并避开底部按钮重压；
 * 横向通过 DstIn 余弦羽化在右侧操作栏之前自然收束，消除水平与竖直硬边。
 */
@Composable
internal fun DramaBottomScrimLayer(modifier: Modifier = Modifier) {
    Box(modifier = modifier.dramaTextZoneScrim())
}

private fun Modifier.dramaTextZoneScrim(): Modifier =
    this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawBehind {
            if (size.width <= 0f || size.height <= 0f) return@drawBehind
            drawRect(
                brush =
                    Brush.verticalGradient(
                        colorStops = VERTICAL_SCRIM_STOPS,
                        startY = 0f,
                        endY = size.height,
                    ),
            )
            val fadeEndPx =
                (size.width - SCRIM_RAIL_CLEARANCE_DP.dp.toPx())
                    .coerceAtLeast(size.width * SCRIM_MIN_FADE_END_RATIO)
            val fadeStartPx =
                (fadeEndPx - SCRIM_HORIZONTAL_FEATHER_DP.dp.toPx())
                    .coerceAtLeast(size.width * SCRIM_MIN_FADE_START_RATIO)
            val s0 = (fadeStartPx / size.width).coerceIn(0f, 1f)
            val s1 = (fadeEndPx / size.width).coerceIn(s0, 1f)
            val span = s1 - s0
            drawRect(
                brush =
                    Brush.horizontalGradient(
                        colorStops =
                            arrayOf(
                                0f to Color.Black,
                                s0 to Color.Black,
                                (s0 + SCRIM_QUARTER * span) to Color.Black.copy(alpha = SCRIM_MASK_ALPHA_Q1),
                                (s0 + SCRIM_HALF * span) to Color.Black.copy(alpha = SCRIM_HALF),
                                (s0 + SCRIM_THREE_QUARTERS * span) to Color.Black.copy(alpha = SCRIM_MASK_ALPHA_Q3),
                                s1 to Color.Transparent,
                                1f to Color.Transparent,
                            ),
                        startX = 0f,
                        endX = size.width,
                    ),
                blendMode = BlendMode.DstIn,
            )
        }

/**
 * 底部剧名与简介列，叠加细腻文字投影并拉大主标题与简介的字号、灰度层级对比。
 */
@Composable
internal fun DramaBottomTextColumn(
    episode: DramaEpisode,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val clickableModifier =
        if (onClick != null) {
            Modifier
                .defaultMinSize(minHeight = MIN_INTERACTIVE_TARGET_DP.dp)
                .testTag("drama_info_entry_${episode.dramaId}")
                .semantics { contentDescription = "查看《${episode.dramaTitle}》剧集详情" }
                .clickable(onClick = onClick)
        } else {
            Modifier
        }
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .then(clickableModifier)
                .padding(
                    start = DramaSpacing.Lg,
                    end = BOTTOM_TEXT_END_DP.dp,
                    bottom = DramaSpacing.Xs,
                ),
        verticalArrangement = Arrangement.spacedBy(DramaSpacing.Xs),
    ) {
        Text(
            text = "《${episode.dramaTitle}》 · ${episode.episodeTitle}",
            color = DramaColors.TextPrimary,
            fontSize = DramaTypeTokens.FeedTitleSize,
            lineHeight = DramaTypeTokens.FeedTitleLineHeight,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = LocalTextStyle.current.copy(shadow = DramaTypeTokens.TextShadow),
        )
        Text(
            text = episode.synopsis,
            color = DramaColors.TextSecondary,
            fontSize = DramaTypeTokens.BodySize,
            lineHeight = DramaTypeTokens.BodyLineHeight,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = LocalTextStyle.current.copy(shadow = DramaTypeTokens.TextShadow),
        )
    }
}

/**
 * 顶部断点续播提示条：进入已有有效断点（> 3 秒）的剧集时淡入展示“上次看到 MM:SS”与“继续播放”按钮。
 */
@Composable
internal fun DramaResumePromptBanner(
    resumePositionMs: Long?,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = resumePositionMs != null && resumePositionMs > 0L,
        enter = fadeIn(tween(durationMillis = DramaMotion.DURATION_STANDARD_MS, easing = DramaMotion.Easing)),
        exit = fadeOut(tween(durationMillis = DramaMotion.DURATION_STANDARD_MS, easing = DramaMotion.Easing)),
    ) {
        val safePosMs = resumePositionMs ?: return@AnimatedVisibility
        Surface(
            modifier = modifier.testTag("drama_resume_prompt_banner"),
            color = DramaColors.PanelSurfaceTranslucent,
            shape = DramaShapes.Pill,
            border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
        ) {
            Row(
                modifier = Modifier.padding(start = DramaSpacing.Md, end = DramaSpacing.Xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
            ) {
                Text(
                    text = "上次看到 ${formatDramaTimestamp(safePosMs)}",
                    color = DramaColors.TextSecondary,
                    fontSize = DramaTypeTokens.ChipSize,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.testTag("drama_resume_prompt_text"),
                )
                Box(
                    modifier =
                        Modifier
                            .defaultMinSize(minHeight = RESUME_CONFIRM_MIN_HEIGHT_DP.dp)
                            .testTag("drama_resume_confirm_button")
                            .semantics { contentDescription = "继续播放" }
                            .clickable(onClick = onConfirm),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        color = DramaColors.AccentBrand.copy(alpha = RESUME_CTA_BG_ALPHA),
                        shape = DramaShapes.Pill,
                    ) {
                        Text(
                            text = "继续播放",
                            color = DramaColors.TextPrimary,
                            fontSize = DramaTypeTokens.ChipSize,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = DramaSpacing.Md, vertical = DramaSpacing.Xs),
                        )
                    }
                }
            }
        }
    }
}
