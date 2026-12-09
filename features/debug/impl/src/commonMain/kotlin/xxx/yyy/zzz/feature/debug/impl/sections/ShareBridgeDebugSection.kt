package xxx.yyy.zzz.feature.debug.impl.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import xxx.yyy.zzz.core.log.LogTags
import xxx.yyy.zzz.core.ui.PlatformClipboardResult
import xxx.yyy.zzz.core.ui.PlatformShareBridge
import xxx.yyy.zzz.core.ui.PlatformShareResult
import xxx.yyy.zzz.core.ui.rememberPlatformShareBridge
import xxx.yyy.zzz.feature.debug.api.DebugCategory
import xxx.yyy.zzz.feature.debug.api.DebugSection

private const val SAMPLE_CLIPBOARD_LABEL = "模板剪贴板校验"
private const val SAMPLE_CLIPBOARD_PREFIX = "ArchTemplate-Clip-"
private const val SAMPLE_SHARE_TITLE = "KMP 跨平台架构示例分享"
private const val SAMPLE_SHARE_TEXT = "KMP Architecture Template 跨平台系统分享联调文本 (M-02)"

/**
 * 跨平台剪贴板与系统分享桥（M-02）调试消费示例区块。
 * 验证写入回读一致性、系统原生分享面板调起以及空文本失败可见反馈。
 */
internal class ShareBridgeDebugSection : DebugSection {
    override val id: String = "share_bridge"
    override val category: DebugCategory = DebugCategory.CORE_CAPABILITIES
    override val order: Int = 20

    @Composable
    override fun Content(emitLog: (tag: String, message: String, level: String) -> Unit) {
        val shareBridge = rememberPlatformShareBridge()
        ShareBridgeSampleContent(
            shareBridge = shareBridge,
            emitLog = emitLog,
        )
    }
}

/**
 * 剪贴板与系统分享桥交互面板（独立可测试组合函数，便于单测注入 Fake [PlatformShareBridge]）。
 */
@Composable
internal fun ShareBridgeSampleContent(
    shareBridge: PlatformShareBridge,
    emitLog: (tag: String, message: String, level: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var copyCounter by rememberSaveable { mutableIntStateOf(1) }
    var clipboardStatus by rememberSaveable { mutableStateOf("剪贴板回读状态: 尚未执行") }
    var shareStatus by rememberSaveable { mutableStateOf("系统分享状态: 尚未触发") }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("M-02 跨平台剪贴板与系统分享桥:", style = MaterialTheme.typography.labelMedium)
        Text(
            text = clipboardStatus,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.testTag("debug_clipboard_status"),
        )
        Text(
            text = shareStatus,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.testTag("debug_share_status"),
        )
        ShareBridgeActionsRow(
            onCopyClick = {
                val payload = "$SAMPLE_CLIPBOARD_PREFIX$copyCounter"
                val (nextStatus, succeeded) = executeClipboardCopy(shareBridge, payload, emitLog)
                clipboardStatus = nextStatus
                if (succeeded) copyCounter += 1
            },
            onShareClick = {
                val outcome = executeSystemShare(shareBridge, emitLog)
                shareStatus = outcome.shareMessage
                outcome.fallbackClipboardMessage?.let { clipboardStatus = it }
            },
            onErrorTestClick = {
                val (clipErrMsg, shareErrMsg) = executeFailureProbes(shareBridge, emitLog)
                clipboardStatus = clipErrMsg
                shareStatus = shareErrMsg
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShareBridgeActionsRow(
    onCopyClick: () -> Unit,
    onShareClick: () -> Unit,
    onErrorTestClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ElevatedButton(
            onClick = onCopyClick,
            modifier = Modifier.testTag("debug_clipboard_copy_button"),
        ) {
            Text("写入剪贴板并回读")
        }
        FilledTonalButton(
            onClick = onShareClick,
            modifier = Modifier.testTag("debug_system_share_button"),
        ) {
            Text("调起系统分享面板")
        }
        OutlinedButton(
            onClick = onErrorTestClick,
            modifier = Modifier.testTag("debug_share_error_button"),
        ) {
            Text("触发失败校验(空文本)")
        }
    }
}

private data class ShareSampleOutcome(
    val shareMessage: String,
    val fallbackClipboardMessage: String? = null,
)

private fun executeClipboardCopy(
    shareBridge: PlatformShareBridge,
    payload: String,
    emitLog: (tag: String, message: String, level: String) -> Unit,
): Pair<String, Boolean> =
    when (val result = shareBridge.copyTextToClipboard(SAMPLE_CLIPBOARD_LABEL, payload)) {
        is PlatformClipboardResult.Success -> {
            val message = "剪贴板写入并回读一致: $payload"
            emitLog(LogTags.APP, message, "I")
            message to true
        }

        is PlatformClipboardResult.Failure -> {
            val message = "剪贴板失败: ${result.reason}"
            emitLog(LogTags.APP, message, "E")
            message to false
        }
    }

private fun executeSystemShare(
    shareBridge: PlatformShareBridge,
    emitLog: (tag: String, message: String, level: String) -> Unit,
): ShareSampleOutcome =
    when (val result = shareBridge.shareText(SAMPLE_SHARE_TITLE, SAMPLE_SHARE_TEXT)) {
        is PlatformShareResult.Launched -> {
            val msg = "系统分享已调起: $SAMPLE_SHARE_TEXT"
            emitLog(LogTags.APP, msg, "I")
            ShareSampleOutcome(shareMessage = msg)
        }

        is PlatformShareResult.FallbackCopied -> {
            val msg = "系统分享不可用，已降级复制: ${result.reason}"
            emitLog(LogTags.APP, msg, "W")
            ShareSampleOutcome(
                shareMessage = msg,
                fallbackClipboardMessage = "降级写入并回读一致: $SAMPLE_SHARE_TEXT",
            )
        }

        is PlatformShareResult.Unavailable -> {
            val msg = "系统分享不可用: ${result.reason}"
            emitLog(LogTags.APP, msg, "E")
            ShareSampleOutcome(shareMessage = msg)
        }
    }

private fun executeFailureProbes(
    shareBridge: PlatformShareBridge,
    emitLog: (tag: String, message: String, level: String) -> Unit,
): Pair<String, String> {
    val clipMsg =
        when (val clipErr = shareBridge.copyTextToClipboard(SAMPLE_CLIPBOARD_LABEL, "   ")) {
            is PlatformClipboardResult.Success -> {
                "剪贴板异常通过空值"
            }

            is PlatformClipboardResult.Failure -> {
                val msg = "剪贴板失败可见: ${clipErr.reason}"
                emitLog(LogTags.APP, msg, "E")
                msg
            }
        }
    val shareMsg =
        when (val shareErr = shareBridge.shareText(SAMPLE_SHARE_TITLE, "")) {
            is PlatformShareResult.Unavailable -> {
                val msg = "系统分享失败可见: ${shareErr.reason}"
                emitLog(LogTags.APP, msg, "E")
                msg
            }

            else -> {
                "系统分享未预期成功"
            }
        }
    return clipMsg to shareMsg
}
