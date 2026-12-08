package xxx.yyy.zzz.core.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

private class FakePlatformShareBridge(
    var shareAvailable: Boolean = true,
    var clipboardAvailable: Boolean = true,
    var forceReadBackMismatch: Boolean = false,
) : PlatformShareBridge {
    private var storedText: String? = null
    var lastClipboardLabel: String? = null
    var lastShareTitle: String? = null

    fun readClipboardSnapshot(): String? = storedText

    override fun copyTextToClipboard(
        label: String,
        text: String,
    ): PlatformClipboardResult =
        when {
            text.isBlank() -> {
                PlatformClipboardResult.Failure("复制内容为空，未写入系统剪贴板")
            }

            !clipboardAvailable -> {
                PlatformClipboardResult.Failure("系统剪贴板服务不可用")
            }

            else -> {
                lastClipboardLabel = label
                storedText = text
                val readBack = if (forceReadBackMismatch) "tampered" else storedText
                if (readBack == text) {
                    PlatformClipboardResult.Success
                } else {
                    PlatformClipboardResult.Failure("剪贴板回读内容不一致")
                }
            }
        }

    override fun shareText(
        title: String,
        text: String,
    ): PlatformShareResult =
        when {
            text.isBlank() -> {
                PlatformShareResult.Unavailable("分享内容为空，无法发起系统分享")
            }

            shareAvailable -> {
                lastShareTitle = title
                PlatformShareResult.Launched
            }

            else -> {
                lastShareTitle = title
                when (val fallback = copyTextToClipboard(label = title, text = text)) {
                    is PlatformClipboardResult.Success -> {
                        PlatformShareResult.FallbackCopied("系统分享不可用，已自动复制文本")
                    }

                    is PlatformClipboardResult.Failure -> {
                        PlatformShareResult.Unavailable("系统分享不可用（且降级复制失败：${fallback.reason}）")
                    }
                }
            }
        }
}

/**
 * [PlatformShareBridge] 跨平台契约单元测试。
 * 覆盖剪贴板写入与回读校验，以及系统分享的「正常调起 / 降级复制 / 明确不可用」三种确定性状态。
 */
class PlatformShareBridgeContractTest {
    @Test
    fun testCopyTextToClipboardVerifiesReadBackAndRejectsBlankOrMismatch() {
        val bridge = FakePlatformShareBridge()
        val ok = bridge.copyTextToClipboard(label = "分享链接", text = "https://example.com/item/1")
        assertEquals(PlatformClipboardResult.Success, ok)
        assertEquals("https://example.com/item/1", bridge.readClipboardSnapshot())
        assertEquals("分享链接", bridge.lastClipboardLabel)

        val blankFailure = bridge.copyTextToClipboard(label = "空内容", text = "   ")
        assertIs<PlatformClipboardResult.Failure>(blankFailure)

        bridge.forceReadBackMismatch = true
        val mismatchFailure = bridge.copyTextToClipboard(label = "校验失败", text = "hello")
        assertIs<PlatformClipboardResult.Failure>(mismatchFailure)
    }

    @Test
    fun testShareTextLaunchedWhenSystemSheetAvailable() {
        val bridge = FakePlatformShareBridge(shareAvailable = true, clipboardAvailable = true)
        val result = bridge.shareText(title = "推荐条目", text = "推荐内容 https://example.com/1")
        assertEquals(PlatformShareResult.Launched, result)
        assertEquals("推荐条目", bridge.lastShareTitle)
    }

    @Test
    fun testShareTextFallsBackToClipboardWithConsistentReadBackWhenSheetUnavailable() {
        val bridge = FakePlatformShareBridge(shareAvailable = false, clipboardAvailable = true)
        val sharedPayload = "分享正文 https://example.com/item/42"
        val result = bridge.shareText(title = "分享", text = sharedPayload)

        assertIs<PlatformShareResult.FallbackCopied>(result)
        assertEquals(sharedPayload, bridge.readClipboardSnapshot())
    }

    @Test
    fun testShareTextReturnsExplicitUnavailableWhenBothShareAndClipboardFail() {
        val bridge = FakePlatformShareBridge(shareAvailable = false, clipboardAvailable = false)
        val result = bridge.shareText(title = "分享", text = "https://example.com/item/99")

        val unavailable = assertIs<PlatformShareResult.Unavailable>(result)
        assertEquals(null, bridge.readClipboardSnapshot())
        assertEquals("系统分享不可用（且降级复制失败：系统剪贴板服务不可用）", unavailable.reason)

        val blankResult = FakePlatformShareBridge(shareAvailable = true).shareText(title = "分享", text = "")
        assertIs<PlatformShareResult.Unavailable>(blankResult)
    }
}
