package xxx.yyy.zzz.feature.drama.impl

import xxx.yyy.zzz.core.video.formatDramaTimestamp
import xxx.yyy.zzz.feature.drama.api.DramaWatchHistoryRecord

internal const val HISTORY_COMPLETED_MARGIN_MS: Long = 500L
internal const val HISTORY_SUPPRESSION_WINDOW_MS: Long = 30_000L

/**
 * 统一判定观看记录是否已达到「看完」状态。
 */
internal fun isDramaWatchCompleted(
    positionMs: Long,
    durationMs: Long,
    explicitCompleted: Boolean = false,
): Boolean =
    explicitCompleted ||
        (durationMs > 0L && positionMs >= (durationMs - HISTORY_COMPLETED_MARGIN_MS).coerceAtLeast(1L))

/**
 * 统一生成「我的 → 历史」与「我的 → 追剧」共用的单集进度展示文案：
 * 已看完显示 `"看完"`，未看完复用 [formatDramaTimestamp] 显示 `"看到 mm:ss"`（如 `"看到 07:15"`）。
 */
internal fun formatDramaWatchProgressLabel(
    positionMs: Long,
    durationMs: Long,
    isCompleted: Boolean,
): String =
    if (isDramaWatchCompleted(positionMs = positionMs, durationMs = durationMs, explicitCompleted = isCompleted)) {
        "看完"
    } else {
        "看到 ${formatDramaTimestamp(positionMs.coerceAtLeast(0L))}"
    }

/**
 * 直接基于 [DramaWatchHistoryRecord] 格式化进度文案，确保追剧与历史两处列表展示完全一致。
 */
internal fun formatDramaWatchProgressLabel(record: DramaWatchHistoryRecord): String =
    formatDramaWatchProgressLabel(
        positionMs = record.positionMs,
        durationMs = record.durationMs,
        isCompleted = record.isCompleted,
    )
