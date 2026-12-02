package xxx.yyy.zzz.shared.debug

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.mandatorySystemGestures
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import kotlinx.serialization.modules.PolymorphicModuleBuilder
import org.koin.core.module.Module
import xxx.yyy.zzz.core.navigation.NavKey
import xxx.yyy.zzz.core.navigation.Navigator
import xxx.yyy.zzz.feature.debug.api.DebugNavKey
import xxx.yyy.zzz.feature.debug.impl.DebugScreen
import xxx.yyy.zzz.feature.debug.impl.debugModule
import xxx.yyy.zzz.feature.debug.impl.navigation.debugEntry
import kotlin.math.roundToInt

private const val BALL_SIZE_DP = 48
private const val BALL_HORIZONTAL_MARGIN_DP = 12
private const val BALL_TOP_CLEARANCE_DP = 80
private const val BALL_BOTTOM_MARGIN_DP = 96
private const val BALL_SURFACE_COLOR = 0xFF1E1E26
private const val BALL_SURFACE_ALPHA = 0.72f
private const val BALL_BORDER_ALPHA = 0.45f

/**
 * 调试控制台跨端装配桥接（Debug 面板已启用分支）。
 * 当启用 `enableDebugPanel` 且工程包含 `:features:debug` 模块时编译此实现。
 */
internal object DebugPanelBridge {
    /** 当前分支是否已集成调试控制台。 */
    const val IS_ENABLED: Boolean = true

    /** 调试控制台路由键（供深度链接等统一装配方引用）。 */
    val debugKey: NavKey? = DebugNavKey

    /** 需要注入 Koin 容器的调试模块列表。 */
    val koinModules: List<Module> = listOf(debugModule)

    /** 构造从首页等业务页面跳转至调试控制台的回调。 */
    fun createNavigateAction(navigator: Navigator): (() -> Unit)? =
        {
            navigator.navigate(DebugNavKey)
        }

    /** 判断给定路由键是否为调试控制台路由。 */
    fun isDebugKey(key: NavKey): Boolean = key is DebugNavKey

    /** 向跨平台导航状态序列器注册调试控制台路由键。 */
    fun PolymorphicModuleBuilder<NavKey>.registerDebugNavKey() {
        subclass(DebugNavKey::class, DebugNavKey.serializer())
    }

    /** 向 Navigation 3 注册调试控制台页面入口。 */
    fun EntryProviderScope<NavKey>.registerDebugEntry(navigator: Navigator) {
        debugEntry(navigator)
    }

    /**
     * 叠在最外层 [NavDisplay] 之上的全局可拖动半透明调试悬浮球及覆盖式面板。
     * 不拦截页面其他区域的触摸事件；点击悬浮球后覆盖弹出 [DebugScreen]，返回后保持原页面状态不丢。
     */
    @Composable
    fun DebugFloatingOverlay(
        onOverlayVisibilityChange: (Boolean) -> Unit,
        modifier: Modifier = Modifier,
    ) {
        var isPanelOpen by rememberSaveable { mutableStateOf(false) }
        val currentVisibilityChange by rememberUpdatedState(onOverlayVisibilityChange)

        LaunchedEffect(isPanelOpen) {
            currentVisibilityChange(isPanelOpen)
        }

        NavigationBackHandler(
            state = rememberNavigationEventState(NavigationEventInfo.None),
            isBackEnabled = isPanelOpen,
            onBackCompleted = { isPanelOpen = false },
        )

        if (isPanelOpen) {
            Surface(
                modifier = modifier.fillMaxSize().testTag("debug_overlay_surface"),
            ) {
                DebugScreen(
                    onBack = { isPanelOpen = false },
                    modifier = Modifier.fillMaxSize().safeDrawingPadding(),
                )
            }
            return
        }

        FloatingDebugBallLayer(
            onOpenDebug = { isPanelOpen = true },
            modifier = modifier,
        )
    }
}

@Composable
private fun FloatingDebugBallLayer(
    onOpenDebug: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val ballSizePx = with(density) { BALL_SIZE_DP.dp.toPx() }
        val minXPx = with(density) { BALL_HORIZONTAL_MARGIN_DP.dp.toPx() }
        val topInsetPx =
            WindowInsets.statusBars
                .union(WindowInsets.displayCutout)
                .getTop(density)
                .toFloat()
        val bottomInsetPx =
            WindowInsets.navigationBars
                .union(WindowInsets.mandatorySystemGestures)
                .getBottom(density)
                .toFloat()
        val minYPx = topInsetPx + with(density) { BALL_TOP_CLEARANCE_DP.dp.toPx() }
        val bottomMarginPx = bottomInsetPx + with(density) { BALL_BOTTOM_MARGIN_DP.dp.toPx() }
        val maxXPx = (constraints.maxWidth.toFloat() - ballSizePx - minXPx).coerceAtLeast(minXPx)
        val maxYPx = (constraints.maxHeight.toFloat() - ballSizePx - bottomMarginPx).coerceAtLeast(minYPx)

        var offsetX by rememberSaveable { mutableFloatStateOf(maxXPx) }
        var offsetY by rememberSaveable { mutableFloatStateOf(minYPx) }

        Surface(
            onClick = onOpenDebug,
            shape = CircleShape,
            color = Color(BALL_SURFACE_COLOR).copy(alpha = BALL_SURFACE_ALPHA),
            border = BorderStroke(1.dp, Color.White.copy(alpha = BALL_BORDER_ALPHA)),
            modifier =
                Modifier
                    .offset {
                        IntOffset(
                            x = offsetX.coerceIn(minXPx, maxXPx).roundToInt(),
                            y = offsetY.coerceIn(minYPx, maxYPx).roundToInt(),
                        )
                    }.size(BALL_SIZE_DP.dp)
                    .pointerInput(maxXPx, maxYPx) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            offsetX = (offsetX + dragAmount.x).coerceIn(minXPx, maxXPx)
                            offsetY = (offsetY + dragAmount.y).coerceIn(minYPx, maxYPx)
                        }
                    }.testTag("debug_floating_ball"),
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "DBG",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
