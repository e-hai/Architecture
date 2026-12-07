package xxx.yyy.zzz.shared

import xxx.yyy.zzz.feature.drama.api.DEFAULT_DRAMA_ID
import xxx.yyy.zzz.feature.drama.api.DramaChartsNavKey
import xxx.yyy.zzz.feature.drama.api.DramaDetailNavKey
import xxx.yyy.zzz.feature.drama.api.DramaInfoNavKey
import xxx.yyy.zzz.feature.drama.api.DramaSearchNavKey
import xxx.yyy.zzz.feature.drama.api.FeedNavKey
import xxx.yyy.zzz.feature.drama.api.MineNavKey
import xxx.yyy.zzz.feature.drama.api.MineSection
import xxx.yyy.zzz.feature.drama.api.MineSectionNavKey
import xxx.yyy.zzz.feature.drama.api.TheaterNavKey
import xxx.yyy.zzz.feature.home.api.HomeNavKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppChromeStyleTest {
    @Test
    fun testTheaterAndMineUseDarkChromeWithoutTouchingPlaybackOrHome() {
        val theaterStyle = resolveAppChromeStyle(currentKey = TheaterNavKey, currentTopLevelKey = TheaterNavKey)
        assertTrue(theaterStyle.isDarkSurface)
        assertTrue(theaterStyle.useDarkNavBar)
        assertFalse(theaterStyle.isFullscreenPlayer)

        val infoStyle =
            resolveAppChromeStyle(
                currentKey = DramaInfoNavKey(dramaId = DEFAULT_DRAMA_ID),
                currentTopLevelKey = TheaterNavKey,
            )
        assertTrue(infoStyle.isDarkSurface)
        assertTrue(infoStyle.useDarkNavBar)
        assertFalse(infoStyle.isFullscreenPlayer)

        val searchStyle = resolveAppChromeStyle(currentKey = DramaSearchNavKey, currentTopLevelKey = TheaterNavKey)
        assertTrue(searchStyle.isDarkSurface)
        assertTrue(searchStyle.useDarkNavBar)
        assertFalse(searchStyle.isFullscreenPlayer)

        val chartsStyle = resolveAppChromeStyle(currentKey = DramaChartsNavKey, currentTopLevelKey = TheaterNavKey)
        assertTrue(chartsStyle.isDarkSurface)
        assertTrue(chartsStyle.useDarkNavBar)
        assertFalse(chartsStyle.isFullscreenPlayer)

        val mineStyle = resolveAppChromeStyle(currentKey = MineNavKey, currentTopLevelKey = MineNavKey)
        assertTrue(mineStyle.isDarkSurface)
        assertTrue(mineStyle.useDarkNavBar)
        assertFalse(mineStyle.isFullscreenPlayer)

        MineSection.entries.forEach { section ->
            val subStyle =
                resolveAppChromeStyle(
                    currentKey = MineSectionNavKey(section = section),
                    currentTopLevelKey = MineNavKey,
                )
            assertEquals(true, subStyle.isDarkSurface, "Expected dark surface for $section")
            assertEquals(true, subStyle.useDarkNavBar, "Expected dark bottom bar for $section")
            assertFalse(subStyle.isFullscreenPlayer)
        }

        val feedStyle = resolveAppChromeStyle(currentKey = FeedNavKey, currentTopLevelKey = FeedNavKey)
        assertFalse(feedStyle.isDarkSurface)
        assertTrue(feedStyle.useDarkNavBar)
        assertTrue(feedStyle.isFullscreenPlayer)

        val detailStyle =
            resolveAppChromeStyle(
                currentKey = DramaDetailNavKey(initialEpisodeIndex = 0),
                currentTopLevelKey = TheaterNavKey,
            )
        assertFalse(detailStyle.isDarkSurface)
        assertTrue(detailStyle.isFullscreenPlayer)

        val homeStyle = resolveAppChromeStyle(currentKey = HomeNavKey, currentTopLevelKey = HomeNavKey)
        assertFalse(homeStyle.isDarkSurface)
        assertFalse(homeStyle.useDarkNavBar)
        assertFalse(homeStyle.isFullscreenPlayer)
    }
}
