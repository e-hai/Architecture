package xxx.yyy.zzz.feature.drama.impl

import xxx.yyy.zzz.core.ui.PlatformClipboardResult
import xxx.yyy.zzz.core.ui.PlatformShareBridge
import xxx.yyy.zzz.core.ui.PlatformShareResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private class FakePlatformShareBridge(
    var nextClipboardResult: PlatformClipboardResult = PlatformClipboardResult.Success,
    var nextShareResult: PlatformShareResult = PlatformShareResult.Launched,
) : PlatformShareBridge {
    var lastClipboardLabel: String? = null
    var lastClipboardText: String? = null
    var lastShareTitle: String? = null
    var lastShareText: String? = null

    override fun copyTextToClipboard(
        label: String,
        text: String,
    ): PlatformClipboardResult {
        lastClipboardLabel = label
        lastClipboardText = text
        return nextClipboardResult
    }

    override fun shareText(
        title: String,
        text: String,
    ): PlatformShareResult {
        lastShareTitle = title
        lastShareText = text
        return nextShareResult
    }
}

class DramaShareTest {
    private val ep1 = DramaSampleCatalog.defaultEpisodes.first()

    @Test
    fun payloadIncludesRecognizableTitleEpisodeAndNonBlankLink() {
        val payload = buildDramaSharePayload(ep1)
        assertTrue(payload.url.startsWith("https://"))
        assertFalse(payload.url.contains("about:blank"))
        assertTrue(payload.url.contains(ep1.dramaId))
        assertTrue(payload.url.contains(ep1.id))
        assertTrue(payload.clipboardText.contains(ep1.dramaTitle))
        assertTrue(payload.clipboardText.contains(payload.url))
        assertTrue(payload.shareText.contains(ep1.dramaTitle))
        assertTrue(payload.shareText.contains(payload.url))
    }

    @Test
    fun copyFeedbackReflectsRealClipboardResultWithoutFakeSuccess() {
        val bridge = FakePlatformShareBridge(nextClipboardResult = PlatformClipboardResult.Failure("剪贴板被系统拒绝"))
        val failed = performCopyDramaLink(ep1, bridge)
        assertFalse(failed.copiedToClipboard)
        assertTrue(failed.isErrorFeedback)
        assertTrue(failed.feedbackMessage.orEmpty().contains("复制失败"))

        bridge.nextClipboardResult = PlatformClipboardResult.Success
        val succeeded = performCopyDramaLink(ep1, bridge, failed)
        assertTrue(succeeded.copiedToClipboard)
        assertFalse(succeeded.isErrorFeedback)
        assertEquals(buildDramaSharePayload(ep1).clipboardText, bridge.lastClipboardText)
    }

    @Test
    fun shareToFriendsHandlesLaunchedFallbackAndUnavailable() {
        val launchedBridge = FakePlatformShareBridge(nextShareResult = PlatformShareResult.Launched)
        val launched = performShareDramaToFriends(ep1, launchedBridge)
        assertTrue(launched.systemShareLaunched)
        assertFalse(launched.isErrorFeedback)
        assertEquals(buildDramaSharePayload(ep1).shareText, launchedBridge.lastShareText)

        val fallbackBridge =
            FakePlatformShareBridge(
                nextShareResult = PlatformShareResult.FallbackCopied("无系统分享面板，已自动复制"),
            )
        val fallback = performShareDramaToFriends(ep1, fallbackBridge)
        assertFalse(fallback.systemShareLaunched)
        assertTrue(fallback.copiedToClipboard)
        assertFalse(fallback.isErrorFeedback)
        assertTrue(fallback.feedbackMessage.orEmpty().contains("已自动复制"))

        val unavailableBridge =
            FakePlatformShareBridge(
                nextShareResult = PlatformShareResult.Unavailable("系统分享不可用"),
            )
        val unavailable = performShareDramaToFriends(ep1, unavailableBridge)
        assertFalse(unavailable.systemShareLaunched)
        assertTrue(unavailable.isErrorFeedback)
        assertTrue(unavailable.feedbackMessage.orEmpty().contains("不可用"))
    }
}
