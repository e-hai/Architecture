package xxx.yyy.zzz.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectMake
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIPasteboard
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.UIKit.popoverPresentationController

private const val POPOVER_ANCHOR_HALF_RATIO = 0.5
private const val POPOVER_MIN_SIZE = 1.0

private fun findTopViewController(): UIViewController? {
    val scenes = UIApplication.sharedApplication.connectedScenes
    val visibleWindows =
        scenes
            .flatMap { scene -> (scene as? UIWindowScene)?.windows.orEmpty().mapNotNull { it as? UIWindow } }
            .filter { !it.isHidden() && it.rootViewController != null }
    val keyWindow =
        visibleWindows.firstOrNull { it.isKeyWindow() }
            ?: visibleWindows.maxByOrNull { it.windowLevel }
    var current = keyWindow?.rootViewController
    while (current?.presentedViewController?.isBeingDismissed() == false) {
        current = current.presentedViewController
    }
    return current
}

/**
 * iOS 原生 `UIPasteboard` 与 `UIActivityViewController` 分享面板桥接实现。
 *
 * 已知平台差异：iOS 系统剪贴板写入/回读可能弹出系统剪贴板提示横幅，且后台回读受系统策略限制；
 * 在 Modal 转场或无可用顶层 `UIViewController` 时会自动降级为复制剪贴板（[PlatformShareResult.FallbackCopied]）。
 * 安全提示：严禁将凭证、令牌（Token）或敏感日志写入系统剪贴板。
 */
private class IosPlatformShareBridge : PlatformShareBridge {
    override fun copyTextToClipboard(
        label: String,
        text: String,
    ): PlatformClipboardResult {
        if (text.isBlank()) {
            return PlatformClipboardResult.Failure("复制内容为空，未写入系统剪贴板")
        }
        val pasteboard = UIPasteboard.generalPasteboard
        pasteboard.string = text
        val verified = pasteboard.string
        return if (verified == text) {
            PlatformClipboardResult.Success
        } else {
            PlatformClipboardResult.Failure("iOS 系统剪贴板回读校验失败")
        }
    }

    @OptIn(ExperimentalForeignApi::class)
    override fun shareText(
        title: String,
        text: String,
    ): PlatformShareResult {
        if (text.isBlank()) {
            return PlatformShareResult.Unavailable("分享内容为空，无法调起系统分享")
        }
        val topController = findTopViewController()
        return if (topController == null) {
            fallbackCopyShareText(title = title, text = text, baseReason = "当前无可承载系统分享弹窗的视图控制器")
        } else {
            presentActivitySheet(topController = topController, text = text)
        }
    }

    @OptIn(ExperimentalForeignApi::class)
    private fun presentActivitySheet(
        topController: UIViewController,
        text: String,
    ): PlatformShareResult {
        val activityController =
            UIActivityViewController(
                activityItems = listOf(text),
                applicationActivities = null,
            )
        activityController.popoverPresentationController?.apply {
            sourceView = topController.view
            val boundsRect =
                topController.view.bounds.useContents {
                    CGRectMake(
                        size.width * POPOVER_ANCHOR_HALF_RATIO,
                        size.height * POPOVER_ANCHOR_HALF_RATIO,
                        POPOVER_MIN_SIZE,
                        POPOVER_MIN_SIZE,
                    )
                }
            sourceRect = boundsRect
        }
        topController.presentViewController(activityController, animated = true, completion = null)
        return PlatformShareResult.Launched
    }

    private fun fallbackCopyShareText(
        title: String,
        text: String,
        baseReason: String,
    ): PlatformShareResult =
        when (val copyResult = copyTextToClipboard(label = title, text = text)) {
            is PlatformClipboardResult.Success -> {
                PlatformShareResult.FallbackCopied("$baseReason，已自动复制链接到剪贴板")
            }

            is PlatformClipboardResult.Failure -> {
                PlatformShareResult.Unavailable("$baseReason（且自动复制失败：${copyResult.reason}）")
            }
        }
}

/**
 * 记住 iOS 平台分享与剪贴板桥接实例。
 */
@Composable
actual fun rememberPlatformShareBridge(): PlatformShareBridge = remember { IosPlatformShareBridge() }
