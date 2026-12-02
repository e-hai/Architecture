package xxx.yyy.zzz.feature.drama.impl

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import xxx.yyy.zzz.core.datastore.KeyValueStorage
import xxx.yyy.zzz.core.log.CoreLog
import xxx.yyy.zzz.core.log.LogTags
import xxx.yyy.zzz.core.video.CoreVideo
import xxx.yyy.zzz.core.video.DramaFeedPlayerHandle
import xxx.yyy.zzz.core.video.DramaPlaybackProgress
import xxx.yyy.zzz.feature.drama.api.DramaEpisode
import kotlin.math.abs

private const val PROGRESS_SAVE_THRESHOLD_MS = 1000L
private const val COMPLETED_RESET_MARGIN_MS = 500L
internal const val MIN_VALID_BREAKPOINT_MS = 3_000L
private const val SCRUB_PREVIEW_STEP_MS = 200L

/**
 * 短剧竖滑 Feed 状态管理器。
 * 统一调度切集、双向 2MB 预加载、本地缓存命中检测、断点续播读写、倍速与自动连播持久化及点赞/暂停状态。
 */
@Suppress("TooManyFunctions")
class DramaFeedViewModel(
    episodes: ImmutableList<DramaEpisode> = DramaSampleCatalog.defaultEpisodes,
    initialIndex: Int = 0,
    private val keyValueStorage: KeyValueStorage? = null,
    private val storageScope: CoroutineScope? = null,
    private val controlsAutoHideDelayMs: Long = DEFAULT_CONTROLS_AUTO_HIDE_DELAY_MS,
) : ViewModel() {
    private val safeStartIndex: Int =
        if (episodes.isEmpty()) 0 else initialIndex.coerceIn(0, episodes.lastIndex)
    private val lastSavedPositionsMs = mutableMapOf<String, Long>()
    private val lastLoggedPositionsMs = mutableMapOf<String, Long>()
    private val mutableUiState = MutableStateFlow(buildInitialState(episodes, safeStartIndex))
    private var controlsHideJob: Job? = null
    private var isHostPlaybackAllowed: Boolean = true
    private var isBlockingModalOpen: Boolean = false
    private var scrubbingEpisodeId: String? = null
    private var lastPreviewSeekMs: Long = -1L

    val uiState: StateFlow<DramaFeedUiState> = mutableUiState.asStateFlow()

    init {
        restorePersistedSettings()
        if (episodes.isNotEmpty()) {
            val current = episodes[safeStartIndex]
            val prevUrl = episodes.getOrNull(safeStartIndex - 1)?.videoUrl
            val nextUrl = episodes.getOrNull(safeStartIndex + 1)?.videoUrl
            val restoredPos = mutableUiState.value.initialPositionsMs[current.id] ?: 0L
            CoreVideo.preloadBidirectional(prevUrl = prevUrl, nextUrl = nextUrl)
            CoreLog.i(
                LogTags.VIDEO,
                "DramaFeed init index=$safeStartIndex ep=${current.id}, restoredPos=${restoredPos}ms, nextUrl=$nextUrl",
            )
        }
    }

    /**
     * 响应 `VerticalPager` 停稳切集，委托 [switchToIndex] 与选集面板共用同一切换链路。
     */
    fun onPageSettled(index: Int) = switchToIndex(index)

    /**
     * 统一切集入口（上下滑与选集面板点击共用）：
     * 持久化上一集断点、触发目标集双向 2MB 预加载、恢复已存断点并更新焦点索引。
     */
    fun switchToIndex(index: Int) {
        val currentState = mutableUiState.value
        val episodes = currentState.episodes
        if (index !in episodes.indices || index == currentState.activeIndex) return

        val previousEpisode = episodes.getOrNull(currentState.activeIndex)
        if (previousEpisode != null) {
            persistProgressSnapshot(previousEpisode.id, currentState.progressMap[previousEpisode.id])
        }

        val target = episodes[index]
        val prevUrl = episodes.getOrNull(index - 1)?.videoUrl
        val nextUrl = episodes.getOrNull(index + 1)?.videoUrl
        CoreVideo.preloadBidirectional(prevUrl = prevUrl, nextUrl = nextUrl)

        val restoredPosMs = resolveResumePositionMs(target, currentState)
        val cachedSnapshot = computeCachedEpisodeIds(episodes)
        val nextPrompt =
            if (restoredPosMs > MIN_VALID_BREAKPOINT_MS) {
                DramaResumePrompt(episodeId = target.id, positionMs = restoredPosMs)
            } else {
                null
            }

        // 切集统一口径：上下滑 / 选集跳转 / 自动连播切至新集时，重置 controlsVisible = true 展示新剧集信息，
        // 取消上一集遗留倒计时，并在新集处于（或随后进入）活跃播放态时重新开始 3 秒自动隐藏倒计时。
        cancelControlsAutoHideTimer()
        mutableUiState.update { state ->
            state.copy(
                activeIndex = index,
                pausedIds = (state.pausedIds - target.id).toImmutableSet(),
                completedEpisodeIds = (state.completedEpisodeIds - target.id).toImmutableSet(),
                cachedIds = cachedSnapshot,
                initialPositionsMs =
                    (state.initialPositionsMs + (target.id to restoredPosMs)).toImmutableMap(),
                controlsVisible = true,
                resumePrompt = nextPrompt,
            )
        }
        scheduleControlsAutoHideTimer()
        CoreLog.i(
            LogTags.VIDEO,
            "DramaFeed settled index=$index (${target.id}), restoredPos=${restoredPosMs}ms, nextUrl=$nextUrl",
        )
    }

    /**
     * 宿主离屏（切换 Tab 或被全屏浮层遮挡）时立即暂停播放并落盘当前最新断点。
     */
    fun onHostPaused(activeHandle: DramaFeedPlayerHandle?) {
        isHostPlaybackAllowed = false
        cancelControlsAutoHideTimer()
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
        isHostPlaybackAllowed = true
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
                controlsVisible = true,
            )
        }
        scheduleControlsAutoHideTimer()
        CoreLog.i(
            LogTags.VIDEO,
            "DramaFeed host resumed ep=${activeEpisode.id}, restoredPos=${restoredPosMs}ms",
        )
    }

    /**
     * 接收播放器进度回调并按节流阈值持久化断点至 [CoreVideo]，同时在活跃播放态确保 3 秒自动隐藏计时已启动。
     */
    fun onProgressUpdate(
        episodeId: String,
        progress: DramaPlaybackProgress,
    ) {
        if (scrubbingEpisodeId == episodeId) return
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
        val activeEpisodeId =
            mutableUiState.value.episodes
                .getOrNull(mutableUiState.value.activeIndex)
                ?.id
        if (episodeId == activeEpisodeId) {
            ensureControlsAutoHideTimerRunning()
        }
        val lastSaved = lastSavedPositionsMs[episodeId] ?: 0L
        if (progress.positionMs > MIN_VALID_BREAKPOINT_MS &&
            abs(progress.positionMs - lastSaved) >= PROGRESS_SAVE_THRESHOLD_MS
        ) {
            persistValidBreakpoint(
                episodeId = episodeId,
                positionMs = progress.positionMs,
                durationMs = progress.durationMs,
                source = "tick",
            )
        }
        val lastLogged = lastLoggedPositionsMs[episodeId] ?: -PROGRESS_SAVE_THRESHOLD_MS
        val wrapped = progress.positionMs < lastLogged
        if (progress.positionMs > 0L && (wrapped || progress.positionMs - lastLogged >= PROGRESS_SAVE_THRESHOLD_MS)) {
            lastLoggedPositionsMs[episodeId] = progress.positionMs
            CoreLog.i(
                LogTags.VIDEO,
                "DramaFeed progress ep=$episodeId pos=${progress.positionMs}ms " +
                    "dur=${progress.durationMs}ms speed=${formatPlaybackSpeed(mutableUiState.value.playbackSpeed)}",
            )
        }
    }

    /**
     * 切换播放倍速并在当前会话立即生效，同时持久化至统一 `settings.playback.speed` 键空间。
     */
    fun onSelectPlaybackSpeed(
        speed: Float,
        activeHandle: DramaFeedPlayerHandle?,
    ) {
        val normalized = sanitizePlaybackSpeed(speed)
        mutableUiState.update { state -> state.copy(playbackSpeed = normalized, controlsVisible = true) }
        activeHandle?.setPlaybackSpeed(normalized)
        scheduleControlsAutoHideTimer()
        keyValueStorage?.let { storage ->
            (storageScope ?: viewModelScope).launch {
                storage.putString(DramaSettingsKeys.PLAYBACK_SPEED, normalized.toString())
            }
        }
        CoreLog.i(
            LogTags.VIDEO,
            "DramaFeed selected playbackSpeed=${formatPlaybackSpeed(normalized)}",
        )
    }

    /**
     * 切换自动连播开关并持久化至 `settings.playback.auto_play_next`，不触发播放会话重建。
     */
    fun onToggleAutoPlayNext() {
        val nextEnabled = !mutableUiState.value.autoPlayNext
        mutableUiState.update { state -> state.copy(autoPlayNext = nextEnabled, controlsVisible = true) }
        scheduleControlsAutoHideTimer()
        keyValueStorage?.let { storage ->
            (storageScope ?: viewModelScope).launch {
                storage.putBoolean(DramaSettingsKeys.AUTO_PLAY_NEXT, nextEnabled)
            }
        }
        CoreLog.i(LogTags.VIDEO, "DramaFeed toggled autoPlayNext=$nextEnabled")
    }

    /**
     * 响应单集自然播放完成事件：
     * 自动连播开启且非大结局时复用 [switchToIndex] 推进至下一集；大结局或关闭开关时停在结尾并显式提示。
     */
    fun onEpisodeCompleted(episodeId: String) {
        val currentState = mutableUiState.value
        val activeEpisode = currentState.episodes.getOrNull(currentState.activeIndex)
        if (activeEpisode == null || activeEpisode.id != episodeId) return

        val progressSnapshot = currentState.progressMap[episodeId]
        val finalDurationMs = maxOf(progressSnapshot?.durationMs ?: 0L, activeEpisode.durationMs)
        val finalPositionMs = maxOf(progressSnapshot?.positionMs ?: 0L, finalDurationMs)
        if (finalPositionMs > 0L) {
            persistProgressSnapshot(
                episodeId,
                DramaPlaybackProgress(positionMs = finalPositionMs, durationMs = finalDurationMs),
            )
        }

        val hasNextEpisode = currentState.activeIndex < currentState.episodes.lastIndex
        if (currentState.autoPlayNext && hasNextEpisode) {
            val nextIndex = currentState.activeIndex + 1
            CoreLog.i(
                LogTags.VIDEO,
                "DramaFeed autoPlayNext advancing from index=${currentState.activeIndex} ($episodeId) to index=$nextIndex",
            )
            switchToIndex(nextIndex)
        } else {
            cancelControlsAutoHideTimer()
            mutableUiState.update { state ->
                state.copy(
                    completedEpisodeIds = (state.completedEpisodeIds + episodeId).toImmutableSet(),
                    pausedIds = (state.pausedIds + episodeId).toImmutableSet(),
                    controlsVisible = true,
                    resumePrompt = if (state.resumePrompt?.episodeId == episodeId) null else state.resumePrompt,
                )
            }
            val reason = if (!hasNextEpisode) "final episode" else "autoPlayNext=false"
            CoreLog.i(
                LogTags.VIDEO,
                "DramaFeed completed $reason index=${currentState.activeIndex} ($episodeId), staying at end",
            )
        }
    }

    /**
     * 单击空白视频画面切换控制层显隐（不改变播放/暂停状态）；呼出后若处于播放态则重新计时 3 秒自动隐藏。
     */
    fun onToggleControlsVisibility() {
        val currentState = mutableUiState.value
        val activeEpisode = currentState.episodes.getOrNull(currentState.activeIndex) ?: return
        val nextVisible =
            resolveControlsVisibleOnTap(
                currentVisible = currentState.controlsVisible,
                isManuallyPaused = activeEpisode.id in currentState.pausedIds,
                isCompleted = activeEpisode.id in currentState.completedEpisodeIds,
            )
        mutableUiState.update { state -> state.copy(controlsVisible = nextVisible) }
        if (nextVisible) {
            scheduleControlsAutoHideTimer()
        } else {
            cancelControlsAutoHideTimer()
        }
        CoreLog.i(
            LogTags.VIDEO,
            "DramaFeed controlsVisible=$nextVisible (tap ep=${activeEpisode.id})",
        )
    }

    /**
     * 控件层内部发生交互（展开倍速/选集面板、操作控件等）时保持控件可见并刷新 3 秒自动隐藏计时。
     */
    fun onControlsInteraction() {
        mutableUiState.update { state -> state.copy(controlsVisible = true) }
        scheduleControlsAutoHideTimer()
    }

    /**
     * 选集/倍速浮层打开期间暂停自动隐藏倒计时，关闭后如仍处于播放态则恢复 3 秒倒计时。
     */
    fun onModalOverlayVisibilityChanged(isOpen: Boolean) {
        isBlockingModalOpen = isOpen
        if (isOpen) {
            cancelControlsAutoHideTimer()
            mutableUiState.update { state -> state.copy(controlsVisible = true) }
        } else {
            scheduleControlsAutoHideTimer()
        }
    }

    /**
     * 通过控件层播放/暂停按钮切换当前剧集的播放与暂停状态（已播完态点击则重播本集）。
     * 暂停时强制保持控件常驻且不自动隐藏；恢复播放后重启 3 秒自动隐藏倒计时。
     */
    fun onTogglePlayPause(
        episodeId: String,
        handle: DramaFeedPlayerHandle,
    ) {
        val currentState = mutableUiState.value
        val isCompleted = episodeId in currentState.completedEpisodeIds
        val currentlyPaused =
            isCompleted ||
                episodeId in currentState.pausedIds ||
                currentState.progressMap[episodeId]?.isPlaying == false

        if (currentlyPaused) {
            handle.play()
            mutableUiState.update { state ->
                state.copy(
                    pausedIds = (state.pausedIds - episodeId).toImmutableSet(),
                    completedEpisodeIds = (state.completedEpisodeIds - episodeId).toImmutableSet(),
                    controlsVisible = true,
                )
            }
            scheduleControlsAutoHideTimer()
        } else {
            handle.pause()
            persistProgressSnapshot(episodeId, currentState.progressMap[episodeId])
            cancelControlsAutoHideTimer()
            mutableUiState.update { state ->
                state.copy(
                    pausedIds = (state.pausedIds + episodeId).toImmutableSet(),
                    controlsVisible = true,
                )
            }
        }
    }

    /**
     * 按住底部微进度条开始拖拽时暂停播放并锁住断点写入，保证拖拽过程不写入垃圾断点。
     */
    fun onScrubStart(
        episodeId: String,
        handle: DramaFeedPlayerHandle,
    ) {
        scrubbingEpisodeId = episodeId
        lastPreviewSeekMs = -1L
        cancelControlsAutoHideTimer()
        handle.pause()
        mutableUiState.update { state ->
            state.copy(
                controlsVisible = true,
                resumePrompt = if (state.resumePrompt?.episodeId == episodeId) null else state.resumePrompt,
            )
        }
        CoreLog.i(LogTags.VIDEO, "DramaFeed scrubStart ep=$episodeId")
    }

    /**
     * 拖拽微进度条期间实时预览画面：节流下发播放器 `seekTo` 与 UI 进度刷新，绝不写入持久化断点存储。
     */
    fun onScrubPreview(
        episodeId: String,
        previewPositionMs: Long,
        handle: DramaFeedPlayerHandle,
    ) {
        val currentState = mutableUiState.value
        val currentEpisode = currentState.episodes.firstOrNull { it.id == episodeId }
        val prevProgress = currentState.progressMap[episodeId] ?: DramaPlaybackProgress()
        val durationMs = prevProgress.durationMs.takeIf { it > 0L } ?: currentEpisode?.durationMs ?: 0L
        val safePreviewMs =
            if (durationMs > 0L) {
                previewPositionMs.coerceIn(0L, durationMs)
            } else {
                previewPositionMs.coerceAtLeast(0L)
            }

        mutableUiState.update { state ->
            val updatedProgress =
                prevProgress.copy(
                    positionMs = safePreviewMs,
                    durationMs = durationMs,
                    isPlaying = false,
                )
            state.copy(
                progressMap = (state.progressMap + (episodeId to updatedProgress)).toImmutableMap(),
                controlsVisible = true,
            )
        }
        if (lastPreviewSeekMs < 0L || abs(safePreviewMs - lastPreviewSeekMs) >= SCRUB_PREVIEW_STEP_MS) {
            lastPreviewSeekMs = safePreviewMs
            handle.seekTo(safePreviewMs)
        }
    }

    /**
     * 拖拽微进度条松手后跳转到目标位置并恢复播放：仅在松手时刻写一次有效断点（`<= 3s` 丢弃并保留旧有效位置）。
     */
    fun onScrubEnd(
        episodeId: String,
        targetPositionMs: Long,
        handle: DramaFeedPlayerHandle,
    ) {
        scrubbingEpisodeId = null
        lastPreviewSeekMs = -1L
        val currentState = mutableUiState.value
        val currentEpisode = currentState.episodes.firstOrNull { it.id == episodeId }
        val prevProgress = currentState.progressMap[episodeId] ?: DramaPlaybackProgress()
        val durationMs = prevProgress.durationMs.takeIf { it > 0L } ?: currentEpisode?.durationMs ?: 0L
        val safeTargetMs =
            if (durationMs > 0L) {
                targetPositionMs.coerceIn(0L, durationMs)
            } else {
                targetPositionMs.coerceAtLeast(0L)
            }

        handle.seekTo(safeTargetMs)
        handle.play()
        CoreLog.i(LogTags.VIDEO, "DramaFeed seekTo=${safeTargetMs}ms ep=$episodeId")

        val persisted = persistValidBreakpoint(episodeId, safeTargetMs, durationMs, source = "scrubEnd")
        val updatedProgress = prevProgress.copy(positionMs = safeTargetMs, durationMs = durationMs, isPlaying = true)
        mutableUiState.update { state ->
            state.copy(
                pausedIds = (state.pausedIds - episodeId).toImmutableSet(),
                completedEpisodeIds = (state.completedEpisodeIds - episodeId).toImmutableSet(),
                progressMap = (state.progressMap + (episodeId to updatedProgress)).toImmutableMap(),
                initialPositionsMs =
                    if (persisted) {
                        (state.initialPositionsMs + (episodeId to safeTargetMs)).toImmutableMap()
                    } else {
                        state.initialPositionsMs
                    },
                controlsVisible = true,
            )
        }
        scheduleControlsAutoHideTimer()
    }

    /**
     * 点击顶部「继续播放」续播提示：跳转到已存断点位置并起播，随后收起提示条。
     */
    fun onConfirmResumePrompt(
        episodeId: String,
        handle: DramaFeedPlayerHandle,
    ) {
        val currentState = mutableUiState.value
        val prompt = currentState.resumePrompt ?: return
        if (prompt.episodeId != episodeId) return

        val episode = currentState.episodes.firstOrNull { it.id == episodeId }
        val prevProgress = currentState.progressMap[episodeId] ?: DramaPlaybackProgress()
        val durationMs = prevProgress.durationMs.takeIf { it > 0L } ?: episode?.durationMs ?: 0L
        handle.seekTo(prompt.positionMs)
        handle.play()
        CoreLog.i(
            LogTags.VIDEO,
            "DramaFeed resumePrompt confirmed ep=$episodeId seekTo=${prompt.positionMs}ms",
        )
        mutableUiState.update { state ->
            val updatedProgress =
                prevProgress.copy(
                    positionMs = prompt.positionMs,
                    durationMs = durationMs,
                    isPlaying = true,
                )
            state.copy(
                resumePrompt = null,
                pausedIds = (state.pausedIds - episodeId).toImmutableSet(),
                completedEpisodeIds = (state.completedEpisodeIds - episodeId).toImmutableSet(),
                progressMap = (state.progressMap + (episodeId to updatedProgress)).toImmutableMap(),
                initialPositionsMs = (state.initialPositionsMs + (episodeId to prompt.positionMs)).toImmutableMap(),
                controlsVisible = true,
            )
        }
        scheduleControlsAutoHideTimer()
    }

    /**
     * 响应底部微型进度条离散 Seek 回调，统一复用 [onScrubEnd] 语义。
     */
    fun onSeekTo(
        episodeId: String,
        targetPositionMs: Long,
        handle: DramaFeedPlayerHandle,
    ) = onScrubEnd(episodeId, targetPositionMs, handle)

    /**
     * 切换右侧点赞红心状态并重置控件自动隐藏计时。
     */
    fun onToggleLike(episodeId: String) {
        mutableUiState.update { state ->
            val nextLiked =
                if (episodeId in state.likedIds) {
                    state.likedIds - episodeId
                } else {
                    state.likedIds + episodeId
                }
            state.copy(likedIds = nextLiked.toImmutableSet(), controlsVisible = true)
        }
        scheduleControlsAutoHideTimer()
    }

    override fun onCleared() {
        cancelControlsAutoHideTimer()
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

    private fun cancelControlsAutoHideTimer() {
        controlsHideJob?.cancel()
        controlsHideJob = null
    }

    private fun ensureControlsAutoHideTimerRunning() {
        if (!canAutoHideForState(mutableUiState.value)) {
            cancelControlsAutoHideTimer()
        } else if (controlsHideJob?.isActive != true) {
            scheduleControlsAutoHideTimer()
        }
    }

    private fun scheduleControlsAutoHideTimer() {
        cancelControlsAutoHideTimer()
        if (!canAutoHideForState(mutableUiState.value)) return
        controlsHideJob =
            (storageScope ?: viewModelScope).launch {
                delay(controlsAutoHideDelayMs)
                mutableUiState.update { latest ->
                    if (canAutoHideForState(latest)) {
                        latest.copy(controlsVisible = false)
                    } else {
                        latest
                    }
                }
                controlsHideJob = null
            }
    }

    private fun canAutoHideForState(state: DramaFeedUiState): Boolean {
        val activeEpisode = state.episodes.getOrNull(state.activeIndex) ?: return false
        return shouldAutoHideControls(
            controlsVisible = state.controlsVisible,
            isPlaying = state.progressMap[activeEpisode.id]?.isPlaying == true,
            isManuallyPaused = activeEpisode.id in state.pausedIds,
            isCompleted = activeEpisode.id in state.completedEpisodeIds,
            isPlaybackAllowed = isHostPlaybackAllowed,
            hasBlockingModal = isBlockingModalOpen,
        )
    }

    private fun persistProgressSnapshot(
        episodeId: String,
        progress: DramaPlaybackProgress?,
    ) {
        val posMs = progress?.positionMs?.takeIf { it > 0L } ?: return
        persistValidBreakpoint(
            episodeId = episodeId,
            positionMs = posMs,
            durationMs = progress.durationMs,
            source = "snapshot",
        )
    }

    private fun persistValidBreakpoint(
        episodeId: String,
        positionMs: Long,
        durationMs: Long,
        source: String,
    ): Boolean {
        if (positionMs <= MIN_VALID_BREAKPOINT_MS) {
            CoreLog.d(
                LogTags.VIDEO,
                "DramaFeed saveProgress skipped ep=$episodeId pos=${positionMs}ms <= ${MIN_VALID_BREAKPOINT_MS}ms ($source)",
            )
            return false
        }
        lastSavedPositionsMs[episodeId] = positionMs
        CoreVideo.saveProgress(
            videoId = episodeId,
            positionMs = positionMs,
            durationMs = durationMs,
        )
        CoreLog.i(
            LogTags.VIDEO,
            "DramaFeed saveProgress ep=$episodeId pos=${positionMs}ms dur=${durationMs}ms source=$source",
        )
        return true
    }

    private fun restorePersistedSettings() {
        val storage = keyValueStorage ?: return
        val scope = storageScope ?: viewModelScope
        scope.launch {
            val savedSpeedRaw = storage.getString(DramaSettingsKeys.PLAYBACK_SPEED)?.toFloatOrNull()
            val restoredSpeed = sanitizePlaybackSpeed(savedSpeedRaw)
            val restoredAutoPlay = storage.getBoolean(DramaSettingsKeys.AUTO_PLAY_NEXT, defaultValue = true)
            mutableUiState.update { state ->
                state.copy(playbackSpeed = restoredSpeed, autoPlayNext = restoredAutoPlay)
            }
            CoreLog.i(
                LogTags.VIDEO,
                "DramaFeed restored playbackSpeed=${formatPlaybackSpeed(restoredSpeed)}, autoPlayNext=$restoredAutoPlay",
            )
        }
    }
}

private fun resolveBestSavedProgressMs(
    episodeId: String,
    state: DramaFeedUiState,
): Long {
    val inMemory = state.progressMap[episodeId]?.positionMs?.takeIf { it > MIN_VALID_BREAKPOINT_MS } ?: 0L
    val stored = CoreVideo.getProgress(episodeId).coerceAtLeast(0L).takeIf { it > MIN_VALID_BREAKPOINT_MS } ?: 0L
    return maxOf(inMemory, stored)
}

private fun isValidResumeBreakpoint(
    episode: DramaEpisode,
    positionMs: Long,
): Boolean {
    if (positionMs <= MIN_VALID_BREAKPOINT_MS) return false
    val notCompleted = episode.durationMs <= 0L || positionMs < episode.durationMs - COMPLETED_RESET_MARGIN_MS
    return notCompleted
}

private fun resolveResumePositionMs(
    episode: DramaEpisode,
    state: DramaFeedUiState,
): Long {
    val best = resolveBestSavedProgressMs(episode.id, state)
    return if (isValidResumeBreakpoint(episode, best)) best else 0L
}

private fun buildInitialState(
    episodes: ImmutableList<DramaEpisode>,
    startIndex: Int,
): DramaFeedUiState {
    val startEpisode = episodes.getOrNull(startIndex)
    val rawSavedPos = startEpisode?.let { CoreVideo.getProgress(it.id).coerceAtLeast(0L) } ?: 0L
    val savedPos =
        if (startEpisode != null && isValidResumeBreakpoint(startEpisode, rawSavedPos)) {
            rawSavedPos
        } else {
            0L
        }
    val initialPosMap =
        if (startEpisode != null && savedPos > 0L) {
            persistentMapOf(startEpisode.id to savedPos)
        } else {
            persistentMapOf()
        }
    val initialPrompt =
        if (startEpisode != null && savedPos > MIN_VALID_BREAKPOINT_MS) {
            DramaResumePrompt(episodeId = startEpisode.id, positionMs = savedPos)
        } else {
            null
        }
    return DramaFeedUiState(
        episodes = episodes,
        activeIndex = startIndex,
        cachedIds = computeCachedEpisodeIds(episodes),
        initialPositionsMs = initialPosMap,
        resumePrompt = initialPrompt,
    )
}

private fun computeCachedEpisodeIds(episodes: List<DramaEpisode>) =
    episodes.filter { CoreVideo.isCached(it.videoUrl) }.map { it.id }.toImmutableSet()
