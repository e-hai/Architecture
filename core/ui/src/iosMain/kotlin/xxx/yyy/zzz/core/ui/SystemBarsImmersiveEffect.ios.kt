package xxx.yyy.zzz.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import platform.UIKit.UIApplication
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene

private fun applyWindowUserInterfaceStyle(style: UIUserInterfaceStyle) {
    val scenes = UIApplication.sharedApplication.connectedScenes
    scenes.forEach { scene ->
        val windowScene = scene as? UIWindowScene ?: return@forEach
        windowScene.windows.forEach { item ->
            val window = item as? UIWindow ?: return@forEach
            window.overrideUserInterfaceStyle = style
            window.rootViewController?.setNeedsStatusBarAppearanceUpdate()
        }
    }
}

/**
 * iOS 端仅在非沉浸式深色页面（如「我的」及其二级页）将窗口界面风格切为 Dark，
 * 以使状态栏时间/信号图标呈浅色且底部 Home Indicator 适配深底；沉浸式播放页保持原有状态不干预。
 */
@Composable
actual fun SystemBarsImmersiveEffect(
    isImmersive: Boolean,
    darkSystemBars: Boolean,
) {
    DisposableEffect(isImmersive, darkSystemBars) {
        if (!isImmersive) {
            val style =
                if (darkSystemBars) {
                    UIUserInterfaceStyle.UIUserInterfaceStyleDark
                } else {
                    UIUserInterfaceStyle.UIUserInterfaceStyleUnspecified
                }
            applyWindowUserInterfaceStyle(style)
        }
        onDispose {
            if (darkSystemBars) {
                applyWindowUserInterfaceStyle(UIUserInterfaceStyle.UIUserInterfaceStyleUnspecified)
            }
        }
    }
}
