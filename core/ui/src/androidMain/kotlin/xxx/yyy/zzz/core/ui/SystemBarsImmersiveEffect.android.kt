package xxx.yyy.zzz.core.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

/**
 * Android 端基于 [WindowInsetsControllerCompat] 控制状态栏与系统导航栏显隐及图标明暗：
 * 沉浸态（播放页）保持隐藏系统栏逻辑不变；非沉浸态按 `darkSystemBars` 切换深底浅色图标。
 */
@Composable
actual fun SystemBarsImmersiveEffect(
    isImmersive: Boolean,
    darkSystemBars: Boolean,
) {
    val view = LocalView.current
    DisposableEffect(view, isImmersive, darkSystemBars) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        if (controller != null) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (isImmersive) {
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
                controller.isAppearanceLightStatusBars = !darkSystemBars
                controller.isAppearanceLightNavigationBars = !darkSystemBars
            }
        }
        onDispose {
            if (controller != null) {
                if (isImmersive) {
                    controller.show(WindowInsetsCompat.Type.systemBars())
                }
                if (darkSystemBars) {
                    controller.isAppearanceLightStatusBars = true
                    controller.isAppearanceLightNavigationBars = true
                }
            }
        }
    }
}
