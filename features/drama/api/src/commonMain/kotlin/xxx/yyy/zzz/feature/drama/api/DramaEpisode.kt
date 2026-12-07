package xxx.yyy.zzz.feature.drama.api

const val DEFAULT_DRAMA_ID: String = "drama_starlight_pact"
const val SECOND_DRAMA_ID: String = "drama_twilight_echo"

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
