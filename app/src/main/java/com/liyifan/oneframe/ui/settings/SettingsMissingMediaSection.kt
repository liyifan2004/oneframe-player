/*
[INPUT]: 依赖 Compose Material3.Text、foundation/layout（Column、Spacer、fillMaxWidth、height）、runtime（Composable、DisposableEffect、LaunchedEffect、mutableStateOf、remember、rememberSaveable、getValue/setValue、saveable.listSaver）、ui.platform.LocalContext、ui.res.stringResource 与 R.string 的 settings_missing_media_* 字符串资源、semantics（LiveRegionMode、liveRegion、semantics、stateDescription）、android.content（Context、Intent）、android.content.pm.PackageManager、android.net.Uri、android.os.Build、android.provider.Settings、androidx.core.content.ContextCompat、androidx.lifecycle.compose（LifecycleResumeEffect、collectAsStateWithLifecycle）、androidx.lifecycle.viewmodel.compose.viewModel/viewModelFactory/initializer；依赖应用根 OneFrameApplication 读取容器撤销仓库；依赖 data（MediaAccessPermissionPolicy、MediaRepository、MissingMediaAbortReason、MissingMediaScanResult）、data.undo.UndoRepository；依赖同包 SettingsMissingMediaViewModel、MissingMediaOperationEvent、SettingsOperationEvent、settingsOperationNotice、SettingLabel、missingMediaRequiresSettingsAction、localizedMissingMediaScanMessage 与 localizedMissingMediaRemovalMessage；依赖 ui.components（AppButton、AppButtonOptions、AppButtonVariant）、ui.findActivity、ui.notice（AppNotice、AppNoticeBus、AppNoticeTone）、ui.player（markAppInitiatedExternalIntent、launchAppInitiatedExternalActivity）、ui.theme（AppSpacing、AppTextStyles、appDesignPalette）
[OUTPUT]: 导出 MissingMediaUiState、MissingMediaControls、rememberMissingMediaControls、MissingMediaSection 可组合函数与 shouldRescanMissingMediaAfterSettingsReturn 纯规则（以及 localizedMissingMediaScanMessage、localizedMissingMediaRemovalMessage）
[POS]: ui/settings 的失效媒体清理交互层。扫描与清理委托 SettingsMissingMediaViewModel（viewModelScope + IO，旋转不取消在途任务并保留 scanning/removing/待清理结果/状态行）；扫描只读，发现失效条目后直接显示「清理失效条目」AppButton Neutral 中性文字按钮（页面正文破坏性触发器），点击即直接执行可撤销清理，成功由撤销仓库投递带撤销提示；MissingMediaTransientState 仅保存 settingsRequested 与 permissionBeforeSettings 随旋转保留；结果事件经 AppNoticeBus 投递全局提示（ScanFailed 与失败结果使用 DANGER 语气）后按 id 消费，离开页面非配置变更时清空；权限类中止显示「打开系统设置」入口，打开设置前记录授权前权限与请求标记，Intent 经 markAppInitiatedExternalIntent 叠加 FLAG_ACTIVITY_NO_USER_ACTION 并由 launchAppInitiatedExternalActivity(suppressPause = false) 守卫，LifecycleResume 检测权限变化时清除旧扫描结果并在未授权变已授权时自动重检；状态正文用 AppTextStyles.body textSecondary；未注入 MediaRepository 时返回 null 由 SettingsLibraryPage 隐藏卡片。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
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
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.liyifan.oneframe.OneFrameApplication
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaAccessPermissionPolicy
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.data.MissingMediaAbortReason
import com.liyifan.oneframe.data.MissingMediaScanResult
import com.liyifan.oneframe.ui.components.AppButton
import com.liyifan.oneframe.ui.components.AppButtonOptions
import com.liyifan.oneframe.ui.components.AppButtonVariant
import com.liyifan.oneframe.ui.findActivity
import com.liyifan.oneframe.ui.notice.AppNotice
import com.liyifan.oneframe.ui.notice.AppNoticeBus
import com.liyifan.oneframe.ui.notice.AppNoticeTone
import com.liyifan.oneframe.ui.player.launchAppInitiatedExternalActivity
import com.liyifan.oneframe.ui.player.markAppInitiatedExternalIntent
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.appDesignPalette

internal data class MissingMediaUiState(
    val scanning: Boolean = false,
    val removing: Boolean = false,
    val pendingMissing: MissingMediaScanResult? = null,
    val statusMessage: String? = null,
    val permissionRequired: Boolean = false,
)

internal class MissingMediaControls(
    val state: MissingMediaUiState,
    val onScan: () -> Unit,
    val onRemoveMissing: () -> Unit,
    val onOpenSettings: () -> Unit = {},
)

private class MissingMediaTransientState {
    var settingsRequested by mutableStateOf(false)
    var permissionBeforeSettings by mutableStateOf(false)
}

private val MissingMediaTransientStateSaver = listSaver<MissingMediaTransientState, Any?>(
    save = {
        listOf(
            it.settingsRequested,
            it.permissionBeforeSettings,
        )
    },
    restore = { values ->
        MissingMediaTransientState().apply {
            settingsRequested = values[0] as? Boolean ?: false
            permissionBeforeSettings = values[1] as? Boolean ?: false
        }
    },
)

@Composable
private fun rememberMissingMediaViewModel(
    mediaRepository: MediaRepository?,
    appContext: Context,
): SettingsMissingMediaViewModel = viewModel(
    key = "settings-missing-media",
    factory = remember(mediaRepository, appContext) {
        viewModelFactory {
            initializer {
                SettingsMissingMediaViewModel(
                    context = appContext,
                    mediaRepository = mediaRepository,
                    undoRepositoryProvider = {
                        (appContext as? OneFrameApplication)?.container?.undoRepository
                    },
                )
            }
        }
    },
)

@Composable
private fun MissingMediaOperationEffect(
    missingViewModel: SettingsMissingMediaViewModel,
    nextEvent: MissingMediaOperationEvent?,
) {
    LaunchedEffect(nextEvent?.id) {
        val event = missingViewModel.state.value.events.firstOrNull() ?: return@LaunchedEffect
        when (event) {
            is MissingMediaOperationEvent.ScanFailed -> AppNoticeBus.post(
                AppNotice.plain(
                    id = "settings-missing-scan-failed-${event.id}",
                    text = event.message,
                    tone = AppNoticeTone.DANGER,
                ),
            )

            is MissingMediaOperationEvent.RemoveCompleted -> AppNoticeBus.post(
                settingsOperationNotice(
                    prefix = "settings-missing-remove",
                    event = SettingsOperationEvent(
                        id = event.id,
                        message = event.message,
                        isFailure = event.isFailure,
                    ),
                ),
            )
        }
        missingViewModel.consumeEvent(event.id)
    }
}

@Composable
private fun rememberMissingMediaOpenSettings(
    context: Context,
    mediaRepository: MediaRepository?,
    missingViewModel: SettingsMissingMediaViewModel,
    transientState: MissingMediaTransientState,
    onScan: () -> Unit,
): () -> Unit {
    val onOpenSettings: () -> Unit = {
        transientState.permissionBeforeSettings = MediaAccessPermissionPolicy.hasRequiredMediaReadAccess(
            Build.VERSION.SDK_INT,
        ) { permission ->
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        }
        transientState.settingsRequested = true
        val intent = markAppInitiatedExternalIntent(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null),
            ),
        )
        val launched = launchAppInitiatedExternalActivity(suppressPause = false) {
            context.startActivity(intent)
        }
        if (!launched) {
            transientState.settingsRequested = false
        }
    }
    LifecycleResumeEffect(mediaRepository, context) {
        if (transientState.settingsRequested) {
            transientState.settingsRequested = false
            val permissionNow = MediaAccessPermissionPolicy.hasRequiredMediaReadAccess(
                Build.VERSION.SDK_INT,
            ) { permission ->
                ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
            }
            if (permissionNow != transientState.permissionBeforeSettings) {
                missingViewModel.clearScanOutcome()
            }
            if (shouldRescanMissingMediaAfterSettingsReturn(transientState.permissionBeforeSettings, permissionNow)) {
                onScan()
            }
        }
        onPauseOrDispose {}
    }
    return onOpenSettings
}

@Composable
internal fun rememberMissingMediaControls(
    mediaRepository: MediaRepository?,
): MissingMediaControls? {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val missingViewModel = rememberMissingMediaViewModel(mediaRepository, appContext)
    val operationState by missingViewModel.state.collectAsStateWithLifecycle()
    val activity = context.findActivity()
    DisposableEffect(missingViewModel, activity) {
        onDispose {
            if (shouldClearSettingsEventsOnDispose(activity?.isChangingConfigurations)) {
                missingViewModel.clearEvents()
            }
        }
    }
    val transientState = rememberSaveable(mediaRepository, saver = MissingMediaTransientStateSaver) {
        MissingMediaTransientState()
    }
    val state = MissingMediaUiState(
        scanning = operationState.scanning,
        removing = operationState.removing,
        pendingMissing = operationState.pendingMissing,
        statusMessage = operationState.statusMessage,
        permissionRequired = operationState.permissionRequired,
    )
    MissingMediaOperationEffect(
        missingViewModel = missingViewModel,
        nextEvent = operationState.events.firstOrNull(),
    )
    val onScan: () -> Unit = {
        if (mediaRepository != null && !operationState.scanning && !operationState.removing) {
            missingViewModel.startScan()
        }
    }
    val onOpenSettings = rememberMissingMediaOpenSettings(
        context = context,
        mediaRepository = mediaRepository,
        missingViewModel = missingViewModel,
        transientState = transientState,
        onScan = onScan,
    )
    val onRemoveMissing: () -> Unit = {
        if (mediaRepository != null && operationState.pendingMissing != null && !operationState.removing) {
            missingViewModel.removeMissing()
        }
    }
    if (mediaRepository == null) return null
    return MissingMediaControls(
        state = state,
        onScan = onScan,
        onRemoveMissing = onRemoveMissing,
        onOpenSettings = onOpenSettings,
    )
}

@Composable
internal fun MissingMediaSection(
    state: MissingMediaUiState,
    onScan: () -> Unit,
    onRemoveMissing: () -> Unit,
    onOpenSettings: () -> Unit = {},
) {
    Column {
        SettingLabel(
            title = stringResource(R.string.settings_missing_media_title),
            subtitle = stringResource(R.string.settings_missing_media_subtitle),
        )
        Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
        state.statusMessage?.let { status ->
            Text(
                text = status,
                style = AppTextStyles.body,
                color = appDesignPalette.textSecondary,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
        }
        MissingMediaActionButtons(state, onScan, onRemoveMissing, onOpenSettings)
    }
}

@Composable
private fun MissingMediaActionButtons(
    state: MissingMediaUiState,
    onScan: () -> Unit,
    onRemoveMissing: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val scanningDescription = stringResource(R.string.settings_missing_media_scanning_description)
    val removingDescription = stringResource(R.string.settings_missing_media_removing_description)
    AppButton(
        text = if (state.scanning) {
            stringResource(R.string.settings_missing_media_scanning)
        } else {
            stringResource(R.string.settings_missing_media_scan)
        },
        onClick = onScan,
        variant = AppButtonVariant.Secondary,
        options = AppButtonOptions(enabled = !state.scanning && !state.removing),
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                when {
                    state.scanning -> stateDescription = scanningDescription
                    state.removing -> stateDescription = removingDescription
                }
            },
    )
    if (state.pendingMissing != null) {
        Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
        AppButton(
            text = if (state.removing) {
                stringResource(R.string.settings_missing_media_removing)
            } else {
                stringResource(R.string.settings_missing_media_remove_action)
            },
            onClick = onRemoveMissing,
            variant = AppButtonVariant.Neutral,
            options = AppButtonOptions(enabled = !state.scanning && !state.removing),
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    if (state.removing) stateDescription = removingDescription
                },
        )
    }
    if (state.permissionRequired) {
        Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
        AppButton(
            text = stringResource(R.string.settings_missing_media_open_settings),
            onClick = onOpenSettings,
            variant = AppButtonVariant.Secondary,
            options = AppButtonOptions(enabled = !state.scanning && !state.removing),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

internal fun localizedMissingMediaScanMessage(context: Context, result: MissingMediaScanResult): String = when (result.abortReason) {
    MissingMediaAbortReason.UNSUPPORTED ->
        context.getString(R.string.settings_missing_media_unsupported)
    MissingMediaAbortReason.PERMISSION_DENIED ->
        context.getString(R.string.settings_missing_media_permission)
    MissingMediaAbortReason.UNKNOWN_RATIO_TOO_HIGH ->
        context.getString(R.string.settings_missing_media_unknown_ratio)
    null -> when {
        result.missingIds.isNotEmpty() && result.unknownCount > 0 ->
            context.resources.getQuantityString(
                R.plurals.settings_missing_media_found_with_unknown_format,
                result.missingIds.size,
                result.missingIds.size,
                result.unknownCount,
            )
        result.missingIds.isNotEmpty() ->
            context.resources.getQuantityString(
                R.plurals.settings_missing_media_found_format,
                result.missingIds.size,
                result.missingIds.size,
            )
        result.unknownCount > 0 ->
            context.resources.getQuantityString(
                R.plurals.settings_missing_media_unknown_none_format,
                result.unknownCount,
                result.unknownCount,
            )
        else -> context.getString(R.string.settings_missing_media_all_accessible)
    }
}

internal fun localizedMissingMediaRemovalMessage(
    context: Context,
    removedCount: Int,
    missingCount: Int,
    unknownCount: Int,
): String = buildString {
    if (removedCount > 0) {
        append(
            context.resources.getQuantityString(
                R.plurals.settings_missing_media_removed_format,
                removedCount,
                removedCount,
            ),
        )
    } else {
        append(context.getString(R.string.settings_missing_media_removed_none))
    }
    if (missingCount > 0) {
        append(
            context.getString(
                R.string.settings_missing_media_removed_missing_suffix_format,
                missingCount,
            ),
        )
    }
    if (unknownCount > 0) {
        append(
            context.resources.getQuantityString(
                R.plurals.settings_missing_media_removed_unknown_suffix_format,
                unknownCount,
                unknownCount,
            ),
        )
    }
}

/** 权限不足或无法判断比例过高时，需要引导用户前往系统设置授权。 */
internal fun missingMediaRequiresSettingsAction(abortReason: MissingMediaAbortReason?): Boolean = when (abortReason) {
    MissingMediaAbortReason.PERMISSION_DENIED,
    MissingMediaAbortReason.UNKNOWN_RATIO_TOO_HIGH,
    -> true
    MissingMediaAbortReason.UNSUPPORTED, null -> false
}

/** 从系统设置授权页返回后，仅当媒体读取权限由未授权变为已授权时才自动重新检查。 */
internal fun shouldRescanMissingMediaAfterSettingsReturn(
    permissionBefore: Boolean,
    permissionNow: Boolean,
): Boolean = !permissionBefore && permissionNow
