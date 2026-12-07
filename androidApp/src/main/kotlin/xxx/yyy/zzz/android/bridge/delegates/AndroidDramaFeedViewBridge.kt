package xxx.yyy.zzz.android.bridge.delegates

import android.content.Context
import android.content.ContextWrapper
import android.os.Handler
import android.os.Looper
import android.view.View
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.LifecycleOwner
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import com.kit.video.feed.FeedCoverPlayerView
import com.kit.video.feed.FeedMicroProgressBar
import com.kit.video.feed.FeedPlayerManager
import xxx.yyy.zzz.core.log.CoreLog
import xxx.yyy.zzz.core.log.LogTags
import xxx.yyy.zzz.core.ui.nativehost.AndroidNativeViewBinding
import xxx.yyy.zzz.core.ui.nativehost.NativeViewRegistry
import xxx.yyy.zzz.core.ui.nativehost.NativeViewRequest
import xxx.yyy.zzz.core.video.CoreVideo
import xxx.yyy.zzz.core.video.DramaFeedPlayerController
import xxx.yyy.zzz.core.video.DramaFeedPlayerRegistry
import xxx.yyy.zzz.core.video.DramaFeedViewTypes
import xxx.yyy.zzz.core.video.DramaPlaybackProgress

private const val PROGRESS_POLL_INTERVAL_MS = 200L
private const val ULTRA_WIDE_FIT_ASPECT_THRESHOLD = 2.4f
private const val DEFAULT_PLAYBACK_SPEED = 1.0f

/**
 * 根据视频实际宽高比选择短剧播放填充模式：
 * 9:16 竖屏及常规 16:9/4:3/1:1 视频采用等比裁剪铺满（`RESIZE_MODE_ZOOM`，对齐 iOS `resizeAspectFill`）；
 * 超过 2.4:1 的超宽幅或未知分辨率回退为 `RESIZE_MODE_FIT`，避免过度裁切或拉伸变形。
 */
@OptIn(UnstableApi::class)
internal fun resolveFeedResizeMode(
    videoWidth: Int,
    videoHeight: Int,
    pixelWidthHeightRatio: Float = 1f,
): Int {
    val hasValidSize = videoWidth > 0 && videoHeight > 0
    val safePixelRatio = if (pixelWidthHeightRatio > 0f) pixelWidthHeightRatio else 1f
    val aspectRatio =
        if (hasValidSize) {
            (videoWidth.toFloat() * safePixelRatio) / videoHeight.toFloat()
        } else {
            ULTRA_WIDE_FIT_ASPECT_THRESHOLD + 1f
        }
    return if (hasValidSize && aspectRatio <= ULTRA_WIDE_FIT_ASPECT_THRESHOLD) {
        AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    } else {
        AspectRatioFrameLayout.RESIZE_MODE_FIT
    }
}

/**
 * Android 短剧竖滑 Feed 原生视图桥接器。
 * 在宿主层将 `VideoKit` 的 `FeedPlayerManager`、`FeedCoverPlayerView` 与 `FeedMicroProgressBar`
 * 注册至 `:core:ui` 的 [NativeViewRegistry]，供 `:core:video` 与 `:features:drama` 跨端复用。
 */
internal object AndroidDramaFeedViewBridge {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeManagerCount: Int = 0

    /** 注册短剧播放器与底部微型进度条原生工厂（幂等可重入）。 */
    fun register() {
        registerFeedPlayerFactory()
        registerMicroProgressBarFactory()
        CoreLog.i(LogTags.VIDEO, "AndroidDramaFeedViewBridge registered native feed factories.")
    }

    @OptIn(UnstableApi::class)
    private fun registerFeedPlayerFactory() {
        NativeViewRegistry.register(DramaFeedViewTypes.FEED_PLAYER) { context, request ->
            val coverView =
                FeedCoverPlayerView(context).apply {
                    clipChildren = true
                    clipToPadding = true
                    clipToOutline = true
                    applyPlayerResizeMode(this, AspectRatioFrameLayout.RESIZE_MODE_ZOOM)
                }
            val session =
                FeedPageSession(
                    instanceKey = request.instanceKey,
                    coverView = coverView,
                    initialRequest = request,
                    mainHandler = mainHandler,
                )
            DramaFeedPlayerRegistry.attachController(request.instanceKey, session.controller)
            session.applyRequest(request)

            AndroidNativeViewBinding(
                view = coverView,
                onUpdate = { nextRequest -> session.applyRequest(nextRequest) },
                onRelease = { session.release() },
            )
        }
    }

    private fun registerMicroProgressBarFactory() {
        NativeViewRegistry.register(DramaFeedViewTypes.MICRO_PROGRESS_BAR) { context, initialRequest ->
            val stateHolder = MicroProgressBarStateHolder(initialRequest)
            val composeView =
                ComposeView(context).apply {
                    setContent {
                        FeedMicroProgressBar(
                            currentPositionMs = stateHolder.positionMs,
                            bufferedPositionMs = stateHolder.bufferedMs,
                            durationMs = stateHolder.durationMs,
                            onSeekTo = { targetMs ->
                                DramaFeedPlayerRegistry.dispatchSeek(initialRequest.instanceKey, targetMs)
                            },
                        )
                    }
                }

            AndroidNativeViewBinding(
                view = composeView,
                onUpdate = { nextRequest -> stateHolder.update(nextRequest) },
            )
        }
    }

    /**
     * 按视图实例绑定的短剧单页播放会话，在页面失活、视图 detach 或释放时幂等销毁独立 [FeedPlayerManager]。
     */
    private class FeedPageSession(
        private val instanceKey: String,
        private val coverView: FeedCoverPlayerView,
        initialRequest: NativeViewRequest,
        private val mainHandler: Handler,
    ) {
        private var currentRequest: NativeViewRequest = initialRequest
        private var feedManager: FeedPlayerManager? = null
        private var currentVideoUrl: String = ""
        private var playbackSpeed: Float =
            initialRequest.params[DramaFeedViewTypes.PARAM_PLAYBACK_SPEED]
                ?.toFloatOrNull()
                ?.takeIf { it > 0f }
                ?: DEFAULT_PLAYBACK_SPEED
        private var isActivePage: Boolean = false
        private var hasAppliedInitialSeek: Boolean = false
        private var hasDispatchedCompletion: Boolean = false
        private var pendingSeekMs: Long = 0L
        private var isBuffering: Boolean = false
        private var isPolling: Boolean = false
        private var isReleased: Boolean = false

        private val progressPollRunnable =
            object : Runnable {
                override fun run() {
                    if (!isPolling) return
                    dispatchCurrentProgress()
                    mainHandler.postDelayed(this, PROGRESS_POLL_INTERVAL_MS)
                }
            }

        private val attachListener =
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    val shouldRestoreOnAttach = !isReleased && isActivePage && feedManager == null
                    if (shouldRestoreOnAttach && currentVideoUrl.isNotBlank()) {
                        val resumePosMs =
                            currentRequest.params[DramaFeedViewTypes.PARAM_INITIAL_POSITION_MS]
                                ?.toLongOrNull() ?: 0L
                        activate(videoUrl = currentVideoUrl, initialPositionMs = resumePosMs)
                    }
                }

                override fun onViewDetachedFromWindow(v: View) {
                    destroyManager(reason = "detach")
                }
            }

        val controller: DramaFeedPlayerController =
            object : DramaFeedPlayerController {
                override fun play() {
                    if (isReleased) return
                    val url = currentRequest.params[DramaFeedViewTypes.PARAM_VIDEO_URL].orEmpty()
                    val existing = feedManager
                    if (existing != null && currentVideoUrl == url) {
                        isActivePage = true
                        hasDispatchedCompletion = false
                        if (existing.exoPlayer?.playbackState == Player.STATE_ENDED) {
                            existing.seekTo(0L)
                        }
                        existing.play()
                        dispatchCurrentProgress()
                        startPolling()
                    } else if (url.isNotBlank()) {
                        activate(videoUrl = url, initialPositionMs = 0L)
                    }
                }

                override fun pause() {
                    feedManager?.pause()
                    stopPolling()
                    dispatchCurrentProgress(forcePlaying = false)
                }

                override fun seekTo(positionMs: Long) {
                    hasDispatchedCompletion = false
                    feedManager?.seekTo(positionMs)
                    dispatchCurrentProgress()
                }

                override fun setPlaybackSpeed(factor: Float) {
                    applyPlaybackSpeed(factor = factor, logChange = true)
                }

                override fun preloadNext(
                    nextUrl: String?,
                    prevUrl: String?,
                ) {
                    val manager = feedManager
                    if (manager != null) {
                        manager.preloadBidirectional(prevUrl, nextUrl)
                    } else {
                        CoreVideo.preloadBidirectional(prevUrl = prevUrl, nextUrl = nextUrl)
                    }
                }
            }

        init {
            coverView.addOnAttachStateChangeListener(attachListener)
        }

        fun applyRequest(updatedRequest: NativeViewRequest) {
            if (isReleased) return
            currentRequest = updatedRequest
            val videoUrl = updatedRequest.params[DramaFeedViewTypes.PARAM_VIDEO_URL].orEmpty()
            val isActive = updatedRequest.params[DramaFeedViewTypes.PARAM_IS_ACTIVE]?.toBooleanStrictOrNull() == true
            val initialPosMs = updatedRequest.params[DramaFeedViewTypes.PARAM_INITIAL_POSITION_MS]?.toLongOrNull() ?: 0L
            val requestedSpeed =
                updatedRequest.params[DramaFeedViewTypes.PARAM_PLAYBACK_SPEED]
                    ?.toFloatOrNull()
                    ?.takeIf { it > 0f }
            if (requestedSpeed != null && requestedSpeed != playbackSpeed) {
                applyPlaybackSpeed(factor = requestedSpeed, logChange = true)
            }

            if (isActive && videoUrl.isNotBlank()) {
                val urlChanged = currentVideoUrl != videoUrl
                if (!isActivePage || urlChanged || feedManager == null) {
                    activate(videoUrl = videoUrl, initialPositionMs = initialPosMs)
                }
            } else if (!isActive && isActivePage) {
                deactivate()
            }
        }

        fun release() {
            if (isReleased) return
            isReleased = true
            isActivePage = false
            coverView.removeOnAttachStateChangeListener(attachListener)
            DramaFeedPlayerRegistry.detachController(instanceKey)
            destroyManager(reason = "release")
        }

        @OptIn(UnstableApi::class)
        private fun activate(
            videoUrl: String,
            initialPositionMs: Long,
        ) {
            val manager = ensureFeedManager() ?: return
            if (currentVideoUrl != videoUrl) {
                hasAppliedInitialSeek = false
            }
            hasDispatchedCompletion = false
            isActivePage = true
            currentVideoUrl = videoUrl
            pendingSeekMs =
                if (!hasAppliedInitialSeek && initialPositionMs > 0L) {
                    hasAppliedInitialSeek = true
                    initialPositionMs
                } else {
                    0L
                }
            isBuffering = true

            manager.playVideoFromCoverView(coverView, videoUrl)
            applyPlaybackSpeed(factor = playbackSpeed, logChange = true)
            val currentSize = manager.exoPlayer?.videoSize
            val resizeMode =
                if (currentSize != null && currentSize.width > 0 && currentSize.height > 0) {
                    resolveFeedResizeMode(
                        videoWidth = currentSize.width,
                        videoHeight = currentSize.height,
                        pixelWidthHeightRatio = currentSize.pixelWidthHeightRatio,
                    )
                } else {
                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                }
            applyPlayerResizeMode(coverView, resizeMode)
            if (pendingSeekMs > 0L && manager.exoPlayer?.playbackState == Player.STATE_READY) {
                val seekTarget = pendingSeekMs
                pendingSeekMs = 0L
                manager.seekTo(seekTarget)
                CoreLog.d(LogTags.VIDEO, "AndroidFeed immediate seekTo=${seekTarget}ms")
            }
            startPolling()
            CoreLog.i(
                LogTags.VIDEO,
                "AndroidFeed activated: key=$instanceKey, initialPos=$pendingSeekMs, active=$activeManagerCount",
            )
        }

        private fun deactivate() {
            isActivePage = false
            hasAppliedInitialSeek = false
            pendingSeekMs = 0L
            dispatchCurrentProgress(forcePlaying = false)
            destroyManager(reason = "deactivate")
        }

        private fun destroyManager(reason: String) {
            stopPolling()
            val manager = feedManager
            feedManager = null
            if (manager != null) {
                manager.destroy()
                activeManagerCount = (activeManagerCount - 1).coerceAtLeast(0)
                CoreLog.i(
                    LogTags.VIDEO,
                    "AndroidFeed destroyed: key=$instanceKey, reason=$reason, active=$activeManagerCount",
                )
            }
            coverView.playerView.player = null
            coverView.resetPlayerState()
        }

        private fun ensureFeedManager(): FeedPlayerManager? {
            val existing = feedManager
            if (existing != null) return existing
            val lifecycleOwner = findLifecycleOwner(coverView.context)
            val created =
                lifecycleOwner?.let { owner ->
                    FeedPlayerManager(
                        lifecycleOwner = owner,
                        context = coverView.context,
                        loop = false,
                        listener = createPlayerListener(),
                    ).also {
                        feedManager = it
                        activeManagerCount += 1
                    }
                }
            return created
        }

        private fun createPlayerListener(): Player.Listener =
            object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    isBuffering = playbackState == Player.STATE_BUFFERING
                    if (playbackState == Player.STATE_READY && pendingSeekMs > 0L) {
                        val seekTarget = pendingSeekMs
                        pendingSeekMs = 0L
                        feedManager?.seekTo(seekTarget)
                        CoreLog.d(LogTags.VIDEO, "AndroidFeed resumed seekTo=${seekTarget}ms")
                    }
                    if (playbackState == Player.STATE_ENDED && !hasDispatchedCompletion) {
                        handlePlaybackCompleted()
                        return
                    }
                    dispatchCurrentProgress()
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    dispatchCurrentProgress()
                }

                override fun onVideoSizeChanged(videoSize: VideoSize) {
                    if (videoSize.width > 0 && videoSize.height > 0) {
                        val mode =
                            resolveFeedResizeMode(
                                videoWidth = videoSize.width,
                                videoHeight = videoSize.height,
                                pixelWidthHeightRatio = videoSize.pixelWidthHeightRatio,
                            )
                        applyPlayerResizeMode(coverView, mode)
                    }
                }
            }

        private fun handlePlaybackCompleted() {
            hasDispatchedCompletion = true
            stopPolling()
            val manager = feedManager
            val durationMs = manager?.getDuration()?.coerceAtLeast(0L) ?: 0L
            val positionMs = maxOf(manager?.getCurrentPosition()?.coerceAtLeast(0L) ?: 0L, durationMs)
            DramaFeedPlayerRegistry.dispatchProgress(
                instanceKey,
                DramaPlaybackProgress(
                    positionMs = positionMs,
                    bufferedMs = manager?.getBufferedPosition()?.coerceAtLeast(0L) ?: positionMs,
                    durationMs = durationMs,
                    isPlaying = false,
                    isBuffering = false,
                ),
            )
            CoreLog.i(LogTags.VIDEO, "AndroidFeed completed: key=$instanceKey, duration=${durationMs}ms")
            DramaFeedPlayerRegistry.dispatchCompleted(instanceKey)
        }

        private fun startPolling() {
            if (isPolling) return
            isPolling = true
            mainHandler.removeCallbacks(progressPollRunnable)
            mainHandler.post(progressPollRunnable)
        }

        private fun stopPolling() {
            isPolling = false
            mainHandler.removeCallbacks(progressPollRunnable)
        }

        /**
         * 在当前活跃会话内调整倍速（不重建 [FeedPlayerManager] 会话）。
         *
         * 1.0.3 起由 `FeedPlayerManager` 自己持有 `playbackSpeed`，换集/重建播放器后自动 re-apply；
         * 因 `FeedPlayerManager` 为 per-manager 实例，宿主在每次创建新 manager 并开始播放时主动调用 `setSpeed` 同步当前倍速。
         */
        private fun applyPlaybackSpeed(
            factor: Float,
            logChange: Boolean,
        ) {
            if (!factor.isFinite() || factor <= 0f) return
            playbackSpeed = factor
            val manager = feedManager ?: return
            manager.setSpeed(playbackSpeed)
            if (logChange) {
                CoreLog.i(LogTags.VIDEO, "AndroidFeed speed applied: key=$instanceKey, speed=${manager.currentSpeed}")
            }
        }

        private fun dispatchCurrentProgress(forcePlaying: Boolean? = null) {
            val manager = feedManager ?: return
            val progress =
                DramaPlaybackProgress(
                    positionMs = manager.getCurrentPosition().coerceAtLeast(0L),
                    bufferedMs = manager.getBufferedPosition().coerceAtLeast(0L),
                    durationMs = manager.getDuration().coerceAtLeast(0L),
                    isPlaying = forcePlaying ?: manager.isPlaying(),
                    isBuffering = isBuffering,
                )
            DramaFeedPlayerRegistry.dispatchProgress(instanceKey, progress)
        }
    }

    private tailrec fun findLifecycleOwner(context: Context): LifecycleOwner? =
        when (context) {
            is LifecycleOwner -> context
            is ContextWrapper -> findLifecycleOwner(context.baseContext)
            else -> null
        }

    @OptIn(UnstableApi::class)
    private fun applyPlayerResizeMode(
        coverView: FeedCoverPlayerView,
        resizeMode: Int,
    ) {
        coverView.playerView.resizeMode = resizeMode
    }

    private class MicroProgressBarStateHolder(
        initialRequest: NativeViewRequest,
    ) {
        var positionMs by mutableLongStateOf(
            initialRequest.params[DramaFeedViewTypes.PARAM_POSITION_MS]?.toLongOrNull() ?: 0L,
        )
        var bufferedMs by mutableLongStateOf(
            initialRequest.params[DramaFeedViewTypes.PARAM_BUFFERED_MS]?.toLongOrNull() ?: 0L,
        )
        var durationMs by mutableLongStateOf(
            initialRequest.params[DramaFeedViewTypes.PARAM_DURATION_MS]?.toLongOrNull() ?: 0L,
        )

        fun update(request: NativeViewRequest) {
            positionMs = request.params[DramaFeedViewTypes.PARAM_POSITION_MS]?.toLongOrNull() ?: 0L
            bufferedMs = request.params[DramaFeedViewTypes.PARAM_BUFFERED_MS]?.toLongOrNull() ?: 0L
            durationMs = request.params[DramaFeedViewTypes.PARAM_DURATION_MS]?.toLongOrNull() ?: 0L
        }
    }
}
