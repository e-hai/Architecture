package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import xxx.yyy.zzz.core.video.formatDramaTimestamp
import xxx.yyy.zzz.feature.drama.api.DramaEpisode
import xxx.yyy.zzz.feature.drama.api.DramaSeriesInfo
import xxx.yyy.zzz.feature.drama.api.DramaWatchHistoryRecord

/**
 * 剧集详情页顶部与续播区共用的「上次看到」进度摘要（严格同源于 `DramaUserStateRepository.watchHistoryFlow`）。
 *
 * @property episodeId 最近观看的单集 ID
 * @property episodeNumber 最近观看的集数（从 1 开始）
 * @property episodeGlobalIndex 该集在全局片单中的下标索引
 * @property positionMs 最近观看位置（毫秒）
 * @property durationMs 参考总时长（毫秒）
 * @property isCompleted 是否已完整看完该集
 * @property timeLabel 格式化时间（如 `00:05`），与历史页复用同一 [formatDramaTimestamp]
 * @property bannerText 详情页展示文本（如 `上次看到第 1 集 · 00:05`）
 */
@Immutable
internal data class DramaSeriesResumeSummary(
    val episodeId: String,
    val episodeNumber: Int,
    val episodeGlobalIndex: Int,
    val positionMs: Long,
    val durationMs: Long,
    val isCompleted: Boolean,
    val timeLabel: String,
    val bannerText: String,
)

/**
 * 剧集详情页完整不可变 UI 状态聚合模型。
 */
@Immutable
internal data class DramaSeriesDetailUiModel(
    val series: DramaSeriesInfo,
    val episodes: ImmutableList<IndexedValue<DramaEpisode>>,
    val selectionItems: ImmutableList<EpisodeSelectionItem>,
    val isFollowed: Boolean,
    val resumeSummary: DramaSeriesResumeSummary?,
    val relatedSeries: ImmutableList<DramaSeriesInfo>,
    val firstEpisodeGlobalIndex: Int,
) {
    /** 点击主 CTA「继续播放 / 从第 1 集开看」时的目标全局剧集索引。 */
    val primaryPlayEpisodeIndex: Int
        get() = resumeSummary?.episodeGlobalIndex ?: firstEpisodeGlobalIndex
}

/**
 * 从统一仓库数据构建剧集详情页（D-19）展示模型，确保已看标记、播放中标记、追剧态、
 * 上次看到时间回显与同题材推荐 100% 同源无伪造。
 */
@Suppress("LongParameterList")
internal fun buildDramaSeriesDetailUiModel(
    dramaId: String,
    episodes: ImmutableList<DramaEpisode>,
    followedDramaIds: Set<String>,
    historyRecords: List<DramaWatchHistoryRecord>,
    activeEpisodeId: String?,
    guardEnabled: Boolean = false,
): DramaSeriesDetailUiModel? {
    val series = DramaSampleCatalog.findSeriesById(dramaId = dramaId, episodes = episodes)
    val indexedDramaEpisodes =
        episodes
            .withIndex()
            .filter { (_, episode) -> episode.dramaId == dramaId }
            .toImmutableList()
    if (series == null || indexedDramaEpisodes.isEmpty()) return null

    val selectionItems =
        buildEpisodeSelectionItems(
            episodes = indexedDramaEpisodes,
            activeEpisodeId = activeEpisodeId,
            watchedEpisodeIds = buildWatchedEpisodeIdSet(historyRecords),
        )
    val visibleEpisodes = filterVisibleEpisodes(episodes = episodes, guardEnabled = guardEnabled)
    return DramaSeriesDetailUiModel(
        series = series,
        episodes = indexedDramaEpisodes,
        selectionItems = selectionItems,
        isFollowed = dramaId in followedDramaIds,
        resumeSummary =
            buildDramaResumeSummary(
                dramaId = dramaId,
                indexedDramaEpisodes = indexedDramaEpisodes,
                historyRecords = historyRecords,
            ),
        relatedSeries = DramaSampleCatalog.findRelatedSeries(dramaId = dramaId, episodes = visibleEpisodes),
        firstEpisodeGlobalIndex = indexedDramaEpisodes.first().index,
    )
}

private fun buildDramaResumeSummary(
    dramaId: String,
    indexedDramaEpisodes: List<IndexedValue<DramaEpisode>>,
    historyRecords: List<DramaWatchHistoryRecord>,
): DramaSeriesResumeSummary? {
    val episodeIdsInDrama = indexedDramaEpisodes.map { it.value.id }.toSet()
    val latestMatch =
        historyRecords
            .asSequence()
            .sortedByDescending { it.watchedAtMs }
            .distinctBy { it.episodeId }
            .filter { record -> record.dramaId == dramaId || record.episodeId in episodeIdsInDrama }
            .mapNotNull { record ->
                indexedDramaEpisodes
                    .firstOrNull { (_, episode) -> episode.id == record.episodeId }
                    ?.let { matched -> record to matched }
            }.firstOrNull()
    return latestMatch?.let { (latestRecord, matchedEpisode) ->
        val episode = matchedEpisode.value
        val timeLabel = formatDramaTimestamp(latestRecord.positionMs.coerceAtLeast(0L))
        val completed =
            isDramaWatchCompleted(
                positionMs = latestRecord.positionMs,
                durationMs = maxOf(latestRecord.durationMs, episode.durationMs),
                explicitCompleted = latestRecord.isCompleted,
            )
        val bannerText =
            if (completed) {
                "上次看到第 ${episode.episodeNumber} 集 · 看完 ($timeLabel)"
            } else {
                "上次看到第 ${episode.episodeNumber} 集 · $timeLabel"
            }
        DramaSeriesResumeSummary(
            episodeId = episode.id,
            episodeNumber = episode.episodeNumber,
            episodeGlobalIndex = matchedEpisode.index,
            positionMs = latestRecord.positionMs,
            durationMs = latestRecord.durationMs,
            isCompleted = completed,
            timeLabel = timeLabel,
            bannerText = bannerText,
        )
    }
}
