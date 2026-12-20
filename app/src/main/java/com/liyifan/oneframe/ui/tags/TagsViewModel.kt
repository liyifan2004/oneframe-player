/*
[INPUT]: 依赖 androidx.lifecycle.ViewModel、ViewModelProvider、viewModelScope、viewmodel.initializer、viewModelFactory、kotlinx.coroutines（Job、flow 操作符 collect/combine/stateIn）；依赖 data.MediaRepository、TagWriteResult、TagMergeResult；依赖 domain（MediaTagPair、TagSummary、TagPolicy、TagNameError、TagMergeError）；依赖 ui.components（UiActionResult、launchUiAction、runUiAction）；依赖同包 TagsError、TagsMessage 与扩展映射 toTagsError
[OUTPUT]: 导出 TagsLoadStatus（LOADING/READY/ERROR）、TagsUiState（全部标签、searchQuery、loadStatus 与派生 visibleTags/isSearchActive）与 TagsViewModel（观察标签摘要、按名称搜索过滤标签、加载失败转 ERROR 并支持 retryLoad 重订阅、创建/重命名/删除/合并标签、删除前快照名称与关联媒体 id 并以自增 deleteId 定向 undoDelete(deleteId)、每次合并生成 mergeId 并以快照表定向 undoMerge(mergeId)、busy 防重复提交状态与 TagsMessage 消息流）与 factory
[POS]: ui/tags 的状态持有者。只通过 MediaRepository.tags 读写标签，不直接接触 DAO；将标签摘要流与搜索词合并为 TagsUiState，上层观察流经 launchUiAction 记录失败日志、转为 ERROR 并可重订阅；过滤经 TagPolicy.filterSummaries 保持自然序；创建、重命名、删除与合并统一经 launchExclusive 单飞闸门（busy 状态闸门）执行，协程结束或取消时在 finally 释放 busy；创建与重命名先经 TagPolicy 同步校验并以 TagsError 回调，重名与缺失映射为错误枚举，写库经 runUiAction 统一取消重抛与 AppLog 失败记录；删除成功后保存标签名与关联媒体 id 快照并随 TagsMessage.Deleted(tagName, deleteId) 发出，undoDelete(deleteId) 重建同名标签并恢复原媒体关联（缺省撤销最近一次），成功/失败写 DeleteUndone/DeleteUndoFailed 消息；合并标签先经 TagPolicy.validateMerge 校验同 id 与存在性，并由 observeMediaTagPairs 快照记录来源/目标关联，每次成功合并生成自增 mergeId 写入快照表并随 TagsMessage.Merged 发出，失败通过回调返回 TagsError；undoMerge(mergeId) 定向撤销指定合并（缺省撤销最近一次），重建来源标签、恢复来源关联并只从原本不含目标标签的媒体移除目标关联，成功/失败写 MergeUndone/MergeUndoFailed 消息；写库异常经共享执行器记录并转为 TagsError，删除结果写入单次 TagsMessage 消息流供页面按当前语言渲染全局提示。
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
import com.liyifan.oneframe.data.TagWriteResult
import com.liyifan.oneframe.domain.MediaTagPair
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
    private data class MergeUndoSnapshot(
        val mergeId: Long,
        val sourceName: String,
        val targetId: Long,
        val sourceMediaIds: Set<Long>,
        val targetMediaIds: Set<Long>,
    )

    private data class DeleteUndoSnapshot(
        val deleteId: Long,
        val tagName: String,
        val mediaIds: Set<Long>,
    )

    private val _busy = MutableStateFlow(false)
    private val _tags = MutableStateFlow<List<TagSummary>>(emptyList())
    private val loadStatus = MutableStateFlow(TagsLoadStatus.LOADING)
    private var mediaTagPairs: List<MediaTagPair> = emptyList()
    private var observeJob: Job? = null
    private var nextMergeId: Long = 0L
    private var nextDeleteId: Long = 0L
    private val mergeUndoSnapshots = LinkedHashMap<Long, MergeUndoSnapshot>()
    private val deleteUndoSnapshots = LinkedHashMap<Long, DeleteUndoSnapshot>()
    private val _message = MutableStateFlow<TagsMessage?>(null)
    private val searchQuery = MutableStateFlow("")

    init {
        viewModelScope.launchUiAction(
            tag = "Tags",
            action = "observeMediaTagPairs",
        ) {
            repository.tags.observeMediaTagPairs().collect { pairs ->
                mediaTagPairs = pairs
            }
        }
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

    /** 单次操作结果消息，由页面按当前语言渲染为全局提示后调用 consumeMessage 清空。 */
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

    fun deleteTag(tagId: Long) {
        launchExclusive {
            val tagName = _tags.value.firstOrNull { tag -> tag.id == tagId }?.name.orEmpty()
            val linkedMediaIds = mediaTagPairs
                .filter { pair -> pair.tagId == tagId }
                .map { pair -> pair.mediaId }
                .toSet()
            val outcome = runUiAction(
                tag = "Tags",
                action = "deleteTag",
                detail = { "tagId=$tagId" },
            ) {
                repository.tags.deleteTag(tagId)
            }
            if (outcome.isSuccess) {
                if (outcome.value) {
                    val deleteId = ++nextDeleteId
                    deleteUndoSnapshots[deleteId] = DeleteUndoSnapshot(
                        deleteId = deleteId,
                        tagName = tagName,
                        mediaIds = linkedMediaIds,
                    )
                    while (deleteUndoSnapshots.size > MAX_DELETE_UNDO_SNAPSHOTS) {
                        deleteUndoSnapshots.remove(deleteUndoSnapshots.keys.first())
                    }
                    _message.value = TagsMessage.Deleted(tagName, deleteId)
                } else {
                    _message.value = TagsMessage.NotFound
                }
            } else {
                _message.value = TagsMessage.DeleteFailed
            }
        }
    }

    /**
     * 撤销指定 deleteId 的标签删除（缺省撤销最近一次）：重建同名标签并恢复删除前关联的全部媒体，
     * 定向消费对应快照，避免连续删除时错撤销其他删除。
     */
    fun undoDelete(deleteId: Long? = null) {
        val targetId = deleteId ?: deleteUndoSnapshots.keys.lastOrNull() ?: return
        val snapshot = deleteUndoSnapshots[targetId] ?: return
        launchExclusive {
            val outcome = runUiAction(
                tag = "Tags",
                action = "undoDelete",
                detail = { "deleteId=$targetId" },
            ) {
                when (val created = repository.tags.createTag(snapshot.tagName)) {
                    is TagWriteResult.Success -> {
                        val restoredTagId = created.tag.id
                        if (snapshot.mediaIds.isNotEmpty()) {
                            repository.tags.addTagToMedia(restoredTagId, snapshot.mediaIds)
                        }
                        if (deleteUndoSnapshots[snapshot.deleteId] == snapshot) {
                            deleteUndoSnapshots.remove(snapshot.deleteId)
                        }
                        _message.value = TagsMessage.DeleteUndone(snapshot.tagName)
                        true
                    }
                    TagWriteResult.DuplicateName,
                    TagWriteResult.NotFound,
                    TagWriteResult.EmptyName,
                    TagWriteResult.TooLong,
                    TagWriteResult.InvalidCharacter,
                    -> false
                }
            }
            val restored = if (outcome.isSuccess) outcome.value else false
            if (!restored) {
                _message.value = TagsMessage.DeleteUndoFailed
            }
        }
    }

    /**
     * 将来源标签合并到目标标签；成功为本次合并生成 mergeId 并写入 TagsMessage.Merged，失败通过回调返回错误枚举。
     * 先经 TagPolicy.validateMerge 校验同 id 与存在性，busy 期间忽略重复提交。
     */
    fun mergeTags(
        sourceId: Long,
        targetId: Long,
        targetName: String,
        onResult: (TagsError?) -> Unit,
    ) {
        val validation = TagPolicy.validateMerge(sourceId, targetId, tags.value)
        if (validation != null) {
            onResult(validation.toTagsError())
            return
        }
        launchExclusive {
            val sourceName = tags.value.firstOrNull { tag -> tag.id == sourceId }?.name.orEmpty()
            val pairsSnapshot = mediaTagPairs
            val sourceMediaIds = pairsSnapshot
                .filter { pair -> pair.tagId == sourceId }
                .map { pair -> pair.mediaId }
                .toSet()
            val targetMediaIds = pairsSnapshot
                .filter { pair -> pair.tagId == targetId }
                .map { pair -> pair.mediaId }
                .toSet()
            val outcome = runUiAction(
                tag = "Tags",
                action = "mergeTags",
                detail = { "sourceId=$sourceId targetId=$targetId" },
            ) {
                when (val result = repository.tags.mergeTags(sourceId, targetId)) {
                    is TagMergeResult.Success -> {
                        val mergeId = ++nextMergeId
                        mergeUndoSnapshots[mergeId] = MergeUndoSnapshot(
                            mergeId = mergeId,
                            sourceName = sourceName,
                            targetId = targetId,
                            sourceMediaIds = sourceMediaIds,
                            targetMediaIds = targetMediaIds,
                        )
                        while (mergeUndoSnapshots.size > MAX_MERGE_UNDO_SNAPSHOTS) {
                            mergeUndoSnapshots.remove(mergeUndoSnapshots.keys.first())
                        }
                        _message.value = TagsMessage.Merged(targetName, mergeId)
                        null
                    }
                    TagMergeResult.SameTag -> TagsError.MERGE_SAME_TAG
                    TagMergeResult.SourceNotFound -> TagsError.MERGE_SOURCE_MISSING
                    TagMergeResult.TargetNotFound -> TagsError.MERGE_TARGET_MISSING
                    TagMergeResult.Failure -> TagsError.MERGE_FAILED
                }
            }
            val error = if (outcome.isSuccess) outcome.value else TagsError.MERGE_FAILED
            onResult(error)
        }
    }

    /**
     * 撤销指定 mergeId 的合并（缺省撤销最近一次）：重建来源标签并把原关联恢复到来源，
     * 同时只从原本不含目标标签的媒体移除目标关联；定向消费对应快照，避免连续合并时错撤销其他合并。
     */
    fun undoMerge(mergeId: Long? = null) {
        val targetId = mergeId ?: mergeUndoSnapshots.keys.lastOrNull() ?: return
        val snapshot = mergeUndoSnapshots[targetId] ?: return
        launchExclusive {
            val outcome = runUiAction(
                tag = "Tags",
                action = "undoMerge",
                detail = { "mergeId=$targetId" },
            ) {
                when (val created = repository.tags.createTag(snapshot.sourceName)) {
                    is TagWriteResult.Success -> {
                        val restoredTagId = created.tag.id
                        if (snapshot.sourceMediaIds.isNotEmpty()) {
                            repository.tags.addTagToMedia(restoredTagId, snapshot.sourceMediaIds)
                        }
                        val onlySourceMediaIds = snapshot.sourceMediaIds - snapshot.targetMediaIds
                        if (onlySourceMediaIds.isNotEmpty()) {
                            repository.tags.removeTagFromMedia(snapshot.targetId, onlySourceMediaIds)
                        }
                        if (mergeUndoSnapshots[snapshot.mergeId] == snapshot) {
                            mergeUndoSnapshots.remove(snapshot.mergeId)
                        }
                        _message.value = TagsMessage.MergeUndone(snapshot.sourceName)
                        null
                    }
                    TagWriteResult.DuplicateName,
                    TagWriteResult.NotFound,
                    TagWriteResult.EmptyName,
                    TagWriteResult.TooLong,
                    TagWriteResult.InvalidCharacter,
                    -> TagsError.MERGE_FAILED
                }
            }
            val error = if (outcome.isSuccess) outcome.value else TagsError.MERGE_FAILED
            if (error != null) {
                _message.value = TagsMessage.MergeUndoFailed
            }
        }
    }

    fun consumeMessage() {
        _message.value = null
    }

    companion object {
        private const val MAX_MERGE_UNDO_SNAPSHOTS = 8
        private const val MAX_DELETE_UNDO_SNAPSHOTS = 8

        fun factory(repository: MediaRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { TagsViewModel(repository) }
        }
    }
}
