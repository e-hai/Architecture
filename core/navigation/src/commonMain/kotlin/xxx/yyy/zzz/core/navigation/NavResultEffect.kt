package xxx.yyy.zzz.core.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState

/**
 * 在指定页面 [ownerKey] 真正回到当前返回栈顶时，一次性消费 [resultKey] 对应的返回数据。
 *
 * 通过判断 `currentKey == ownerKey` 避免预测性返回或退栈动画期间误提前消费；
 * 消费后结果立即从 [NavResultStore] 移除，确保后续重组与屏幕旋转不会重复触发 [onResult]。
 *
 * @param navigator 跨平台导航控制器
 * @param ownerKey 注册监听的接收方页面路由键
 * @param resultKey 约定的强类型返回结果契约键
 * @param onResult 收到返回载荷后的业务回调
 */
@Composable
fun <T : Any> NavResultEffect(
    navigator: Navigator,
    ownerKey: NavKey,
    resultKey: NavResultKey<T>,
    onResult: (T) -> Unit,
) {
    val latestOnResult by rememberUpdatedState(onResult)
    val isTopEntry = navigator.state.currentKey == ownerKey
    val hasPendingResult = navigator.hasResult(resultKey)

    LaunchedEffect(isTopEntry, hasPendingResult, ownerKey, resultKey.id) {
        if (isTopEntry && hasPendingResult) {
            navigator.consumeResult(resultKey)?.let(latestOnResult)
        }
    }
}
