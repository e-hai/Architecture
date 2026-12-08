package xxx.yyy.zzz.feature.drama.impl

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import xxx.yyy.zzz.core.log.CoreLog
import xxx.yyy.zzz.core.log.LogTags
import xxx.yyy.zzz.core.video.CoreVideo
import xxx.yyy.zzz.core.video.DramaPlaybackProgress
import xxx.yyy.zzz.feature.drama.api.DramaEpisode

private const val COMPLETED_RESET_MARGIN_MS = 500L

internal fun buildInitialFeedState(
    episodes: ImmutableList<DramaEpisode>,
    startIndex: Int,
): DramaFeedUiState {
    val startEpisode = episodes.getOrNull(startIndex)
    val rawSavedPos = startEpisode?.let { CoreVideo.getProgress(it.id).coerceAtLeast(0L) } ?: 0L
    val savedPos =
        if (startEpisode != null && isValidResumeBreakpoint(startEpisode, rawSavedPos)) rawSavedPos else 0L
    val initialPosMap =
        if (startEpisode != null && savedPos > 0L) persistentMapOf(startEpisode.id to savedPos) else persistentMapOf()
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

internal fun computeCachedEpisodeIds(episodes: List<DramaEpisode>) =
    episodes.filter { CoreVideo.isCached(it.videoUrl) }.map { it.id }.toImmutableSet()

internal fun resolveBestSavedProgressMs(
    episodeId: String,
    state: DramaFeedUiState,
): Long {
    val inMemory = state.progressMap[episodeId]?.positionMs?.takeIf { it > MIN_VALID_BREAKPOINT_MS } ?: 0L
    val stored = CoreVideo.getProgress(episodeId).coerceAtLeast(0L).takeIf { it > MIN_VALID_BREAKPOINT_MS } ?: 0L
    return maxOf(inMemory, stored)
}

internal fun isValidResumeBreakpoint(
    episode: DramaEpisode,
    positionMs: Long,
): Boolean =
    positionMs > MIN_VALID_BREAKPOINT_MS &&
        (episode.durationMs <= 0L || positionMs < episode.durationMs - COMPLETED_RESET_MARGIN_MS)

internal fun resolveResumePositionMs(
    episode: DramaEpisode,
    state: DramaFeedUiState,
): Long {
    val best = resolveBestSavedProgressMs(episode.id, state)
    return if (isValidResumeBreakpoint(episode, best)) best else 0L
}

internal fun resolveEffectiveScrubPositionMs(
    state: DramaFeedUiState,
    episodeId: String,
    rawPositionMs: Long,
): Pair<Long, Long> {
    val currentEpisode = state.episodes.firstOrNull { it.id == episodeId }
    val prevProgress = state.progressMap[episodeId] ?: DramaPlaybackProgress()
    val durationMs = prevProgress.durationMs.takeIf { it > 0L } ?: currentEpisode?.durationMs ?: 0L
    val clamped =
        if (durationMs > 0L) rawPositionMs.coerceIn(0L, durationMs) else rawPositionMs.coerceAtLeast(0L)
    return clamped to durationMs
}

internal fun saveValidDramaBreakpoint(
    episodeId: String,
    positionMs: Long,
    durationMs: Long,
    source: String,
    lastSavedPositionsMs: MutableMap<String, Long>,
): Boolean {
    if (positionMs <= MIN_VALID_BREAKPOINT_MS) {
        CoreLog.d(
            LogTags.VIDEO,
            "DramaFeed saveProgress skipped ep=$episodeId pos=${positionMs}ms <= ${MIN_VALID_BREAKPOINT_MS}ms ($source)",
        )
        return false
    }
    lastSavedPositionsMs[episodeId] = positionMs
    CoreVideo.saveProgress(videoId = episodeId, positionMs = positionMs, durationMs = durationMs)
    CoreLog.i(LogTags.VIDEO, "DramaFeed saveProgress ep=$episodeId pos=${positionMs}ms dur=${durationMs}ms source=$source")
    return true
}

internal fun canAutoHideDramaControls(
    state: DramaFeedUiState,
    isHostPlaybackAllowed: Boolean,
    isBlockingModalOpen: Boolean,
): Boolean {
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

internal fun recordPauseWatchHistorySnapshot(
    repository: DramaUserStateRepository,
    episode: DramaEpisode,
    progress: DramaPlaybackProgress?,
    explicitCompleted: Boolean = false,
    preferredScope: CoroutineScope? = null,
) {
    val rawPosMs = progress?.positionMs?.takeIf { it > 0L } ?: 0L
    val bestPosMs = maxOf(rawPosMs, CoreVideo.getProgress(episode.id).coerceAtLeast(0L))
    if (bestPosMs <= MIN_VALID_BREAKPOINT_MS) return
    val durationMs = maxOf(progress?.durationMs ?: 0L, episode.durationMs)
    repository.recordWatchHistoryAsync(
        episode = episode,
        positionMs = bestPosMs,
        durationMs = durationMs,
        isCompleted = explicitCompleted,
        preferredScope = preferredScope,
    )
}

internal fun observeDramaUserStates(
    scope: CoroutineScope,
    repository: DramaUserStateRepository,
    mutableUiState: MutableStateFlow<DramaFeedUiState>,
    logSpeedRestore: Boolean,
) {
    var loggedInitialSpeed = false
    scope.launch {
        repository.followedDramaIdsFlow.collect { followed ->
            mutableUiState.update { state -> state.copy(followedDramaIds = followed) }
        }
    }
    scope.launch {
        repository.likedEpisodeIdsFlow.collect { liked ->
            mutableUiState.update { state -> state.copy(likedIds = liked) }
        }
    }
    scope.launch {
        repository.playbackSpeedFlow.collect { restoredSpeed ->
            mutableUiState.update { state -> state.copy(playbackSpeed = restoredSpeed) }
            if (!loggedInitialSpeed && logSpeedRestore) {
                loggedInitialSpeed = true
                CoreLog.i(
                    LogTags.VIDEO,
                    "DramaFeed restored playbackSpeed=${formatPlaybackSpeed(restoredSpeed)}, " +
                        "autoPlayNext=${mutableUiState.value.autoPlayNext}",
                )
            }
        }
    }
    scope.launch {
        repository.autoPlayNextFlow.collect { restoredAutoPlay ->
            mutableUiState.update { state -> state.copy(autoPlayNext = restoredAutoPlay) }
        }
    }
    scope.launch {
        repository.watchHistoryFlow.collect { history ->
            mutableUiState.update { state -> state.copy(watchedEpisodeIds = buildWatchedEpisodeIdSet(history)) }
        }
    }
}

internal fun remapFeedUiStateAfterEpisodeFilter(
    currentState: DramaFeedUiState,
    visibleEpisodes: ImmutableList<DramaEpisode>,
    preferredEpisodeId: String?,
    repository: DramaUserStateRepository,
): DramaFeedUiState {
    val desiredId = preferredEpisodeId ?: currentState.episodes.getOrNull(currentState.activeIndex)?.id
    val mappedIndex = desiredId?.let { id -> visibleEpisodes.indexOfFirst { it.id == id } }?.takeIf { it >= 0 } ?: 0
    val target = visibleEpisodes.getOrNull(mappedIndex)
    if (target != null) {
        repository.markActiveEpisode(target.id)
        CoreVideo.preloadBidirectional(
            prevUrl = visibleEpisodes.getOrNull(mappedIndex - 1)?.videoUrl,
            nextUrl = visibleEpisodes.getOrNull(mappedIndex + 1)?.videoUrl,
        )
    }
    val restoredPosMs = target?.let { resolveResumePositionMs(it, currentState) } ?: 0L
    val nextPrompt =
        if (target != null && restoredPosMs > MIN_VALID_BREAKPOINT_MS) {
            DramaResumePrompt(episodeId = target.id, positionMs = restoredPosMs)
        } else {
            null
        }
    return currentState.copy(
        episodes = visibleEpisodes,
        activeIndex = mappedIndex,
        cachedIds = computeCachedEpisodeIds(visibleEpisodes),
        resumePrompt = nextPrompt,
    )
}
