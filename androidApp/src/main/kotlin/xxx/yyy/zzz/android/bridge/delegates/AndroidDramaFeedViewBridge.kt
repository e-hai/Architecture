package xxx.yyy.zzz.android.bridge.delegates

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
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
import xxx.yyy.zzz.core.video.DramaFeedPlayerController
import xxx.yyy.zzz.core.video.DramaFeedPlayerRegistry
import xxx.yyy.zzz.core.video.DramaFeedViewTypes
import xxx.yyy.zzz.core.video.DramaPlaybackProgress

private const val PROGRESS_POLL_INTERVAL_MS = 200L
private const val ULTRA_WIDE_FIT_ASPECT_THRESHOLD = 2.4f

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
    private val attachedKeys = mutableSetOf<String>()
    private val resumedKeys = mutableSetOf<String>()

    private val sharedLifecycleOwner = FallbackLifecycleOwner()
    private var playerManager: FeedPlayerManager? = null
    private var activeInstanceKey: String? = null
    private var activeVideoUrl: String? = null
    private var activeCoverView: FeedCoverPlayerView? = null
    private var pendingSeekMs: Long = 0L
    private var isBuffering: Boolean = false
    private var isPolling: Boolean = false

    private val progressPollRunnable =
        object : Runnable {
            override fun run() {
                if (!isPolling) return
                dispatchCurrentProgress()
                mainHandler.postDelayed(this, PROGRESS_POLL_INTERVAL_MS)
            }
        }

    /** 注册短剧播放器与底部微型进度条原生工厂（幂等可重入）。 */
    fun register() {
        registerFeedPlayerFactory()
        registerMicroProgressBarFactory()
        CoreLog.i(LogTags.VIDEO, "AndroidDramaFeedViewBridge registered native feed factories.")
    }

    private fun registerFeedPlayerFactory() {
        NativeViewRegistry.register(DramaFeedViewTypes.FEED_PLAYER) { context, request ->
            val coverView =
                FeedCoverPlayerView(context).apply {
                    clipChildren = true
                    clipToPadding = true
                    clipToOutline = true
                    applyPlayerResizeMode(this, AspectRatioFrameLayout.RESIZE_MODE_ZOOM)
                }
            var currentRequest = request
            var lastActiveState: Boolean? = null

            val controller =
                createController(
                    instanceKey = request.instanceKey,
                    coverView = coverView,
                    currentUrlProvider = {
                        currentRequest.params[DramaFeedViewTypes.PARAM_VIDEO_URL].orEmpty()
                    },
                )

            fun applyRequest(updatedRequest: NativeViewRequest) {
                currentRequest = updatedRequest
                val videoUrl = updatedRequest.params[DramaFeedViewTypes.PARAM_VIDEO_URL].orEmpty()
                val isActive = updatedRequest.params[DramaFeedViewTypes.PARAM_IS_ACTIVE]?.toBooleanStrictOrNull() == true
                val initialPosMs = updatedRequest.params[DramaFeedViewTypes.PARAM_INITIAL_POSITION_MS]?.toLongOrNull() ?: 0L

                if (isActive && videoUrl.isNotBlank()) {
                    val isDifferentPlay =
                        activeInstanceKey != updatedRequest.instanceKey || activeVideoUrl != videoUrl
                    if (isDifferentPlay || lastActiveState != true) {
                        activatePage(
                            context = context,
                            instanceKey = updatedRequest.instanceKey,
                            coverView = coverView,
                            videoUrl = videoUrl,
                            initialPositionMs = initialPosMs,
                        )
                    }
                } else if (!isActive && lastActiveState == true) {
                    deactivatePage(updatedRequest.instanceKey)
                }
                lastActiveState = isActive
            }

            attachedKeys.add(request.instanceKey)
            DramaFeedPlayerRegistry.attachController(request.instanceKey, controller)
            applyRequest(request)

            AndroidNativeViewBinding(
                view = coverView,
                onUpdate = { nextRequest -> applyRequest(nextRequest) },
                onRelease = { releasePage(request.instanceKey, coverView) },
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

    private fun createController(
        instanceKey: String,
        coverView: FeedCoverPlayerView,
        currentUrlProvider: () -> String,
    ): DramaFeedPlayerController =
        object : DramaFeedPlayerController {
            override fun play() {
                val manager = ensurePlayerManager(coverView.context)
                val url = currentUrlProvider()
                if (activeInstanceKey == instanceKey && activeVideoUrl == url) {
                    manager.play()
                    dispatchCurrentProgress()
                    startPolling()
                } else if (url.isNotBlank()) {
                    activatePage(
                        context = coverView.context,
                        instanceKey = instanceKey,
                        coverView = coverView,
                        videoUrl = url,
                        initialPositionMs = 0L,
                    )
                }
            }

            override fun pause() {
                if (activeInstanceKey == instanceKey) {
                    playerManager?.pause()
                    stopPolling()
                    dispatchCurrentProgress(forcePlaying = false)
                }
            }

            override fun seekTo(positionMs: Long) {
                if (activeInstanceKey == instanceKey) {
                    playerManager?.seekTo(positionMs)
                    dispatchCurrentProgress()
                }
            }

            override fun preloadNext(
                nextUrl: String?,
                prevUrl: String?,
            ) {
                playerManager?.preloadBidirectional(prevUrl, nextUrl)
            }
        }

    private fun ensurePlayerManager(context: Context): FeedPlayerManager {
        val existing = playerManager
        if (existing != null) return existing

        val appContext = context.applicationContext ?: context
        val listener =
            object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    isBuffering = playbackState == Player.STATE_BUFFERING
                    if (playbackState == Player.STATE_READY && pendingSeekMs > 0L) {
                        val seekTarget = pendingSeekMs
                        pendingSeekMs = 0L
                        playerManager?.seekTo(seekTarget)
                        CoreLog.d(LogTags.VIDEO, "AndroidFeed resumed seekTo=${seekTarget}ms")
                    }
                    dispatchCurrentProgress()
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    dispatchCurrentProgress()
                }

                override fun onVideoSizeChanged(videoSize: VideoSize) {
                    val coverView = activeCoverView ?: return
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

        val created =
            FeedPlayerManager(
                lifecycleOwner = sharedLifecycleOwner,
                context = appContext,
                loop = true,
                listener = listener,
            )
        playerManager = created
        return created
    }

    private fun activatePage(
        context: Context,
        instanceKey: String,
        coverView: FeedCoverPlayerView,
        videoUrl: String,
        initialPositionMs: Long,
    ) {
        val manager = ensurePlayerManager(context)
        if (activeInstanceKey != null && activeInstanceKey != instanceKey) {
            manager.pause()
        }
        activeInstanceKey = instanceKey
        activeVideoUrl = videoUrl
        activeCoverView = coverView
        pendingSeekMs = if (resumedKeys.add(instanceKey) && initialPositionMs > 0L) initialPositionMs else 0L
        isBuffering = true

        manager.playVideoFromCoverView(coverView, videoUrl)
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
        CoreLog.i(LogTags.VIDEO, "AndroidFeed activated: key=$instanceKey, initialPos=$pendingSeekMs")
    }

    private fun deactivatePage(instanceKey: String) {
        resumedKeys.remove(instanceKey)
        if (activeInstanceKey == instanceKey) {
            playerManager?.pause()
            stopPolling()
            dispatchCurrentProgress(forcePlaying = false)
        }
    }

    private fun releasePage(
        instanceKey: String,
        coverView: FeedCoverPlayerView,
    ) {
        DramaFeedPlayerRegistry.detachController(instanceKey)
        attachedKeys.remove(instanceKey)
        resumedKeys.remove(instanceKey)

        if (activeInstanceKey == instanceKey) {
            playerManager?.pause()
            stopPolling()
            activeInstanceKey = null
            activeVideoUrl = null
            activeCoverView = null
        }
        coverView.playerView.player = null
        coverView.resetPlayerState()

        if (attachedKeys.isEmpty()) {
            playerManager?.pause()
            stopPolling()
            CoreLog.d(LogTags.VIDEO, "AndroidDramaFeedViewBridge paused warm FeedPlayerManager.")
        }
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

    private fun dispatchCurrentProgress(forcePlaying: Boolean? = null) {
        val key = activeInstanceKey ?: return
        val manager = playerManager ?: return
        val progress =
            DramaPlaybackProgress(
                positionMs = manager.getCurrentPosition().coerceAtLeast(0L),
                bufferedMs = manager.getBufferedPosition().coerceAtLeast(0L),
                durationMs = manager.getDuration().coerceAtLeast(0L),
                isPlaying = forcePlaying ?: manager.isPlaying(),
                isBuffering = isBuffering,
            )
        DramaFeedPlayerRegistry.dispatchProgress(key, progress)
    }

    @OptIn(UnstableApi::class)
    private fun applyPlayerResizeMode(
        coverView: FeedCoverPlayerView,
        resizeMode: Int,
    ) {
        coverView.playerView.resizeMode = resizeMode
    }

    private class FallbackLifecycleOwner : LifecycleOwner {
        private val registry =
            LifecycleRegistry(this).apply {
                currentState = Lifecycle.State.RESUMED
            }

        override val lifecycle: Lifecycle = registry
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
