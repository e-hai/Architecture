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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
)

@Composable
internal fun rememberDramaFeedEventSink(
    onBack: () -> Unit,
    viewModel: DramaFeedViewModel,
    onOpenEpisodePicker: () -> Unit,
    onOpenSpeedPanel: () -> Unit,
): DramaFeedEventSink =
    remember(onBack, viewModel, onOpenEpisodePicker, onOpenSpeedPanel) {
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
