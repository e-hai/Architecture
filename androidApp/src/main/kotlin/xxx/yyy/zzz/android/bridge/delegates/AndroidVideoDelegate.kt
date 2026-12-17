package xxx.yyy.zzz.android.bridge.delegates

import android.content.Context
import com.kit.video.cache.CacheDownloadProgress
import com.kit.video.cache.CacheDownloadTask
import com.kit.video.cache.VideoCacheManager
import com.kit.video.vod.VodProgressStore
import xxx.yyy.zzz.core.log.CoreLog
import xxx.yyy.zzz.core.log.LogTags
import xxx.yyy.zzz.core.video.VideoCacheProgress
import xxx.yyy.zzz.core.video.VideoDelegate
import xxx.yyy.zzz.core.video.VideoDownloadHandle

/**
 * 将 VideoKit-Android 的 [CacheDownloadTask] 适配为跨平台 [VideoDownloadHandle] 句柄。
 */
private class AndroidVideoDownloadHandle(
    private val task: CacheDownloadTask,
) : VideoDownloadHandle {
    override val url: String get() = task.url
    override val cacheKey: String get() = task.cacheKey
    override val isCancelled: Boolean get() = task.isCancelled
    override val isCompleted: Boolean get() = task.isCompleted

    override fun cancel() = task.cancel()
}

/**
 * Android 视频播放与缓存委托实现（1:1 透传 VideoKit-Android 原生 SDK）。
 */
internal class AndroidVideoDelegate(
    private val context: Context,
) : VideoDelegate {
    override var cacheKeyResolver: ((String) -> String)?
        get() = VideoCacheManager.cacheKeyResolver
        set(value) {
            VideoCacheManager.cacheKeyResolver = value
        }

    override fun doInit() {
        VodProgressStore.init(context)
        CoreLog.i(LogTags.VIDEO, "Android VideoKit (VodProgressStore) initialized.")
    }

    override fun preload(
        url: String,
        bytes: Long,
        cacheKey: String?,
    ) {
        VideoCacheManager.preload(context, url, bytes, cacheKey)
    }

    override fun preloadBidirectional(
        prevUrl: String?,
        nextUrl: String?,
        bytes: Long,
    ) {
        VideoCacheManager.preloadBidirectional(context, prevUrl, nextUrl, bytes)
    }

    override fun download(
        url: String,
        cacheKey: String?,
        onProgress: ((VideoCacheProgress) -> Unit)?,
        onComplete: (Boolean, String?) -> Unit,
    ): VideoDownloadHandle {
        val task =
            VideoCacheManager.download(
                context = context,
                url = url,
                cacheKey = cacheKey,
                onProgress =
                    onProgress?.let { callback ->
                        { progress: CacheDownloadProgress -> callback(progress.toCoreProgress()) }
                    },
                onComplete = { result ->
                    result.fold(
                        onSuccess = { onComplete(true, null) },
                        onFailure = { onComplete(false, it.message ?: it.toString()) },
                    )
                },
            )
        return AndroidVideoDownloadHandle(task)
    }

    override fun pin(
        url: String,
        cacheKey: String?,
        onProgress: ((VideoCacheProgress) -> Unit)?,
        onComplete: (Boolean, String?) -> Unit,
    ): VideoDownloadHandle {
        val task =
            VideoCacheManager.pin(
                context = context,
                url = url,
                cacheKey = cacheKey,
                onProgress =
                    onProgress?.let { callback ->
                        { progress: CacheDownloadProgress -> callback(progress.toCoreProgress()) }
                    },
                onComplete = { result ->
                    result.fold(
                        onSuccess = { onComplete(true, null) },
                        onFailure = { onComplete(false, it.message ?: it.toString()) },
                    )
                },
            )
        return AndroidVideoDownloadHandle(task)
    }

    override fun unpin(
        url: String,
        cacheKey: String?,
    ): Boolean = VideoCacheManager.unpin(context, url, cacheKey)

    override fun isPinned(
        url: String,
        cacheKey: String?,
    ): Boolean = VideoCacheManager.isPinned(context, url, cacheKey)

    override fun isFullyCached(
        url: String,
        cacheKey: String?,
    ): Boolean = VideoCacheManager.isFullyCached(context, url, cacheKey)

    override fun getCachedBytes(
        url: String,
        cacheKey: String?,
    ): Long = VideoCacheManager.getCachedBytes(context, url, cacheKey)

    override fun isCached(
        url: String,
        minBytes: Long,
        cacheKey: String?,
    ): Boolean =
        if (minBytes <= 1L) {
            VideoCacheManager.isCached(context, url, cacheKey)
        } else {
            VideoCacheManager.isPinned(context, url, cacheKey) ||
                VideoCacheManager.getCachedBytes(context, url, cacheKey) >= minBytes
        }

    override fun removeCache(
        url: String,
        cacheKey: String?,
    ) {
        VideoCacheManager.removeCache(context, url, cacheKey)
    }

    override fun clearCache(includePinned: Boolean) {
        VideoCacheManager.clearCache(context, includePinned)
        CoreLog.i(LogTags.VIDEO, "Android VideoKit cache cleared (includePinned=$includePinned).")
    }

    override fun saveProgress(
        videoId: String,
        positionMs: Long,
        durationMs: Long,
    ) {
        val duration = if (durationMs > 0) durationMs else (positionMs * 2).coerceAtLeast(10000L)
        VodProgressStore.saveProgress(videoId, positionMs, duration)
    }

    override fun getProgress(videoId: String): Long = VodProgressStore.getProgress(videoId)

    override fun clearProgress(videoId: String) {
        VodProgressStore.clearProgress(videoId)
        CoreLog.i(LogTags.VIDEO, "Android VodProgressStore cleared for: $videoId.")
    }
}

private fun CacheDownloadProgress.toCoreProgress(): VideoCacheProgress =
    VideoCacheProgress(
        url = url,
        cacheKey = cacheKey,
        bytesDownloaded = bytesDownloaded,
        totalBytes = totalBytes,
        fraction = fraction,
    )
