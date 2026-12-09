package xxx.yyy.zzz.feature.debug.impl.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.navigation3.runtime.EntryProviderScope
import xxx.yyy.zzz.core.log.CoreLog
import xxx.yyy.zzz.core.log.LogTags
import xxx.yyy.zzz.core.navigation.NavKey
import xxx.yyy.zzz.core.navigation.NavResultEffect
import xxx.yyy.zzz.core.navigation.Navigator
import xxx.yyy.zzz.feature.debug.api.DebugNavKey
import xxx.yyy.zzz.feature.debug.api.DebugPickerNavKey
import xxx.yyy.zzz.feature.debug.api.DebugPickerResult
import xxx.yyy.zzz.feature.debug.api.DebugPickerResultKey
import xxx.yyy.zzz.feature.debug.impl.DebugPickerScreen
import xxx.yyy.zzz.feature.debug.impl.DebugScreen

private const val SAMPLE_PICKER_REQUEST_TAG = "debug_sample_req_01"

/**
 * 将开发者调试控制台及二级选择示例页面注册至 Navigation 3 [EntryProviderScope]。
 *
 * @param navigator 跨平台导航控制器，用于响应页面跳转、带参回传与顶部返回操作
 */
fun EntryProviderScope<NavKey>.debugEntry(navigator: Navigator) {
    entry<DebugNavKey> {
        var returnedResultSummary by rememberSaveable {
            mutableStateOf("返回结果回显: 尚未跳转选择")
        }

        NavResultEffect(
            navigator = navigator,
            ownerKey = DebugNavKey,
            resultKey = DebugPickerResultKey,
        ) { result ->
            returnedResultSummary =
                "返回结果回显: 入参=${result.requestTag} -> 回传=${result.selectedValue}"
            CoreLog.i(LogTags.NAV, returnedResultSummary)
        }

        DebugScreen(
            onBack = {
                CoreLog.d(LogTags.NAV, "Go back from Debug")
                navigator.goBack()
            },
            navResultSummary = returnedResultSummary,
            onOpenResultPicker = {
                navigator.navigate(DebugPickerNavKey(requestTag = SAMPLE_PICKER_REQUEST_TAG))
            },
        )
    }

    entry<DebugPickerNavKey> { pickerKey ->
        DebugPickerScreen(
            requestTag = pickerKey.requestTag,
            onSelect = { selectedValue ->
                CoreLog.i(
                    LogTags.NAV,
                    "Picker returning requestTag=${pickerKey.requestTag}, value=$selectedValue",
                )
                navigator.goBackWithResult(
                    key = DebugPickerResultKey,
                    value =
                        DebugPickerResult(
                            requestTag = pickerKey.requestTag,
                            selectedValue = selectedValue,
                        ),
                )
            },
            onBack = {
                CoreLog.d(LogTags.NAV, "Cancel picker and go back")
                navigator.goBack()
            },
        )
    }
}
