package xxx.yyy.zzz.core.navigation

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val ROBOLECTRIC_SDK = 34

/**
 * Android Host JVM 侧 Compose 运行时测试基类，通过 Robolectric 提供 Android 系统存根环境。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [ROBOLECTRIC_SDK])
actual abstract class NavigationComposeTest
