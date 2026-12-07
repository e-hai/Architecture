package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import xxx.yyy.zzz.core.ui.DramaShapes
import xxx.yyy.zzz.core.ui.DramaSpacing
import xxx.yyy.zzz.core.ui.DramaStrokes
import xxx.yyy.zzz.feature.drama.api.DramaSettingsResult

private const val DEFAULT_QUALITY_OPTION = "自动（推荐）"

private val DRAMA_QUALITY_OPTIONS: ImmutableList<String> =
    persistentListOf(
        DEFAULT_QUALITY_OPTION,
        "1080P 超清",
        "720P 高清",
        "480P 省流",
    )

/**
 * 将设置结果格式化为单行摘要文案，供「我的」首页入口展示。
 */
internal fun formatDramaSettingsSummary(result: DramaSettingsResult): String {
    val preloadText = if (result.wifiOnlyPreload) "仅 Wi-Fi 预加载" else "移动网络允许预加载"
    return "${result.preferredQuality} · $preloadText"
}

/**
 * 「我的 → 设置」二级页面正文，用于选择清晰度与预加载策略并通过 `goBackWithResult` 或 `setResult` 回传数据。
 */
@Composable
internal fun SettingsDetailContent(
    initialSettings: DramaSettingsResult?,
    onConfirmReturn: (DramaSettingsResult) -> Unit,
    onStageResult: (DramaSettingsResult) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedQuality by rememberSaveable {
        mutableStateOf(initialSettings?.preferredQuality ?: DEFAULT_QUALITY_OPTION)
    }
    var wifiOnlyPreload by rememberSaveable {
        mutableStateOf(initialSettings?.wifiOnlyPreload ?: true)
    }
    var stagedNotice by rememberSaveable { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(DramaSpacing.Lg),
        verticalArrangement = Arrangement.spacedBy(DramaSpacing.Md),
    ) {
        item {
            SettingsQualitySelectorCard(
                selectedQuality = selectedQuality,
                onSelectQuality = { quality ->
                    selectedQuality = quality
                    stagedNotice = null
                },
            )
        }
        item {
            SettingsPreloadToggleCard(
                wifiOnlyPreload = wifiOnlyPreload,
                onToggleWifiOnly = { enabled ->
                    wifiOnlyPreload = enabled
                    stagedNotice = null
                },
            )
        }
        item {
            val currentResult = DramaSettingsResult(preferredQuality = selectedQuality, wifiOnlyPreload = wifiOnlyPreload)
            SettingsActionButtons(
                stagedNotice = stagedNotice,
                onConfirmReturn = { onConfirmReturn(currentResult) },
                onStageResult = {
                    onStageResult(currentResult)
                    stagedNotice = "已暂存，点击左上角返回或系统返回生效"
                },
            )
        }
    }
}

@Composable
private fun SettingsQualitySelectorCard(
    selectedQuality: String,
    onSelectQuality: (String) -> Unit,
) {
    Card(
        shape = DramaShapes.Medium,
        border = BorderStroke(DramaStrokes.Hairline, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = DramaStrokes.CardElevation),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(DramaSpacing.Lg),
            verticalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
        ) {
            Text(
                text = "默认清晰度偏好",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "确认后将通过 NavResultStore 回传给「我的」页面",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(DramaSpacing.Xs))
            DRAMA_QUALITY_OPTIONS.forEachIndexed { index, option ->
                val isSelected = option == selectedQuality
                SettingsQualityOptionRow(
                    index = index,
                    option = option,
                    isSelected = isSelected,
                    onClick = { onSelectQuality(option) },
                )
            }
        }
    }
}

@Composable
private fun SettingsQualityOptionRow(
    index: Int,
    option: String,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val containerColor =
        if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        }
    val contentColor =
        if (isSelected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
    Surface(
        color = containerColor,
        shape = DramaShapes.Small,
        border = BorderStroke(DramaStrokes.Hairline, MaterialTheme.colorScheme.outlineVariant),
        modifier =
            Modifier
                .fillMaxWidth()
                .defaultMinSize(minWidth = MIN_INTERACTIVE_TARGET_DP.dp, minHeight = MIN_INTERACTIVE_TARGET_DP.dp)
                .testTag("settings_quality_$index")
                .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = DramaSpacing.Md, vertical = DramaSpacing.Sm),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = option,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = contentColor,
            )
            Text(
                text = if (isSelected) "当前选中" else "选择",
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
            )
        }
    }
}

@Composable
private fun SettingsPreloadToggleCard(
    wifiOnlyPreload: Boolean,
    onToggleWifiOnly: (Boolean) -> Unit,
) {
    Card(
        shape = DramaShapes.Medium,
        border = BorderStroke(DramaStrokes.Hairline, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = DramaStrokes.CardElevation),
        modifier =
            Modifier
                .fillMaxWidth()
                .defaultMinSize(minWidth = MIN_INTERACTIVE_TARGET_DP.dp, minHeight = MIN_INTERACTIVE_TARGET_DP.dp)
                .testTag("settings_wifi_toggle")
                .clickable { onToggleWifiOnly(!wifiOnlyPreload) },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(DramaSpacing.Lg),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f).padding(end = DramaSpacing.Md),
                verticalArrangement = Arrangement.spacedBy(DramaSpacing.Xs),
            ) {
                Text(
                    text = "仅 Wi-Fi 预加载下一集",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = if (wifiOnlyPreload) "当前仅 Wi-Fi 环境触发预加载" else "当前允许移动网络下预加载",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = wifiOnlyPreload,
                onCheckedChange = onToggleWifiOnly,
            )
        }
    }
}

@Composable
private fun SettingsActionButtons(
    stagedNotice: String?,
    onConfirmReturn: () -> Unit,
    onStageResult: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
    ) {
        Button(
            onClick = onConfirmReturn,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = MIN_INTERACTIVE_TARGET_DP.dp)
                    .testTag("settings_confirm_return"),
        ) {
            Text(text = "确认并带回设置")
        }
        OutlinedButton(
            onClick = onStageResult,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = MIN_INTERACTIVE_TARGET_DP.dp)
                    .testTag("settings_stage_result"),
        ) {
            Text(text = "仅暂存结果（按返回生效）")
        }
        if (stagedNotice != null) {
            Text(
                text = stagedNotice,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("settings_staged_notice"),
            )
        }
    }
}
