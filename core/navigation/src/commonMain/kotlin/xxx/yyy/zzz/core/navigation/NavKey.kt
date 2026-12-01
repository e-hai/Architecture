package xxx.yyy.zzz.core.navigation

/**
 * 跨平台导航路由键契约接口（继承自 Jetpack Navigation 3 [androidx.navigation3.runtime.NavKey]）。
 * 每一个可导航的目的地页面均应实现此接口并标注 @Serializable，以支持跨进程与配置变更的返回栈序列化恢复。
 */
interface NavKey : androidx.navigation3.runtime.NavKey
