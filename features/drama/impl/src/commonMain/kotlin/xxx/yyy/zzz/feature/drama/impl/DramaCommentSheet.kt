package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.launch
import xxx.yyy.zzz.core.ui.DramaColors
import xxx.yyy.zzz.core.ui.DramaShapes
import xxx.yyy.zzz.core.ui.DramaSpacing
import xxx.yyy.zzz.core.ui.DramaStrokes
import xxx.yyy.zzz.core.ui.DramaTypeTokens
import xxx.yyy.zzz.feature.drama.api.DramaCommentScope
import xxx.yyy.zzz.feature.drama.api.DramaEpisode
import xxx.yyy.zzz.feature.drama.api.MAX_COMMENT_LENGTH

private const val COMMENT_SHEET_HEIGHT_FRACTION = 0.88f

/**
 * 独立弹出式评论列表半屏弹窗，供详情页等非推荐流页面直接拉起并保持与播放页完全一致的体验。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DramaCommentBottomSheet(
    episode: DramaEpisode,
    commentStoreState: DramaCommentStoreState,
    commentRepository: DramaCommentRepository,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DramaColors.PanelSurface,
        contentColor = DramaColors.TextPrimary,
        modifier = modifier.testTag("drama_comment_sheet"),
    ) {
        DramaCommentSheetContent(
            episode = episode,
            commentStoreState = commentStoreState,
            commentRepository = commentRepository,
            onDismiss = onDismiss,
        )
    }
}

/**
 * D-14 真实评论列表面板内容：支持本集 / 全剧范围切换、倒序时间展现、评论点赞持久化与底部发表栏。
 */
@Composable
internal fun DramaCommentSheetContent(
    episode: DramaEpisode,
    commentStoreState: DramaCommentStoreState,
    commentRepository: DramaCommentRepository,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var scope by rememberSaveable(episode.id) { mutableStateOf(DramaCommentScope.EPISODE) }
    var draft by rememberSaveable(episode.id) { mutableStateOf("") }
    var hitCharLimit by remember(episode.id) { mutableStateOf(false) }
    var pendingScrollCommentId by remember { mutableStateOf<String?>(null) }

    val listState = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }
    val coroutineScope = rememberCoroutineScope()
    val items =
        remember(episode.dramaId, episode.id, scope, commentStoreState) {
            resolveCommentItems(episode.dramaId, episode.id, scope, commentStoreState)
        }
    DramaCommentScrollEffects(scope, pendingScrollCommentId, items.firstOrNull()?.comment?.id, listState) { pendingScrollCommentId = null }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .fillMaxHeight(
                    COMMENT_SHEET_HEIGHT_FRACTION,
                ).imePadding()
                .navigationBarsPadding()
                .padding(horizontal = DramaSpacing.Lg),
    ) {
        DramaCommentSheetTopSection(episode, items.size, commentStoreState, scope, { scope = it }, onDismiss)
        DramaCommentListArea(
            items = items,
            scope = scope,
            listState = listState,
            onToggleLike = { commentId -> coroutineScope.launch { commentRepository.toggleLikeComment(commentId) } },
            onRequestWrite = { focusRequester.requestFocus() },
            onSwitchToSeries = { scope = DramaCommentScope.SERIES },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(DramaSpacing.Sm))
        DramaCommentComposerBar(
            draft = draft,
            hitCharLimit = hitCharLimit,
            focusRequester = focusRequester,
            onDraftChange = { incoming ->
                hitCharLimit = incoming.length >= MAX_COMMENT_LENGTH
                draft = if (incoming.length > MAX_COMMENT_LENGTH) incoming.take(MAX_COMMENT_LENGTH) else incoming
            },
            onSend = {
                coroutineScope.launch {
                    val result = commentRepository.postComment(episode = episode, rawContent = draft)
                    if (result is DramaCommentPostResult.Success) {
                        draft = ""
                        hitCharLimit = false
                        pendingScrollCommentId = result.comment.id
                    }
                }
            },
        )
        Spacer(modifier = Modifier.height(DramaSpacing.Md))
    }
}

@Composable
private fun DramaCommentScrollEffects(
    scope: DramaCommentScope,
    pendingScrollCommentId: String?,
    topCommentId: String?,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onConsume: () -> Unit,
) {
    val latestOnConsume by rememberUpdatedState(onConsume)
    LaunchedEffect(scope) {
        if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
            listState.scrollToItem(0)
        }
    }
    LaunchedEffect(pendingScrollCommentId, topCommentId) {
        if (pendingScrollCommentId != null && topCommentId == pendingScrollCommentId) {
            listState.scrollToItem(0)
            latestOnConsume()
        }
    }
}

@Suppress("LongParameterList")
@Composable
private fun DramaCommentSheetTopSection(
    episode: DramaEpisode,
    displayedCount: Int,
    commentStoreState: DramaCommentStoreState,
    scope: DramaCommentScope,
    onSelectScope: (DramaCommentScope) -> Unit,
    onDismiss: () -> Unit,
) {
    val episodeCount = remember(episode.id, commentStoreState) { computeEpisodeCommentCount(episode.id, commentStoreState) }
    val seriesCount = remember(episode.dramaId, commentStoreState) { computeSeriesCommentCount(episode.dramaId, commentStoreState) }

    Column(modifier = Modifier.fillMaxWidth()) {
        ActionSheetHeader(
            title = "评论 · $displayedCount 条",
            subtitle = "《${episode.dramaTitle}》 · 第 ${episode.episodeNumber}/${episode.totalEpisodes} 集",
            closeTag = "drama_comment_close",
            onDismiss = onDismiss,
        )
        Spacer(modifier = Modifier.height(DramaSpacing.Md))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DramaSpacing.Sm)) {
            DramaScopeChip("本集评论 ($episodeCount)", scope == DramaCommentScope.EPISODE, "drama_comment_scope_episode", {
                onSelectScope(DramaCommentScope.EPISODE)
            }, Modifier.weight(1f))
            DramaScopeChip("全剧评论 ($seriesCount)", scope == DramaCommentScope.SERIES, "drama_comment_scope_series", {
                onSelectScope(DramaCommentScope.SERIES)
            }, Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(DramaSpacing.Md))
    }
}

@Composable
private fun DramaScopeChip(
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = if (selected) DramaColors.AccentSurfaceTint else DramaColors.CardSurface,
        shape = DramaShapes.Pill,
        border = BorderStroke(DramaStrokes.Hairline, if (selected) DramaColors.AccentBrand else DramaColors.BorderHairline),
        modifier = modifier.defaultMinSize(minHeight = MIN_INTERACTIVE_TARGET_DP.dp).testTag(tag).clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = DramaSpacing.Md, vertical = DramaSpacing.Sm),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                color = if (selected) DramaColors.AccentBrand else DramaColors.TextSecondary,
                fontSize = DramaTypeTokens.ChipSize,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Suppress("LongParameterList")
@Composable
private fun DramaCommentListArea(
    items: ImmutableList<DramaCommentItemUiModel>,
    scope: DramaCommentScope,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onToggleLike: (String) -> Unit,
    onRequestWrite: () -> Unit,
    onSwitchToSeries: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) {
        DramaCommentEmptyCard(scope = scope, onRequestWrite = onRequestWrite, onSwitchToSeries = onSwitchToSeries, modifier = modifier)
        return
    }
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(vertical = DramaSpacing.Xs),
        verticalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
        modifier = modifier.testTag("drama_comment_list"),
    ) {
        items(items, key = { item -> item.comment.id }) { item ->
            DramaCommentItemRow(item = item, onToggleLike = { onToggleLike(item.comment.id) })
        }
    }
}
