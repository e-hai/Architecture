package xxx.yyy.zzz.feature.home.impl.navigation

import androidx.navigation3.runtime.EntryProviderScope
import xxx.yyy.zzz.core.navigation.NavKey
import xxx.yyy.zzz.feature.home.api.HomeNavKey
import xxx.yyy.zzz.feature.home.impl.HomeScreen

/**
 * 将首页（Home）业务页面注册至 Navigation 3 [EntryProviderScope]。
 *
 * @param onNavigateToDebug 可选的调试控制台跳转回调（Prod 裁剪态传入 null）
 */
fun EntryProviderScope<NavKey>.homeEntry(
    onNavigateToDrama: (() -> Unit)? = null,
    onNavigateToDebug: (() -> Unit)? = null,
) {
    entry<HomeNavKey> {
        HomeScreen(
            onNavigateToDrama = onNavigateToDrama,
            onNavigateToDebug = onNavigateToDebug,
        )
    }
}
