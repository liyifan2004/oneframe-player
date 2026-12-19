/*
[INPUT]: 依赖 androidx.lifecycle（ViewModel、viewModelScope）、android.content.Context/Uri、kotlinx.coroutines（CancellationException、CoroutineDispatcher、Dispatchers、flow.combine、flow.first、launch、withContext）、flow（MutableStateFlow、StateFlow、asStateFlow、update）、domain（AppSettingsBackup、LibraryBackup）、data（AppSettingsRepository、MediaRepository）、R.string/plurals settings_* 资源、util.withAppLocale、同包 PendingBackupImport、encode/decodePendingBackupImport、LibraryBackupExportOutcome、LibraryBackupExportPreflight、SettingsOperationEvent、isLibraryBackupWithinLimit、readBackupText、writeBackupText、backupReadFailureMessage、settingsBackupErrorMessage、libraryBackupErrorMessage、SETTINGS_BACKUP_LIMIT_LABEL、LIBRARY_BACKUP_LIMIT_LABEL 与 util.AppLog
[OUTPUT]: 导出 SettingsBackupOperation（EXPORT/IMPORT）、SettingsBackupUiState（settingsBusy、libraryBusy、settingsOperation、libraryOperation、importInProgress、pendingImport、resultEvents、libraryExportPickerRequestId）与 SettingsBackupViewModel（选择器前忙态、导入导出 IO、确认导入、结果事件队列与清理；结果事件带 isFailure 标记）
[POS]: ui/settings 的设置与媒体库备份状态持有者。全部文件读写与导入确认在 viewModelScope + IO 调度器执行，旋转或页面重建不取消在途任务且 busy 状态与导出/导入操作类型经 StateFlow 保留，供按钮展示对应进行中文案与加载指示；结果消息经 appContext.withAppLocale() 包装的当前应用语言上下文读取资源后写入一次性事件队列（失败事件 isFailure = true），由页面经全局提示总线投递后消费，离开页面时清空队列；待确认导入保存在 ViewModel 状态中避免重建丢失；导出/导入入口各自防重复提交；读取与确认重读失败记录 AppLog 原始异常细节，界面只经 backupReadFailureMessage / settingsBackupErrorMessage / libraryBackupErrorMessage 输出友好文案。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.AppSettingsRepository
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.domain.AppSettingsBackup
import com.liyifan.oneframe.domain.LibraryBackup
import com.liyifan.oneframe.util.AppLog
import com.liyifan.oneframe.util.withAppLocale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class SettingsBackupOperation {
    EXPORT,
    IMPORT,
}

internal data class SettingsBackupUiState(
    val settingsBusy: Boolean = false,
    val libraryBusy: Boolean = false,
    val settingsOperation: SettingsBackupOperation? = null,
    val libraryOperation: SettingsBackupOperation? = null,
    val importInProgress: Boolean = false,
    val pendingImport: PendingBackupImport? = null,
    val resultEvents: List<SettingsOperationEvent> = emptyList(),
    val libraryExportPickerRequestId: Long? = null,
)

internal class SettingsBackupViewModel(
    context: Context,
    private val repository: AppSettingsRepository,
    private val mediaRepository: MediaRepository?,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val appContext: Context = context.applicationContext
    private val localizedContext: Context
        get() = appContext.withAppLocale()
    private val _state = MutableStateFlow(SettingsBackupUiState())
    val state: StateFlow<SettingsBackupUiState> = _state.asStateFlow()
    private var nextEventId = 0L
    private var nextRequestId = 0L

    fun beginSettingsExport(): Boolean {
        val current = _state.value
        if (current.settingsBusy || current.importInProgress || current.pendingImport != null) {
            return false
        }
        _state.update {
            it.copy(settingsBusy = true, settingsOperation = SettingsBackupOperation.EXPORT)
        }
        return true
    }

    fun beginSettingsImport(): Boolean {
        val current = _state.value
        if (current.settingsBusy || current.importInProgress || current.pendingImport != null) {
            return false
        }
        _state.update {
            it.copy(settingsBusy = true, settingsOperation = SettingsBackupOperation.IMPORT)
        }
        return true
    }

    fun onSettingsPickerLaunchFailed() {
        _state.update { it.copy(settingsBusy = false, settingsOperation = null) }
    }

    fun onSettingsExportUri(uri: Uri?) {
        if (uri == null) {
            _state.update { it.copy(settingsBusy = false, settingsOperation = null) }
            return
        }
        viewModelScope.launch {
            val success = try {
                withContext(ioDispatcher) {
                    val payload = AppSettingsBackup.encode(repository.snapshot())
                    writeBackupText(appContext, uri, payload)
                }
                true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AppLog.w("SettingsBackupViewModel", "导出设置备份失败", error)
                false
            }
            _state.update { it.copy(settingsBusy = false, settingsOperation = null) }
            emitResult(
                message = if (success) {
                    localizedContext.getString(R.string.settings_backup_export_success)
                } else {
                    localizedContext.getString(
                        R.string.settings_backup_export_failed_format,
                        localizedContext.getString(R.string.settings_backup_error_write_file),
                    )
                },
                isFailure = !success,
            )
        }
    }

    fun onSettingsImportUri(uri: Uri?) {
        if (uri == null) {
            _state.update { it.copy(settingsBusy = false, settingsOperation = null) }
            return
        }
        viewModelScope.launch {
            val result = try {
                withContext(ioDispatcher) {
                    val raw = readBackupText(
                        appContext,
                        uri,
                        AppSettingsBackup.MAX_BYTES,
                        SETTINGS_BACKUP_LIMIT_LABEL,
                    )
                    Result.success(AppSettingsBackup.decode(raw))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Result.failure(error)
            }
            result.fold(
                onSuccess = { decoded ->
                    when (decoded) {
                        is AppSettingsBackup.DecodeResult.Success -> {
                            val current = _state.value
                            if (current.pendingImport == null && !current.importInProgress) {
                                _state.update {
                                    it.copy(
                                        pendingImport = PendingBackupImport.SettingsImport(
                                            sourceUri = uri.toString(),
                                        ),
                                    )
                                }
                            }
                        }

                        is AppSettingsBackup.DecodeResult.Failure ->
                            emitResult(settingsBackupErrorMessage(localizedContext, decoded), isFailure = true)
                    }
                },
                onFailure = { error ->
                    AppLog.w("SettingsBackupViewModel", "读取设置备份失败 detail=${error.message}", error)
                    emitResult(
                        message = localizedContext.getString(
                            R.string.settings_backup_import_failed_format,
                            backupReadFailureMessage(localizedContext, error),
                        ),
                        isFailure = true,
                    )
                },
            )
            _state.update { it.copy(settingsBusy = false, settingsOperation = null) }
        }
    }

    fun beginLibraryExport(): Boolean {
        val current = _state.value
        if (current.libraryBusy || current.importInProgress || current.pendingImport != null) {
            return false
        }
        _state.update {
            it.copy(libraryBusy = true, libraryOperation = SettingsBackupOperation.EXPORT)
        }
        return true
    }

    fun prepareLibraryExport(preflight: suspend () -> LibraryBackupExportPreflight) {
        viewModelScope.launch {
            val result = withContext(ioDispatcher) {
                try {
                    preflight()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    AppLog.w("SettingsBackupViewModel", "预检媒体库备份载荷失败", error)
                    LibraryBackupExportPreflight.Failed
                }
            }
            when (result) {
                LibraryBackupExportPreflight.Ready -> {
                    val requestId = ++nextRequestId
                    _state.update { it.copy(libraryExportPickerRequestId = requestId) }
                }

                LibraryBackupExportPreflight.TooLarge -> {
                    _state.update { it.copy(libraryBusy = false, libraryOperation = null) }
                    emitResult(localizedContext.getString(R.string.settings_library_backup_export_too_large), isFailure = true)
                }

                LibraryBackupExportPreflight.Failed -> {
                    _state.update { it.copy(libraryBusy = false, libraryOperation = null) }
                    emitResult(
                        message = localizedContext.getString(
                            R.string.settings_backup_export_failed_format,
                            localizedContext.getString(R.string.settings_backup_error_build_export),
                        ),
                        isFailure = true,
                    )
                }
            }
        }
    }

    fun consumeLibraryExportPickerRequest(requestId: Long) {
        _state.update { current ->
            if (current.libraryExportPickerRequestId == requestId) {
                current.copy(libraryExportPickerRequestId = null)
            } else {
                current
            }
        }
    }

    fun onLibraryExportLaunchFailed(requestId: Long?) {
        if (requestId != null) {
            consumeLibraryExportPickerRequest(requestId)
        }
        _state.update { it.copy(libraryBusy = false, libraryOperation = null) }
        emitResult(
            message = localizedContext.getString(
                R.string.settings_backup_export_failed_format,
                localizedContext.getString(R.string.settings_backup_error_build_export),
            ),
            isFailure = true,
        )
    }

    fun onLibraryExportUri(uri: Uri?) {
        val target = mediaRepository
        if (uri == null || target == null) {
            _state.update { it.copy(libraryBusy = false, libraryOperation = null) }
            return
        }
        viewModelScope.launch {
            val outcome = withContext(ioDispatcher) {
                try {
                    val entries = target.backup.exportLibraryBackupEntries()
                    val payload = LibraryBackup.encode(entries)
                    if (!isLibraryBackupWithinLimit(payload)) {
                        runCatching { appContext.contentResolver.delete(uri, null, null) }
                        LibraryBackupExportOutcome.TooLarge
                    } else {
                        writeBackupText(appContext, uri, payload)
                        LibraryBackupExportOutcome.Exported(entries.size)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    AppLog.w("SettingsBackupViewModel", "导出媒体库备份失败", error)
                    LibraryBackupExportOutcome.Failed
                }
            }
            _state.update { it.copy(libraryBusy = false, libraryOperation = null) }
            emitResult(
                message = when (outcome) {
                    is LibraryBackupExportOutcome.Exported -> localizedContext.resources.getQuantityString(
                        R.plurals.settings_library_backup_export_success_format,
                        outcome.count,
                        outcome.count,
                    )

                    LibraryBackupExportOutcome.TooLarge -> localizedContext.getString(
                        R.string.settings_library_backup_export_too_large,
                    )

                    LibraryBackupExportOutcome.Failed -> localizedContext.getString(
                        R.string.settings_backup_export_failed_format,
                        localizedContext.getString(R.string.settings_backup_error_write_file),
                    )
                },
                isFailure = outcome !is LibraryBackupExportOutcome.Exported,
            )
        }
    }

    fun beginLibraryImport(): Boolean {
        val current = _state.value
        if (current.libraryBusy || current.importInProgress || current.pendingImport != null) {
            return false
        }
        if (mediaRepository == null) return false
        _state.update {
            it.copy(libraryBusy = true, libraryOperation = SettingsBackupOperation.IMPORT)
        }
        return true
    }

    fun onLibraryImportPickerLaunchFailed() {
        _state.update { it.copy(libraryBusy = false, libraryOperation = null) }
    }

    fun onLibraryImportUri(uri: Uri?) {
        val target = mediaRepository
        if (uri == null || target == null) {
            _state.update { it.copy(libraryBusy = false, libraryOperation = null) }
            return
        }
        viewModelScope.launch {
            val decoded = try {
                withContext(ioDispatcher) {
                    val raw = readBackupText(
                        appContext,
                        uri,
                        LibraryBackup.MAX_BYTES,
                        LIBRARY_BACKUP_LIMIT_LABEL,
                    )
                    Result.success(LibraryBackup.decode(raw))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Result.failure(error)
            }
            decoded.fold(
                onSuccess = { result ->
                    when (result) {
                        is LibraryBackup.DecodeResult.Success -> {
                            val current = _state.value
                            if (current.pendingImport == null && !current.importInProgress) {
                                val preview = try {
                                    withContext(ioDispatcher) {
                                        val existingUris = combine(
                                            target.observeAllItems(),
                                            target.observeHiddenItems(),
                                        ) { visible, hidden ->
                                            HashSet<String>(visible.size + hidden.size).apply {
                                                visible.forEach { item -> add(item.uri) }
                                                hidden.forEach { item -> add(item.uri) }
                                            }
                                        }.first()
                                        val plan = LibraryBackup.mergeIntoExisting(
                                            result.entries,
                                            existingUris,
                                        )
                                        PendingBackupImport.LibraryImport(
                                            sourceUri = uri.toString(),
                                            totalCount = result.entries.size,
                                            matchedCount = plan.stats.updated,
                                            skippedCount = plan.stats.skipped,
                                            taggedCount = result.entries.count { entry ->
                                                entry.tags.isNotEmpty()
                                            },
                                        )
                                    }
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (error: Exception) {
                                    AppLog.w("SettingsBackupViewModel", "读取媒体库备份失败", error)
                                    emitResult(
                                        message = localizedContext.getString(
                                            R.string.settings_backup_import_failed_format,
                                            localizedContext.getString(R.string.settings_backup_error_read_file),
                                        ),
                                        isFailure = true,
                                    )
                                    null
                                }
                                if (preview != null) {
                                    _state.update { it.copy(pendingImport = preview) }
                                }
                            }
                        }

                        is LibraryBackup.DecodeResult.Failure ->
                            emitResult(libraryBackupErrorMessage(localizedContext, result), isFailure = true)
                    }
                },
                onFailure = { error ->
                    AppLog.w("SettingsBackupViewModel", "读取媒体库备份失败 detail=${error.message}", error)
                    emitResult(
                        message = localizedContext.getString(
                            R.string.settings_backup_import_failed_format,
                            backupReadFailureMessage(localizedContext, error),
                        ),
                        isFailure = true,
                    )
                },
            )
            _state.update { it.copy(libraryBusy = false, libraryOperation = null) }
        }
    }

    fun confirmPendingImport() {
        val pending = _state.value.pendingImport ?: return
        if (_state.value.importInProgress) return
        _state.update { it.copy(importInProgress = true) }
        viewModelScope.launch {
            when (pending) {
                is PendingBackupImport.SettingsImport -> confirmSettingsImport(pending)
                is PendingBackupImport.LibraryImport -> confirmLibraryImport(pending)
            }
        }
    }

    private suspend fun confirmSettingsImport(pending: PendingBackupImport.SettingsImport) {
        val decodedResult = try {
            withContext(ioDispatcher) {
                val raw = readBackupText(
                    appContext,
                    Uri.parse(pending.sourceUri),
                    AppSettingsBackup.MAX_BYTES,
                    SETTINGS_BACKUP_LIMIT_LABEL,
                )
                Result.success(AppSettingsBackup.decode(raw))
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
        val failureMessage = if (decodedResult.isFailure) {
            val readError = decodedResult.exceptionOrNull() ?: IllegalStateException()
            AppLog.w("SettingsBackupViewModel", "确认设置备份时读取失败 detail=${readError.message}", readError)
            localizedContext.getString(
                R.string.settings_backup_import_failed_format,
                backupReadFailureMessage(localizedContext, readError),
            )
        } else {
            when (val decoded = decodedResult.getOrThrow()) {
                is AppSettingsBackup.DecodeResult.Success -> try {
                    repository.applyBackup(decoded.settings)
                    null
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    AppLog.w("SettingsBackupViewModel", "应用设置备份失败", error)
                    localizedContext.getString(
                        R.string.settings_backup_import_failed_format,
                        localizedContext.getString(R.string.settings_backup_error_write_file),
                    )
                }

                is AppSettingsBackup.DecodeResult.Failure ->
                    settingsBackupErrorMessage(localizedContext, decoded)
            }
        }
        _state.update { it.copy(pendingImport = null, importInProgress = false) }
        emitResult(
            message = failureMessage ?: localizedContext.getString(R.string.settings_backup_import_success),
            isFailure = failureMessage != null,
        )
    }

    private suspend fun confirmLibraryImport(pending: PendingBackupImport.LibraryImport) {
        val target = mediaRepository
        if (target == null) {
            _state.update { it.copy(pendingImport = null, importInProgress = false) }
            emitResult(
                message = localizedContext.getString(
                    R.string.settings_backup_import_failed_format,
                    localizedContext.getString(R.string.settings_library_backup_error_write_library),
                ),
                isFailure = true,
            )
            return
        }
        val decodedResult = try {
            withContext(ioDispatcher) {
                val raw = readBackupText(
                    appContext,
                    Uri.parse(pending.sourceUri),
                    LibraryBackup.MAX_BYTES,
                    LIBRARY_BACKUP_LIMIT_LABEL,
                )
                Result.success(LibraryBackup.decode(raw))
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
        if (decodedResult.isFailure) {
            val readError = decodedResult.exceptionOrNull() ?: IllegalStateException()
            AppLog.w("SettingsBackupViewModel", "确认媒体库备份时读取失败 detail=${readError.message}", readError)
            _state.update { it.copy(pendingImport = null, importInProgress = false) }
            emitResult(
                message = localizedContext.getString(
                    R.string.settings_backup_import_failed_format,
                    backupReadFailureMessage(localizedContext, readError),
                ),
                isFailure = true,
            )
            return
        }
        when (val decoded = decodedResult.getOrThrow()) {
            is LibraryBackup.DecodeResult.Failure -> {
                _state.update { it.copy(pendingImport = null, importInProgress = false) }
                emitResult(libraryBackupErrorMessage(localizedContext, decoded), isFailure = true)
            }

            is LibraryBackup.DecodeResult.Success -> {
                val imported = try {
                    withContext(ioDispatcher) {
                        Result.success(target.backup.importLibraryBackup(decoded.entries))
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Result.failure(error)
                }
                _state.update { it.copy(pendingImport = null, importInProgress = false) }
                imported.fold(
                    onSuccess = { stats ->
                        val tagSummary = buildString {
                            if (stats.tagsAdded > 0) {
                                append(
                                    localizedContext.resources.getQuantityString(
                                        R.plurals.settings_library_backup_tags_added_format,
                                        stats.tagsAdded,
                                        stats.tagsAdded,
                                    ),
                                )
                            }
                            if (stats.tagFailures > 0) {
                                append(
                                    localizedContext.resources.getQuantityString(
                                        R.plurals.settings_library_backup_tags_failed_format,
                                        stats.tagFailures,
                                        stats.tagFailures,
                                    ),
                                )
                            }
                            if (stats.skipped > 0) {
                                append(
                                    localizedContext.getString(
                                        R.string.settings_library_backup_skipped_hint,
                                    ),
                                )
                            }
                        }
                        emitResult(
                            localizedContext.getString(
                                R.string.settings_library_backup_import_success_format,
                                stats.updated,
                                stats.skipped,
                                tagSummary,
                            ),
                        )
                    },
                    onFailure = {
                        emitResult(
                            message = localizedContext.getString(
                                R.string.settings_backup_import_failed_format,
                                localizedContext.getString(
                                    R.string.settings_library_backup_error_write_library,
                                ),
                            ),
                            isFailure = true,
                        )
                    },
                )
            }
        }
    }

    fun dismissPendingImport() {
        if (!_state.value.importInProgress) {
            _state.update { it.copy(pendingImport = null) }
        }
    }

    fun consumeResultEvent(id: Long) {
        _state.update { current ->
            current.copy(resultEvents = current.resultEvents.filterNot { it.id == id })
        }
    }

    fun clearResultEvents() {
        _state.update { it.copy(resultEvents = emptyList()) }
    }

    private fun emitResult(message: String, isFailure: Boolean = false) {
        val event = SettingsOperationEvent(id = nextEventId++, message = message, isFailure = isFailure)
        _state.update { it.copy(resultEvents = it.resultEvents + event) }
    }
}
