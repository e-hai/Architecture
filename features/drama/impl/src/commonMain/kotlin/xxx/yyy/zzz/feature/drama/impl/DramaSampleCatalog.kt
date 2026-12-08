package xxx.yyy.zzz.feature.drama.impl

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import xxx.yyy.zzz.feature.drama.api.DEFAULT_DRAMA_ID
import xxx.yyy.zzz.feature.drama.api.DramaEpisode
import xxx.yyy.zzz.feature.drama.api.DramaMetrics
import xxx.yyy.zzz.feature.drama.api.DramaSeriesInfo
import xxx.yyy.zzz.feature.drama.api.FOURTH_DRAMA_ID
import xxx.yyy.zzz.feature.drama.api.SECOND_DRAMA_ID
import xxx.yyy.zzz.feature.drama.api.THIRD_DRAMA_ID

/**
 * 短剧 P0/P1 原型示例剧集与剧目数据源（使用公开 HTTPS MP4 测试流，涵盖多部同题材短剧以支持详情页、追更与同源推荐）。
 */
internal object DramaSampleCatalog {
    private const val EP1_DURATION_MS = 10_000L
    private const val EP2_DURATION_MS = 7_500L
    private const val EP3_DURATION_MS = 5_000L
    private const val EP4_DURATION_MS = 4_000L
    private const val EP5_DURATION_MS = 10_000L
    private const val EP6_DURATION_MS = 10_000L
    private const val EP7_DURATION_MS = 7_500L
    private const val EP8_DURATION_MS = 5_000L
    private const val EP9_DURATION_MS = 4_000L

    private const val URL_JELLYFISH =
        "https://test-videos.co.uk/vids/jellyfish/mp4/h264/360/Jellyfish_360_10s_1MB.mp4"
    private const val URL_BUTTERFLY =
        "https://flutter.github.io/assets-for-api-docs/assets/videos/butterfly.mp4"
    private const val URL_FLOWER =
        "https://interactive-examples.mdn.mozilla.net/media/cc0-videos/flower.mp4"
    private const val URL_BEE =
        "https://flutter.github.io/assets-for-api-docs/assets/videos/bee.mp4"
    private const val URL_BUNNY =
        "https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/360/Big_Buck_Bunny_360_10s_1MB.mp4"

    val defaultSeries: ImmutableList<DramaSeriesInfo> =
        persistentListOf(
            DramaSeriesInfo(
                dramaId = DEFAULT_DRAMA_ID,
                dramaTitle = "星夜契约",
                totalEpisodes = 3,
                isCompleted = false,
                updatedEpisodeCount = 3,
                synopsis =
                    "七年前的一场离奇火灾让建筑设计师林知夏与未婚夫沈淮安被迫失散。" +
                        "七年后，他在一场私人旧物拍卖场外再次认出那枚刻着星夜坐标的旧怀表，" +
                        "而匿名送拍人竟握有当晚实验室失踪文件的最后备份。面对董事会暗流与尘封证据，" +
                        "两人决定重签当年那份未完成的星夜契约，在四十八小时内追查监控死角下的隐藏证人。",
                genres = listOf("都市", "悬疑", "情感"),
            ),
            DramaSeriesInfo(
                dramaId = SECOND_DRAMA_ID,
                dramaTitle = "暮色回响",
                totalEpisodes = 2,
                isCompleted = true,
                updatedEpisodeCount = 2,
                synopsis =
                    "刑侦顾问顾屿在辞职前夜收到两条同时发往同一部旧手机的加密短信，" +
                        "发件时间精准指向三年前那起悬而未决的天台对峙案。倒计时归零之前，" +
                        "他必须与冷面审计官苏暮合作，从废弃钟楼的录音回响里拼出真正调包物证的人。" +
                        "当黎明到来，所有彼此隐瞒的证词严丝合缝地收束为一场惊心动魄的反转。",
                genres = listOf("都市", "悬疑", "反转"),
            ),
            DramaSeriesInfo(
                dramaId = THIRD_DRAMA_ID,
                dramaTitle = "午夜账簿",
                totalEpisodes = 2,
                isCompleted = false,
                updatedEpisodeCount = 2,
                synopsis =
                    "凌晨一点的投行档案室里，实习分析师周予安意外翻出一本未录入系统的双面账簿，" +
                        "每一笔离岸拆借都对应着同一家连锁院线的神秘收购案。随着总部的突击稽核逼近，" +
                        "她在合伙人陆景深的试探与掩护之间反复权衡，逐渐揭开三年前父亲公司突然退市背后的真正棋手。",
                genres = listOf("都市", "商战"),
            ),
            DramaSeriesInfo(
                dramaId = FOURTH_DRAMA_ID,
                dramaTitle = "玻璃不在场",
                totalEpisodes = 2,
                isCompleted = true,
                updatedEpisodeCount = 2,
                synopsis =
                    "风暴夜的滨海美术馆发生名画调包案，所有不在场证明看似天衣无缝，" +
                        "唯有落地玻璃幕墙上倒映出的半秒雨伞轮廓暴露了时间差。" +
                        "修复师许清辞与昔日搭档被迫共处一室复盘当晚动线，在试探、猜忌与旧日情愫的交织下，" +
                        "一步步撕开幕后真凶精心编织的完美不在场谎言。",
                genres = listOf("悬疑", "情感", "反转"),
            ),
        )

    private val seriesById: Map<String, DramaSeriesInfo> = defaultSeries.associateBy { it.dramaId }

    val defaultEpisodes: ImmutableList<DramaEpisode> =
        persistentListOf(
            DramaEpisode(
                id = "drama_ep_01",
                dramaTitle = "星夜契约",
                episodeNumber = 1,
                totalEpisodes = 3,
                episodeTitle = "第 1 集：雨夜重逢",
                synopsis = "错身而过的七年后，他在拍卖场外再次认出那枚旧怀表。",
                videoUrl = URL_JELLYFISH,
                metrics =
                    DramaMetrics(
                        likeCount = 12800,
                        commentCount = DramaSampleComments.seedCountForEpisode("drama_ep_01"),
                        shareCount = 319,
                    ),
                durationMs = EP1_DURATION_MS,
                dramaId = DEFAULT_DRAMA_ID,
            ),
            DramaEpisode(
                id = "drama_ep_02",
                dramaTitle = "星夜契约",
                episodeNumber = 2,
                totalEpisodes = 3,
                episodeTitle = "第 2 集：逆转棋局",
                synopsis = "匿名合同突然曝光，董事会现场气氛瞬间凝固。",
                videoUrl = URL_BUTTERFLY,
                metrics =
                    DramaMetrics(
                        likeCount = 9640,
                        commentCount = DramaSampleComments.seedCountForEpisode("drama_ep_02"),
                        shareCount = 204,
                    ),
                durationMs = EP2_DURATION_MS,
                dramaId = DEFAULT_DRAMA_ID,
            ),
            DramaEpisode(
                id = "drama_ep_03",
                dramaTitle = "星夜契约",
                episodeNumber = 3,
                totalEpisodes = 3,
                episodeTitle = "第 3 集：隐藏证人",
                synopsis = "监控录像最后十秒揭示了当晚真正离开实验室的人影。",
                videoUrl = URL_FLOWER,
                metrics =
                    DramaMetrics(
                        likeCount = 15420,
                        commentCount = DramaSampleComments.seedCountForEpisode("drama_ep_03"),
                        shareCount = 488,
                    ),
                durationMs = EP3_DURATION_MS,
                dramaId = DEFAULT_DRAMA_ID,
            ),
            DramaEpisode(
                id = "drama_ep_04",
                dramaTitle = "暮色回响",
                episodeNumber = 1,
                totalEpisodes = 2,
                episodeTitle = "第 1 集：天台对峙",
                synopsis = "倒计时归零前，两条加密消息同时发往同一部旧手机。",
                videoUrl = URL_BEE,
                metrics =
                    DramaMetrics(
                        likeCount = 18310,
                        commentCount = DramaSampleComments.seedCountForEpisode("drama_ep_04"),
                        shareCount = 615,
                    ),
                durationMs = EP4_DURATION_MS,
                dramaId = SECOND_DRAMA_ID,
            ),
            DramaEpisode(
                id = "drama_ep_05",
                dramaTitle = "暮色回响",
                episodeNumber = 2,
                totalEpisodes = 2,
                episodeTitle = "第 2 集：黎明反转（大结局）",
                synopsis = "真相尘埃落定，所有的伏笔在这一刻严丝合缝地收束。",
                videoUrl = URL_BUNNY,
                metrics =
                    DramaMetrics(
                        likeCount = 24900,
                        commentCount = DramaSampleComments.seedCountForEpisode("drama_ep_05"),
                        shareCount = 1090,
                    ),
                durationMs = EP5_DURATION_MS,
                dramaId = SECOND_DRAMA_ID,
            ),
            DramaEpisode(
                id = "drama_ep_06",
                dramaTitle = "午夜账簿",
                episodeNumber = 1,
                totalEpisodes = 2,
                episodeTitle = "第 1 集：双面凭证",
                synopsis = "凌晨档案室里的手写凭证，意外揭开三年前退市风波的线头。",
                videoUrl = "$URL_FLOWER?ep=06",
                metrics =
                    DramaMetrics(
                        likeCount = 11200,
                        commentCount = DramaSampleComments.seedCountForEpisode("drama_ep_06"),
                        shareCount = 275,
                    ),
                durationMs = EP6_DURATION_MS,
                dramaId = THIRD_DRAMA_ID,
            ),
            DramaEpisode(
                id = "drama_ep_07",
                dramaTitle = "午夜账簿",
                episodeNumber = 2,
                totalEpisodes = 2,
                episodeTitle = "第 2 集：反收购前夜",
                synopsis = "稽核组进驻前半小时，加密账本原件在保险柜中不翼而飞。",
                videoUrl = "$URL_BEE?ep=07",
                metrics =
                    DramaMetrics(
                        likeCount = 13900,
                        commentCount = DramaSampleComments.seedCountForEpisode("drama_ep_07"),
                        shareCount = 340,
                    ),
                durationMs = EP7_DURATION_MS,
                dramaId = THIRD_DRAMA_ID,
            ),
            DramaEpisode(
                id = "drama_ep_08",
                dramaTitle = "玻璃不在场",
                episodeNumber = 1,
                totalEpisodes = 2,
                episodeTitle = "第 1 集：雨夜倒影",
                synopsis = "幕墙玻璃里多出的一把黑伞，打破了原本完美的不在场口供。",
                videoUrl = "$URL_BUTTERFLY?ep=08",
                metrics =
                    DramaMetrics(
                        likeCount = 14650,
                        commentCount = DramaSampleComments.seedCountForEpisode("drama_ep_08"),
                        shareCount = 290,
                    ),
                durationMs = EP8_DURATION_MS,
                dramaId = FOURTH_DRAMA_ID,
            ),
            DramaEpisode(
                id = "drama_ep_09",
                dramaTitle = "玻璃不在场",
                episodeNumber = 2,
                totalEpisodes = 2,
                episodeTitle = "第 2 集：真迹回位（大结局）",
                synopsis = "紫外灯照射出的隐形批注，指明了画作调包的真正时间点。",
                videoUrl = "$URL_JELLYFISH?ep=09",
                metrics =
                    DramaMetrics(
                        likeCount = 21300,
                        commentCount = DramaSampleComments.seedCountForEpisode("drama_ep_09"),
                        shareCount = 740,
                    ),
                durationMs = EP9_DURATION_MS,
                dramaId = FOURTH_DRAMA_ID,
            ),
        )

    /**
     * 按 `dramaId` 从本地目录解析剧集详情元信息；若传入自定义片单则自动合成兜底信息。
     */
    fun findSeriesById(
        dramaId: String,
        episodes: ImmutableList<DramaEpisode> = defaultEpisodes,
    ): DramaSeriesInfo? {
        val matchingEpisodes = episodes.filter { it.dramaId == dramaId }
        if (matchingEpisodes.isEmpty()) return seriesById[dramaId]
        val known = seriesById[dramaId]
        val firstEpisode = matchingEpisodes.first()
        return known?.copy(
            dramaTitle = firstEpisode.dramaTitle,
            totalEpisodes = matchingEpisodes.size,
            updatedEpisodeCount = matchingEpisodes.size,
        ) ?: DramaSeriesInfo(
            dramaId = dramaId,
            dramaTitle = firstEpisode.dramaTitle,
            totalEpisodes = matchingEpisodes.size,
            isCompleted = matchingEpisodes.size >= firstEpisode.totalEpisodes,
            updatedEpisodeCount = matchingEpisodes.size,
            synopsis = firstEpisode.synopsis,
            genres = emptyList(),
        )
    }

    /**
     * 仅从现有本地目录提取同题材相关推荐剧集（排除当前剧目，并按重叠题材数降序、目录序稳定排序）。
     */
    fun findRelatedSeries(
        dramaId: String,
        episodes: ImmutableList<DramaEpisode> = defaultEpisodes,
    ): ImmutableList<DramaSeriesInfo> {
        val currentSeries = findSeriesById(dramaId = dramaId, episodes = episodes) ?: return persistentListOf()
        val currentGenres = currentSeries.genres.toSet()
        return episodes
            .map { it.dramaId }
            .distinct()
            .filter { candidateId -> candidateId != dramaId }
            .mapNotNull { candidateId -> findSeriesById(dramaId = candidateId, episodes = episodes) }
            .mapNotNull { candidate ->
                val overlapCount =
                    if (currentGenres.isEmpty()) 0 else candidate.genres.count { genre -> genre in currentGenres }
                if (currentGenres.isNotEmpty() && overlapCount == 0) {
                    null
                } else {
                    candidate to overlapCount
                }
            }.sortedByDescending { (_, overlapCount) -> overlapCount }
            .map { (candidate, _) -> candidate }
            .toImmutableList()
    }
}
