@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package xxx.yyy.zzz.feature.drama.impl

import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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
import xxx.yyy.zzz.core.video.DramaPlaybackProgress
import xxx.yyy.zzz.core.video.FakeVideoDelegate
import xxx.yyy.zzz.core.video.VideoDelegate
import xxx.yyy.zzz.core.video.formatDramaTimestamp
import xxx.yyy.zzz.feature.drama.api.DramaEpisode
import xxx.yyy.zzz.feature.drama.api.DramaMetrics
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private class FakeFeedController : DramaFeedPlayerController {
    var playCount = 0
    var pauseCount = 0
    val seeks = mutableListOf<Long>()
    val speedChanges = mutableListOf<Float>()

    override fun play() {
        playCount += 1
    }

    override fun pause() {
        pauseCount += 1
    }

    override fun seekTo(positionMs: Long) {
        seeks.add(positionMs)
    }

    override fun setPlaybackSpeed(factor: Float) {
        speedChanges.add(factor)
    }

    override fun preloadNext(
        nextUrl: String?,
        prevUrl: String?,
    ) = Unit
}

/**
 * [DramaFeedViewModel] 单元测试（Fake over Mock）。
 * 验证双向预加载、断点续播恢复、进度节流落盘、点按暂停、点赞与退出保存进度逻辑。
 */
class DramaFeedViewModelTest {
    private val fakeVideo = FakeVideoDelegate()
    private val sampleEpisodes =
        persistentListOf(
            DramaEpisode(
                id = "ep_1",
                dramaTitle = "测试短剧",
                episodeNumber = 1,
                totalEpisodes = 3,
                episodeTitle = "第一集",
                synopsis = "简介一",
                videoUrl = "https://example.com/1.mp4",
                metrics = DramaMetrics(likeCount = 10, commentCount = 2, shareCount = 1),
            ),
            DramaEpisode(
                id = "ep_2",
                dramaTitle = "测试短剧",
                episodeNumber = 2,
                totalEpisodes = 3,
                episodeTitle = "第二集",
                synopsis = "简介二",
                videoUrl = "https://example.com/2.mp4",
                metrics = DramaMetrics(likeCount = 20, commentCount = 3, shareCount = 2),
            ),
            DramaEpisode(
                id = "ep_3",
                dramaTitle = "测试短剧",
                episodeNumber = 3,
                totalEpisodes = 3,
                episodeTitle = "第三集",
                synopsis = "简介三",
                videoUrl = "https://example.com/3.mp4",
                metrics = DramaMetrics(likeCount = 30, commentCount = 4, shareCount = 3),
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
    fun testPageSettledTriggersBidirectionalPreloadAndRestoresProgress() {
        fakeVideo.saveProgress("ep_2", 7_500L, 20_000L)
        val viewModel = DramaFeedViewModel(sampleEpisodes)

        assertEquals(listOf("https://example.com/2.mp4"), fakeVideo.preloadedUrls)

        viewModel.onPageSettled(1)
        val state = viewModel.uiState.value

        assertEquals(1, state.activeIndex)
        assertEquals(7_500L, state.initialPositionsMs["ep_2"])
        assertTrue(state.cachedIds.containsAll(listOf("ep_1", "ep_2", "ep_3")))
        assertEquals(
            listOf(
                "https://example.com/2.mp4",
                "https://example.com/3.mp4",
                "https://example.com/1.mp4",
            ),
            fakeVideo.preloadedUrls,
        )
    }

    @Test
    fun testProgressThrottlingPauseSeekLikeAndOnCleared() {
        val controller = FakeFeedController()
        DramaFeedPlayerRegistry.attachController("ep_1", controller)
        val handle = DramaFeedPlayerHandle("ep_1")
        val viewModel = DramaFeedViewModel(sampleEpisodes)

        // 低于或等于 3000ms 有效断点阈值不落盘（保留旧断点 / 新集忽略）
        viewModel.onProgressUpdate("ep_1", DramaPlaybackProgress(positionMs = 500L, durationMs = 20_000L, isPlaying = true))
        viewModel.onProgressUpdate("ep_1", DramaPlaybackProgress(positionMs = 2_500L, durationMs = 20_000L, isPlaying = true))
        assertEquals(0L, fakeVideo.getProgress("ep_1"))

        // 超过 3000ms 且满足 1000ms 节流阈值后落盘，低于 1000ms 变化被节流
        viewModel.onProgressUpdate("ep_1", DramaPlaybackProgress(positionMs = 3_500L, durationMs = 20_000L, isPlaying = true))
        assertEquals(3_500L, fakeVideo.getProgress("ep_1"))
        viewModel.onProgressUpdate("ep_1", DramaPlaybackProgress(positionMs = 4_100L, durationMs = 20_000L, isPlaying = true))
        assertEquals(3_500L, fakeVideo.getProgress("ep_1"))
        viewModel.onProgressUpdate("ep_1", DramaPlaybackProgress(positionMs = 4_600L, durationMs = 20_000L, isPlaying = true))
        assertEquals(4_600L, fakeVideo.getProgress("ep_1"))

        // 点按暂停 -> 恢复播放
        viewModel.onTogglePlayPause("ep_1", handle)
        assertEquals(1, controller.pauseCount)
        assertTrue("ep_1" in viewModel.uiState.value.pausedIds)

        viewModel.onTogglePlayPause("ep_1", handle)
        assertEquals(1, controller.playCount)
        assertFalse("ep_1" in viewModel.uiState.value.pausedIds)

        // Seek 与点赞切换
        viewModel.onSeekTo("ep_1", 9_000L, handle)
        assertEquals(listOf(9_000L), controller.seeks)
        assertEquals(9_000L, fakeVideo.getProgress("ep_1"))

        viewModel.onToggleLike("ep_1")
        assertTrue("ep_1" in viewModel.uiState.value.likedIds)
        viewModel.onToggleLike("ep_1")
        assertFalse("ep_1" in viewModel.uiState.value.likedIds)

        // 退出销毁时持久化最后未落盘进度
        viewModel.onProgressUpdate("ep_1", DramaPlaybackProgress(positionMs = 9_400L, durationMs = 20_000L, isPlaying = true))
        viewModel.flushActiveProgress()
        assertEquals(9_400L, fakeVideo.getProgress("ep_1"))
    }

    @Test
    fun testInitialIndexAndHostPauseResumePreserveBreakpoint() {
        val controller = FakeFeedController()
        DramaFeedPlayerRegistry.attachController("detail_2_ep_3", controller)
        val handle = DramaFeedPlayerHandle("detail_2_ep_3")
        val viewModel = DramaFeedViewModel(episodes = sampleEpisodes, initialIndex = 2)

        assertEquals(2, viewModel.uiState.value.activeIndex)

        // 切 Tab 前只更新了 600ms（低于节流阈值），onHostPaused 仍应暂停并强制落盘断点
        viewModel.onProgressUpdate(
            "ep_3",
            DramaPlaybackProgress(positionMs = 4_600L, durationMs = 15_000L, isPlaying = true),
        )
        viewModel.onHostPaused(handle)

        assertEquals(1, controller.pauseCount)
        assertEquals(4_600L, fakeVideo.getProgress("ep_3"))
        assertEquals(4_600L, viewModel.uiState.value.initialPositionsMs["ep_3"])

        // 回到推荐 Tab 后恢复断点并刷新缓存集合
        fakeVideo.preload("https://example.com/3.mp4")
        viewModel.onHostResumed()
        assertEquals(4_600L, viewModel.uiState.value.initialPositionsMs["ep_3"])
        assertTrue(
            viewModel.uiState.value.cachedIds
                .contains("ep_3"),
        )
    }

    @Test
    fun testLoopWrapAroundDoesNotEraseSavedBreakpoint() {
        // 模拟 VideoKit 1.0.2 VodProgressStore 契约：<=3s 仅忽略不写，不清理已保存断点
        val sdk102Delegate =
            object : VideoDelegate by fakeVideo {
                override fun saveProgress(
                    videoId: String,
                    positionMs: Long,
                    durationMs: Long,
                ) {
                    if (positionMs <= 3_000L) return
                    fakeVideo.saveProgress(videoId, positionMs, durationMs)
                }
            }
        CoreVideo.install(sdk102Delegate)

        val viewModel = DramaFeedViewModel(sampleEpisodes)

        viewModel.onProgressUpdate(
            "ep_1",
            DramaPlaybackProgress(positionMs = 8_500L, durationMs = 10_000L, isPlaying = true),
        )
        assertEquals(8_500L, CoreVideo.getProgress("ep_1"))

        // 模拟循环播放回绕到 300ms：不应擦除已保存的 8_500ms 断点
        viewModel.onProgressUpdate(
            "ep_1",
            DramaPlaybackProgress(positionMs = 300L, durationMs = 10_000L, isPlaying = true),
        )
        assertEquals(8_500L, CoreVideo.getProgress("ep_1"))

        viewModel.onHostPaused(null)
        viewModel.onHostResumed()
        assertEquals(8_500L, viewModel.uiState.value.initialPositionsMs["ep_1"])
    }

    @Test
    fun testSwitchToIndexSharesSamePathAndUpdatesWatchedStatus() {
        val episodesWithDuration =
            persistentListOf(
                sampleEpisodes[0].copy(durationMs = 10_000L),
                sampleEpisodes[1].copy(durationMs = 10_000L),
                sampleEpisodes[2].copy(durationMs = 10_000L),
            )
        fakeVideo.saveProgress("ep_3", 4_000L, 10_000L)
        val viewModel = DramaFeedViewModel(episodesWithDuration)

        viewModel.onProgressUpdate(
            "ep_1",
            DramaPlaybackProgress(positionMs = 5_000L, durationMs = 10_000L, isPlaying = true),
        )
        viewModel.switchToIndex(2)

        assertEquals(2, viewModel.uiState.value.activeIndex)
        assertEquals(4_000L, viewModel.uiState.value.initialPositionsMs["ep_3"])
        assertEquals(5_000L, fakeVideo.getProgress("ep_1"))
        assertEquals(50, resolveEpisodeWatchPercent(episodesWithDuration[0]))
        assertEquals(0, resolveEpisodeWatchPercent(episodesWithDuration[1]))
        assertEquals(40, resolveEpisodeWatchPercent(episodesWithDuration[2]))

        // 越界索引安全忽略
        viewModel.switchToIndex(99)
        assertEquals(2, viewModel.uiState.value.activeIndex)
    }

    @Test
    fun testSelectPlaybackSpeedAppliesToControllerAndPersistsToSettingsKey() =
        runBlocking {
            val storage = FakeKeyValueStorage()
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            val controller = FakeFeedController()
            DramaFeedPlayerRegistry.attachController("feed_ep_1", controller)
            val handle = DramaFeedPlayerHandle("feed_ep_1")
            val viewModel =
                DramaFeedViewModel(
                    episodes = sampleEpisodes,
                    keyValueStorage = storage,
                    storageScope = scope,
                )

            viewModel.onSelectPlaybackSpeed(2.0f, handle)

            assertEquals(2.0f, viewModel.uiState.value.playbackSpeed)
            assertEquals(listOf(2.0f), controller.speedChanges)
            assertEquals(0, controller.playCount)
            assertEquals(0, controller.pauseCount)
            assertEquals("2.0", storage.getString(DramaSettingsKeys.PLAYBACK_SPEED))
        }

    @Test
    fun testRestoresPersistedPlaybackSpeedOnInit() =
        runBlocking {
            val storage = FakeKeyValueStorage()
            storage.putString(DramaSettingsKeys.PLAYBACK_SPEED, "1.5")
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

            val restoredViewModel =
                DramaFeedViewModel(
                    episodes = sampleEpisodes,
                    keyValueStorage = storage,
                    storageScope = scope,
                )
            assertEquals(1.5f, restoredViewModel.uiState.value.playbackSpeed)
            assertEquals("1.0x", formatPlaybackSpeed(sanitizePlaybackSpeed(9.9f)))
        }

    @Test
    fun testEpisodeCompletedAutoAdvancesViaSwitchToIndex() {
        val episodesWithDuration =
            persistentListOf(
                sampleEpisodes[0].copy(durationMs = 10_000L),
                sampleEpisodes[1].copy(durationMs = 7_500L),
                sampleEpisodes[2].copy(durationMs = 5_000L),
            )
        val viewModel = DramaFeedViewModel(episodesWithDuration)
        assertTrue(viewModel.uiState.value.autoPlayNext)

        // 过时的非当前集完成事件应被忽略
        viewModel.onEpisodeCompleted("ep_2")
        assertEquals(0, viewModel.uiState.value.activeIndex)

        // 当前集自然播完，通过 switchToIndex 推进到下一集并保存上集进度
        viewModel.onEpisodeCompleted("ep_1")
        assertEquals(1, viewModel.uiState.value.activeIndex)
        assertEquals(10_000L, fakeVideo.getProgress("ep_1"))
        assertTrue(fakeVideo.preloadedUrls.contains("https://example.com/3.mp4"))
    }

    @Test
    fun testLastEpisodeCompletedStopsAtEndWithoutWrapping() {
        val episodesWithDuration =
            persistentListOf(
                sampleEpisodes[0].copy(durationMs = 10_000L),
                sampleEpisodes[1].copy(durationMs = 7_500L),
                sampleEpisodes[2].copy(durationMs = 5_000L),
            )
        val viewModel = DramaFeedViewModel(episodes = episodesWithDuration, initialIndex = 2)

        viewModel.onEpisodeCompleted("ep_3")

        val state = viewModel.uiState.value
        assertEquals(2, state.activeIndex)
        assertTrue("ep_3" in state.completedEpisodeIds)
        assertTrue("ep_3" in state.pausedIds)
    }

    @Test
    fun testToggleAutoPlayNextPersistsAndStopsAtEndWhenDisabled() =
        runBlocking {
            val storage = FakeKeyValueStorage()
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            val controller = FakeFeedController()
            DramaFeedPlayerRegistry.attachController("ep_1", controller)
            val viewModel =
                DramaFeedViewModel(
                    episodes = sampleEpisodes,
                    keyValueStorage = storage,
                    storageScope = scope,
                )

            viewModel.onToggleAutoPlayNext()
            assertFalse(viewModel.uiState.value.autoPlayNext)
            assertEquals(false, storage.getBoolean(DramaSettingsKeys.AUTO_PLAY_NEXT, true))
            assertEquals(0, controller.playCount)
            assertEquals(0, controller.pauseCount)

            val restoredViewModel =
                DramaFeedViewModel(
                    episodes = sampleEpisodes,
                    keyValueStorage = storage,
                    storageScope = scope,
                )
            assertFalse(restoredViewModel.uiState.value.autoPlayNext)

            restoredViewModel.onEpisodeCompleted("ep_1")
            assertEquals(0, restoredViewModel.uiState.value.activeIndex)
            assertTrue("ep_1" in restoredViewModel.uiState.value.completedEpisodeIds)
        }

    @Test
    fun testControlsDefaultVisibleAndStayVisibleWhileNotPlaying() =
        runTest {
            val viewModel = DramaFeedViewModel(episodes = sampleEpisodes, storageScope = backgroundScope)
            assertTrue(viewModel.uiState.value.controlsVisible)

            advanceTimeBy(10_000L)
            runCurrent()
            assertTrue(viewModel.uiState.value.controlsVisible)
        }

    @Test
    fun testControlsAutoHideAfterThreeSecondsEvenWithProgressTicks() =
        runTest {
            val viewModel = DramaFeedViewModel(episodes = sampleEpisodes, storageScope = backgroundScope)
            assertTrue(viewModel.uiState.value.controlsVisible)

            // 进入活跃播放态触发 3 秒自动隐藏倒计时
            viewModel.onProgressUpdate(
                "ep_1",
                DramaPlaybackProgress(positionMs = 200L, durationMs = 10_000L, isPlaying = true),
            )
            advanceTimeBy(1_500L)
            runCurrent()
            assertTrue(viewModel.uiState.value.controlsVisible)

            // 周期性进度回调不应重置 3 秒倒计时
            viewModel.onProgressUpdate(
                "ep_1",
                DramaPlaybackProgress(positionMs = 1_700L, durationMs = 10_000L, isPlaying = true),
            )
            advanceTimeBy(1_499L)
            runCurrent()
            assertTrue(viewModel.uiState.value.controlsVisible)

            advanceTimeBy(1L)
            runCurrent()
            assertFalse(viewModel.uiState.value.controlsVisible)
        }

    @Test
    fun testTapTogglesControlsWithoutPausingAndRearmsAutoHide() =
        runTest {
            val controller = FakeFeedController()
            DramaFeedPlayerRegistry.attachController("ep_1", controller)
            val viewModel = DramaFeedViewModel(episodes = sampleEpisodes, storageScope = backgroundScope)

            viewModel.onProgressUpdate(
                "ep_1",
                DramaPlaybackProgress(positionMs = 300L, durationMs = 10_000L, isPlaying = true),
            )

            // 单击隐藏控件：不得触发暂停，且不改变 pausedIds
            viewModel.onToggleControlsVisibility()
            assertFalse(viewModel.uiState.value.controlsVisible)
            assertEquals(0, controller.pauseCount)
            assertTrue(
                viewModel.uiState.value.pausedIds
                    .isEmpty(),
            )

            // 再次单击呼出控件：也不触发播放/暂停，并重新开始 3 秒自动隐藏
            viewModel.onToggleControlsVisibility()
            assertTrue(viewModel.uiState.value.controlsVisible)
            assertEquals(0, controller.playCount)
            assertEquals(0, controller.pauseCount)

            advanceTimeBy(2_999L)
            runCurrent()
            assertTrue(viewModel.uiState.value.controlsVisible)

            advanceTimeBy(1L)
            runCurrent()
            assertFalse(viewModel.uiState.value.controlsVisible)
        }

    @Test
    fun testPausedStateKeepsControlsPersistentAndResumeRestartsTimer() =
        runTest {
            val controller = FakeFeedController()
            DramaFeedPlayerRegistry.attachController("ep_1", controller)
            val handle = DramaFeedPlayerHandle("ep_1")
            val viewModel = DramaFeedViewModel(episodes = sampleEpisodes, storageScope = backgroundScope)

            viewModel.onProgressUpdate(
                "ep_1",
                DramaPlaybackProgress(positionMs = 500L, durationMs = 10_000L, isPlaying = true),
            )
            // 先隐藏控件再暂停，验证暂停可强制常驻显示控件
            viewModel.onToggleControlsVisibility()
            assertFalse(viewModel.uiState.value.controlsVisible)

            viewModel.onTogglePlayPause("ep_1", handle)
            assertEquals(1, controller.pauseCount)
            assertTrue(viewModel.uiState.value.controlsVisible)
            assertTrue("ep_1" in viewModel.uiState.value.pausedIds)

            // 暂停期间即使经过很长时间（含点击空白），控件仍常驻不自动隐藏
            advanceTimeBy(10_000L)
            runCurrent()
            assertTrue(viewModel.uiState.value.controlsVisible)
            viewModel.onToggleControlsVisibility()
            assertTrue(viewModel.uiState.value.controlsVisible)

            // 通过控件恢复播放后重新开始 3 秒自动隐藏计时
            viewModel.onTogglePlayPause("ep_1", handle)
            assertEquals(1, controller.playCount)
            assertTrue(viewModel.uiState.value.controlsVisible)
            advanceTimeBy(DEFAULT_CONTROLS_AUTO_HIDE_DELAY_MS)
            runCurrent()
            assertFalse(viewModel.uiState.value.controlsVisible)
        }

    @Test
    fun testSwitchEpisodeShowsControlsAndResetsThreeSecondTimer() =
        runTest {
            val viewModel = DramaFeedViewModel(episodes = sampleEpisodes, storageScope = backgroundScope)
            viewModel.onProgressUpdate(
                "ep_1",
                DramaPlaybackProgress(positionMs = 400L, durationMs = 10_000L, isPlaying = true),
            )
            advanceTimeBy(DEFAULT_CONTROLS_AUTO_HIDE_DELAY_MS)
            runCurrent()
            assertFalse(viewModel.uiState.value.controlsVisible)

            // 切至第 2 集：立即重新显示控件，并在第 2 集进入播放态后重新按完整 3 秒计时
            viewModel.switchToIndex(1)
            assertEquals(1, viewModel.uiState.value.activeIndex)
            assertTrue(viewModel.uiState.value.controlsVisible)

            viewModel.onProgressUpdate(
                "ep_2",
                DramaPlaybackProgress(positionMs = 100L, durationMs = 10_000L, isPlaying = true),
            )
            advanceTimeBy(2_000L)
            runCurrent()
            assertTrue(viewModel.uiState.value.controlsVisible)

            advanceTimeBy(1_000L)
            runCurrent()
            assertFalse(viewModel.uiState.value.controlsVisible)
        }

    @Test
    fun testModalOverlayAndPureTapGestureLogic() =
        runTest {
            val viewModel = DramaFeedViewModel(episodes = sampleEpisodes, storageScope = backgroundScope)
            viewModel.onProgressUpdate(
                "ep_1",
                DramaPlaybackProgress(positionMs = 200L, durationMs = 10_000L, isPlaying = true),
            )

            // 打开倍速/选集浮层时暂停倒计时，关闭后恢复 3 秒倒计时
            viewModel.onModalOverlayVisibilityChanged(true)
            advanceTimeBy(6_000L)
            runCurrent()
            assertTrue(viewModel.uiState.value.controlsVisible)

            viewModel.onModalOverlayVisibilityChanged(false)
            advanceTimeBy(2_999L)
            runCurrent()
            assertTrue(viewModel.uiState.value.controlsVisible)
            advanceTimeBy(1L)
            runCurrent()
            assertFalse(viewModel.uiState.value.controlsVisible)

            // 纯点击 vs 竖滑/取消手势判定函数
            assertTrue(isPureTapRelease(maxDragDistancePx = 0f, touchSlopPx = 24f, consumedByAncestorOrChild = false))
            assertTrue(isPureTapRelease(maxDragDistancePx = 24f, touchSlopPx = 24f, consumedByAncestorOrChild = false))
            assertFalse(isPureTapRelease(maxDragDistancePx = 25f, touchSlopPx = 24f, consumedByAncestorOrChild = false))
            assertFalse(isPureTapRelease(maxDragDistancePx = 6f, touchSlopPx = 24f, consumedByAncestorOrChild = true))
            assertFalse(isPureTapRelease(maxDragDistancePx = 0f, touchSlopPx = 24f, consumedByAncestorOrChild = false, canceled = true))
        }

    @Test
    fun testOverlayStateCommentShareMutualExclusionAndModalState() =
        runTest {
            val viewModel = DramaFeedViewModel(episodes = sampleEpisodes, storageScope = backgroundScope)
            val overlayState = DramaOverlayState(viewModel)
            assertFalse(overlayState.hasVisibleModal)

            overlayState.openActionSheet(DramaActionSheetType.COMMENT)
            assertEquals(DramaActionSheetType.COMMENT, overlayState.activeActionSheet)
            assertFalse(overlayState.isEpisodePickerOpen)
            assertFalse(overlayState.isSpeedPanelOpen)
            assertTrue(overlayState.hasVisibleModal)

            overlayState.openEpisodePicker()
            assertEquals(DramaActionSheetType.NONE, overlayState.activeActionSheet)
            assertTrue(overlayState.isEpisodePickerOpen)
            assertTrue(overlayState.hasVisibleModal)

            overlayState.openActionSheet(DramaActionSheetType.SHARE)
            assertEquals(DramaActionSheetType.SHARE, overlayState.activeActionSheet)
            assertFalse(overlayState.isEpisodePickerOpen)
            assertTrue(overlayState.hasVisibleModal)

            overlayState.dismissActionSheet()
            assertEquals(DramaActionSheetType.NONE, overlayState.activeActionSheet)
            assertFalse(overlayState.hasVisibleModal)
        }

    @Test
    fun testScrubbingPreviewsWithoutPersistingAndCommitsOnceOnRelease() {
        val controller = FakeFeedController()
        DramaFeedPlayerRegistry.attachController("ep_1", controller)
        val handle = DramaFeedPlayerHandle("ep_1")
        val viewModel = DramaFeedViewModel(sampleEpisodes)

        viewModel.onProgressUpdate(
            "ep_1",
            DramaPlaybackProgress(positionMs = 1_000L, durationMs = 10_000L, isPlaying = true),
        )
        assertTrue(fakeVideo.savedProgressCalls.isEmpty())

        // 拖拽开始：暂停播放并锁住断点写入
        viewModel.onScrubStart("ep_1", handle)
        assertEquals(1, controller.pauseCount)

        // 连续模拟 25 次拖拽位移及拖拽期间播放器回传的实时 tick：仅预览 seek，不写断点！
        for (step in 1..25) {
            val previewPosMs = 3_200L + step * 100L
            viewModel.onScrubPreview("ep_1", previewPosMs, handle)
            viewModel.onProgressUpdate(
                "ep_1",
                DramaPlaybackProgress(positionMs = previewPosMs, durationMs = 10_000L, isPlaying = false),
            )
        }
        assertTrue(fakeVideo.savedProgressCalls.isEmpty(), "拖拽过程中禁止写入断点存储")
        assertTrue(controller.seeks.size >= 5, "拖拽过程中应节流下发实时预览 seek")

        // 松手落位到 5000ms：只写一次 5000ms 断点并恢复播放，退出重进恢复到 5000ms
        viewModel.onScrubEnd("ep_1", 5_000L, handle)
        assertEquals(5_000L, controller.seeks.last())
        assertEquals(1, controller.playCount)
        assertEquals(listOf("ep_1" to 5_000L), fakeVideo.savedProgressCalls)
        assertEquals(5_000L, fakeVideo.getProgress("ep_1"))

        val reopenedViewModel = DramaFeedViewModel(sampleEpisodes)
        assertEquals(5_000L, reopenedViewModel.uiState.value.initialPositionsMs["ep_1"])
    }

    @Test
    fun testScrubToOneSecondDiscardsWriteAndPreservesExistingValidBreakpoint() {
        val controller = FakeFeedController()
        DramaFeedPlayerRegistry.attachController("ep_1", controller)
        val handle = DramaFeedPlayerHandle("ep_1")
        fakeVideo.saveProgress("ep_1", 5_000L, 10_000L)
        fakeVideo.savedProgressCalls.clear()

        val viewModel = DramaFeedViewModel(sampleEpisodes)
        viewModel.onScrubStart("ep_1", handle)
        viewModel.onScrubPreview("ep_1", 2_000L, handle)
        viewModel.onScrubEnd("ep_1", 1_000L, handle)

        // 1 秒起播有效但 <= 3s 不写断点：丢弃 1 秒写入并保留原有 5000ms 有效断点
        assertEquals(1_000L, controller.seeks.last())
        assertEquals(1, controller.playCount)
        assertTrue(fakeVideo.savedProgressCalls.isEmpty())
        assertEquals(5_000L, fakeVideo.getProgress("ep_1"))

        viewModel.flushActiveProgress()
        viewModel.onHostPaused(handle)
        assertEquals(5_000L, fakeVideo.getProgress("ep_1"))

        val reopenedViewModel = DramaFeedViewModel(sampleEpisodes)
        assertEquals(5_000L, reopenedViewModel.uiState.value.initialPositionsMs["ep_1"])

        // 全新剧集从未保存过断点时，拖到 1000ms 后重进也不得恢复成 1000ms（按 <=3s 丢弃归 0）
        val freshHandle = DramaFeedPlayerHandle("ep_2")
        DramaFeedPlayerRegistry.attachController("ep_2", controller)
        viewModel.switchToIndex(1)
        viewModel.onScrubStart("ep_2", freshHandle)
        viewModel.onScrubEnd("ep_2", 1_000L, freshHandle)
        assertEquals(0L, fakeVideo.getProgress("ep_2"))

        val freshReopened = DramaFeedViewModel(episodes = sampleEpisodes, initialIndex = 1)
        assertEquals(0L, freshReopened.uiState.value.initialPositionsMs["ep_2"] ?: 0L)
    }

    @Test
    fun testResumePromptShownOnlyAboveThreeSecondsAndConfirmSeeksAndPlays() {
        val controller = FakeFeedController()
        DramaFeedPlayerRegistry.attachController("ep_1", controller)
        DramaFeedPlayerRegistry.attachController("ep_2", controller)
        val ep1Handle = DramaFeedPlayerHandle("ep_1")
        val ep2Handle = DramaFeedPlayerHandle("ep_2")

        // 1 秒 / 3 秒断点不应弹出顶部续播提示
        fakeVideo.saveProgress("ep_1", 1_000L, 10_000L)
        fakeVideo.saveProgress("ep_2", 3_000L, 10_000L)
        val noPromptVm = DramaFeedViewModel(sampleEpisodes)
        assertEquals(null, noPromptVm.uiState.value.resumePrompt)
        noPromptVm.switchToIndex(1)
        assertEquals(null, noPromptVm.uiState.value.resumePrompt)

        // > 3 秒有效断点应弹出“上次看到 MM:SS”，点击“继续播放”后 seek + play 并收起
        fakeVideo.saveProgress("ep_1", 5_000L, 10_000L)
        fakeVideo.saveProgress("ep_2", 435_000L, 600_000L)
        val promptVm = DramaFeedViewModel(sampleEpisodes)
        assertEquals(DramaResumePrompt("ep_1", 5_000L), promptVm.uiState.value.resumePrompt)
        assertEquals("00:05", formatDramaTimestamp(5_000L))

        promptVm.onConfirmResumePrompt("ep_1", ep1Handle)
        assertEquals(5_000L, controller.seeks.last())
        assertEquals(1, controller.playCount)
        assertEquals(null, promptVm.uiState.value.resumePrompt)

        // 切集到第 2 集有 07:15 断点时展示顶部提示；开始手动拖拽进度条也应收起提示
        promptVm.switchToIndex(1)
        assertEquals(DramaResumePrompt("ep_2", 435_000L), promptVm.uiState.value.resumePrompt)
        assertEquals("07:15", formatDramaTimestamp(435_000L))

        promptVm.onScrubStart("ep_2", ep2Handle)
        assertEquals(null, promptVm.uiState.value.resumePrompt)
    }

    @Test
    fun testDetailVerticalSwipeUpdatesActiveIndexSpeedAndAutoPlayAcrossTenTransitions() {
        val detailViewModel = DramaFeedViewModel(episodes = sampleEpisodes, initialIndex = 0)
        assertEquals(0, detailViewModel.uiState.value.activeIndex)

        val handle = DramaFeedPlayerHandle("detail_0_ep_1")
        val controller = FakeFeedController()
        DramaFeedPlayerRegistry.attachController("detail_0_ep_1", controller)

        // 先在详情页调整倍速与连播偏好，再连续上下滑 10 次验证集数指示与状态一致性
        detailViewModel.onSelectPlaybackSpeed(1.5f, handle)
        detailViewModel.onToggleAutoPlayNext()
        assertEquals(1.5f, detailViewModel.uiState.value.playbackSpeed)
        assertFalse(detailViewModel.uiState.value.autoPlayNext)

        val swipeSequence = listOf(1, 2, 1, 2, 1, 2, 1, 2, 0, 1)
        swipeSequence.forEach { targetIndex ->
            detailViewModel.onPageSettled(targetIndex)
            val state = detailViewModel.uiState.value
            assertEquals(targetIndex, state.activeIndex)
            assertEquals(targetIndex + 1, state.episodes[state.activeIndex].episodeNumber)
            assertEquals(1.5f, state.playbackSpeed)
            assertFalse(state.autoPlayNext)
        }
    }
}
