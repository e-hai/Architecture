package xxx.yyy.zzz.core.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import androidx.savedstate.serialization.SavedStateConfiguration
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.serialization.PolymorphicSerializer

/**
 * 创建可跨配置变更与进程重建恢复的跨平台导航状态 [NavigationState]。
 *
 * @param startKey 应用默认起始根路由 Key
 * @param topLevelKeys 所有属于一级底部导航栏的根路由集合
 * @param savedStateConfiguration 注册了全部 [NavKey] 多态子类型的序列化配置
 * @param deepLinkKey 可选的冷启动深度链接目标路由，作为起始 Tab 子栈的初始目标
 */
@Composable
fun rememberNavigationState(
    startKey: NavKey,
    topLevelKeys: ImmutableSet<NavKey>,
    savedStateConfiguration: SavedStateConfiguration,
    deepLinkKey: NavKey? = null,
): NavigationState {
    val resolvedTopLevelKeys = if (startKey in topLevelKeys) topLevelKeys else (topLevelKeys + startKey)
    val topLevelStack = rememberCoreNavBackStack(savedStateConfiguration, startKey)
    val subStacks =
        resolvedTopLevelKeys.associateWith { topLevelKey ->
            key(topLevelKey) {
                if (topLevelKey == startKey && deepLinkKey != null && deepLinkKey != startKey) {
                    rememberCoreNavBackStack(savedStateConfiguration, topLevelKey, deepLinkKey)
                } else {
                    rememberCoreNavBackStack(savedStateConfiguration, topLevelKey)
                }
            }
        }
    val resultStore = rememberNavResultStore(savedStateConfiguration)

    return remember(startKey, topLevelKeys, topLevelStack, subStacks, resultStore) {
        NavigationState(
            startKey = startKey,
            topLevelStack = topLevelStack,
            subStacks = subStacks,
            resultStore = resultStore,
        )
    }
}

@Composable
private fun rememberCoreNavBackStack(
    configuration: SavedStateConfiguration,
    vararg elements: NavKey,
): NavBackStack<NavKey> {
    require(configuration.serializersModule != SavedStateConfiguration.DEFAULT.serializersModule) {
        "SavedStateConfiguration.serializersModule 必须显式注册 NavKey 多态序列化子类型"
    }
    return rememberSerializable(
        configuration = configuration,
        serializer = NavBackStackSerializer(PolymorphicSerializer(NavKey::class)),
    ) {
        NavBackStack(*elements)
    }
}

/**
 * 跨平台导航状态承载者，管理顶级页面栈与各一级 Tab 下的二级子栈。
 *
 * @property startKey 应用默认起始根路由 Key
 * @property topLevelStack 顶级路由历史栈
 * @property subStacks 每个顶级路由各自维护的二级返回子栈
 * @property resultStore 按一级 Tab 作用域隔离的跨页面返回结果存储容器
 */
@Stable
class NavigationState(
    val startKey: NavKey,
    val topLevelStack: NavBackStack<NavKey>,
    val subStacks: Map<NavKey, NavBackStack<NavKey>>,
    val resultStore: NavResultStore = NavResultStore(),
) {
    /**
     * 供纯单元测试直接构造内存导航状态的便捷构造函数。
     */
    constructor(
        startKey: NavKey,
        topLevelKeys: Set<NavKey>,
    ) : this(
        startKey = startKey,
        topLevelStack = NavBackStack(startKey),
        subStacks = (topLevelKeys + startKey).associateWith { NavBackStack(it) },
    )

    val currentTopLevelKey: NavKey by derivedStateOf {
        topLevelStack.lastOrNull() ?: startKey
    }

    val topLevelKeys: Set<NavKey>
        get() = subStacks.keys

    val currentSubStack: NavBackStack<NavKey>
        get() =
            subStacks[currentTopLevelKey]
                ?: error("Sub stack for $currentTopLevelKey does not exist")

    val currentKey: NavKey by derivedStateOf {
        currentSubStack.lastOrNull() ?: currentTopLevelKey
    }

    val isAtTopLevel: Boolean by derivedStateOf {
        currentSubStack.size <= 1
    }

    val isAtRoot: Boolean by derivedStateOf {
        topLevelStack.size <= 1 && isAtTopLevel
    }
}

/**
 * 将双层导航栈转换为附带状态保持与页面级 ViewModel 作用域的 Navigation 3 [NavEntry] 列表。
 */
@Composable
fun NavigationState.toEntries(entryProvider: (NavKey) -> NavEntry<NavKey>): SnapshotStateList<NavEntry<NavKey>> {
    val decoratedEntries =
        subStacks.mapValues { (_, stack) ->
            val decorators =
                listOf(
                    rememberSaveableStateHolderNavEntryDecorator<NavKey>(),
                    rememberViewModelStoreNavEntryDecorator<NavKey>(),
                )
            rememberDecoratedNavEntries(
                backStack = stack,
                entryDecorators = decorators,
                entryProvider = entryProvider,
            )
        }

    return topLevelStack
        .flatMap { decoratedEntries[it].orEmpty() }
        .toMutableStateList()
}
