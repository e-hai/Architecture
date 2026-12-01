package xxx.yyy.zzz.android.bridge.delegates

import androidx.media3.ui.AspectRatioFrameLayout
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * [resolveFeedResizeMode] 单元测试：
 * 校验竖屏 9:16 与常规画幅采用居中裁剪铺满，超宽幅或异常宽高回退 FIT 避免变形。
 */
class AndroidDramaFeedResizeModeTest {
    @Test
    fun portraitAndStandardAspectRatiosUseZoomFillCrop() {
        assertEquals(
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
            resolveFeedResizeMode(videoWidth = 1080, videoHeight = 1920),
        )
        assertEquals(
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
            resolveFeedResizeMode(videoWidth = 640, videoHeight = 360),
        )
        assertEquals(
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
            resolveFeedResizeMode(videoWidth = 720, videoHeight = 720),
        )
    }

    @Test
    fun ultraWideAndInvalidDimensionsFallbackToFit() {
        assertEquals(
            AspectRatioFrameLayout.RESIZE_MODE_FIT,
            resolveFeedResizeMode(videoWidth = 2560, videoHeight = 1000),
        )
        assertEquals(
            AspectRatioFrameLayout.RESIZE_MODE_FIT,
            resolveFeedResizeMode(videoWidth = 0, videoHeight = 0),
        )
        assertEquals(
            AspectRatioFrameLayout.RESIZE_MODE_FIT,
            resolveFeedResizeMode(videoWidth = -1, videoHeight = 720),
        )
    }
}
