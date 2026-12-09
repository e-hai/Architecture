package xxx.yyy.zzz.feature.debug.api

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import xxx.yyy.zzz.core.navigation.NavKey
import xxx.yyy.zzz.core.navigation.NavResultKey

/**
 * 调试二级选择页路由键（用于演示 M-01 `NavResultKey` 带参往返通道）。
 *
 * @property requestTag 调用方传入的请求标识参数
 */
@Serializable
data class DebugPickerNavKey(
    val requestTag: String,
) : NavKey

/**
 * 调试二级选择页返回载荷（由 [DebugPickerResultKey] 进行强类型序列化与消费）。
 *
 * @property requestTag 透传回调用方的原始请求标识
 * @property selectedValue 用户在二级页选中的结果文本
 */
@Serializable
data class DebugPickerResult(
    val requestTag: String,
    val selectedValue: String,
)

/**
 * 调试二级选择页的强类型返回结果契约键。
 */
data object DebugPickerResultKey : NavResultKey<DebugPickerResult> {
    override val id: String = "debug.sample_picker"
    override val serializer: KSerializer<DebugPickerResult> = DebugPickerResult.serializer()
}
