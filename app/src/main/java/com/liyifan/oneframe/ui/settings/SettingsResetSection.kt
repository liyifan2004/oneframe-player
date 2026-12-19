/*
[INPUT]: 依赖 Compose Material3（MaterialTheme、Text）、ui.components（AppAlertDialog、AlertDialogInitialFocus、AppSecondaryButton、AppTextButton）、foundation 布局、runtime（Composable、DisposableEffect、LaunchedEffect、getValue）、ui.platform.LocalContext、ui.res.stringResource 与 R.string 的 settings_* 字符串资源、semantics（LiveRegionMode、liveRegion、semantics、stateDescription）、lifecycle-runtime-compose（collectAsStateWithLifecycle）、lifecycle-viewmodel-compose（viewModel、viewModelFactory、initializer）；依赖 data.AppSettingsRepository、ui.findActivity、ui.notice.AppNoticeBus、ui.theme（AppSpacing、AppTextStyles、appColors）与同包 SettingsResetViewModel、SettingsResetState、SettingsOperationEvent、settingsOperationNotice、shouldClearSettingsEventsOnDispose、SettingLabel
[OUTPUT]: 导出 SettingsResetUiState、SettingsResetControls、rememberSettingsResetControls、SettingsResetSection 与 SettingsResetConfirmDialog 可组合函数
[POS]: ui/settings 的恢复默认设置交互层。rememberSettingsResetControls 将确认弹窗与重置任务委托给 SettingsResetViewModel（viewModelScope + IO 执行 AppSettingsRepository.resetToDefaults，旋转或重置应用语言触发 Activity 重建后 confirming/resetting 与一次性结果事件保留），页面经 Lifecycle 收集状态并在 LaunchedEffect 中经 AppNoticeBus 投递 settingsOperationNotice（失败带 DANGER 语气）后按事件 id 消费，离开页面非配置变更时清空事件；SettingsResetSection 直接复用 AppSecondaryButton(destructive = true) 渲染错误色危险按钮，保留 triggerModifier 与进行中 stateDescription；SettingsResetConfirmDialog 保留 AppAlertDialog 结构与 AppTextStyles.title/body 文字样式覆盖（后续任务改造为直接执行 + 撤销）、标题 heading 语义、不可撤销警告与错误色确认按钮，进行中禁用防重复。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.AppSettingsRepository
import com.liyifan.oneframe.ui.components.AlertDialogInitialFocus
import com.liyifan.oneframe.ui.components.AppAlertDialog
import com.liyifan.oneframe.ui.components.AppSecondaryButton
import com.liyifan.oneframe.ui.components.AppTextButton
import com.liyifan.oneframe.ui.findActivity
import com.liyifan.oneframe.ui.notice.AppNoticeBus
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.appColors

internal data class SettingsResetUiState(
    val confirming: Boolean = false,
    val resetting: Boolean = false,
)

internal class SettingsResetControls(
    val state: SettingsResetUiState,
    val onRequestReset: () -> Unit,
    val onConfirmReset: () -> Unit,
    val onDismissDialog: () -> Unit,
)

@Composable
internal fun rememberSettingsResetControls(
    repository: AppSettingsRepository,
): SettingsResetControls {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val resetViewModel: SettingsResetViewModel = viewModel(
        key = "settings-reset",
        factory = remember(repository, appContext) {
            viewModelFactory {
                initializer {
                    SettingsResetViewModel(
                        context = appContext,
                        repository = repository,
                    )
                }
            }
        },
    )
    val resetState by resetViewModel.state.collectAsStateWithLifecycle()
    val activity = context.findActivity()
    DisposableEffect(resetViewModel, activity) {
        onDispose {
            if (shouldClearSettingsEventsOnDispose(activity?.isChangingConfigurations)) {
                resetViewModel.clearEvents()
            }
        }
    }
    val nextResultEvent = resetState.events.firstOrNull()
    LaunchedEffect(nextResultEvent?.id) {
        val event = resetViewModel.state.value.events.firstOrNull() ?: return@LaunchedEffect
        AppNoticeBus.post(settingsOperationNotice("settings-reset", event))
        resetViewModel.consumeEvent(event.id)
    }
    val state = SettingsResetUiState(
        confirming = resetState.confirming,
        resetting = resetState.resetting,
    )
    return SettingsResetControls(
        state = state,
        onRequestReset = resetViewModel::requestReset,
        onConfirmReset = resetViewModel::confirmReset,
        onDismissDialog = resetViewModel::dismissDialog,
    )
}

@Composable
internal fun SettingsResetSection(
    state: SettingsResetUiState,
    onRequestReset: () -> Unit,
    triggerModifier: Modifier = Modifier,
) {
    Column {
        SettingLabel(
            title = stringResource(R.string.settings_reset_title),
            subtitle = stringResource(R.string.settings_reset_subtitle),
        )
        Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
        val resettingDescription = stringResource(R.string.settings_reset_in_progress_description)
        val resetEnabled = !state.resetting && !state.confirming
        AppSecondaryButton(
            text = if (state.resetting) {
                stringResource(R.string.settings_reset_in_progress)
            } else {
                stringResource(R.string.settings_reset_button)
            },
            onClick = onRequestReset,
            enabled = resetEnabled,
            destructive = true,
            modifier = Modifier
                .fillMaxWidth()
                .then(triggerModifier)
                .semantics {
                    if (state.resetting) stateDescription = resettingDescription
                },
        )
    }
}

@Composable
internal fun SettingsResetConfirmDialog(
    resetting: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    returnFocusRequester: FocusRequester? = null,
) {
    val resettingDescription = stringResource(R.string.settings_reset_in_progress_description)
    AppAlertDialog(
        onDismissRequest = { if (!resetting) onDismiss() },
        initialFocus = AlertDialogInitialFocus.DISMISS,
        returnFocusRequester = returnFocusRequester,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = appColors.surfaceElevated,
        titleContentColor = appColors.textPrimary,
        textContentColor = appColors.textSecondary,
        title = {
            Text(
                text = stringResource(R.string.settings_reset_dialog_title),
                style = AppTextStyles.title,
                modifier = Modifier.semantics { heading() },
            )
        },
        text = {
            Text(
                text = stringResource(R.string.settings_reset_dialog_message),
                style = AppTextStyles.body,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        },
        confirmButton = {
            AppTextButton(
                onClick = onConfirm,
                enabled = !resetting,
                modifier = Modifier.semantics {
                    if (resetting) stateDescription = resettingDescription
                },
            ) {
                Text(
                    text = if (resetting) {
                        stringResource(R.string.settings_reset_in_progress)
                    } else {
                        stringResource(R.string.settings_reset_confirm)
                    },
                    color = if (resetting) appColors.textTertiary else appColors.error,
                )
            }
        },
        dismissButton = {
            AppTextButton(onClick = onDismiss, enabled = !resetting) {
                Text(
                    text = stringResource(R.string.settings_cancel),
                    color = if (resetting) appColors.textTertiary else appColors.textSecondary,
                )
            }
        },
    )
}
