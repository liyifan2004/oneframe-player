/*
[INPUT]: 依赖 Compose Material3.Text、ui.components（AppButton、AppButtonOptions、AppButtonVariant、AppConfirmSheet、AppConfirmSheetOptions、AppConfirmSheetTexts）、foundation/layout、runtime（Composable、DisposableEffect、LaunchedEffect、getValue、mutableStateOf、remember、rememberSaveable、setValue）、ui.platform.LocalContext、ui.res.stringResource/pluralStringResource 与 R.string/plurals 的 settings_* 资源、semantics（LiveRegionMode、liveRegion、semantics、stateDescription）、lifecycle-runtime-compose（LifecycleResumeEffect、collectAsStateWithLifecycle）、lifecycle-viewmodel-compose（viewModel、viewModelFactory、initializer）；依赖 data.ThumbnailStore、ui.findActivity、ui.notice.AppNoticeBus、ui.theme（AppSpacing、AppTextStyles、appDesignPalette、tabular）与同包 SettingsCacheViewModel、SettingsCacheState、ThumbnailCacheUiState、SettingsOperationEvent、settingsOperationNotice、shouldClearSettingsEventsOnDispose、SettingLabel、formatCacheSize
[OUTPUT]: 导出 ThumbnailCacheControls（含 onClear 与 onRetry）、rememberThumbnailCacheControls 与 ThumbnailCacheSection 可组合函数（复用 SettingsCacheViewModel 导出的 ThumbnailCacheUiState）
[POS]: ui/settings 的缩略图与进度预览缓存管理区块。rememberThumbnailCacheControls 将缓存占用读取、清除与清除后重读委托给 SettingsCacheViewModel（viewModelScope + IO，旋转不取消在途任务并保留 usage/loading/clearing/readFailed 与一次性结果事件），进入页面与屏幕恢复时触发 refresh，结果事件经 AppNoticeBus 投递 settingsOperationNotice（失败带 DANGER 语气）后按 id 消费并在离开页面非配置变更时清空事件；ThumbnailCacheSection 用 SettingLabel 与 AppTextStyles.body 等宽数字 textSecondary 渲染占用、读取失败重试按钮与清除按钮，清除按钮先打开 AppConfirmSheet 破坏性确认弹层（destructive = true、标题/确认文案来自中英资源，正文按 2026-12-20 拍板由四段中英资源拼成：影响范围、重新生成的后果、预计耗时、不受影响的内容与无法撤销，确认后关闭弹层再调用 onClear），不提供撤销，清除中禁用按钮防止重复提交。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.ThumbnailStore
import com.liyifan.oneframe.ui.components.AppButton
import com.liyifan.oneframe.ui.components.AppButtonOptions
import com.liyifan.oneframe.ui.components.AppButtonVariant
import com.liyifan.oneframe.ui.components.AppConfirmSheet
import com.liyifan.oneframe.ui.components.AppConfirmSheetOptions
import com.liyifan.oneframe.ui.components.AppConfirmSheetTexts
import com.liyifan.oneframe.ui.findActivity
import com.liyifan.oneframe.ui.notice.AppNoticeBus
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.tabular

internal class ThumbnailCacheControls(
    val state: ThumbnailCacheUiState,
    val onClear: () -> Unit,
    val onRetry: () -> Unit = {},
)

@Composable
internal fun rememberThumbnailCacheControls(
    thumbnailStore: ThumbnailStore,
): ThumbnailCacheControls {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val cacheViewModel: SettingsCacheViewModel = viewModel(
        key = "settings-cache",
        factory = remember(thumbnailStore, appContext) {
            viewModelFactory {
                initializer {
                    SettingsCacheViewModel(
                        context = appContext,
                        thumbnailStore = thumbnailStore,
                    )
                }
            }
        },
    )
    val snapshot by cacheViewModel.state.collectAsStateWithLifecycle()
    val activity = context.findActivity()
    DisposableEffect(cacheViewModel, activity) {
        onDispose {
            if (shouldClearSettingsEventsOnDispose(activity?.isChangingConfigurations)) {
                cacheViewModel.clearEvents()
            }
        }
    }
    val nextResultEvent = snapshot.events.firstOrNull()
    LaunchedEffect(nextResultEvent?.id) {
        val event = cacheViewModel.state.value.events.firstOrNull() ?: return@LaunchedEffect
        AppNoticeBus.post(settingsOperationNotice("settings-cache", event))
        cacheViewModel.consumeEvent(event.id)
    }
    LifecycleResumeEffect(cacheViewModel) {
        cacheViewModel.refresh()
        onPauseOrDispose { }
    }
    return ThumbnailCacheControls(
        state = snapshot.cache,
        onClear = cacheViewModel::clearCache,
        onRetry = cacheViewModel::retry,
    )
}

@Composable
private fun ThumbnailCacheRetryButton(
    state: ThumbnailCacheUiState,
    onRetry: () -> Unit,
) {
    AppButton(
        text = stringResource(R.string.settings_cache_retry),
        onClick = onRetry,
        variant = AppButtonVariant.Secondary,
        options = AppButtonOptions(enabled = !state.clearing),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
internal fun ThumbnailCacheSection(
    state: ThumbnailCacheUiState,
    onClear: () -> Unit,
    onRetry: () -> Unit = {},
) {
    var showClearConfirm by rememberSaveable { mutableStateOf(false) }
    Column {
        SettingLabel(
            title = stringResource(R.string.settings_cache_title),
            subtitle = stringResource(R.string.settings_cache_subtitle),
        )
        Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
        Text(
            text = cacheUsageSummary(state),
            style = AppTextStyles.body.tabular(),
            color = appDesignPalette.textSecondary,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (state.readFailed) {
            Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
            ThumbnailCacheRetryButton(state = state, onRetry = onRetry)
        }
        Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
        val clearingDescription = stringResource(R.string.settings_cache_clearing_description)
        AppButton(
            text = if (state.clearing) {
                stringResource(R.string.settings_cache_clearing)
            } else {
                stringResource(R.string.settings_cache_clear)
            },
            onClick = { showClearConfirm = true },
            variant = AppButtonVariant.Secondary,
            options = AppButtonOptions(enabled = !state.clearing),
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    if (state.clearing) stateDescription = clearingDescription
                },
        )
        if (showClearConfirm) {
            AppConfirmSheet(
                texts = AppConfirmSheetTexts(
                    title = stringResource(R.string.settings_cache_clear_confirm_title),
                    message = cacheClearConfirmMessage(),
                    confirmText = stringResource(R.string.settings_cache_clear_confirm_action),
                    dismissText = stringResource(R.string.settings_cancel),
                ),
                onConfirm = {
                    showClearConfirm = false
                    onClear()
                },
                onDismiss = {
                    if (!state.clearing) showClearConfirm = false
                },
                options = AppConfirmSheetOptions(destructive = true, confirming = state.clearing),
            )
        }
    }
}

/** 清除缓存确认正文：按 2026-12-20 拍板拼成影响范围、重新生成后果、预计耗时、不受影响内容与无法撤销四段。 */
@Composable
private fun cacheClearConfirmMessage(): String = stringResource(
    R.string.settings_cache_clear_confirm_message,
    stringResource(R.string.settings_cache_clear_confirm_scope),
    stringResource(R.string.settings_cache_clear_confirm_consequence),
    stringResource(R.string.settings_cache_clear_confirm_duration),
    stringResource(R.string.settings_cache_clear_confirm_not_affected),
)

@Composable
private fun cacheUsageSummary(state: ThumbnailCacheUiState): String {
    val usage = state.usage
    return when {
        state.loading && usage == null -> stringResource(R.string.settings_cache_loading)
        state.readFailed -> stringResource(R.string.settings_cache_read_failed)
        usage == null -> stringResource(R.string.settings_cache_empty)
        usage.fileCount == 0 && usage.bytes == 0L -> stringResource(R.string.settings_cache_empty)
        else -> pluralStringResource(
            R.plurals.settings_cache_usage_format,
            usage.fileCount,
            formatCacheSize(usage.bytes),
            usage.fileCount,
        )
    }
}
