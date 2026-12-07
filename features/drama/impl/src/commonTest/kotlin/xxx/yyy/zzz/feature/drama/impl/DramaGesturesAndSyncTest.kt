@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package xxx.yyy.zzz.feature.drama.impl

import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import xxx.yyy.zzz.core.datastore.FakeKeyValueStorage
import xxx.yyy.zzz.core.video.CoreVideo
import xxx.yyy.zzz.core.video.DefaultVideoDelegate
import xxx.yyy.zzz.core.video.DramaFeedPlayerController
import xxx.yyy.zzz.core.video.DramaFeedPlayerHandle
import xxx.yyy.zzz.core.video.DramaFeedPlayerRegistry
import xxx.yyy.zzz.core.video.FakeVideoDelegate
import xxx.yyy.zzz.feature.drama.api.DramaEpisode
import xxx.yyy.zzz.feature.drama.api.DramaMetrics
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private class SyncTestFeedController : DramaFeedPlayerController {
    val speedChanges = mutableListOf<Float>()

    override fun play() = Unit

    override fun pause() = Unit

    override fun seekTo(positionMs: Long) = Unit

    override fun setPlaybackSpeed(factor: Float) {
        speedChanges.add(factor)
    }

    override fun preloadNext(
        nextUrl: String?,
        prevUrl: String?,
    ) = Unit
}

/**
 * 验证跨页面状态同步、双击幂等点赞与长按 2.0x 临时倍速行为。
 */
class DramaGesturesAndSyncTest {
    private val fakeVideo = FakeVideoDelegate()
    private val sampleEpisodes =
        persistentListOf(
            DramaEpisode(
                id = "ep_1",
                dramaTitle = "测试短剧",
                episodeNumber = 1,
                totalEpisodes = 2,
                episodeTitle = "第一集",
                synopsis = "简介一",
                videoUrl = "https://example.com/1.mp4",
                metrics = DramaMetrics(likeCount = 10, commentCount = 2, shareCount = 1),
            ),
            DramaEpisode(
                id = "ep_2",
                dramaTitle = "测试短剧",
                episodeNumber = 2,
                totalEpisodes = 2,
                episodeTitle = "第二集",
                synopsis = "简介二",
                videoUrl = "https://example.com/2.mp4",
                metrics = DramaMetrics(likeCount = 20, commentCount = 3, shareCount = 2),
            ),
        )

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        DramaFeedPlayerRegistry.clearForTesting()
        CoreVideo.install(fakeVideo)
    }

    @AfterTest
    fun tearDown() {
        DramaFeedPlayerRegistry.clearForTesting()
        CoreVideo.install(DefaultVideoDelegate)
        Dispatchers.resetMain()
    }

    @Test
    fun testCrossViewModelReactiveSyncForFollowLikeSpeedAndAutoPlay() =
        runTest {
            val storage = FakeKeyValueStorage()
            val sharedRepository = DramaUserStateRepository(keyValueStorage = storage)
            val feedVm =
                DramaFeedViewModel(
                    episodes = sampleEpisodes,
                    initialIndex = 0,
                    keyValueStorage = storage,
                    storageScope = backgroundScope,
                    userStateRepository = sharedRepository,
                )
            val detailVm =
                DramaFeedViewModel(
                    episodes = sampleEpisodes,
                    initialIndex = 1,
                    keyValueStorage = storage,
                    storageScope = backgroundScope,
                    userStateRepository = sharedRepository,
                )
            runCurrent()

            val detailHandle = DramaFeedPlayerHandle("detail_1_ep_2")
            detailVm.onToggleFollowDrama(sampleEpisodes.first().dramaId)
            detailVm.onToggleLike("ep_2")
            detailVm.onSelectPlaybackSpeed(1.5f, detailHandle)
            detailVm.onToggleAutoPlayNext()
            runCurrent()

            assertTrue(sampleEpisodes.first().dramaId in feedVm.uiState.value.followedDramaIds)
            assertTrue("ep_2" in feedVm.uiState.value.likedIds)
            assertEquals(1.5f, feedVm.uiState.value.playbackSpeed)
            assertFalse(feedVm.uiState.value.autoPlayNext)

            feedVm.onToggleFollowDrama(sampleEpisodes.first().dramaId)
            feedVm.onSelectPlaybackSpeed(1.0f, DramaFeedPlayerHandle("feed_ep_1"))
            runCurrent()

            assertFalse(sampleEpisodes.first().dramaId in detailVm.uiState.value.followedDramaIds)
            assertEquals(1.0f, detailVm.uiState.value.playbackSpeed)
        }

    @Test
    fun testDoubleTapLikeIsIdempotentPersistsAndKeepsControlsVisibility() =
        runTest {
            val storage = FakeKeyValueStorage()
            val repo = DramaUserStateRepository(keyValueStorage = storage)
            val viewModel =
                DramaFeedViewModel(
                    episodes = sampleEpisodes,
                    keyValueStorage = storage,
                    storageScope = backgroundScope,
                    userStateRepository = repo,
                )
            runCurrent()

            viewModel.onToggleControlsVisibility()
            assertFalse(viewModel.uiState.value.controlsVisible)

            viewModel.onDoubleTapLike("ep_1")
            runCurrent()
            assertTrue("ep_1" in viewModel.uiState.value.likedIds)
            assertFalse(viewModel.uiState.value.controlsVisible)
            assertEquals("ep_1", storage.getString(DramaSettingsKeys.LIKED_EPISODE_IDS))

            viewModel.onDoubleTapLike("ep_1")
            runCurrent()
            assertTrue("ep_1" in viewModel.uiState.value.likedIds)
            assertFalse(viewModel.uiState.value.controlsVisible)
        }

    @Test
    fun testLongPressBoostSetsTemporary2xAndRestoresWithoutPersistingSpeed() =
        runTest {
            val storage = FakeKeyValueStorage()
            val repo = DramaUserStateRepository(keyValueStorage = storage)
            val viewModel =
                DramaFeedViewModel(
                    episodes = sampleEpisodes,
                    keyValueStorage = storage,
                    storageScope = backgroundScope,
                    userStateRepository = repo,
                )
            val handle = DramaFeedPlayerHandle("feed_ep_1")
            val controller = SyncTestFeedController()
            DramaFeedPlayerRegistry.attachController("feed_ep_1", controller)

            viewModel.onSelectPlaybackSpeed(1.25f, handle)
            runCurrent()
            controller.speedChanges.clear()

            viewModel.onLongPressBoostStart(handle)
            assertTrue(viewModel.uiState.value.isLongPressBoostActive)
            assertEquals(2.0f, viewModel.uiState.value.effectivePlaybackSpeed)
            assertEquals(1.25f, viewModel.uiState.value.playbackSpeed)
            assertEquals(listOf(2.0f), controller.speedChanges)
            assertEquals("1.25", storage.getString(DramaSettingsKeys.PLAYBACK_SPEED))

            viewModel.onLongPressBoostEnd(handle)
            assertFalse(viewModel.uiState.value.isLongPressBoostActive)
            assertEquals(1.25f, viewModel.uiState.value.effectivePlaybackSpeed)
            assertEquals(listOf(2.0f, 1.25f), controller.speedChanges)
            assertEquals("1.25", storage.getString(DramaSettingsKeys.PLAYBACK_SPEED))

            viewModel.onLongPressBoostStart(handle)
            assertTrue(viewModel.uiState.value.isLongPressBoostActive)
            viewModel.onHostPaused(handle)
            assertFalse(viewModel.uiState.value.isLongPressBoostActive)
            assertEquals(1.25f, controller.speedChanges.last())
        }
}
