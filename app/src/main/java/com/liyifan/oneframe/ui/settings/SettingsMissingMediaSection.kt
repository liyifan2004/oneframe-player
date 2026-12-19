/*
[INPUT]: 依赖 Compose Material3（MaterialTheme、Text）、ui.components（AppAlertDialog、AlertDialogInitialFocus、AppSecondaryButton、AppTextButton）、foundation/layout、runtime（Composable、DisposableEffect、LaunchedEffect、mutableStateOf、remember、rememberSaveable、getValue/setValue、saveable.listSaver）、ui.platform.LocalContext、ui.res.stringResource/pluralStringResource 与 R.string 的 settings_* 字符串资源、semantics（LiveRegionMode、liveRegion、semantics、stateDescription）、android.content.Intent、android.content.pm.PackageManager、android.net.Uri、android.os.Build、android.provider.Settings、androidx.core.content.ContextCompat、androidx.lifecycle.compose（LifecycleResumeEffect、collectAsStateWithLifecycle）、androidx.lifecycle.viewmodel.compose.viewModel/viewModelFactory/initializer；依赖 data（MediaAccessPermissionPolicy、MediaRepository、MissingMediaAbortReason、MissingMediaScanResult）；依赖同包 SettingsMissingMediaViewModel、MissingMediaOperationEvent、SettingsOperationEvent、settingsOperationNotice、SettingLabel、missingMediaRequiresSettingsAction、localizedMissingMediaScanMessage 与 localizedMissingMediaRemovalMessage；依赖 ui.components.AppSecondaryButton、ui.findActivity、ui.notice（AppNotice、AppNoticeBus、AppNoticeTone）、ui.player（markAppInitiatedExternalIntent、launchAppInitiatedExternalActivity）、ui.theme（AppSpacing、AppTextStyles、appColors、appDesignPalette）；焦点控件复用 ui.components 的 AppTextButton
[OUTPUT]: 导出 MissingMediaUiState、MissingMediaControls、rememberMissingMediaControls、MissingMediaSection、MissingMediaConfirmDialog 可组合函数与 shouldRescanMissingMediaAfterSettingsReturn 纯规则（以及 localizedMissingMediaScanMessage、localizedMissingMediaRemovalMessage）
[POS]: ui/settings 的失效媒体清理交互层。扫描与批量移除委托 SettingsMissingMediaViewModel（viewModelScope + IO，旋转不取消在途任务并保留 scanning/removing）；rememberMissingMediaControls 将临时状态（pending 缺失 id/计数、statusMessage、permissionRequired、settingsRequested、permissionBeforeSettings）收拢到带 listSaver 的 MissingMediaTransientState 随旋转保留，viewModel/事件处理/系统设置跳转分别拆为私有组合辅助函数；扫描与清理结果事件经 AppNoticeBus 投递全局提示（ScanFailed 与失败结果使用 DANGER 语气）后按 id 消费，离开页面非配置变更时清空；无失效/全部可访问/权限类中止只写入卡片 liveRegion 状态行，权限类中止显示「打开系统设置」入口；打开设置前记录授权前权限与请求标记，Intent 经 markAppInitiatedExternalIntent 叠加 FLAG_ACTIVITY_NO_USER_ACTION 并由 launchAppInitiatedExternalActivity(suppressPause = false) 守卫，LifecycleResume 检测权限变化时清除旧错误并在未授权变已授权时自动重检；状态正文用 AppTextStyles.body textSecondary，确认弹窗保留 AppAlertDialog 结构并以 AppTextStyles.title/body 保留 22/600 标题与正文样式，清理中禁用确认/取消文字 textTertiary；未注入 MediaRepository 时返回 null 由 SettingsLibraryPage 隐藏卡片。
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
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaAccessPermissionPolicy
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.data.MissingMediaAbortReason
import com.liyifan.oneframe.data.MissingMediaScanResult
import com.liyifan.oneframe.ui.components.AlertDialogInitialFocus
import com.liyifan.oneframe.ui.components.AppAlertDialog
import com.liyifan.oneframe.ui.components.AppSecondaryButton
import com.liyifan.oneframe.ui.components.AppTextButton
import com.liyifan.oneframe.ui.findActivity
import com.liyifan.oneframe.ui.notice.AppNotice
import com.liyifan.oneframe.ui.notice.AppNoticeBus
import com.liyifan.oneframe.ui.notice.AppNoticeTone
import com.liyifan.oneframe.ui.player.launchAppInitiatedExternalActivity
import com.liyifan.oneframe.ui.player.markAppInitiatedExternalIntent
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.appColors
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
    val onConfirmRemove: () -> Unit,
    val onDismissDialog: () -> Unit,
    val onOpenSettings: () -> Unit = {},
)

private class MissingMediaTransientState {
    var pendingMissingIdsText by mutableStateOf<String?>(null)
    var pendingTotalCount by mutableStateOf(0)
    var pendingCheckedCount by mutableStateOf(0)
    var pendingUnknownCount by mutableStateOf(0)
    var statusMessage by mutableStateOf<String?>(null)
    var permissionRequired by mutableStateOf(false)
    var settingsRequested by mutableStateOf(false)
    var permissionBeforeSettings by mutableStateOf(false)

    val pendingMissing: MissingMediaScanResult?
        get() {
            val ids = pendingMissingIdsText
                ?.split(",")
                ?.mapNotNull { token -> token.toLongOrNull() }
                ?.takeIf { ids -> ids.isNotEmpty() }
                ?: return null
            return MissingMediaScanResult(
                totalCount = pendingTotalCount,
                checkedCount = pendingCheckedCount,
                missingIds = ids,
                unknownCount = pendingUnknownCount,
                abortReason = null,
            )
        }

    fun setPendingMissing(result: MissingMediaScanResult?) {
        if (result == null) {
            pendingMissingIdsText = null
        } else {
            pendingMissingIdsText = result.missingIds.joinToString(",")
            pendingTotalCount = result.totalCount
            pendingCheckedCount = result.checkedCount
            pendingUnknownCount = result.unknownCount
        }
    }
}

private const val SAVED_PENDING_IDS = 0
private const val SAVED_PENDING_TOTAL = 1
private const val SAVED_PENDING_CHECKED = 2
private const val SAVED_PENDING_UNKNOWN = 3
private const val SAVED_STATUS_MESSAGE = 4
private const val SAVED_PERMISSION_REQUIRED = 5
private const val SAVED_SETTINGS_REQUESTED = 6
private const val SAVED_PERMISSION_BEFORE_SETTINGS = 7

private val MissingMediaTransientStateSaver = listSaver<MissingMediaTransientState, Any?>(
    save = {
        listOf(
            it.pendingMissingIdsText,
            it.pendingTotalCount,
            it.pendingCheckedCount,
            it.pendingUnknownCount,
            it.statusMessage,
            it.permissionRequired,
            it.settingsRequested,
            it.permissionBeforeSettings,
        )
    },
    restore = { values ->
        MissingMediaTransientState().apply {
            pendingMissingIdsText = values[SAVED_PENDING_IDS] as? String
            pendingTotalCount = values[SAVED_PENDING_TOTAL] as? Int ?: 0
            pendingCheckedCount = values[SAVED_PENDING_CHECKED] as? Int ?: 0
            pendingUnknownCount = values[SAVED_PENDING_UNKNOWN] as? Int ?: 0
            statusMessage = values[SAVED_STATUS_MESSAGE] as? String
            permissionRequired = values[SAVED_PERMISSION_REQUIRED] as? Boolean ?: false
            settingsRequested = values[SAVED_SETTINGS_REQUESTED] as? Boolean ?: false
            permissionBeforeSettings = values[SAVED_PERMISSION_BEFORE_SETTINGS] as? Boolean ?: false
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
                )
            }
        }
    },
)

@Composable
private fun MissingMediaOperationEffect(
    missingViewModel: SettingsMissingMediaViewModel,
    nextEvent: MissingMediaOperationEvent?,
    transientState: MissingMediaTransientState,
) {
    LaunchedEffect(nextEvent?.id) {
        val event = missingViewModel.state.value.events.firstOrNull() ?: return@LaunchedEffect
        when (event) {
            is MissingMediaOperationEvent.ScanCompleted -> {
                val result = event.result
                if (!result.aborted && result.missingIds.isNotEmpty()) {
                    transientState.setPendingMissing(result)
                    transientState.statusMessage = null
                    transientState.permissionRequired = false
                } else {
                    transientState.statusMessage = event.statusMessage
                    transientState.permissionRequired = event.permissionRequired
                }
            }

            is MissingMediaOperationEvent.ScanFailed -> {
                transientState.statusMessage = null
                transientState.permissionRequired = false
                AppNoticeBus.post(
                    AppNotice.plain(
                        id = "settings-missing-scan-failed-${event.id}",
                        text = event.message,
                        tone = AppNoticeTone.DANGER,
                    ),
                )
            }

            is MissingMediaOperationEvent.RemoveCompleted -> {
                transientState.setPendingMissing(null)
                transientState.statusMessage = null
                AppNoticeBus.post(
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
        }
        missingViewModel.consumeEvent(event.id)
    }
}

@Composable
private fun rememberMissingMediaOpenSettings(
    context: Context,
    mediaRepository: MediaRepository?,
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
                transientState.statusMessage = null
                transientState.permissionRequired = false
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
        pendingMissing = transientState.pendingMissing,
        statusMessage = transientState.statusMessage,
        permissionRequired = transientState.permissionRequired,
    )
    MissingMediaOperationEffect(
        missingViewModel = missingViewModel,
        nextEvent = operationState.events.firstOrNull(),
        transientState = transientState,
    )
    val onScan: () -> Unit = {
        val target = mediaRepository
        if (target != null && !operationState.scanning && !operationState.removing) {
            transientState.permissionRequired = false
            missingViewModel.startScan()
        }
    }
    val onOpenSettings = rememberMissingMediaOpenSettings(context, mediaRepository, transientState, onScan)
    val onConfirmRemove: () -> Unit = {
        val target = mediaRepository
        val pending = transientState.pendingMissing
        if (target != null && pending != null && !operationState.removing) {
            missingViewModel.confirmRemove(pending)
        }
    }
    val onDismissDialog: () -> Unit = {
        if (!operationState.removing) {
            transientState.setPendingMissing(null)
        }
    }
    if (mediaRepository == null) return null
    return MissingMediaControls(
        state = state,
        onScan = onScan,
        onConfirmRemove = onConfirmRemove,
        onDismissDialog = onDismissDialog,
        onOpenSettings = onOpenSettings,
    )
}

@Composable
internal fun MissingMediaSection(
    state: MissingMediaUiState,
    onScan: () -> Unit,
    onOpenSettings: () -> Unit = {},
    scanButtonModifier: Modifier = Modifier,
) {
    Column {
        SettingLabel(
            title = stringResource(R.string.settings_missing_media_title),
            subtitle = stringResource(R.string.settings_missing_media_subtitle),
        )
        Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
        val status = state.statusMessage
        if (status != null) {
            Text(
                text = status,
                style = AppTextStyles.body,
                color = appDesignPalette.textSecondary,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
        }
        val scanningDescription = stringResource(R.string.settings_missing_media_scanning_description)
        val removingDescription = stringResource(R.string.settings_missing_media_removing_description)
        AppSecondaryButton(
            text = if (state.scanning) {
                stringResource(R.string.settings_missing_media_scanning)
            } else {
                stringResource(R.string.settings_missing_media_scan)
            },
            onClick = onScan,
            enabled = !state.scanning && !state.removing,
            modifier = Modifier
                .fillMaxWidth()
                .then(scanButtonModifier)
                .semantics {
                    when {
                        state.scanning -> stateDescription = scanningDescription
                        state.removing -> stateDescription = removingDescription
                    }
                },
        )
        if (state.permissionRequired) {
            Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
            AppSecondaryButton(
                text = stringResource(R.string.settings_missing_media_open_settings),
                onClick = onOpenSettings,
                enabled = !state.scanning && !state.removing,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
internal fun MissingMediaConfirmDialog(
    missingCount: Int,
    unknownCount: Int,
    removing: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    returnFocusRequester: FocusRequester? = null,
) {
    val title = pluralStringResource(
        R.plurals.settings_missing_media_found_format,
        missingCount,
        missingCount,
    )
    val baseMessage = stringResource(R.string.settings_missing_media_dialog_message)
    val message = if (unknownCount > 0) {
        pluralStringResource(
            R.plurals.settings_missing_media_dialog_message_with_unknown_format,
            unknownCount,
            baseMessage,
            unknownCount,
        )
    } else {
        baseMessage
    }
    val removingDescription = stringResource(R.string.settings_missing_media_removing_description)
    AppAlertDialog(
        onDismissRequest = { if (!removing) onDismiss() },
        initialFocus = AlertDialogInitialFocus.DISMISS,
        returnFocusRequester = returnFocusRequester,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = appColors.surfaceElevated,
        titleContentColor = appColors.textPrimary,
        textContentColor = appColors.textSecondary,
        title = {
            Text(
                text = title,
                style = AppTextStyles.title,
                modifier = Modifier.semantics { heading() },
            )
        },
        text = {
            Text(
                text = message,
                style = AppTextStyles.body,
            )
        },
        confirmButton = {
            AppTextButton(
                onClick = onConfirm,
                enabled = !removing,
                modifier = Modifier.semantics {
                    if (removing) stateDescription = removingDescription
                },
            ) {
                Text(
                    text = if (removing) {
                        stringResource(R.string.settings_missing_media_removing)
                    } else {
                        stringResource(R.string.settings_missing_media_remove_confirm)
                    },
                    color = if (removing) appColors.textTertiary else appColors.error,
                )
            }
        },
        dismissButton = {
            AppTextButton(onClick = onDismiss, enabled = !removing) {
                Text(
                    text = stringResource(R.string.settings_cancel),
                    color = if (removing) appColors.textTertiary else appColors.textSecondary,
                )
            }
        },
    )
}

internal fun localizedMissingMediaScanMessage(context: Context, result: MissingMediaScanResult): String = when (result.abortReason) {
    MissingMediaAbortReason.UNSUPPORTED ->
        context.getString(R.string.settings_missing_media_unsupported)
    MissingMediaAbortReason.PERMISSION_DENIED ->
        context.getString(R.string.settings_missing_media_permission)
    MissingMediaAbortReason.UNKNOWN_RATIO_TOO_HIGH ->
        context.getString(R.string.settings_missing_media_unknown_ratio)
    null -> when {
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
