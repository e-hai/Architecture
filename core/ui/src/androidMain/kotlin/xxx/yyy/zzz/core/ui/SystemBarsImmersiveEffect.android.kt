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
 * Android 端基于 [WindowInsetsControllerCompat] 控制状态栏与系统导航栏显隐：
 * 沉浸态下使用 `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE` 避免边缘滑动即永久弹出顶/底栏。
 */
@Composable
actual fun SystemBarsImmersiveEffect(isImmersive: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, isImmersive) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        if (controller != null) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (isImmersive) {
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            if (isImmersive && controller != null) {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
}
