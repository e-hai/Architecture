package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import xxx.yyy.zzz.core.ui.DramaColors
import xxx.yyy.zzz.core.ui.DramaShapes
import xxx.yyy.zzz.core.ui.DramaSpacing
import xxx.yyy.zzz.core.ui.DramaStrokes
import xxx.yyy.zzz.core.ui.DramaTypeTokens
import xxx.yyy.zzz.feature.drama.api.DramaCommentScope
import xxx.yyy.zzz.feature.drama.api.MAX_COMMENT_LENGTH

private const val AVATAR_SIZE_DP = 36
private const val AVATAR_FILL_ALPHA = 0.24f
private const val SEND_BUTTON_MIN_WIDTH_DP = 60
private const val COMPOSER_MAX_LINES = 3
private const val EMPTY_CTA_PADDING_V_DP = 10
private const val EMPTY_CTA_PADDING_H_DP = 20

@Composable
internal fun DramaCommentEmptyCard(
    scope: DramaCommentScope,
    onRequestWrite: () -> Unit,
    onSwitchToSeries: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Surface(
            color = DramaColors.CardSurface,
            shape = DramaShapes.Large,
            border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderSubtle),
            modifier = Modifier.fillMaxWidth().testTag("drama_comment_empty"),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(DramaSpacing.Xl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(DramaSpacing.Md),
            ) {
                Text(
                    text = "本集还没有评论",
                    color = DramaColors.TextPrimary,
                    fontSize = DramaTypeTokens.CardTitleSize,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "成为第一个聊聊本集剧情的观众，或在上方切换查看全剧讨论。",
                    color = DramaColors.TextSecondary,
                    fontSize = DramaTypeTokens.ChipSize,
                    lineHeight = DramaTypeTokens.BodyLineHeight,
                    textAlign = TextAlign.Center,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(DramaSpacing.Sm)) {
                    EmptyCommentActionButton(
                        label = "写第一条评论",
                        filled = true,
                        tag = "drama_comment_empty_cta",
                        onClick = onRequestWrite,
                    )
                    if (scope == DramaCommentScope.EPISODE) {
                        EmptyCommentActionButton(
                            label = "看全剧评论",
                            filled = false,
                            tag = "drama_comment_empty_series",
                            onClick = onSwitchToSeries,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyCommentActionButton(
    label: String,
    filled: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    Surface(
        color = if (filled) DramaColors.AccentBrand else DramaColors.PanelSurface,
        shape = DramaShapes.Pill,
        border = if (filled) null else BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
        modifier =
            Modifier
                .defaultMinSize(minHeight = MIN_INTERACTIVE_TARGET_DP.dp)
                .testTag(tag)
                .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = EMPTY_CTA_PADDING_H_DP.dp, vertical = EMPTY_CTA_PADDING_V_DP.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                color = if (filled) DramaColors.TextPrimary else DramaColors.TextSecondary,
                fontSize = DramaTypeTokens.BodySize,
                fontWeight = if (filled) FontWeight.SemiBold else FontWeight.Medium,
            )
        }
    }
}

@Composable
internal fun DramaCommentItemRow(
    item: DramaCommentItemUiModel,
    onToggleLike: () -> Unit,
) {
    val comment = item.comment
    Surface(
        color = DramaColors.CardSurface,
        shape = DramaShapes.Medium,
        border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderSubtle),
        modifier = Modifier.fillMaxWidth().testTag("drama_comment_item_${comment.id}"),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(DramaSpacing.Md),
            verticalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
        ) {
            CommentItemHeader(item = item, onToggleLike = onToggleLike)
            Text(
                text = comment.content,
                color = DramaColors.TextPrimary,
                fontSize = DramaTypeTokens.BodySize,
                lineHeight = DramaTypeTokens.BodyLineHeight,
                modifier = Modifier.fillMaxWidth().testTag("drama_comment_content_${comment.id}"),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CommentItemHeader(
    item: DramaCommentItemUiModel,
    onToggleLike: () -> Unit,
) {
    val comment = item.comment
    val tintColor = Color(comment.avatarColorHex)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(AVATAR_SIZE_DP.dp)
                    .background(tintColor.copy(alpha = AVATAR_FILL_ALPHA), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = comment.avatarInitial,
                color = tintColor,
                fontSize = DramaTypeTokens.BodySize,
                fontWeight = FontWeight.Bold,
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(DramaSpacing.Xs)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(DramaSpacing.Xs),
                verticalArrangement = Arrangement.spacedBy(DramaSpacing.Xs),
            ) {
                Text(
                    text = comment.authorName,
                    color = DramaColors.TextPrimary,
                    fontSize = DramaTypeTokens.BodySize,
                    fontWeight = FontWeight.SemiBold,
                )
                if (comment.isMine) {
                    CommentInlineBadge(label = "我", highlight = true)
                }
                item.episodeBadgeLabel?.let { epBadge ->
                    CommentInlineBadge(label = epBadge, highlight = false)
                }
            }
            Text(
                text = comment.relativeTimeLabel,
                color = DramaColors.TextSecondary,
                fontSize = DramaTypeTokens.ChipSize,
                modifier = Modifier.testTag("drama_comment_time_${comment.id}"),
            )
        }
        CommentLikeActionButton(
            commentId = comment.id,
            likeCount = item.displayedLikeCount,
            isLiked = item.isLiked,
            onClick = onToggleLike,
        )
    }
}

@Composable
private fun CommentInlineBadge(
    label: String,
    highlight: Boolean,
) {
    Surface(
        color = if (highlight) DramaColors.AccentSurfaceTint else DramaColors.PanelSurface,
        shape = DramaShapes.Pill,
        border =
            BorderStroke(
                DramaStrokes.Hairline,
                if (highlight) DramaColors.AccentBrand else DramaColors.BorderHairline,
            ),
    ) {
        Text(
            text = label,
            color = if (highlight) DramaColors.AccentBrand else DramaColors.TextSecondary,
            fontSize = DramaTypeTokens.ChipSize,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = DramaSpacing.Sm, vertical = DramaSpacing.Xs),
        )
    }
}

@Composable
private fun CommentLikeActionButton(
    commentId: String,
    likeCount: Int,
    isLiked: Boolean,
    onClick: () -> Unit,
) {
    val likeDesc = if (isLiked) "已赞评论 $likeCount" else "赞评论 $likeCount"
    Box(
        modifier =
            Modifier
                .defaultMinSize(minWidth = MIN_INTERACTIVE_TARGET_DP.dp, minHeight = MIN_INTERACTIVE_TARGET_DP.dp)
                .testTag("drama_comment_like_$commentId")
                .semantics { contentDescription = likeDesc }
                .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(DramaSpacing.Xs),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = DramaSpacing.Xs),
        ) {
            Text(
                text = if (isLiked) "♥" else "♡",
                color = if (isLiked) DramaColors.AccentBrand else DramaColors.TextSecondary,
                fontSize = DramaTypeTokens.BodySize,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = likeCount.toString(),
                color = if (isLiked) DramaColors.AccentBrand else DramaColors.TextSecondary,
                fontSize = DramaTypeTokens.ChipSize,
                fontWeight = if (isLiked) FontWeight.Bold else FontWeight.Medium,
            )
        }
    }
}

@Composable
internal fun DramaCommentComposerBar(
    draft: String,
    hitCharLimit: Boolean,
    focusRequester: FocusRequester,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
) {
    val canSend = draft.isNotBlank() && draft.length <= MAX_COMMENT_LENGTH
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DramaSpacing.Xs)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = onDraftChange,
                placeholder = { Text("发一条友善的剧评吧...", color = DramaColors.TextSecondary, fontSize = DramaTypeTokens.BodySize) },
                maxLines = COMPOSER_MAX_LINES,
                shape = DramaShapes.Medium,
                colors =
                    OutlinedTextFieldDefaults.colors(
                        focusedTextColor = DramaColors.TextPrimary,
                        unfocusedTextColor = DramaColors.TextPrimary,
                        focusedContainerColor = DramaColors.CardSurface,
                        unfocusedContainerColor = DramaColors.CardSurface,
                        focusedBorderColor = DramaColors.AccentBrand,
                        unfocusedBorderColor = DramaColors.BorderHairline,
                        cursorColor = DramaColors.AccentBrand,
                    ),
                modifier = Modifier.weight(1f).focusRequester(focusRequester).testTag("drama_comment_input"),
            )
            CommentSendButton(enabled = canSend, onClick = onSend)
        }
        if (hitCharLimit || draft.isNotEmpty()) {
            val isAtLimit = hitCharLimit || draft.length >= MAX_COMMENT_LENGTH
            val hintText =
                if (isAtLimit) "已达 $MAX_COMMENT_LENGTH 字上限（${draft.length}/$MAX_COMMENT_LENGTH）" else "${draft.length}/$MAX_COMMENT_LENGTH"
            Text(
                text = hintText,
                color = if (isAtLimit) DramaColors.AccentBrand else DramaColors.TextSecondary,
                fontSize = DramaTypeTokens.ChipSize,
                modifier = Modifier.testTag("drama_comment_char_limit"),
            )
        }
    }
}

@Composable
private fun CommentSendButton(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        color = if (enabled) DramaColors.AccentBrand else DramaColors.CardSurface,
        shape = DramaShapes.Pill,
        border = BorderStroke(DramaStrokes.Hairline, if (enabled) DramaColors.AccentBrand else DramaColors.BorderHairline),
        modifier =
            Modifier
                .defaultMinSize(minWidth = SEND_BUTTON_MIN_WIDTH_DP.dp, minHeight = MIN_INTERACTIVE_TARGET_DP.dp)
                .testTag("drama_comment_send")
                .clickable(enabled = enabled, onClick = onClick),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = DramaSpacing.Md, vertical = DramaSpacing.Sm),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "发送",
                color = if (enabled) DramaColors.TextPrimary else DramaColors.TextSecondary,
                fontSize = DramaTypeTokens.BodySize,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
internal fun DramaInfoCommentEntryCard(
    episodeNumber: Int,
    episodeCommentCount: Int,
    seriesCommentCount: Int,
    onClick: () -> Unit,
) {
    Card(
        shape = DramaShapes.Medium,
        border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
        colors = CardDefaults.cardColors(containerColor = DramaColors.CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = DramaStrokes.CardElevation),
        modifier =
            Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = MIN_INTERACTIVE_TARGET_DP.dp)
                .testTag("drama_info_comment_entry")
                .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(DramaSpacing.Lg),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(DramaSpacing.Xs)) {
                Text(
                    text = "本集评论（第 $episodeNumber 集） · $episodeCommentCount 条",
                    fontSize = DramaTypeTokens.CardTitleSize,
                    fontWeight = FontWeight.Bold,
                    color = DramaColors.TextPrimary,
                )
                Text(
                    text = "全剧共 $seriesCommentCount 条真实评论（与播放页、选集同源）",
                    fontSize = DramaTypeTokens.ChipSize,
                    color = DramaColors.TextSecondary,
                )
            }
            Text(
                text = "进入讨论 ▸",
                fontSize = DramaTypeTokens.BodySize,
                fontWeight = FontWeight.SemiBold,
                color = DramaColors.AccentBrand,
            )
        }
    }
}
