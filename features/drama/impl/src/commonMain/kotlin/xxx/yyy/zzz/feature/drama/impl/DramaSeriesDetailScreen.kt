package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import xxx.yyy.zzz.core.log.CoreLog
import xxx.yyy.zzz.core.log.LogTags
import xxx.yyy.zzz.core.ui.DramaColors
import xxx.yyy.zzz.core.ui.DramaShapes
import xxx.yyy.zzz.core.ui.DramaSpacing
import xxx.yyy.zzz.core.ui.DramaStatusChip
import xxx.yyy.zzz.core.ui.DramaStatusTone
import xxx.yyy.zzz.core.ui.DramaStrokes
import xxx.yyy.zzz.core.ui.DramaTypeTokens
import xxx.yyy.zzz.feature.drama.api.DramaEpisode
import xxx.yyy.zzz.feature.drama.api.DramaSeriesInfo

private const val HERO_POSTER_WIDTH_DP = 96
private const val HERO_POSTER_HEIGHT_DP = 132
private const val TOP_BAR_SPACER_WIDTH_DP = 56
private const val HERO_TITLE_SP = 19
private const val HERO_TITLE_LINE_HEIGHT_SP = 25
private const val POSTER_TITLE_SP = 15
private const val POSTER_TITLE_LINE_HEIGHT_SP = 20
private const val POSTER_ACCENT_BAR_WIDTH_DP = 24
private const val POSTER_ACCENT_BAR_HEIGHT_DP = 2
private const val POSTER_ACCENT_GLOW_ALPHA = 0.24f
private const val SYNOPSIS_COLLAPSED_LINES = 3
private const val BUTTON_VERTICAL_PADDING_DP = 10

private val posterGradientColors =
    listOf(
        Color(0xFF2B2238),
        Color(0xFF1A1E2E),
        Color(0xFF12141E),
    )

/**
 * D-19 剧集详情落地页：展示整部剧信息、长简介展开/收起、同源追剧态、观看进度回显、
 * 复用选集面板交互的选集网格与同题材本地推荐。
 *
 * @param dramaId 目标短剧唯一标识
 * @param onBack 返回上一级页面回调
 * @param onOpenEpisode 点击某集或「继续播放」进入播放页（传入全局剧集索引）
 * @param onOpenRelatedDrama 点击相关推荐短剧进入对应剧集详情页
 * @param modifier Compose 布局修饰符
 * @param episodes 可选片单列表（默认使用本地目录）
 * @param userStateRepository 统一用户状态仓库
 */
@Suppress("LongParameterList")
@Composable
fun DramaSeriesDetailScreen(
    dramaId: String,
    onBack: () -> Unit,
    onOpenEpisode: (Int) -> Unit,
    onOpenRelatedDrama: (String) -> Unit,
    modifier: Modifier = Modifier,
    episodes: ImmutableList<DramaEpisode> = DramaSampleCatalog.defaultEpisodes,
    userStateRepository: DramaUserStateRepository = koinInject(),
    commentRepository: DramaCommentRepository = koinInject(),
    guardRepository: ContentGuardRepository = koinInject(),
) {
    val followedDramaIds by userStateRepository.followedDramaIdsFlow.collectAsStateWithLifecycle(persistentSetOf())
    val historyRecords by userStateRepository.watchHistoryFlow.collectAsStateWithLifecycle(persistentListOf())
    val activeEpisodeId by userStateRepository.activeEpisodeIdFlow.collectAsStateWithLifecycle()
    val commentStoreState by commentRepository.commentStateFlow.collectAsStateWithLifecycle(DramaCommentStoreState())
    val guardState by guardRepository.guardStateFlow.collectAsStateWithLifecycle(
        ContentGuardState(enabled = guardRepository.isGuardEnabledSync()),
    )
    val uiModel =
        remember(dramaId, episodes, followedDramaIds, historyRecords, activeEpisodeId, guardState.enabled) {
            buildDramaSeriesDetailUiModel(dramaId, episodes, followedDramaIds, historyRecords, activeEpisodeId, guardState.enabled)
        }
    val coroutineScope = rememberCoroutineScope()
    var isCommentSheetOpen by rememberSaveable(dramaId) { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize().background(DramaColors.PanelSurface)) {
        DramaInfoTopBar(onBack = onBack)
        when {
            isDramaBlocked(dramaId = dramaId, guardEnabled = guardState.enabled) -> {
                DramaGuardBlockedView(dramaTitle = uiModel?.series?.dramaTitle, onBack = onBack)
            }

            uiModel == null -> {
                PlaceholderSectionContent("暂未找到该剧集", "目录中暂无对应剧集信息，请返回剧场或推荐页选择其他短剧。")
            }

            else -> {
                val summary =
                    remember(uiModel, activeEpisodeId, commentStoreState) {
                        resolveDetailCommentSummary(uiModel, activeEpisodeId, commentStoreState)
                    }
                DramaSeriesDetailContent(
                    uiModel = uiModel,
                    commentTargetEpisode = summary.targetEpisode,
                    episodeCommentCount = summary.episodeCount,
                    seriesCommentCount = summary.seriesCount,
                    onToggleFollow = {
                        coroutineScope.launch {
                            CoreLog.i(
                                LogTags.VIDEO,
                                "DramaFeed toggled follow dramaId=$dramaId followed=${userStateRepository.toggleFollowDrama(
                                    dramaId,
                                )} (detail)",
                            )
                        }
                    },
                    onOpenEpisode = onOpenEpisode,
                    onOpenComment = { isCommentSheetOpen = true },
                    onOpenRelatedDrama = onOpenRelatedDrama,
                )
                if (isCommentSheetOpen) {
                    DramaCommentBottomSheet(summary.targetEpisode, commentStoreState, commentRepository, onDismiss = {
                        isCommentSheetOpen =
                            false
                    })
                }
            }
        }
    }
}

@Composable
private fun DramaInfoTopBar(onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = DramaSpacing.Sm, vertical = DramaSpacing.Xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(
            modifier =
                Modifier
                    .defaultMinSize(
                        minWidth = MIN_INTERACTIVE_TARGET_DP.dp,
                        minHeight = MIN_INTERACTIVE_TARGET_DP.dp,
                    ).testTag("drama_info_back")
                    .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "← 返回",
                fontSize = DramaTypeTokens.BodySize,
                fontWeight = FontWeight.SemiBold,
                color = DramaColors.TextPrimary,
            )
        }
        Text(
            text = "剧集详情",
            fontSize = DramaTypeTokens.SheetTitleSize,
            fontWeight = FontWeight.Bold,
            color = DramaColors.TextPrimary,
            modifier = Modifier.testTag("drama_info_header_title"),
        )
        Spacer(modifier = Modifier.width(TOP_BAR_SPACER_WIDTH_DP.dp))
    }
}

@Composable
private fun DramaSeriesDetailContent(
    uiModel: DramaSeriesDetailUiModel,
    commentTargetEpisode: DramaEpisode,
    episodeCommentCount: Int,
    seriesCommentCount: Int,
    onToggleFollow: () -> Unit,
    onOpenEpisode: (Int) -> Unit,
    onOpenComment: () -> Unit,
    onOpenRelatedDrama: (String) -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(DramaSpacing.Lg),
        verticalArrangement = Arrangement.spacedBy(DramaSpacing.Md),
        modifier = Modifier.fillMaxSize().testTag("drama_info_scroll_list"),
    ) {
        item {
            DramaInfoHeroCard(
                series = uiModel.series,
                isFollowed = uiModel.isFollowed,
                hasResume = uiModel.resumeSummary != null,
                onToggleFollow = onToggleFollow,
                onPrimaryPlayClick = { onOpenEpisode(uiModel.primaryPlayEpisodeIndex) },
            )
        }
        uiModel.resumeSummary?.let { resumeSummary ->
            item {
                DramaInfoResumeCard(
                    resumeSummary = resumeSummary,
                    onContinueClick = { onOpenEpisode(resumeSummary.episodeGlobalIndex) },
                )
            }
        }
        item {
            DramaInfoSynopsisCard(synopsis = uiModel.series.synopsis)
        }
        item {
            DramaInfoEpisodesCard(
                selectionItems = uiModel.selectionItems,
                onOpenEpisode = onOpenEpisode,
            )
        }
        item {
            DramaInfoCommentEntryCard(
                episodeNumber = commentTargetEpisode.episodeNumber,
                episodeCommentCount = episodeCommentCount,
                seriesCommentCount = seriesCommentCount,
                onClick = onOpenComment,
            )
        }
        if (uiModel.relatedSeries.isNotEmpty()) {
            item {
                DramaInfoRelatedSection(
                    relatedSeries = uiModel.relatedSeries,
                    onOpenRelatedDrama = onOpenRelatedDrama,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DramaInfoHeroCard(
    series: DramaSeriesInfo,
    isFollowed: Boolean,
    hasResume: Boolean,
    onToggleFollow: () -> Unit,
    onPrimaryPlayClick: () -> Unit,
) {
    Card(
        shape = DramaShapes.Large,
        border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
        colors = CardDefaults.cardColors(containerColor = DramaColors.CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = DramaStrokes.CardElevation),
        modifier = Modifier.fillMaxWidth().testTag("drama_info_hero_card"),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(DramaSpacing.Lg),
            verticalArrangement = Arrangement.spacedBy(DramaSpacing.Md),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DramaSpacing.Md),
                verticalAlignment = Alignment.Top,
            ) {
                DramaSeriesPosterThumb(series = series)
                DramaHeroMetaColumn(
                    series = series,
                    modifier = Modifier.weight(1f),
                )
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
                verticalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
            ) {
                DramaFollowActionButton(
                    isFollowed = isFollowed,
                    onClick = onToggleFollow,
                )
                DramaPrimaryPlayButton(
                    label = if (hasResume) "▶ 继续播放" else "▶ 从第 1 集开看",
                    testTag = "drama_info_primary_play_button",
                    onClick = onPrimaryPlayClick,
                )
            }
        }
    }
}

private val posterGlowBrush =
    Brush.radialGradient(
        colors = listOf(DramaColors.AccentBrand.copy(alpha = POSTER_ACCENT_GLOW_ALPHA), Color.Transparent),
    )

@Composable
private fun DramaSeriesPosterThumb(series: DramaSeriesInfo) {
    Surface(
        shape = DramaShapes.Medium,
        border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
        modifier = Modifier.size(width = HERO_POSTER_WIDTH_DP.dp, height = HERO_POSTER_HEIGHT_DP.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(posterGradientColors))
                    .background(posterGlowBrush)
                    .padding(DramaSpacing.Sm),
        ) {
            Text(
                text = series.genres.firstOrNull() ?: "短剧",
                color = DramaColors.AccentBrand,
                fontSize = DramaTypeTokens.MicroBadgeSize,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.TopStart),
            )
            Column(
                modifier = Modifier.fillMaxWidth().align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(DramaSpacing.Xs),
            ) {
                Text(
                    text = series.dramaTitle,
                    color = DramaColors.TextPrimary,
                    fontSize = POSTER_TITLE_SP.sp,
                    lineHeight = POSTER_TITLE_LINE_HEIGHT_SP.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(
                    modifier =
                        Modifier
                            .size(width = POSTER_ACCENT_BAR_WIDTH_DP.dp, height = POSTER_ACCENT_BAR_HEIGHT_DP.dp)
                            .background(DramaColors.AccentBrand, DramaShapes.Pill),
                )
                Text(text = "精选短剧", color = DramaColors.TextTertiary, fontSize = DramaTypeTokens.MicroBadgeSize)
            }
            Text(
                text = series.updateStatusLabel,
                color = DramaColors.TextSecondary,
                fontSize = DramaTypeTokens.MicroBadgeSize,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DramaHeroMetaColumn(
    series: DramaSeriesInfo,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
    ) {
        Text(
            text = "《${series.dramaTitle}》",
            fontSize = HERO_TITLE_SP.sp,
            lineHeight = HERO_TITLE_LINE_HEIGHT_SP.sp,
            fontWeight = FontWeight.Bold,
            color = DramaColors.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("drama_info_title"),
        )
        Text(
            text = "全 ${series.totalEpisodes} 集 · ${series.updateStatusLabel}",
            fontSize = DramaTypeTokens.BodySize,
            color = DramaColors.TextSecondary,
            modifier = Modifier.testTag("drama_info_status"),
        )
        if (series.genres.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(DramaSpacing.Xs),
                verticalArrangement = Arrangement.spacedBy(DramaSpacing.Xs),
                modifier = Modifier.testTag("drama_info_genres"),
            ) {
                series.genres.forEach { genre ->
                    DramaStatusChip(
                        label = genre,
                        tone = DramaStatusTone.NEUTRAL,
                    )
                }
            }
        }
    }
}

@Composable
private fun DramaFollowActionButton(
    isFollowed: Boolean,
    onClick: () -> Unit,
) {
    val label = if (isFollowed) "★ 已追" else "+ 追剧"
    val containerColor = if (isFollowed) DramaColors.AccentSurfaceTint else DramaColors.CardSurfaceElevated
    val borderColor = if (isFollowed) DramaColors.AccentBrand else DramaColors.BorderHairline
    val textColor = if (isFollowed) DramaColors.AccentBrand else DramaColors.TextPrimary

    Box(
        modifier =
            Modifier
                .defaultMinSize(
                    minWidth = MIN_INTERACTIVE_TARGET_DP.dp,
                    minHeight = MIN_INTERACTIVE_TARGET_DP.dp,
                ).testTag("drama_info_follow_button")
                .semantics { contentDescription = if (isFollowed) "已追，点击取消追剧" else "追剧" }
                .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = containerColor,
            shape = DramaShapes.Pill,
            border = BorderStroke(DramaStrokes.Hairline, borderColor),
        ) {
            Text(
                text = label,
                color = textColor,
                fontSize = DramaTypeTokens.BodySize,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                modifier =
                    Modifier.padding(
                        horizontal = DramaSpacing.Lg,
                        vertical = BUTTON_VERTICAL_PADDING_DP.dp,
                    ),
            )
        }
    }
}

@Composable
private fun DramaPrimaryPlayButton(
    label: String,
    testTag: String,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .defaultMinSize(
                    minWidth = MIN_INTERACTIVE_TARGET_DP.dp,
                    minHeight = MIN_INTERACTIVE_TARGET_DP.dp,
                ).testTag(testTag)
                .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = DramaColors.AccentBrand,
            shape = DramaShapes.Pill,
            border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
        ) {
            Text(
                text = label,
                color = DramaColors.TextPrimary,
                fontSize = DramaTypeTokens.BodySize,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                modifier =
                    Modifier.padding(
                        horizontal = DramaSpacing.Lg,
                        vertical = BUTTON_VERTICAL_PADDING_DP.dp,
                    ),
            )
        }
    }
}

@Composable
private fun DramaInfoResumeCard(
    resumeSummary: DramaSeriesResumeSummary,
    onContinueClick: () -> Unit,
) {
    Card(
        shape = DramaShapes.Medium,
        border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
        colors = CardDefaults.cardColors(containerColor = DramaColors.CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = DramaStrokes.CardElevation),
        modifier = Modifier.fillMaxWidth().testTag("drama_info_resume_card"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = DramaSpacing.Lg, vertical = DramaSpacing.Md),
            horizontalArrangement = Arrangement.spacedBy(DramaSpacing.Md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(DramaSpacing.Xs),
            ) {
                Text(
                    text = "最近观看记录",
                    fontSize = DramaTypeTokens.ChipSize,
                    color = DramaColors.TextSecondary,
                )
                Text(
                    text = resumeSummary.bannerText,
                    fontSize = DramaTypeTokens.CardTitleSize,
                    fontWeight = FontWeight.Bold,
                    color = DramaColors.AccentBrand,
                    modifier = Modifier.testTag("drama_info_resume_text"),
                )
            }
            DramaPrimaryPlayButton(
                label = "继续播放",
                testTag = "drama_info_continue_button",
                onClick = onContinueClick,
            )
        }
    }
}

@Composable
private fun DramaInfoSynopsisCard(synopsis: String) {
    var isExpanded by rememberSaveable(synopsis) { mutableStateOf(false) }

    Card(
        shape = DramaShapes.Medium,
        border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
        colors = CardDefaults.cardColors(containerColor = DramaColors.CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = DramaStrokes.CardElevation),
        modifier = Modifier.fillMaxWidth().testTag("drama_info_synopsis_card"),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(DramaSpacing.Lg),
            verticalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
        ) {
            Text(
                text = "剧情简介",
                fontSize = DramaTypeTokens.CardTitleSize,
                fontWeight = FontWeight.Bold,
                color = DramaColors.TextPrimary,
            )
            Text(
                text = synopsis,
                fontSize = DramaTypeTokens.BodySize,
                lineHeight = DramaTypeTokens.BodyLineHeight,
                color = DramaColors.TextSecondary,
                maxLines = if (isExpanded) Int.MAX_VALUE else SYNOPSIS_COLLAPSED_LINES,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("drama_info_synopsis_text"),
            )
            Box(
                modifier =
                    Modifier
                        .defaultMinSize(
                            minWidth = MIN_INTERACTIVE_TARGET_DP.dp,
                            minHeight = MIN_INTERACTIVE_TARGET_DP.dp,
                        ).testTag("drama_info_synopsis_toggle")
                        .clickable { isExpanded = !isExpanded },
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = if (isExpanded) "收起简介 ▲" else "展开全部 ▼",
                    fontSize = DramaTypeTokens.ChipSize,
                    fontWeight = FontWeight.SemiBold,
                    color = DramaColors.AccentBrand,
                )
            }
        }
    }
}

@Composable
private fun DramaInfoEpisodesCard(
    selectionItems: ImmutableList<EpisodeSelectionItem>,
    onOpenEpisode: (Int) -> Unit,
) {
    Card(
        shape = DramaShapes.Medium,
        border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
        colors = CardDefaults.cardColors(containerColor = DramaColors.CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = DramaStrokes.CardElevation),
        modifier = Modifier.fillMaxWidth().testTag("drama_info_episodes_card"),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(DramaSpacing.Lg),
            verticalArrangement = Arrangement.spacedBy(DramaSpacing.Md),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "选集",
                    fontSize = DramaTypeTokens.CardTitleSize,
                    fontWeight = FontWeight.Bold,
                    color = DramaColors.TextPrimary,
                )
                Text(
                    text = "点击集数直接播放",
                    fontSize = DramaTypeTokens.ChipSize,
                    color = DramaColors.TextSecondary,
                )
            }
            EpisodeSelectionGrid(
                items = selectionItems,
                onSelectEpisode = onOpenEpisode,
                testTagPrefix = "drama_info_episode",
            )
        }
    }
}
