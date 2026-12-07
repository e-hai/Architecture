package xxx.yyy.zzz.shared.navigation

import kotlinx.collections.immutable.persistentSetOf
import xxx.yyy.zzz.core.navigation.NavigationState
import xxx.yyy.zzz.core.navigation.Navigator
import xxx.yyy.zzz.feature.drama.api.DEFAULT_DRAMA_ID
import xxx.yyy.zzz.feature.drama.api.DramaChartsNavKey
import xxx.yyy.zzz.feature.drama.api.DramaDetailNavKey
import xxx.yyy.zzz.feature.drama.api.DramaInfoNavKey
import xxx.yyy.zzz.feature.drama.api.DramaSearchNavKey
import xxx.yyy.zzz.feature.drama.api.FeedNavKey
import xxx.yyy.zzz.feature.drama.api.MineNavKey
import xxx.yyy.zzz.feature.drama.api.MineSection
import xxx.yyy.zzz.feature.drama.api.MineSectionNavKey
import xxx.yyy.zzz.feature.drama.api.SECOND_DRAMA_ID
import xxx.yyy.zzz.feature.drama.api.TheaterNavKey
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * 验证 3 Tab 根路由集合、跨 Tab 子栈保留以及再点当前 Tab 清空子栈回顶层的 Navigator 三分支语义。
 */
class ThreeTabNavigationTest {
    @Test
    fun testDefaultTopLevelKeysAndThreeBranchTabSemantics() {
        assertEquals(FeedNavKey, defaultStartKey)
        assertEquals(persistentSetOf(FeedNavKey, TheaterNavKey, MineNavKey), defaultTopLevelKeys)

        val state = NavigationState(startKey = defaultStartKey, topLevelKeys = defaultTopLevelKeys)
        val navigator = Navigator(state)

        // 切至剧场 Tab 并压栈进入第 3 集播放详情
        navigator.navigate(TheaterNavKey)
        assertEquals(TheaterNavKey, state.currentTopLevelKey)
        navigator.navigate(DramaDetailNavKey(initialEpisodeIndex = 2))
        assertEquals(DramaDetailNavKey(initialEpisodeIndex = 2), state.currentKey)

        // 切至我的 Tab 并压栈进入观看历史；剧场 Tab 的子栈需保留不丢
        navigator.navigate(MineNavKey)
        assertEquals(MineNavKey, state.currentTopLevelKey)
        navigator.navigate(MineSectionNavKey(section = MineSection.HISTORY))
        assertEquals(MineSectionNavKey(section = MineSection.HISTORY), state.currentKey)

        // 切回剧场 Tab，应恢复刚才停留的 DramaDetailNavKey(2)
        navigator.navigate(TheaterNavKey)
        assertEquals(DramaDetailNavKey(initialEpisodeIndex = 2), state.currentKey)

        // 再次点击当前剧场 Tab，应清空剧场子栈回到 TheaterNavKey 顶层
        navigator.navigate(TheaterNavKey)
        assertEquals(TheaterNavKey, state.currentKey)

        // 切回我的 Tab，我的子栈（HISTORY）仍然保留；返回后回到 MineNavKey
        navigator.navigate(MineNavKey)
        assertEquals(MineSectionNavKey(section = MineSection.HISTORY), state.currentKey)
        navigator.goBack()
        assertEquals(MineNavKey, state.currentKey)

        // D-19 五节点栈验证：剧场 -> 详情(A) -> 播放 -> 返回详情(A) -> 返回剧场
        navigator.navigate(TheaterNavKey)
        assertEquals(TheaterNavKey, state.currentKey)
        navigator.navigate(DramaInfoNavKey(dramaId = DEFAULT_DRAMA_ID))
        assertEquals(DramaInfoNavKey(dramaId = DEFAULT_DRAMA_ID), state.currentKey)
        navigator.navigate(DramaDetailNavKey(initialEpisodeIndex = 1))
        assertEquals(DramaDetailNavKey(initialEpisodeIndex = 1), state.currentKey)
        navigator.goBack()
        assertEquals(DramaInfoNavKey(dramaId = DEFAULT_DRAMA_ID), state.currentKey)
        // 相关推荐：详情(A) -> 详情(B) -> 返回详情(A) -> 返回剧场
        navigator.navigate(DramaInfoNavKey(dramaId = SECOND_DRAMA_ID))
        assertEquals(DramaInfoNavKey(dramaId = SECOND_DRAMA_ID), state.currentKey)
        navigator.goBack()
        assertEquals(DramaInfoNavKey(dramaId = DEFAULT_DRAMA_ID), state.currentKey)
        navigator.goBack()
        assertEquals(TheaterNavKey, state.currentKey)

        // 搜索路径：剧场 -> 搜索 -> 详情 -> 返回搜索 -> 返回剧场
        navigator.navigate(DramaSearchNavKey)
        assertEquals(DramaSearchNavKey, state.currentKey)
        navigator.navigate(DramaInfoNavKey(dramaId = DEFAULT_DRAMA_ID))
        assertEquals(DramaInfoNavKey(dramaId = DEFAULT_DRAMA_ID), state.currentKey)
        navigator.goBack()
        assertEquals(DramaSearchNavKey, state.currentKey)
        navigator.goBack()
        assertEquals(TheaterNavKey, state.currentKey)

        // 榜单七节点路径：剧场 -> 榜单 -> 详情 -> 播放 -> 返回详情 -> 返回榜单 -> 返回剧场
        navigator.navigate(DramaChartsNavKey)
        assertEquals(DramaChartsNavKey, state.currentKey)
        navigator.navigate(DramaInfoNavKey(dramaId = DEFAULT_DRAMA_ID))
        assertEquals(DramaInfoNavKey(dramaId = DEFAULT_DRAMA_ID), state.currentKey)
        navigator.navigate(DramaDetailNavKey(initialEpisodeIndex = 0))
        assertEquals(DramaDetailNavKey(initialEpisodeIndex = 0), state.currentKey)
        navigator.goBack()
        assertEquals(DramaInfoNavKey(dramaId = DEFAULT_DRAMA_ID), state.currentKey)
        navigator.goBack()
        assertEquals(DramaChartsNavKey, state.currentKey)
        navigator.goBack()
        assertEquals(TheaterNavKey, state.currentKey)
    }
}
