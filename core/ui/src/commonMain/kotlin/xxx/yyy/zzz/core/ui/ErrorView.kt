package xxx.yyy.zzz.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

private const val RETRY_MIN_HEIGHT_DP = 48

/**
 * 跨平台通用错误与重试视图，遵循统一卡片圆角、细描边与 `4dp` 间距刻度。
 *
 * @param message 错误提示信息
 * @param onRetry 点击重试回调（为空时不显示重试按钮）
 */
@Composable
fun ErrorView(
    message: String,
    modifier: Modifier = Modifier,
    retryText: String = "Retry",
    onRetry: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(DramaSpacing.Xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            shape = DramaShapes.Large,
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(DramaStrokes.Hairline, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = DramaSpacing.Lg, vertical = DramaSpacing.Md),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("error_message"),
                )
                if (onRetry != null) {
                    Spacer(modifier = Modifier.height(DramaSpacing.Lg))
                    Button(
                        onClick = onRetry,
                        shape = DramaShapes.Pill,
                        modifier =
                            Modifier
                                .defaultMinSize(minHeight = RETRY_MIN_HEIGHT_DP.dp)
                                .testTag("error_retry_button"),
                    ) {
                        Text(retryText)
                    }
                }
            }
        }
    }
}
