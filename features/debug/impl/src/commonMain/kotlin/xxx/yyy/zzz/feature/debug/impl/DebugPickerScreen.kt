package xxx.yyy.zzz.feature.debug.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/**
 * 调试二级选择页（M-01 跨页面返回结果通道消费示例第二屏）。
 * 接收上一页传入的 [requestTag] 参数，选择条目后通过 `goBackWithResult` 回传结果并退栈。
 *
 * @param requestTag 上一页传入的请求标识
 * @param onSelect 选中某个候选项并带参返回时的回调
 * @param onBack 取消选择直接返回上一页
 */
@Composable
fun DebugPickerScreen(
    requestTag: String,
    onSelect: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val options =
        listOf(
            "选项 A：标准路由通道 (Standard)" to "debug_picker_option_a",
            "选项 B：高优先级通道 (Priority)" to "debug_picker_option_b",
        )

    Column(
        modifier = modifier.fillMaxSize().padding(16.dp).testTag("debug_picker_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedButton(
            onClick = onBack,
            modifier = Modifier.testTag("debug_picker_back_button"),
        ) {
            Text("取消并返回")
        }

        Text(
            text = "二级选择页（M-01 返回结果通道示例）",
            style = MaterialTheme.typography.titleLarge,
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "收到上级页面参数：requestTag=$requestTag",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.testTag("debug_picker_request_tag"),
                )
                Text(
                    text = "点击下方任意选项，将通过 Navigator.goBackWithResult 回传给 DebugScreen 并由 NavResultEffect 消费：",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(modifier = Modifier.height(4.dp))
                options.forEach { (label, tag) ->
                    Button(
                        onClick = { onSelect(label) },
                        modifier = Modifier.fillMaxWidth().testTag(tag),
                    ) {
                        Text(label)
                    }
                }
            }
        }
    }
}
