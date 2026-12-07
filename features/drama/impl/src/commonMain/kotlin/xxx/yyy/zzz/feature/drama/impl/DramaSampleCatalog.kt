package xxx.yyy.zzz.feature.drama.impl

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import xxx.yyy.zzz.feature.drama.api.DEFAULT_DRAMA_ID
import xxx.yyy.zzz.feature.drama.api.DramaEpisode
import xxx.yyy.zzz.feature.drama.api.DramaMetrics
import xxx.yyy.zzz.feature.drama.api.SECOND_DRAMA_ID

/**
 * 短剧 P0/P1 原型示例剧集数据源（使用公开 HTTPS MP4 测试流，涵盖两部短剧以支持跨剧追更与历史排序验证）。
 */
internal object DramaSampleCatalog {
    private const val EP1_DURATION_MS = 10_000L
    private const val EP2_DURATION_MS = 7_500L
    private const val EP3_DURATION_MS = 5_000L
    private const val EP4_DURATION_MS = 4_000L
    private const val EP5_DURATION_MS = 10_000L

    val defaultEpisodes: ImmutableList<DramaEpisode> =
        persistentListOf(
            DramaEpisode(
                id = "drama_ep_01",
                dramaTitle = "星夜契约",
                episodeNumber = 1,
                totalEpisodes = 3,
                episodeTitle = "第 1 集：雨夜重逢",
                synopsis = "错身而过的七年后，他在拍卖场外再次认出那枚旧怀表。",
                videoUrl = "https://test-videos.co.uk/vids/jellyfish/mp4/h264/360/Jellyfish_360_10s_1MB.mp4",
                metrics = DramaMetrics(likeCount = 12800, commentCount = 642, shareCount = 319),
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
                videoUrl = "https://flutter.github.io/assets-for-api-docs/assets/videos/butterfly.mp4",
                metrics = DramaMetrics(likeCount = 9640, commentCount = 518, shareCount = 204),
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
                videoUrl = "https://interactive-examples.mdn.mozilla.net/media/cc0-videos/flower.mp4",
                metrics = DramaMetrics(likeCount = 15420, commentCount = 930, shareCount = 488),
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
                videoUrl = "https://flutter.github.io/assets-for-api-docs/assets/videos/bee.mp4",
                metrics = DramaMetrics(likeCount = 18310, commentCount = 1120, shareCount = 615),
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
                videoUrl = "https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/360/Big_Buck_Bunny_360_10s_1MB.mp4",
                metrics = DramaMetrics(likeCount = 24900, commentCount = 2045, shareCount = 1090),
                durationMs = EP5_DURATION_MS,
                dramaId = SECOND_DRAMA_ID,
            ),
        )
}
