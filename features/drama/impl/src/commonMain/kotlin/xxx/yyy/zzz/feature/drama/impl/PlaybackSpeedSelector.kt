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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import xxx.yyy.zzz.core.ui.DramaColors
import xxx.yyy.zzz.core.ui.DramaMotion
import xxx.yyy.zzz.core.ui.DramaShapes
import xxx.yyy.zzz.core.ui.DramaSpacing
import xxx.yyy.zzz.core.ui.DramaStrokes
import xxx.yyy.zzz.core.ui.DramaTypeTokens
import xxx.yyy.zzz.core.video.DramaFeedPlayerHandle
import kotlin.math.abs

internal const val DEFAULT_PLAYBACK_SPEED: Float = 1.0f
private const val SPEED_125: Float = 1.25f
private const val SPEED_150: Float = 1.5f
private const val SPEED_200: Float = 2.0f
private const val SPEED_EPSILON: Float = 0.01f

private const val PANEL_WIDTH_DP = 148
private const val PANEL_TOP_OFFSET_DP = 68
private const val PANEL_END_OFFSET_DP = 72
private const val CAPSULE_VERTICAL_PADDING_DP = 6
private const val OPTION_HORIZONTAL_PADDING_DP = 10
private const val SPEED_BOOST_DOT_SIZE_DP = 6

internal val PLAYBACK_SPEED_OPTIONS: ImmutableList<Float> =
    persistentListOf(DEFAULT_PLAYBACK_SPEED, SPEED_125, SPEED_150, SPEED_200)

/**
 * 将外部或持久化读出的倍速值规范化为四档受支持档位之一；非法或未知值回退 `1.0f`。
 */
internal fun sanitizePlaybackSpeed(raw: Float?): Float {
    if (raw == null || raw.isNaN()) return DEFAULT_PLAYBACK_SPEED
    return PLAYBACK_SPEED_OPTIONS.firstOrNull { option -> abs(option - raw) <= SPEED_EPSILON }
        ?: DEFAULT_PLAYBACK_SPEED
}

/**
 * 格式化倍速展示文案（`1.0x` / `1.25x` / `1.5x` / `2.0x`）。
 */
internal fun formatPlaybackSpeed(speed: Float): String =
    when (sanitizePlaybackSpeed(speed)) {
        SPEED_125 -> "1.25x"
        SPEED_150 -> "1.5x"
        SPEED_200 -> "2.0x"
        else -> "1.0x"
    }

/**
 * 播放页右上角倍速胶囊触发按钮（点击展开/收起四档倍速选择小面板）。
 */
@Composable
internal fun PlaybackSpeedCapsule(
    playbackSpeed: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val normalized = sanitizePlaybackSpeed(playbackSpeed)
    val isAccelerated = abs(normalized - DEFAULT_PLAYBACK_SPEED) > SPEED_EPSILON
    val containerColor by animateColorAsState(
        targetValue = if (isAccelerated) DramaColors.CardSurfaceElevated else DramaColors.OverlayGlassTranslucent,
        animationSpec = tween(durationMillis = DramaMotion.DURATION_FAST_MS, easing = DramaMotion.Easing),
    )

    Box(
        modifier =
            modifier
                .defaultMinSize(
                    minWidth = MIN_INTERACTIVE_TARGET_DP.dp,
                    minHeight = MIN_INTERACTIVE_TARGET_DP.dp,
                ).testTag("drama_speed_button")
                .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = containerColor,
            shape = DramaShapes.Pill,
            border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
        ) {
            Text(
                text = formatPlaybackSpeed(normalized),
                color = DramaColors.TextPrimary,
                fontSize = DramaTypeTokens.ChipSize,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = DramaSpacing.Md, vertical = CAPSULE_VERTICAL_PADDING_DP.dp),
            )
        }
    }
}

/**
 * 右上角四档倍速悬浮选择小面板（`1.0x` / `1.25x` / `1.5x` / `2.0x`），当前生效档位以中性抬升底色高亮并打勾，
 * 通过右侧安全留距避开顶层 `DBG` 悬浮球与左下角选集入口。
 */
@Composable
internal fun PlaybackSpeedPanel(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val normalizedCurrent = sanitizePlaybackSpeed(currentSpeed)
    val scrimInteraction = remember { MutableInteractionSource() }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .testTag("drama_speed_scrim")
                .clickable(
                    interactionSource = scrimInteraction,
                    indication = null,
                    onClick = onDismiss,
                ),
    ) {
        Surface(
            color = DramaColors.PanelSurfaceTranslucent,
            shape = DramaShapes.Large,
            border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
            modifier =
                Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
                    .padding(top = PANEL_TOP_OFFSET_DP.dp, end = PANEL_END_OFFSET_DP.dp)
                    .width(PANEL_WIDTH_DP.dp)
                    .testTag("drama_speed_panel"),
        ) {
            Column(
                modifier = Modifier.padding(DramaSpacing.Sm),
                verticalArrangement = Arrangement.spacedBy(DramaSpacing.Xs),
            ) {
                PLAYBACK_SPEED_OPTIONS.forEach { option ->
                    val isSelected = abs(option - normalizedCurrent) <= SPEED_EPSILON
                    PlaybackSpeedOptionRow(
                        label = formatPlaybackSpeed(option),
                        isSelected = isSelected,
                        onClick = { onSelectSpeed(option) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaybackSpeedOptionRow(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        color = if (isSelected) DramaColors.CardSurfaceElevated else Color.Transparent,
        shape = DramaShapes.Small,
        modifier =
            Modifier
                .fillMaxWidth()
                .defaultMinSize(
                    minWidth = MIN_INTERACTIVE_TARGET_DP.dp,
                    minHeight = MIN_INTERACTIVE_TARGET_DP.dp,
                ).testTag("drama_speed_option_$label")
                .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = OPTION_HORIZONTAL_PADDING_DP.dp, vertical = DramaSpacing.Sm),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                color = if (isSelected) DramaColors.TextPrimary else DramaColors.TextSecondary,
                fontSize = DramaTypeTokens.BodySize,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            )
            if (isSelected) {
                Text(
                    text = "✓",
                    color = DramaColors.TextPrimary,
                    fontSize = DramaTypeTokens.BodySize,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("drama_speed_check_$label"),
                )
            }
        }
    }
}

/**
 * 播放页浮层合集：右上角四档倍速选择面板与底部半屏选集面板。
 */
@Suppress("LongParameterList")
@Composable
internal fun DramaFeedOverlays(
    uiState: DramaFeedUiState,
    pagerState: PagerState,
    activeHandle: DramaFeedPlayerHandle?,
    isEpisodePickerOpen: Boolean,
    isSpeedPanelOpen: Boolean,
    onSwitchToIndex: (Int) -> Unit,
    onDismissEpisodePicker: () -> Unit,
    onSelectSpeed: (Float, DramaFeedPlayerHandle?) -> Unit,
    onDismissSpeedPanel: () -> Unit,
    activeEpisodeCommentCount: Int? = null,
    onOpenCommentSheet: (() -> Unit)? = null,
) {
    val coroutineScope = rememberCoroutineScope()
    val panelTween = tween<Float>(durationMillis = DramaMotion.DURATION_STANDARD_MS, easing = DramaMotion.Easing)
    val panelOrigin = TransformOrigin(1f, 0f)
    AnimatedVisibility(
        visible = isSpeedPanelOpen,
        enter =
            fadeIn(panelTween) +
                scaleIn(
                    animationSpec = panelTween,
                    initialScale = DramaMotion.SCALE_ENTER,
                    transformOrigin = panelOrigin,
                ),
        exit =
            fadeOut(panelTween) +
                scaleOut(
                    animationSpec = panelTween,
                    targetScale = DramaMotion.SCALE_ENTER,
                    transformOrigin = panelOrigin,
                ),
    ) {
        PlaybackSpeedPanel(
            currentSpeed = uiState.playbackSpeed,
            onSelectSpeed = { selected ->
                onSelectSpeed(selected, activeHandle)
                onDismissSpeedPanel()
            },
            onDismiss = onDismissSpeedPanel,
        )
    }
    if (isEpisodePickerOpen && uiState.episodes.isNotEmpty()) {
        EpisodePickerSheet(
            episodes = uiState.episodes,
            activeIndex = uiState.activeIndex,
            watchedEpisodeIds = uiState.watchedEpisodeIds,
            commentCount = activeEpisodeCommentCount,
            onOpenComment = onOpenCommentSheet,
            onSelectEpisode = { targetIndex ->
                onDismissEpisodePicker()
                if (targetIndex in uiState.episodes.indices && targetIndex != uiState.activeIndex) {
                    onSwitchToIndex(targetIndex)
                    coroutineScope.launch {
                        pagerState.animateScrollToPage(
                            page = targetIndex,
                            animationSpec = tween(durationMillis = DramaMotion.DURATION_STANDARD_MS, easing = DramaMotion.Easing),
                        )
                    }
                }
            },
            onDismiss = onDismissEpisodePicker,
        )
    }
}

/**
 * 顶部居中临时倍速提示胶囊：长按画布进入 `2.0x` 速播时独立显示于控制层之外，松手立即收起。
 */
@Composable
internal fun DramaSpeedBoostBadge(
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    val fadeTween = tween<Float>(durationMillis = DramaMotion.DURATION_FAST_MS, easing = DramaMotion.Easing)
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(fadeTween),
        exit = fadeOut(fadeTween),
        modifier =
            modifier
                .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
                .padding(top = DramaSpacing.Lg),
    ) {
        Surface(
            color = DramaColors.OverlayGlassTranslucent,
            shape = DramaShapes.Pill,
            border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
            modifier = Modifier.testTag("drama_speed_boost_badge"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = DramaSpacing.Md, vertical = CAPSULE_VERTICAL_PADDING_DP.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DramaSpacing.Xs),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(SPEED_BOOST_DOT_SIZE_DP.dp)
                            .background(DramaColors.AccentBrand, DramaShapes.Pill),
                )
                Text(
                    text = "2.0x 速播中",
                    color = DramaColors.TextPrimary,
                    fontSize = DramaTypeTokens.ChipSize,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}
