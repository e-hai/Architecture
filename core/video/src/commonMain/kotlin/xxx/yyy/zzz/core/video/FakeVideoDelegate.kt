package xxx.yyy.zzz.core.video

/** Fake 全量下载与离线 Pin 的默认模拟文件大小（4MB）。 */
private const val DEFAULT_FAKE_DOWNLOAD_BYTES = 4L * 1024L * 1024L

/**
 * Fake 视频缓存下载 / Pin 任务句柄，支持在单测中验证任务状态与取消行为。
 *
 * @property url 视频原始网络地址
 * @property cacheKey 生效的规范化缓存 Key
 * @property onCancel 触发取消时的回调
 */
class FakeVideoDownloadHandle(
    override val url: String,
    override val cacheKey: String,
    private val onCancel: () -> Unit = {},
) : VideoDownloadHandle {
    override var isCancelled: Boolean = false
        private set

    override var isCompleted: Boolean = false
        private set

    /**
     * 标记任务进入终态。
     */
    internal fun markCompleted() {
        isCompleted = true
    }

    override fun cancel() {
        if (isCancelled || isCompleted) return
        isCancelled = true
        isCompleted = true
        onCancel()
    }
}

/**
 * 契约驱动测试与本地开发专用的 Fake 视频委托实现。
 * 纯内存存储，支持对预加载、全量下载、持久 Pin、自定义 cacheKey、缓存清理与断点续播的断言验证。
 */
class FakeVideoDelegate : VideoDelegate {
    var isInitialized: Boolean = false
        private set

    override var cacheKeyResolver: ((String) -> String)? = null

    val preloadedUrls = mutableListOf<String>()
    val cachedBytesMap = mutableMapOf<String, Long>()
    val fullyCachedKeys = mutableSetOf<String>()
    val pinnedKeys = mutableSetOf<String>()
    val pinnedBytesMap = mutableMapOf<String, Long>()
    val progressStore = mutableMapOf<String, Long>()
    val activeDownloadHandles = mutableListOf<FakeVideoDownloadHandle>()

    var clearCacheCalled: Boolean = false
        private set

    var lastClearIncludePinned: Boolean? = null
        private set

    /** 若非空，则下一次 download / pin 自动以该错误信息失败。 */
    var nextDownloadError: String? = null

    /** 为 true 时 download / pin 立即按结果同步回调完成；为 false 时保持进行中以便测试取消。 */
    var autoCompleteDownloads: Boolean = true

    /** 模拟全量下载 / Pin 完成后的默认字节数。 */
    var defaultDownloadBytes: Long = DEFAULT_FAKE_DOWNLOAD_BYTES

    override fun doInit() {
        isInitialized = true
    }

    override fun preload(
        url: String,
        bytes: Long,
        cacheKey: String?,
    ) {
        val effectiveKey = resolveVideoCacheKey(url, cacheKey, cacheKeyResolver)
        preloadedUrls.add(url)
        val existing = cachedBytesMap[effectiveKey] ?: 0L
        if (bytes > existing) {
            cachedBytesMap[effectiveKey] = bytes
        }
    }

    override fun preloadBidirectional(
        prevUrl: String?,
        nextUrl: String?,
        bytes: Long,
    ) {
        nextUrl?.let { preload(it, bytes) }
        prevUrl?.let { preload(it, bytes) }
    }

    override fun download(
        url: String,
        cacheKey: String?,
        onProgress: ((VideoCacheProgress) -> Unit)?,
        onComplete: (Boolean, String?) -> Unit,
    ): VideoDownloadHandle =
        executeTransfer(url, cacheKey, onProgress, onComplete) { effectiveKey ->
            cachedBytesMap[effectiveKey] = defaultDownloadBytes
            fullyCachedKeys.add(effectiveKey)
        }

    override fun pin(
        url: String,
        cacheKey: String?,
        onProgress: ((VideoCacheProgress) -> Unit)?,
        onComplete: (Boolean, String?) -> Unit,
    ): VideoDownloadHandle =
        executeTransfer(url, cacheKey, onProgress, onComplete) { effectiveKey ->
            pinnedKeys.add(effectiveKey)
            pinnedBytesMap[effectiveKey] = defaultDownloadBytes
        }

    private inline fun executeTransfer(
        url: String,
        cacheKey: String?,
        noinline onProgress: ((VideoCacheProgress) -> Unit)?,
        onComplete: (Boolean, String?) -> Unit,
        onRecordSuccess: (effectiveKey: String) -> Unit,
    ): VideoDownloadHandle {
        val effectiveKey = resolveVideoCacheKey(url, cacheKey, cacheKeyResolver)
        val handle = FakeVideoDownloadHandle(url = url, cacheKey = effectiveKey)
        activeDownloadHandles.add(handle)
        if (autoCompleteDownloads) {
            val error = nextDownloadError
            if (error != null) {
                handle.markCompleted()
                onComplete(false, error)
            } else {
                onRecordSuccess(effectiveKey)
                onProgress?.invoke(
                    VideoCacheProgress(
                        url = url,
                        cacheKey = effectiveKey,
                        bytesDownloaded = defaultDownloadBytes,
                        totalBytes = defaultDownloadBytes,
                        fraction = 1.0,
                    ),
                )
                handle.markCompleted()
                onComplete(true, null)
            }
        }
        return handle
    }

    override fun unpin(
        url: String,
        cacheKey: String?,
    ): Boolean {
        val effectiveKey = resolveVideoCacheKey(url, cacheKey, cacheKeyResolver)
        pinnedBytesMap.remove(effectiveKey)
        return pinnedKeys.remove(effectiveKey)
    }

    override fun isPinned(
        url: String,
        cacheKey: String?,
    ): Boolean = resolveVideoCacheKey(url, cacheKey, cacheKeyResolver) in pinnedKeys

    override fun isFullyCached(
        url: String,
        cacheKey: String?,
    ): Boolean {
        val effectiveKey = resolveVideoCacheKey(url, cacheKey, cacheKeyResolver)
        return effectiveKey in pinnedKeys || effectiveKey in fullyCachedKeys
    }

    override fun getCachedBytes(
        url: String,
        cacheKey: String?,
    ): Long {
        val effectiveKey = resolveVideoCacheKey(url, cacheKey, cacheKeyResolver)
        return pinnedBytesMap[effectiveKey] ?: cachedBytesMap[effectiveKey] ?: 0L
    }

    override fun isCached(
        url: String,
        minBytes: Long,
        cacheKey: String?,
    ): Boolean {
        val effectiveKey = resolveVideoCacheKey(url, cacheKey, cacheKeyResolver)
        if (effectiveKey in pinnedKeys) return true
        return (cachedBytesMap[effectiveKey] ?: 0L) >= minBytes
    }

    override fun removeCache(
        url: String,
        cacheKey: String?,
    ) {
        val effectiveKey = resolveVideoCacheKey(url, cacheKey, cacheKeyResolver)
        cachedBytesMap.remove(effectiveKey)
        fullyCachedKeys.remove(effectiveKey)
    }

    override fun clearCache(includePinned: Boolean) {
        cachedBytesMap.clear()
        fullyCachedKeys.clear()
        preloadedUrls.clear()
        if (includePinned) {
            pinnedKeys.clear()
            pinnedBytesMap.clear()
        }
        clearCacheCalled = true
        lastClearIncludePinned = includePinned
    }

    override fun saveProgress(
        videoId: String,
        positionMs: Long,
        durationMs: Long,
    ) {
        progressStore[videoId] = positionMs
    }

    override fun getProgress(videoId: String): Long = progressStore[videoId] ?: 0L

    override fun clearProgress(videoId: String) {
        progressStore.remove(videoId)
    }
}
