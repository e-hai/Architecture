package xxx.yyy.zzz.core.ui

import androidx.compose.runtime.Composable

/**
 * 跨平台系统栏沉浸式与浅/深色图标控制副作用。
 *
 * - 当 [isImmersive] 为 `true`（沉浸式播放页）时隐藏状态栏与系统导航栏，保持播放页既有行为不变。
 * - 当 [isImmersive] 为 `false` 时恢复显示系统栏，并依据 [darkSystemBars] 在深色页（如「我的」及二级页）切换浅色状态栏/导航栏图标。
 *
 * @param isImmersive 是否进入全屏沉浸式（隐藏系统状态栏与导航栏）
 * @param darkSystemBars 非沉浸态下系统栏是否处于深色背景并需要浅色图标
 */
@Composable
expect fun SystemBarsImmersiveEffect(
    isImmersive: Boolean,
    darkSystemBars: Boolean = false,
)
