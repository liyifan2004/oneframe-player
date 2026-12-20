/*
[INPUT]: 依赖 Compose foundation（layout.fillMaxWidth/padding）、foundation.text（KeyboardActions、KeyboardOptions）、runtime（Composable、LaunchedEffect、getValue、mutableStateOf、remember、rememberCoroutineScope、saveable.rememberSaveable、setValue、withFrameNanos）、ui（Modifier、focus.FocusRequester/focusRequester、platform.LocalFocusManager/LocalSoftwareKeyboardController、res.stringResource、text.input.ImeAction）、R.string 导入搜索资源；依赖 ui.components（AppSearchField、AppSearchFieldOptions、rememberTelevisionOrKeyboardInput、Modifier.releaseFocusOnBack、requestFocusBestEffort、moveFocusOrClear）与 ui.theme（AppSpacing、Spacing）
[OUTPUT]: 导出内部 ImportSearchInput（基于 W0 AppSearchField，自动聚焦一次性标记、IME 搜索提交、TV/键盘返回释放焦点、触屏提交清焦点、清除分支清空后经 requestInputFocus 回焦输入框且仅触屏聚焦成功弹软键盘）与纯规则 shouldAutoFocusImportSearch（仅在 autoFocus 由用户点击展开搜索置位、autoFocusHandled 未处理、搜索词为空且触屏输入时下一帧经 requestFocusBestEffort 聚焦并弹软键盘一次，处理状态经 rememberSaveable 保留，旋转恢复/TV 与键盘输入切换不重触发；清除按钮与清除提示由 AppSearchField 承担）
[POS]: ui/importflow 的文件夹搜索输入控件层。ImportScreen 在搜索展开或搜索态激活时挂载，仅用户点击展开搜索时传 autoFocus 并交回 onAutoFocusHandled 清除一次性标记；输入、清除图标与清除提示统一走 AppSearchField，本文件只保留自动聚焦与焦点归还所需的焦点接线；IME 搜索提交仅触屏清焦点，TV/键盘保持输入框焦点。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.importflow

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.components.AppSearchField
import com.liyifan.oneframe.ui.components.AppSearchFieldOptions
import com.liyifan.oneframe.ui.components.moveFocusOrClear
import com.liyifan.oneframe.ui.components.releaseFocusOnBack
import com.liyifan.oneframe.ui.components.rememberTelevisionOrKeyboardInput
import com.liyifan.oneframe.ui.components.requestFocusBestEffort
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.Spacing
import kotlinx.coroutines.launch

/** 仅用户点击展开搜索、一次性标记未处理、搜索词为空且为触屏输入时自动聚焦并弹出软键盘。 */
internal fun shouldAutoFocusImportSearch(
    autoFocus: Boolean,
    autoFocusHandled: Boolean,
    query: String,
    televisionOrKeyboardInput: Boolean,
): Boolean = autoFocus && !autoFocusHandled && query.isEmpty() && !televisionOrKeyboardInput

@Composable
internal fun ImportSearchInput(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    autoFocus: Boolean = false,
    onAutoFocusHandled: () -> Unit = {},
    onSubmitSearch: () -> Unit = {},
) {
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val televisionOrKeyboardInput = rememberTelevisionOrKeyboardInput()
    val focusScope = rememberCoroutineScope()
    val requestInputFocus: (Boolean) -> Unit = { showKeyboard ->
        focusScope.launch {
            val focused = focusRequester.requestFocusBestEffort()
            if (focused) {
                if (showKeyboard) keyboardController?.show()
            } else {
                focusManager.moveFocusOrClear()
            }
        }
    }
    var autoFocusHandled by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(televisionOrKeyboardInput, autoFocus) {
        if (!autoFocus || autoFocusHandled) return@LaunchedEffect
        val shouldFocus = shouldAutoFocusImportSearch(
            autoFocus = autoFocus,
            autoFocusHandled = autoFocusHandled,
            query = query,
            televisionOrKeyboardInput = televisionOrKeyboardInput,
        )
        autoFocusHandled = true
        onAutoFocusHandled()
        if (shouldFocus) {
            withFrameNanos { }
            val focused = focusRequester.requestFocusBestEffort()
            if (!focused) focusManager.moveFocusOrClear()
            if (focused) keyboardController?.show()
        }
    }
    AppSearchField(
        value = query,
        onValueChange = { newValue ->
            onQueryChange(newValue)
            if (newValue.isEmpty() && query.isNotEmpty()) {
                requestInputFocus(!televisionOrKeyboardInput)
            }
        },
        clearHint = stringResource(R.string.import_clear_search_text),
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = AppSpacing.screenHorizontal,
                end = AppSpacing.screenHorizontal,
                top = Spacing.s4,
                bottom = Spacing.s8,
            )
            .releaseFocusOnBack(
                enabled = televisionOrKeyboardInput,
                focusManager = focusManager,
                keyboardController = keyboardController,
            )
            .focusRequester(focusRequester),
        options = AppSearchFieldOptions(
            placeholder = stringResource(R.string.import_search_input_label),
            enabled = enabled,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = {
                    onSubmitSearch()
                    keyboardController?.hide()
                    if (!televisionOrKeyboardInput) {
                        focusManager.clearFocus()
                    } else {
                        requestInputFocus(false)
                    }
                },
            ),
        ),
    )
}
