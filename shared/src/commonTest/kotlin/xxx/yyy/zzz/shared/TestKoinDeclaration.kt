package xxx.yyy.zzz.shared

import org.koin.dsl.KoinAppDeclaration

/**
 * 为跨平台 Koin 集成测试提供宿主环境注入声明（Android Host 注入 Robolectric Context）。
 */
expect fun platformTestKoinDeclaration(): KoinAppDeclaration
