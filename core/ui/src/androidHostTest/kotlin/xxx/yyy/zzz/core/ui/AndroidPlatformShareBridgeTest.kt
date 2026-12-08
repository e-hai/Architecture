package xxx.yyy.zzz.core.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertIs

private const val ROBOLECTRIC_SDK = 34

/**
 * [PlatformShareBridge] Android 真实宿主实现单元测试（基于 Robolectric）。
 * 验证真实 `ClipboardManager` 写入回读、`ACTION_CHOOSER` 调起、降级复制与彻底不可用反馈。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [ROBOLECTRIC_SDK])
class AndroidPlatformShareBridgeTest {
    @Test
    fun testCopyTextToClipboardWritesAndVerifiesReadBack() {
        val appContext = RuntimeEnvironment.getApplication()
        val bridge = createAndroidPlatformShareBridge(appContext)
        val clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

        val result = bridge.copyTextToClipboard(label = "分享标题", text = "https://example.com/share/100")
        assertEquals(PlatformClipboardResult.Success, result)
        assertEquals(
            "https://example.com/share/100",
            clipboard.primaryClip
                ?.getItemAt(0)
                ?.coerceToText(appContext)
                ?.toString(),
        )

        val blankResult = bridge.copyTextToClipboard(label = "空白", text = "  ")
        assertIs<PlatformClipboardResult.Failure>(blankResult)
    }

    @Test
    fun testShareTextReturnsLaunchedWhenChooserResolves() {
        val appContext = RuntimeEnvironment.getApplication()
        val shadowPackageManager = shadowOf(appContext.packageManager)
        val chooserComponent = ComponentName(appContext.packageName, "xxx.yyy.zzz.core.ui.TestChooserActivity")
        val chooserFilter =
            IntentFilter(Intent.ACTION_CHOOSER).apply {
                addCategory(Intent.CATEGORY_DEFAULT)
            }
        shadowPackageManager.addActivityIfNotPresent(chooserComponent)
        shadowPackageManager.addIntentFilterForActivity(chooserComponent, chooserFilter)

        val bridge = createAndroidPlatformShareBridge(appContext)
        val result = bridge.shareText(title = "分享条目", text = "看看这个页面 https://example.com/200")

        assertEquals(PlatformShareResult.Launched, result)
        val startedIntent = shadowOf(appContext).nextStartedActivity
        assertEquals(Intent.ACTION_CHOOSER, startedIntent?.action)
    }

    @Test
    fun testShareTextFallsBackToClipboardAndMatchesReadBackWhenChooserUnavailable() {
        val appContext = RuntimeEnvironment.getApplication()
        val clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("seed", "initial"))

        val bridge = createAndroidPlatformShareBridge(appContext)
        val shareText = "降级复制验证文本 https://example.com/300"
        val result = bridge.shareText(title = "系统分享", text = shareText)

        assertIs<PlatformShareResult.FallbackCopied>(result)
        assertEquals(
            shareText,
            clipboard.primaryClip
                ?.getItemAt(0)
                ?.coerceToText(appContext)
                ?.toString(),
        )
    }

    @Test
    fun testShareTextReturnsUnavailableWhenChooserAndClipboardBothUnavailable() {
        val appContext = RuntimeEnvironment.getApplication()
        val noClipboardContext =
            object : ContextWrapper(appContext) {
                override fun getApplicationContext(): Context = this

                override fun getSystemService(name: String): Any? =
                    if (name == Context.CLIPBOARD_SERVICE) {
                        null
                    } else {
                        super.getSystemService(name)
                    }
            }

        val bridge = createAndroidPlatformShareBridge(noClipboardContext)
        val result = bridge.shareText(title = "系统分享", text = "https://example.com/400")
        assertIs<PlatformShareResult.Unavailable>(result)

        val blankResult = bridge.shareText(title = "空白分享", text = " ")
        assertIs<PlatformShareResult.Unavailable>(blankResult)
    }
}
