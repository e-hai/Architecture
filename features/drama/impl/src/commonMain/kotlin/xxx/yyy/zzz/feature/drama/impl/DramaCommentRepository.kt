package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import xxx.yyy.zzz.core.datastore.KeyValueStorage
import xxx.yyy.zzz.core.log.CoreLog
import xxx.yyy.zzz.core.log.LogTags
import xxx.yyy.zzz.feature.drama.api.DramaComment
import xxx.yyy.zzz.feature.drama.api.DramaCommentScope
import xxx.yyy.zzz.feature.drama.api.DramaEpisode
import xxx.yyy.zzz.feature.drama.api.MAX_COMMENT_LENGTH

private const val USER_COMMENT_BASE_EPOCH_MIN = 30_000_000L
private const val MY_AVATAR_COLOR_HEX = 0xFFE84D6FL
private const val MY_AUTHOR_NAME = "我"
private val CommentJson: Json =
    Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

/**
 * 本地评论状态快照（单一数据源：用户自发表持久化评论 + 已点赞评论 ID 集合）。
 */
@Immutable
data class DramaCommentStoreState(
    val userComments: ImmutableList<DramaComment> = persistentListOf(),
    val likedCommentIds: ImmutableSet<String> = persistentSetOf(),
)

/**
 * 评论列表单条渲染模型。
 */
@Immutable
internal data class DramaCommentItemUiModel(
    val comment: DramaComment,
    val isLiked: Boolean,
    val displayedLikeCount: Int,
    val episodeBadgeLabel: String?,
)

/**
 * 发表评论校验与持久化结果。
 */
sealed interface DramaCommentPostResult {
    data class Success(
        val comment: DramaComment,
    ) : DramaCommentPostResult

    data object EmptyContent : DramaCommentPostResult

    data object ExceedsMaxLength : DramaCommentPostResult
}

internal fun encodeUserComments(comments: List<DramaComment>): String {
    val sorted =
        comments
            .asSequence()
            .filter { it.id.isNotBlank() && it.content.isNotBlank() }
            .sortedByDescending { it.createdAtEpochMinutes }
            .distinctBy { it.id }
            .toList()
    return CommentJson.encodeToString(ListSerializer(DramaComment.serializer()), sorted)
}

internal fun decodeUserComments(raw: String?): ImmutableList<DramaComment> {
    if (raw.isNullOrBlank()) return persistentListOf()
    return try {
        val decoded = CommentJson.decodeFromString(ListSerializer(DramaComment.serializer()), raw)
        decoded
            .asSequence()
            .filter { it.id.isNotBlank() && it.content.isNotBlank() }
            .sortedByDescending { it.createdAtEpochMinutes }
            .distinctBy { it.id }
            .toImmutableList()
    } catch (_: SerializationException) {
        persistentListOf()
    } catch (_: IllegalArgumentException) {
        persistentListOf()
    }
}

/**
 * 根据范围（本集 / 全剧）与本地存储状态解析并按最新时间倒序排列评论列表，确保角标、标题、列表三方严格同源。
 */
internal fun resolveCommentItems(
    dramaId: String,
    episodeId: String,
    scope: DramaCommentScope,
    storeState: DramaCommentStoreState,
): ImmutableList<DramaCommentItemUiModel> {
    val seeds =
        when (scope) {
            DramaCommentScope.EPISODE -> DramaSampleComments.seedCommentsForEpisode(episodeId)
            DramaCommentScope.SERIES -> DramaSampleComments.seedCommentsForDrama(dramaId)
        }
    val extras =
        storeState.userComments.filter { comment ->
            when (scope) {
                DramaCommentScope.EPISODE -> comment.episodeId == episodeId
                DramaCommentScope.SERIES -> comment.dramaId == dramaId
            }
        }
    return (extras + seeds)
        .asSequence()
        .distinctBy { it.id }
        .sortedByDescending { it.createdAtEpochMinutes }
        .map { comment ->
            val liked = comment.id in storeState.likedCommentIds
            DramaCommentItemUiModel(
                comment = comment,
                isLiked = liked,
                displayedLikeCount = comment.baseLikeCount + if (liked) 1 else 0,
                episodeBadgeLabel = if (scope == DramaCommentScope.SERIES) "第 ${comment.episodeNumber} 集" else null,
            )
        }.toImmutableList()
}

@Immutable
internal data class DetailCommentSummary(
    val targetEpisode: DramaEpisode,
    val episodeCount: Int,
    val seriesCount: Int,
)

internal fun resolveDetailCommentSummary(
    uiModel: DramaSeriesDetailUiModel,
    activeEpisodeId: String?,
    storeState: DramaCommentStoreState,
): DetailCommentSummary {
    val targetEpisode =
        uiModel.episodes.firstOrNull { it.value.id == activeEpisodeId }?.value
            ?: uiModel.episodes.firstOrNull { it.index == uiModel.primaryPlayEpisodeIndex }?.value
            ?: uiModel.episodes.first().value
    return DetailCommentSummary(
        targetEpisode = targetEpisode,
        episodeCount = computeEpisodeCommentCount(targetEpisode.id, storeState),
        seriesCount = computeSeriesCommentCount(uiModel.series.dramaId, storeState),
    )
}

/** 计算指定单集的真实评论总数（预置样例数 + 本机发表数）。 */
internal fun computeEpisodeCommentCount(
    episodeId: String,
    storeState: DramaCommentStoreState,
): Int =
    DramaSampleComments.seedCountForEpisode(episodeId) +
        storeState.userComments.count { it.episodeId == episodeId }

/** 计算指定短剧的全剧真实评论总数（全集样例数 + 本机全剧发表数）。 */
internal fun computeSeriesCommentCount(
    dramaId: String,
    storeState: DramaCommentStoreState,
): Int =
    DramaSampleComments.seedCommentsForDrama(dramaId).size +
        storeState.userComments.count { it.dramaId == dramaId }

/**
 * 短剧 D-14 评论仓库（Offline-First 单一数据源）。
 * 依托 `KeyValueStorage`（DataStore KMP）持久化用户新发表评论与单条点赞状态，
 * 在推荐流播放器、详情页、选集面板与剧场详情页之间保持角标与列表数据 100% 同步。
 */
class DramaCommentRepository(
    private val keyValueStorage: KeyValueStorage? = null,
) {
    private val mutationMutex = Mutex()
    private val memoryUserCommentsFlow = MutableStateFlow<ImmutableList<DramaComment>>(persistentListOf())
    private val memoryLikedCommentIdsFlow = MutableStateFlow<ImmutableSet<String>>(persistentSetOf())

    private val userCommentsFlow: Flow<ImmutableList<DramaComment>> =
        keyValueStorage?.stringFlow(DramaSettingsKeys.USER_COMMENTS)?.let { flow ->
            combine(flow, MutableStateFlow(Unit)) { raw, _ -> decodeUserComments(raw) }
        } ?: memoryUserCommentsFlow

    private val likedCommentIdsFlow: Flow<ImmutableSet<String>> =
        keyValueStorage?.stringFlow(DramaSettingsKeys.LIKED_COMMENT_IDS)?.let { flow ->
            combine(flow, MutableStateFlow(Unit)) { raw, _ -> decodeDramaIdSet(raw) }
        } ?: memoryLikedCommentIdsFlow

    val commentStateFlow: Flow<DramaCommentStoreState> =
        combine(userCommentsFlow, likedCommentIdsFlow) { userComments, likedIds ->
            DramaCommentStoreState(
                userComments = userComments,
                likedCommentIds = likedIds,
            )
        }

    /**
     * 校验正文并发表一条属于当前剧集的「我」评论，分配严格递增的时间戳以置顶排序并立刻持久化。
     */
    suspend fun postComment(
        episode: DramaEpisode,
        rawContent: String,
    ): DramaCommentPostResult {
        val trimmed = rawContent.trim()
        return when {
            trimmed.isEmpty() -> DramaCommentPostResult.EmptyContent
            trimmed.length > MAX_COMMENT_LENGTH -> DramaCommentPostResult.ExceedsMaxLength
            else -> persistNewComment(episode = episode, content = trimmed)
        }
    }

    private suspend fun persistNewComment(
        episode: DramaEpisode,
        content: String,
    ): DramaCommentPostResult =
        withContext(NonCancellable) {
            mutationMutex.withLock {
                val current = readUserCommentsLocked()
                val nextEpoch =
                    (current.maxOfOrNull { it.createdAtEpochMinutes } ?: (USER_COMMENT_BASE_EPOCH_MIN - 1L)) + 1L
                val created =
                    DramaComment(
                        id = "my_comment_${episode.id}_$nextEpoch",
                        dramaId = episode.dramaId,
                        episodeId = episode.id,
                        episodeNumber = episode.episodeNumber,
                        authorName = MY_AUTHOR_NAME,
                        avatarInitial = MY_AUTHOR_NAME,
                        avatarColorHex = MY_AVATAR_COLOR_HEX,
                        content = content,
                        createdAtEpochMinutes = nextEpoch,
                        relativeTimeLabel = "刚刚",
                        baseLikeCount = 0,
                        isMine = true,
                    )
                val updated = (listOf(created) + current).toImmutableList()
                writeUserCommentsLocked(updated)
                CoreLog.i(
                    LogTags.VIDEO,
                    "DramaComment posted ep=${episode.id} id=${created.id} totalUser=${updated.size}",
                )
                DramaCommentPostResult.Success(created)
            }
        }

    /**
     * 切换单条评论的点赞态并持久化，返回切换后是否已点赞。
     */
    suspend fun toggleLikeComment(commentId: String): Boolean =
        withContext(NonCancellable) {
            mutationMutex.withLock {
                val current = readLikedIdsLocked()
                val next =
                    if (commentId in current) {
                        (current - commentId).toImmutableSet()
                    } else {
                        (current + commentId).toImmutableSet()
                    }
                writeLikedIdsLocked(next)
                val likedNow = commentId in next
                CoreLog.i(LogTags.VIDEO, "DramaComment toggleLike id=$commentId liked=$likedNow")
                likedNow
            }
        }

    private suspend fun readUserCommentsLocked(): ImmutableList<DramaComment> =
        if (keyValueStorage != null) {
            decodeUserComments(keyValueStorage.getString(DramaSettingsKeys.USER_COMMENTS))
        } else {
            memoryUserCommentsFlow.value
        }

    private suspend fun writeUserCommentsLocked(comments: ImmutableList<DramaComment>) {
        if (keyValueStorage != null) {
            keyValueStorage.putString(DramaSettingsKeys.USER_COMMENTS, encodeUserComments(comments))
        } else {
            memoryUserCommentsFlow.value = comments
        }
    }

    private suspend fun readLikedIdsLocked(): ImmutableSet<String> =
        if (keyValueStorage != null) {
            decodeDramaIdSet(keyValueStorage.getString(DramaSettingsKeys.LIKED_COMMENT_IDS))
        } else {
            memoryLikedCommentIdsFlow.value
        }

    private suspend fun writeLikedIdsLocked(likedIds: ImmutableSet<String>) {
        if (keyValueStorage != null) {
            keyValueStorage.putString(DramaSettingsKeys.LIKED_COMMENT_IDS, encodeDramaIdSet(likedIds))
        } else {
            memoryLikedCommentIdsFlow.value = likedIds
        }
    }
}
