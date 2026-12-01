package xxx.yyy.zzz.feature.debug.impl.navigation

import androidx.navigation3.runtime.EntryProviderScope
import xxx.yyy.zzz.core.log.CoreLog
import xxx.yyy.zzz.core.log.LogTags
import xxx.yyy.zzz.core.navigation.NavKey
import xxx.yyy.zzz.core.navigation.Navigator
import xxx.yyy.zzz.feature.debug.api.DebugNavKey
import xxx.yyy.zzz.feature.debug.impl.DebugScreen

/**
 * 将开发者调试控制台页面注册至 Navigation 3 [EntryProviderScope]。
 *
 * @param navigator 跨平台导航控制器，用于响应顶部返回操作
 */
fun EntryProviderScope<NavKey>.debugEntry(navigator: Navigator) {
    entry<DebugNavKey> {
        DebugScreen(
            onBack = {
                CoreLog.d(LogTags.NAV, "Go back from Debug")
                navigator.goBack()
            },
        )
    }
}
