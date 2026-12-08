package xxx.yyy.zzz.feature.drama.impl

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import xxx.yyy.zzz.core.datastore.FakeKeyValueStorage
import xxx.yyy.zzz.feature.drama.api.DramaCommentScope
import xxx.yyy.zzz.feature.drama.api.MAX_COMMENT_LENGTH
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val MIN_POPULATED_COMMENTS_PER_EP = 8

/**
 * D-14 真实评论数据集、最新排序、空集真数据、角标同源及重启持久化单元测试（Fake over Mock）。
 */
class DramaCommentTest {
    @Test
    fun testSeedDatasetHasPlotSpecificCommentsEmptyNinthEpisodeAndSyncedCatalogCounts() {
        val episodes = DramaSampleCatalog.defaultEpisodes
        assertEquals(9, episodes.size)

        episodes.forEach { ep ->
            val seedList = DramaSampleComments.seedCommentsForEpisode(ep.id)
            assertEquals(seedList.size, ep.metrics.commentCount, "Catalog commentCount mismatch for ${ep.id}")
            if (ep.id == "drama_ep_09") {
                assertEquals(0, seedList.size, "drama_ep_09 must stay true empty")
            } else {
                assertTrue(
                    seedList.size >= MIN_POPULATED_COMMENTS_PER_EP,
                    "${ep.id} has only ${seedList.size} seed comments",
                )
            }
            assertEquals(seedList.size, seedList.map { it.content }.distinct().size, "Duplicate comment in ${ep.id}")
            seedList.forEach { c ->
                assertFalse(c.content.contains("后续阶段接入"), "Forbidden placeholder text in ${c.id}")
                assertTrue(c.authorName.isNotBlank() && c.avatarInitial.isNotBlank() && c.relativeTimeLabel.isNotBlank())
            }
        }
    }

    @Test
    fun testNewestFirstOrderAndScopeSwitchingAcrossEpisodeAndSeries() =
        runTest {
            val store = DramaCommentStoreState()
            val ep1 = DramaSampleCatalog.defaultEpisodes.first()

            val epItems = resolveCommentItems(ep1.dramaId, ep1.id, DramaCommentScope.EPISODE, store)
            assertEquals(10, epItems.size)
            assertTrue(epItems.first().comment.createdAtEpochMinutes > epItems.last().comment.createdAtEpochMinutes)
            assertEquals("3 分钟前", epItems.first().comment.relativeTimeLabel)
            assertEquals("3 天前", epItems.last().comment.relativeTimeLabel)
            assertEquals(null, epItems.first().episodeBadgeLabel)

            val seriesItems = resolveCommentItems(ep1.dramaId, ep1.id, DramaCommentScope.SERIES, store)
            assertEquals(26, seriesItems.size)
            assertTrue(seriesItems.first().comment.createdAtEpochMinutes > seriesItems.last().comment.createdAtEpochMinutes)
            assertTrue(seriesItems.all { it.episodeBadgeLabel != null })
        }

    @Test
    fun testPostValidationTopInsertionLikeToggleAndRestartPersistence() =
        runTest {
            val storage = FakeKeyValueStorage()
            val repo1 = DramaCommentRepository(storage)
            val ep1 = DramaSampleCatalog.defaultEpisodes.first()

            assertEquals(DramaCommentPostResult.EmptyContent, repo1.postComment(ep1, "   "))
            val tooLong = "测".repeat(MAX_COMMENT_LENGTH + 1)
            assertEquals(DramaCommentPostResult.ExceedsMaxLength, repo1.postComment(ep1, tooLong))

            val exactLimit = "赞".repeat(MAX_COMMENT_LENGTH)
            val limitResult = repo1.postComment(ep1, exactLimit)
            assertTrue(limitResult is DramaCommentPostResult.Success)

            val customResult = repo1.postComment(ep1, "怀表细节拍得太好了")
            assertTrue(customResult is DramaCommentPostResult.Success)

            val seedTopId = DramaSampleComments.seedCommentsForEpisode(ep1.id).first().id
            assertTrue(repo1.toggleLikeComment(seedTopId))

            // Simulate full process restart with a fresh repository backed by the same KeyValueStorage
            val repo2 = DramaCommentRepository(storage)
            val restoredState = repo2.commentStateFlow.first()
            assertEquals(12, computeEpisodeCommentCount(ep1.id, restoredState))
            assertEquals(28, computeSeriesCommentCount(ep1.dramaId, restoredState))

            val restoredItems = resolveCommentItems(ep1.dramaId, ep1.id, DramaCommentScope.EPISODE, restoredState)
            assertEquals(12, restoredItems.size)
            val top = restoredItems.first().comment
            assertTrue(top.isMine)
            assertEquals("我", top.authorName)
            assertEquals("刚刚", top.relativeTimeLabel)
            assertEquals("怀表细节拍得太好了", top.content)

            val likedSeed = restoredItems.first { it.comment.id == seedTopId }
            assertTrue(likedSeed.isLiked)
            assertEquals(likedSeed.comment.baseLikeCount + 1, likedSeed.displayedLikeCount)
        }
}
