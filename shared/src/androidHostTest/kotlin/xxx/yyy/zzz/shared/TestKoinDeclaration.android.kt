package xxx.yyy.zzz.shared

import androidx.test.platform.app.InstrumentationRegistry
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.KoinAppDeclaration

/**
 * Android Host 单元测试下注入 Robolectric [android.content.Context]，供 DataStore 与 Room 初始化使用。
 */
actual fun platformTestKoinDeclaration(): KoinAppDeclaration =
    {
        androidContext(InstrumentationRegistry.getInstrumentation().targetContext)
    }
