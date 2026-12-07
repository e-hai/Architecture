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
private data class PickMetaPayload(
    val episodeIndex: Int,
    val note: String,
    val tags: List<String>,
)

private data object PickMetaResultKey : NavResultKey<PickMetaPayload> {
    override val id: String = "test.pick_meta"
    override val serializer: KSerializer<PickMetaPayload> = PickMetaPayload.serializer()
}

private data object PickCountResultKey : NavResultKey<Int> {
    override val id: String = "test.pick_count"
    override val serializer: KSerializer<Int> = Int.serializer()
}

private const val EPISODE_FIRST = 1
private const val EPISODE_SECOND = 2
private const val EPISODE_THIRD = 3
private const val PICK_COUNT_VALUE = 42

/**
 * [NavResultStore] 契约单元测试。
 * 覆盖一次性读写移除、多 Tab 作用域隔离、同 Key 后写覆盖、SavedState 扁平快照恢复以及异常 JSON 容错。
 */
class NavResultStoreTest {
    @Test
    fun testSetHasConsumeAndOneShotRemoval() {
        val store = NavResultStore()
        val payload = PickMetaPayload(episodeIndex = EPISODE_SECOND, note = "第二集", tags = listOf("悬疑", "反转"))

        assertFalse(store.has(StoreTabA, PickMetaResultKey))
        assertNull(store.consume(StoreTabA, PickMetaResultKey))

        store.set(StoreTabA, PickMetaResultKey, payload)
        assertTrue(store.has(StoreTabA, PickMetaResultKey))

        val consumed = store.consume(StoreTabA, PickMetaResultKey)
        assertEquals(payload, consumed)
        assertFalse(store.has(StoreTabA, PickMetaResultKey))
        assertNull(store.consume(StoreTabA, PickMetaResultKey))
    }

    @Test
    fun testScopeIsolationBetweenTabsAndClearScope() {
        val store = NavResultStore()
        val payloadA = PickMetaPayload(episodeIndex = EPISODE_FIRST, note = "A", tags = listOf("a"))
        val payloadB = PickMetaPayload(episodeIndex = EPISODE_THIRD, note = "B", tags = listOf("b"))

        store.set(StoreTabA, PickMetaResultKey, payloadA)
        store.set(StoreTabB, PickMetaResultKey, payloadB)
        store.set(StoreTabA, PickCountResultKey, PICK_COUNT_VALUE)

        assertTrue(store.has(StoreTabA, PickMetaResultKey))
        assertTrue(store.has(StoreTabB, PickMetaResultKey))

        // 清理 TabA 不应影响 TabB 中相同 Key 的结果
        store.clearScope(StoreTabA)
        assertFalse(store.has(StoreTabA, PickMetaResultKey))
        assertFalse(store.has(StoreTabA, PickCountResultKey))
        assertNull(store.consume(StoreTabA, PickMetaResultKey))

        assertTrue(store.has(StoreTabB, PickMetaResultKey))
        assertEquals(payloadB, store.consume(StoreTabB, PickMetaResultKey))
    }

    @Test
    fun testLastWriteWinsForSameScopeAndKey() {
        val store = NavResultStore()
        val first = PickMetaPayload(episodeIndex = EPISODE_FIRST, note = "old", tags = emptyList())
        val latest = PickMetaPayload(episodeIndex = EPISODE_THIRD, note = "new", tags = listOf("latest"))

        store.set(StoreTabA, PickMetaResultKey, first)
        store.set(StoreTabA, PickMetaResultKey, latest)

        assertEquals(latest, store.consume(StoreTabA, PickMetaResultKey))
        assertNull(store.consume(StoreTabA, PickMetaResultKey))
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
        val expectedA = PickMetaPayload(episodeIndex = EPISODE_SECOND, note = "保存状态", tags = listOf("tag1", "tag2"))
        original.set(StoreTabA, PickMetaResultKey, expectedA)
        original.set(StoreTabB, PickCountResultKey, PICK_COUNT_VALUE)

        val savedFlatList = flattenNavResultEntries(original.dumpEntries())
        val restoredEntries = unflattenNavResultEntries(savedFlatList)
        val restored = NavResultStore(initialEntries = restoredEntries, scopeEncoder = scopeEncoder)

        assertTrue(restored.has(StoreTabA, PickMetaResultKey))
        assertTrue(restored.has(StoreTabB, PickCountResultKey))
        assertEquals(expectedA, restored.consume(StoreTabA, PickMetaResultKey))
        assertEquals(PICK_COUNT_VALUE, restored.consume(StoreTabB, PickCountResultKey))
    }

    @Test
    fun testCorruptedJsonPayloadInvokesCallbackClearsEntryAndReturnsNull() {
        var capturedKey: NavResultKey<*>? = null
        var capturedError: SerializationException? = null
        val scopeEncoder: (NavKey) -> String = { "scope_$it" }
        val storageKey = "scope_$StoreTabA$SCOPE_SEPARATOR${PickMetaResultKey.id}"
        val store =
            NavResultStore(
                initialEntries = mapOf(storageKey to "{not_valid_json"),
                scopeEncoder = scopeEncoder,
                onDecodeError = { key, error ->
                    capturedKey = key
                    capturedError = error
                },
            )

        assertTrue(store.has(StoreTabA, PickMetaResultKey))
        val consumed = store.consume(StoreTabA, PickMetaResultKey)

        assertNull(consumed)
        assertFalse(store.has(StoreTabA, PickMetaResultKey))
        assertEquals(PickMetaResultKey, capturedKey)
        assertNotNull(capturedError)
    }
}
