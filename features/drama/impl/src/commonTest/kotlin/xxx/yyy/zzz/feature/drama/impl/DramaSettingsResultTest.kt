package xxx.yyy.zzz.feature.drama.impl

import xxx.yyy.zzz.core.navigation.NavigationState
import xxx.yyy.zzz.core.navigation.Navigator
import xxx.yyy.zzz.feature.drama.api.DramaSettingsResult
import xxx.yyy.zzz.feature.drama.api.DramaSettingsResultKey
import xxx.yyy.zzz.feature.drama.api.FeedNavKey
import xxx.yyy.zzz.feature.drama.api.MineNavKey
import xxx.yyy.zzz.feature.drama.api.MineSection
import xxx.yyy.zzz.feature.drama.api.MineSectionNavKey
import xxx.yyy.zzz.feature.drama.api.TheaterNavKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 「我的 → 设置」二级页面返回结果链路契约测试。
 */
class DramaSettingsResultTest {
    @Test
    fun testSettingsGoBackWithResultCancelAndTabIsolation() {
        val state =
            NavigationState(
                startKey = FeedNavKey,
                topLevelKeys = setOf(FeedNavKey, TheaterNavKey, MineNavKey),
            )
        val navigator = Navigator(state)
        val expected = DramaSettingsResult(preferredQuality = "1080P 超清", wifiOnlyPreload = false)

        // 进入 我的 -> 设置，确认并带回结果
        navigator.navigate(MineNavKey)
        navigator.navigate(MineSectionNavKey(MineSection.SETTINGS))
        assertTrue(navigator.goBackWithResult(DramaSettingsResultKey, expected))
        assertEquals(MineNavKey, state.currentKey)
        assertTrue(navigator.hasResult(DramaSettingsResultKey))
        assertEquals(expected, navigator.consumeResult(DramaSettingsResultKey))
        assertNull(navigator.consumeResult(DramaSettingsResultKey))

        // 取消返回：不写入结果
        navigator.navigate(MineSectionNavKey(MineSection.SETTINGS))
        navigator.goBack()
        assertEquals(MineNavKey, state.currentKey)
        assertFalse(navigator.hasResult(DramaSettingsResultKey))

        // 暂存结果 + 切 Tab 隔离验证 + 回到 Mine 消费
        val staged = DramaSettingsResult(preferredQuality = "720P 高清", wifiOnlyPreload = true)
        navigator.navigate(MineSectionNavKey(MineSection.SETTINGS))
        navigator.setResult(DramaSettingsResultKey, staged)
        navigator.navigate(TheaterNavKey)
        assertFalse(navigator.hasResult(DramaSettingsResultKey))
        navigator.goBack()
        assertEquals(MineSectionNavKey(MineSection.SETTINGS), state.currentKey)
        navigator.goBack()
        assertEquals(MineNavKey, state.currentKey)
        assertEquals(staged, navigator.consumeResult(DramaSettingsResultKey))
    }

    @Test
    fun testFormatDramaSettingsSummary() {
        val wifiOnly = DramaSettingsResult(preferredQuality = "1080P 超清", wifiOnlyPreload = true)
        val cellularAllowed = DramaSettingsResult(preferredQuality = "480P 省流", wifiOnlyPreload = false)

        assertEquals("1080P 超清 · 仅 Wi-Fi 预加载", formatDramaSettingsSummary(wifiOnly))
        assertEquals("480P 省流 · 移动网络允许预加载", formatDramaSettingsSummary(cellularAllowed))
    }
}
