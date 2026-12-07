package xxx.yyy.zzz.feature.drama.impl.navigation

import androidx.navigation3.runtime.EntryProviderScope
import xxx.yyy.zzz.core.log.CoreLog
import xxx.yyy.zzz.core.log.LogTags
import xxx.yyy.zzz.core.navigation.NavKey
import xxx.yyy.zzz.core.navigation.Navigator
import xxx.yyy.zzz.feature.drama.api.DramaDetailNavKey
import xxx.yyy.zzz.feature.drama.api.DramaNavKey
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
    entry<MineNavKey> {
        MineScreen(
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
            onBack = { navigator.goBack() },
            onOpenEpisode = { index ->
                navigator.navigate(DramaDetailNavKey(initialEpisodeIndex = index))
            },
        )
    }
}
