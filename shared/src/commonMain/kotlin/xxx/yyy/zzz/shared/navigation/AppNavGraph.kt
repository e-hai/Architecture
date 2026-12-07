@file:Suppress("ktlint:standard:import-ordering")

package xxx.yyy.zzz.shared.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import androidx.savedstate.serialization.SavedStateConfiguration
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import xxx.yyy.zzz.core.navigation.NavKey
import xxx.yyy.zzz.core.navigation.Navigator
import xxx.yyy.zzz.core.navigation.toEntries
import xxx.yyy.zzz.core.ui.ErrorView
import xxx.yyy.zzz.shared.debug.DebugPanelBridge
// [FEATURE_IMPORTS_START]
// [FEATURE:home:START]
import xxx.yyy.zzz.feature.home.api.HomeNavKey
import xxx.yyy.zzz.feature.home.impl.navigation.homeEntry
// [FEATURE:home:END]
// [FEATURE:drama:START]
import xxx.yyy.zzz.feature.drama.api.DramaChartsNavKey
import xxx.yyy.zzz.feature.drama.api.DramaDetailNavKey
import xxx.yyy.zzz.feature.drama.api.DramaInfoNavKey
import xxx.yyy.zzz.feature.drama.api.DramaNavKey
import xxx.yyy.zzz.feature.drama.api.DramaSearchNavKey
import xxx.yyy.zzz.feature.drama.api.FeedNavKey
import xxx.yyy.zzz.feature.drama.api.MineNavKey
import xxx.yyy.zzz.feature.drama.api.MineSectionNavKey
import xxx.yyy.zzz.feature.drama.api.TheaterNavKey
import xxx.yyy.zzz.feature.drama.impl.navigation.dramaEntry
// [FEATURE:drama:END]
// [FEATURE_IMPORTS_END]

// [START_ROUTE_START]

/** 默认应用起始根路由（推荐 Tab） */
val defaultStartKey: NavKey = FeedNavKey

/** 默认顶级导航 3 Tab 根路由集合（推荐、剧场、我的） */
val defaultTopLevelKeys: ImmutableSet<NavKey> =
    persistentSetOf(
        FeedNavKey,
        TheaterNavKey,
        MineNavKey,
    )
// [START_ROUTE_END]

/**
 * Navigation 3 跨平台返回栈多态序列化配置。
 * KMP 非 JVM 平台无法通过反射发现 [NavKey] 子类型，需在此显式注册。
 */
val appSavedStateConfiguration: SavedStateConfiguration =
    SavedStateConfiguration {
        serializersModule =
            SerializersModule {
                polymorphic(NavKey::class) {
                    // [FEATURE_NAV_SERIALIZERS_START]
                    // [FEATURE:home:START]
                    subclass(HomeNavKey::class, HomeNavKey.serializer())
                    // [FEATURE:home:END]
                    // [FEATURE:drama:START]
                    subclass(FeedNavKey::class, FeedNavKey.serializer())
                    subclass(TheaterNavKey::class, TheaterNavKey.serializer())
                    subclass(MineNavKey::class, MineNavKey.serializer())
                    subclass(DramaDetailNavKey::class, DramaDetailNavKey.serializer())
                    subclass(DramaInfoNavKey::class, DramaInfoNavKey.serializer())
                    subclass(DramaSearchNavKey::class, DramaSearchNavKey.serializer())
                    subclass(DramaChartsNavKey::class, DramaChartsNavKey.serializer())
                    subclass(MineSectionNavKey::class, MineSectionNavKey.serializer())
                    subclass(DramaNavKey::class, DramaNavKey.serializer())
                    // [FEATURE:drama:END]
                    // [FEATURE_NAV_SERIALIZERS_END]
                    with(DebugPanelBridge) {
                        registerDebugNavKey()
                    }
                }
            }
    }

/**
 * 跨平台 Navigation 3 路由分发容器。
 */
@Composable
fun AppNavGraph(
    navigator: Navigator,
    modifier: Modifier = Modifier,
    isPlaybackAllowed: Boolean = true,
) {
    val provider =
        remember(navigator, isPlaybackAllowed) {
            entryProvider<NavKey>(
                fallback = { unknownKey ->
                    NavEntry(unknownKey) {
                        ErrorView(
                            message = "未知页面路由: $unknownKey",
                            retryText = "返回首页",
                            onRetry = { navigator.navigate(defaultStartKey) },
                        )
                    }
                },
            ) {
                // [FEATURE_NAV_CASES_START]
                // [FEATURE:home:START]
                homeEntry(
                    onNavigateToDrama = { navigator.navigate(FeedNavKey) },
                    onNavigateToDebug = DebugPanelBridge.createNavigateAction(navigator),
                )
                // [FEATURE:home:END]
                // [FEATURE:drama:START]
                dramaEntry(
                    navigator = navigator,
                    isPlaybackAllowed = isPlaybackAllowed,
                )
                // [FEATURE:drama:END]
                // [FEATURE_NAV_CASES_END]

                with(DebugPanelBridge) {
                    registerDebugEntry(navigator)
                }
            }
        }

    NavDisplay(
        entries = navigator.state.toEntries(provider),
        onBack = { navigator.goBack() },
        modifier = modifier,
    )
}
