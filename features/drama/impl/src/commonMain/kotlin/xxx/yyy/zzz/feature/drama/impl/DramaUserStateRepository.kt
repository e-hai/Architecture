package xxx.yyy.zzz.feature.drama.impl

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import xxx.yyy.zzz.core.datastore.KeyValueStorage
import xxx.yyy.zzz.core.log.CoreLog
import xxx.yyy.zzz.core.log.LogTags
import xxx.yyy.zzz.core.video.CoreVideo
import xxx.yyy.zzz.feature.drama.api.DramaEpisode
import xxx.yyy.zzz.feature.drama.api.DramaWatchHistoryRecord
import kotlin.time.TimeSource

private const val ID_DELIMITER = ","
private val DefaultHistoryJson: Json =
    Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
private val ProcessOriginMark = TimeSource.Monotonic.markNow()

internal fun defaultMonotonicNowMs(): Long = ProcessOriginMark.elapsedNow().inWholeMilliseconds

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
 * 将观看历史列表按时间倒序且以 `episodeId` 去重后序列化为 JSON 字符串。
 */
internal fun encodeWatchHistoryRecords(records: List<DramaWatchHistoryRecord>): String {
    val normalized = normalizeWatchHistory(records)
    return DefaultHistoryJson.encodeToString(ListSerializer(DramaWatchHistoryRecord.serializer()), normalized)
}

/**
 * 从持久化 JSON 恢复按 `watchedAtMs` 倒序去重的观看历史；损坏数据时安全返回空列表。
 */
internal fun decodeWatchHistoryRecords(raw: String?): ImmutableList<DramaWatchHistoryRecord> {
    if (raw.isNullOrBlank()) return persistentListOf()
    return try {
        val decoded =
            DefaultHistoryJson.decodeFromString(
                ListSerializer(DramaWatchHistoryRecord.serializer()),
                raw,
            )
        normalizeWatchHistory(decoded)
    } catch (_: SerializationException) {
        persistentListOf()
    } catch (_: IllegalArgumentException) {
        persistentListOf()
    }
}

private fun normalizeWatchHistory(records: List<DramaWatchHistoryRecord>): ImmutableList<DramaWatchHistoryRecord> =
    records
        .asSequence()
        .filter { it.episodeId.isNotBlank() && it.positionMs > MIN_VALID_BREAKPOINT_MS }
        .sortedByDescending { it.watchedAtMs }
        .distinctBy { it.episodeId }
        .toImmutableList()

/**
 * 短剧用户偏好与互动/历史状态统一仓库（单一数据源）。
 * 基于 [KeyValueStorage] 的响应式 `Flow` 在推荐流、详情页、剧场页与我的页之间实时同步追剧、点赞、观看历史、倍速与自动连播状态。
 */
@Suppress("TooManyFunctions")
class DramaUserStateRepository(
    private val keyValueStorage: KeyValueStorage? = null,
    private val nowMsProvider: () -> Long = ::defaultMonotonicNowMs,
    private val historySuppressionWindowMs: Long = HISTORY_SUPPRESSION_WINDOW_MS,
    private val onClearVideoProgress: (String) -> Unit = { episodeId -> CoreVideo.clearProgress(episodeId) },
    private val durableWriteScope: CoroutineScope? = null,
) {
    private val fallbackWriteScope: CoroutineScope by lazy {
        CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
    private val mutationMutex = Mutex()
    private val memoryFollowedFlow = MutableStateFlow<ImmutableSet<String>>(persistentSetOf())
    private val memoryLikedFlow = MutableStateFlow<ImmutableSet<String>>(persistentSetOf())
    private val memorySpeedFlow = MutableStateFlow(DEFAULT_PLAYBACK_SPEED)
    private val memoryAutoPlayFlow = MutableStateFlow(true)
    private val memoryHistoryFlow = MutableStateFlow<ImmutableList<DramaWatchHistoryRecord>>(persistentListOf())
    private val suppressedUntilMsByEpisode = mutableMapOf<String, Long>()
    private val mutableActiveEpisodeIdFlow = MutableStateFlow<String?>(null)

    /**
     * 当前活跃播放单集 ID 响应式状态流，供选集面板与剧集详情页同源渲染「播放中」高亮标记。
     */
    val activeEpisodeIdFlow: StateFlow<String?> = mutableActiveEpisodeIdFlow.asStateFlow()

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
     * D-08 统一观看历史流：按 `episodeId` 去重且严格按观看时间倒序排列；我的页追剧与历史列表共用此单一数据源。
     */
    val watchHistoryFlow: Flow<ImmutableList<DramaWatchHistoryRecord>> =
        keyValueStorage?.stringFlow(DramaSettingsKeys.WATCH_HISTORY)?.map(::decodeWatchHistoryRecords)
            ?: memoryHistoryFlow

    /**
     * 登记当前播放器正处于活跃态的单集 ID，确保执行「清空历史」时即使该集仍在播放中也能纳入 30 秒防写回抑制。
     */
    fun markActiveEpisode(episodeId: String?) {
        mutableActiveEpisodeIdFlow.value = episodeId
    }

    /**
     * 在独立于页面 `viewModelScope` 的持久作用域中异步写入观看历史，避免二级播放页退栈销毁取消落盘。
     */
    internal fun recordWatchHistoryAsync(
        episode: DramaEpisode,
        positionMs: Long,
        durationMs: Long,
        isCompleted: Boolean = false,
        preferredScope: CoroutineScope? = null,
    ) {
        val targetScope =
            if (preferredScope != null && preferredScope.isActive) {
                preferredScope
            } else {
                durableWriteScope ?: fallbackWriteScope
            }
        targetScope.launch {
            withContext(NonCancellable) {
                recordWatchHistory(
                    episodeId = episode.id,
                    dramaId = episode.dramaId,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    isCompleted = isCompleted,
                )
            }
        }
    }

    /**
     * 在宿主暂停/离场/完播节点记录观看历史（不到 3 秒有效断点或处于删除/清空 30 秒冷却窗内时拒绝写入）。
     */
    suspend fun recordWatchHistory(
        episodeId: String,
        dramaId: String,
        positionMs: Long,
        durationMs: Long,
        isCompleted: Boolean = false,
    ): Boolean {
        if (episodeId.isBlank() || positionMs <= MIN_VALID_BREAKPOINT_MS) return false
        val safeDurationMs = durationMs.coerceAtLeast(0L)
        val clampedPosMs = if (safeDurationMs > 0L) positionMs.coerceIn(0L, safeDurationMs) else positionMs
        val completed = isDramaWatchCompleted(clampedPosMs, safeDurationMs, explicitCompleted = isCompleted)

        return mutationMutex.withLock {
            val nowMs = nowMsProvider()
            val suppressedUntil = suppressedUntilMsByEpisode[episodeId]
            if (suppressedUntil != null) {
                if (nowMs < suppressedUntil) {
                    CoreLog.i(
                        LogTags.VIDEO,
                        "DramaHistory record suppressed ep=$episodeId remaining=${suppressedUntil - nowMs}ms",
                    )
                    return@withLock false
                }
                suppressedUntilMsByEpisode.remove(episodeId)
            }

            val current = readCurrentHistoryLocked()
            val latestTimestamp = current.maxOfOrNull { it.watchedAtMs } ?: 0L
            val watchedAtMs = maxOf(nowMs, latestTimestamp + 1L)
            val updatedRecord =
                DramaWatchHistoryRecord(
                    episodeId = episodeId,
                    dramaId = dramaId,
                    positionMs = clampedPosMs,
                    durationMs = safeDurationMs,
                    watchedAtMs = watchedAtMs,
                    isCompleted = completed,
                )
            val next = normalizeWatchHistory(listOf(updatedRecord) + current.filterNot { it.episodeId == episodeId })
            writeHistoryLocked(next)
            CoreLog.i(
                LogTags.VIDEO,
                "DramaHistory recorded ep=$episodeId drama=$dramaId pos=${clampedPosMs}ms completed=$completed",
            )
            true
        }
    }

    /**
     * 单条删除指定剧集的观看历史，并清除对应播放器断点且开启 30 秒防重新写入冷却窗口。
     */
    suspend fun removeWatchHistory(episodeId: String) {
        if (episodeId.isBlank()) return
        mutationMutex.withLock {
            val nowMs = nowMsProvider()
            suppressedUntilMsByEpisode[episodeId] = nowMs + historySuppressionWindowMs
            val next = normalizeWatchHistory(readCurrentHistoryLocked().filterNot { it.episodeId == episodeId })
            writeHistoryLocked(next)
            onClearVideoProgress(episodeId)
            CoreLog.i(LogTags.VIDEO, "DramaHistory removed ep=$episodeId (suppress=${historySuppressionWindowMs}ms)")
        }
    }

    /**
     * 清空全部观看历史，并对其覆盖剧集及当前活跃播放集开启 30 秒防写回窗口，确保播放在继续时不会立刻写回。
     */
    suspend fun clearWatchHistory() {
        mutationMutex.withLock {
            val nowMs = nowMsProvider()
            val current = readCurrentHistoryLocked()
            val targetIds =
                buildSet {
                    current.forEach { add(it.episodeId) }
                    mutableActiveEpisodeIdFlow.value?.takeIf { it.isNotBlank() }?.let(::add)
                }
            targetIds.forEach { episodeId ->
                suppressedUntilMsByEpisode[episodeId] = nowMs + historySuppressionWindowMs
                onClearVideoProgress(episodeId)
            }
            writeHistoryLocked(persistentListOf())
            CoreLog.i(
                LogTags.VIDEO,
                "DramaHistory cleared count=${current.size}, suppressed=${targetIds.size} (${historySuppressionWindowMs}ms)",
            )
        }
    }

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

    private suspend fun readCurrentHistoryLocked(): ImmutableList<DramaWatchHistoryRecord> =
        if (keyValueStorage != null) {
            decodeWatchHistoryRecords(keyValueStorage.getString(DramaSettingsKeys.WATCH_HISTORY))
        } else {
            memoryHistoryFlow.value
        }

    private suspend fun writeHistoryLocked(records: ImmutableList<DramaWatchHistoryRecord>) {
        if (keyValueStorage != null) {
            keyValueStorage.putString(DramaSettingsKeys.WATCH_HISTORY, encodeWatchHistoryRecords(records))
        } else {
            memoryHistoryFlow.value = records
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
