package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import xxx.yyy.zzz.core.ui.DramaColors
import xxx.yyy.zzz.core.ui.DramaShapes
import xxx.yyy.zzz.core.ui.DramaSpacing
import xxx.yyy.zzz.core.ui.DramaStrokes
import xxx.yyy.zzz.core.ui.DramaTypeTokens

/**
 * 「设置」中的青少年模式开关与 PIN 管理卡片，展示实时状态与受限剧目提示。
 */
@Composable
internal fun SettingsGuardModeCard(
    guardState: ContentGuardState,
    onOpenEnable: () -> Unit,
    onOpenDisable: () -> Unit,
    onOpenChangePin: () -> Unit,
) {
    val enabled = guardState.enabled
    Card(
        shape = DramaShapes.Medium,
        border = BorderStroke(DramaStrokes.Hairline, if (enabled) DramaColors.AccentBrand else DramaColors.BorderSubtle),
        colors = CardDefaults.cardColors(containerColor = DramaColors.CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = DramaStrokes.CardElevation),
        modifier = Modifier.fillMaxWidth().testTag("settings_guard_mode_card"),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(DramaSpacing.Lg), verticalArrangement = Arrangement.spacedBy(DramaSpacing.Md)) {
            SettingsGuardModeHeader(enabled = enabled)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DramaSpacing.Sm)) {
                SettingsGuardPillAction(
                    label = if (enabled) "关闭青少年模式" else "开启青少年模式",
                    highlighted = !enabled,
                    tag = "settings_guard_toggle",
                    onClick = if (enabled) onOpenDisable else onOpenEnable,
                    modifier = Modifier.weight(1f),
                )
                if (enabled) {
                    SettingsGuardPillAction(
                        label = "修改 PIN",
                        highlighted = false,
                        tag = "settings_guard_change_pin",
                        onClick = onOpenChangePin,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsGuardModeHeader(enabled: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = DramaSpacing.Md), verticalArrangement = Arrangement.spacedBy(DramaSpacing.Xs)) {
            Text(text = "青少年模式", fontSize = DramaTypeTokens.CardTitleSize, fontWeight = FontWeight.Bold, color = DramaColors.TextPrimary)
            Text(
                text = if (enabled) "已隐藏悬疑反转剧目《暮色回响》，全目录与搜索已过滤，关闭需验证 PIN。" else "开启后将屏蔽部分不适宜剧目，并在设置 4 位数字 PIN 后本地生效。",
                fontSize = DramaTypeTokens.BodySize,
                color = DramaColors.TextSecondary,
            )
        }
        Surface(
            shape = DramaShapes.Pill,
            color = if (enabled) DramaColors.AccentSurfaceTint else DramaColors.CardSurfaceElevated,
            border = BorderStroke(DramaStrokes.Hairline, if (enabled) DramaColors.AccentBrand else DramaColors.BorderSubtle),
        ) {
            Text(
                text = if (enabled) "已开启" else "未开启",
                fontSize = DramaTypeTokens.MicroBadgeSize,
                fontWeight = if (enabled) FontWeight.Bold else FontWeight.Medium,
                color = if (enabled) DramaColors.AccentBrand else DramaColors.TextTertiary,
                modifier = Modifier.padding(horizontal = DramaSpacing.Sm, vertical = DramaSpacing.Xs).testTag("settings_guard_status"),
            )
        }
    }
}

@Composable
private fun SettingsGuardPillAction(
    label: String,
    highlighted: Boolean,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = DramaShapes.Pill,
        color = if (highlighted) DramaColors.AccentBrand else DramaColors.CardSurfaceElevated,
        border = if (highlighted) null else BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
        modifier = modifier.defaultMinSize(minHeight = MIN_INTERACTIVE_TARGET_DP.dp).testTag(tag).clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = DramaSpacing.Md, vertical = DramaSpacing.Sm),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = label, fontSize = DramaTypeTokens.ChipSize, fontWeight = FontWeight.SemiBold, color = DramaColors.TextPrimary)
        }
    }
}
