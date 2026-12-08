package xxx.yyy.zzz.core.ui

import androidx.compose.runtime.Composable

/**
 * 系统剪贴板写入结果契约：
 * 仅当平台明确确认剪贴板写入且校验成功后才返回 [Success]，避免假阳性提示。
 */
sealed interface PlatformClipboardResult {
    data object Success : PlatformClipboardResult

    data class Failure(
        val reason: String,
    ) : PlatformClipboardResult
}

/**
 * 系统原生分享面板调起结果契约。
 */
sealed interface PlatformShareResult {
    /** 已成功拉起系统分享面板 / Activity Chooser / UIActivityViewController。 */
    data object Launched : PlatformShareResult

    /** 无法拉起系统分享面板时，已执行显式降级写入剪贴板。 */
    data class FallbackCopied(
        val reason: String,
    ) : PlatformShareResult

    /** 无法拉起系统分享面板且降级复制亦失败时的明确错误反馈。 */
    data class Unavailable(
        val reason: String,
    ) : PlatformShareResult
}

/**
 * 跨平台系统分享与剪贴板门面（供业务 UI 通过 Compose `expect/actual` 注入真实系统能力，并在单测中用 Fake 替换）。
 */
interface PlatformShareBridge {
    /**
     * 将文本写入系统剪贴板并回读校验是否写入成功。
     */
    fun copyTextToClipboard(
        label: String,
        text: String,
    ): PlatformClipboardResult

    /**
     * 拉起系统原生分享面板；不可用时执行明确可感知的降级策略。
     */
    fun shareText(
        title: String,
        text: String,
    ): PlatformShareResult
}

/**
 * 获取当前宿主平台对应的 [PlatformShareBridge] 实例。
 */
@Composable
expect fun rememberPlatformShareBridge(): PlatformShareBridge
