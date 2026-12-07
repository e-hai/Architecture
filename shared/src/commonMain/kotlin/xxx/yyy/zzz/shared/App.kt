@file:Suppress("ktlint:standard:import-ordering")

package xxx.yyy.zzz.shared

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.mandatorySystemGestures
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
// [KIT:mmp:START]
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import xxx.yyy.zzz.core.log.CoreLog
import xxx.yyy.zzz.core.log.LogTags
import xxx.yyy.zzz.core.mmp.CoreMmp
import xxx.yyy.zzz.core.mmp.MmpDeepLink
import xxx.yyy.zzz.shared.debug.DebugPanelBridge
// [KIT:mmp:END]
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlinx.collections.immutable.ImmutableSet
import xxx.yyy.zzz.core.navigation.NavKey
import xxx.yyy.zzz.core.navigation.Navigator
import xxx.yyy.zzz.core.navigation.rememberNavigationState
import xxx.yyy.zzz.core.ui.DramaColors
import xxx.yyy.zzz.core.ui.MyProjectTheme
import xxx.yyy.zzz.core.ui.SystemBarsImmersiveEffect
import xxx.yyy.zzz.feature.drama.api.DramaChartsNavKey
import xxx.yyy.zzz.feature.drama.api.DramaDetailNavKey
import xxx.yyy.zzz.feature.drama.api.DramaInfoNavKey
import xxx.yyy.zzz.feature.drama.api.DramaNavKey
import xxx.yyy.zzz.feature.drama.api.DramaSearchNavKey
import xxx.yyy.zzz.feature.drama.api.FeedNavKey
import xxx.yyy.zzz.feature.drama.api.MineNavKey
import xxx.yyy.zzz.feature.drama.api.MineSectionNavKey
import xxx.yyy.zzz.feature.drama.api.TheaterNavKey
import xxx.yyy.zzz.feature.home.api.HomeNavKey
import xxx.yyy.zzz.shared.di.AppBootstrap
import xxx.yyy.zzz.shared.navigation.AppNavGraph
import xxx.yyy.zzz.shared.navigation.appSavedStateConfiguration
import xxx.yyy.zzz.shared.navigation.defaultStartKey
import xxx.yyy.zzz.shared.navigation.defaultTopLevelKeys
import xxx.yyy.zzz.shared.performance.StartupPerformanceTracker

private const val DARK_NAV_BAR_BG = 0xFF101014
private const val DARK_NAV_BAR_INDICATOR = 0xFF282832
private const val DARK_NAV_BAR_UNSELECTED_ALPHA = 0.65f

private data class DramaTabItem(
    val key: NavKey,
    val label: String,
    val iconGlyph: String,
    val testTag: String,
)

private val primaryTabs: List<DramaTabItem> =
    listOf(
        DramaTabItem(key = FeedNavKey, label = "推荐", iconGlyph = "▶", testTag = "tab_feed"),
        DramaTabItem(key = TheaterNavKey, label = "剧场", iconGlyph = "▦", testTag = "tab_theater"),
        DramaTabItem(key = MineNavKey, label = "我的", iconGlyph = "◎", testTag = "tab_mine"),
    )

/**
 * 跨平台应用 Compose 根入口视图。
 * 承载 3 Tab 底部导航骨架、`NavDisplay` 页面容器与最外层 Debug 悬浮球覆盖层。
 */
@Composable
fun App(
    modifier: Modifier = Modifier,
    startKey: NavKey = defaultStartKey,
    topLevelKeys: ImmutableSet<NavKey> = defaultTopLevelKeys,
    autoInitDeferredKits: Boolean = true,
) {
    if (autoInitDeferredKits) {
        LaunchedEffect(Unit) {
            AppBootstrap.doInitDeferredKits()
        }
    }
    LaunchedEffect(Unit) {
        StartupPerformanceTracker.markFirstFrameRendered()
    }
    var isDebugOverlayOpen by remember { mutableStateOf(false) }

    MyProjectTheme {
        val navState =
            rememberNavigationState(
                startKey = startKey,
                topLevelKeys = topLevelKeys,
                savedStateConfiguration = appSavedStateConfiguration,
            )
        val navigator = remember(navState) { Navigator(navState) }
        // [KIT:mmp:START]
        AppDeepLinkEffect(navigator = navigator)
        // [KIT:mmp:END]

        Box(modifier = modifier.fillMaxSize()) {
            AppMainScaffold(
                navigator = navigator,
                isPlaybackAllowed = !isDebugOverlayOpen,
            )

            DebugPanelBridge.DebugFloatingOverlay(
                onOverlayVisibilityChange = { visible -> isDebugOverlayOpen = visible },
            )
        }
    }
}

internal data class AppChromeStyle(
    val isDarkSurface: Boolean,
    val useDarkNavBar: Boolean,
    val isFullscreenPlayer: Boolean,
)

/**
 * 解析当前导航路由对应的壳层深浅色与沉浸态配置，确保剧场页、剧集详情页、「我的」及 4 个二级页统一采用深色语言且不波及播放页。
 */
internal fun resolveAppChromeStyle(
    currentKey: NavKey,
    currentTopLevelKey: NavKey,
): AppChromeStyle {
    val isDarkSurface =
        currentKey == MineNavKey ||
            currentKey is MineSectionNavKey ||
            currentKey == TheaterNavKey ||
            currentKey is DramaInfoNavKey ||
            currentKey == DramaSearchNavKey ||
            currentKey == DramaChartsNavKey
    val useDarkNavBar = currentTopLevelKey == FeedNavKey || isDarkSurface
    val isFullscreenPlayer =
        currentKey == FeedNavKey || currentKey is DramaDetailNavKey || currentKey == DramaNavKey
    return AppChromeStyle(
        isDarkSurface = isDarkSurface,
        useDarkNavBar = useDarkNavBar,
        isFullscreenPlayer = isFullscreenPlayer,
    )
}

@Composable
private fun AppMainScaffold(
    navigator: Navigator,
    isPlaybackAllowed: Boolean,
) {
    val currentKey = navigator.state.currentKey
    val showBottomBar =
        currentKey !is DramaDetailNavKey &&
            currentKey !is DramaInfoNavKey &&
            currentKey != DramaSearchNavKey &&
            currentKey != DramaChartsNavKey &&
            currentKey != DramaNavKey &&
            !DebugPanelBridge.isDebugKey(currentKey)
    val chromeStyle =
        resolveAppChromeStyle(
            currentKey = currentKey,
            currentTopLevelKey = navigator.state.currentTopLevelKey,
        )
    SystemBarsImmersiveEffect(
        isImmersive = isPlaybackAllowed && chromeStyle.isFullscreenPlayer,
        darkSystemBars = chromeStyle.isDarkSurface,
    )

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor =
            if (chromeStyle.isDarkSurface) {
                DramaColors.PanelSurface
            } else {
                MaterialTheme.colorScheme.background
            },
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            if (showBottomBar) {
                AppBottomNavigationBar(
                    currentTopLevelKey = navigator.state.currentTopLevelKey,
                    darkTheme = chromeStyle.useDarkNavBar,
                    onSelectTab = { tabKey -> navigator.navigate(tabKey) },
                )
            }
        },
    ) { innerPadding ->
        val contentModifier =
            when {
                currentKey is DramaDetailNavKey || currentKey == DramaNavKey -> {
                    Modifier.fillMaxSize()
                }

                currentKey == FeedNavKey -> {
                    Modifier.fillMaxSize().padding(bottom = innerPadding.calculateBottomPadding())
                }

                else -> {
                    Modifier.fillMaxSize().padding(innerPadding)
                }
            }

        AppNavGraph(
            navigator = navigator,
            modifier = contentModifier,
            isPlaybackAllowed = isPlaybackAllowed,
        )
    }
}

// [KIT:mmp:START]

@Composable
private fun AppDeepLinkEffect(navigator: Navigator) {
    val deepLinkScope = rememberCoroutineScope()
    DisposableEffect(navigator, deepLinkScope) {
        CoreMmp.setDeepLinkListener { deepLink ->
            CoreLog.i(
                LogTags.MMP,
                "收到 DeepLink 分发: value=${deepLink.deepLinkValue}, isDeferred=${deepLink.isDeferred}",
            )
            resolveDeepLinkNavKey(deepLink)?.let { targetKey ->
                deepLinkScope.launch {
                    navigator.navigate(targetKey)
                }
            }
        }
        onDispose {
            CoreMmp.setDeepLinkListener(null)
        }
    }
}
// [KIT:mmp:END]

@Composable
private fun AppBottomNavigationBar(
    currentTopLevelKey: NavKey,
    darkTheme: Boolean,
    onSelectTab: (NavKey) -> Unit,
) {
    val containerColor =
        if (darkTheme) Color(DARK_NAV_BAR_BG) else androidx.compose.material3.MaterialTheme.colorScheme.surface
    val safeBottomInsets =
        NavigationBarDefaults.windowInsets.union(
            WindowInsets.mandatorySystemGestures.only(WindowInsetsSides.Bottom),
        )
    NavigationBar(
        containerColor = containerColor,
        windowInsets = safeBottomInsets,
        modifier = Modifier.testTag("drama_bottom_nav_bar"),
    ) {
        primaryTabs.forEach { tab ->
            val selected = currentTopLevelKey == tab.key
            val itemColors =
                if (darkTheme) {
                    NavigationBarItemDefaults.colors(
                        selectedIconColor = Color.White,
                        selectedTextColor = Color.White,
                        indicatorColor = Color(DARK_NAV_BAR_INDICATOR),
                        unselectedIconColor = Color.White.copy(alpha = DARK_NAV_BAR_UNSELECTED_ALPHA),
                        unselectedTextColor = Color.White.copy(alpha = DARK_NAV_BAR_UNSELECTED_ALPHA),
                    )
                } else {
                    NavigationBarItemDefaults.colors()
                }
            NavigationBarItem(
                selected = selected,
                onClick = { onSelectTab(tab.key) },
                icon = {
                    Text(
                        text = tab.iconGlyph,
                        fontSize = 15.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    )
                },
                label = { Text(text = tab.label) },
                colors = itemColors,
                modifier = Modifier.testTag(tab.testTag),
            )
        }
    }
}

// [KIT:mmp:START]

/**
 * 从跨平台深度链接载荷中提取并归一化目标路由标识（优先读取 `route`/`target` 参数，其次解析 URI 路径）。
 */
internal fun extractDeepLinkRouteToken(deepLink: MmpDeepLink): String? {
    val rawTarget =
        deepLink.params["route"]?.takeIf { it.isNotBlank() }
            ?: deepLink.params["target"]?.takeIf { it.isNotBlank() }
            ?: deepLink.deepLinkValue?.takeIf { it.isNotBlank() }
            ?: return null

    val withoutQuery = rawTarget.substringBefore('?').substringBefore('#').trim()
    val withoutScheme =
        if ("://" in withoutQuery) {
            withoutQuery.substringAfter("://")
        } else {
            withoutQuery
        }
    return withoutScheme
        .trim('/')
        .substringAfterLast('/')
        .lowercase()
        .takeIf { it.isNotEmpty() }
}

/**
 * 将归因/深度链接载荷映射为跨平台导航路由 [NavKey]；未匹配已知路由时返回 null。
 */
internal fun resolveDeepLinkNavKey(deepLink: MmpDeepLink): NavKey? =
    when (extractDeepLinkRouteToken(deepLink)) {
        "home" -> HomeNavKey
        "feed", "drama" -> FeedNavKey
        "theater" -> TheaterNavKey
        "mine" -> MineNavKey
        "debug" -> DebugPanelBridge.debugKey
        else -> null
    }
// [KIT:mmp:END]
