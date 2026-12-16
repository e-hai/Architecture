import Foundation
import Shared
import VideoKit

/**
 * 将 VideoKit-iOS 的 CacheDownloadTask 适配为跨平台 VideoDownloadHandle 句柄。
 */
private final class IosVideoDownloadHandle: NSObject, VideoDownloadHandle {
    private let task: CacheDownloadTask

    init(task: CacheDownloadTask) {
        self.task = task
    }

    var url: String { task.url }
    var cacheKey: String { task.cacheKey }
    var isCancelled: Bool { task.isCancelled }
    var isCompleted: Bool { task.isCompleted }

    func cancel() {
        task.cancel()
    }
}

/**
 * 构建进度回调桥接，将原生 CacheDownloadProgress 映射为跨平台 VideoCacheProgress。
 */
private func makeProgressBridge(
    _ onProgress: ((VideoCacheProgress) -> Void)?
) -> ((CacheDownloadProgress) -> Void)? {
    guard let onProgress else { return nil }
    return { progress in
        onProgress(
            VideoCacheProgress(
                url: progress.url,
                cacheKey: progress.cacheKey,
                bytesDownloaded: progress.bytesDownloaded,
                totalBytes: progress.totalBytes.map { KotlinLong(value: $0) },
                fraction: progress.fraction.map { KotlinDouble(value: $0) }
            )
        )
    }
}

/**
 * iOS 视频播放与缓存委托实现（1:1 透传 VideoKit-iOS 原生 SDK）。
 */
internal final class IosVideoDelegate: NSObject, VideoDelegate {
    var cacheKeyResolver: ((String) -> String)? {
        get { VideoCacheManager.shared.cacheKeyResolver }
        set { VideoCacheManager.shared.cacheKeyResolver = newValue }
    }

    func doInit() {
        _ = VideoCacheManager.shared
        CoreLog.shared.d(tag: LogTags.shared.VIDEO, message: "[IosVideoDelegate] VideoCacheManager initialized.")
    }

    func preload(url: String, bytes: Int64, cacheKey: String?) {
        VideoCacheManager.shared.preload(url: url, bytes: Int(clamping: bytes), cacheKey: cacheKey)
    }

    func preloadBidirectional(prevUrl: String?, nextUrl: String?, bytes: Int64) {
        VideoCacheManager.shared.preloadBidirectional(
            prevUrl: prevUrl,
            nextUrl: nextUrl,
            bytes: Int(clamping: bytes)
        )
    }

    func download(
        url: String,
        cacheKey: String?,
        onProgress: ((VideoCacheProgress) -> Void)?,
        onComplete: @escaping (KotlinBoolean, String?) -> Void
    ) -> VideoDownloadHandle {
        let task = VideoCacheManager.shared.download(
            urlString: url,
            cacheKey: cacheKey,
            onProgress: makeProgressBridge(onProgress),
            completion: { result in
                switch result {
                case .success:
                    onComplete(KotlinBoolean(bool: true), nil)
                case .failure(let error):
                    onComplete(KotlinBoolean(bool: false), error.localizedDescription)
                }
            }
        )
        return IosVideoDownloadHandle(task: task)
    }

    func pin(
        url: String,
        cacheKey: String?,
        onProgress: ((VideoCacheProgress) -> Void)?,
        onComplete: @escaping (KotlinBoolean, String?) -> Void
    ) -> VideoDownloadHandle {
        let task = VideoCacheManager.shared.pin(
            urlString: url,
            cacheKey: cacheKey,
            onProgress: makeProgressBridge(onProgress),
            completion: { result in
                switch result {
                case .success:
                    onComplete(KotlinBoolean(bool: true), nil)
                case .failure(let error):
                    onComplete(KotlinBoolean(bool: false), error.localizedDescription)
                }
            }
        )
        return IosVideoDownloadHandle(task: task)
    }

    func unpin(url: String, cacheKey: String?) -> Bool {
        return VideoCacheManager.shared.unpin(urlString: url, cacheKey: cacheKey)
    }

    func isPinned(url: String, cacheKey: String?) -> Bool {
        return VideoCacheManager.shared.isPinned(urlString: url, cacheKey: cacheKey)
    }

    func isFullyCached(url: String, cacheKey: String?) -> Bool {
        return VideoCacheManager.shared.isFullyCached(urlString: url, cacheKey: cacheKey)
    }

    func getCachedBytes(url: String, cacheKey: String?) -> Int64 {
        return VideoCacheManager.shared.cachedBytes(urlString: url, cacheKey: cacheKey)
    }

    func isCached(url: String, minBytes: Int64, cacheKey: String?) -> Bool {
        if minBytes <= 1 {
            return VideoCacheManager.shared.isCached(urlString: url, cacheKey: cacheKey)
        }
        return VideoCacheManager.shared.isPinned(urlString: url, cacheKey: cacheKey)
            || VideoCacheManager.shared.cachedBytes(urlString: url, cacheKey: cacheKey) >= minBytes
    }

    func removeCache(url: String, cacheKey: String?) {
        VideoCacheManager.shared.removeCache(urlString: url, cacheKey: cacheKey)
    }

    func clearCache(includePinned: Bool) {
        VideoCacheManager.shared.clearAllCache(includePinned: includePinned)
        CoreLog.shared.d(
            tag: LogTags.shared.VIDEO,
            message: "[IosVideoDelegate] VideoCacheManager cache cleared (includePinned=\(includePinned))."
        )
    }

    func saveProgress(videoId: String, positionMs: Int64, durationMs: Int64) {
        VodProgressStore.shared.saveProgress(for: videoId, positionSec: Double(positionMs) / 1000.0)
    }

    func getProgress(videoId: String) -> Int64 {
        let seconds = VodProgressStore.shared.getProgress(for: videoId)
        return Int64(seconds * 1000.0)
    }

    func clearProgress(videoId: String) {
        VodProgressStore.shared.clearProgress(for: videoId)
        CoreLog.shared.d(tag: LogTags.shared.VIDEO, message: "[IosVideoDelegate] VodProgressStore cleared for: \(videoId)")
    }
}
