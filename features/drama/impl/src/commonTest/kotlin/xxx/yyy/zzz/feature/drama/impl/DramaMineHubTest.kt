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
import xxx.yyy.zzz.core.video.CoreVideo
import xxx.yyy.zzz.core.video.DefaultVideoDelegate
import xxx.yyy.zzz.core.video.FakeVideoDelegate
import xxx.yyy.zzz.feature.drama.api.DEFAULT_DRAMA_ID
import xxx.yyy.zzz.feature.drama.api.SECOND_DRAMA_ID
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val SETTINGS_SPEED_150 = 1.5f
private const val SMALL_CACHE_BYTES = 512L
private const val KB_CACHE_BYTES = 2048L
private const val MB_CACHE_BYTES = 1_572_864L
private const val SAMPLE_POS_MS = 5_000L
private const val SAMPLE_DUR_MS = 60_000L
private const val WATCHED_AT_MS = 10_000L

class DramaMineHubTest {
    private lateinit var fakeVideoDelegate: FakeVideoDelegate

    @BeforeTest
    fun setUp() {
        fakeVideoDelegate = FakeVideoDelegate()
        CoreVideo.install(fakeVideoDelegate)
    }

    @AfterTest
    fun tearDown() {
        CoreVideo.install(DefaultVideoDelegate)
    }

    @Test
    fun testSettingsAutoPlayAndSpeedShareWithFeedViewModel() =
        runTest {
            val dispatcher = UnconfinedTestDispatcher(testScheduler)
            Dispatchers.setMain(dispatcher)
            val vmJob = SupervisorJob()
            val vmScope = CoroutineScope(vmJob + dispatcher)
            try {
                val storage = FakeKeyValueStorage()
                val repo = DramaUserStateRepository(storage)
                val viewModel =
                    DramaFeedViewModel(
                        episodes = DramaSampleCatalog.defaultEpisodes,
                        keyValueStorage = storage,
                        storageScope = vmScope,
                        userStateRepository = repo,
                    )
                runCurrent()
                assertTrue(viewModel.uiState.value.autoPlayNext)
                assertEquals(DEFAULT_PLAYBACK_SPEED, viewModel.uiState.value.playbackSpeed)

                repo.setAutoPlayNext(false)
                repo.setPlaybackSpeed(SETTINGS_SPEED_150)
                runCurrent()

                assertFalse(viewModel.uiState.value.autoPlayNext)
                assertEquals(SETTINGS_SPEED_150, viewModel.uiState.value.playbackSpeed)
            } finally {
                vmJob.cancel()
                Dispatchers.resetMain()
            }
        }

    @Test
    fun testClearCacheAndSummaryReflectFakeVideoDelegate() {
        val episodes = DramaSampleCatalog.defaultEpisodes
        val ep0 = episodes[0]
        val ep1 = episodes[1]
        fakeVideoDelegate.cachedBytesMap[ep0.videoUrl] = KB_CACHE_BYTES
        fakeVideoDelegate.cachedBytesMap[ep1.videoUrl] = MB_CACHE_BYTES

        val populated = computeDramaCacheSummary(episodes)
        assertEquals(2, populated.cachedEpisodeCount)
        assertEquals(KB_CACHE_BYTES + MB_CACHE_BYTES, populated.cachedBytes)
        assertEquals("512 B", formatDramaCacheSize(SMALL_CACHE_BYTES))
        assertEquals("2.0 KB", formatDramaCacheSize(KB_CACHE_BYTES))
        assertEquals("1.5 MB", formatDramaCacheSize(MB_CACHE_BYTES))

        CoreVideo.clearCache()
        assertTrue(fakeVideoDelegate.clearCacheCalled)
        val afterClear = computeDramaCacheSummary(episodes)
        assertEquals(0, afterClear.cachedEpisodeCount)
        assertEquals(0L, afterClear.cachedBytes)
    }

    @Test
    fun testMineEmptyVsPopulatedBadgeCountsMatchRepository() =
        runTest {
            val catalog = DramaSampleCatalog.defaultEpisodes
            val storage = FakeKeyValueStorage()
            val repo = DramaUserStateRepository(storage, nowMsProvider = { WATCHED_AT_MS })

            assertEquals(0, countFollowedDramas(catalog, repo.followedDramaIdsFlow.first()))
            assertEquals(0, buildWatchHistoryDisplayItems(catalog, repo.watchHistoryFlow.first()).size)

            repo.toggleFollowDrama(DEFAULT_DRAMA_ID)
            repo.recordWatchHistory(
                episodeId = catalog.first().id,
                dramaId = DEFAULT_DRAMA_ID,
                positionMs = SAMPLE_POS_MS,
                durationMs = SAMPLE_DUR_MS,
            )
            val secondDramaEp = catalog.first { it.dramaId == SECOND_DRAMA_ID }
            repo.recordWatchHistory(
                episodeId = secondDramaEp.id,
                dramaId = SECOND_DRAMA_ID,
                positionMs = SAMPLE_POS_MS,
                durationMs = SAMPLE_DUR_MS,
            )

            assertEquals(1, countFollowedDramas(catalog, repo.followedDramaIdsFlow.first()))
            assertEquals(2, buildWatchHistoryDisplayItems(catalog, repo.watchHistoryFlow.first()).size)
        }
}
