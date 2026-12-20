/*
[INPUT]: 依赖 androidx.lifecycle（ViewModel、ViewModelProvider、viewModelScope、viewModelFactory）、kotlinx.coroutines（Channel、Job、flow）、R.string 的 hidden_unhide_failed 与 hidden_unhide_all_failed 字符串资源、ui.components（AppUiMessage、launchUiAction）、data（MediaItemEntity、MediaRepository）与 util.AppLog
[OUTPUT]: 导出 HiddenMediaUiState、HiddenMediaMessage（资源 ID、参数与复数数量）与 HiddenMediaMessage.toUiMessage() 统一消息薄映射（不含撤销动作）、HiddenMediaError（LoadFailed）以及 HiddenMediaViewModel（加载/重试、单条取消隐藏与全部恢复的防重复提交、经数据层可逆方法写入并仅在失败时发出页内失败消息）
[POS]: ui/hidden 的状态持有者。HiddenMediaRoute 通过 factory 注入 MediaRepository 并收集状态与消息；单条取消隐藏调 repository.setHiddenReversible，全部恢复调 repository.setHiddenBatchReversible，成功提示与撤销由数据层撤销基座经全局 AppNoticeHost 发出，页面仅在返回 false / 0 或异常时发出不可撤销失败消息；全部写库动作经共享 launchUiAction 统一取消重抛、AppLog 失败记录、忙碌态与 finally 清理；消息经 Channel 一次性交付，页面经 toUiMessage 薄映射解析后投递全局提示通道。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.hidden

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.ui.components.AppUiMessage
import com.liyifan.oneframe.ui.components.launchUiAction
import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update

/** 隐藏媒体页加载失败分类；文案由页面按当前语言资源渲染。 */
enum class HiddenMediaError {
    LOAD_FAILED,
}

/** 隐藏媒体页一次性提示消息；参数由页面按当前语言资源解析，仅承载不可撤销的失败提示。 */
data class HiddenMediaMessage(
    val resId: Int,
    val args: List<Any> = emptyList(),
    val quantity: Int? = null,
)

/** 隐藏媒体消息到统一一次性消息模型的薄映射：保留资源参数与复数数量，不携带撤销动作。 */
internal fun HiddenMediaMessage.toUiMessage(): AppUiMessage = AppUiMessage(
    resId = resId,
    args = args,
    quantity = quantity,
)

data class HiddenMediaUiState(
    val isLoading: Boolean = true,
    val items: List<MediaItemEntity> = emptyList(),
    val error: HiddenMediaError? = null,
    val busyIds: Set<Long> = emptySet(),
    val busyAll: Boolean = false,
) {
    val operationBusy: Boolean
        get() = busyAll || busyIds.isNotEmpty()
}

class HiddenMediaViewModel(
    private val repository: MediaRepository?,
) : ViewModel() {
    private val _uiState = MutableStateFlow(HiddenMediaUiState())
    val uiState: StateFlow<HiddenMediaUiState> = _uiState.asStateFlow()

    private val _messages = Channel<HiddenMediaMessage>(Channel.BUFFERED)
    val messages: Flow<HiddenMediaMessage> = _messages.receiveAsFlow()

    private var observeJob: Job? = null

    init {
        startObserving()
    }

    /** 重新订阅隐藏媒体流；恢复加载态并清除错误。 */
    fun retryLoad() {
        if (observeJob?.isActive == true) return
        _uiState.update { it.copy(isLoading = true, error = null) }
        startObserving()
    }

    /** 取消隐藏单条媒体；同一媒体在途或批量恢复中时忽略重复点击，成功提示与撤销由数据层基座发出，失败发出页内失败消息。 */
    fun unhide(item: MediaItemEntity) {
        val current = _uiState.value
        if (current.operationBusy || item.id in current.busyIds) return
        _uiState.update { it.copy(busyIds = it.busyIds + item.id) }
        viewModelScope.launchUiAction(
            tag = "Hidden",
            action = "unhide",
            detail = { "mediaId=${item.id}" },
            onSuccess = { unhidden ->
                if (!unhidden) {
                    postMessage(HiddenMediaMessage(R.string.hidden_unhide_failed))
                }
            },
            onFailure = { postMessage(HiddenMediaMessage(R.string.hidden_unhide_failed)) },
            onFinally = { _uiState.update { it.copy(busyIds = it.busyIds - item.id) } },
        ) {
            repository?.setHiddenReversible(item.id, hidden = false) ?: false
        }
    }

    /** 恢复全部隐藏媒体；成功与无变化提示由数据层基座发出，返回 0 或异常时发出页内失败消息。 */
    fun unhideAll() {
        val current = _uiState.value
        if (current.operationBusy) return
        val ids = current.items.map { it.id }
        if (ids.isEmpty()) return
        _uiState.update { it.copy(busyAll = true) }
        viewModelScope.launchUiAction(
            tag = "Hidden",
            action = "unhideAll",
            detail = { "count=${ids.size}" },
            onSuccess = { affected ->
                if (affected <= 0) {
                    postMessage(HiddenMediaMessage(R.string.hidden_unhide_all_failed))
                }
            },
            onFailure = { postMessage(HiddenMediaMessage(R.string.hidden_unhide_all_failed)) },
            onFinally = { _uiState.update { it.copy(busyAll = false) } },
        ) {
            repository?.setHiddenBatchReversible(ids, hidden = false) ?: 0
        }
    }

    private fun startObserving() {
        val repo = repository
        if (repo == null) {
            _uiState.update {
                it.copy(isLoading = false, error = HiddenMediaError.LOAD_FAILED)
            }
            return
        }
        observeJob = viewModelScope.launchUiAction(
            tag = "Hidden",
            action = "observeHiddenItems",
            onFailure = {
                _uiState.update { state ->
                    state.copy(isLoading = false, error = HiddenMediaError.LOAD_FAILED)
                }
            },
        ) {
            repo.observeHiddenItems().collect { items ->
                _uiState.update { state ->
                    state.copy(isLoading = false, items = items, error = null)
                }
            }
        }
    }

    private fun postMessage(message: HiddenMediaMessage) {
        if (_messages.trySend(message).isFailure) {
            AppLog.w("Hidden", "messageDropped: $message")
        }
    }

    companion object {
        fun factory(repository: MediaRepository?): ViewModelProvider.Factory = viewModelFactory {
            initializer { HiddenMediaViewModel(repository) }
        }
    }
}
