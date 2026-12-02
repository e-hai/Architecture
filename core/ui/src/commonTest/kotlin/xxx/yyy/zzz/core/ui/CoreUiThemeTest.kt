package xxx.yyy.zzz.core.ui

import xxx.yyy.zzz.core.ui.generated.resources.Res
import xxx.yyy.zzz.core.ui.generated.resources.app_name
import xxx.yyy.zzz.core.ui.generated.resources.back
import xxx.yyy.zzz.core.ui.generated.resources.clear_log
import xxx.yyy.zzz.core.ui.generated.resources.debug_console_title
import xxx.yyy.zzz.core.ui.generated.resources.open_debug_console
import xxx.yyy.zzz.core.ui.generated.resources.sub_title
import xxx.yyy.zzz.core.ui.generated.resources.welcome_message
import kotlin.test.Test
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * 设计系统色板令牌与多语言资源描述符校验测试。
 */
class CoreUiThemeTest {
    @Test
    fun testThemeColorTokensDistinctAndOpaque() {
        val palette = listOf(Purple80, PurpleGrey80, Pink80, Purple40, PurpleGrey40, Pink40)
        assertEqualsSize(6, palette.toSet().size)
        palette.forEach { color ->
            assertTrue(color.alpha == 1f, "Expected opaque theme token, got $color")
        }
        assertNotEquals(Purple80, Purple40)
    }

    @Test
    fun testCoreUiStringResourceKeysGenerated() {
        val keys =
            listOf(
                Res.string.app_name,
                Res.string.welcome_message,
                Res.string.sub_title,
                Res.string.back,
                Res.string.open_debug_console,
                Res.string.debug_console_title,
                Res.string.clear_log,
            )
        assertEqualsSize(7, keys.toSet().size)
    }

    @Test
    fun testDramaDesignTokensFollowGridMotionAndContrastRules() {
        // 验证 4dp 间距刻度
        assertTrue(DramaSpacing.Xs.value % 4f == 0f)
        assertTrue(DramaSpacing.Sm.value % 4f == 0f)
        assertTrue(DramaSpacing.Md.value % 4f == 0f)
        assertTrue(DramaSpacing.Lg.value % 4f == 0f)
        assertTrue(DramaSpacing.Xl.value % 4f == 0f)

        // 验证统一动效语言时长约束
        assertTrue(DramaMotion.DURATION_FAST_MS in 100..200)
        assertTrue(DramaMotion.DURATION_STANDARD_MS in 200..300)
        assertTrue(DramaMotion.SCALE_ENTER in 0.9f..0.99f)

        // 验证品牌强调色与中性表面、文字色互相区分
        val surfaces =
            listOf(
                DramaColors.OverlayGlass,
                DramaColors.PanelSurface,
                DramaColors.CardSurface,
                DramaColors.CardSurfaceElevated,
                DramaColors.AccentBrand,
                DramaColors.TextPrimary,
            )
        assertEqualsSize(6, surfaces.toSet().size)
    }

    private fun assertEqualsSize(
        expected: Int,
        actual: Int,
    ) {
        assertTrue(expected == actual, "Expected $expected unique items, got $actual")
    }
}
