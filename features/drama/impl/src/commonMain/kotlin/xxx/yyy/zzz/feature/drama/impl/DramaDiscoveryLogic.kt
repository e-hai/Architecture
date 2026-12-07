package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import xxx.yyy.zzz.feature.drama.api.DramaEpisode
import xxx.yyy.zzz.feature.drama.api.DramaSeriesInfo
import kotlin.math.abs

internal const val ALL_GENRE_LABEL: String = "全部"
private const val PERMILLE_MULTIPLIER = 1000L
private const val TENTH_DIVISOR = 10L
private const val THOUSAND_THRESHOLD = 1000L
private const val HUNDRED_DIVISOR = 100L
private const val ONGOING_PRIORITY_WEIGHT = 10_000L

/**
 * 剧场页题材筛选后的计数快照，确保页眉「共 N 部短剧 · M 集」与实际展示网格严格一致。
 */
@Immutable
internal data class DramaGenreCountSummary(
    val genre: String,
    val dramaCount: Int,
    val episodeCount: Int,
)

/**
 * 仅从当前本地片单覆盖到的剧目元信息按目录出现顺序提取真实存在的所有题材标签（不编造空题材）。
 */
internal fun extractAvailableGenres(episodes: ImmutableList<DramaEpisode>): ImmutableList<String> {
    val genres = linkedSetOf<String>()
    episodes
        .asSequence()
        .map { it.dramaId }
        .distinct()
        .forEach { dramaId ->
            DramaSampleCatalog
                .findSeriesById(dramaId = dramaId, episodes = episodes)
                ?.genres
                ?.forEach { genre ->
                    if (genre.isNotBlank()) {
                        genres.add(genre)
                    }
                }
        }
    return genres.toImmutableList()
}

/**
 * 按单一题材筛选本地剧集列表；`null` 或 [ALL_GENRE_LABEL] 返回全部剧集。
 */
internal fun filterEpisodesByGenre(
    episodes: ImmutableList<DramaEpisode>,
    selectedGenre: String?,
): ImmutableList<DramaEpisode> {
    if (selectedGenre.isNullOrBlank() || selectedGenre == ALL_GENRE_LABEL) return episodes
    val matchingDramaIds =
        episodes
            .asSequence()
            .map { it.dramaId }
            .distinct()
            .filter { dramaId ->
                val genres = DramaSampleCatalog.findSeriesById(dramaId = dramaId, episodes = episodes)?.genres.orEmpty()
                selectedGenre in genres
            }.toSet()
    return episodes.filter { it.dramaId in matchingDramaIds }.toImmutableList()
}

/**
 * 剧场页按短剧分组的数据结构，索引保留原全局片单位置以确保跳转播放定位准确。
 */
@Immutable
internal data class TheaterDramaGroup(
    val dramaId: String,
    val dramaTitle: String,
    val episodes: ImmutableList<IndexedValue<DramaEpisode>>,
)

/**
 * 基于过滤后的片单构建剧场分组，同时把全局集数索引映射回每集。
 */
internal fun buildTheaterDramaGroups(
    allEpisodes: ImmutableList<DramaEpisode>,
    filteredEpisodes: ImmutableList<DramaEpisode>,
): ImmutableList<TheaterDramaGroup> {
    val globalIndexById = allEpisodes.withIndex().associate { (index, ep) -> ep.id to index }
    return filteredEpisodes
        .groupBy { it.dramaId }
        .entries
        .map { (dramaId, list) ->
            TheaterDramaGroup(
                dramaId = dramaId,
                dramaTitle = list.first().dramaTitle,
                episodes =
                    list
                        .map { episode -> IndexedValue(index = globalIndexById[episode.id] ?: 0, value = episode) }
                        .toImmutableList(),
            )
        }.toImmutableList()
}

/**
 * 计算指定题材筛选条件下的真实部数与集数统计。
 */
internal fun computeGenreCountSummary(
    episodes: ImmutableList<DramaEpisode>,
    selectedGenre: String?,
): DramaGenreCountSummary {
    val filtered = filterEpisodesByGenre(episodes = episodes, selectedGenre = selectedGenre)
    return DramaGenreCountSummary(
        genre = selectedGenre?.takeIf { it.isNotBlank() } ?: ALL_GENRE_LABEL,
        dramaCount = filtered.map { it.dramaId }.distinct().size,
        episodeCount = filtered.size,
    )
}

/**
 * 独立搜索页单条结果模型（100% 源自本地目录真实剧目，不伪造服务端热搜或历史）。
 */
@Immutable
internal data class DramaSearchResultItem(
    val series: DramaSeriesInfo,
    val matchedReason: String,
)

/**
 * 按剧名或题材关键词实时检索本地目录，返回匹配的剧集卡片条目（空关键词返回完整目录以便浏览）。
 */
internal fun searchLocalCatalogSeries(
    query: String,
    episodes: ImmutableList<DramaEpisode> = DramaSampleCatalog.defaultEpisodes,
): ImmutableList<DramaSearchResultItem> {
    val normalizedQuery = query.trim().lowercase()
    val seriesList =
        episodes
            .asSequence()
            .map { it.dramaId }
            .distinct()
            .mapNotNull { dramaId -> DramaSampleCatalog.findSeriesById(dramaId = dramaId, episodes = episodes) }
            .toList()
    if (normalizedQuery.isEmpty()) {
        return seriesList.map { DramaSearchResultItem(series = it, matchedReason = "全部目录") }.toImmutableList()
    }
    return seriesList
        .mapNotNull { series ->
            val titleMatched = series.dramaTitle.lowercase().contains(normalizedQuery)
            val genreMatched = series.genres.any { genre -> genre.lowercase().contains(normalizedQuery) }
            when {
                titleMatched -> DramaSearchResultItem(series = series, matchedReason = "剧名匹配")
                genreMatched -> DramaSearchResultItem(series = series, matchedReason = "题材匹配")
                else -> null
            }
        }.toImmutableList()
}

/**
 * 榜单类型（均基于本地目录可解释字段实时计算排序，禁止随机与硬编码）。
 */
internal enum class DramaChartType(
    val tabTitle: String,
    val ruleDescription: String,
) {
    HOT("热播榜", "按全剧各集累计点赞总数（likeCount 之和）降序"),
    RISING("飙升榜", "按最新集较首集点赞增幅（(末集-首集)/首集）降序"),
    NEW_RELEASE("新剧榜", "连载中新剧优先，同状态按目录收录序倒序"),
}

/**
 * 榜单条目展示模型。
 */
@Immutable
internal data class DramaChartEntry(
    val rank: Int,
    val series: DramaSeriesInfo,
    val metricLabel: String,
    val metricRawValue: Long,
)

/**
 * 严格基于当前本地目录剧集指标与元信息计算三榜排名，确保每名都有明确可验证字段依据。
 */
internal fun buildDramaChartEntries(
    chartType: DramaChartType,
    episodes: ImmutableList<DramaEpisode> = DramaSampleCatalog.defaultEpisodes,
): ImmutableList<DramaChartEntry> {
    val grouped = episodes.groupBy { it.dramaId }
    val candidates =
        grouped.entries.mapIndexedNotNull { catalogIndex, (dramaId, dramaEpisodes) ->
            val series = DramaSampleCatalog.findSeriesById(dramaId = dramaId, episodes = episodes) ?: return@mapIndexedNotNull null
            computeChartCandidate(
                chartType = chartType,
                catalogOrder = catalogIndex + 1,
                series = series,
                dramaEpisodes = dramaEpisodes,
            )
        }
    return candidates
        .sortedByDescending { it.second }
        .mapIndexed { idx, (pair, rawScore) ->
            DramaChartEntry(
                rank = idx + 1,
                series = pair.first,
                metricLabel = pair.second,
                metricRawValue = rawScore,
            )
        }.toImmutableList()
}

private fun computeChartCandidate(
    chartType: DramaChartType,
    catalogOrder: Int,
    series: DramaSeriesInfo,
    dramaEpisodes: List<DramaEpisode>,
): Pair<Pair<DramaSeriesInfo, String>, Long> =
    when (chartType) {
        DramaChartType.HOT -> {
            val totalLikes = dramaEpisodes.sumOf { it.metrics.likeCount.toLong() }
            (series to "累计 ${formatCompactCount(totalLikes)} 赞 ($totalLikes)") to totalLikes
        }

        DramaChartType.RISING -> {
            val firstLikes =
                dramaEpisodes
                    .first()
                    .metrics.likeCount
                    .toLong()
                    .coerceAtLeast(1L)
            val lastLikes =
                dramaEpisodes
                    .last()
                    .metrics.likeCount
                    .toLong()
            val growthPermille = ((lastLikes - firstLikes) * PERMILLE_MULTIPLIER) / firstLikes
            val whole = growthPermille / TENTH_DIVISOR
            val tenth = abs(growthPermille % TENTH_DIVISOR)
            val sign = if (growthPermille >= 0L) "+" else ""
            (series to "集均涨粉 $sign$whole.$tenth% ($firstLikes→$lastLikes)") to growthPermille
        }

        DramaChartType.NEW_RELEASE -> {
            val score = (if (!series.isCompleted) ONGOING_PRIORITY_WEIGHT else 0L) + catalogOrder.toLong()
            val stateLabel = if (!series.isCompleted) "连载中" else "已完结"
            (series to "$stateLabel · 目录收录 #$catalogOrder") to score
        }
    }

private fun formatCompactCount(count: Long): String =
    if (count >= THOUSAND_THRESHOLD) {
        val whole = count / THOUSAND_THRESHOLD
        val decimal = (count % THOUSAND_THRESHOLD) / HUNDRED_DIVISOR
        if (decimal % TENTH_DIVISOR == 0L) "${whole}k" else "$whole.${decimal}k"
    } else {
        count.toString()
    }
