@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package xxx.yyy.zzz.feature.drama.impl

import kotlinx.collections.immutable.persistentListOf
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
import xxx.yyy.zzz.core.video.CoreVideo
import xxx.yyy.zzz.core.video.DramaFeedPlayerController
import xxx.yyy.zzz.core.video.DramaFeedPlayerHandle
import xxx.yyy.zzz.core.video.DramaFeedPlayerRegistry
import xxx.yyy.zzz.core.video.DramaPlaybackProgress
import xxx.yyy.zzz.core.video.FakeVideoDelegate
import xxx.yyy.zzz.feature.drama.api.DEFAULT_DRAMA_ID
import xxx.yyy.zzz.feature.drama.api.DramaEpisode
import xxx.yyy.zzz.feature.drama.api.SECOND_DRAMA_ID
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val FORMAT_0715_MS = 435_000L
private const val FORMAT_0715_DUR_MS = 600_000L
private const val SUPPRESS_TEST_START_MS = 1_000L
private const val SUPPRESS_AT_CLEAR_MS = 2_000L
private const val SUPPRESS_WITHIN_5S_MS = 7_000L
private const val SUPPRESS_BOUNDARY_MS = 31_999L
private const val SUPPRESS_EXPIRED_MS = 32_000L
private const val POSITION_4500_MS = 4_500L
private const val POSITION_6200_MS = 6_200L
private const val POSITION_8000_MS = 8_000L
private const val DURATION_10S_MS = 10_000L

private class NoOpFeedController : DramaFeedPlayerController {
    override fun play() = Unit

    override fun pause() = Unit

    override fun seekTo(positionMs: Long) = Unit

    override fun setPlaybackSpeed(factor: Float) = Unit

    override fun preloadNext(
        nextUrl: String?,
        prevUrl: String?,
    ) = Unit
}

/**
 * D-08 观看历史单元测试：
 * 覆盖两部剧倒序排列、同集去重、3 秒阈值、`看到 07:15`/`看完` 格式化、单条删除/清空后 30 秒防写回、
 * 宿主暂停挂点写入，以及「追剧与历史同一集进度/文案完全一致」的同源性断言。
 */
class DramaWatchHistoryTest {
    private val fakeVideo = FakeVideoDelegate()

    @BeforeTest
    fun setUp() {
        CoreVideo.install(fakeVideo)
    }

    @AfterTest
    fun tearDown() {
        CoreVideo.install(fakeVideo)
    }

    @Test
    fun testWatchHistoryOrderingDeduplicationAndFormatting() =
        runTest {
            val storage = FakeKeyValueStorage()
            var fakeNowMs = SUPPRESS_TEST_START_MS
            val repo =
                DramaUserStateRepository(
                    keyValueStorage = storage,
                    nowMsProvider = { fakeNowMs },
                )

            // 不足 3 秒不产生历史条目
            assertFalse(
                repo.recordWatchHistory(
                    episodeId = "drama_ep_01",
                    dramaId = DEFAULT_DRAMA_ID,
                    positionMs = MIN_VALID_BREAKPOINT_MS,
                    durationMs = DURATION_10S_MS,
                ),
            )
            assertTrue(repo.watchHistoryFlow.first().isEmpty())

            // 先看第一部剧 EP1，再看第二部剧 EP1 -> 后看的在上面
            fakeNowMs = 5_000L
            assertTrue(
                repo.recordWatchHistory(
                    episodeId = "drama_ep_01",
                    dramaId = DEFAULT_DRAMA_ID,
                    positionMs = POSITION_4500_MS,
                    durationMs = DURATION_10S_MS,
                ),
            )
            fakeNowMs = 9_000L
            assertTrue(
                repo.recordWatchHistory(
                    episodeId = "drama_ep_04",
                    dramaId = SECOND_DRAMA_ID,
                    positionMs = POSITION_6200_MS,
                    durationMs = DURATION_10S_MS,
                ),
            )

            val listAfterTwo = repo.watchHistoryFlow.first()
            assertEquals(2, listAfterTwo.size)
            assertEquals("drama_ep_04", listAfterTwo[0].episodeId)
            assertEquals("drama_ep_01", listAfterTwo[1].episodeId)

            // 同一集重复观看：只保留最新一条并提升到最前，且看完显示 "看完"
            fakeNowMs = 15_000L
            assertTrue(
                repo.recordWatchHistory(
                    episodeId = "drama_ep_01",
                    dramaId = DEFAULT_DRAMA_ID,
                    positionMs = DURATION_10S_MS,
                    durationMs = DURATION_10S_MS,
                    isCompleted = true,
                ),
            )
            val deduplicated = repo.watchHistoryFlow.first()
            assertEquals(2, deduplicated.size)
            assertEquals("drama_ep_01", deduplicated[0].episodeId)
            assertEquals("看完", formatDramaWatchProgressLabel(deduplicated[0]))
            assertEquals("看到 00:06", formatDramaWatchProgressLabel(deduplicated[1]))
        }

    @Test
    fun testWatchHistoryTimestamp0715Formatting() {
        assertEquals(
            "看到 07:15",
            formatDramaWatchProgressLabel(
                positionMs = FORMAT_0715_MS,
                durationMs = FORMAT_0715_DUR_MS,
                isCompleted = false,
            ),
        )
    }

    @Test
    fun testSingleDeleteClearAllAnd30sSuppressionPreventsRevival() =
        runTest {
            val dispatcher = UnconfinedTestDispatcher(testScheduler)
            Dispatchers.setMain(dispatcher)
            val vmJob = SupervisorJob()
            val vmScope = CoroutineScope(vmJob + dispatcher)
            val clearedIds = mutableListOf<String>()
            var fakeNowMs = SUPPRESS_TEST_START_MS
            try {
                val storage = FakeKeyValueStorage()
                val repo = DramaUserStateRepository(storage, { fakeNowMs }, onClearVideoProgress = { clearedIds += it })
                val viewModel =
                    DramaFeedViewModel(
                        episodes = DramaSampleCatalog.defaultEpisodes,
                        keyValueStorage = storage,
                        storageScope = vmScope,
                        userStateRepository = repo,
                    )
                val handle = DramaFeedPlayerHandle("history_test_handle")
                DramaFeedPlayerRegistry.attachController("history_test_handle", NoOpFeedController())
                // 播放期间进度回调（tick）不能写观看历史
                viewModel.onProgressUpdate(
                    "drama_ep_01",
                    DramaPlaybackProgress(positionMs = POSITION_4500_MS, durationMs = DURATION_10S_MS, isPlaying = true),
                )
                assertTrue(repo.watchHistoryFlow.first().isEmpty())
                // 宿主暂停节点触发写入历史
                viewModel.onHostPaused(handle)
                runCurrent()
                assertEquals(listOf("drama_ep_01"), repo.watchHistoryFlow.first().map { it.episodeId })
                // 清空全部历史后，30 秒内播放页仍在播并触发宿主暂停也不会立刻写回
                fakeNowMs = SUPPRESS_AT_CLEAR_MS
                repo.clearWatchHistory()
                assertTrue(repo.watchHistoryFlow.first().isEmpty())
                assertTrue("drama_ep_01" in clearedIds)
                fakeNowMs = SUPPRESS_WITHIN_5S_MS
                viewModel.onProgressUpdate(
                    "drama_ep_01",
                    DramaPlaybackProgress(positionMs = POSITION_8000_MS, durationMs = DURATION_10S_MS, isPlaying = true),
                )
                viewModel.onHostPaused(handle)
                runCurrent()
                assertTrue(repo.watchHistoryFlow.first().isEmpty())
                fakeNowMs = SUPPRESS_BOUNDARY_MS
                viewModel.onHostPaused(handle)
                runCurrent()
                assertTrue(repo.watchHistoryFlow.first().isEmpty())
                // 超过 30 秒冷却窗后，再次宿主暂停可正常恢复记录
                fakeNowMs = SUPPRESS_EXPIRED_MS
                viewModel.onHostPaused(handle)
                runCurrent()
                assertEquals(listOf("drama_ep_01"), repo.watchHistoryFlow.first().map { it.episodeId })
                repo.removeWatchHistory("drama_ep_01")
                assertTrue(repo.watchHistoryFlow.first().isEmpty())
                DramaFeedPlayerRegistry.detachController("history_test_handle")
            } finally {
                vmJob.cancel()
                Dispatchers.resetMain()
            }
        }

    @Test
    fun testSameEpisodePositionAndLabelMatchBetweenFavoritesAndHistory() =
        runTest {
            val storage = FakeKeyValueStorage()
            var fakeNowMs = SUPPRESS_TEST_START_MS
            val repo = DramaUserStateRepository(keyValueStorage = storage, nowMsProvider = { fakeNowMs })
            val episodes: kotlinx.collections.immutable.ImmutableList<DramaEpisode> = DramaSampleCatalog.defaultEpisodes
            val targetEpisode = episodes.first { it.id == "drama_ep_02" }

            repo.toggleFollowDrama(targetEpisode.dramaId)
            fakeNowMs = 5_000L
            assertTrue(
                repo.recordWatchHistory(
                    episodeId = targetEpisode.id,
                    dramaId = targetEpisode.dramaId,
                    positionMs = POSITION_6200_MS,
                    durationMs = targetEpisode.durationMs,
                ),
            )

            val historySnapshot = repo.watchHistoryFlow.first()
            val followedSnapshot = repo.followedDramaIdsFlow.first()
            val historyItems = buildWatchHistoryDisplayItems(episodes, historySnapshot)
            val favoriteItems = buildFollowedDramaItems(episodes, followedSnapshot, historySnapshot)

            val historyRow = historyItems.first { it.episode.id == targetEpisode.id }
            val favoriteRow = favoriteItems.first { it.dramaId == targetEpisode.dramaId }

            assertEquals(targetEpisode.id, favoriteRow.latestWatchedEpisodeId)
            assertEquals(historyRow.record.positionMs, favoriteRow.latestPositionMs)
            assertEquals(historyRow.progressLabel, favoriteRow.latestProgressLabel)
            assertEquals("看到 00:06", favoriteRow.latestProgressLabel)
        }

    @Test
    fun testHostPausedAfterViewModelScopeCancelledStillRecordsHistory() =
        runTest {
            val dispatcher = UnconfinedTestDispatcher(testScheduler)
            Dispatchers.setMain(dispatcher)
            val vmJob = SupervisorJob()
            val vmScope = CoroutineScope(vmJob + dispatcher)
            val durableJob = SupervisorJob()
            val durableScope = CoroutineScope(durableJob + dispatcher)
            try {
                val storage = FakeKeyValueStorage()
                val repo = DramaUserStateRepository(storage, durableWriteScope = durableScope)
                val viewModel = DramaFeedViewModel(keyValueStorage = storage, storageScope = vmScope, userStateRepository = repo)
                val handle = DramaFeedPlayerHandle("cancelled_vm_handle")
                DramaFeedPlayerRegistry.attachController("cancelled_vm_handle", NoOpFeedController())
                viewModel.onProgressUpdate(
                    "drama_ep_01",
                    DramaPlaybackProgress(positionMs = POSITION_6200_MS, durationMs = DURATION_10S_MS, isPlaying = true),
                )
                // 模拟二级详情页退栈：ViewModelScope 先被取消，随后 onDispose 触发 onHostPaused
                vmJob.cancel()
                viewModel.onHostPaused(handle)
                runCurrent()
                assertEquals(listOf("drama_ep_01"), repo.watchHistoryFlow.first().map { it.episodeId })
                DramaFeedPlayerRegistry.detachController("cancelled_vm_handle")
            } finally {
                vmJob.cancel()
                durableJob.cancel()
                Dispatchers.resetMain()
            }
        }
}
