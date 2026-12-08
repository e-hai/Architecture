package xxx.yyy.zzz.core.navigation

import kotlinx.serialization.KSerializer
import kotlinx.serialization.PolymorphicSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@Serializable
private data object StoreTabA : NavKey

@Serializable
private data object StoreTabB : NavKey

@Serializable
private data class SelectedSearchItem(
    val itemRank: Int,
    val note: String,
    val tags: List<String>,
)

private data object SearchSelectResultKey : NavResultKey<SelectedSearchItem> {
    override val id: String = "search.select_item"
    override val serializer: KSerializer<SelectedSearchItem> = SelectedSearchItem.serializer()
}

private data object PickCountResultKey : NavResultKey<Int> {
    override val id: String = "test.pick_count"
    override val serializer: KSerializer<Int> = Int.serializer()
}

private const val ITEM_RANK_FIRST = 1
private const val ITEM_RANK_SECOND = 2
private const val ITEM_RANK_THIRD = 3
private const val PICK_COUNT_VALUE = 42

/**
 * [NavResultStore] 契约单元测试。
 * 覆盖一次性读写移除、多 Tab 作用域隔离、同 Key 后写覆盖、SavedState 扁平快照恢复以及异常 JSON 容错。
 */
class NavResultStoreTest {
    @Test
    fun testSetHasConsumeAndOneShotRemoval() {
        val store = NavResultStore()
        val payload = SelectedSearchItem(itemRank = ITEM_RANK_SECOND, note = "搜索条目二", tags = listOf("推荐", "精选"))

        assertFalse(store.has(StoreTabA, SearchSelectResultKey))
        assertNull(store.consume(StoreTabA, SearchSelectResultKey))

        store.set(StoreTabA, SearchSelectResultKey, payload)
        assertTrue(store.has(StoreTabA, SearchSelectResultKey))

        val consumed = store.consume(StoreTabA, SearchSelectResultKey)
        assertEquals(payload, consumed)
        assertFalse(store.has(StoreTabA, SearchSelectResultKey))
        assertNull(store.consume(StoreTabA, SearchSelectResultKey))
    }

    @Test
    fun testScopeIsolationBetweenTabsAndClearScope() {
        val store = NavResultStore()
        val payloadA = SelectedSearchItem(itemRank = ITEM_RANK_FIRST, note = "A", tags = listOf("a"))
        val payloadB = SelectedSearchItem(itemRank = ITEM_RANK_THIRD, note = "B", tags = listOf("b"))

        store.set(StoreTabA, SearchSelectResultKey, payloadA)
        store.set(StoreTabB, SearchSelectResultKey, payloadB)
        store.set(StoreTabA, PickCountResultKey, PICK_COUNT_VALUE)

        assertTrue(store.has(StoreTabA, SearchSelectResultKey))
        assertTrue(store.has(StoreTabB, SearchSelectResultKey))

        // 清理 TabA 不应影响 TabB 中相同 Key 的结果
        store.clearScope(StoreTabA)
        assertFalse(store.has(StoreTabA, SearchSelectResultKey))
        assertFalse(store.has(StoreTabA, PickCountResultKey))
        assertNull(store.consume(StoreTabA, SearchSelectResultKey))

        assertTrue(store.has(StoreTabB, SearchSelectResultKey))
        assertEquals(payloadB, store.consume(StoreTabB, SearchSelectResultKey))
    }

    @Test
    fun testLastWriteWinsForSameScopeAndKey() {
        val store = NavResultStore()
        val first = SelectedSearchItem(itemRank = ITEM_RANK_FIRST, note = "old", tags = emptyList())
        val latest = SelectedSearchItem(itemRank = ITEM_RANK_THIRD, note = "new", tags = listOf("latest"))

        store.set(StoreTabA, SearchSelectResultKey, first)
        store.set(StoreTabA, SearchSelectResultKey, latest)

        assertEquals(latest, store.consume(StoreTabA, SearchSelectResultKey))
        assertNull(store.consume(StoreTabA, SearchSelectResultKey))
    }

    @Test
    fun testSavedStateFlattenRestoreAndPolymorphicScopeEncoderRoundtrip() {
        val module =
            SerializersModule {
                polymorphic(NavKey::class) {
                    subclass(StoreTabA::class, StoreTabA.serializer())
                    subclass(StoreTabB::class, StoreTabB.serializer())
                }
            }
        val scopeJson = Json { serializersModule = module }
        val scopeEncoder: (NavKey) -> String = { key ->
            scopeJson.encodeToString(PolymorphicSerializer(NavKey::class), key)
        }

        val original = NavResultStore(scopeEncoder = scopeEncoder)
        val expectedA = SelectedSearchItem(itemRank = ITEM_RANK_SECOND, note = "保存状态", tags = listOf("tag1", "tag2"))
        original.set(StoreTabA, SearchSelectResultKey, expectedA)
        original.set(StoreTabB, PickCountResultKey, PICK_COUNT_VALUE)

        val savedFlatList = flattenNavResultEntries(original.dumpEntries())
        val restoredEntries = unflattenNavResultEntries(savedFlatList)
        val restored = NavResultStore(initialEntries = restoredEntries, scopeEncoder = scopeEncoder)

        assertTrue(restored.has(StoreTabA, SearchSelectResultKey))
        assertTrue(restored.has(StoreTabB, PickCountResultKey))
        assertEquals(expectedA, restored.consume(StoreTabA, SearchSelectResultKey))
        assertEquals(PICK_COUNT_VALUE, restored.consume(StoreTabB, PickCountResultKey))
    }

    @Test
    fun testCorruptedJsonPayloadInvokesCallbackClearsEntryAndReturnsNull() {
        var capturedKey: NavResultKey<*>? = null
        var capturedError: SerializationException? = null
        val scopeEncoder: (NavKey) -> String = { "scope_$it" }
        val storageKey = "scope_$StoreTabA$SCOPE_SEPARATOR${SearchSelectResultKey.id}"
        val store =
            NavResultStore(
                initialEntries = mapOf(storageKey to "{not_valid_json"),
                scopeEncoder = scopeEncoder,
                onDecodeError = { key, error ->
                    capturedKey = key
                    capturedError = error
                },
            )

        assertTrue(store.has(StoreTabA, SearchSelectResultKey))
        val consumed = store.consume(StoreTabA, SearchSelectResultKey)

        assertNull(consumed)
        assertFalse(store.has(StoreTabA, SearchSelectResultKey))
        assertEquals(SearchSelectResultKey, capturedKey)
        assertNotNull(capturedError)
    }
}
