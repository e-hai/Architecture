package xxx.yyy.zzz.core.navigation

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import kotlinx.serialization.PolymorphicSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Serializable
private data object TestKeyA : NavKey

@Serializable
private data object TestKeyB : NavKey

@Serializable
private data object TestSubKey1 : NavKey

@Serializable
private data object TestSubKey2 : NavKey

@Serializable
private data class TestDetailKey(
    val id: String,
    val fromTab: Int,
) : NavKey

/**
 * Navigator 与 Navigation 3 返回栈单元测试。
 * 验证一级栈、二级独立子栈、去重置顶、清栈回根、根页幂等回退与多态序列化恢复。
 */
class NavigatorTest {
    @Test
    fun testNavigationStackAndBackFlow() {
        val state = NavigationState(startKey = TestKeyA, topLevelKeys = setOf(TestKeyA, TestKeyB))
        val navigator = Navigator(state)

        assertTrue(state.isAtRoot)
        assertTrue(state.isAtTopLevel)
        assertEquals(TestKeyA, state.currentKey)

        // 导航至二级页面
        navigator.navigate(TestSubKey1)
        assertFalse(state.isAtRoot)
        assertFalse(state.isAtTopLevel)
        assertEquals(TestSubKey1, state.currentKey)

        // 导航至另一二级页面，再将已存在子路由重新置顶（singleTop 去重）
        navigator.navigate(TestSubKey2)
        assertEquals(TestSubKey2, state.currentKey)
        navigator.navigate(TestSubKey1)
        assertEquals(listOf(TestKeyA, TestSubKey2, TestSubKey1), state.currentSubStack.toList())
        assertEquals(TestSubKey1, state.currentKey)

        // 连续回退至根页面
        navigator.goBack()
        assertEquals(TestSubKey2, state.currentKey)
        navigator.goBack()
        assertEquals(TestKeyA, state.currentKey)
        assertTrue(state.isAtRoot)

        // 根页多次 goBack 保持幂等安全
        navigator.goBack()
        assertTrue(state.isAtRoot)
        assertEquals(TestKeyA, state.currentKey)
    }

    @Test
    fun testMultiTabSubStacksAndClearSubStack() {
        val state = NavigationState(startKey = TestKeyA, topLevelKeys = setOf(TestKeyA, TestKeyB))
        val navigator = Navigator(state)

        // Tab A 压入二级页面，随后切换到 Tab B 压入另一二级页面，双方子栈互不干扰
        navigator.navigate(TestSubKey1)
        navigator.navigate(TestKeyB)
        assertEquals(TestKeyB, state.currentTopLevelKey)
        assertEquals(TestKeyB, state.currentKey)
        assertTrue(state.isAtTopLevel)
        assertFalse(state.isAtRoot)

        navigator.navigate(TestSubKey2)
        assertEquals(TestSubKey2, state.currentKey)

        // 再次点击当前一级 Tab B，清空 Tab B 子栈并回到 Tab B 根页
        navigator.navigate(TestKeyB)
        assertEquals(TestKeyB, state.currentKey)
        assertTrue(state.isAtTopLevel)

        // 从 Tab B 根页返回，回到仍保留着 TestSubKey1 的 Tab A
        navigator.goBack()
        assertEquals(TestKeyA, state.currentTopLevelKey)
        assertEquals(TestSubKey1, state.currentKey)
    }

    @Test
    fun testNavBackStackPolymorphicSerializationRoundtrip() {
        val json =
            Json {
                serializersModule =
                    SerializersModule {
                        polymorphic(NavKey::class) {
                            subclass(TestKeyA::class, TestKeyA.serializer())
                            subclass(TestKeyB::class, TestKeyB.serializer())
                            subclass(TestSubKey1::class, TestSubKey1.serializer())
                            subclass(TestDetailKey::class, TestDetailKey.serializer())
                        }
                    }
            }
        val serializer = NavBackStackSerializer(PolymorphicSerializer(NavKey::class))
        val original =
            NavBackStack<NavKey>(
                TestKeyA,
                TestSubKey1,
                TestDetailKey(id = "item_42", fromTab = 1),
            )

        val encoded = json.encodeToString(serializer, original)
        val restored = json.decodeFromString(serializer, encoded)

        assertEquals(original.toList(), restored.toList())
        assertEquals(TestDetailKey(id = "item_42", fromTab = 1), restored.last())
    }
}
