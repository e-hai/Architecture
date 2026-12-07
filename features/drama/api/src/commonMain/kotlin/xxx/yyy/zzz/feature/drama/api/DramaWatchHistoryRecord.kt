package xxx.yyy.zzz.feature.drama.api

import kotlinx.serialization.Serializable

/**
 * D-08 观看历史持久化记录模型（以 [episodeId] 为唯一主键去重，按 [watchedAtMs] 倒序排列）。
 *
 * @property episodeId 单集唯一业务标识
 * @property dramaId 所属短剧唯一标识
 * @property positionMs 最近暂停/退出记录的播放位置（毫秒）
 * @property durationMs 剧集参考总时长（毫秒）
 * @property watchedAtMs 最近观看时间戳（单调递增毫秒，用于倒序排序）
 * @property isCompleted 是否已完整看完本集
 */
@Serializable
data class DramaWatchHistoryRecord(
    val episodeId: String,
    val dramaId: String,
    val positionMs: Long,
    val durationMs: Long,
    val watchedAtMs: Long,
    val isCompleted: Boolean = false,
)
