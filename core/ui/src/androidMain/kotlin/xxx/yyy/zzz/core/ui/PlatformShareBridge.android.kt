package xxx.yyy.zzz.core.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

private tailrec fun Context.findShareActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findShareActivity()
        else -> null
    }

/**
 * Android 原生剪贴板与系统 `ACTION_SEND` 分享 Chooser 桥接实现。
 */
private class AndroidPlatformShareBridge(
    private val context: Context,
) : PlatformShareBridge {
    @Suppress("TooGenericExceptionCaught")
    override fun copyTextToClipboard(
        label: String,
        text: String,
    ): PlatformClipboardResult {
        if (text.isBlank()) {
            return PlatformClipboardResult.Failure("复制内容为空，未写入系统剪贴板")
        }
        return try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            writeClipAndVerify(clipboard = clipboard, label = label, text = text)
        } catch (err: RuntimeException) {
            PlatformClipboardResult.Failure("写入系统剪贴板失败：${err.message ?: "系统拒绝访问"}")
        }
    }

    private fun writeClipAndVerify(
        clipboard: ClipboardManager?,
        label: String,
        text: String,
    ): PlatformClipboardResult {
        if (clipboard == null) return PlatformClipboardResult.Failure("系统剪贴板服务不可用")
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        return if (!clipboard.hasPrimaryClip()) {
            PlatformClipboardResult.Failure("系统剪贴板未确认写入")
        } else {
            val readBack =
                runCatching {
                    clipboard.primaryClip
                        ?.takeIf { it.itemCount > 0 }
                        ?.getItemAt(0)
                        ?.coerceToText(context)
                        ?.toString()
                }.getOrNull()
            if (readBack != null && readBack != text) {
                PlatformClipboardResult.Failure("剪贴板回读内容不一致")
            } else {
                PlatformClipboardResult.Success
            }
        }
    }

    override fun shareText(
        title: String,
        text: String,
    ): PlatformShareResult {
        if (text.isBlank()) {
            return PlatformShareResult.Unavailable("分享内容为空，无法发起系统分享")
        }
        val sendIntent =
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TEXT, text)
            }
        val chooserIntent = Intent.createChooser(sendIntent, title)
        val activity = context.findShareActivity()
        if (activity == null) {
            chooserIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launchContext: Context = activity ?: context.applicationContext
        val canResolve = chooserIntent.resolveActivity(launchContext.packageManager) != null
        return if (!canResolve) {
            fallbackCopyShareText(title = title, text = text, baseReason = "未检测到系统分享接收应用")
        } else {
            try {
                launchContext.startActivity(chooserIntent)
                PlatformShareResult.Launched
            } catch (_: ActivityNotFoundException) {
                fallbackCopyShareText(title = title, text = text, baseReason = "系统分享面板不可用")
            } catch (_: SecurityException) {
                fallbackCopyShareText(title = title, text = text, baseReason = "系统拒绝拉起分享面板")
            }
        }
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
 * 记住绑定当前 Android 上下文的 [PlatformShareBridge] 实例。
 */
@Composable
actual fun rememberPlatformShareBridge(): PlatformShareBridge {
    val context = LocalContext.current
    return remember(context) { AndroidPlatformShareBridge(context) }
}
