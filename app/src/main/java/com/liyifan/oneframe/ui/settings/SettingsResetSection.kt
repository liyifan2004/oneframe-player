/*
[INPUT]: 依赖 ui.components（AppButton、AppButtonOptions、AppButtonVariant）、foundation 布局（Column、Spacer、fillMaxWidth、height）、runtime（Composable、DisposableEffect、LaunchedEffect、getValue）、ui.platform.LocalContext、ui.res.stringResource 与 R.string 的 settings_reset_* 字符串资源、semantics（semantics、stateDescription）、lifecycle-runtime-compose（collectAsStateWithLifecycle）、lifecycle-viewmodel-compose（viewModel、viewModelFactory、initializer）；依赖 data.AppSettingsRepository、data.undo.UndoRepository、OneFrameApplication、ui.findActivity、ui.notice.AppNoticeBus、ui.theme.AppSpacing 与同包 SettingsResetViewModel、SettingsResetState、SettingsOperationEvent、settingsOperationNotice、shouldClearSettingsEventsOnDispose、SettingLabel
[OUTPUT]: 导出 SettingsResetUiState、SettingsResetControls、rememberSettingsResetControls 与 SettingsResetSection 可组合函数
[POS]: ui/settings 的恢复默认设置交互层。点击按钮直接执行可撤销重置：rememberSettingsResetControls 经 viewModelFactory 注入 AppSettingsRepository 与从 OneFrameApplication 容器取用的 UndoRepository，将重置任务委托给 SettingsResetViewModel（viewModelScope + IO，旋转或切换应用语言触发 Activity 重建后 resetting 与失败结果事件保留）；成功由 RepositoryUndoOfferSource 投递 6 秒带撤销提示，失败事件在 LaunchedEffect 中经 AppNoticeBus 投递 settingsOperationNotice（DANGER 语气）后按事件 id 消费，离开页面非配置变更时清空事件；SettingsResetSection 复用 AppButton(variant = AppButtonVariant.Neutral) 全宽渲染中性文字按钮（页面正文破坏性触发器，不使用 danger 红），进行中禁用防重复并保留 stateDescription。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.liyifan.oneframe.OneFrameApplication
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.AppSettingsRepository
import com.liyifan.oneframe.ui.components.AppButton
import com.liyifan.oneframe.ui.components.AppButtonOptions
import com.liyifan.oneframe.ui.components.AppButtonVariant
import com.liyifan.oneframe.ui.findActivity
import com.liyifan.oneframe.ui.notice.AppNoticeBus
import com.liyifan.oneframe.ui.theme.AppSpacing

internal data class SettingsResetUiState(
    val resetting: Boolean = false,
)

internal class SettingsResetControls(
    val state: SettingsResetUiState,
    val onReset: () -> Unit,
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
                        undoRepositoryProvider = {
                            (appContext as? OneFrameApplication)?.container?.undoRepository
                        },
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
        resetting = resetState.resetting,
    )
    return SettingsResetControls(
        state = state,
        onReset = resetViewModel::reset,
    )
}

@Composable
internal fun SettingsResetSection(
    state: SettingsResetUiState,
    onReset: () -> Unit,
) {
    Column {
        SettingLabel(
            title = stringResource(R.string.settings_reset_title),
            subtitle = stringResource(R.string.settings_reset_subtitle),
        )
        Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
        val resettingDescription = stringResource(R.string.settings_reset_in_progress_description)
        val resetEnabled = !state.resetting
        AppButton(
            text = if (state.resetting) {
                stringResource(R.string.settings_reset_in_progress)
            } else {
                stringResource(R.string.settings_reset_button)
            },
            onClick = onReset,
            variant = AppButtonVariant.Neutral,
            options = AppButtonOptions(enabled = resetEnabled),
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    if (state.resetting) stateDescription = resettingDescription
                },
        )
    }
}
