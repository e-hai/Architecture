package xxx.yyy.zzz.core.video

/** 默认单次预加载字节数阈值（2MB）。 */
private const val DEFAULT_PRELOAD_BYTES = 2L * 1024L * 1024L

/**
 * 视频缓存下载 / Pin 实时进度快照。
 *
 * @property url 视频原始网络地址
 * @property cacheKey 生效的规范化缓存 Key
 * @property bytesDownloaded 当前已写入磁盘的字节数
 * @property totalBytes 远端资源总字节数（未知时为 null）
 * @property fraction 下载进度比例（`0.0..1.0`，总大小未知时为 null）
 */
data class VideoCacheProgress(
    val url: String,
    val cacheKey: String,
    val bytesDownloaded: Long,
    val totalBytes: Long? = null,
    val fraction: Double? = null,
)

/**
 * 可取消的视频缓存下载 / Pin 任务句柄。
 */
interface VideoDownloadHandle {
    /** 视频原始网络地址。 */
    val url: String

    /** 本次任务实际使用的缓存 Key。 */
    val cacheKey: String

    /** 任务是否已被主动取消。 */
    val isCancelled: Boolean

    /** 任务是否已进入终态（成功、失败或取消）。 */
    val isCompleted: Boolean

    /**
     * 取消当前缓存下载或 Pin 任务。
     */
    fun cancel()
}

/**
 * 默认 NoOp 模式下立即完结的占位任务句柄。
 */
private class NoOpVideoDownloadHandle(
    override val url: String,
    override val cacheKey: String,
) : VideoDownloadHandle {
    override var isCancelled: Boolean = false
        private set

    override val isCompleted: Boolean = true

    override fun cancel() {
        isCancelled = true
    }
}

/**
 * 统一解析生效的视频缓存 Key：显式传入 `cacheKey` > 全局 `resolver(url)` > 原始 `url`。
 *
 * @param url 视频原始网络地址
 * @param cacheKey 业务显式指定的缓存 Key（可选）
 * @param resolver 全局缓存 Key 解析器（可选）
 * @return 归一化后非空的缓存标识
 */
internal fun resolveVideoCacheKey(
    url: String,
    cacheKey: String?,
    resolver: ((String) -> String)?,
): String =
    cacheKey?.takeIf { it.isNotBlank() }
        ?: resolver?.invoke(url)?.takeIf { it.isNotBlank() }
        ?: url

/**
 * 跨平台视频播放与缓存委托协议。
 * 约束：仅允许在该接口的各端宿主 Delegate 内部调用原生 VideoKit SDK。
 */
interface VideoDelegate {
    /**
     * 全局缓存 Key 解析器，用于对带临时鉴权参数的签名 URL 进行去重复用。
     */
    var cacheKeyResolver: ((String) -> String)?

    /**
     * 初始化视频引擎配置与全局磁盘缓存。
     */
    fun doInit()

    /**
     * 异步后台预加载指定视频前 N 字节（默认 2MB）。
     *
     * @param url 视频网络资源地址
     * @param bytes 预加载字节数阈值
     * @param cacheKey 可选自定义缓存 Key
     */
    fun preload(
        url: String,
        bytes: Long = DEFAULT_PRELOAD_BYTES,
        cacheKey: String? = null,
    )

    /**
     * 工业级双向预加载队列（优先预加载下一个，紧接着预加载上一个）。
     *
     * @param prevUrl 上一个视频 URL
     * @param nextUrl 下一个视频 URL
     * @param bytes 预加载字节数阈值
     */
    fun preloadBidirectional(
        prevUrl: String?,
        nextUrl: String?,
        bytes: Long = DEFAULT_PRELOAD_BYTES,
    )

    /**
     * 全量下载指定视频至 LRU 磁盘缓存（支持进度回调、并发去重与取消）。
     *
     * @param url 视频网络资源地址
     * @param cacheKey 可选自定义缓存 Key
     * @param onProgress 下载进度实时回调
     * @param onComplete 结束回调，参数为 `(success, errorMessage)`
     * @return 可取消的任务句柄
     */
    fun download(
        url: String,
        cacheKey: String? = null,
        onProgress: ((VideoCacheProgress) -> Unit)? = null,
        onComplete: (Boolean, String?) -> Unit,
    ): VideoDownloadHandle

    /**
     * 将指定视频持久 Pin 至离线存储区（不受 LRU 淘汰与常规清缓存影响）。
     *
     * @param url 视频网络资源地址
     * @param cacheKey 可选自定义缓存 Key
     * @param onProgress 下载/提升进度实时回调
     * @param onComplete 结束回调，参数为 `(success, errorMessage)`
     * @return 可取消的任务句柄
     */
    fun pin(
        url: String,
        cacheKey: String? = null,
        onProgress: ((VideoCacheProgress) -> Unit)? = null,
        onComplete: (Boolean, String?) -> Unit,
    ): VideoDownloadHandle

    /**
     * 解除指定视频的离线 Pin 锁定并删除其持久离线文件。
     *
     * @param url 视频网络资源地址
     * @param cacheKey 可选自定义缓存 Key
     * @return 若存在持久文件并成功移除则返回 true，否则返回 false
     */
    fun unpin(
        url: String,
        cacheKey: String? = null,
    ): Boolean

    /**
     * 查询指定视频当前是否已处于离线 Pin 状态。
     *
     * @param url 视频网络资源地址
     * @param cacheKey 可选自定义缓存 Key
     * @return 已持久 Pin 返回 true，否则返回 false
     */
    fun isPinned(
        url: String,
        cacheKey: String? = null,
    ): Boolean

    /**
     * 查询指定视频是否已在本地完整缓存（持久 Pin 或 LRU 完整落盘均返回 true）。
     *
     * @param url 视频网络资源地址
     * @param cacheKey 可选自定义缓存 Key
     * @return 本地已有完整可用文件返回 true，否则返回 false
     */
    fun isFullyCached(
        url: String,
        cacheKey: String? = null,
    ): Boolean

    /**
     * 获取指定视频 URL 在本地磁盘已缓存的字节数。
     *
     * @param url 视频网络资源地址
     * @param cacheKey 可选自定义缓存 Key
     * @return 已缓存的字节数
     */
    fun getCachedBytes(
        url: String,
        cacheKey: String? = null,
    ): Long

    /**
     * 检查某个视频 URL 是否已缓存（至少达到指定字节阈值）。
     *
     * @param url 视频网络资源地址
     * @param minBytes 最小字节判定阈值
     * @param cacheKey 可选自定义缓存 Key
     */
    fun isCached(
        url: String,
        minBytes: Long = 1L,
        cacheKey: String? = null,
    ): Boolean

    /**
     * 移除单条视频的 LRU 磁盘缓存（不影响已 Pin 的持久离线文件）。
     *
     * @param url 视频网络资源地址
     * @param cacheKey 可选自定义缓存 Key
     */
    fun removeCache(
        url: String,
        cacheKey: String? = null,
    )

    /**
     * 清空本地视频磁盘缓存。
     *
     * @param includePinned 是否连同持久 Pin 离线文件一并清理，默认 false（保留 Pin）
     */
    fun clearCache(includePinned: Boolean = false)

    /**
     * 保存视频断点记忆播放进度。
     *
     * @param videoId 视频唯一业务标识/URL
     * @param positionMs 播放位置毫秒数
     * @param durationMs 视频总时长毫秒数（用于完播自动重置，默认 0 表示不计算完播重置）
     */
    fun saveProgress(
        videoId: String,
        positionMs: Long,
        durationMs: Long = 0L,
    )

    /**
     * 读取指定视频的历史断点记忆播放进度。
     *
     * @param videoId 视频唯一业务标识/URL
     * @return 历史播放位置毫秒数，若无记录则返回 0
     */
    fun getProgress(videoId: String): Long

    /**
     * 清除指定视频的历史断点记忆播放进度记录。
     *
     * @param videoId 视频唯一业务标识/URL
     */
    fun clearProgress(videoId: String)
}

/**
 * 默认控制台兜底实现。
 */
object DefaultVideoDelegate : VideoDelegate {
    override var cacheKeyResolver: ((String) -> String)? = null

    override fun doInit() = Unit

    override fun preload(
        url: String,
        bytes: Long,
        cacheKey: String?,
    ) {
        println("[Video] Default preload (NoOp): url=$url, bytes=$bytes, cacheKey=$cacheKey")
    }

    override fun preloadBidirectional(
        prevUrl: String?,
        nextUrl: String?,
        bytes: Long,
    ) {
        println("[Video] Default preloadBidirectional (NoOp): prev=$prevUrl, next=$nextUrl")
    }

    override fun download(
        url: String,
        cacheKey: String?,
        onProgress: ((VideoCacheProgress) -> Unit)?,
        onComplete: (Boolean, String?) -> Unit,
    ): VideoDownloadHandle {
        val resolvedKey = resolveVideoCacheKey(url, cacheKey, cacheKeyResolver)
        println("[Video] Default download (NoOp): url=$url, cacheKey=$resolvedKey")
        onComplete(false, "VideoKit is in default NoOp mode")
        return NoOpVideoDownloadHandle(url = url, cacheKey = resolvedKey)
    }

    override fun pin(
        url: String,
        cacheKey: String?,
        onProgress: ((VideoCacheProgress) -> Unit)?,
        onComplete: (Boolean, String?) -> Unit,
    ): VideoDownloadHandle {
        val resolvedKey = resolveVideoCacheKey(url, cacheKey, cacheKeyResolver)
        println("[Video] Default pin (NoOp): url=$url, cacheKey=$resolvedKey")
        onComplete(false, "VideoKit is in default NoOp mode")
        return NoOpVideoDownloadHandle(url = url, cacheKey = resolvedKey)
    }

    override fun unpin(
        url: String,
        cacheKey: String?,
    ): Boolean = false

    override fun isPinned(
        url: String,
        cacheKey: String?,
    ): Boolean = false

    override fun isFullyCached(
        url: String,
        cacheKey: String?,
    ): Boolean = false

    override fun getCachedBytes(
        url: String,
        cacheKey: String?,
    ): Long = 0L

    override fun isCached(
        url: String,
        minBytes: Long,
        cacheKey: String?,
    ): Boolean = false

    override fun removeCache(
        url: String,
        cacheKey: String?,
    ) {
        println("[Video] Default removeCache (NoOp): url=$url, cacheKey=$cacheKey")
    }

    override fun clearCache(includePinned: Boolean) {
        println("[Video] Default clearCache (NoOp): includePinned=$includePinned")
    }

    override fun saveProgress(
        videoId: String,
        positionMs: Long,
        durationMs: Long,
    ) {
        println("[Video] Default saveProgress (NoOp): videoId=$videoId, pos=$positionMs, duration=$durationMs")
    }

    override fun getProgress(videoId: String): Long = 0L

    override fun clearProgress(videoId: String) {
        println("[Video] Default clearProgress (NoOp): videoId=$videoId")
    }
}

/**
 * 跨平台静态视频门面（CoreVideo）。
 * 遵循 KMP 架构规范，统一通过 install 注入双端宿主原生实现。
 */
object CoreVideo : VideoDelegate {
    private var delegate: VideoDelegate = DefaultVideoDelegate

    override var cacheKeyResolver: ((String) -> String)?
        get() = delegate.cacheKeyResolver
        set(value) {
            delegate.cacheKeyResolver = value
        }

    /**
     * 挂载平台特定的视频委托实现（由 Android / iOS 宿主引导器初始化时注入）。
     *
     * @param delegate 平台实现的视频委托接口
     */
    fun install(delegate: VideoDelegate) {
        this.delegate = delegate
    }

    override fun doInit() = delegate.doInit()

    override fun preload(
        url: String,
        bytes: Long,
        cacheKey: String?,
    ) = delegate.preload(url, bytes, cacheKey)

    override fun preloadBidirectional(
        prevUrl: String?,
        nextUrl: String?,
        bytes: Long,
    ) = delegate.preloadBidirectional(prevUrl, nextUrl, bytes)

    override fun download(
        url: String,
        cacheKey: String?,
        onProgress: ((VideoCacheProgress) -> Unit)?,
        onComplete: (Boolean, String?) -> Unit,
    ): VideoDownloadHandle = delegate.download(url, cacheKey, onProgress, onComplete)

    override fun pin(
        url: String,
        cacheKey: String?,
        onProgress: ((VideoCacheProgress) -> Unit)?,
        onComplete: (Boolean, String?) -> Unit,
    ): VideoDownloadHandle = delegate.pin(url, cacheKey, onProgress, onComplete)

    override fun unpin(
        url: String,
        cacheKey: String?,
    ): Boolean = delegate.unpin(url, cacheKey)

    override fun isPinned(
        url: String,
        cacheKey: String?,
    ): Boolean = delegate.isPinned(url, cacheKey)

    override fun isFullyCached(
        url: String,
        cacheKey: String?,
    ): Boolean = delegate.isFullyCached(url, cacheKey)

    override fun getCachedBytes(
        url: String,
        cacheKey: String?,
    ): Long = delegate.getCachedBytes(url, cacheKey)

    override fun isCached(
        url: String,
        minBytes: Long,
        cacheKey: String?,
    ): Boolean = delegate.isCached(url, minBytes, cacheKey)

    override fun removeCache(
        url: String,
        cacheKey: String?,
    ) = delegate.removeCache(url, cacheKey)

    override fun clearCache(includePinned: Boolean) = delegate.clearCache(includePinned)

    override fun saveProgress(
        videoId: String,
        positionMs: Long,
        durationMs: Long,
    ) = delegate.saveProgress(videoId, positionMs, durationMs)

    override fun getProgress(videoId: String): Long = delegate.getProgress(videoId)

    override fun clearProgress(videoId: String) = delegate.clearProgress(videoId)
}
