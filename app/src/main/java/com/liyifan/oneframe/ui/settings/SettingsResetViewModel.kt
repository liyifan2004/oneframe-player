/*
[INPUT]: 依赖 androidx.lifecycle（ViewModel、viewModelScope）、android.content.Context、kotlinx.coroutines（CancellationException、CoroutineDispatcher、Dispatchers、launch、withContext）、flow（MutableStateFlow、StateFlow、asStateFlow、update）、data.AppSettingsRepository、R.string 的 settings_reset_* 资源、同包 SettingsOperationEvent 与 util（AppLog、withAppLocale）
[OUTPUT]: 导出 SettingsResetState（confirming、resetting、events）与 SettingsResetViewModel（requestReset、confirmReset、dismissDialog、consumeEvent、clearEvents）
[POS]: ui/settings 的恢复默认设置状态持有者。确认弹窗与重置任务在 viewModelScope + IO 调度器执行，旋转或重置应用语言触发的 Activity 重建不取消在途任务且保留 confirming/resetting 与一次性结果事件；结果文案经 applicationContext.withAppLocale() 按当前应用语言读取，失败事件带 isFailure = true，事件由页面经全局提示总线投递后按 id 消费，离开页面非配置变更时清空。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.AppSettingsRepository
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

internal data class SettingsResetState(
    val confirming: Boolean = false,
    val resetting: Boolean = false,
    val events: List<SettingsOperationEvent> = emptyList(),
)

internal class SettingsResetViewModel(
    private val resetSettings: suspend () -> Boolean,
    private val successMessage: () -> String,
    private val failureMessage: () -> String,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    constructor(
        context: Context,
        repository: AppSettingsRepository,
        dispatcher: CoroutineDispatcher = Dispatchers.IO,
    ) : this(
        resetSettings = { repository.resetToDefaults() },
        successMessage = {
            context.applicationContext.withAppLocale().getString(R.string.settings_reset_success)
        },
        failureMessage = {
            context.applicationContext.withAppLocale().getString(R.string.settings_reset_failure)
        },
        ioDispatcher = dispatcher,
    )

    private val _state = MutableStateFlow(SettingsResetState())
    val state: StateFlow<SettingsResetState> = _state.asStateFlow()
    private var nextEventId = 0L

    fun requestReset() {
        val current = _state.value
        if (current.resetting || current.confirming) return
        _state.update { it.copy(confirming = true) }
    }

    fun dismissDialog() {
        val current = _state.value
        if (current.resetting || !current.confirming) return
        _state.update { it.copy(confirming = false) }
    }

    fun confirmReset() {
        val current = _state.value
        if (current.resetting || !current.confirming) return
        _state.update { it.copy(resetting = true) }
        viewModelScope.launch {
            val success = try {
                withContext(ioDispatcher) { resetSettings() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AppLog.w(TAG, "恢复默认设置失败", error)
                false
            }
            _state.update { it.copy(confirming = false, resetting = false) }
            emitEvent(
                message = if (success) successMessage() else failureMessage(),
                isFailure = !success,
            )
        }
    }

    fun consumeEvent(id: Long) {
        _state.update { current ->
            current.copy(events = current.events.filterNot { it.id == id })
        }
    }

    fun clearEvents() {
        _state.update { it.copy(events = emptyList()) }
    }

    private fun emitEvent(message: String, isFailure: Boolean) {
        val event = SettingsOperationEvent(id = nextEventId++, message = message, isFailure = isFailure)
        _state.update { current -> current.copy(events = current.events + event) }
    }

    private companion object {
        const val TAG = "SettingsResetViewModel"
    }
}
