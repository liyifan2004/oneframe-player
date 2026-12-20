/*
[INPUT]: 依赖 androidx.lifecycle.ViewModel、ViewModelProvider、viewModelScope、viewmodel.initializer、viewModelFactory、kotlinx.coroutines（Job、flow 操作符 collect/combine/stateIn）；依赖 data.MediaRepository、TagMergeResult；依赖 domain（TagPolicy、TagSummary）；依赖 ui.components（UiActionResult、launchUiAction、runUiAction）；依赖同包 TagsError、TagsMessage 与扩展映射 toTagsError
[OUTPUT]: 导出 TagsLoadStatus（LOADING/READY/ERROR）、TagsUiState（全部标签、searchQuery、loadStatus 与派生 visibleTags/isSearchActive）与 TagsViewModel（观察标签摘要、按名称搜索过滤标签、加载失败转 ERROR 并支持 retryLoad 重订阅、创建/重命名/删除/合并标签、busy 防重复提交状态与 TagsMessage 消息流）与 factory
[POS]: ui/tags 的状态持有者。只通过 MediaRepository.tags 读写标签，不直接接触 DAO；将标签摘要流与搜索词合并为 TagsUiState，上层观察流经 launchUiAction 记录失败日志、转为 ERROR 并可重订阅；过滤经 TagPolicy.filterSummaries 保持自然序；创建、重命名、删除与合并统一经 launchExclusive 单飞闸门（busy 状态闸门）执行，协程结束或取消时在 finally 释放 busy；创建与重命名先经 TagPolicy 同步校验并以 TagsError 回调，重名与缺失映射为错误枚举，写库经 runUiAction 统一取消重抛与 AppLog 失败记录；删除经 repository.tags.deleteTagReversible，成功不再发页面消息（全局提示与撤销由 data.undo 基座承担），标签不存在发 TagsMessage.NotFound，写库异常发 TagsMessage.DeleteFailed；合并先经 TagPolicy.validateMerge 校验同 id 与存在性并同步回调返回 TagsError，再经 repository.tags.mergeTagsReversible，成功不发页面消息，参数缺失回调 TagsError，TagMergeResult.Failure 与写库异常只经回调返回 MERGE_FAILED（合并弹窗内联显示）；写库异常经共享执行器记录并转发，页面消息写入单次 TagsMessage 消息流供 TagsRoute 经全局提示通道投递。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.tags

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.data.TagMergeResult
import com.liyifan.oneframe.domain.TagPolicy
import com.liyifan.oneframe.domain.TagSummary
import com.liyifan.oneframe.ui.components.launchUiAction
import com.liyifan.oneframe.ui.components.runUiAction
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** 标签摘要流加载阶段：首次观察前为 LOADING，观察失败为 ERROR 并可由页面重试。 */
enum class TagsLoadStatus {
    LOADING,
    READY,
    ERROR,
}

/** 标签管理页状态：全部标签、搜索词、加载阶段与经 TagPolicy 过滤的展示标签。 */
data class TagsUiState(
    val tags: List<TagSummary> = emptyList(),
    val searchQuery: String = "",
    val loadStatus: TagsLoadStatus = TagsLoadStatus.LOADING,
) {
    /** 按名称过滤后的标签，保持既有自然序；空白查询返回全部。 */
    val visibleTags: List<TagSummary> = TagPolicy.filterSummaries(tags, searchQuery)

    /** 查询去除空白后非空即处于搜索态。 */
    val isSearchActive: Boolean
        get() = TagPolicy.normalizeName(searchQuery).isNotEmpty()

    val isLoading: Boolean
        get() = loadStatus == TagsLoadStatus.LOADING

    val hasError: Boolean
        get() = loadStatus == TagsLoadStatus.ERROR
}

class TagsViewModel(
    private val repository: MediaRepository,
) : ViewModel() {
    private val _busy = MutableStateFlow(false)
    private val _tags = MutableStateFlow<List<TagSummary>>(emptyList())
    private val loadStatus = MutableStateFlow(TagsLoadStatus.LOADING)
    private var observeJob: Job? = null
    private val _message = MutableStateFlow<TagsMessage?>(null)
    private val searchQuery = MutableStateFlow("")

    init {
        startObservingTags()
    }

    private fun startObservingTags() {
        observeJob?.cancel()
        loadStatus.value = TagsLoadStatus.LOADING
        observeJob = viewModelScope.launchUiAction(
            tag = "Tags",
            action = "observeSummaries",
            onFailure = { loadStatus.value = TagsLoadStatus.ERROR },
        ) {
            repository.tags.observeSummaries().collect { summaries ->
                _tags.value = summaries
                loadStatus.value = TagsLoadStatus.READY
            }
        }
    }

    /** 重新订阅标签摘要流；加载失败后由页面重试调用。 */
    fun retryLoad() {
        if (observeJob?.isActive == true) return
        startObservingTags()
    }

    val tags: StateFlow<List<TagSummary>> = _tags.asStateFlow()

    /** 标签列表、搜索词与加载阶段合并后的页面状态；新增/重命名/删除/合并后过滤结果随标签流自动更新。 */
    val uiState: StateFlow<TagsUiState> = combine(
        _tags,
        searchQuery,
        loadStatus,
    ) { summaries, query, status ->
        TagsUiState(tags = summaries, searchQuery = query, loadStatus = status)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = TagsUiState(),
    )

    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    /** 单次操作结果消息，由 TagsRoute 按当前语言渲染并投递全局提示通道后调用 consumeMessage 清空。 */
    val message: StateFlow<TagsMessage?> = _message.asStateFlow()

    /** 更新标签搜索词；空白查询等价于不过滤。 */
    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    /** 清空标签搜索词并恢复全部标签展示。 */
    fun clearSearch() {
        searchQuery.value = ""
    }

    /** 以单飞 busy 闸门执行写操作；无论正常结束、异常还是协程取消都在 finally 释放 busy。 */
    private fun launchExclusive(block: suspend () -> Unit): Boolean {
        val job = viewModelScope.launchUiAction(
            tag = "Tags",
            action = "exclusiveAction",
            busy = _busy,
            onFinally = { _busy.value = false },
        ) {
            block()
        }
        return job != null
    }

    fun createTag(rawName: String, onResult: (TagsError?) -> Unit) {
        val validation = TagPolicy.validateName(rawName)
        if (validation != null) {
            onResult(validation.toTagsError())
            return
        }
        launchExclusive {
            val outcome = runUiAction(
                tag = "Tags",
                action = "createTag",
            ) {
                repository.tags.createTag(rawName).toTagsError()
            }
            val error = if (outcome.isSuccess) outcome.value else TagsError.CREATE_FAILED
            onResult(error)
        }
    }

    fun renameTag(tagId: Long, rawName: String, onResult: (TagsError?) -> Unit) {
        val validation = TagPolicy.validateName(rawName)
        if (validation != null) {
            onResult(validation.toTagsError())
            return
        }
        launchExclusive {
            val outcome = runUiAction(
                tag = "Tags",
                action = "renameTag",
                detail = { "tagId=$tagId" },
            ) {
                repository.tags.renameTag(tagId, rawName).toTagsError()
            }
            val error = if (outcome.isSuccess) outcome.value else TagsError.RENAME_FAILED
            onResult(error)
        }
    }

    /** 直接删除标签：成功不发页面消息（撤销提示由 data.undo 基座发出），标签不存在或写库失败发不可撤销消息。 */
    fun deleteTag(tagId: Long) {
        launchExclusive {
            val outcome = runUiAction(
                tag = "Tags",
                action = "deleteTag",
                detail = { "tagId=$tagId" },
            ) {
                repository.tags.deleteTagReversible(tagId)
            }
            if (outcome.isSuccess) {
                if (!outcome.value) {
                    _message.value = TagsMessage.NotFound
                }
            } else {
                _message.value = TagsMessage.DeleteFailed
            }
        }
    }

    /**
     * 将来源标签合并到目标标签：先经 TagPolicy.validateMerge 校验同 id 与存在性并同步回调错误，
     * 再调用 repository.tags.mergeTagsReversible；成功不发页面消息，合并失败或写库异常只经回调返回 MERGE_FAILED 由合并弹窗内联展示。
     */
    fun mergeTags(
        sourceId: Long,
        targetId: Long,
        onResult: (TagsError?) -> Unit,
    ) {
        val validation = TagPolicy.validateMerge(sourceId, targetId, tags.value)
        if (validation != null) {
            onResult(validation.toTagsError())
            return
        }
        launchExclusive {
            val outcome = runUiAction(
                tag = "Tags",
                action = "mergeTags",
                detail = { "sourceId=$sourceId targetId=$targetId" },
            ) {
                repository.tags.mergeTagsReversible(sourceId, targetId)
            }
            if (outcome.isSuccess) {
                when (outcome.value) {
                    is TagMergeResult.Success -> onResult(null)
                    TagMergeResult.SameTag -> onResult(TagsError.MERGE_SAME_TAG)
                    TagMergeResult.SourceNotFound -> onResult(TagsError.MERGE_SOURCE_MISSING)
                    TagMergeResult.TargetNotFound -> onResult(TagsError.MERGE_TARGET_MISSING)
                    TagMergeResult.Failure -> onResult(TagsError.MERGE_FAILED)
                }
            } else {
                onResult(TagsError.MERGE_FAILED)
            }
        }
    }

    fun consumeMessage() {
        _message.value = null
    }

    companion object {
        fun factory(repository: MediaRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { TagsViewModel(repository) }
        }
    }
}
