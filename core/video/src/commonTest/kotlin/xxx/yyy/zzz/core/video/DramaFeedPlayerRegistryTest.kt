package xxx.yyy.zzz.core.video

import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

private class FakeDramaFeedPlayerController : DramaFeedPlayerController {
    var playCalls = 0
    var pauseCalls = 0
    val seekTargets = mutableListOf<Long>()
    val speedCalls = mutableListOf<Float>()
    val preloadCalls = mutableListOf<Pair<String?, String?>>()

    override fun play() {
        playCalls += 1
    }

    override fun pause() {
        pauseCalls += 1
    }

    override fun seekTo(positionMs: Long) {
        seekTargets.add(positionMs)
    }

    override fun setPlaybackSpeed(factor: Float) {
        speedCalls.add(factor)
    }

    override fun preloadNext(
        nextUrl: String?,
        prevUrl: String?,
    ) {
        preloadCalls.add(prevUrl to nextUrl)
    }
}

/**
 * 契约驱动测试：验证 [DramaFeedPlayerRegistry] 与 [DramaFeedPlayerHandle] 的控制透传、进度/Seek 分发与预加载兜底机制。
 */
class DramaFeedPlayerRegistryTest {
    private val fakeVideo = FakeVideoDelegate()

    @BeforeTest
    fun setUp() {
        DramaFeedPlayerRegistry.clearForTesting()
        CoreVideo.install(fakeVideo)
    }

    @AfterTest
    fun tearDown() {
        DramaFeedPlayerRegistry.clearForTesting()
        CoreVideo.install(DefaultVideoDelegate)
    }

    @Test
    fun testHandleDispatchesToAttachedController() {
        val controller = FakeDramaFeedPlayerController()
        val handle = DramaFeedPlayerHandle(instanceKey = "ep_1")
        DramaFeedPlayerRegistry.attachController("ep_1", controller)

        handle.play()
        handle.pause()
        handle.seekTo(12_500L)
        handle.setPlaybackSpeed(2.0f)
        handle.preloadNext(nextUrl = "https://example.com/ep2.mp4", prevUrl = "https://example.com/ep0.mp4")

        assertEquals(1, controller.playCalls)
        assertEquals(1, controller.pauseCalls)
        assertEquals(listOf(12_500L), controller.seekTargets)
        assertEquals(listOf(2.0f), controller.speedCalls)
        assertEquals(
            listOf<Pair<String?, String?>>("https://example.com/ep0.mp4" to "https://example.com/ep2.mp4"),
            controller.preloadCalls,
        )
    }

    @Test
    fun testPreloadFallsBackToCoreVideoWhenControllerDetached() {
        val handle = DramaFeedPlayerHandle(instanceKey = "ep_detached")
        handle.preloadNext(nextUrl = "https://example.com/ep2.mp4", prevUrl = "https://example.com/ep1.mp4")

        assertEquals(
            listOf("https://example.com/ep2.mp4", "https://example.com/ep1.mp4"),
            fakeVideo.preloadedUrls,
        )
    }

    @Test
    fun testProgressAndSeekDispatchListeners() {
        val receivedProgress = mutableListOf<DramaPlaybackProgress>()
        val receivedSeeks = mutableListOf<Long>()
        val expectedProgress =
            DramaPlaybackProgress(
                positionMs = 4_000L,
                bufferedMs = 10_000L,
                durationMs = 30_000L,
                isPlaying = true,
                isBuffering = false,
            )

        DramaFeedPlayerRegistry.registerProgressListener("ep_2") { receivedProgress.add(it) }
        DramaFeedPlayerRegistry.registerSeekListener("ep_2") { receivedSeeks.add(it) }

        DramaFeedPlayerRegistry.dispatchProgress("ep_2", expectedProgress)
        DramaFeedPlayerRegistry.dispatchSeek("ep_2", 18_000L)

        assertEquals(listOf(expectedProgress), receivedProgress)
        assertEquals(listOf(18_000L), receivedSeeks)
    }

    @Test
    fun testCompletionListenerDispatchAndUnregister() {
        var completionCount = 0
        DramaFeedPlayerRegistry.setCompletionListener("ep_done") { completionCount += 1 }
        DramaFeedPlayerRegistry.dispatchCompleted("ep_done")
        assertEquals(1, completionCount)

        DramaFeedPlayerRegistry.setCompletionListener("ep_done", null)
        DramaFeedPlayerRegistry.dispatchCompleted("ep_done")
        assertEquals(1, completionCount)
    }

    @Test
    fun testFormatDramaTimestampAndCalculateScrubPosition() {
        assertEquals("00:00", formatDramaTimestamp(0L))
        assertEquals("00:00", formatDramaTimestamp(-500L))
        assertEquals("00:05", formatDramaTimestamp(5_000L))
        assertEquals("07:15", formatDramaTimestamp(435_000L))

        assertEquals(0L, calculateScrubPositionMs(touchX = -20f, widthPx = 1000f, durationMs = 10_000L))
        assertEquals(5_000L, calculateScrubPositionMs(touchX = 500f, widthPx = 1000f, durationMs = 10_000L))
        assertEquals(10_000L, calculateScrubPositionMs(touchX = 1200f, widthPx = 1000f, durationMs = 10_000L))
        assertEquals(0L, calculateScrubPositionMs(touchX = 200f, widthPx = 0f, durationMs = 10_000L))
    }
}
