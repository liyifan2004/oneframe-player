/*
[INPUT]: 依赖 androidx.lifecycle（ViewModel、viewModelScope）、android.content.Context、kotlinx.coroutines（CancellationException、CoroutineDispatcher、Dispatchers、launch、withContext）、flow（MutableStateFlow、StateFlow、asStateFlow、update）、data（MediaRemovalResult、MediaRepository）、data.undo.UndoRepository、R.string/R.plurals settings_missing_media_* 资源、util.withAppLocale 与同包 localizedMissingMediaScanMessage、localizedMissingMediaRemovalMessage、missingMediaRequiresSettingsAction
[OUTPUT]: 导出 MissingMediaOperationState（scanning、removing、pendingMissing、statusMessage、permissionRequired、events）、MissingMediaOperationEvent（ScanFailed/RemoveCompleted，RemoveCompleted 带 isFailure 标记）与 SettingsMissingMediaViewModel（startScan、removeMissing、clearScanOutcome、consumeEvent、clearEvents）
[POS]: ui/settings 的失效媒体扫描与清理状态持有者。扫描仍为只读并在 viewModelScope + IO 调度器执行，旋转或重建不取消在途任务；扫描结果写入状态流（待清理的缺失 id/计数与本地化状态行）；点击清理直接调用 MediaRepository.removeMediaByIdsUndoable 在单撤销事务内移除并可真正恢复，成功时由撤销仓库投递带撤销提示，若无条目被移除或失败则发出 RemoveCompleted 事件（失败 isFailure = true 并保留待清理结果可重试），文案经 appContext.withAppLocale() 按当前应用语言读取，事件由页面经全局提示总线投递后按 id 消费；权限检查与系统设置跳转仍由页面负责。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaRemovalResult
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.data.MissingMediaScanResult
import com.liyifan.oneframe.data.undo.UndoRepository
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

    data class RemoveCompleted(
        override val id: Long,
        val message: String,
        val isFailure: Boolean = false,
    ) : MissingMediaOperationEvent
}

internal data class MissingMediaOperationState(
    val scanning: Boolean = false,
    val removing: Boolean = false,
    val pendingMissing: MissingMediaScanResult? = null,
    val statusMessage: String? = null,
    val permissionRequired: Boolean = false,
    val events: List<MissingMediaOperationEvent> = emptyList(),
)

internal class SettingsMissingMediaViewModel(
    context: Context,
    private val mediaRepository: MediaRepository?,
    private val undoRepositoryProvider: () -> UndoRepository?,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val appContext: Context = context.applicationContext
    private val localizedContext: Context
        get() = appContext.withAppLocale()
    private val _state = MutableStateFlow(MissingMediaOperationState())
    val state: StateFlow<MissingMediaOperationState> = _state.asStateFlow()
    private var nextEventId = 0L

    /** 只读扫描失效媒体并更新状态行；发现失效条目时保留待清理结果供页面展示清理入口。 */
    fun startScan(): Boolean {
        val target = mediaRepository ?: return false
        val current = _state.value
        if (current.scanning || current.removing) return false
        _state.update {
            it.copy(
                scanning = true,
                pendingMissing = null,
                statusMessage = null,
                permissionRequired = false,
            )
        }
        viewModelScope.launch {
            val result = try {
                withContext(ioDispatcher) { target.findMissingMediaIds() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AppLog.w(TAG, "扫描失效媒体失败", error)
                null
            }
            if (result == null) {
                val event = MissingMediaOperationEvent.ScanFailed(
                    id = nextEventId++,
                    message = localizedContext.getString(R.string.settings_missing_media_scan_failed),
                )
                _state.update { it.copy(scanning = false, events = it.events + event) }
            } else {
                applyScanResult(result)
            }
        }
        return true
    }

    /** 直接清理上次扫描发现的失效媒体并写入可撤销日志；成功时由撤销仓库投递带撤销提示。 */
    fun removeMissing(): Boolean {
        val target = mediaRepository ?: return false
        val current = _state.value
        val pending = current.pendingMissing ?: return false
        if (current.removing || current.scanning) return false
        _state.update { it.copy(removing = true) }
        viewModelScope.launch {
            val summary = removalSummary(pending.missingIds.size)
            val outcome = performRemoval(target, pending, summary)
            completeRemoval(outcome, pending)
        }
        return true
    }

    /** 权限变化返回前台时清除上一次扫描遗留的状态行、权限标记与待清理结果。 */
    fun clearScanOutcome() {
        _state.update { it.copy(pendingMissing = null, statusMessage = null, permissionRequired = false) }
    }

    fun consumeEvent(id: Long) {
        _state.update { current ->
            current.copy(events = current.events.filterNot { it.id == id })
        }
    }

    fun clearEvents() {
        _state.update { it.copy(events = emptyList()) }
    }

    private fun applyScanResult(result: MissingMediaScanResult) {
        val hasPending = !result.aborted && result.missingIds.isNotEmpty()
        _state.update {
            it.copy(
                scanning = false,
                pendingMissing = if (hasPending) result else null,
                statusMessage = localizedMissingMediaScanMessage(localizedContext, result),
                permissionRequired = !hasPending &&
                    result.aborted &&
                    missingMediaRequiresSettingsAction(result.abortReason),
            )
        }
    }

    private suspend fun performRemoval(
        target: MediaRepository,
        pending: MissingMediaScanResult,
        summary: String,
    ): MediaRemovalResult? = try {
        withContext(ioDispatcher) {
            val undoRepository = undoRepositoryProvider()
                ?: error("缺少撤销仓库，无法执行可撤销清理")
            target.removeMediaByIdsUndoable(undoRepository, pending.missingIds, summary)
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        AppLog.w(TAG, "清理失效媒体失败", error)
        null
    }

    private fun completeRemoval(outcome: MediaRemovalResult?, pending: MissingMediaScanResult) {
        if (outcome != null && outcome.removedCount > 0) {
            _state.update {
                it.copy(removing = false, pendingMissing = null, statusMessage = null, permissionRequired = false)
            }
            return
        }
        if (outcome == null) {
            val event = MissingMediaOperationEvent.RemoveCompleted(
                id = nextEventId++,
                message = localizedContext.getString(R.string.settings_missing_media_remove_failed),
                isFailure = true,
            )
            _state.update { it.copy(removing = false, events = it.events + event) }
            return
        }
        val event = MissingMediaOperationEvent.RemoveCompleted(
            id = nextEventId++,
            message = localizedMissingMediaRemovalMessage(
                context = localizedContext,
                removedCount = outcome.removedCount,
                missingCount = outcome.missingCount,
                unknownCount = pending.unknownCount,
            ),
            isFailure = false,
        )
        _state.update {
            it.copy(
                removing = false,
                pendingMissing = null,
                statusMessage = null,
                permissionRequired = false,
                events = it.events + event,
            )
        }
    }

    private fun removalSummary(count: Int): String = localizedContext.resources.getQuantityString(
        R.plurals.settings_missing_media_removed_format,
        count,
        count,
    )

    private companion object {
        const val TAG = "SettingsMissingMediaViewModel"
    }
}
