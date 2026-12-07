package xxx.yyy.zzz.feature.drama.api

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import xxx.yyy.zzz.core.navigation.NavResultKey

/**
 * 「我的 → 设置」二级页面回传的播放清晰度与预加载策略配置结果。
 *
 * @property preferredQuality 选中的清晰度偏好文案
 * @property wifiOnlyPreload 是否仅在 Wi-Fi 下自动预加载下一集
 */
@Serializable
data class DramaSettingsResult(
    val preferredQuality: String,
    val wifiOnlyPreload: Boolean,
)

/**
 * 「我的 → 设置」回传结果强类型契约键。
 */
data object DramaSettingsResultKey : NavResultKey<DramaSettingsResult> {
    override val id: String = "drama.settings_result"
    override val serializer: KSerializer<DramaSettingsResult> = DramaSettingsResult.serializer()
}
