/*
[INPUT]: 依赖 androidx.lifecycle（ViewModel、viewModelScope）、android.content.Context、kotlinx.coroutines（CancellationException、CoroutineDispatcher、Dispatchers、launch、withContext）、flow（MutableStateFlow、StateFlow、asStateFlow、update）、data（MediaRepository、MissingMediaScanResult）、R.string/plurals settings_missing_media_* 资源、util.withAppLocale 与同包 localizedMissingMediaScanMessage、localizedMissingMediaRemovalMessage、missingMediaRequiresSettingsAction
[OUTPUT]: 导出 MissingMediaOperationState（scanning、removing、events）、MissingMediaOperationEvent（ScanFailed/ScanCompleted/RemoveCompleted，RemoveCompleted 带 isFailure 标记）与 SettingsMissingMediaViewModel（startScan、confirmRemove、consumeEvent、clearEvents）
[POS]: ui/settings 的失效媒体扫描与清理状态持有者。扫描与批量移除在 viewModelScope + IO 调度器执行，旋转或重建不取消在途任务且 scanning/removing 经 StateFlow 保留；结果文案经 appContext.withAppLocale() 按当前应用语言读取资源后经一次性事件队列交付页面应用状态并经全局提示总线投递，失败结果带 isFailure = true，事件在提示后消费；权限检查与系统设置跳转仍由页面负责。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.data.MissingMediaScanResult
import com.liyifan.oneframe.util.AppLog
import com.liyifan.oneframe.util.withAppLocale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal sealed interface MissingMediaOperationEvent {
    val id: Long

    data class ScanFailed(
        override val id: Long,
        val message: String,
    ) : MissingMediaOperationEvent

    data class ScanCompleted(
        override val id: Long,
        val result: MissingMediaScanResult,
        val statusMessage: String?,
        val permissionRequired: Boolean,
    ) : MissingMediaOperationEvent

    data class RemoveCompleted(
        override val id: Long,
        val message: String,
        val isFailure: Boolean = false,
    ) : MissingMediaOperationEvent
}

internal data class MissingMediaOperationState(
    val scanning: Boolean = false,
    val removing: Boolean = false,
    val events: List<MissingMediaOperationEvent> = emptyList(),
)

internal class SettingsMissingMediaViewModel(
    context: Context,
    private val mediaRepository: MediaRepository?,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val appContext: Context = context.applicationContext
    private val localizedContext: Context
        get() = appContext.withAppLocale()
    private val _state = MutableStateFlow(MissingMediaOperationState())
    val state: StateFlow<MissingMediaOperationState> = _state.asStateFlow()
    private var nextEventId = 0L

    fun startScan(): Boolean {
        val target = mediaRepository ?: return false
        val current = _state.value
        if (current.scanning || current.removing) return false
        _state.update { it.copy(scanning = true) }
        viewModelScope.launch {
            val result = try {
                withContext(ioDispatcher) { target.findMissingMediaIds() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AppLog.w("SettingsMissingMediaViewModel", "扫描失效媒体失败", error)
                null
            }
            _state.update { it.copy(scanning = false) }
            if (result == null) {
                emitEvent(
                    MissingMediaOperationEvent.ScanFailed(
                        id = nextEventId++,
                        message = localizedContext.getString(R.string.settings_missing_media_scan_failed),
                    ),
                )
            } else if (!result.aborted && result.missingIds.isNotEmpty()) {
                emitEvent(
                    MissingMediaOperationEvent.ScanCompleted(
                        id = nextEventId++,
                        result = result,
                        statusMessage = null,
                        permissionRequired = false,
                    ),
                )
            } else {
                emitEvent(
                    MissingMediaOperationEvent.ScanCompleted(
                        id = nextEventId++,
                        result = result,
                        statusMessage = localizedMissingMediaScanMessage(localizedContext, result),
                        permissionRequired = result.aborted &&
                            missingMediaRequiresSettingsAction(result.abortReason),
                    ),
                )
            }
        }
        return true
    }

    fun confirmRemove(pending: MissingMediaScanResult): Boolean {
        val target = mediaRepository ?: return false
        if (_state.value.removing) return false
        _state.update { it.copy(removing = true) }
        viewModelScope.launch {
            val outcome = try {
                withContext(ioDispatcher) { target.removeMediaByIds(pending.missingIds) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AppLog.w("SettingsMissingMediaViewModel", "扫描失效媒体失败", error)
                null
            }
            _state.update { it.copy(removing = false) }
            val message = if (outcome == null) {
                localizedContext.getString(R.string.settings_missing_media_remove_failed)
            } else {
                localizedMissingMediaRemovalMessage(
                    context = localizedContext,
                    removedCount = outcome.removedCount,
                    missingCount = outcome.missingCount,
                    unknownCount = pending.unknownCount,
                )
            }
            emitEvent(
                MissingMediaOperationEvent.RemoveCompleted(
                    id = nextEventId++,
                    message = message,
                    isFailure = outcome == null,
                ),
            )
        }
        return true
    }

    fun consumeEvent(id: Long) {
        _state.update { current ->
            current.copy(events = current.events.filterNot { it.id == id })
        }
    }

    fun clearEvents() {
        _state.update { it.copy(events = emptyList()) }
    }

    private fun emitEvent(event: MissingMediaOperationEvent) {
        _state.update { it.copy(events = it.events + event) }
    }
}
