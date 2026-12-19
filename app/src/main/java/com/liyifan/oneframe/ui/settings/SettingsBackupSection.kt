/*
[INPUT]: 依赖 Android Context/Intent/Uri、ActivityResultContracts（CreateDocument/OpenDocument）、ui.player（AppInitiatedOpenDocumentContract、launchAppInitiatedExternalActivity、markAppInitiatedExternalIntent）、Compose Modifier、rememberLauncherForActivityResult、DisposableEffect、LaunchedEffect、remember、collectAsStateWithLifecycle、viewModel/viewModelFactory、LocalContext、ui.res.stringResource/pluralStringResource、ui.semantics（paneTitle、semantics）、ui.components（AppConfirmSheet、AppConfirmSheetOptions、AppConfirmSheetTexts）、ui.notice.AppNoticeBus；依赖 data.AppSettingsRepository 与 data.MediaRepository；依赖 domain.AppSettingsBackup、LibraryBackup 与 BackupDecodeError；依赖同包 SettingsBackupViewModel、SettingsBackupControls、PendingBackupImport、SettingsOperationEvent 与 settingsOperationNotice；依赖 R.string 的 settings_* 字符串资源；依赖 ui.theme.Spacing、ui.findActivity、util.AppLog、ByteArrayOutputStream 与 kotlinx.coroutines.CancellationException
[OUTPUT]: 导出 PendingBackupImport（SettingsImport/LibraryImport 待确认摘要）、encodePendingBackupImport/decodePendingBackupImport、SettingsBackupControls（含媒体库备份可用性开关、settingsBusy/libraryBusy 进行中状态与 settingsOperation/libraryOperation 进行中操作类型、导出/导入回调与待确认导入状态/确认/取消回调）、rememberSettingsBackupControls、BackupImportConfirmDialog 可组合函数、SettingsBackupCreateDocumentContract（经 markAppInitiatedExternalIntent 叠加 FLAG_ACTIVITY_NO_USER_ACTION 的 CreateDocument 契约），以及错误资源映射函数 settingsBackupErrorMessage(context, failure) 与 libraryBackupErrorMessage(context, failure)
[POS]: ui/settings 的设置备份与媒体库备份文件读写与确认层。读取阶段超限抛出 BackupFileTooLargeException 并映射为 FILE_TOO_LARGE 专门上限文案（含待确认导入重读），其余读取异常映射为无法读取所选文件；SettingsRoute 调用 rememberSettingsBackupControls；rememberSettingsBackupViewModel、rememberSettingsBackupLaunchers、startLibraryBackupExport 与 SettingsBackupEventEffect 拆分组合逻辑，CreateDocument 经 markAppInitiatedExternalIntent 叠加 FLAG_ACTIVITY_NO_USER_ACTION、OpenDocument 经 AppInitiatedOpenDocumentContract，全部启动器经 launchAppInitiatedExternalActivity 守卫，失败清标记并回调对应启动失败；结果事件经 AppNoticeBus 投递 settingsOperationNotice（失败带 DANGER 语气）后按 id 消费，离开页面非配置变更时清空；媒体库导出先经 ViewModel 在 IO 预检 UTF-8 2MB 上限，超限不创建系统文件且不留下 0 字节空文件，选定目标后写入前再次校验并在超限时尽力删除空文件；待确认导入由 SettingsBackupViewModel 持有来源 URI 与摘要计数，确认时重新读取解码，避免 TransactionTooLarge；读写期间以 settingsBusy/libraryBusy 禁用按钮防重复并经 settingsOperation/libraryOperation 展示进行中文案与加载指示；解码失败经 backupDecodeErrorResourceId 归并内部细节并记录 AppLog。BackupImportConfirmDialog 经 AppConfirmSheet 底部确认弹层展示标题 heading、正文 body 与复数后果/不可撤销说明，options 固定 destructive = true、confirming = importInProgress 并按 PendingBackupImport 类型传入 confirmStateDescription（设置导入为覆盖全部设置，媒体库导入按 matchedCount 复数覆盖现有记录，导入进行中改用正在导入描述），弹层根经 Modifier.semantics 设置 paneTitle = copy.title，默认焦点在取消、可下滑关闭等于取消，导入中忽略确认与取消回调。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.AppSettingsRepository
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.domain.AppSettingsBackup
import com.liyifan.oneframe.domain.BackupDecodeError
import com.liyifan.oneframe.domain.LibraryBackup
import com.liyifan.oneframe.ui.components.AppConfirmSheet
import com.liyifan.oneframe.ui.components.AppConfirmSheetOptions
import com.liyifan.oneframe.ui.components.AppConfirmSheetTexts
import com.liyifan.oneframe.ui.findActivity
import com.liyifan.oneframe.ui.notice.AppNoticeBus
import com.liyifan.oneframe.ui.player.AppInitiatedOpenDocumentContract
import com.liyifan.oneframe.ui.player.launchAppInitiatedExternalActivity
import com.liyifan.oneframe.ui.player.markAppInitiatedExternalIntent
import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.CancellationException
import java.io.ByteArrayOutputStream

/** 导出备份文件的 CreateDocument 契约：创建 Intent 时经 markAppInitiatedExternalIntent 叠加 FLAG_ACTIVITY_NO_USER_ACTION。 */
internal object SettingsBackupCreateDocumentContract :
    ActivityResultContracts.CreateDocument("application/json") {
    override fun createIntent(context: Context, input: String): Intent = markAppInitiatedExternalIntent(super.createIntent(context, input))
}

internal const val BACKUP_FILE_NAME = "oneframe-settings.json"
internal const val LIBRARY_BACKUP_FILE_NAME = "oneframe-library-backup.json"
internal const val SETTINGS_BACKUP_LIMIT_LABEL = "64KB"
internal const val LIBRARY_BACKUP_LIMIT_LABEL = LibraryBackup.MAX_SIZE_LABEL

internal sealed interface PendingBackupImport {
    val sourceUri: String

    data class SettingsImport(override val sourceUri: String) : PendingBackupImport

    data class LibraryImport(
        override val sourceUri: String,
        val totalCount: Int,
        val matchedCount: Int,
        val skippedCount: Int,
        val taggedCount: Int,
    ) : PendingBackupImport
}

private const val PENDING_SETTINGS_PREFIX = "settings:"
private const val PENDING_LIBRARY_PREFIX = "library:"
private const val PENDING_LIBRARY_FIELD_COUNT = 6

private fun escapePendingUri(raw: String): String = raw.replace("%", "%25").replace("\n", "%0A")

private fun unescapePendingUri(raw: String): String = raw.replace("%0A", "\n").replace("%25", "%")

/** 读取备份文件超过上限时抛出的专用异常，供读取失败映射为 FILE_TOO_LARGE 专门文案而非通用读取失败。 */
internal class BackupFileTooLargeException(val limitLabel: String) : IllegalArgumentException("Backup file exceeds $limitLabel")

internal enum class BackupReadFailureKind {
    TOO_LARGE,
    READ_FAILED,
}

internal fun classifyBackupReadFailure(error: Throwable): BackupReadFailureKind = if (error is BackupFileTooLargeException) BackupReadFailureKind.TOO_LARGE else BackupReadFailureKind.READ_FAILED

/** 读取阶段失败文案：超限映射为对应上限的专门提示，其余回退无法读取所选文件。 */
internal fun backupReadFailureMessage(context: Context, error: Throwable): String = if (error is BackupFileTooLargeException) {
    context.getString(R.string.settings_backup_error_file_too_large_format, error.limitLabel)
} else {
    context.getString(R.string.settings_backup_error_read_file)
}

/** 媒体库导出内容是否落在 2MB 导入上限内（同时检查字符数与 UTF-8 字节数，与解码门禁一致）。 */
internal fun isLibraryBackupWithinLimit(
    encoded: String,
    maxBytes: Int = LibraryBackup.MAX_BYTES,
): Boolean = encoded.length <= maxBytes && encoded.toByteArray(Charsets.UTF_8).size <= maxBytes

/** 将待确认导入编码为可持久化恢复的单行轻量文本（仅来源 URI 与摘要计数）；null 表示无待确认导入。 */
internal fun encodePendingBackupImport(pending: PendingBackupImport?): String? = when (pending) {
    null -> null
    is PendingBackupImport.SettingsImport ->
        PENDING_SETTINGS_PREFIX + escapePendingUri(pending.sourceUri)
    is PendingBackupImport.LibraryImport -> listOf(
        PENDING_LIBRARY_PREFIX,
        escapePendingUri(pending.sourceUri),
        pending.totalCount.toString(),
        pending.matchedCount.toString(),
        pending.skippedCount.toString(),
        pending.taggedCount.toString(),
    ).joinToString("\n")
}

/** 从保存文本恢复待确认导入；损坏或无法解码时返回 null 视为恢复缺失。 */
internal fun decodePendingBackupImport(raw: String?): PendingBackupImport? {
    if (raw == null) return null
    if (raw.startsWith(PENDING_SETTINGS_PREFIX)) {
        val uri = unescapePendingUri(raw.removePrefix(PENDING_SETTINGS_PREFIX))
        if (uri.isBlank()) return null
        return PendingBackupImport.SettingsImport(sourceUri = uri)
    }
    if (raw.startsWith(PENDING_LIBRARY_PREFIX)) {
        val parts = raw.split("\n", limit = PENDING_LIBRARY_FIELD_COUNT)
        if (parts.size < PENDING_LIBRARY_FIELD_COUNT) return null
        val uri = unescapePendingUri(parts[1])
        if (uri.isBlank()) return null
        val totalCount = parts[2].toIntOrNull() ?: return null
        val matchedCount = parts[3].toIntOrNull() ?: return null
        val skippedCount = parts[4].toIntOrNull() ?: return null
        val taggedCount = parts[5].toIntOrNull() ?: return null
        return PendingBackupImport.LibraryImport(
            sourceUri = uri,
            totalCount = totalCount,
            matchedCount = matchedCount,
            skippedCount = skippedCount,
            taggedCount = taggedCount,
        )
    }
    return null
}

internal sealed interface LibraryBackupExportOutcome {
    data class Exported(val count: Int) : LibraryBackupExportOutcome
    data object TooLarge : LibraryBackupExportOutcome
    data object Failed : LibraryBackupExportOutcome
}

internal sealed interface LibraryBackupExportPreflight {
    data object Ready : LibraryBackupExportPreflight
    data object TooLarge : LibraryBackupExportPreflight
    data object Failed : LibraryBackupExportPreflight
}

internal class SettingsBackupControls(
    val libraryBackupEnabled: Boolean,
    val settingsBusy: Boolean = false,
    val libraryBusy: Boolean = false,
    val settingsOperation: SettingsBackupOperation? = null,
    val libraryOperation: SettingsBackupOperation? = null,
    val onExportSettings: () -> Unit,
    val onImportSettings: () -> Unit,
    val onExportLibrary: () -> Unit,
    val onImportLibrary: () -> Unit,
    val pendingImport: PendingBackupImport? = null,
    val importInProgress: Boolean = false,
    val onConfirmPendingImport: () -> Unit = {},
    val onDismissPendingImport: () -> Unit = {},
)

private class SettingsBackupLaunchers(
    val onExportSettings: () -> Unit,
    val onImportSettings: () -> Unit,
    val onImportLibrary: () -> Unit,
)

@Composable
private fun rememberSettingsBackupViewModel(
    repository: AppSettingsRepository,
    mediaRepository: MediaRepository?,
    appContext: Context,
): SettingsBackupViewModel = viewModel(
    key = "settings-backup",
    factory = remember(repository, mediaRepository, appContext) {
        viewModelFactory {
            initializer {
                SettingsBackupViewModel(
                    context = appContext,
                    repository = repository,
                    mediaRepository = mediaRepository,
                )
            }
        }
    },
)

@Composable
private fun rememberSettingsBackupLaunchers(
    backupViewModel: SettingsBackupViewModel,
    libraryExportPickerRequestId: Long?,
): SettingsBackupLaunchers {
    val exportLauncher = rememberLauncherForActivityResult(SettingsBackupCreateDocumentContract) { uri ->
        backupViewModel.onSettingsExportUri(uri)
    }
    val importLauncher = rememberLauncherForActivityResult(AppInitiatedOpenDocumentContract) { uri ->
        backupViewModel.onSettingsImportUri(uri)
    }
    val libraryExportLauncher = rememberLauncherForActivityResult(SettingsBackupCreateDocumentContract) { uri ->
        backupViewModel.onLibraryExportUri(uri)
    }
    val libraryImportLauncher = rememberLauncherForActivityResult(AppInitiatedOpenDocumentContract) { uri ->
        backupViewModel.onLibraryImportUri(uri)
    }
    LaunchedEffect(libraryExportPickerRequestId) {
        val requestId = libraryExportPickerRequestId ?: return@LaunchedEffect
        backupViewModel.consumeLibraryExportPickerRequest(requestId)
        val launched = launchAppInitiatedExternalActivity {
            libraryExportLauncher.launch(LIBRARY_BACKUP_FILE_NAME)
        }
        if (!launched) {
            backupViewModel.onLibraryExportLaunchFailed(requestId)
        }
    }
    return remember(backupViewModel, exportLauncher, importLauncher, libraryImportLauncher) {
        SettingsBackupLaunchers(
            onExportSettings = {
                if (backupViewModel.beginSettingsExport()) {
                    val launched = launchAppInitiatedExternalActivity {
                        exportLauncher.launch(BACKUP_FILE_NAME)
                    }
                    if (!launched) {
                        backupViewModel.onSettingsPickerLaunchFailed()
                    }
                }
            },
            onImportSettings = {
                if (backupViewModel.beginSettingsImport()) {
                    val launched = launchAppInitiatedExternalActivity {
                        importLauncher.launch(arrayOf("*/*"))
                    }
                    if (!launched) {
                        backupViewModel.onSettingsPickerLaunchFailed()
                    }
                }
            },
            onImportLibrary = {
                if (backupViewModel.beginLibraryImport()) {
                    val launched = launchAppInitiatedExternalActivity {
                        libraryImportLauncher.launch(arrayOf("*/*"))
                    }
                    if (!launched) {
                        backupViewModel.onLibraryImportPickerLaunchFailed()
                    }
                }
            },
        )
    }
}

private fun startLibraryBackupExport(
    backupViewModel: SettingsBackupViewModel,
    mediaRepository: MediaRepository?,
) {
    val target = mediaRepository ?: return
    if (!backupViewModel.beginLibraryExport()) return
    backupViewModel.prepareLibraryExport {
        try {
            val entries = target.backup.exportLibraryBackupEntries()
            val payload = LibraryBackup.encode(entries)
            if (isLibraryBackupWithinLimit(payload)) {
                LibraryBackupExportPreflight.Ready
            } else {
                LibraryBackupExportPreflight.TooLarge
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AppLog.w("SettingsBackupSection", "预检媒体库备份载荷失败", error)
            LibraryBackupExportPreflight.Failed
        }
    }
}

@Composable
private fun SettingsBackupEventEffect(
    backupViewModel: SettingsBackupViewModel,
    nextResultEvent: SettingsOperationEvent?,
) {
    LaunchedEffect(nextResultEvent?.id) {
        val event = backupViewModel.state.value.resultEvents.firstOrNull() ?: return@LaunchedEffect
        AppNoticeBus.post(settingsOperationNotice("settings-backup", event))
        backupViewModel.consumeResultEvent(event.id)
    }
}

@Composable
internal fun rememberSettingsBackupControls(
    repository: AppSettingsRepository,
    mediaRepository: MediaRepository?,
): SettingsBackupControls {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val backupViewModel = rememberSettingsBackupViewModel(repository, mediaRepository, appContext)
    val state by backupViewModel.state.collectAsStateWithLifecycle()
    val activity = context.findActivity()
    DisposableEffect(backupViewModel, activity) {
        onDispose {
            if (shouldClearSettingsEventsOnDispose(activity?.isChangingConfigurations)) {
                backupViewModel.clearResultEvents()
            }
        }
    }
    SettingsBackupEventEffect(backupViewModel, state.resultEvents.firstOrNull())
    val launchers = rememberSettingsBackupLaunchers(backupViewModel, state.libraryExportPickerRequestId)
    return SettingsBackupControls(
        libraryBackupEnabled = mediaRepository != null,
        settingsBusy = state.settingsBusy,
        libraryBusy = state.libraryBusy,
        settingsOperation = state.settingsOperation,
        libraryOperation = state.libraryOperation,
        onExportSettings = launchers.onExportSettings,
        onImportSettings = launchers.onImportSettings,
        onExportLibrary = { startLibraryBackupExport(backupViewModel, mediaRepository) },
        onImportLibrary = launchers.onImportLibrary,
        pendingImport = state.pendingImport,
        importInProgress = state.importInProgress,
        onConfirmPendingImport = backupViewModel::confirmPendingImport,
        onDismissPendingImport = backupViewModel::dismissPendingImport,
    )
}

private data class BackupConfirmCopy(
    val title: String,
    val message: String,
    val confirmAction: String,
    val confirmStateDescription: String,
)

@Composable
private fun backupImportConfirmCopy(pending: PendingBackupImport): BackupConfirmCopy = when (pending) {
    is PendingBackupImport.SettingsImport -> BackupConfirmCopy(
        title = stringResource(R.string.settings_backup_confirm_title),
        message = stringResource(R.string.settings_backup_confirm_message),
        confirmAction = stringResource(R.string.settings_backup_confirm_action),
        confirmStateDescription = stringResource(R.string.settings_backup_confirm_action_state_description),
    )
    is PendingBackupImport.LibraryImport -> {
        val summaryLine = pluralStringResource(
            R.plurals.settings_library_backup_confirm_summary_format,
            pending.totalCount,
            pending.totalCount,
            pending.matchedCount,
            pending.skippedCount,
        )
        val tagsLine = if (pending.taggedCount > 0) {
            pluralStringResource(
                R.plurals.settings_library_backup_confirm_tags_format,
                pending.taggedCount,
                pending.taggedCount,
            )
        } else {
            null
        }
        val warningLine = stringResource(R.string.settings_library_backup_confirm_warning)
        BackupConfirmCopy(
            title = stringResource(R.string.settings_library_backup_confirm_title),
            message = listOfNotNull(summaryLine, tagsLine, warningLine).joinToString("\n\n"),
            confirmAction = stringResource(R.string.settings_library_backup_confirm_action),
            confirmStateDescription = pluralStringResource(
                R.plurals.settings_library_backup_confirm_action_state_description,
                pending.matchedCount,
                pending.matchedCount,
            ),
        )
    }
}

@Composable
internal fun BackupImportConfirmDialog(
    pending: PendingBackupImport,
    importInProgress: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val copy = backupImportConfirmCopy(pending)
    val progressActionText = stringResource(R.string.settings_backup_import_in_progress_action)
    val progressStateDescription = stringResource(R.string.settings_backup_import_in_progress_description)
    val cancelText = stringResource(R.string.settings_cancel)
    AppConfirmSheet(
        texts = AppConfirmSheetTexts(
            title = copy.title,
            message = copy.message,
            confirmText = if (importInProgress) progressActionText else copy.confirmAction,
            dismissText = cancelText,
        ),
        onConfirm = { if (!importInProgress) onConfirm() },
        onDismiss = { if (!importInProgress) onDismiss() },
        modifier = Modifier.semantics { paneTitle = copy.title },
        options = AppConfirmSheetOptions(
            destructive = true,
            confirming = importInProgress,
            confirmStateDescription = if (importInProgress) progressStateDescription else copy.confirmStateDescription,
        ),
    )
}

/** 解码失败的用户可见资源：仅保留空文件、超限、非设置备份等必要原因，其余细节统一归并为无效或已损坏。 */
internal fun backupDecodeErrorResourceId(
    errorKind: BackupDecodeError,
    settingsBackup: Boolean,
): Int = when (errorKind) {
    BackupDecodeError.EMPTY -> R.string.settings_backup_error_empty
    BackupDecodeError.FILE_TOO_LARGE -> R.string.settings_backup_error_file_too_large_format
    BackupDecodeError.NOT_SETTINGS_BACKUP -> if (settingsBackup) {
        R.string.settings_backup_error_not_settings
    } else {
        R.string.settings_backup_error_invalid_content
    }
    else -> R.string.settings_backup_error_invalid_content
}

private fun backupErrorMessage(
    context: Context,
    errorKind: BackupDecodeError,
    limitLabel: String,
    settingsBackup: Boolean,
): String {
    val resourceId = backupDecodeErrorResourceId(errorKind, settingsBackup)
    return if (resourceId == R.string.settings_backup_error_file_too_large_format) {
        context.getString(resourceId, limitLabel)
    } else {
        context.getString(resourceId)
    }
}

internal fun settingsBackupErrorMessage(
    context: Context,
    failure: AppSettingsBackup.DecodeResult.Failure,
): String {
    AppLog.w(
        "SettingsBackupSection",
        "设置备份解码失败 kind=${failure.errorKind} field=${failure.fieldName} position=${failure.position} detail=${failure.message}",
    )
    return backupErrorMessage(
        context = context,
        errorKind = failure.errorKind,
        limitLabel = SETTINGS_BACKUP_LIMIT_LABEL,
        settingsBackup = true,
    )
}

internal fun libraryBackupErrorMessage(
    context: Context,
    failure: LibraryBackup.DecodeResult.Failure,
): String {
    AppLog.w(
        "SettingsBackupSection",
        "媒体库备份解码失败 kind=${failure.errorKind} field=${failure.fieldName} position=${failure.position} detail=${failure.message}",
    )
    return backupErrorMessage(
        context = context,
        errorKind = failure.errorKind,
        limitLabel = LIBRARY_BACKUP_LIMIT_LABEL,
        settingsBackup = false,
    )
}

internal fun writeBackupText(context: Context, uri: Uri, text: String) {
    val stream = context.contentResolver.openOutputStream(uri)
        ?: throw IllegalStateException(context.getString(R.string.settings_backup_error_open_file))
    stream.use { output ->
        output.write(text.toByteArray(Charsets.UTF_8))
    }
}

internal fun readBackupText(context: Context, uri: Uri, maxBytes: Int, limitLabel: String): String {
    val stream = context.contentResolver.openInputStream(uri)
        ?: throw IllegalStateException(context.getString(R.string.settings_backup_error_open_file))
    val bytes = stream.use { input ->
        val buffer = ByteArray(8 * 1024)
        val output = ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > maxBytes) {
                throw BackupFileTooLargeException(limitLabel)
            }
            output.write(buffer, 0, read)
        }
        output.toByteArray()
    }
    return bytes.toString(Charsets.UTF_8)
}
