package xxx.yyy.zzz.core.video

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.collections.immutable.persistentMapOf
import xxx.yyy.zzz.core.ui.nativehost.NativeViewHost
import xxx.yyy.zzz.core.ui.nativehost.NativeViewRequest

private const val DEFAULT_MICRO_BAR_HEIGHT_DP = 2
private const val PROGRESS_FULL_PERCENT = 1.0f
private const val FALLBACK_TEXT_ALPHA = 0.65f
private const val MICRO_BAR_TRACK_ALPHA = 0.25f
private const val MICRO_BAR_BUFFER_ALPHA = 0.45f
private const val MICRO_BAR_FILL_ALPHA = 0.95f

/**
 * 短剧竖滑 Feed 原生视图注册标识与参数键常量定义。
 */
object DramaFeedViewTypes {
    const val FEED_PLAYER: String = "drama_feed_player"
    const val MICRO_PROGRESS_BAR: String = "drama_feed_micro_progress_bar"

    const val PARAM_VIDEO_URL: String = "video_url"
    const val PARAM_IS_ACTIVE: String = "is_active"
    const val PARAM_INITIAL_POSITION_MS: String = "initial_position_ms"
    const val PARAM_EPISODE_ID: String = "episode_id"
    const val PARAM_POSITION_MS: String = "position_ms"
    const val PARAM_BUFFERED_MS: String = "buffered_ms"
    const val PARAM_DURATION_MS: String = "duration_ms"
    const val PARAM_PLAYBACK_SPEED: String = "playback_speed"
}

/**
 * 短剧播放实时进度快照（不可变数据模型）。
 *
 * @property positionMs 当前播放位置毫秒数
 * @property bufferedMs 当前已缓冲位置毫秒数
 * @property durationMs 当前视频总时长毫秒数
 * @property isPlaying 当前是否处于播放中状态
 * @property isBuffering 当前是否处于缓冲等待状态
 */
@Immutable
data class DramaPlaybackProgress(
    val positionMs: Long = 0L,
    val bufferedMs: Long = 0L,
    val durationMs: Long = 0L,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
)

/**
 * 双端原生短视频播放器控制契约，由宿主视图工厂在视图创建时实现并绑定至 [DramaFeedPlayerRegistry]。
 */
interface DramaFeedPlayerController {
    /** 开始或恢复播放。 */
    fun play()

    /** 暂停当前播放。 */
    fun pause()

    /**
     * 精准跳转至指定播放位置。
     *
     * @param positionMs 目标播放毫秒数
     */
    fun seekTo(positionMs: Long)

    /**
     * 动态调整当前活跃播放会话的倍速（不重建会话）。
     *
     * @param factor 播放倍速因子（如 1.0f / 1.25f / 1.5f / 2.0f）
     */
    fun setPlaybackSpeed(factor: Float)

    /**
     * 触发下一集（及可选上一集）视频预加载。
     *
     * @param nextUrl 下一集视频 URL
     * @param prevUrl 上一集视频 URL
     */
    fun preloadNext(
        nextUrl: String?,
        prevUrl: String? = null,
    )
}

/**
 * 跨平台短剧 Feed 原生播放器控制与事件分发注册中心。
 * 遵循 ADR-0010 架构规范，保持 `:core:video` 纯 `commonMain` 契约，不直接依赖 Android/iOS 原生 SDK。
 */
object DramaFeedPlayerRegistry {
    private val controllers = mutableMapOf<String, DramaFeedPlayerController>()
    private val progressListeners = mutableMapOf<String, (DramaPlaybackProgress) -> Unit>()
    private val seekListeners = mutableMapOf<String, (Long) -> Unit>()
    private val completionListeners = mutableMapOf<String, () -> Unit>()

    /** 绑定指定 [instanceKey] 的原生播放器控制器实例。 */
    fun attachController(
        instanceKey: String,
        controller: DramaFeedPlayerController,
    ) {
        controllers[instanceKey] = controller
    }

    /** 解除指定 [instanceKey] 的原生播放器控制器绑定。 */
    fun detachController(instanceKey: String) {
        controllers.remove(instanceKey)
    }

    /** 注册指定播放实例的实时进度监听回调。 */
    fun registerProgressListener(
        instanceKey: String,
        listener: (DramaPlaybackProgress) -> Unit,
    ) {
        progressListeners[instanceKey] = listener
    }

    /** 注销指定播放实例的实时进度监听回调。 */
    fun unregisterProgressListener(instanceKey: String) {
        progressListeners.remove(instanceKey)
    }

    /** 由双端宿主回调最新播放进度快照。 */
    fun dispatchProgress(
        instanceKey: String,
        progress: DramaPlaybackProgress,
    ) {
        progressListeners[instanceKey]?.invoke(progress)
    }

    /** 注册底部微型进度条拖拽 Seek 回调。 */
    fun registerSeekListener(
        instanceKey: String,
        listener: (Long) -> Unit,
    ) {
        seekListeners[instanceKey] = listener
    }

    /** 注销底部微型进度条拖拽 Seek 回调。 */
    fun unregisterSeekListener(instanceKey: String) {
        seekListeners.remove(instanceKey)
    }

    /** 由双端宿主进度条回调用户拖拽后的目标位置毫秒数。 */
    fun dispatchSeek(
        instanceKey: String,
        targetPositionMs: Long,
    ) {
        seekListeners[instanceKey]?.invoke(targetPositionMs)
    }

    /** 注册或注销指定播放实例的单集播完回调（传入 null 表示注销）。 */
    fun setCompletionListener(
        instanceKey: String,
        listener: (() -> Unit)?,
    ) {
        if (listener == null) {
            completionListeners.remove(instanceKey)
        } else {
            completionListeners[instanceKey] = listener
        }
    }

    /** 由双端宿主回调单集自然播放结束事件。 */
    fun dispatchCompleted(instanceKey: String) {
        completionListeners[instanceKey]?.invoke()
    }

    /** 触发指定 [instanceKey] 开始/恢复播放。 */
    fun play(instanceKey: String) {
        controllers[instanceKey]?.play()
    }

    /** 触发指定 [instanceKey] 暂停播放。 */
    fun pause(instanceKey: String) {
        controllers[instanceKey]?.pause()
    }

    /** 触发指定 [instanceKey] 跳转到目标毫秒位置。 */
    fun seekTo(
        instanceKey: String,
        positionMs: Long,
    ) {
        controllers[instanceKey]?.seekTo(positionMs)
    }

    /** 触发指定 [instanceKey] 在当前会话内更新播放倍速。 */
    fun setPlaybackSpeed(
        instanceKey: String,
        factor: Float,
    ) {
        controllers[instanceKey]?.setPlaybackSpeed(factor)
    }

    /**
     * 触发邻接剧集预加载；若对应控制器已挂载则委托原生播放引擎预加载，否则回退至 [CoreVideo.preloadBidirectional]。
     */
    fun preloadNext(
        instanceKey: String,
        nextUrl: String?,
        prevUrl: String? = null,
    ) {
        val controller = controllers[instanceKey]
        if (controller != null) {
            controller.preloadNext(nextUrl = nextUrl, prevUrl = prevUrl)
        } else {
            CoreVideo.preloadBidirectional(prevUrl = prevUrl, nextUrl = nextUrl)
        }
    }

    /** 清理全部控制器与监听器（供单元测试隔离使用）。 */
    fun clearForTesting() {
        controllers.clear()
        progressListeners.clear()
        seekListeners.clear()
        completionListeners.clear()
    }
}

/**
 * 短剧单集播放器 Compose 操作句柄，向上层业务暴露稳定的 `play` / `pause` / `seekTo` / `preloadNext` API。
 *
 * @property instanceKey 当前剧集播放视图隔离键
 */
@Stable
class DramaFeedPlayerHandle(
    val instanceKey: String,
) {
    /** 启动或恢复当前剧集播放。 */
    fun play() = DramaFeedPlayerRegistry.play(instanceKey)

    /** 暂停当前剧集播放。 */
    fun pause() = DramaFeedPlayerRegistry.pause(instanceKey)

    /** 跳转至指定毫秒位置。 */
    fun seekTo(positionMs: Long) = DramaFeedPlayerRegistry.seekTo(instanceKey, positionMs)

    /** 动态设置当前播放实例的倍速。 */
    fun setPlaybackSpeed(factor: Float) = DramaFeedPlayerRegistry.setPlaybackSpeed(instanceKey, factor)

    /** 预加载相邻剧集视频资源。 */
    fun preloadNext(
        nextUrl: String?,
        prevUrl: String? = null,
    ) = DramaFeedPlayerRegistry.preloadNext(instanceKey = instanceKey, nextUrl = nextUrl, prevUrl = prevUrl)
}

/**
 * 记住绑定到指定 [instanceKey] 的短剧播放器控制句柄。
 */
@Composable
fun rememberDramaFeedPlayerHandle(instanceKey: String): DramaFeedPlayerHandle =
    remember(instanceKey) { DramaFeedPlayerHandle(instanceKey = instanceKey) }

/**
 * 跨平台短剧竖滑 Feed 播放器组件。
 * Android 端桥接 `VideoKit` `FeedCoverPlayerView + FeedPlayerManager`，iOS 端桥接 `VideoKit-iOS` `FeedItemPlayer + AVPlayerLayer`。
 *
 * @param videoUrl 视频播放地址
 * @param onProgress 播放进度与状态实时回调
 * @param modifier Compose 布局修饰符
 * @param instanceKey 多页 Pager 实例隔离键（默认取 `videoUrl`）
 * @param isActive 当前页是否为竖滑焦点页
 * @param initialPositionMs 断点续播起始毫秒数
 */
@Composable
fun DramaFeedPlayer(
    videoUrl: String,
    onProgress: (DramaPlaybackProgress) -> Unit,
    modifier: Modifier = Modifier,
    instanceKey: String = videoUrl,
    isActive: Boolean = true,
    initialPositionMs: Long = 0L,
    playbackSpeed: Float = 1.0f,
    onComplete: () -> Unit = {},
) {
    DisposableEffect(instanceKey, onProgress) {
        DramaFeedPlayerRegistry.registerProgressListener(instanceKey, onProgress)
        onDispose {
            DramaFeedPlayerRegistry.unregisterProgressListener(instanceKey)
        }
    }

    DisposableEffect(instanceKey, onComplete) {
        DramaFeedPlayerRegistry.setCompletionListener(instanceKey, onComplete)
        onDispose {
            DramaFeedPlayerRegistry.setCompletionListener(instanceKey, null)
        }
    }

    val request =
        remember(videoUrl, instanceKey, isActive, initialPositionMs, playbackSpeed) {
            NativeViewRequest(
                viewType = DramaFeedViewTypes.FEED_PLAYER,
                instanceKey = instanceKey,
                params =
                    persistentMapOf(
                        DramaFeedViewTypes.PARAM_VIDEO_URL to videoUrl,
                        DramaFeedViewTypes.PARAM_EPISODE_ID to instanceKey,
                        DramaFeedViewTypes.PARAM_IS_ACTIVE to isActive.toString(),
                        DramaFeedViewTypes.PARAM_INITIAL_POSITION_MS to initialPositionMs.toString(),
                        DramaFeedViewTypes.PARAM_PLAYBACK_SPEED to playbackSpeed.toString(),
                    ),
            )
        }

    NativeViewHost(
        request = request,
        modifier = modifier,
        fallback = { req ->
            Box(
                modifier = Modifier.fillMaxSize().background(Color.Black).testTag("drama_player_fallback"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "VideoKit Player Ready (${req.instanceKey})",
                    color = Color.White.copy(alpha = FALLBACK_TEXT_ALPHA),
                    fontSize = 12.sp,
                )
            }
        },
    )
}

/**
 * 跨平台短剧底部微型拖拽进度条组件。
 * Android / iOS 宿主分别渲染各自 `VideoKit` 原生 `FeedMicroProgressBar`，测试或未注册环境自动降级为纯 Compose 极细线。
 *
 * @param positionMs 当前播放位置毫秒数
 * @param bufferedMs 当前已缓冲位置毫秒数
 * @param durationMs 视频总时长毫秒数
 * @param onSeekTo 用户拖拽松手后回调目标毫秒数
 * @param modifier Compose 布局修饰符
 * @param instanceKey 多页 Pager 实例隔离键
 */
@Composable
fun DramaFeedMicroProgressBar(
    positionMs: Long,
    bufferedMs: Long,
    durationMs: Long,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
    instanceKey: String = "default",
) {
    DisposableEffect(instanceKey, onSeekTo) {
        DramaFeedPlayerRegistry.registerSeekListener(instanceKey, onSeekTo)
        onDispose {
            DramaFeedPlayerRegistry.unregisterSeekListener(instanceKey)
        }
    }

    val request =
        remember(instanceKey, positionMs, bufferedMs, durationMs) {
            NativeViewRequest(
                viewType = DramaFeedViewTypes.MICRO_PROGRESS_BAR,
                instanceKey = instanceKey,
                params =
                    persistentMapOf(
                        DramaFeedViewTypes.PARAM_POSITION_MS to positionMs.toString(),
                        DramaFeedViewTypes.PARAM_BUFFERED_MS to bufferedMs.toString(),
                        DramaFeedViewTypes.PARAM_DURATION_MS to durationMs.toString(),
                    ),
            )
        }

    NativeViewHost(
        request = request,
        modifier = modifier,
        fallback = {
            FallbackMicroProgressBar(
                positionMs = positionMs,
                bufferedMs = bufferedMs,
                durationMs = durationMs,
            )
        },
    )
}

@Composable
private fun FallbackMicroProgressBar(
    positionMs: Long,
    bufferedMs: Long,
    durationMs: Long,
) {
    val safeDuration = durationMs.coerceAtLeast(1L).toFloat()
    val progressRatio = (positionMs.toFloat() / safeDuration).coerceIn(0f, PROGRESS_FULL_PERCENT)
    val bufferRatio = (bufferedMs.toFloat() / safeDuration).coerceIn(0f, PROGRESS_FULL_PERCENT)

    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(DEFAULT_MICRO_BAR_HEIGHT_DP.dp)
                .testTag("drama_micro_bar_fallback"),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(DEFAULT_MICRO_BAR_HEIGHT_DP.dp)
                    .background(Color.White.copy(alpha = MICRO_BAR_TRACK_ALPHA)),
        )
        Box(
            modifier =
                Modifier
                    .width(maxWidth * bufferRatio)
                    .height(DEFAULT_MICRO_BAR_HEIGHT_DP.dp)
                    .background(Color.White.copy(alpha = MICRO_BAR_BUFFER_ALPHA)),
        )
        Box(
            modifier =
                Modifier
                    .width(maxWidth * progressRatio)
                    .height(DEFAULT_MICRO_BAR_HEIGHT_DP.dp)
                    .background(Color.White.copy(alpha = MICRO_BAR_FILL_ALPHA)),
        )
    }
}
