package xxx.yyy.zzz.feature.drama.impl

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * 剧场页发现域（分类筛选 / 搜索 / 榜单）核心纯逻辑单测（零 Mock、基于真实本地目录）。
 */
class DramaDiscoveryTest {
    @Test
    fun testExtractGenresAndFilterCountsMatchCatalogExactly() {
        val catalog = DramaSampleCatalog.defaultEpisodes
        assertEquals(listOf("都市", "悬疑", "情感", "反转", "商战"), extractAvailableGenres(catalog))

        val expectedCounts =
            listOf(
                Triple<String?, Int, Int>(null, 4, 9),
                Triple(ALL_GENRE_LABEL, 4, 9),
                Triple("都市", 3, 7),
                Triple("悬疑", 4, 9),
                Triple("情感", 2, 5),
                Triple("反转", 2, 4),
                Triple("商战", 1, 2),
            )
        expectedCounts.forEach { (genre, expectedDramas, expectedEpisodes) ->
            val summary = computeGenreCountSummary(catalog, genre)
            assertEquals(expectedDramas, summary.dramaCount, "Mismatch drama count for $genre")
            assertEquals(expectedEpisodes, summary.episodeCount, "Mismatch episode count for $genre")
        }
    }
}
