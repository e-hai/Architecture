package xxx.yyy.zzz.feature.drama.impl

import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import xxx.yyy.zzz.core.datastore.FakeKeyValueStorage
import xxx.yyy.zzz.feature.drama.api.DEFAULT_DRAMA_ID
import xxx.yyy.zzz.feature.drama.api.DramaEpisode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * [DramaUserStateRepository]、我的收藏构造与双击/长按纯函数规则单元测试。
 */
class DramaUserStateRepositoryTest {
    @Test
    fun testEncodeAndDecodeDramaIdSetDeduplicatesSortsAndTrims() {
        val encoded = encodeDramaIdSet(setOf(" ep_2 ", "", "ep_1", "ep_2"))
        assertEquals("ep_1,ep_2", encoded)
        assertEquals(setOf("ep_1", "ep_2"), decodeDramaIdSet(" ep_1 , , ep_2,ep_1 "))
        assertTrue(decodeDramaIdSet(null).isEmpty())
    }

    @Test
    fun testRepositoryFollowUnfollowAndLikeEpisodeArePersisted() =
        runTest {
            val storage = FakeKeyValueStorage()
            val repo = DramaUserStateRepository(storage)

            assertTrue(repo.followedDramaIdsFlow.first().isEmpty())
            assertTrue(repo.toggleFollowDrama(DEFAULT_DRAMA_ID))
            assertTrue(DEFAULT_DRAMA_ID in repo.followedDramaIdsFlow.first())

            // 幂等点赞不会取消已点赞状态
            assertTrue(repo.likeEpisode("drama_ep_01"))
            assertFalse(repo.likeEpisode("drama_ep_01"))
            assertTrue("drama_ep_01" in repo.likedEpisodeIdsFlow.first())

            repo.unfollowDrama(DEFAULT_DRAMA_ID)
            assertFalse(DEFAULT_DRAMA_ID in repo.followedDramaIdsFlow.first())
        }

    @Test
    fun testBuildFollowedDramaItemsPicksLatestWatchedIndexOrDefaultsToZero() {
        val episodes =
            persistentListOf(
                DramaEpisode(
                    id = "ep_1",
                    dramaTitle = "星夜契约",
                    episodeNumber = 1,
                    totalEpisodes = 3,
                    episodeTitle = "第 1 集",
                    synopsis = "s1",
                    videoUrl = "https://example.com/1.mp4",
                    durationMs = 10_000L,
                    dramaId = "drama_a",
                ),
                DramaEpisode(
                    id = "ep_2",
                    dramaTitle = "星夜契约",
                    episodeNumber = 2,
                    totalEpisodes = 3,
                    episodeTitle = "第 2 集",
                    synopsis = "s2",
                    videoUrl = "https://example.com/2.mp4",
                    durationMs = 10_000L,
                    dramaId = "drama_a",
                ),
                DramaEpisode(
                    id = "ep_b1",
                    dramaTitle = "第二部短剧",
                    episodeNumber = 1,
                    totalEpisodes = 1,
                    episodeTitle = "第 1 集",
                    synopsis = "b1",
                    videoUrl = "https://example.com/b1.mp4",
                    durationMs = 10_000L,
                    dramaId = "drama_b",
                ),
            )
        val watched =
            listOf(
                WatchedEpisodeRecord(
                    index = 1,
                    episode = episodes[1],
                    positionMs = 5_000L,
                    progressPercent = 50,
                ),
            )

        val items = buildFollowedDramaItems(episodes, setOf("drama_a", "drama_b"), watched)
        assertEquals(2, items.size)
        assertEquals("drama_a", items[0].dramaId)
        assertEquals(1, items[0].targetEpisodeIndex)
        assertEquals(2, items[0].latestWatchedEpisodeNumber)
        assertEquals(50, items[0].latestProgressPercent)

        // 无观看记录的追剧默认从该剧第一集索引开看
        assertEquals("drama_b", items[1].dramaId)
        assertEquals(2, items[1].targetEpisodeIndex)
        assertEquals(null, items[1].latestWatchedEpisodeNumber)
    }

    @Test
    fun testResolvePureTapActionDetectsDoubleTapWithinWindowOnly() {
        assertEquals(
            DramaTapResolution.DOUBLE_TAP,
            resolvePureTapAction(
                pendingSingleTapActive = true,
                lastTapReleaseUptimeMs = 1_000L,
                currentDownUptimeMs = 1_250L,
            ),
        )
        assertEquals(
            DramaTapResolution.SCHEDULE_SINGLE_TAP,
            resolvePureTapAction(
                pendingSingleTapActive = true,
                lastTapReleaseUptimeMs = 1_000L,
                currentDownUptimeMs = 1_350L,
            ),
        )
        assertEquals(
            DramaTapResolution.SCHEDULE_SINGLE_TAP,
            resolvePureTapAction(
                pendingSingleTapActive = false,
                lastTapReleaseUptimeMs = 1_000L,
                currentDownUptimeMs = 1_100L,
            ),
        )
    }
}
