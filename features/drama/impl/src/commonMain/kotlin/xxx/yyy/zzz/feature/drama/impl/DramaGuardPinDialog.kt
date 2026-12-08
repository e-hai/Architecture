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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.launch
import xxx.yyy.zzz.core.ui.DramaColors
import xxx.yyy.zzz.core.ui.DramaShapes
import xxx.yyy.zzz.core.ui.DramaSpacing
import xxx.yyy.zzz.core.ui.DramaStrokes
import xxx.yyy.zzz.core.ui.DramaTypeTokens

/**
 * 青少年模式 4 位数字 PIN 校验与配置弹窗（暗黑弹窗质感、不回显明文与错误计数锁定提示）。
 */
@Composable
internal fun GuardPinDialog(
    mode: GuardPinDialogMode,
    guardRepository: ContentGuardRepository,
    onDismiss: () -> Unit,
) {
    var currentPin by remember(mode) { mutableStateOf("") }
    var newPin by remember(mode) { mutableStateOf("") }
    var confirmPin by remember(mode) { mutableStateOf("") }
    var errorMessage by remember(mode) { mutableStateOf<String?>(null) }
    val coroutineScope = rememberCoroutineScope()

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = DramaColors.PanelSurface,
            shape = DramaShapes.Large,
            border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
            modifier = Modifier.fillMaxWidth().testTag("guard_pin_dialog"),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(DramaSpacing.Xl),
                verticalArrangement = Arrangement.spacedBy(DramaSpacing.Md),
            ) {
                GuardPinDialogHeader(mode = mode)
                GuardPinInputsColumn(
                    mode = mode,
                    currentPin = currentPin,
                    newPin = newPin,
                    confirmPin = confirmPin,
                    onCurrentChange = { currentPin = sanitizePinDigits(it) },
                    onNewChange = { newPin = sanitizePinDigits(it) },
                    onConfirmChange = { confirmPin = sanitizePinDigits(it) },
                )
                errorMessage?.let { err ->
                    Text(
                        text = err,
                        color = DramaColors.AccentBrand,
                        fontSize = DramaTypeTokens.ChipSize,
                        modifier = Modifier.testTag("guard_pin_error"),
                    )
                }
                GuardPinDialogActions(
                    confirmLabel = resolveGuardConfirmLabel(mode),
                    onCancel = onDismiss,
                    onConfirm = {
                        coroutineScope.launch {
                            val result = submitGuardPinAction(mode, guardRepository, currentPin, newPin, confirmPin)
                            if (result is GuardPinActionResult.Success) {
                                onDismiss()
                            } else {
                                errorMessage =
                                    (result as GuardPinActionResult.Error).message
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun GuardPinDialogHeader(mode: GuardPinDialogMode) {
    val (title, subtitle) =
        when (mode) {
            GuardPinDialogMode.ENABLE -> "开启青少年模式" to "请设置 4 位数字 PIN；开启后仅保留适龄内容，关闭或改密需验证该 PIN。"
            GuardPinDialogMode.DISABLE -> "关闭青少年模式" to "请输入 4 位数字 PIN 以关闭青少年模式并恢复全部剧集。"
            GuardPinDialogMode.CHANGE_PIN -> "修改青少年模式 PIN" to "请先验证当前 4 位数字 PIN，再设置并确认新 PIN。"
        }
    Column(verticalArrangement = Arrangement.spacedBy(DramaSpacing.Xs)) {
        Text(text = title, color = DramaColors.TextPrimary, fontSize = DramaTypeTokens.SheetTitleSize, fontWeight = FontWeight.Bold)
        Text(
            text = subtitle,
            color = DramaColors.TextSecondary,
            fontSize = DramaTypeTokens.ChipSize,
            lineHeight = DramaTypeTokens.BodyLineHeight,
        )
    }
}

@Suppress("LongParameterList")
@Composable
private fun GuardPinInputsColumn(
    mode: GuardPinDialogMode,
    currentPin: String,
    newPin: String,
    confirmPin: String,
    onCurrentChange: (String) -> Unit,
    onNewChange: (String) -> Unit,
    onConfirmChange: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(DramaSpacing.Sm)) {
        if (mode != GuardPinDialogMode.ENABLE) {
            GuardPinInputField(
                value = currentPin,
                placeholder = if (mode == GuardPinDialogMode.DISABLE) "输入 4 位数字 PIN" else "输入当前 PIN",
                tag = "guard_pin_current_input",
                onValueChange = onCurrentChange,
            )
        }
        if (mode != GuardPinDialogMode.DISABLE) {
            GuardPinInputField(
                value = newPin,
                placeholder = if (mode == GuardPinDialogMode.ENABLE) "设置 4 位数字 PIN" else "设置新 4 位数字 PIN",
                tag = "guard_pin_new_input",
                onValueChange = onNewChange,
            )
            GuardPinInputField(
                value = confirmPin,
                placeholder = if (mode == GuardPinDialogMode.ENABLE) "再次确认 PIN" else "再次确认新 PIN",
                tag = "guard_pin_confirm_input",
                onValueChange = onConfirmChange,
            )
        }
    }
}

@Composable
private fun GuardPinInputField(
    value: String,
    placeholder: String,
    tag: String,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder, color = DramaColors.TextSecondary, fontSize = DramaTypeTokens.BodySize) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        shape = DramaShapes.Medium,
        colors =
            OutlinedTextFieldDefaults.colors(
                focusedTextColor = DramaColors.TextPrimary,
                unfocusedTextColor = DramaColors.TextPrimary,
                focusedContainerColor = DramaColors.CardSurface,
                unfocusedContainerColor = DramaColors.CardSurface,
                focusedBorderColor = DramaColors.AccentBrand,
                unfocusedBorderColor = DramaColors.BorderHairline,
                cursorColor = DramaColors.AccentBrand,
            ),
        modifier = Modifier.fillMaxWidth().testTag(tag),
    )
}

@Composable
private fun GuardPinDialogActions(
    confirmLabel: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = DramaSpacing.Xs),
        horizontalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
    ) {
        GuardPinActionButton(label = "取消", filled = false, tag = "guard_pin_cancel", onClick = onCancel, modifier = Modifier.weight(1f))
        GuardPinActionButton(
            label = confirmLabel,
            filled = true,
            tag = "guard_pin_confirm",
            onClick = onConfirm,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun GuardPinActionButton(
    label: String,
    filled: Boolean,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = if (filled) DramaColors.AccentBrand else DramaColors.CardSurface,
        shape = DramaShapes.Pill,
        border = if (filled) null else BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
        modifier = modifier.defaultMinSize(minHeight = MIN_INTERACTIVE_TARGET_DP.dp).testTag(tag).clickable(onClick = onClick),
    ) {
        Box(modifier = Modifier.fillMaxWidth().padding(vertical = DramaSpacing.Sm), contentAlignment = Alignment.Center) {
            Text(text = label, color = DramaColors.TextPrimary, fontSize = DramaTypeTokens.BodySize, fontWeight = FontWeight.SemiBold)
        }
    }
}

private fun sanitizePinDigits(raw: String): String = raw.filter { ch -> ch in '0'..'9' }.take(GUARD_PIN_LENGTH)

private fun resolveGuardConfirmLabel(mode: GuardPinDialogMode): String =
    when (mode) {
        GuardPinDialogMode.ENABLE -> "确认开启"
        GuardPinDialogMode.DISABLE -> "验证关闭"
        GuardPinDialogMode.CHANGE_PIN -> "确认修改"
    }

private suspend fun submitGuardPinAction(
    mode: GuardPinDialogMode,
    repository: ContentGuardRepository,
    currentPin: String,
    newPin: String,
    confirmPin: String,
): GuardPinActionResult =
    when (mode) {
        GuardPinDialogMode.ENABLE -> repository.enableWithPin(pin = newPin, confirmPin = confirmPin)
        GuardPinDialogMode.DISABLE -> repository.disableWithPin(pin = currentPin)
        GuardPinDialogMode.CHANGE_PIN -> repository.changePin(currentPin = currentPin, newPin = newPin, confirmNewPin = confirmPin)
    }
