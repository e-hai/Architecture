package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.persistentSetOf
import xxx.yyy.zzz.core.video.DramaPlaybackProgress
import xxx.yyy.zzz.feature.drama.api.DramaEpisode

internal const val LONG_PRESS_BOOST_SPEED: Float = 2.0f

/**
 * 顶部续播提示横条状态：当历史/断点位置超过 3 秒有效阈值时展示，点击「继续播放」即从该位置起播。
 *
 * @property episodeId 对应的剧集 ID
 * @property positionMs 已保存的断点毫秒位置
 */
@Immutable
data class DramaResumePrompt(
    val episodeId: String,
    val positionMs: Long,
)

/**
 * 短剧竖滑 Feed UI 不可变状态模型。
 *
 * @property episodes 当前剧集列表
 * @property activeIndex 当前焦点页索引
 * @property likedIds 已点赞剧集 ID 集合（跨页面实时同步持久化）
 * @property followedDramaIds 已追剧/收藏短剧 ID 集合（按整部剧维度跨页面实时同步持久化）
 * @property watchedEpisodeIds 存在有效观看历史的单集 ID 集合（与「我的 → 历史」及详情页选集区严格同源）
 * @property pausedIds 手动暂停的剧集 ID 集合
 * @property cachedIds 本地已命中的缓存剧集 ID 集合
 * @property progressMap 各剧集实时播放进度映射表
 * @property initialPositionsMs 各剧集断点续播起始毫秒映射表
 * @property playbackSpeed 当前持久化生效的全局播放倍速因子
 * @property isLongPressBoostActive 是否处于长按画布临时 2.0x 加速态（不落盘覆盖用户倍速偏好）
 * @property autoPlayNext 单集播完后是否自动连播下一集
 * @property completedEpisodeIds 当前停留于结尾完成态的剧集 ID 集合
 * @property controlsVisible 播放控件层当前是否可见（默认显示，播放 3 秒后自动隐藏，暂停时常驻）
 * @property resumePrompt 当前剧集超过 3 秒断点的顶部续播提示（null 表示无提示）
 */
@Immutable
data class DramaFeedUiState(
    val episodes: ImmutableList<DramaEpisode> = persistentListOf(),
    val activeIndex: Int = 0,
    val likedIds: ImmutableSet<String> = persistentSetOf(),
    val followedDramaIds: ImmutableSet<String> = persistentSetOf(),
    val watchedEpisodeIds: ImmutableSet<String> = persistentSetOf(),
    val pausedIds: ImmutableSet<String> = persistentSetOf(),
    val cachedIds: ImmutableSet<String> = persistentSetOf(),
    val progressMap: ImmutableMap<String, DramaPlaybackProgress> = persistentMapOf(),
    val initialPositionsMs: ImmutableMap<String, Long> = persistentMapOf(),
    val playbackSpeed: Float = DEFAULT_PLAYBACK_SPEED,
    val isLongPressBoostActive: Boolean = false,
    val autoPlayNext: Boolean = true,
    val completedEpisodeIds: ImmutableSet<String> = persistentSetOf(),
    val controlsVisible: Boolean = true,
    val resumePrompt: DramaResumePrompt? = null,
) {
    /** 当前实际作用于播放器的倍速（长按速播态优先于全局持久倍速）。 */
    val effectivePlaybackSpeed: Float
        get() = if (isLongPressBoostActive) LONG_PRESS_BOOST_SPEED else playbackSpeed
}
