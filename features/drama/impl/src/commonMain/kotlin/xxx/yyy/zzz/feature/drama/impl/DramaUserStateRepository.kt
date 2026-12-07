package xxx.yyy.zzz.feature.drama.impl

import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import xxx.yyy.zzz.core.datastore.KeyValueStorage

private const val ID_DELIMITER = ","

/**
 * 将剧集/短剧 ID 集合确定性序列化为逗号分隔字符串（去空、去重、排序），便于在 `KeyValueStorage` 中持久化。
 */
internal fun encodeDramaIdSet(ids: Set<String>): String =
    ids
        .asSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
        .sorted()
        .joinToString(ID_DELIMITER)

/**
 * 从 `KeyValueStorage` 读取的逗号分隔字符串反序列化为不可变 ID 集合。
 */
internal fun decodeDramaIdSet(raw: String?): ImmutableSet<String> =
    raw
        ?.split(ID_DELIMITER)
        ?.asSequence()
        ?.map { it.trim() }
        ?.filter { it.isNotEmpty() }
        ?.toImmutableSet()
        ?: persistentSetOf()

/**
 * 短剧用户偏好与互动状态仓库。
 * 基于 [KeyValueStorage] 的响应式 `Flow` 在推荐流、详情页、剧场页与我的页之间实时同步追剧、点赞、倍速与自动连播状态。
 */
class DramaUserStateRepository(
    private val keyValueStorage: KeyValueStorage? = null,
) {
    private val mutationMutex = Mutex()
    private val memoryFollowedFlow = MutableStateFlow<ImmutableSet<String>>(persistentSetOf())
    private val memoryLikedFlow = MutableStateFlow<ImmutableSet<String>>(persistentSetOf())
    private val memorySpeedFlow = MutableStateFlow(DEFAULT_PLAYBACK_SPEED)
    private val memoryAutoPlayFlow = MutableStateFlow(true)

    val followedDramaIdsFlow: Flow<ImmutableSet<String>> =
        keyValueStorage?.stringFlow(DramaSettingsKeys.FOLLOWED_DRAMA_IDS)?.map(::decodeDramaIdSet)
            ?: memoryFollowedFlow

    val likedEpisodeIdsFlow: Flow<ImmutableSet<String>> =
        keyValueStorage?.stringFlow(DramaSettingsKeys.LIKED_EPISODE_IDS)?.map(::decodeDramaIdSet)
            ?: memoryLikedFlow

    val playbackSpeedFlow: Flow<Float> =
        keyValueStorage?.stringFlow(DramaSettingsKeys.PLAYBACK_SPEED)?.map { raw ->
            sanitizePlaybackSpeed(raw?.toFloatOrNull())
        } ?: memorySpeedFlow

    val autoPlayNextFlow: Flow<Boolean> =
        keyValueStorage?.booleanFlow(DramaSettingsKeys.AUTO_PLAY_NEXT, defaultValue = true)
            ?: memoryAutoPlayFlow

    /**
     * 切换指定短剧的追剧/收藏状态，返回切换后的最新是否已追状态。
     */
    suspend fun toggleFollowDrama(dramaId: String): Boolean =
        mutateIdSet(
            storageKey = DramaSettingsKeys.FOLLOWED_DRAMA_IDS,
            memoryFlow = memoryFollowedFlow,
        ) { current ->
            if (dramaId in current) current - dramaId else current + dramaId
        }.let { updated -> dramaId in updated }

    /**
     * 取消追剧（幂等），若未追则保持不变。
     */
    suspend fun unfollowDrama(dramaId: String) {
        mutateIdSet(
            storageKey = DramaSettingsKeys.FOLLOWED_DRAMA_IDS,
            memoryFlow = memoryFollowedFlow,
        ) { current ->
            current - dramaId
        }
    }

    /**
     * 切换单集点赞状态，返回切换后的最新点赞态。
     */
    suspend fun toggleLikeEpisode(episodeId: String): Boolean =
        mutateIdSet(
            storageKey = DramaSettingsKeys.LIKED_EPISODE_IDS,
            memoryFlow = memoryLikedFlow,
        ) { current ->
            if (episodeId in current) current - episodeId else current + episodeId
        }.let { updated -> episodeId in updated }

    /**
     * 幂等点亮单集红心（已赞时不会取消，供双击画面手势复用），返回是否实际触发了新增写入。
     */
    suspend fun likeEpisode(episodeId: String): Boolean {
        var added = false
        mutateIdSet(
            storageKey = DramaSettingsKeys.LIKED_EPISODE_IDS,
            memoryFlow = memoryLikedFlow,
        ) { current ->
            if (episodeId in current) {
                current
            } else {
                added = true
                current + episodeId
            }
        }
        return added
    }

    /**
     * 更新并持久化全局播放倍速（仅响应用户显式选档，临时长按加速禁止写入此处）。
     */
    suspend fun setPlaybackSpeed(speed: Float): Float {
        val normalized = sanitizePlaybackSpeed(speed)
        mutationMutex.withLock {
            if (keyValueStorage != null) {
                keyValueStorage.putString(DramaSettingsKeys.PLAYBACK_SPEED, normalized.toString())
            } else {
                memorySpeedFlow.value = normalized
            }
        }
        return normalized
    }

    /**
     * 更新并持久化自动连播开关。
     */
    suspend fun setAutoPlayNext(enabled: Boolean) {
        mutationMutex.withLock {
            if (keyValueStorage != null) {
                keyValueStorage.putBoolean(DramaSettingsKeys.AUTO_PLAY_NEXT, enabled)
            } else {
                memoryAutoPlayFlow.value = enabled
            }
        }
    }

    private suspend fun mutateIdSet(
        storageKey: String,
        memoryFlow: MutableStateFlow<ImmutableSet<String>>,
        transform: (ImmutableSet<String>) -> Set<String>,
    ): ImmutableSet<String> =
        mutationMutex.withLock {
            if (keyValueStorage != null) {
                val current = decodeDramaIdSet(keyValueStorage.getString(storageKey))
                val next = transform(current).toImmutableSet()
                if (next != current) {
                    keyValueStorage.putString(storageKey, encodeDramaIdSet(next))
                }
                next
            } else {
                val current = memoryFlow.value
                val next = transform(current).toImmutableSet()
                if (next != current) {
                    memoryFlow.value = next
                }
                next
            }
        }
}
