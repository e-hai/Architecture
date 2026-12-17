package xxx.yyy.zzz.shared

import org.koin.dsl.KoinAppDeclaration

/**
 * iOS Simulator 测试环境无需注入额外 Context。
 */
actual fun platformTestKoinDeclaration(): KoinAppDeclaration = {}
