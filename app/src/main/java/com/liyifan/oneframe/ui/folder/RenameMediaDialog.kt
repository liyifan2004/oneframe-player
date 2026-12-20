/*
[INPUT]: 依赖 Compose foundation（布局、verticalScroll、imePadding、键盘选项/动作）、Material3（Text）、ui.components（AppAlertDialog、AlertDialogInitialFocus、AppTextField、AppTextFieldOptions、AppButton、AppButtonOptions、AppButtonVariant）、runtime（LaunchedEffect、rememberSaveable、remember、状态）、focus（FocusDirection、FocusManager、FocusRequester）、ui.platform.LocalFocusManager（仅在 Dialog 内容 lambda 内读取弹窗窗口焦点管理器）、semantics（stateDescription、liveRegion、LiveRegionMode）、ui.res.stringResource 与 R.string 的 folder_* 字符串资源；依赖 domain.MediaTitlePolicy、ui.theme（AppTextStyles、Spacing、appDesignPalette）；依赖同包 FolderTitleEditState、FolderTitleError、folderTitleErrorMessage
[OUTPUT]: 导出 internal 可组合 RenameMediaDialog（编辑媒体库显示标题弹窗，支持恢复默认名称；在 Dialog 内容 lambda 内读取弹窗自身 LocalFocusManager 执行清焦与兜底移焦）
[POS]: ui/folder 的标题编辑弹窗层。FolderRoute 在 titleEditState.visible 时挂载，输入表单沿用 W0 AppAlertDialog 默认外观（radiusCard 18dp、surface 底、scrim 遮罩、无投影，不覆盖形状与配色），预填当前显示标题，实时校验并经 FolderTitleError 映射内联错误；输入框统一走 W0 AppTextField 并经 errorMessage 统一错误槽展示错误与关联语义，错误态补充 mergeDescendants polite liveRegion 播报且不重复播报，首焦点逻辑与清焦/兜底移焦在 AppAlertDialog 的 text 与 confirmButton 内容 lambda 内读取 LocalFocusManager.current（弹窗窗口焦点管理器而非父窗口）执行，首焦点经 withFrameNanos 等待并以输入框 onFocusChanged 实际焦点状态判定成功、失败重试一次并 moveFocus(Next) 兜底，校验或服务端失败时聚焦输入框；输入与当前名称不同时提供「恢复默认名称」一键填回 defaultTitle；内容可滚动并 imePadding 避让键盘；IME 完成或点按「保存」提交，保存中禁用输入与按钮，按钮统一经 W0 AppButton（ghost 变体）呈现并沿用组件禁用色；弹窗经 AppAlertDialog（NONE 保留输入框焦点）。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.MediaTitlePolicy
import com.liyifan.oneframe.ui.components.AlertDialogInitialFocus
import com.liyifan.oneframe.ui.components.AppAlertDialog
import com.liyifan.oneframe.ui.components.AppButton
import com.liyifan.oneframe.ui.components.AppButtonOptions
import com.liyifan.oneframe.ui.components.AppButtonVariant
import com.liyifan.oneframe.ui.components.AppTextField
import com.liyifan.oneframe.ui.components.AppTextFieldOptions
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

@Composable
internal fun RenameMediaDialog(
    state: FolderTitleEditState,
    onConfirm: (String) -> Unit,
    onInputChange: () -> Unit,
    onDismiss: () -> Unit,
    returnFocusRequester: FocusRequester? = null,
) {
    val palette = appDesignPalette
    val mediaId = state.mediaId ?: return
    var title by rememberSaveable(mediaId) { mutableStateOf(state.initialTitle) }
    val validation = MediaTitlePolicy.validateTitle(title)
    val error = state.error ?: validation?.let { mediaTitleError ->
        FolderTitleError.from(mediaTitleError)
    }
    val errorMessage = when (error) {
        null -> null
        else -> folderTitleErrorMessage(error)
    }
    val canSubmit = !state.busy && validation == null
    val focusRequester = remember { FocusRequester() }
    var inputHasFocus by remember(mediaId) { mutableStateOf(false) }
    val submit: (FocusManager) -> Unit = { dialogFocusManager ->
        if (canSubmit) {
            dialogFocusManager.clearFocus()
            onConfirm(title)
        } else if (errorMessage != null) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    val dialogTitle = stringResource(R.string.folder_rename_dialog_title)
    val labelText = stringResource(R.string.folder_rename_label)
    val placeholderText = stringResource(R.string.folder_rename_placeholder)
    val hintText = stringResource(R.string.folder_rename_hint)
    val saveStateDescription = stringResource(R.string.folder_rename_save_state_description)
    val useDefaultText = stringResource(R.string.folder_rename_use_default)
    val saveText = if (state.busy) {
        stringResource(R.string.folder_saving)
    } else {
        stringResource(R.string.folder_save)
    }
    val cancelText = stringResource(R.string.folder_cancel)

    AppAlertDialog(
        onDismissRequest = { if (!state.busy) onDismiss() },
        initialFocus = AlertDialogInitialFocus.NONE,
        returnFocusRequester = returnFocusRequester,
        title = {
            Text(
                text = dialogTitle,
                style = AppTextStyles.heading,
                color = palette.textPrimary,
                modifier = Modifier.semantics { heading() },
            )
        },
        text = {
            val dialogFocusManager = LocalFocusManager.current
            LaunchedEffect(mediaId) {
                withFrameNanos { }
                runCatching { focusRequester.requestFocus() }
                withFrameNanos { }
                var focused = inputHasFocus
                if (!focused) {
                    withFrameNanos { }
                    runCatching { focusRequester.requestFocus() }
                    withFrameNanos { }
                    focused = inputHasFocus
                }
                if (!focused) {
                    runCatching { dialogFocusManager.moveFocus(FocusDirection.Next) }
                }
            }
            LaunchedEffect(state.error) {
                if (state.error != null) {
                    runCatching { focusRequester.requestFocus() }
                }
            }
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
            ) {
                AppTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        onInputChange()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (errorMessage != null) {
                                Modifier.semantics(mergeDescendants = true) {
                                    liveRegion = LiveRegionMode.Polite
                                }
                            } else {
                                Modifier
                            },
                        )
                        .onFocusChanged { inputHasFocus = it.hasFocus }
                        .focusRequester(focusRequester),
                    options = AppTextFieldOptions(
                        label = labelText,
                        placeholder = placeholderText,
                        errorMessage = errorMessage,
                        enabled = !state.busy,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submit(dialogFocusManager) }),
                    ),
                )
                Spacer(Modifier.height(Spacing.s8))
                Text(
                    text = hintText,
                    style = AppTextStyles.caption,
                    color = palette.textTertiary,
                )
                if (
                    state.defaultTitle.isNotBlank() &&
                    MediaTitlePolicy.normalizeTitle(title) != state.defaultTitle
                ) {
                    AppButton(
                        text = useDefaultText,
                        onClick = {
                            title = state.defaultTitle
                            onInputChange()
                        },
                        variant = AppButtonVariant.Ghost,
                        options = AppButtonOptions(enabled = !state.busy),
                    )
                }
            }
        },
        confirmButton = {
            val dialogFocusManager = LocalFocusManager.current
            AppButton(
                text = saveText,
                onClick = { submit(dialogFocusManager) },
                variant = AppButtonVariant.Ghost,
                modifier = Modifier.semantics { stateDescription = saveStateDescription },
                options = AppButtonOptions(enabled = canSubmit),
            )
        },
        dismissButton = {
            AppButton(
                text = cancelText,
                onClick = onDismiss,
                variant = AppButtonVariant.Ghost,
                options = AppButtonOptions(enabled = !state.busy),
            )
        },
    )
}
