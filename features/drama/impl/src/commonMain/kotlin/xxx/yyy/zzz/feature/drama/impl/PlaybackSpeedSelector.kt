package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import xxx.yyy.zzz.core.video.DramaFeedPlayerHandle
import kotlin.math.abs

internal const val DEFAULT_PLAYBACK_SPEED: Float = 1.0f
private const val SPEED_125: Float = 1.25f
private const val SPEED_150: Float = 1.5f
private const val SPEED_200: Float = 2.0f
private const val SPEED_EPSILON: Float = 0.01f

private const val CAPSULE_DEFAULT_BG_ALPHA = 0.48f
private const val CAPSULE_ACTIVE_BG_ALPHA = 0.85f
private const val CAPSULE_ACTIVE_COLOR = 0xFFFF3868
private const val PANEL_BG_COLOR = 0xFF1A1A22
private const val PANEL_BG_ALPHA = 0.94f
private const val PANEL_BORDER_ALPHA = 0.16f
private const val PANEL_WIDTH_DP = 148
private const val PANEL_TOP_OFFSET_DP = 68
private const val PANEL_END_OFFSET_DP = 72
private const val PANEL_CORNER_DP = 14
private const val CAPSULE_CORNER_DP = 12
private const val OPTION_CORNER_DP = 8
private const val CAPSULE_FONT_SP = 12
private const val OPTION_FONT_SP = 13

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
    val containerColor =
        if (isAccelerated) {
            Color(CAPSULE_ACTIVE_COLOR).copy(alpha = CAPSULE_ACTIVE_BG_ALPHA)
        } else {
            Color.Black.copy(alpha = CAPSULE_DEFAULT_BG_ALPHA)
        }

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
            shape = RoundedCornerShape(CAPSULE_CORNER_DP.dp),
        ) {
            Text(
                text = formatPlaybackSpeed(normalized),
                color = Color.White,
                fontSize = CAPSULE_FONT_SP.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}

/**
 * 右上角四档倍速悬浮选择小面板（`1.0x` / `1.25x` / `1.5x` / `2.0x`），当前生效档位高亮并打勾，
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
            color = Color(PANEL_BG_COLOR).copy(alpha = PANEL_BG_ALPHA),
            shape = RoundedCornerShape(PANEL_CORNER_DP.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = PANEL_BORDER_ALPHA)),
            modifier =
                Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
                    .padding(top = PANEL_TOP_OFFSET_DP.dp, end = PANEL_END_OFFSET_DP.dp)
                    .width(PANEL_WIDTH_DP.dp)
                    .testTag("drama_speed_panel"),
        ) {
            Column(
                modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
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
    val accent = Color(CAPSULE_ACTIVE_COLOR)
    Surface(
        color = if (isSelected) accent.copy(alpha = 0.2f) else Color.Transparent,
        shape = RoundedCornerShape(OPTION_CORNER_DP.dp),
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
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                color = if (isSelected) accent else Color.White,
                fontSize = OPTION_FONT_SP.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            )
            if (isSelected) {
                Text(
                    text = "✓",
                    color = accent,
                    fontSize = OPTION_FONT_SP.sp,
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
) {
    val coroutineScope = rememberCoroutineScope()
    if (isSpeedPanelOpen) {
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
            onSelectEpisode = { targetIndex ->
                onDismissEpisodePicker()
                if (targetIndex in uiState.episodes.indices && targetIndex != uiState.activeIndex) {
                    onSwitchToIndex(targetIndex)
                    coroutineScope.launch { pagerState.scrollToPage(targetIndex) }
                }
            },
            onDismiss = onDismissEpisodePicker,
        )
    }
}
