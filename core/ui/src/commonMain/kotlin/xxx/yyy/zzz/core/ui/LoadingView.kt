package xxx.yyy.zzz.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private const val LOADING_INDICATOR_SIZE_DP = 18
private const val LOADING_STROKE_DP = 2

/**
 * 跨平台通用全屏居中加载视图，采用与状态家族一致的圆角胶囊容器规范。
 */
@Composable
fun LoadingView(
    modifier: Modifier = Modifier,
    message: String = "加载中…",
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = DramaShapes.Pill,
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = DramaSpacing.Lg, vertical = DramaSpacing.Md),
                horizontalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(LOADING_INDICATOR_SIZE_DP.dp),
                    strokeWidth = LOADING_STROKE_DP.dp,
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
