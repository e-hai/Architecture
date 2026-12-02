package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import xxx.yyy.zzz.core.ui.DramaColors
import xxx.yyy.zzz.core.ui.DramaShapes
import xxx.yyy.zzz.core.ui.DramaSpacing
import xxx.yyy.zzz.core.ui.DramaStrokes
import xxx.yyy.zzz.core.ui.DramaTypeTokens
import xxx.yyy.zzz.feature.drama.api.DramaEpisode

private const val CLOSE_VERTICAL_PADDING_DP = 6

/**
 * 右侧操作栏二级响应面板类型（阶段 A 壳层交互载体）。
 */
internal enum class DramaActionSheetType {
    NONE,
    COMMENT,
    SHARE,
}

/**
 * 统一管理推荐流/详情页各类浮层（选集面板、倍速面板、评论/分享壳层弹窗）的互斥显隐与生命周期同步。
 */
@Stable
internal class DramaOverlayState(
    private val viewModel: DramaFeedViewModel,
) {
    var isEpisodePickerOpen: Boolean by mutableStateOf(false)
        private set
    var isSpeedPanelOpen: Boolean by mutableStateOf(false)
        private set
    var activeActionSheet: DramaActionSheetType by mutableStateOf(DramaActionSheetType.NONE)
        private set

    val hasVisibleModal: Boolean
        get() = isEpisodePickerOpen || isSpeedPanelOpen || activeActionSheet != DramaActionSheetType.NONE

    fun openEpisodePicker() {
        viewModel.flushActiveProgress()
        viewModel.onControlsInteraction()
        isSpeedPanelOpen = false
        activeActionSheet = DramaActionSheetType.NONE
        isEpisodePickerOpen = true
    }

    fun toggleSpeedPanel() {
        viewModel.onControlsInteraction()
        activeActionSheet = DramaActionSheetType.NONE
        isSpeedPanelOpen = !isSpeedPanelOpen
    }

    fun openActionSheet(sheetType: DramaActionSheetType) {
        viewModel.onControlsInteraction()
        isSpeedPanelOpen = false
        isEpisodePickerOpen = false
        activeActionSheet = sheetType
    }

    fun dismissEpisodePicker() {
        isEpisodePickerOpen = false
    }

    fun dismissSpeedPanel() {
        isSpeedPanelOpen = false
    }

    fun dismissActionSheet() {
        activeActionSheet = DramaActionSheetType.NONE
    }
}

@Composable
internal fun rememberDramaOverlayState(viewModel: DramaFeedViewModel): DramaOverlayState =
    remember(viewModel) { DramaOverlayState(viewModel) }

/**
 * 展示评论或分享交互的半屏壳层响应面板，保证右侧互动按钮有明确的点击视觉反馈与关闭出口。
 *
 * @param episode 当前剧集信息
 * @param sheetType 当前激活的二级面板类型
 * @param onDismiss 关闭面板回调
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DramaActionSheetsOverlay(
    episode: DramaEpisode?,
    sheetType: DramaActionSheetType,
    onDismiss: () -> Unit,
) {
    if (episode == null || sheetType == DramaActionSheetType.NONE) return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetTag = if (sheetType == DramaActionSheetType.COMMENT) "drama_comment_sheet" else "drama_share_sheet"

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DramaColors.PanelSurface,
        contentColor = DramaColors.TextPrimary,
        modifier = Modifier.testTag(sheetTag),
    ) {
        when (sheetType) {
            DramaActionSheetType.COMMENT -> DramaCommentSheetContent(episode = episode, onDismiss = onDismiss)
            DramaActionSheetType.SHARE -> DramaShareSheetContent(episode = episode, onDismiss = onDismiss)
            DramaActionSheetType.NONE -> Unit
        }
    }
}

@Composable
private fun DramaCommentSheetContent(
    episode: DramaEpisode,
    onDismiss: () -> Unit,
) {
    Column(
        modifier =
            Modifier.fillMaxWidth().padding(
                start = DramaSpacing.Lg,
                end = DramaSpacing.Lg,
                top = DramaSpacing.Sm,
                bottom = DramaSpacing.Xl,
            ),
    ) {
        ActionSheetHeader(
            title = "评论 · ${episode.metrics.commentCount} 条",
            subtitle = "《${episode.dramaTitle}》 · 第 ${episode.episodeNumber}/${episode.totalEpisodes} 集",
            closeTag = "drama_comment_close",
            onDismiss = onDismiss,
        )
        Spacer(modifier = Modifier.height(DramaSpacing.Lg))
        Column(verticalArrangement = Arrangement.spacedBy(DramaSpacing.Sm)) {
            Surface(
                color = DramaColors.CardSurface,
                shape = DramaShapes.Medium,
                border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderSubtle),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "热评精选 · ${episode.episodeTitle}节奏紧凑，镜头氛围和反转线索都很抓人。",
                    color = DramaColors.TextPrimary,
                    fontSize = DramaTypeTokens.BodySize,
                    lineHeight = DramaTypeTokens.BodyLineHeight,
                    modifier = Modifier.padding(DramaSpacing.Md),
                )
            }
            Surface(
                color = DramaColors.CardSurface,
                shape = DramaShapes.Medium,
                border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderSubtle),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "观众热议 · 期待后续剧情揭晓，完整评论列表与发表功能将在后续阶段接入。",
                    color = DramaColors.TextSecondary,
                    fontSize = DramaTypeTokens.ChipSize,
                    lineHeight = DramaTypeTokens.BodyLineHeight,
                    modifier = Modifier.padding(DramaSpacing.Md),
                )
            }
        }
    }
}

@Composable
private fun DramaShareSheetContent(
    episode: DramaEpisode,
    onDismiss: () -> Unit,
) {
    var copied by remember(episode.id) { mutableStateOf(false) }
    var forwarded by remember(episode.id) { mutableStateOf(false) }

    Column(
        modifier =
            Modifier.fillMaxWidth().padding(
                start = DramaSpacing.Lg,
                end = DramaSpacing.Lg,
                top = DramaSpacing.Sm,
                bottom = DramaSpacing.Xl,
            ),
    ) {
        ActionSheetHeader(
            title = "分享剧集 · 已有 ${episode.metrics.shareCount} 次转发",
            subtitle = "《${episode.dramaTitle}》 · ${episode.episodeTitle}",
            closeTag = "drama_share_close",
            onDismiss = onDismiss,
        )
        Spacer(modifier = Modifier.height(DramaSpacing.Lg))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
        ) {
            ShareActionButton(
                label = if (copied) "已复制链接 ✓" else "复制剧集链接",
                isActive = copied,
                tag = "drama_share_copy_button",
                onClick = { copied = true },
                modifier = Modifier.weight(1f),
            )
            ShareActionButton(
                label = if (forwarded) "已生成海报 ✓" else "分享给好友",
                isActive = forwarded,
                tag = "drama_share_forward_button",
                onClick = { forwarded = true },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ActionSheetHeader(
    title: String,
    subtitle: String,
    closeTag: String,
    onDismiss: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(DramaSpacing.Xs),
        ) {
            Text(
                text = title,
                color = DramaColors.TextPrimary,
                fontSize = DramaTypeTokens.SheetTitleSize,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = DramaColors.TextSecondary,
                fontSize = DramaTypeTokens.ChipSize,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier =
                Modifier
                    .defaultMinSize(
                        minWidth = MIN_INTERACTIVE_TARGET_DP.dp,
                        minHeight = MIN_INTERACTIVE_TARGET_DP.dp,
                    ).testTag(closeTag)
                    .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                color = DramaColors.CardSurface,
                shape = DramaShapes.Pill,
                border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
            ) {
                Text(
                    text = "关闭",
                    color = DramaColors.TextPrimary,
                    fontSize = DramaTypeTokens.ChipSize,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = DramaSpacing.Md, vertical = CLOSE_VERTICAL_PADDING_DP.dp),
                )
            }
        }
    }
}

@Composable
private fun ShareActionButton(
    label: String,
    isActive: Boolean,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = DramaColors.AccentBrand
    val bgColor = if (isActive) DramaColors.AccentSurfaceTint else DramaColors.CardSurface
    val border =
        if (isActive) {
            BorderStroke(DramaStrokes.Hairline, accent)
        } else {
            BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline)
        }
    Surface(
        color = bgColor,
        shape = DramaShapes.Medium,
        border = border,
        modifier =
            modifier
                .defaultMinSize(
                    minWidth = MIN_INTERACTIVE_TARGET_DP.dp,
                    minHeight = MIN_INTERACTIVE_TARGET_DP.dp,
                ).testTag(tag)
                .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(DramaSpacing.Md),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                color = if (isActive) accent else DramaColors.TextPrimary,
                fontSize = DramaTypeTokens.BodySize,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
