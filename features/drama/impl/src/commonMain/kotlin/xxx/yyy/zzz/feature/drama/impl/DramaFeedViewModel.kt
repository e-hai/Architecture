package xxx.yyy.zzz.feature.drama.impl

import androidx.lifecycle.ViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import xxx.yyy.zzz.core.log.CoreLog
import xxx.yyy.zzz.core.log.LogTags
import xxx.yyy.zzz.core.video.CoreVideo
import xxx.yyy.zzz.core.video.DramaFeedPlayerHandle
import xxx.yyy.zzz.core.video.DramaPlaybackProgress
import xxx.yyy.zzz.feature.drama.api.DramaEpisode
import kotlin.math.abs

private const val PROGRESS_SAVE_THRESHOLD_MS = 1000L
private const val LOOP_WRAP_GUARD_MS = 3_100L

/**
 * 短剧竖滑 Feed 状态管理器。
 * 统一调度切集、双向 2MB 预加载、本地缓存命中检测、断点续播读写与点赞/暂停状态。
 */
class DramaFeedViewModel(
    episodes: ImmutableList<DramaEpisode> = DramaSampleCatalog.defaultEpisodes,
    initialIndex: Int = 0,
) : ViewModel() {
    private val safeStartIndex: Int =
        if (episodes.isEmpty()) 0 else initialIndex.coerceIn(0, episodes.lastIndex)
    private val lastSavedPositionsMs = mutableMapOf<String, Long>()
    private val mutableUiState = MutableStateFlow(buildInitialState(episodes, safeStartIndex))

    val uiState: StateFlow<DramaFeedUiState> = mutableUiState.asStateFlow()

    init {
        if (episodes.isNotEmpty()) {
            val current = episodes[safeStartIndex]
            val prevUrl = episodes.getOrNull(safeStartIndex - 1)?.videoUrl
            val nextUrl = episodes.getOrNull(safeStartIndex + 1)?.videoUrl
            CoreVideo.preloadBidirectional(prevUrl = prevUrl, nextUrl = nextUrl)
            CoreLog.i(
                LogTags.VIDEO,
                "DramaFeed init index=$safeStartIndex ep=${current.id}, nextUrl=$nextUrl",
            )
        }
    }

    /**
     * 响应 `VerticalPager` 停稳切集：保存上一集断点、恢复当前集断点、并触发双向预加载。
     */
    fun onPageSettled(index: Int) {
        val currentState = mutableUiState.value
        val episodes = currentState.episodes
        if (index !in episodes.indices) return

        val previousEpisode = episodes.getOrNull(currentState.activeIndex)
        if (previousEpisode != null && currentState.activeIndex != index) {
            persistProgressSnapshot(previousEpisode.id, currentState.progressMap[previousEpisode.id])
        }

        val target = episodes[index]
        val prevUrl = episodes.getOrNull(index - 1)?.videoUrl
        val nextUrl = episodes.getOrNull(index + 1)?.videoUrl
        CoreVideo.preloadBidirectional(prevUrl = prevUrl, nextUrl = nextUrl)

        val restoredPosMs = resolveBestSavedProgressMs(target.id, currentState)
        val cachedSnapshot = computeCachedEpisodeIds(episodes)

        mutableUiState.update { state ->
            state.copy(
                activeIndex = index,
                pausedIds = (state.pausedIds - target.id).toImmutableSet(),
                cachedIds = cachedSnapshot,
                initialPositionsMs =
                    if (restoredPosMs > 0L) {
                        (state.initialPositionsMs + (target.id to restoredPosMs)).toImmutableMap()
                    } else {
                        state.initialPositionsMs
                    },
            )
        }
        CoreLog.i(
            LogTags.VIDEO,
            "DramaFeed settled index=$index (${target.id}), restoredPos=${restoredPosMs}ms, nextUrl=$nextUrl",
        )
    }

    /**
     * 宿主离屏（切换 Tab 或被全屏浮层遮挡）时立即暂停播放并落盘当前最新断点。
     */
    fun onHostPaused(activeHandle: DramaFeedPlayerHandle?) {
        val currentState = mutableUiState.value
        val activeEpisode = currentState.episodes.getOrNull(currentState.activeIndex) ?: return
        activeHandle?.pause()
        val latestPosMs = resolveBestSavedProgressMs(activeEpisode.id, currentState)
        persistProgressSnapshot(activeEpisode.id, currentState.progressMap[activeEpisode.id])
        if (latestPosMs > 0L) {
            mutableUiState.update { state ->
                state.copy(
                    initialPositionsMs = (state.initialPositionsMs + (activeEpisode.id to latestPosMs)).toImmutableMap(),
                )
            }
        }
        CoreLog.i(
            LogTags.VIDEO,
            "DramaFeed host paused ep=${activeEpisode.id}, savedPos=${latestPosMs}ms",
        )
    }

    /**
     * 宿主回到前台（切回推荐 Tab 或关闭遮挡浮层）时刷新缓存标记并同步续播断点。
     */
    fun onHostResumed() {
        val currentState = mutableUiState.value
        val activeEpisode = currentState.episodes.getOrNull(currentState.activeIndex) ?: return
        val restoredPosMs = resolveBestSavedProgressMs(activeEpisode.id, currentState)
        val cachedSnapshot = computeCachedEpisodeIds(currentState.episodes)
        mutableUiState.update { state ->
            state.copy(
                cachedIds = cachedSnapshot,
                initialPositionsMs =
                    if (restoredPosMs > 0L) {
                        (state.initialPositionsMs + (activeEpisode.id to restoredPosMs)).toImmutableMap()
                    } else {
                        state.initialPositionsMs
                    },
            )
        }
        CoreLog.i(
            LogTags.VIDEO,
            "DramaFeed host resumed ep=${activeEpisode.id}, restoredPos=${restoredPosMs}ms",
        )
    }

    /**
     * 接收播放器进度回调并按节流阈值持久化断点至 [CoreVideo]。
     */
    fun onProgressUpdate(
        episodeId: String,
        progress: DramaPlaybackProgress,
    ) {
        mutableUiState.update { state ->
            state.copy(
                progressMap = (state.progressMap + (episodeId to progress)).toImmutableMap(),
                pausedIds =
                    if (progress.isPlaying) {
                        (state.pausedIds - episodeId).toImmutableSet()
                    } else {
                        state.pausedIds
                    },
            )
        }
        val lastSaved = maxOf(lastSavedPositionsMs[episodeId] ?: 0L, CoreVideo.getProgress(episodeId).coerceAtLeast(0L))
        val isLoopWrapAround = lastSaved > LOOP_WRAP_GUARD_MS && progress.positionMs < LOOP_WRAP_GUARD_MS
        if (!isLoopWrapAround &&
            progress.positionMs > 0L &&
            abs(progress.positionMs - lastSaved) >= PROGRESS_SAVE_THRESHOLD_MS
        ) {
            lastSavedPositionsMs[episodeId] = progress.positionMs
            CoreVideo.saveProgress(
                videoId = episodeId,
                positionMs = progress.positionMs,
                durationMs = progress.durationMs,
            )
        }
    }

    /**
     * 点按画面切换当前剧集的播放与暂停状态。
     */
    fun onTogglePlayPause(
        episodeId: String,
        handle: DramaFeedPlayerHandle,
    ) {
        val currentState = mutableUiState.value
        val currentlyPaused =
            episodeId in currentState.pausedIds ||
                currentState.progressMap[episodeId]?.isPlaying == false

        if (currentlyPaused) {
            handle.play()
            mutableUiState.update { state ->
                state.copy(pausedIds = (state.pausedIds - episodeId).toImmutableSet())
            }
        } else {
            handle.pause()
            persistProgressSnapshot(episodeId, currentState.progressMap[episodeId])
            mutableUiState.update { state ->
                state.copy(pausedIds = (state.pausedIds + episodeId).toImmutableSet())
            }
        }
    }

    /**
     * 响应底部微型进度条拖拽 Seek，同步更新播放器位置与断点记录。
     */
    fun onSeekTo(
        episodeId: String,
        targetPositionMs: Long,
        handle: DramaFeedPlayerHandle,
    ) {
        val safeTargetMs = targetPositionMs.coerceAtLeast(0L)
        handle.seekTo(safeTargetMs)
        val prevProgress = mutableUiState.value.progressMap[episodeId] ?: DramaPlaybackProgress()
        val updatedProgress = prevProgress.copy(positionMs = safeTargetMs)
        lastSavedPositionsMs[episodeId] = safeTargetMs
        CoreVideo.saveProgress(
            videoId = episodeId,
            positionMs = safeTargetMs,
            durationMs = prevProgress.durationMs,
        )
        mutableUiState.update { state ->
            state.copy(
                progressMap = (state.progressMap + (episodeId to updatedProgress)).toImmutableMap(),
                initialPositionsMs = (state.initialPositionsMs + (episodeId to safeTargetMs)).toImmutableMap(),
            )
        }
    }

    /**
     * 切换右侧点赞红心状态。
     */
    fun onToggleLike(episodeId: String) {
        mutableUiState.update { state ->
            val nextLiked =
                if (episodeId in state.likedIds) {
                    state.likedIds - episodeId
                } else {
                    state.likedIds + episodeId
                }
            state.copy(likedIds = nextLiked.toImmutableSet())
        }
    }

    override fun onCleared() {
        flushActiveProgress()
        super.onCleared()
    }

    internal fun flushActiveProgress() {
        val currentState = mutableUiState.value
        val activeEpisode = currentState.episodes.getOrNull(currentState.activeIndex)
        if (activeEpisode != null) {
            persistProgressSnapshot(activeEpisode.id, currentState.progressMap[activeEpisode.id])
        }
    }

    private fun resolveBestSavedProgressMs(
        episodeId: String,
        state: DramaFeedUiState,
    ): Long {
        val inMemory = state.progressMap[episodeId]?.positionMs ?: 0L
        val stored = CoreVideo.getProgress(episodeId).coerceAtLeast(0L)
        return maxOf(inMemory, stored)
    }

    private fun persistProgressSnapshot(
        episodeId: String,
        progress: DramaPlaybackProgress?,
    ) {
        val posMs = progress?.positionMs?.takeIf { it > 0L } ?: return
        val existingSaved =
            maxOf(
                lastSavedPositionsMs[episodeId] ?: 0L,
                CoreVideo.getProgress(episodeId).coerceAtLeast(0L),
            )
        if (existingSaved > LOOP_WRAP_GUARD_MS && posMs < LOOP_WRAP_GUARD_MS) return
        lastSavedPositionsMs[episodeId] = posMs
        CoreVideo.saveProgress(
            videoId = episodeId,
            positionMs = posMs,
            durationMs = progress.durationMs,
        )
    }

    private fun buildInitialState(
        episodes: ImmutableList<DramaEpisode>,
        startIndex: Int,
    ): DramaFeedUiState {
        val startEpisode = episodes.getOrNull(startIndex)
        val savedPos = startEpisode?.let { CoreVideo.getProgress(it.id).coerceAtLeast(0L) } ?: 0L
        val initialPosMap =
            if (startEpisode != null && savedPos > 0L) {
                persistentMapOf(startEpisode.id to savedPos)
            } else {
                persistentMapOf()
            }
        return DramaFeedUiState(
            episodes = episodes,
            activeIndex = startIndex,
            cachedIds = computeCachedEpisodeIds(episodes),
            initialPositionsMs = initialPosMap,
        )
    }

    private fun computeCachedEpisodeIds(episodes: List<DramaEpisode>) =
        episodes.filter { CoreVideo.isCached(it.videoUrl) }.map { it.id }.toImmutableSet()
}
