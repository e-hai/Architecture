package xxx.yyy.zzz.core.ui

import androidx.compose.runtime.Composable

/**
 * iOS 端系统栏保持默认行为，不做额外隐藏/恢复干预。
 */
@Composable
actual fun SystemBarsImmersiveEffect(isImmersive: Boolean) = Unit
