package xxx.yyy.zzz.shared.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import androidx.savedstate.serialization.SavedStateConfiguration
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import xxx.yyy.zzz.core.navigation.NavKey
import xxx.yyy.zzz.core.navigation.Navigator
import xxx.yyy.zzz.core.navigation.rememberNavigationState
import xxx.yyy.zzz.core.navigation.toEntries
import xxx.yyy.zzz.core.ui.MyProjectTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@Serializable
private data object UiRootRoute : NavKey

@Serializable
private data class UiDetailRoute(
    val id: String,
) : NavKey

private class TestViewModelStoreOwner : ViewModelStoreOwner {
    override val viewModelStore: ViewModelStore = ViewModelStore()
}

private class TrackingDetailViewModel(
    private val onClearedCallback: () -> Unit,
) : ViewModel() {
    override fun onCleared() {
        onClearedCallback()
        super.onCleared()
    }
}

private val testNavSavedStateConfiguration =
    SavedStateConfiguration {
        serializersModule =
            SerializersModule {
                polymorphic(NavKey::class) {
                    subclass(UiRootRoute::class, UiRootRoute.serializer())
                    subclass(UiDetailRoute::class, UiDetailRoute.serializer())
                }
            }
    }

/**
 * 跨平台 Navigation 3 UI 集成测试（验证页面切换、页面级 ViewModel 销毁时机及返回栈 UI 状态保留）。
 */
@OptIn(ExperimentalTestApi::class)
class Navigation3UiTest : PlatformComposeUiTest() {
    @Composable
    private fun WithFallbackViewModelStoreOwner(content: @Composable () -> Unit) {
        val currentOwner = LocalViewModelStoreOwner.current
        val fallbackOwner = remember { TestViewModelStoreOwner() }
        DisposableEffect(fallbackOwner) {
            onDispose {
                fallbackOwner.viewModelStore.clear()
            }
        }
        val effectiveOwner = currentOwner ?: fallbackOwner
        val navigationEventDispatcherOwner = rememberNavigationEventDispatcherOwner(parent = null)
        CompositionLocalProvider(
            LocalViewModelStoreOwner provides effectiveOwner,
            LocalNavigationEventDispatcherOwner provides navigationEventDispatcherOwner,
        ) {
            MyProjectTheme(content = content)
        }
    }

    @Composable
    private fun SaveableNavigationHost(deepLinkKey: NavKey? = null) {
        val navState =
            rememberNavigationState(
                startKey = UiRootRoute,
                topLevelKeys = persistentSetOf(UiRootRoute),
                savedStateConfiguration = testNavSavedStateConfiguration,
                deepLinkKey = deepLinkKey,
            )
        val navigator = remember(navState) { Navigator(navState) }
        val provider =
            remember(navigator) {
                entryProvider<NavKey> {
                    entry<UiRootRoute> {
                        SaveableRootContent(
                            onNavigateToDetail = { navigator.navigate(UiDetailRoute(id = "42")) },
                        )
                    }
                    entry<UiDetailRoute> { detail ->
                        SaveableDetailContent(
                            id = detail.id,
                            onBack = { navigator.goBack() },
                        )
                    }
                }
            }

        NavDisplay(
            entries = navState.toEntries(provider),
            onBack = { navigator.goBack() },
        )
    }

    @Composable
    private fun SaveableRootContent(onNavigateToDetail: () -> Unit) {
        var count by rememberSaveable { mutableIntStateOf(0) }
        Column {
            Text(
                text = "RootCount:$count",
                modifier = Modifier.testTag("root_count_text"),
            )
            Button(
                onClick = { count += 1 },
                modifier = Modifier.testTag("root_increment_btn"),
            ) {
                Text("Inc")
            }
            Button(
                onClick = onNavigateToDetail,
                modifier = Modifier.testTag("go_detail_btn"),
            ) {
                Text("Detail")
            }
        }
    }

    @Composable
    private fun SaveableDetailContent(
        id: String,
        onBack: () -> Unit,
    ) {
        Column {
            Text(
                text = "Detail:$id",
                modifier = Modifier.testTag("detail_title"),
            )
            Button(
                onClick = onBack,
                modifier = Modifier.testTag("detail_back_btn"),
            ) {
                Text("Back")
            }
        }
    }

    @Test
    fun testNavigateAndBackRestoresSaveableUiState() =
        runComposeUiTest {
            setContent {
                WithFallbackViewModelStoreOwner {
                    SaveableNavigationHost()
                }
            }

            onNodeWithText("RootCount:0").assertIsDisplayed()
            onNodeWithTag("root_increment_btn").performClick()
            onNodeWithText("RootCount:1").assertIsDisplayed()

            onNodeWithTag("go_detail_btn").performClick()
            onNodeWithTag("detail_title").assertIsDisplayed()
            onNodeWithText("Detail:42").assertIsDisplayed()

            onNodeWithTag("detail_back_btn").performClick()
            onNodeWithText("RootCount:1").assertIsDisplayed()
        }

    @Test
    fun testViewModelIsClearedWhenNavEntryIsPopped() =
        runComposeUiTest {
            var clearedCount = 0
            lateinit var navigator: Navigator

            setContent {
                WithFallbackViewModelStoreOwner {
                    val navState =
                        rememberNavigationState(
                            startKey = UiRootRoute,
                            topLevelKeys = persistentSetOf(UiRootRoute),
                            savedStateConfiguration = testNavSavedStateConfiguration,
                        )
                    navigator = remember(navState) { Navigator(navState) }
                    val provider =
                        remember(navigator) {
                            entryProvider<NavKey> {
                                entry<UiRootRoute> {
                                    Button(
                                        onClick = { navigator.navigate(UiDetailRoute(id = "vm-1")) },
                                        modifier = Modifier.testTag("push_detail_btn"),
                                    ) {
                                        Text("OpenDetail")
                                    }
                                }
                                entry<UiDetailRoute> { detail ->
                                    viewModel {
                                        TrackingDetailViewModel {
                                            clearedCount += 1
                                        }
                                    }
                                    Text(
                                        text = "Tracked:${detail.id}",
                                        modifier = Modifier.testTag("tracked_detail_text"),
                                    )
                                }
                            }
                        }

                    NavDisplay(
                        entries = navState.toEntries(provider),
                        onBack = { navigator.goBack() },
                    )
                }
            }

            onNodeWithTag("push_detail_btn").performClick()
            onNodeWithText("Tracked:vm-1").assertIsDisplayed()
            assertEquals(0, clearedCount)

            runOnIdle { navigator.goBack() }
            waitForIdle()
            onNodeWithTag("push_detail_btn").assertIsDisplayed()
            assertEquals(1, clearedCount)
        }

    @Test
    fun testDeepLinkStartKeepsRootInBackStackForGoBack() =
        runComposeUiTest {
            setContent {
                WithFallbackViewModelStoreOwner {
                    SaveableNavigationHost(deepLinkKey = UiDetailRoute(id = "99"))
                }
            }

            onNodeWithTag("detail_title").assertIsDisplayed()
            onNodeWithText("Detail:99").assertIsDisplayed()

            onNodeWithTag("detail_back_btn").performClick()
            onNodeWithText("RootCount:0").assertIsDisplayed()
        }
}
