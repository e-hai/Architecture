package xxx.yyy.zzz.feature.drama.impl.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.navigation3.runtime.EntryProviderScope
import xxx.yyy.zzz.core.log.CoreLog
import xxx.yyy.zzz.core.log.LogTags
import xxx.yyy.zzz.core.navigation.NavKey
import xxx.yyy.zzz.core.navigation.NavResultEffect
import xxx.yyy.zzz.core.navigation.Navigator
import xxx.yyy.zzz.feature.drama.api.DramaDetailNavKey
import xxx.yyy.zzz.feature.drama.api.DramaNavKey
import xxx.yyy.zzz.feature.drama.api.DramaSettingsResult
import xxx.yyy.zzz.feature.drama.api.DramaSettingsResultKey
import xxx.yyy.zzz.feature.drama.api.FeedNavKey
import xxx.yyy.zzz.feature.drama.api.MineNavKey
import xxx.yyy.zzz.feature.drama.api.MineSectionNavKey
import xxx.yyy.zzz.feature.drama.api.TheaterNavKey
import xxx.yyy.zzz.feature.drama.impl.DramaFeedScreen
import xxx.yyy.zzz.feature.drama.impl.MineScreen
import xxx.yyy.zzz.feature.drama.impl.MineSectionScreen
import xxx.yyy.zzz.feature.drama.impl.TheaterScreen

/**
 * 将短剧 3 Tab 页面（推荐、剧场、我的）及压栈播放/二级详情页注册至 Navigation 3 [EntryProviderScope]。
 *
 * @param navigator 跨平台导航控制器
 * @param isPlaybackAllowed 顶层无全屏浮层遮挡时为 true
 */
fun EntryProviderScope<NavKey>.dramaEntry(
    navigator: Navigator,
    isPlaybackAllowed: Boolean = true,
) {
    registerFeedAndTheaterEntries(navigator = navigator, isPlaybackAllowed = isPlaybackAllowed)
    registerMineEntries(navigator = navigator)

    entry<DramaNavKey> {
        DramaFeedScreen(
            onBack = {
                CoreLog.d(LogTags.NAV, "Go back from DramaFeed")
                navigator.goBack()
            },
            isPlaybackAllowed = isPlaybackAllowed,
        )
    }
}

private fun EntryProviderScope<NavKey>.registerFeedAndTheaterEntries(
    navigator: Navigator,
    isPlaybackAllowed: Boolean,
) {
    entry<FeedNavKey> {
        DramaFeedScreen(
            onBack = { navigator.goBack() },
            showBackButton = false,
            instanceKeyPrefix = "feed",
            isPlaybackAllowed = isPlaybackAllowed,
        )
    }

    entry<TheaterNavKey> {
        TheaterScreen(
            onEpisodeClick = { index ->
                CoreLog.d(LogTags.NAV, "Navigate from Theater to DramaDetail index=$index")
                navigator.navigate(DramaDetailNavKey(initialEpisodeIndex = index))
            },
        )
    }

    entry<DramaDetailNavKey> { detailKey ->
        DramaFeedScreen(
            onBack = {
                CoreLog.d(LogTags.NAV, "Go back from DramaDetail index=${detailKey.initialEpisodeIndex}")
                navigator.goBack()
            },
            initialEpisodeIndex = detailKey.initialEpisodeIndex,
            showBackButton = true,
            instanceKeyPrefix = "detail_${detailKey.initialEpisodeIndex}",
            isPlaybackAllowed = isPlaybackAllowed,
        )
    }
}

private fun EntryProviderScope<NavKey>.registerMineEntries(navigator: Navigator) {
    registerMineRootEntry(navigator)
    registerMineSectionEntry(navigator)
}

private fun EntryProviderScope<NavKey>.registerMineRootEntry(navigator: Navigator) {
    entry<MineNavKey> { mineKey ->
        var appliedQuality by rememberSaveable { mutableStateOf<String?>(null) }
        var appliedWifiOnly by rememberSaveable { mutableStateOf(true) }
        var settingsResultCount by rememberSaveable { mutableIntStateOf(0) }
        val appliedSettings =
            appliedQuality?.let { quality ->
                DramaSettingsResult(preferredQuality = quality, wifiOnlyPreload = appliedWifiOnly)
            }

        NavResultEffect(
            navigator = navigator,
            ownerKey = mineKey,
            resultKey = DramaSettingsResultKey,
        ) { result ->
            appliedQuality = result.preferredQuality
            appliedWifiOnly = result.wifiOnlyPreload
            settingsResultCount += 1
            CoreLog.i(
                LogTags.NAV,
                "Mine received settings result: quality=${result.preferredQuality}, " +
                    "wifiOnly=${result.wifiOnlyPreload}, count=$settingsResultCount",
            )
        }
        MineScreen(
            appliedSettings = appliedSettings,
            settingsResultCount = settingsResultCount,
            onOpenSection = { section ->
                CoreLog.d(LogTags.NAV, "Navigate from Mine to section=$section")
                navigator.navigate(MineSectionNavKey(section = section))
            },
            onOpenEpisode = { index ->
                CoreLog.d(LogTags.NAV, "Navigate from Mine history to DramaDetail index=$index")
                navigator.navigate(DramaDetailNavKey(initialEpisodeIndex = index))
            },
        )
    }
}

private fun EntryProviderScope<NavKey>.registerMineSectionEntry(navigator: Navigator) {
    entry<MineSectionNavKey> { sectionKey ->
        MineSectionScreen(
            section = sectionKey.section,
            initialSettings = null,
            onConfirmSettings = { result ->
                CoreLog.i(
                    LogTags.NAV,
                    "MineSettings confirm goBackWithResult: quality=${result.preferredQuality}, " +
                        "wifiOnly=${result.wifiOnlyPreload}",
                )
                navigator.goBackWithResult(DramaSettingsResultKey, result)
            },
            onStageSettings = { result ->
                CoreLog.i(
                    LogTags.NAV,
                    "MineSettings stage setResult: quality=${result.preferredQuality}, " +
                        "wifiOnly=${result.wifiOnlyPreload}",
                )
                navigator.setResult(DramaSettingsResultKey, result)
            },
            onBack = { navigator.goBack() },
            onOpenEpisode = { index ->
                navigator.navigate(DramaDetailNavKey(initialEpisodeIndex = index))
            },
        )
    }
}
