package xxx.yyy.zzz.feature.debug.impl

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import androidx.savedstate.serialization.SavedStateConfiguration
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import org.koin.compose.KoinIsolatedContext
import org.koin.core.KoinApplication
import org.koin.core.qualifier.named
import org.koin.dsl.bind
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import xxx.yyy.zzz.core.log.CoreLog
import xxx.yyy.zzz.core.log.DefaultLogDelegate
import xxx.yyy.zzz.core.log.FakeLogDelegate
import xxx.yyy.zzz.core.model.AppConfig
import xxx.yyy.zzz.core.model.AppEnvironment
import xxx.yyy.zzz.core.navigation.NavKey
import xxx.yyy.zzz.core.navigation.Navigator
import xxx.yyy.zzz.core.navigation.rememberNavigationState
import xxx.yyy.zzz.core.navigation.toEntries
import xxx.yyy.zzz.core.ui.MyProjectTheme
import xxx.yyy.zzz.core.ui.PlatformClipboardResult
import xxx.yyy.zzz.core.ui.PlatformShareBridge
import xxx.yyy.zzz.core.ui.PlatformShareResult
import xxx.yyy.zzz.feature.debug.api.DebugNavKey
import xxx.yyy.zzz.feature.debug.api.DebugPickerNavKey
import xxx.yyy.zzz.feature.debug.api.DebugSection
import xxx.yyy.zzz.feature.debug.impl.navigation.debugEntry
import xxx.yyy.zzz.feature.debug.impl.sections.ShareBridgeDebugSection
import xxx.yyy.zzz.feature.debug.impl.sections.ShareBridgeSampleContent
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

private class DebugTestViewModelStoreOwner : ViewModelStoreOwner {
    override val viewModelStore: ViewModelStore = ViewModelStore()
}

private class FakeDebugShareBridge(
    var nextClipboardResult: PlatformClipboardResult = PlatformClipboardResult.Success,
    var nextShareResult: PlatformShareResult = PlatformShareResult.Launched,
) : PlatformShareBridge {
    var copiedText: String? = null
    var sharedText: String? = null

    override fun copyTextToClipboard(
        label: String,
        text: String,
    ): PlatformClipboardResult =
        if (text.isBlank()) {
            PlatformClipboardResult.Failure("复制内容为空，未写入系统剪贴板")
        } else {
            copiedText = text
            nextClipboardResult
        }

    override fun shareText(
        title: String,
        text: String,
    ): PlatformShareResult =
        if (text.isBlank()) {
            PlatformShareResult.Unavailable("分享内容为空，无法发起系统分享")
        } else {
            sharedText = text
            nextShareResult
        }
}

private val debugSampleSavedStateConfiguration =
    SavedStateConfiguration {
        serializersModule =
            SerializersModule {
                polymorphic(NavKey::class) {
                    subclass(DebugNavKey::class, DebugNavKey.serializer())
                    subclass(DebugPickerNavKey::class, DebugPickerNavKey.serializer())
                }
            }
    }

/**
 * 跨端通用能力消费示例 UI 集成测试：
 * 1. 验证 M-01 从 `DebugNavKey` 带参跳转至 `DebugPickerNavKey` 后选择条目返回并回显结果；
 * 2. 验证 M-02 剪贴板写入回读、系统分享调起、降级与空文本可见错误。
 */
@OptIn(ExperimentalTestApi::class)
class CoreCapabilitiesDebugUiTest : PlatformComposeUiTest() {
    private val fakeLog = FakeLogDelegate()
    private var isolatedKoinApp: KoinApplication? = null

    @BeforeTest
    fun setUp() {
        CoreLog.install(fakeLog)
    }

    @AfterTest
    fun tearDown() {
        isolatedKoinApp?.close()
        isolatedKoinApp = null
        fakeLog.clear()
        CoreLog.install(DefaultLogDelegate)
    }

    @Test
    fun testDebugNavResultRoundtripThroughRealNavDisplay() =
        runComposeUiTest {
            val koinApp =
                koinApplication {
                    modules(
                        module {
                            single { AppConfig(env = AppEnvironment.DEV, isDebug = true) }
                            single(named("share_bridge")) { ShareBridgeDebugSection() } bind DebugSection::class
                        },
                    )
                }.also { isolatedKoinApp = it }
            setContent {
                val currentOwner = LocalViewModelStoreOwner.current
                val fallbackOwner = remember { DebugTestViewModelStoreOwner() }
                DisposableEffect(fallbackOwner) {
                    onDispose { fallbackOwner.viewModelStore.clear() }
                }
                val dispatcherOwner = rememberNavigationEventDispatcherOwner(parent = null)
                KoinIsolatedContext(context = koinApp) {
                    CompositionLocalProvider(
                        LocalViewModelStoreOwner provides (currentOwner ?: fallbackOwner),
                        LocalNavigationEventDispatcherOwner provides dispatcherOwner,
                    ) {
                        MyProjectTheme {
                            val navState =
                                rememberNavigationState(
                                    startKey = DebugNavKey,
                                    topLevelKeys = persistentSetOf(DebugNavKey),
                                    savedStateConfiguration = debugSampleSavedStateConfiguration,
                                )
                            val navigator = remember(navState) { Navigator(navState) }
                            val provider =
                                remember(navigator) {
                                    entryProvider<NavKey> {
                                        debugEntry(navigator)
                                    }
                                }
                            NavDisplay(
                                entries = navState.toEntries(provider),
                                onBack = { navigator.goBack() },
                            )
                        }
                    }
                }
            }

            onNodeWithTag("debug_lazy_list").performScrollToNode(hasTestTag("debug_open_picker_button"))
            onNodeWithText("返回结果回显: 尚未跳转选择").assertIsDisplayed()
            onNodeWithTag("debug_open_picker_button").performClick()

            onNodeWithTag("debug_picker_screen").assertIsDisplayed()
            onNodeWithText("收到上级页面参数：requestTag=debug_sample_req_01").assertIsDisplayed()
            onNodeWithTag("debug_picker_option_a").performClick()

            onNodeWithTag("debug_lazy_list").performScrollToNode(hasTestTag("debug_nav_result_status"))
            onNodeWithText("返回结果回显: 入参=debug_sample_req_01 -> 回传=选项 A：标准路由通道 (Standard)")
                .assertIsDisplayed()
        }

    @Test
    fun testShareBridgeSampleDisplaysReadBackShareAndVisibleErrors() =
        runComposeUiTest {
            val fakeBridge = FakeDebugShareBridge()
            setContent {
                MyProjectTheme {
                    ShareBridgeSampleContent(
                        shareBridge = fakeBridge,
                        emitLog = { _, _, _ -> },
                    )
                }
            }

            onNodeWithTag("debug_clipboard_copy_button").performClick()
            assertEquals("ArchTemplate-Clip-1", fakeBridge.copiedText)
            onNodeWithText("剪贴板写入并回读一致: ArchTemplate-Clip-1").assertIsDisplayed()

            onNodeWithTag("debug_system_share_button").performClick()
            onNodeWithText("系统分享已调起: KMP Architecture Template 跨平台系统分享联调文本 (M-02)")
                .assertIsDisplayed()

            onNodeWithTag("debug_share_error_button").performClick()
            onNodeWithText("剪贴板失败可见: 复制内容为空，未写入系统剪贴板").assertIsDisplayed()
            onNodeWithText("系统分享失败可见: 分享内容为空，无法发起系统分享").assertIsDisplayed()
        }
}
