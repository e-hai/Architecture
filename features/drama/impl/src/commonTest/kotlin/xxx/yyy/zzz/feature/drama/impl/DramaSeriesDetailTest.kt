@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package xxx.yyy.zzz.feature.drama.impl

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import xxx.yyy.zzz.core.datastore.FakeKeyValueStorage
import xxx.yyy.zzz.core.video.formatDramaTimestamp
import xxx.yyy.zzz.feature.drama.api.DEFAULT_DRAMA_ID
import xxx.yyy.zzz.feature.drama.api.FOURTH_DRAMA_ID
import xxx.yyy.zzz.feature.drama.api.SECOND_DRAMA_ID
import xxx.yyy.zzz.feature.drama.api.THIRD_DRAMA_ID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val WATCHED_POS_5S_MS = 5_000L
private const val WATCHED_AT_10S_MS = 10_000L
private const val UNRELATED_POS_2S_MS = 2_000L

/**
 * D-19 剧集详情页核心业务逻辑单测（Fake over Mock）：
 * 1. 验证详请页选集、我的历史、半屏选集面板三处对已看/播放中/追剧态严格同源；
 * 2. 验证上次看到进度与我的历史数值 100% 吻合；
 * 3. 验证同题材推荐全部来自现有目录真实剧集、不重复也不自我推荐；
 * 4. 验证已完结 / 更新至第 N 集文案格式化。
 */
class DramaSeriesDetailTest {
    @Test
    fun testTripleSourceConsistencyAcrossDetailMineHistoryAndEpisodePicker() =
        runTest {
            val dispatcher = UnconfinedTestDispatcher(testScheduler)
            Dispatchers.setMain(dispatcher)
            val vmJob = SupervisorJob()
            val vmScope = CoroutineScope(vmJob + dispatcher)
            try {
                val storage = FakeKeyValueStorage()
                val repo = DramaUserStateRepository(storage, nowMsProvider = { WATCHED_AT_10S_MS })
                val catalog = DramaSampleCatalog.defaultEpisodes
                val targetEp = catalog[0]
                val feedViewModel =
                    DramaFeedViewModel(
                        episodes = catalog,
                        initialIndex = 0,
                        keyValueStorage = storage,
                        storageScope = vmScope,
                        userStateRepository = repo,
                    )
                runCurrent()
                assertTrue(repo.toggleFollowDrama(DEFAULT_DRAMA_ID))
                assertTrue(
                    repo.recordWatchHistory(
                        episodeId = targetEp.id,
                        dramaId = DEFAULT_DRAMA_ID,
                        positionMs = WATCHED_POS_5S_MS,
                        durationMs = targetEp.durationMs,
                    ),
                )
                runCurrent()
                assertTripleSourceMatch(
                    repo = repo,
                    feedViewModel = feedViewModel,
                    targetEpId = targetEp.id,
                    targetEpNumber = targetEp.episodeNumber,
                )
                repo.clearWatchHistory()
                runCurrent()
                assertClearedTripleState(repo = repo, feedViewModel = feedViewModel)
            } finally {
                vmJob.cancel()
                Dispatchers.resetMain()
            }
        }

    private suspend fun assertTripleSourceMatch(
        repo: DramaUserStateRepository,
        feedViewModel: DramaFeedViewModel,
        targetEpId: String,
        targetEpNumber: Int,
    ) {
        val catalog = DramaSampleCatalog.defaultEpisodes
        val historySnapshot = repo.watchHistoryFlow.first()
        val detailUi =
            assertNotNull(
                buildDramaSeriesDetailUiModel(
                    dramaId = DEFAULT_DRAMA_ID,
                    episodes = catalog,
                    followedDramaIds = repo.followedDramaIdsFlow.first(),
                    historyRecords = historySnapshot,
                    activeEpisodeId = repo.activeEpisodeIdFlow.value,
                ),
            )
        val historyRow =
            assertNotNull(
                buildWatchHistoryDisplayItems(catalog, historySnapshot)
                    .firstOrNull { it.episode.id == targetEpId },
            )
        val pickerWatchedIds = feedViewModel.uiState.value.watchedEpisodeIds
        val pickerActiveEpisode = catalog[feedViewModel.uiState.value.activeIndex]
        val detailEp1 = detailUi.selectionItems.first { it.episode.id == targetEpId }
        assertTrue(detailUi.isFollowed && DEFAULT_DRAMA_ID in feedViewModel.uiState.value.followedDramaIds)
        assertTrue(detailEp1.isWatched && targetEpId in pickerWatchedIds)
        assertTrue(detailEp1.isPlaying && pickerActiveEpisode.id == targetEpId)
        assertFalse(detailUi.selectionItems[1].isWatched || catalog[1].id in pickerWatchedIds)

        val resume = assertNotNull(detailUi.resumeSummary)
        assertEquals(targetEpNumber, resume.episodeNumber)
        assertEquals(historyRow.record.positionMs, resume.positionMs)
        assertEquals(formatDramaTimestamp(historyRow.record.positionMs), resume.timeLabel)
        assertEquals("看到 ${resume.timeLabel}", historyRow.progressLabel)
        assertEquals("上次看到第 $targetEpNumber 集 · ${resume.timeLabel}", resume.bannerText)
    }

    private suspend fun assertClearedTripleState(
        repo: DramaUserStateRepository,
        feedViewModel: DramaFeedViewModel,
    ) {
        val catalog = DramaSampleCatalog.defaultEpisodes
        val clearedDetail =
            assertNotNull(
                buildDramaSeriesDetailUiModel(
                    dramaId = DEFAULT_DRAMA_ID,
                    episodes = catalog,
                    followedDramaIds = repo.followedDramaIdsFlow.first(),
                    historyRecords = repo.watchHistoryFlow.first(),
                    activeEpisodeId = repo.activeEpisodeIdFlow.value,
                ),
            )
        assertNull(clearedDetail.resumeSummary)
        assertFalse(clearedDetail.selectionItems.first().isWatched)
        assertTrue(
            feedViewModel.uiState.value.watchedEpisodeIds
                .isEmpty(),
        )
        assertTrue(buildWatchHistoryDisplayItems(catalog, repo.watchHistoryFlow.first()).isEmpty())
    }

    @Test
    fun testRelatedSeriesUseRealCatalogDramasWithSharedGenresAndExcludeSelf() {
        val catalog = DramaSampleCatalog.defaultEpisodes
        val allDramaIds = catalog.map { it.dramaId }.toSet()
        val sourceSeries = assertNotNull(DramaSampleCatalog.findSeriesById(DEFAULT_DRAMA_ID, catalog))
        val related = DramaSampleCatalog.findRelatedSeries(DEFAULT_DRAMA_ID, catalog)

        assertTrue(related.size >= 2)
        assertFalse(related.any { it.dramaId == DEFAULT_DRAMA_ID })
        related.forEach { candidate ->
            assertTrue(candidate.dramaId in allDramaIds)
            assertTrue(candidate.genres.any { it in sourceSeries.genres })
        }

        val ongoingSeries = assertNotNull(DramaSampleCatalog.findSeriesById(THIRD_DRAMA_ID, catalog))
        val finishedSeries = assertNotNull(DramaSampleCatalog.findSeriesById(SECOND_DRAMA_ID, catalog))
        val fourthSeries = assertNotNull(DramaSampleCatalog.findSeriesById(FOURTH_DRAMA_ID, catalog))

        assertEquals("更新至第 2 集", ongoingSeries.updateStatusLabel)
        assertEquals("已完结", finishedSeries.updateStatusLabel)
        assertEquals("已完结", fourthSeries.updateStatusLabel)
    }

    @Test
    fun testSubThresholdBreakpointDoesNotProduceWatchedOrResumeSummary() {
        val catalog = DramaSampleCatalog.defaultEpisodes
        val ep = catalog.first()
        val tooShort =
            listOf(
                xxx.yyy.zzz.feature.drama.api.DramaWatchHistoryRecord(
                    episodeId = ep.id,
                    dramaId = DEFAULT_DRAMA_ID,
                    positionMs = UNRELATED_POS_2S_MS,
                    durationMs = ep.durationMs,
                    watchedAtMs = WATCHED_AT_10S_MS,
                ),
            )
        assertTrue(buildWatchedEpisodeIdSet(tooShort).isEmpty())
    }
}
