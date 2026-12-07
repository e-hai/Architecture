package xxx.yyy.zzz.shared

import xxx.yyy.zzz.feature.drama.api.DramaDetailNavKey
import xxx.yyy.zzz.feature.drama.api.FeedNavKey
import xxx.yyy.zzz.feature.drama.api.MineNavKey
import xxx.yyy.zzz.feature.drama.api.MineSection
import xxx.yyy.zzz.feature.drama.api.MineSectionNavKey
import xxx.yyy.zzz.feature.drama.api.TheaterNavKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppChromeStyleTest {
    @Test
    fun testMineAndAllSubpagesUseDarkChromeWithoutTouchingPlaybackOrTheater() {
        val mineStyle = resolveAppChromeStyle(currentKey = MineNavKey, currentTopLevelKey = MineNavKey)
        assertTrue(mineStyle.isMineDarkSurface)
        assertTrue(mineStyle.useDarkNavBar)
        assertFalse(mineStyle.isFullscreenPlayer)

        MineSection.entries.forEach { section ->
            val subStyle =
                resolveAppChromeStyle(
                    currentKey = MineSectionNavKey(section = section),
                    currentTopLevelKey = MineNavKey,
                )
            assertEquals(true, subStyle.isMineDarkSurface, "Expected dark surface for $section")
            assertEquals(true, subStyle.useDarkNavBar, "Expected dark bottom bar for $section")
            assertFalse(subStyle.isFullscreenPlayer)
        }

        val feedStyle = resolveAppChromeStyle(currentKey = FeedNavKey, currentTopLevelKey = FeedNavKey)
        assertFalse(feedStyle.isMineDarkSurface)
        assertTrue(feedStyle.useDarkNavBar)
        assertTrue(feedStyle.isFullscreenPlayer)

        val detailStyle =
            resolveAppChromeStyle(
                currentKey = DramaDetailNavKey(initialEpisodeIndex = 0),
                currentTopLevelKey = TheaterNavKey,
            )
        assertFalse(detailStyle.isMineDarkSurface)
        assertTrue(detailStyle.isFullscreenPlayer)

        val theaterStyle = resolveAppChromeStyle(currentKey = TheaterNavKey, currentTopLevelKey = TheaterNavKey)
        assertFalse(theaterStyle.isMineDarkSurface)
        assertFalse(theaterStyle.useDarkNavBar)
        assertFalse(theaterStyle.isFullscreenPlayer)
    }
}
