package xxx.yyy.zzz.feature.drama.api

import kotlinx.serialization.Serializable

/** 评论正文允许输入与持久化的最大字符数。 */
const val MAX_COMMENT_LENGTH: Int = 140

/**
 * 短剧评论条目领域模型（支持本地样例预置与用户自发表持久化）。
 *
 * @property id 评论唯一标识
 * @property dramaId 所属短剧 ID
 * @property episodeId 所属单集 ID
 * @property episodeNumber 所属集数（用于「全剧评论」模式下显示所属集角标）
 * @property authorName 发表者昵称（本机用户发表统一为 `"我"`）
 * @property avatarInitial 头像首字
 * @property avatarColorHex 头像背景色 ARGB 十六进制值
 * @property content 评论正文内容
 * @property createdAtEpochMinutes 排序用逻辑时间戳（分钟精度，用于保证最新评论严格置顶）
 * @property relativeTimeLabel 面向展示的相对时间文案（如 `"3 分钟前"`、`"刚刚"`）
 * @property baseLikeCount 初始点赞基数（叠加本机点赞态后生成展示赞数）
 * @property isMine 是否为当前用户本机发表评论
 */
@Serializable
data class DramaComment(
    val id: String,
    val dramaId: String,
    val episodeId: String,
    val episodeNumber: Int,
    val authorName: String,
    val avatarInitial: String,
    val avatarColorHex: Long,
    val content: String,
    val createdAtEpochMinutes: Long,
    val relativeTimeLabel: String,
    val baseLikeCount: Int,
    val isMine: Boolean = false,
)

/**
 * 评论列表展示范围切换枚举。
 */
enum class DramaCommentScope {
    /** 仅展示当前播放集评论。 */
    EPISODE,

    /** 展示当前短剧全集汇总评论。 */
    SERIES,
}
