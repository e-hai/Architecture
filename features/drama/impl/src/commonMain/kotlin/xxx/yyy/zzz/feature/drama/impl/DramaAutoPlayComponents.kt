package xxx.yyy.zzz.feature.drama.impl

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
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
import xxx.yyy.zzz.core.video.DramaFeedPlayerHandle
import xxx.yyy.zzz.core.video.DramaPlaybackProgress
import xxx.yyy.zzz.feature.drama.api.DramaEpisode

private const val TOGGLE_ON_COLOR = 0xFFFF3868
private const val TOGGLE_ON_ALPHA = 0.78f
private const val TOGGLE_OFF_ALPHA = 0.24f
private const val OVERLAY_CARD_BG_COLOR = 0xFF1A1A22
private const val OVERLAY_CARD_BG_ALPHA = 0.88f
private const val OVERLAY_BORDER_ALPHA = 0.18f
private const val OVERLAY_SUBTITLE_ALPHA = 0.78f
private const val OVERLAY_CARD_CORNER_DP = 16
private const val OVERLAY_MAX_WIDTH_DP = 280
private const val TOGGLE_CORNER_DP = 14
private const val TOGGLE_FONT_SP = 12
private const val TITLE_FONT_SP = 20
private const val SUBTITLE_FONT_SP = 13
private const val PLAY_PAUSE_BG_ALPHA = 0.56f
private const val PLAY_PAUSE_BUTTON_SIZE_DP = 72
private const val PLAY_PAUSE_ICON_SP = 26
private const val PAUSE_BAR_GAP_DP = 6
private const val PAUSE_BAR_WIDTH_DP = 5
private const val PAUSE_BAR_HEIGHT_DP = 22
private const val PAUSE_BAR_CORNER_DP = 2
private const val STATUS_BADGE_BG_ALPHA = 0.48f
private const val STATUS_CACHED_COLOR = 0xFF2E7D32
private const val STATUS_BADGE_CORNER_DP = 12
private const val SCRIM_RAIL_CLEARANCE_DP = 48
private const val SCRIM_HORIZONTAL_FEATHER_DP = 68
private const val SCRIM_MIN_FADE_END_RATIO = 0.55f
private const val SCRIM_MIN_FADE_START_RATIO = 0.40f
private const val SCRIM_QUARTER = 0.25f
private const val SCRIM_HALF = 0.50f
private const val SCRIM_THREE_QUARTERS = 0.75f
private const val SCRIM_MASK_ALPHA_Q1 = 0.85f
private const val SCRIM_MASK_ALPHA_Q3 = 0.15f
private const val BOTTOM_TEXT_START_DP = 16
private const val BOTTOM_TEXT_END_DP = 76
private const val BOTTOM_TEXT_GAP_DP = 4
private const val BOTTOM_TITLE_FONT_SP = 16
private const val BOTTOM_SYNOPSIS_FONT_SP = 13
private const val BOTTOM_SYNOPSIS_ALPHA = 0.90f
private const val TITLE_SHADOW_ALPHA = 0.60f
private const val TITLE_SHADOW_OFFSET_Y = 1.5f
private const val TITLE_SHADOW_BLUR_RADIUS = 6f
private const val SYNOPSIS_SHADOW_ALPHA = 0.55f
private const val SYNOPSIS_SHADOW_OFFSET_Y = 1f
private const val SYNOPSIS_SHADOW_BLUR_RADIUS = 4f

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
    val onProgress: (String, DramaPlaybackProgress) -> Unit,
    val onSeekTo: (String, Long, DramaFeedPlayerHandle) -> Unit,
    val onComplete: (String) -> Unit,
    val onToggleAutoPlayNext: () -> Unit,
    val onOpenEpisodePicker: () -> Unit,
    val onOpenSpeedPanel: () -> Unit,
    val onOpenActionSheet: (DramaActionSheetType) -> Unit,
)

@Composable
internal fun rememberDramaFeedEventSink(
    onBack: () -> Unit,
    viewModel: DramaFeedViewModel,
    onOpenEpisodePicker: () -> Unit,
    onOpenSpeedPanel: () -> Unit,
    onOpenActionSheet: (DramaActionSheetType) -> Unit,
): DramaFeedEventSink =
    remember(onBack, viewModel, onOpenEpisodePicker, onOpenSpeedPanel, onOpenActionSheet) {
        DramaFeedEventSink(
            onBack = onBack,
            onToggleControls = viewModel::onToggleControlsVisibility,
            onTogglePlayPause = viewModel::onTogglePlayPause,
            onToggleLike = viewModel::onToggleLike,
            onProgress = viewModel::onProgressUpdate,
            onSeekTo = viewModel::onSeekTo,
            onComplete = viewModel::onEpisodeCompleted,
            onToggleAutoPlayNext = viewModel::onToggleAutoPlayNext,
            onOpenEpisodePicker = onOpenEpisodePicker,
            onOpenSpeedPanel = onOpenSpeedPanel,
            onOpenActionSheet = onOpenActionSheet,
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
    val bgColor =
        if (enabled) {
            Color(TOGGLE_ON_COLOR).copy(alpha = TOGGLE_ON_ALPHA)
        } else {
            Color.Black.copy(alpha = TOGGLE_OFF_ALPHA)
        }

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
            shape = RoundedCornerShape(TOGGLE_CORNER_DP.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = OVERLAY_BORDER_ALPHA)),
        ) {
            Text(
                text = if (enabled) "连播 开" else "连播 关",
                color = Color.White,
                fontSize = TOGGLE_FONT_SP.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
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
            color = Color(OVERLAY_CARD_BG_COLOR).copy(alpha = OVERLAY_CARD_BG_ALPHA),
            shape = RoundedCornerShape(OVERLAY_CARD_CORNER_DP.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = OVERLAY_BORDER_ALPHA)),
            modifier =
                Modifier
                    .widthIn(max = OVERLAY_MAX_WIDTH_DP.dp)
                    .padding(horizontal = 24.dp)
                    .testTag("drama_completed_banner")
                    .clickable(interactionSource = cardInteraction, indication = null, onClick = {}),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = headlineText,
                    color = Color.White,
                    fontSize = TITLE_FONT_SP.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag(headlineTag),
                )
                Text(
                    text = subtitleText,
                    color = Color.White.copy(alpha = OVERLAY_SUBTITLE_ALPHA),
                    fontSize = SUBTITLE_FONT_SP.sp,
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
                .padding(top = 4.dp)
                .defaultMinSize(
                    minWidth = MIN_INTERACTIVE_TARGET_DP.dp,
                    minHeight = MIN_INTERACTIVE_TARGET_DP.dp,
                ).testTag("drama_replay_button")
                .clickable(onClick = onReplay),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = Color(TOGGLE_ON_COLOR),
            shape = RoundedCornerShape(TOGGLE_CORNER_DP.dp),
        ) {
            Text(
                text = "↻ 重播本集",
                color = Color.White,
                fontSize = SUBTITLE_FONT_SP.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

/**
 * 全屏点击手势识别层：仅在纯点击抬起时切换播放控件显隐，不触发播放/暂停，且不消费滑动事件以保留竖滑切集流畅度。
 */
@Composable
internal fun DramaTapGestureLayer(
    episode: DramaEpisode,
    isCompleted: Boolean,
    isLastEpisode: Boolean,
    onToggleControls: () -> Unit,
    onReplay: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .testTag("drama_tap_layer_${episode.id}")
                .semantics {
                    onClick(label = "切换播放控件显示") {
                        onToggleControls()
                        true
                    }
                }.pointerInput(episode.id) {
                    detectDramaSurfaceTap(onTap = onToggleControls)
                },
        contentAlignment = Alignment.Center,
    ) {
        if (isCompleted) {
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
    Box(
        modifier =
            modifier
                .size(PLAY_PAUSE_BUTTON_SIZE_DP.dp)
                .background(Color.Black.copy(alpha = PLAY_PAUSE_BG_ALPHA), CircleShape)
                .testTag("drama_play_pause_button")
                .semantics {
                    contentDescription = if (isPaused) "播放" else "暂停"
                }.clickable(onClick = onTogglePlayPause),
        contentAlignment = Alignment.Center,
    ) {
        if (isPaused) {
            Text(
                text = "▶\uFE0E",
                color = Color.White,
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
                            .background(Color.White, RoundedCornerShape(PAUSE_BAR_CORNER_DP.dp)),
                )
                Box(
                    modifier =
                        Modifier
                            .width(PAUSE_BAR_WIDTH_DP.dp)
                            .height(PAUSE_BAR_HEIGHT_DP.dp)
                            .background(Color.White, RoundedCornerShape(PAUSE_BAR_CORNER_DP.dp)),
                )
            }
        }
    }
}

/**
 * 顶部状态徽章组（当前集数 + 缓存状态），统一不换行、预留安全间距，避免与倍速胶囊或 DBG 悬浮球挤压重叠。
 */
@Composable
internal fun DramaTopStatusBadges(
    episode: DramaEpisode,
    isCached: Boolean,
    modifier: Modifier = Modifier,
) {
    val cacheColor = if (isCached) Color(STATUS_CACHED_COLOR) else Color.Black
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            color = Color.Black.copy(alpha = STATUS_BADGE_BG_ALPHA),
            shape = RoundedCornerShape(STATUS_BADGE_CORNER_DP.dp),
            modifier = Modifier.testTag("drama_episode_badge"),
        ) {
            Text(
                text = "第 ${episode.episodeNumber}/${episode.totalEpisodes} 集",
                color = Color.White,
                fontSize = TOGGLE_FONT_SP.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
        Surface(
            color = cacheColor.copy(alpha = STATUS_BADGE_BG_ALPHA),
            shape = RoundedCornerShape(STATUS_BADGE_CORNER_DP.dp),
        ) {
            Text(
                text = if (isCached) "已缓存" else "流式缓冲",
                color = Color.White,
                fontSize = TOGGLE_FONT_SP.sp,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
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
 * 底部剧名与简介列，叠加细腻文字投影以保障亮背景视频帧上的文字清晰可读。
 */
@Composable
internal fun DramaBottomTextColumn(
    episode: DramaEpisode,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(
                    start = BOTTOM_TEXT_START_DP.dp,
                    end = BOTTOM_TEXT_END_DP.dp,
                    bottom = BOTTOM_TEXT_GAP_DP.dp,
                ),
        verticalArrangement = Arrangement.spacedBy(BOTTOM_TEXT_GAP_DP.dp),
    ) {
        Text(
            text = "《${episode.dramaTitle}》 · ${episode.episodeTitle}",
            color = Color.White,
            fontSize = BOTTOM_TITLE_FONT_SP.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style =
                LocalTextStyle.current.copy(
                    shadow =
                        Shadow(
                            color = Color.Black.copy(alpha = TITLE_SHADOW_ALPHA),
                            offset = Offset(0f, TITLE_SHADOW_OFFSET_Y),
                            blurRadius = TITLE_SHADOW_BLUR_RADIUS,
                        ),
                ),
        )
        Text(
            text = episode.synopsis,
            color = Color.White.copy(alpha = BOTTOM_SYNOPSIS_ALPHA),
            fontSize = BOTTOM_SYNOPSIS_FONT_SP.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style =
                LocalTextStyle.current.copy(
                    shadow =
                        Shadow(
                            color = Color.Black.copy(alpha = SYNOPSIS_SHADOW_ALPHA),
                            offset = Offset(0f, SYNOPSIS_SHADOW_OFFSET_Y),
                            blurRadius = SYNOPSIS_SHADOW_BLUR_RADIUS,
                        ),
                ),
        )
    }
}
