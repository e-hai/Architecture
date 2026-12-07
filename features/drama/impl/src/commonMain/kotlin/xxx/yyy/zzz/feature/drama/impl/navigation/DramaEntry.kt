package xxx.yyy.zzz.feature.drama.impl.navigation

import androidx.navigation3.runtime.EntryProviderScope
import xxx.yyy.zzz.core.log.CoreLog
import xxx.yyy.zzz.core.log.LogTags
import xxx.yyy.zzz.core.navigation.NavKey
import xxx.yyy.zzz.core.navigation.Navigator
import xxx.yyy.zzz.feature.drama.api.DEFAULT_DRAMA_ID
import xxx.yyy.zzz.feature.drama.api.DramaChartsNavKey
import xxx.yyy.zzz.feature.drama.api.DramaDetailNavKey
import xxx.yyy.zzz.feature.drama.api.DramaInfoNavKey
import xxx.yyy.zzz.feature.drama.api.DramaNavKey
import xxx.yyy.zzz.feature.drama.api.DramaSearchNavKey
import xxx.yyy.zzz.feature.drama.api.FeedNavKey
import xxx.yyy.zzz.feature.drama.api.MineNavKey
import xxx.yyy.zzz.feature.drama.api.MineSectionNavKey
import xxx.yyy.zzz.feature.drama.api.TheaterNavKey
import xxx.yyy.zzz.feature.drama.impl.DramaChartsScreen
import xxx.yyy.zzz.feature.drama.impl.DramaFeedScreen
import xxx.yyy.zzz.feature.drama.impl.DramaSampleCatalog
import xxx.yyy.zzz.feature.drama.impl.DramaSearchScreen
import xxx.yyy.zzz.feature.drama.impl.DramaSeriesDetailScreen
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
            onOpenDramaInfo = { dramaId ->
                CoreLog.d(LogTags.NAV, "Navigate from Feed to DramaInfo dramaId=$dramaId")
                navigator.navigate(DramaInfoNavKey(dramaId = dramaId))
            },
        )
    }

    entry<TheaterNavKey> {
        TheaterScreen(
            onEpisodeClick = { index ->
                val dramaId = DramaSampleCatalog.defaultEpisodes.getOrNull(index)?.dramaId ?: DEFAULT_DRAMA_ID
                CoreLog.d(LogTags.NAV, "Navigate from Theater to DramaInfo dramaId=$dramaId index=$index")
                navigator.navigate(DramaInfoNavKey(dramaId = dramaId))
            },
            onOpenSearch = {
                CoreLog.d(LogTags.NAV, "Navigate from Theater to DramaSearch")
                navigator.navigate(DramaSearchNavKey)
            },
            onOpenCharts = {
                CoreLog.d(LogTags.NAV, "Navigate from Theater to DramaCharts")
                navigator.navigate(DramaChartsNavKey)
            },
        )
    }

    entry<DramaChartsNavKey> {
        DramaChartsScreen(
            onBack = {
                CoreLog.d(LogTags.NAV, "Go back from DramaCharts")
                navigator.goBack()
            },
            onOpenDramaInfo = { dramaId ->
                CoreLog.d(LogTags.NAV, "Navigate from DramaCharts to DramaInfo dramaId=$dramaId")
                navigator.navigate(DramaInfoNavKey(dramaId = dramaId))
            },
        )
    }

    entry<DramaSearchNavKey> {
        DramaSearchScreen(
            onBack = {
                CoreLog.d(LogTags.NAV, "Go back from DramaSearch")
                navigator.goBack()
            },
            onOpenDramaInfo = { dramaId ->
                CoreLog.d(LogTags.NAV, "Navigate from DramaSearch to DramaInfo dramaId=$dramaId")
                navigator.navigate(DramaInfoNavKey(dramaId = dramaId))
            },
        )
    }

    registerDramaInfoAndPlaybackEntries(navigator = navigator, isPlaybackAllowed = isPlaybackAllowed)
}

private fun EntryProviderScope<NavKey>.registerDramaInfoAndPlaybackEntries(
    navigator: Navigator,
    isPlaybackAllowed: Boolean,
) {
    entry<DramaInfoNavKey> { infoKey ->
        DramaSeriesDetailScreen(
            dramaId = infoKey.dramaId,
            onBack = {
                CoreLog.d(LogTags.NAV, "Go back from DramaInfo dramaId=${infoKey.dramaId}")
                navigator.goBack()
            },
            onOpenEpisode = { index ->
                CoreLog.d(LogTags.NAV, "Navigate from DramaInfo to DramaDetail index=$index")
                navigator.navigate(DramaDetailNavKey(initialEpisodeIndex = index))
            },
            onOpenRelatedDrama = { relatedId ->
                CoreLog.d(LogTags.NAV, "Navigate from DramaInfo to related DramaInfo dramaId=$relatedId")
                navigator.navigate(DramaInfoNavKey(dramaId = relatedId))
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
            onOpenDramaInfo = { dramaId ->
                val targetKey = DramaInfoNavKey(dramaId = dramaId)
                val subStack = navigator.state.currentSubStack
                if (subStack.size >= 2 && subStack[subStack.lastIndex - 1] == targetKey) {
                    CoreLog.d(LogTags.NAV, "Pop back from DramaDetail to DramaInfo dramaId=$dramaId")
                    navigator.goBack()
                } else {
                    CoreLog.d(LogTags.NAV, "Navigate from DramaDetail to DramaInfo dramaId=$dramaId")
                    navigator.navigate(targetKey)
                }
            },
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
