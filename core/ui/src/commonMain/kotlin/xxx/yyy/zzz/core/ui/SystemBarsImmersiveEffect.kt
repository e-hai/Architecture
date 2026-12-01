package xxx.yyy.zzz.core.ui

import androidx.compose.runtime.Composable

/**
 * 跨平台系统栏沉浸式控制副作用。
 *
 * 在支持动态切换系统栏显隐的平台（Android）上，当 [isImmersive] 为 `true` 时隐藏状态栏与系统导航栏，
 * 切换回 `false` 或组件离开组合时自动恢复系统栏显示；iOS 端保持空实现。
 *
 * @param isImmersive 是否进入全屏沉浸式（隐藏系统状态栏与导航栏）
 */
@Composable
expect fun SystemBarsImmersiveEffect(isImmersive: Boolean)
