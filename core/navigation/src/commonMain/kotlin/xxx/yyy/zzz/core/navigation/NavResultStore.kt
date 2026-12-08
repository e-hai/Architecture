package xxx.yyy.zzz.core.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.savedstate.serialization.SavedStateConfiguration
import kotlinx.serialization.PolymorphicSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

internal const val SCOPE_SEPARATOR = "::"
private const val FLAT_PAIR_STRIDE = 2

private val DefaultNavResultJson: Json =
    Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

/**
 * 基于 Compose 快照状态与 `SavedState` 持久化的跨页面返回结果存储容器。
 *
 * 按一级 Tab（[NavKey] scope）隔离不同子栈的返回结果，确保多 Tab 并存同款页面时互不串台，
 * 并在配置变更及进程重建后通过显式 [NavResultKey.serializer] 安全恢复未消费的数据。
 */
@Stable
class NavResultStore internal constructor(
    initialEntries: Map<String, String> = emptyMap(),
    private val json: Json = DefaultNavResultJson,
    private val scopeEncoder: (NavKey) -> String = { it.toString() },
    private val onDecodeError: (NavResultKey<*>, SerializationException) -> Unit = { _, _ -> },
) {
    private val entries: SnapshotStateMap<String, String> =
        mutableStateMapOf<String, String>().apply {
            putAll(initialEntries)
        }

    /**
     * 向指定 Tab 作用域写入返回结果；同一 `(scope, key)` 重复写入时覆盖旧值。
     */
    fun <T : Any> set(
        scope: NavKey,
        key: NavResultKey<T>,
        value: T,
    ) {
        val encoded = json.encodeToString(key.serializer, value)
        entries[storageKey(scope, key.id)] = encoded
    }

    /**
     * 判断指定 Tab 作用域下是否存在待消费的返回结果。
     */
    fun has(
        scope: NavKey,
        key: NavResultKey<*>,
    ): Boolean = storageKey(scope, key.id) in entries

    /**
     * 取出并移除指定 Tab 作用域下的返回结果（消费即清除）。
     * 若历史持久化数据反序列化失败，将清理脏条目、回调 [onDecodeError] 并安全返回 `null`。
     */
    fun <T : Any> consume(
        scope: NavKey,
        key: NavResultKey<T>,
    ): T? {
        val raw = entries.remove(storageKey(scope, key.id)) ?: return null
        return try {
            json.decodeFromString(key.serializer, raw)
        } catch (e: SerializationException) {
            onDecodeError(key, e)
            null
        } catch (e: IllegalArgumentException) {
            onDecodeError(key, SerializationException(e.message ?: "Invalid nav result payload", e))
            null
        }
    }

    /**
     * 清空指定 Tab 作用域下的全部未消费结果（通常在清空该 Tab 子栈时调用）。
     */
    fun clearScope(scope: NavKey) {
        val prefix = "${scopeEncoder(scope)}$SCOPE_SEPARATOR"
        val keysToRemove = entries.keys.filter { it.startsWith(prefix) }
        keysToRemove.forEach { entries.remove(it) }
    }

    internal fun dumpEntries(): Map<String, String> = entries.toMap()

    private fun storageKey(
        scope: NavKey,
        resultId: String,
    ): String = "${scopeEncoder(scope)}$SCOPE_SEPARATOR$resultId"
}

/**
 * 将结果表扁平化为字符串列表，供平台 `SavedState` 跨进程保存。
 */
internal fun flattenNavResultEntries(entries: Map<String, String>): List<String> =
    buildList(entries.size * FLAT_PAIR_STRIDE) {
        entries.forEach { (key, value) ->
            add(key)
            add(value)
        }
    }

/**
 * 将 `SavedState` 中恢复的扁平字符串列表还原为键值映射表。
 */
internal fun unflattenNavResultEntries(flat: List<String>): Map<String, String> {
    if (flat.size < FLAT_PAIR_STRIDE) return emptyMap()
    val result = LinkedHashMap<String, String>(flat.size / FLAT_PAIR_STRIDE)
    var index = 0
    while (index + 1 < flat.size) {
        result[flat[index]] = flat[index + 1]
        index += FLAT_PAIR_STRIDE
    }
    return result
}

/**
 * 创建可在配置变更及进程重建后自动恢复未消费返回结果的 [NavResultStore]。
 *
 * @param savedStateConfiguration 注册了全部 [NavKey] 多态子类型的序列化配置，用于稳定编码 Tab 作用域
 */
@Composable
fun rememberNavResultStore(savedStateConfiguration: SavedStateConfiguration): NavResultStore {
    val scopeEncoder: (NavKey) -> String =
        remember(savedStateConfiguration) {
            val scopeJson = Json { serializersModule = savedStateConfiguration.serializersModule }
            val polymorphicSerializer = PolymorphicSerializer(NavKey::class)
            val encoder: (NavKey) -> String = { key ->
                scopeJson.encodeToString(polymorphicSerializer, key)
            }
            encoder
        }
    val saver =
        remember(scopeEncoder) {
            listSaver<NavResultStore, String>(
                save = { store -> flattenNavResultEntries(store.dumpEntries()) },
                restore = { saved ->
                    NavResultStore(
                        initialEntries = unflattenNavResultEntries(saved),
                        scopeEncoder = scopeEncoder,
                    )
                },
            )
        }
    return rememberSaveable(savedStateConfiguration, saver = saver) {
        NavResultStore(scopeEncoder = scopeEncoder)
    }
}
