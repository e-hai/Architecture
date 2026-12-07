package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
import xxx.yyy.zzz.core.ui.DramaStrokes
import xxx.yyy.zzz.core.ui.DramaTypeTokens
import xxx.yyy.zzz.feature.drama.api.DramaEpisode
import xxx.yyy.zzz.feature.drama.api.MineSection

private const val USER_AVATAR_SIZE_DP = 52
private const val TOP_BAR_SPACER_WIDTH_DP = 56

/**
 * 计算「我的 → 追剧」入口实时角标计数（按剧集目录去重后匹配已追 `dramaId`）。
 */
internal fun countFollowedDramas(
    episodes: ImmutableList<DramaEpisode>,
    followedDramaIds: Set<String>,
): Int = episodes.map { it.dramaId }.distinct().count { it in followedDramaIds }

/**
 * D-12「我的」Tab 根页面：本地 mock 用户头 + 追剧/历史/下载/设置 4 大聚合入口与实时角标，全程采用阶段 B Token。
 */
@Composable
fun MineScreen(
    onOpenSection: (MineSection) -> Unit,
    onOpenEpisode: (Int) -> Unit,
    modifier: Modifier = Modifier,
    episodes: ImmutableList<DramaEpisode> = DramaSampleCatalog.defaultEpisodes,
    userStateRepository: DramaUserStateRepository = koinInject(),
) {
    val historyRecords by userStateRepository.watchHistoryFlow.collectAsStateWithLifecycle(
        initialValue = persistentListOf(),
    )
    val historyItems =
        remember(episodes, historyRecords) {
            buildWatchHistoryDisplayItems(episodes, historyRecords)
        }
    val followedDramaIds by userStateRepository.followedDramaIdsFlow.collectAsStateWithLifecycle(
        initialValue = persistentSetOf(),
    )
    val followedCount =
        remember(episodes, followedDramaIds) {
            countFollowedDramas(episodes, followedDramaIds)
        }
    val autoPlayNext by userStateRepository.autoPlayNextFlow.collectAsStateWithLifecycle(initialValue = true)
    val playbackSpeed by userStateRepository.playbackSpeedFlow.collectAsStateWithLifecycle(
        initialValue = DEFAULT_PLAYBACK_SPEED,
    )

    MineEntryList(
        historyItems = historyItems,
        followedCount = followedCount,
        settingsBadgeText = "${formatPlaybackSpeed(playbackSpeed)} · ${if (autoPlayNext) "连播开" else "连播关"}",
        onOpenSection = onOpenSection,
        onOpenEpisode = onOpenEpisode,
        modifier = modifier,
    )
}

@Composable
private fun MineEntryList(
    historyItems: ImmutableList<WatchHistoryDisplayItem>,
    followedCount: Int,
    settingsBadgeText: String,
    onOpenSection: (MineSection) -> Unit,
    onOpenEpisode: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestWatched = historyItems.firstOrNull()
    val historySubtitle =
        if (latestWatched != null) {
            "最近：《${latestWatched.episode.dramaTitle}》第 ${latestWatched.episode.episodeNumber} 集 · ${latestWatched.progressLabel}"
        } else {
            "暂无播放断点记录，去推荐或剧场看一集"
        }
    LazyColumn(
        modifier = modifier.fillMaxSize().background(DramaColors.PanelSurface),
        contentPadding = PaddingValues(DramaSpacing.Lg),
        verticalArrangement = Arrangement.spacedBy(DramaSpacing.Md),
    ) {
        item { MineUserHeaderCard(followedCount = followedCount, historyCount = historyItems.size) }
        item {
            WatchHistorySummaryCard(
                latestWatched = latestWatched,
                watchedCount = historyItems.size,
                onContinueWatch = {
                    if (latestWatched != null) onOpenEpisode(latestWatched.index) else onOpenSection(MineSection.HISTORY)
                },
            )
        }
        item {
            MineSectionEntriesColumn(
                followedCount = followedCount,
                historyCount = historyItems.size,
                historySubtitle = historySubtitle,
                settingsBadgeText = settingsBadgeText,
                onOpenSection = onOpenSection,
            )
        }
    }
}

@Composable
private fun MineSectionEntriesColumn(
    followedCount: Int,
    historyCount: Int,
    historySubtitle: String,
    settingsBadgeText: String,
    onOpenSection: (MineSection) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(DramaSpacing.Md)) {
        MineEntryCard(
            title = "追剧",
            subtitle = if (followedCount > 0) "已追 $followedCount 部短剧 · 进度与历史实时同步" else "暂无追剧，去推荐或剧场点追剧",
            badgeText = "$followedCount",
            badgeTag = "mine_badge_favorites",
            testTag = "mine_entry_favorites",
            onClick = { onOpenSection(MineSection.FAVORITES) },
        )
        MineEntryCard(
            title = "历史",
            subtitle = historySubtitle,
            badgeText = "$historyCount",
            badgeTag = "mine_badge_history",
            testTag = "mine_entry_history",
            onClick = { onOpenSection(MineSection.HISTORY) },
        )
        MineEntryCard(
            title = "下载",
            subtitle = "未开放 · 暂不支持离线缓存",
            badgeText = "0",
            badgeTag = "mine_badge_downloads",
            testTag = "mine_entry_downloads",
            onClick = { onOpenSection(MineSection.DOWNLOADS) },
        )
        MineEntryCard(
            title = "设置",
            subtitle = "自动连播、默认倍速、清缓存与青少年模式",
            badgeText = settingsBadgeText,
            badgeTag = "mine_badge_settings",
            testTag = "mine_entry_settings",
            onClick = { onOpenSection(MineSection.SETTINGS) },
        )
    }
}

@Composable
private fun MineUserHeaderCard(
    followedCount: Int,
    historyCount: Int,
) {
    Card(
        shape = DramaShapes.Large,
        border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
        colors = CardDefaults.cardColors(containerColor = DramaColors.CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = DramaStrokes.CardElevation),
        modifier = Modifier.fillMaxWidth().testTag("mine_user_header"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(DramaSpacing.Lg),
            horizontalArrangement = Arrangement.spacedBy(DramaSpacing.Md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = DramaShapes.Pill,
                color = DramaColors.AccentSurfaceTint,
                border = BorderStroke(DramaStrokes.Active, DramaColors.AccentBrand),
                modifier = Modifier.size(USER_AVATAR_SIZE_DP.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "体",
                        fontSize = DramaTypeTokens.FeedTitleSize,
                        fontWeight = FontWeight.Bold,
                        color = DramaColors.AccentBrand,
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(DramaSpacing.Xs),
            ) {
                Text(
                    text = "短剧体验官",
                    fontSize = DramaTypeTokens.FeedTitleSize,
                    fontWeight = FontWeight.Bold,
                    color = DramaColors.TextPrimary,
                    modifier = Modifier.testTag("mine_user_nickname"),
                )
                Text(
                    text = "本地体验账号 · 无需登录 · 追剧 $followedCount · 历史 $historyCount",
                    fontSize = DramaTypeTokens.BodySize,
                    color = DramaColors.TextSecondary,
                )
            }
        }
    }
}

/**
 * 「我的」Tab 压栈二级页面：统一承载追剧、历史、下载占位与设置 4 大功能页。
 */
@Composable
fun MineSectionScreen(
    section: MineSection,
    onBack: () -> Unit,
    onOpenEpisode: (Int) -> Unit,
    modifier: Modifier = Modifier,
    episodes: ImmutableList<DramaEpisode> = DramaSampleCatalog.defaultEpisodes,
    userStateRepository: DramaUserStateRepository = koinInject(),
) {
    val historyRecords by userStateRepository.watchHistoryFlow.collectAsStateWithLifecycle(
        initialValue = persistentListOf(),
    )
    val historyItems =
        remember(episodes, historyRecords) {
            buildWatchHistoryDisplayItems(episodes, historyRecords)
        }
    val followedDramaIds by userStateRepository.followedDramaIdsFlow.collectAsStateWithLifecycle(
        initialValue = persistentSetOf(),
    )
    val followedItems =
        remember(episodes, followedDramaIds, historyRecords) {
            buildFollowedDramaItems(episodes, followedDramaIds, historyRecords)
        }
    val coroutineScope = rememberCoroutineScope()

    Column(modifier = modifier.fillMaxSize().background(DramaColors.PanelSurface)) {
        MineSectionTopBar(section = section, onBack = onBack)
        when (section) {
            MineSection.FAVORITES -> {
                FavoritesDetailContent(
                    followedItems = followedItems,
                    onOpenEpisode = onOpenEpisode,
                    onUnfollow = { dramaId ->
                        coroutineScope.launch {
                            userStateRepository.unfollowDrama(dramaId)
                            CoreLog.i(LogTags.VIDEO, "DramaFeed toggled follow dramaId=$dramaId followed=false (favorites)")
                        }
                    },
                )
            }

            MineSection.HISTORY -> {
                HistoryDetailContent(
                    historyItems = historyItems,
                    onOpenEpisode = onOpenEpisode,
                    onDeleteEpisode = { episodeId ->
                        coroutineScope.launch { userStateRepository.removeWatchHistory(episodeId) }
                    },
                    onClearAll = { coroutineScope.launch { userStateRepository.clearWatchHistory() } },
                )
            }

            MineSection.DOWNLOADS -> {
                DownloadsPlaceholderContent()
            }

            MineSection.SETTINGS -> {
                SettingsDetailContent(userStateRepository = userStateRepository, episodes = episodes)
            }
        }
    }
}

@Composable
private fun MineSectionTopBar(
    section: MineSection,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = DramaSpacing.Sm, vertical = DramaSpacing.Xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(
            modifier =
                Modifier
                    .defaultMinSize(minWidth = MIN_INTERACTIVE_TARGET_DP.dp, minHeight = MIN_INTERACTIVE_TARGET_DP.dp)
                    .testTag("mine_section_back")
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
            text = sectionTitle(section),
            fontSize = DramaTypeTokens.SheetTitleSize,
            fontWeight = FontWeight.Bold,
            color = DramaColors.TextPrimary,
            modifier = Modifier.testTag("mine_section_title"),
        )
        Spacer(modifier = Modifier.padding(horizontal = TOP_BAR_SPACER_WIDTH_DP.dp / 2))
    }
}

@Composable
private fun WatchHistorySummaryCard(
    latestWatched: WatchHistoryDisplayItem?,
    watchedCount: Int,
    onContinueWatch: () -> Unit,
) {
    Card(
        shape = DramaShapes.Medium,
        border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
        colors = CardDefaults.cardColors(containerColor = DramaColors.CardSurfaceElevated),
        elevation = CardDefaults.cardElevation(defaultElevation = DramaStrokes.CardElevation),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onContinueWatch),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(DramaSpacing.Lg),
            verticalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "最近观看",
                    fontSize = DramaTypeTokens.ChipSize,
                    color = DramaColors.AccentBrand,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "已记录 $watchedCount 集",
                    fontSize = DramaTypeTokens.ChipSize,
                    color = DramaColors.TextSecondary,
                )
            }
            if (latestWatched != null) {
                val ep = latestWatched.episode
                Text(
                    text = "${ep.dramaTitle} · 第 ${ep.episodeNumber} 集 (${latestWatched.progressLabel})",
                    fontSize = DramaTypeTokens.CardTitleSize,
                    fontWeight = FontWeight.Bold,
                    color = DramaColors.TextPrimary,
                )
                LinearProgressIndicator(
                    progress = { latestWatched.progressFraction },
                    color = DramaColors.AccentBrand,
                    trackColor = DramaColors.PanelSurface,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "${latestWatched.progressLabel} · 点击继续播放",
                    fontSize = DramaTypeTokens.BodySize,
                    color = DramaColors.TextSecondary,
                )
            } else {
                Text(
                    text = "暂无观看进度，前往推荐或剧场开始播放",
                    fontSize = DramaTypeTokens.BodySize,
                    color = DramaColors.TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun MineEntryCard(
    title: String,
    subtitle: String,
    badgeText: String,
    badgeTag: String,
    testTag: String,
    onClick: () -> Unit,
) {
    Card(
        shape = DramaShapes.Medium,
        border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
        colors = CardDefaults.cardColors(containerColor = DramaColors.CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = DramaStrokes.CardElevation),
        modifier = Modifier.fillMaxWidth().testTag(testTag).clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(DramaSpacing.Lg),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f).padding(end = DramaSpacing.Md),
                verticalArrangement = Arrangement.spacedBy(DramaSpacing.Xs),
            ) {
                Text(
                    text = title,
                    fontSize = DramaTypeTokens.CardTitleSize,
                    fontWeight = FontWeight.SemiBold,
                    color = DramaColors.TextPrimary,
                )
                Text(
                    text = subtitle,
                    fontSize = DramaTypeTokens.BodySize,
                    color = DramaColors.TextSecondary,
                )
            }
            Surface(
                shape = DramaShapes.Pill,
                color = DramaColors.CardSurfaceElevated,
                border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = DramaSpacing.Md, vertical = DramaSpacing.Xs),
                    horizontalArrangement = Arrangement.spacedBy(DramaSpacing.Xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = badgeText,
                        fontSize = DramaTypeTokens.ChipSize,
                        fontWeight = FontWeight.SemiBold,
                        color = DramaColors.AccentBrand,
                        modifier = Modifier.testTag(badgeTag),
                    )
                    Text(
                        text = "→",
                        fontSize = DramaTypeTokens.ChipSize,
                        color = DramaColors.TextSecondary,
                    )
                }
            }
        }
    }
}

@Composable
internal fun PlaceholderSectionContent(
    headline: String,
    description: String,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(DramaSpacing.Xl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = headline,
            fontSize = DramaTypeTokens.SheetTitleSize,
            fontWeight = FontWeight.Bold,
            color = DramaColors.TextPrimary,
        )
        Spacer(modifier = Modifier.height(DramaSpacing.Sm))
        Text(
            text = description,
            fontSize = DramaTypeTokens.BodySize,
            color = DramaColors.TextSecondary,
        )
    }
}

private fun sectionTitle(section: MineSection): String =
    when (section) {
        MineSection.FAVORITES -> "追剧"
        MineSection.HISTORY -> "历史"
        MineSection.DOWNLOADS -> "下载"
        MineSection.SETTINGS -> "设置"
    }
