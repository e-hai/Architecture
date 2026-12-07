package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import xxx.yyy.zzz.core.log.CoreLog
import xxx.yyy.zzz.core.log.LogTags
import xxx.yyy.zzz.core.ui.DramaShapes
import xxx.yyy.zzz.core.ui.DramaSpacing
import xxx.yyy.zzz.core.ui.DramaStrokes
import xxx.yyy.zzz.core.video.CoreVideo
import xxx.yyy.zzz.feature.drama.api.DramaEpisode
import xxx.yyy.zzz.feature.drama.api.DramaSettingsResult
import xxx.yyy.zzz.feature.drama.api.MineSection

private const val PROGRESS_PERCENT_DIVISOR = 100f
private const val MS_PER_SECOND = 1000L

internal data class WatchedEpisodeRecord(
    val index: Int,
    val episode: DramaEpisode,
    val positionMs: Long,
    val progressPercent: Int,
)

/**
 * 「我的」Tab 根页面，展示实时读取的 [CoreVideo] 观看断点摘要与观看历史、收藏、设置三大入口。
 */
@Composable
fun MineScreen(
    onOpenSection: (MineSection) -> Unit,
    onOpenEpisode: (Int) -> Unit,
    modifier: Modifier = Modifier,
    appliedSettings: DramaSettingsResult? = null,
    settingsResultCount: Int = 0,
    episodes: ImmutableList<DramaEpisode> = DramaSampleCatalog.defaultEpisodes,
    userStateRepository: DramaUserStateRepository = koinInject(),
) {
    var refreshTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        refreshTick += 1
    }
    val watchedRecords = remember(episodes, refreshTick) { collectWatchedRecords(episodes) }
    val followedDramaIds by userStateRepository.followedDramaIdsFlow.collectAsStateWithLifecycle(
        initialValue = persistentSetOf(),
    )
    val followedCount =
        remember(episodes, followedDramaIds) {
            episodes.map { it.dramaId }.distinct().count { it in followedDramaIds }
        }

    MineEntryList(
        watchedRecords = watchedRecords,
        followedCount = followedCount,
        appliedSettings = appliedSettings,
        settingsResultCount = settingsResultCount,
        onOpenSection = onOpenSection,
        onOpenEpisode = onOpenEpisode,
        modifier = modifier,
    )
}

@Composable
private fun MineEntryList(
    watchedRecords: ImmutableList<WatchedEpisodeRecord>,
    followedCount: Int,
    appliedSettings: DramaSettingsResult?,
    settingsResultCount: Int,
    onOpenSection: (MineSection) -> Unit,
    onOpenEpisode: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestWatched = watchedRecords.firstOrNull()
    LazyColumn(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { MineScreenHeader() }
        item {
            WatchHistorySummaryCard(
                latestWatched = latestWatched,
                watchedCount = watchedRecords.size,
                onContinueWatch = {
                    if (latestWatched != null) onOpenEpisode(latestWatched.index) else onOpenSection(MineSection.HISTORY)
                },
            )
        }
        item {
            MineEntryCard(
                title = "观看历史",
                subtitle =
                    if (latestWatched != null) {
                        "最近看到 第 ${latestWatched.episode.episodeNumber} 集 · 进度 ${latestWatched.progressPercent}%"
                    } else {
                        "暂无播放断点记录，去推荐或剧场看一集"
                    },
                badge = "${watchedRecords.size} 条",
                testTag = "mine_entry_history",
                onClick = { onOpenSection(MineSection.HISTORY) },
            )
        }
        item {
            MineEntryCard(
                title = "我的收藏",
                subtitle =
                    if (followedCount > 0) "已追 $followedCount 部剧 · 点击继续追更" else "暂无追剧，去推荐或剧场点追剧",
                badge = "$followedCount 部",
                testTag = "mine_entry_favorites",
                onClick = { onOpenSection(MineSection.FAVORITES) },
            )
        }
        item {
            MineEntryCard(
                title = "设置",
                subtitle =
                    if (appliedSettings != null) {
                        "已应用：${formatDramaSettingsSummary(appliedSettings)}（第 $settingsResultCount 次回传）"
                    } else {
                        "清晰度偏好与预加载策略（点击进入二级页回传验证）"
                    },
                badge = if (appliedSettings != null) "#$settingsResultCount" else "未设置",
                testTag = "mine_entry_settings",
                onClick = { onOpenSection(MineSection.SETTINGS) },
            )
        }
    }
}

@Composable
private fun MineScreenHeader() {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "我的短剧空间",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.testTag("mine_header_title"),
        )
        Text(
            text = "观看进度通过 CoreVideo 持久化同步",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * 「我的」Tab 压栈二级页面：支持观看历史续播清单、我的收藏（真实追剧单）与可回传数据的设置页。
 */
@Composable
fun MineSectionScreen(
    section: MineSection,
    onBack: () -> Unit,
    onOpenEpisode: (Int) -> Unit,
    modifier: Modifier = Modifier,
    initialSettings: DramaSettingsResult? = null,
    onConfirmSettings: (DramaSettingsResult) -> Unit = {},
    onStageSettings: (DramaSettingsResult) -> Unit = {},
    episodes: ImmutableList<DramaEpisode> = DramaSampleCatalog.defaultEpisodes,
    userStateRepository: DramaUserStateRepository = koinInject(),
) {
    var refreshTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(section) {
        refreshTick += 1
    }
    val watchedRecords = remember(episodes, refreshTick) { collectWatchedRecords(episodes) }
    val followedDramaIds by userStateRepository.followedDramaIdsFlow.collectAsStateWithLifecycle(
        initialValue = persistentSetOf(),
    )
    val followedItems =
        remember(episodes, followedDramaIds, watchedRecords) {
            buildFollowedDramaItems(episodes, followedDramaIds, watchedRecords)
        }
    val coroutineScope = rememberCoroutineScope()

    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        MineSectionTopBar(section = section, onBack = onBack)
        when (section) {
            MineSection.HISTORY -> {
                HistoryDetailContent(watchedRecords = watchedRecords, onOpenEpisode = onOpenEpisode)
            }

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

            MineSection.SETTINGS -> {
                SettingsDetailContent(
                    initialSettings = initialSettings,
                    onConfirmReturn = onConfirmSettings,
                    onStageResult = onStageSettings,
                )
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
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        TextButton(
            onClick = onBack,
            modifier = Modifier.testTag("mine_section_back"),
        ) {
            Text("← 返回")
        }
        Text(
            text = sectionTitle(section),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.testTag("mine_section_title"),
        )
        Spacer(modifier = Modifier.padding(horizontal = 24.dp))
    }
}

@Composable
private fun WatchHistorySummaryCard(
    latestWatched: WatchedEpisodeRecord?,
    watchedCount: Int,
    onContinueWatch: () -> Unit,
) {
    Card(
        shape = DramaShapes.Medium,
        border = BorderStroke(DramaStrokes.Hairline, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onContinueWatch),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "最近观看",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "已记录 $watchedCount 集",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }

            if (latestWatched != null) {
                val ep = latestWatched.episode
                Text(
                    text = "${ep.dramaTitle} · 第 ${ep.episodeNumber} 集 (${latestWatched.progressPercent}%)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                LinearProgressIndicator(
                    progress = { latestWatched.progressPercent / PROGRESS_PERCENT_DIVISOR },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "已看 ${latestWatched.positionMs / MS_PER_SECOND}s · 点击继续播放",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            } else {
                Text(
                    text = "暂无观看进度，前往推荐或剧场开始播放",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

@Composable
private fun MineEntryCard(
    title: String,
    subtitle: String,
    badge: String,
    testTag: String,
    onClick: () -> Unit,
) {
    Card(
        shape = DramaShapes.Medium,
        border = BorderStroke(DramaStrokes.Hairline, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().testTag(testTag).clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Surface(
                shape = DramaShapes.Pill,
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Text(
                    text = "$badge →",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun HistoryDetailContent(
    watchedRecords: ImmutableList<WatchedEpisodeRecord>,
    onOpenEpisode: (Int) -> Unit,
) {
    if (watchedRecords.isEmpty()) {
        PlaceholderSectionContent(
            headline = "暂无观看历史",
            description = "在推荐或剧场播放超过 1 秒或切集后，CoreVideo 会自动记录对应集数与观看进度百分比。",
        )
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(DramaSpacing.Lg),
        verticalArrangement = Arrangement.spacedBy(DramaSpacing.Md),
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(watchedRecords, key = { _, record -> record.episode.id }) { _, record ->
            Card(
                shape = DramaShapes.Medium,
                border = BorderStroke(DramaStrokes.Hairline, MaterialTheme.colorScheme.outlineVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = DramaStrokes.CardElevation),
                modifier = Modifier.fillMaxWidth().clickable { onOpenEpisode(record.index) },
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(DramaSpacing.Lg),
                    verticalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
                ) {
                    Text(
                        text = "${record.episode.dramaTitle} · ${record.episode.episodeTitle}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    val epNumber = record.episode.episodeNumber
                    val seconds = record.positionMs / MS_PER_SECOND
                    Text(
                        text = "看到第 $epNumber 集 · 进度 ${record.progressPercent}% (${seconds}s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    LinearProgressIndicator(
                        progress = { record.progressPercent / PROGRESS_PERCENT_DIVISOR },
                        modifier = Modifier.fillMaxWidth(),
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
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = headline,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun collectWatchedRecords(episodes: ImmutableList<DramaEpisode>): ImmutableList<WatchedEpisodeRecord> =
    episodes
        .mapIndexedNotNull { index, episode ->
            val posMs = CoreVideo.getProgress(episode.id).coerceAtLeast(0L)
            if (posMs > 0L) {
                WatchedEpisodeRecord(
                    index = index,
                    episode = episode,
                    positionMs = posMs,
                    progressPercent = computeWatchPercent(posMs, episode.durationMs),
                )
            } else {
                null
            }
        }.toImmutableList()

private fun sectionTitle(section: MineSection): String =
    when (section) {
        MineSection.HISTORY -> "观看历史"
        MineSection.FAVORITES -> "我的收藏"
        MineSection.SETTINGS -> "设置"
    }
