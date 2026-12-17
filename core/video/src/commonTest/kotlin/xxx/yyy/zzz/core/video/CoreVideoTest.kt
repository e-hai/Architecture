package xxx.yyy.zzz.core.video

import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * CoreVideo 跨平台契约单元测试。
 * 遵循 Fake over Mock 铁律，通过强类型 FakeVideoDelegate 验证门面调用。
 */
class CoreVideoTest {
    private lateinit var fakeDelegate: FakeVideoDelegate

    @BeforeTest
    fun setUp() {
        fakeDelegate = FakeVideoDelegate()
        CoreVideo.install(fakeDelegate)
    }

    @Test
    fun testDoInit() {
        assertFalse(fakeDelegate.isInitialized)
        CoreVideo.doInit()
        assertTrue(fakeDelegate.isInitialized)
    }

    @Test
    fun testPreloadAndCache() {
        val testUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4"
        assertFalse(CoreVideo.isCached(testUrl))
        assertEquals(0L, CoreVideo.getCachedBytes(testUrl))

        CoreVideo.preload(testUrl, bytes = 1024 * 1024)
        assertTrue(CoreVideo.isCached(testUrl))
        assertFalse(CoreVideo.isFullyCached(testUrl))
        assertEquals(1024 * 1024L, CoreVideo.getCachedBytes(testUrl))
    }

    @Test
    fun testPreloadBidirectional() {
        val prev = "https://example.com/video1.mp4"
        val next = "https://example.com/video2.mp4"

        CoreVideo.preloadBidirectional(prevUrl = prev, nextUrl = next, bytes = 512 * 1024)

        assertEquals(listOf(next, prev), fakeDelegate.preloadedUrls)
        assertTrue(CoreVideo.isCached(prev))
        assertTrue(CoreVideo.isCached(next))
    }

    @Test
    fun testSaveAndGetProgress() {
        val videoId = "vid_1001"
        assertEquals(0L, CoreVideo.getProgress(videoId))

        CoreVideo.saveProgress(videoId, 45000L, 120000L)
        assertEquals(45000L, CoreVideo.getProgress(videoId))

        CoreVideo.clearProgress(videoId)
        assertEquals(0L, CoreVideo.getProgress(videoId))
    }

    @Test
    fun testClearCache() {
        val testUrl = "https://example.com/video.mp4"
        CoreVideo.preload(testUrl, 2048)
        assertTrue(CoreVideo.isCached(testUrl))

        CoreVideo.clearCache()
        assertFalse(CoreVideo.isCached(testUrl))
        assertTrue(fakeDelegate.clearCacheCalled)
        assertEquals(false, fakeDelegate.lastClearIncludePinned)
    }

    @Test
    fun testCacheKeyAndResolver() {
        CoreVideo.cacheKeyResolver = { url -> url.substringBefore('?') }
        val signedUrlA = "https://cdn.example.com/course/ep1.mp4?token=aaa&exp=100"
        val signedUrlB = "https://cdn.example.com/course/ep1.mp4?token=bbb&exp=200"

        CoreVideo.preload(signedUrlA, bytes = 1024L * 1024L)
        assertTrue(CoreVideo.isCached(signedUrlB))
        assertEquals(1024L * 1024L, CoreVideo.getCachedBytes(signedUrlB))

        CoreVideo.preload(signedUrlA, bytes = 512L, cacheKey = "explicit_ep1")
        assertTrue(CoreVideo.isCached("https://other.example.com/ignored.mp4", cacheKey = "explicit_ep1"))
    }

    @Test
    fun testDownloadSuccessFailureAndCancel() {
        val url = "https://cdn.example.com/lesson1.mp4"
        val progressEvents = mutableListOf<VideoCacheProgress>()
        var resultPair: Pair<Boolean, String?>? = null

        val handle =
            CoreVideo.download(
                url = url,
                onProgress = { progressEvents.add(it) },
                onComplete = { success, error -> resultPair = success to error },
            )

        assertTrue(handle.isCompleted)
        assertFalse(handle.isCancelled)
        assertEquals(1, progressEvents.size)
        assertEquals(1.0, progressEvents.first().fraction)
        assertEquals(true to null, resultPair)
        assertTrue(CoreVideo.isFullyCached(url))
        assertTrue(CoreVideo.isCached(url))
        assertFalse(CoreVideo.isPinned(url))

        fakeDelegate.nextDownloadError = "NETWORK_ERROR"
        var failureResult: Pair<Boolean, String?>? = null
        CoreVideo.download(
            url = "https://cdn.example.com/lesson_fail.mp4",
            onComplete = { success, error -> failureResult = success to error },
        )
        assertEquals(false to "NETWORK_ERROR", failureResult)

        fakeDelegate.nextDownloadError = null
        fakeDelegate.autoCompleteDownloads = false
        val pendingHandle =
            CoreVideo.download(
                url = "https://cdn.example.com/lesson_cancel.mp4",
                onComplete = { _, _ -> },
            )
        assertFalse(pendingHandle.isCompleted)
        assertFalse(pendingHandle.isCancelled)
        pendingHandle.cancel()
        assertTrue(pendingHandle.isCancelled)
        assertTrue(pendingHandle.isCompleted)
    }

    @Test
    fun testPinUnpinAndClearCacheIncludePinned() {
        val pinnedUrl = "https://cdn.example.com/offline_course.mp4"
        val lruUrl = "https://cdn.example.com/feed_clip.mp4"

        CoreVideo.preload(lruUrl, bytes = 4096L)
        var pinResult: Pair<Boolean, String?>? = null
        CoreVideo.pin(
            url = pinnedUrl,
            onComplete = { success, error -> pinResult = success to error },
        )

        assertEquals(true to null, pinResult)
        assertTrue(CoreVideo.isPinned(pinnedUrl))
        assertTrue(CoreVideo.isFullyCached(pinnedUrl))
        assertTrue(CoreVideo.isCached(pinnedUrl))

        CoreVideo.clearCache(includePinned = false)
        assertFalse(CoreVideo.isCached(lruUrl))
        assertTrue(CoreVideo.isPinned(pinnedUrl))
        assertTrue(CoreVideo.isFullyCached(pinnedUrl))

        assertTrue(CoreVideo.unpin(pinnedUrl))
        assertFalse(CoreVideo.isPinned(pinnedUrl))
        assertFalse(CoreVideo.unpin(pinnedUrl))

        CoreVideo.pin(url = pinnedUrl, onComplete = { _, _ -> })
        assertTrue(CoreVideo.isPinned(pinnedUrl))
        CoreVideo.clearCache(includePinned = true)
        assertFalse(CoreVideo.isPinned(pinnedUrl))
        assertEquals(true, fakeDelegate.lastClearIncludePinned)
    }

    @Test
    fun testRemoveCacheKeepsPinned() {
        val lruUrl = "https://cdn.example.com/feed_item.mp4"
        val pinnedUrl = "https://cdn.example.com/pinned_item.mp4"

        CoreVideo.download(url = lruUrl, onComplete = { _, _ -> })
        CoreVideo.pin(url = pinnedUrl, onComplete = { _, _ -> })
        assertTrue(CoreVideo.isFullyCached(lruUrl))
        assertTrue(CoreVideo.isPinned(pinnedUrl))

        CoreVideo.removeCache(lruUrl)
        assertFalse(CoreVideo.isFullyCached(lruUrl))
        assertFalse(CoreVideo.isCached(lruUrl))

        CoreVideo.removeCache(pinnedUrl)
        assertTrue(CoreVideo.isPinned(pinnedUrl))
        assertTrue(CoreVideo.isFullyCached(pinnedUrl))
    }
}
