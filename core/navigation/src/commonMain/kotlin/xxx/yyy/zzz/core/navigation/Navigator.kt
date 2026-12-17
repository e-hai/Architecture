package xxx.yyy.zzz.core.navigation

import androidx.compose.runtime.Stable
import androidx.compose.runtime.snapshots.Snapshot

/**
 * 跨平台导航控制器，响应路由跳转、页面回退与返回结果传递。
 *
 * @property state 导航状态对象
 */
@Stable
class Navigator(
    val state: NavigationState,
) {
    /**
     * 跳转至指定页面。
     *
     * @param key 目标路由键
     */
    fun navigate(key: NavKey) {
        when (key) {
            state.currentTopLevelKey -> clearSubStack()
            in state.topLevelKeys -> goToTopLevel(key)
            else -> goToKey(key)
        }
    }

    /**
     * 清理当前及目标一级 Tab 的二级返回栈并直达指定一级根路由（默认返回应用起始根页）。
     *
     * @param targetKey 目标一级根路由键
     */
    fun popToTopLevelRoot(targetKey: NavKey = state.startKey) {
        clearSubStack()
        if (targetKey in state.topLevelKeys) {
            goToTopLevel(targetKey)
            clearSubStack()
        }
    }

    /**
     * 页面回退；已在应用根页时保持安全幂等。
     */
    fun goBack() {
        if (state.isAtRoot) return

        when {
            !state.isAtTopLevel -> state.currentSubStack.removeLastOrNull()
            state.topLevelStack.size > 1 -> state.topLevelStack.removeLastOrNull()
        }
    }

    /**
     * 在同一个快照事务内原子执行「回退栈 + 向回退后所处的目标 Tab 作用域写入返回结果」。
     *
     * @return 若成功回退并写入结果返回 `true`；当前已在应用根页时安全返回 `false` 且不写入孤立数据
     */
    fun <T : Any> goBackWithResult(
        key: NavResultKey<T>,
        value: T,
    ): Boolean {
        if (state.isAtRoot) return false

        Snapshot.withMutableSnapshot {
            goBack()
            state.resultStore.set(state.currentTopLevelKey, key, value)
        }
        return true
    }

    /**
     * 向当前活跃一级 Tab 作用域写入返回结果（不触发立即退栈，适用于随后由用户按系统返回键退出的场景）。
     */
    fun <T : Any> setResult(
        key: NavResultKey<T>,
        value: T,
    ) {
        state.resultStore.set(state.currentTopLevelKey, key, value)
    }

    /**
     * 判断当前活跃一级 Tab 作用域内是否存在指定 [key] 的待消费结果。
     */
    fun hasResult(key: NavResultKey<*>): Boolean = state.resultStore.has(state.currentTopLevelKey, key)

    /**
     * 从当前活跃一级 Tab 作用域内取出并清除指定 [key] 的返回结果。
     */
    fun <T : Any> consumeResult(key: NavResultKey<T>): T? = state.resultStore.consume(state.currentTopLevelKey, key)

    private fun goToKey(key: NavKey) {
        state.currentSubStack.apply {
            remove(key)
            add(key)
        }
    }

    private fun goToTopLevel(key: NavKey) {
        state.topLevelStack.apply {
            if (key == state.startKey) {
                clear()
            } else {
                remove(key)
            }
            add(key)
        }
    }

    private fun clearSubStack() {
        state.currentSubStack.run {
            if (size > 1) subList(1, size).clear()
        }
        state.resultStore.clearScope(state.currentTopLevelKey)
    }
}
