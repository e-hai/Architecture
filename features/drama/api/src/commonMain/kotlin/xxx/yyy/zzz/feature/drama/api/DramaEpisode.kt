package xxx.yyy.zzz.feature.drama.api

const val DEFAULT_DRAMA_ID: String = "drama_starlight_pact"
const val SECOND_DRAMA_ID: String = "drama_twilight_echo"
const val THIRD_DRAMA_ID: String = "drama_midnight_ledger"
const val FOURTH_DRAMA_ID: String = "drama_glass_alibi"

/**
 * 短剧单集右侧互动计数指标模型（纯不可变值对象）。
 *
 * @property likeCount 点赞数量
 * @property commentCount 评论数量
 * @property shareCount 分享数量
 */
data class DramaMetrics(
    val likeCount: Int = 0,
    val commentCount: Int = 0,
    val shareCount: Int = 0,
)

/**
 * 短剧竖滑 Feed 单集领域模型。
 *
 * @property id 单集唯一业务标识（同步用作播放器隔离键与断点续播键）
 * @property dramaTitle 短剧剧名
 * @property episodeNumber 当前集数
 * @property totalEpisodes 总集数
 * @property episodeTitle 本集标题
 * @property synopsis 本集简介
 * @property videoUrl 视频播放地址
 * @property metrics 互动计数指标
 * @property durationMs 预估或参考视频总时长（毫秒）
 * @property dramaId 所属短剧唯一标识（用于整部剧追剧/收藏持久化）
 */
data class DramaEpisode(
    val id: String,
    val dramaTitle: String,
    val episodeNumber: Int,
    val totalEpisodes: Int,
    val episodeTitle: String,
    val synopsis: String,
    val videoUrl: String,
    val metrics: DramaMetrics = DramaMetrics(),
    val durationMs: Long = 0L,
    val dramaId: String = DEFAULT_DRAMA_ID,
)

/**
 * 短剧剧集（整部剧维度）基础元信息模型，服务剧集详情页（D-19）展示与同题材本地推荐。
 *
 * @property dramaId 短剧唯一标识
 * @property dramaTitle 短剧剧名
 * @property totalEpisodes 总集数
 * @property isCompleted 是否已完结（`false` 时展示「更新至第 N 集」）
 * @property updatedEpisodeCount 当前已更新集数
 * @property synopsis 整部剧长篇简介（支持详情页展开/收起）
 * @property genres 题材标签列表
 */
data class DramaSeriesInfo(
    val dramaId: String,
    val dramaTitle: String,
    val totalEpisodes: Int,
    val isCompleted: Boolean,
    val updatedEpisodeCount: Int = totalEpisodes,
    val synopsis: String,
    val genres: List<String> = emptyList(),
) {
    /**
     * 格式化剧集更新状态文案：已完结显示 `"已完结"`，连载中显示 `"更新至第 N 集"`。
     */
    val updateStatusLabel: String
        get() = if (isCompleted) "已完结" else "更新至第 ${updatedEpisodeCount.coerceAtLeast(1)} 集"
}
