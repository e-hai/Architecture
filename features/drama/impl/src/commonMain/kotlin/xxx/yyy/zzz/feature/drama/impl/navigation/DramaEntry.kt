package xxx.yyy.zzz.feature.drama.impl.navigation

import androidx.navigation3.runtime.EntryProviderScope
import xxx.yyy.zzz.core.log.CoreLog
import xxx.yyy.zzz.core.log.LogTags
import xxx.yyy.zzz.core.navigation.NavKey
import xxx.yyy.zzz.core.navigation.Navigator
import xxx.yyy.zzz.feature.drama.api.DramaNavKey
import xxx.yyy.zzz.feature.drama.impl.DramaFeedScreen

/**
 * 将短剧竖滑 Feed 页面注册至 Navigation 3 [EntryProviderScope]。
 *
 * @param navigator 跨平台导航控制器
 */
fun EntryProviderScope<NavKey>.dramaEntry(navigator: Navigator) {
    entry<DramaNavKey> {
        DramaFeedScreen(
            onBack = {
                CoreLog.d(LogTags.NAV, "Go back from DramaFeed")
                navigator.goBack()
            },
        )
    }
}
