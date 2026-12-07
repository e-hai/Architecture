package xxx.yyy.zzz.core.navigation

import kotlinx.serialization.KSerializer

/**
 * 跨页面返回结果的强类型契约键。
 *
 * 建议定义在对应业务模块的 `features:*:api` 中，生产方与消费方共享同一个 Key 实例以保证编译期类型安全。
 *
 * @param T 返回载荷类型（需支持 kotlinx.serialization 序列化）
 */
interface NavResultKey<T : Any> {
    /**
     * 全局唯一且跨版本稳定的结果标识（建议使用 `<feature>.<action>` 命名，如 `"drama.pick_episode"`）。
     * 严禁依赖 `::class.qualifiedName`，避免 Android R8 混淆后在进程重建恢复时 Key 失效。
     */
    val id: String

    /** 载荷序列化器，用于 SavedState 持久化与反序列化恢复。 */
    val serializer: KSerializer<T>
}
