/*
[INPUT]: 依赖 androidx.lifecycle（ViewModel、ViewModelProvider、viewModelScope、SavedStateHandle、initializer、viewModelFactory、createSavedStateHandle）、androidx.annotation（StringRes、PluralsRes）、android.content.Context、OneFrameApplication、util.withAppLocale、kotlinx.coroutines（Job、CoroutineDispatcher、Dispatchers、Flow 的 MutableStateFlow、StateFlow、combine、flowOn、map、distinctUntilChanged、stateIn、update、collect）、R.string 与 R.plurals 的 history_* 字符串资源；依赖 data.MediaRepository、MediaItemEntity、PlaybackProgressResult、data.undo（UndoRepository、UndoTable）；依赖 domain（HistoryPolicy、HistoryKey、HistoryFilter、HistoryRecord、HistoryStats、MediaTagPair、TagSummary）；依赖 ui.notice（AppNotice、AppNoticeBus、AppNoticeTone）与 ui.components.launchUiAction；依赖同包 HistoryEntry、HistoryUiState、HistoryTextResources、AndroidHistoryTextResources、historyStats、effectiveHistoryTagId、filterHistoryRecords
[OUTPUT]: 导出 HistoryViewModel（可选 SavedStateHandle 持久化筛选类型与标签 id）、HistoryUiState（Loading / Error / Ready，Ready 含 entries、allEntryCount、stats、filter、selectedTagId、tags、hiddenCount）、HistoryEntry（含结构化 isRootLocation）与 HistoryTextResources 资源解析接口；HistoryViewModel 暴露 uiState、setFilter、setTagFilter、clearTagFilter、clearFilters、toggleFavorite、markWatched、resetProgress、removeEntry、hideEntry 与 clearHistory，以及接收 MediaRepository 的工厂
[POS]: ui/history 的状态持有者。注入 computationDispatcher（默认 Dispatchers.Default）与可选 SavedStateHandle，经 repository.observeHiddenItems 统计隐藏且 lastPlayedAt 大于 0 的条目数 hiddenCount 供空历史态区分，观察失败回退 0；将历史条目、索引与统计派生到 historyBase（仅在历史或文件夹流变化时重算并去重缓存）并对 historyBase/uiState 派生链应用 flowOn(computationDispatcher)，再与筛选选项及标签上下文合并输出筛选结果，标签流变化不再重建历史列表与统计，标签摘要与标签关联流同受 retryTrigger.flatMapLatest 驱动（retryLoad 重启全部收集），并按文件夹 sourcePath 为空且相对路径 parentPath 为空写入结构化 isRootLocation；合并观察播放历史 Flow、导入文件夹、筛选、已选标签、repository.tags 观察的标签摘要与媒体标签关联对，筛选类型与标签 id 经 SavedStateHandle 持久化并在进程重建后恢复，标签删除时自动把 selectedTagId 回落 null；收藏切换经 repository.setFavorite 写库并投递收藏/取消收藏结果提示；标记已播完、重置观看进度、隐藏媒体、移出历史与清空历史全部经 undoRepository.perform 单事务执行（更新类操作 captureUpdated UndoTable.MEDIA_ITEMS 捕获前像，重置与移除历史同时 captureSnapshot PLAYBACK_SESSIONS 捕获播放会话供撤销恢复），撤销提示由全局 RepositoryUndoOfferSource 展示；全部一次性写库动作经共享 launchUiAction 统一取消重抛、AppLog 失败记录、在途集合 finally 清理与失败提示投递；提示经注入的 noticeSink 投递 AppNotice（默认 AppNoticeBus.post），文案经 HistoryTextResources 按当前应用语言解析；历史数据流异常捕获为 Error 状态并支持 retryLoad 重订阅（参考 Home/Hidden）。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.history

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.liyifan.oneframe.OneFrameApplication
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.data.PlaybackProgressResult
import com.liyifan.oneframe.data.undo.UndoRepository
import com.liyifan.oneframe.data.undo.UndoSnapshotKind
import com.liyifan.oneframe.data.undo.UndoTable
import com.liyifan.oneframe.domain.HistoryFilter
import com.liyifan.oneframe.domain.HistoryKey
import com.liyifan.oneframe.domain.HistoryPolicy
import com.liyifan.oneframe.domain.HistoryRecord
import com.liyifan.oneframe.domain.HistoryStats
import com.liyifan.oneframe.domain.MediaTagPair
import com.liyifan.oneframe.domain.TagSummary
import com.liyifan.oneframe.ui.components.launchUiAction
import com.liyifan.oneframe.ui.notice.AppNotice
import com.liyifan.oneframe.ui.notice.AppNoticeBus
import com.liyifan.oneframe.ui.notice.AppNoticeTone
import com.liyifan.oneframe.util.AppLog
import com.liyifan.oneframe.util.withAppLocale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/** 资源文案解析入口：生产实现按当前应用语言读取 Android 资源，单测可注入替身。 */
internal interface HistoryTextResources {
    fun string(@StringRes resId: Int, vararg args: Any): String

    fun quantity(@PluralsRes resId: Int, quantity: Int, vararg args: Any): String
}

/** 生产实现：每次按当前应用语言包装 Context 后解析字符串与复数资源。 */
internal class AndroidHistoryTextResources(
    private val context: Context,
) : HistoryTextResources {
    override fun string(resId: Int, vararg args: Any): String {
        val localized = context.withAppLocale()
        return if (args.isEmpty()) localized.getString(resId) else localized.getString(resId, *args)
    }

    override fun quantity(resId: Int, quantity: Int, vararg args: Any): String {
        val resources = context.withAppLocale().resources
        return if (args.isEmpty()) {
            resources.getQuantityString(resId, quantity)
        } else {
            resources.getQuantityString(resId, quantity, *args)
        }
    }
}

data class HistoryEntry(
    val item: MediaItemEntity,
    val folderName: String,
    /** 所在位置是否为根目录（文件夹名与相对路径均为空），由结构化字段判定而非比较本地化文案。 */
    val isRootLocation: Boolean = false,
)

sealed interface HistoryUiState {
    data object Loading : HistoryUiState
    data object Error : HistoryUiState
    data class Ready(
        val entries: List<HistoryEntry>,
        val allEntryCount: Int = entries.size,
        val stats: HistoryStats = HistoryStats(
            totalCount = entries.size,
            finishedCount = 0,
            inProgressCount = 0,
            favoriteCount = entries.count { it.item.isFavorite },
            watchedDurationMs = 0L,
        ),
        val filter: HistoryFilter = HistoryFilter.ALL,
        /** 当前生效的标签筛选 id；null 表示不按标签筛选。 */
        val selectedTagId: Long? = null,
        /** 可供筛选的标签摘要列表，来自 repository.tags.observeSummaries，按名称自然序。 */
        val tags: List<TagSummary> = emptyList(),
        /** 隐藏且播放过的媒体数（isHidden 且 lastPlayedAt 大于 0），供空历史态区分「没有播放记录」与「记录对应媒体全部被隐藏」。 */
        val hiddenCount: Int = 0,
    ) : HistoryUiState
}

private data class HistorySource(
    val items: List<MediaItemEntity>,
    val folders: List<ImportedFolderEntity>,
)

private data class HistoryFilterOptions(
    val filter: HistoryFilter = HistoryFilter.ALL,
    val selectedTagId: Long? = null,
)

private data class HistoryTagContext(
    val tags: List<TagSummary>,
    val pairs: List<MediaTagPair>,
)

private data class HistoryBaseState(
    val allEntries: List<HistoryEntry>,
    val entriesById: Map<Long, HistoryEntry>,
    val records: List<HistoryRecord>,
    val stats: HistoryStats,
)

private sealed interface HistoryLoad {
    data object Loading : HistoryLoad
    data object Error : HistoryLoad
    data class Base(val state: HistoryBaseState) : HistoryLoad
}

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel internal constructor(
    private val repository: MediaRepository,
    private val undoRepository: UndoRepository,
    private val texts: HistoryTextResources,
    private val noticeSink: (AppNotice) -> Unit = AppNoticeBus::post,
    private val computationDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val savedStateHandle: SavedStateHandle? = null,
) : ViewModel() {
    private val filter = MutableStateFlow(initialFilter(savedStateHandle))
    private val selectedTagId = MutableStateFlow(savedStateHandle?.get<Long>(KEY_TAG_ID))
    private val tagSummaries = MutableStateFlow<List<TagSummary>>(emptyList())
    private val inFlightRemovals = mutableSetOf<Long>()
    private val inFlightHides = mutableSetOf<Long>()
    private val inFlightProgressUpdates = mutableSetOf<Long>()
    private val inFlightFavorites = mutableSetOf<Long>()
    private var clearJob: Job? = null
    private val retryTrigger = MutableStateFlow(0)
    private val historySource = retryTrigger.flatMapLatest {
        combine(
            repository.observeHistory(),
            repository.observeFolders(),
        ) { items, folders ->
            HistorySource(items = items, folders = folders)
        }.map<HistorySource, HistoryLoad> { source ->
            val allEntries = buildEntries(source.items, source.folders)
            val entriesById = allEntries.associateBy { it.item.id }
            val records = allEntries.map { it.toRecord() }
            HistoryLoad.Base(
                HistoryBaseState(
                    allEntries = allEntries,
                    entriesById = entriesById,
                    records = records,
                    stats = historyStats(records),
                ),
            )
        }.onStart { emit(HistoryLoad.Loading) }
            .catch { error ->
                AppLog.failure("HistoryViewModel", "observeHistory", error)
                emit(HistoryLoad.Error)
            }
    }
    private val filterOptions = combine(
        filter,
        selectedTagId,
    ) { currentFilter, currentTagId ->
        HistoryFilterOptions(filter = currentFilter, selectedTagId = currentTagId)
    }
    private val tagContext = retryTrigger.flatMapLatest {
        combine(
            repository.tags.observeMediaTagPairs().catch { error ->
                AppLog.failure("HistoryViewModel", "observeMediaTagPairs", error)
                emit(emptyList())
            },
            tagSummaries,
        ) { pairs, tags ->
            HistoryTagContext(tags = tags, pairs = pairs)
        }
    }

    init {
        viewModelScope.launchUiAction(
            tag = "HistoryViewModel",
            action = "observeTags",
        ) {
            retryTrigger.flatMapLatest {
                repository.tags.observeSummaries().catch { error ->
                    AppLog.failure("HistoryViewModel", "observeTags", error)
                    emit(emptyList())
                }
            }.collect { summaries ->
                tagSummaries.value = summaries
                val currentTagId = selectedTagId.value
                if (currentTagId != null && summaries.none { tag -> tag.id == currentTagId }) {
                    if (selectedTagId.compareAndSet(currentTagId, null)) {
                        savedStateHandle?.set<Long?>(KEY_TAG_ID, null)
                    }
                }
            }
        }
    }

    private val historyBase: StateFlow<HistoryLoad> =
        historySource.flowOn(computationDispatcher).distinctUntilChanged().stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = HistoryLoad.Loading,
        )

    private val hiddenCount: StateFlow<Int> = repository.observeHiddenItems()
        .catch { error ->
            AppLog.failure("HistoryViewModel", "observeHiddenItems", error)
            emit(emptyList())
        }
        .map { items -> items.count { item -> (item.lastPlayedAt ?: 0L) > 0L } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = 0,
        )

    val uiState: StateFlow<HistoryUiState> =
        combine(
            historyBase,
            filterOptions,
            tagContext,
            hiddenCount,
        ) { load, options, tagContextValue, hiddenCountValue ->
            when (load) {
                HistoryLoad.Loading -> HistoryUiState.Loading
                HistoryLoad.Error -> HistoryUiState.Error
                is HistoryLoad.Base -> {
                    val base = load.state
                    val effectiveTagId = effectiveHistoryTagId(options.selectedTagId, tagContextValue.tags)
                    val filteredEntries = filterHistoryRecords(
                        records = base.records,
                        filter = options.filter,
                        selectedTagId = effectiveTagId,
                        pairs = tagContextValue.pairs,
                    ).mapNotNull { record -> base.entriesById[record.id] }
                    HistoryUiState.Ready(
                        entries = filteredEntries,
                        allEntryCount = base.allEntries.size,
                        stats = base.stats,
                        filter = options.filter,
                        selectedTagId = effectiveTagId,
                        tags = tagContextValue.tags,
                        hiddenCount = hiddenCountValue,
                    )
                }
            }
        }.flowOn(computationDispatcher).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = HistoryUiState.Loading,
        )

    /** 重新订阅历史、文件夹与标签流；加载失败后由页面重试调用。 */
    fun retryLoad() {
        retryTrigger.update { it + 1 }
    }

    fun setFilter(next: HistoryFilter) {
        filter.value = next
        savedStateHandle?.set(KEY_FILTER, next.name)
    }

    /** 选择标签筛选；传入 null 或标签列表中已不存在的 id 时取消标签筛选。 */
    fun setTagFilter(tagId: Long?) {
        val validTagId = tagId?.takeIf { id -> tagSummaries.value.any { tag -> tag.id == id } }
        selectedTagId.value = validTagId
        savedStateHandle?.set<Long?>(KEY_TAG_ID, validTagId)
    }

    fun clearTagFilter() {
        setTagFilter(null)
    }

    /** 清除全部筛选（类型与标签），统计摘要仍基于全部历史记录。 */
    fun clearFilters() {
        filter.value = HistoryFilter.ALL
        selectedTagId.value = null
        savedStateHandle?.set(KEY_FILTER, HistoryFilter.ALL.name)
        savedStateHandle?.set<Long?>(KEY_TAG_ID, null)
    }

    /**
     * 写入收藏状态；同媒体防重复提交，写库成功后投递收藏/取消收藏提示，失败投递失败提示，
     * 界面状态由 Room Flow 保持原值并驱动行内星标刷新。
     */
    fun toggleFavorite(item: MediaItemEntity) {
        if (!inFlightFavorites.add(item.id)) return
        val target = !item.isFavorite
        viewModelScope.launchUiAction(
            tag = "HistoryViewModel",
            action = "toggleFavorite",
            detail = { "mediaId=${item.id}" },
            onSuccess = {
                inFlightFavorites.remove(item.id)
                val resId = if (target) {
                    R.string.history_message_favorited_format
                } else {
                    R.string.history_message_unfavorited_format
                }
                postNotice(
                    id = "history-favorite-${item.id}-$target",
                    text = texts.string(resId, item.title),
                )
            },
            onFailure = {
                inFlightFavorites.remove(item.id)
                postFailure(
                    id = "history-favorite-failed-${item.id}",
                    resId = R.string.history_message_favorite_failed,
                )
            },
            onFinally = { inFlightFavorites.remove(item.id) },
        ) {
            repository.setFavorite(item.id, target)
        }
    }

    /** 标记为已播完：时长未知直接提示，否则经撤销事务写 positionMs = durationMs 并给出可撤销提示。 */
    fun markWatched(entry: HistoryEntry) {
        val mediaId = entry.item.id
        if (!inFlightProgressUpdates.add(mediaId)) return
        if (entry.item.durationMs <= 0L) {
            inFlightProgressUpdates.remove(mediaId)
            postNotice(
                id = "history-mark-watched-unknown-$mediaId",
                text = texts.string(R.string.history_message_duration_unknown),
            )
            return
        }
        viewModelScope.launchUiAction(
            tag = "HistoryViewModel",
            action = "markWatched",
            detail = { "mediaId=$mediaId" },
            onSuccess = { inFlightProgressUpdates.remove(mediaId) },
            onFailure = {
                inFlightProgressUpdates.remove(mediaId)
                postFailure(
                    id = "history-mark-watched-failed-$mediaId",
                    resId = R.string.history_message_action_failed,
                )
            },
            onFinally = { inFlightProgressUpdates.remove(mediaId) },
        ) {
            undoRepository.perform(
                summary = texts.string(R.string.history_undo_summary_mark_watched_format, entry.item.title),
                action = ACTION_MARK_WATCHED,
            ) {
                captureUpdated(UndoTable.MEDIA_ITEMS, listOf(mediaId))
                val result = repository.markAsWatched(mediaId)
                check(result == PlaybackProgressResult.Success) { "标记为已播完失败 mediaId=$mediaId result=$result" }
            }
        }
    }

    /** 重置观看进度（同时移出历史）：经撤销事务写 positionMs = 0 与 lastPlayedAt 置空并给出可撤销提示。 */
    fun resetProgress(entry: HistoryEntry) {
        val mediaId = entry.item.id
        if (!inFlightProgressUpdates.add(mediaId)) return
        viewModelScope.launchUiAction(
            tag = "HistoryViewModel",
            action = "resetProgress",
            detail = { "mediaId=$mediaId" },
            onSuccess = { inFlightProgressUpdates.remove(mediaId) },
            onFailure = {
                inFlightProgressUpdates.remove(mediaId)
                postFailure(
                    id = "history-reset-failed-$mediaId",
                    resId = R.string.history_message_action_failed,
                )
            },
            onFinally = { inFlightProgressUpdates.remove(mediaId) },
        ) {
            undoRepository.perform(
                summary = texts.string(R.string.history_undo_summary_reset_progress_format, entry.item.title),
                action = ACTION_RESET_PROGRESS,
            ) {
                captureUpdated(UndoTable.MEDIA_ITEMS, listOf(mediaId))
                repository.playbackHistorySnapshotPayload(listOf(mediaId))?.let { payload ->
                    captureSnapshot(UndoSnapshotKind.PLAYBACK_SESSIONS, payload)
                }
                val result = repository.resetPlaybackProgress(mediaId)
                check(result == PlaybackProgressResult.Success) { "重置观看进度失败 mediaId=$mediaId result=$result" }
            }
        }
    }

    /** 隐藏该媒体（写 isHidden=true，不删除进度与原始文件），撤销由全局提示恢复 isHidden。 */
    fun hideEntry(entry: HistoryEntry) {
        val mediaId = entry.item.id
        if (!inFlightHides.add(mediaId)) return
        viewModelScope.launchUiAction(
            tag = "HistoryViewModel",
            action = "hideEntry",
            detail = { "mediaId=$mediaId" },
            onFailure = {
                inFlightHides.remove(mediaId)
                postFailure(
                    id = "history-hide-failed-$mediaId",
                    resId = R.string.history_message_hide_failed,
                )
            },
            onFinally = { inFlightHides.remove(mediaId) },
        ) {
            undoRepository.perform(
                summary = texts.string(R.string.history_undo_summary_hidden_format, entry.item.title),
                action = ACTION_HIDE_ENTRY,
            ) {
                captureUpdated(UndoTable.MEDIA_ITEMS, listOf(mediaId))
                check(repository.setHidden(mediaId, hidden = true)) { "隐藏媒体失败 mediaId=$mediaId" }
            }
        }
    }

    /** 从播放历史移出该条目：只清 lastPlayedAt，保留观看进度与收藏，撤销由全局提示恢复前像。 */
    fun removeEntry(entry: HistoryEntry) {
        val mediaId = entry.item.id
        if (!inFlightRemovals.add(mediaId)) return
        viewModelScope.launchUiAction(
            tag = "HistoryViewModel",
            action = "removeEntry",
            detail = { "mediaId=$mediaId" },
            onFailure = {
                inFlightRemovals.remove(mediaId)
                postFailure(
                    id = "history-remove-failed-$mediaId",
                    resId = R.string.history_message_remove_failed,
                )
            },
            onFinally = { inFlightRemovals.remove(mediaId) },
        ) {
            undoRepository.perform(
                summary = texts.string(R.string.history_undo_summary_removed_format, entry.item.title),
                action = ACTION_REMOVE_ENTRY,
            ) {
                captureUpdated(UndoTable.MEDIA_ITEMS, listOf(mediaId))
                repository.playbackHistorySnapshotPayload(listOf(mediaId))?.let { payload ->
                    captureSnapshot(UndoSnapshotKind.PLAYBACK_SESSIONS, payload)
                }
                val removed = repository.removeHistoryEntry(mediaId)
                check(removed != null) { "移出历史失败 mediaId=$mediaId" }
            }
        }
    }

    /** 清空播放历史：单飞防重复，事务快照含隐藏条目的整行前像后置空 lastPlayedAt，成功后重置筛选状态。 */
    fun clearHistory() {
        if (clearJob?.isActive == true) return
        clearJob = viewModelScope.launchUiAction(
            tag = "HistoryViewModel",
            action = "clearHistory",
            onSuccess = {
                filter.value = HistoryFilter.ALL
                selectedTagId.value = null
                savedStateHandle?.set(KEY_FILTER, HistoryFilter.ALL.name)
                savedStateHandle?.set<Long?>(KEY_TAG_ID, null)
            },
            onFailure = {
                postFailure(
                    id = "history-clear-failed",
                    resId = R.string.history_message_clear_failed,
                )
            },
        ) {
            undoRepository.perform(
                summary = texts.string(R.string.history_undo_summary_clear),
                action = ACTION_CLEAR_HISTORY,
            ) {
                val playedIds = repository.getHistoryIncludingHidden().map { item -> item.id }
                captureUpdated(UndoTable.MEDIA_ITEMS, playedIds)
                repository.playbackHistorySnapshotPayload(playedIds)?.let { payload ->
                    captureSnapshot(UndoSnapshotKind.PLAYBACK_SESSIONS, payload)
                }
                repository.clearRecentlyPlayed()
            }
        }
    }

    private fun postNotice(
        id: String,
        text: String,
        tone: AppNoticeTone = AppNoticeTone.NEUTRAL,
    ) {
        noticeSink(AppNotice.plain(id = id, text = text, tone = tone))
    }

    private fun postFailure(
        id: String,
        @StringRes resId: Int,
    ) {
        postNotice(id = id, text = texts.string(resId), tone = AppNoticeTone.DANGER)
    }

    private fun buildEntries(
        items: List<MediaItemEntity>,
        folders: List<ImportedFolderEntity>,
    ): List<HistoryEntry> {
        val keys = items.map { HistoryKey(id = it.id, lastPlayedAt = it.lastPlayedAt) }
        if (HistoryPolicy.isEmpty(keys)) return emptyList()
        val folderNames = folders.associate { it.id to it.name }
        val folderSourcePaths = folders.associate { it.id to it.sourcePath }
        val itemsById = items.associateBy { it.id }
        return HistoryPolicy.orderIds(keys).mapNotNull { id ->
            itemsById[id]?.let { item ->
                val folderName = folderNames[item.folderId].orEmpty()
                HistoryEntry(
                    item = item,
                    folderName = folderName,
                    isRootLocation = folderSourcePaths[item.folderId]?.isBlank() == true &&
                        item.parentPath.isBlank(),
                )
            }
        }
    }

    private fun HistoryEntry.toRecord(): HistoryRecord = HistoryRecord(
        id = item.id,
        mediaType = item.mediaType,
        durationMs = item.durationMs,
        positionMs = item.positionMs,
        isFavorite = item.isFavorite,
        isWatchedCompleted = item.isWatchedCompleted,
    )

    companion object {
        private const val KEY_FILTER = "history_filter"
        private const val KEY_TAG_ID = "history_tag_id"
        private const val ACTION_ID_PREFIX = "history-"
        const val ACTION_CLEAR_HISTORY = "${ACTION_ID_PREFIX}clear"
        const val ACTION_MARK_WATCHED = "${ACTION_ID_PREFIX}mark-watched"
        const val ACTION_RESET_PROGRESS = "${ACTION_ID_PREFIX}reset-progress"
        const val ACTION_HIDE_ENTRY = "${ACTION_ID_PREFIX}hide-entry"
        const val ACTION_REMOVE_ENTRY = "${ACTION_ID_PREFIX}remove-entry"

        private fun initialFilter(savedStateHandle: SavedStateHandle?): HistoryFilter {
            val storedName = savedStateHandle?.get<String>(KEY_FILTER) ?: return HistoryFilter.ALL
            return HistoryFilter.entries.firstOrNull { filter -> filter.name == storedName }
                ?: HistoryFilter.ALL
        }

        fun factory(repository: MediaRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as? OneFrameApplication
                    ?: error("HistoryViewModel.factory 需要 OneFrameApplication 提供撤销仓库与资源文案")
                HistoryViewModel(
                    repository = repository,
                    undoRepository = application.container.undoRepository,
                    texts = AndroidHistoryTextResources(application),
                    savedStateHandle = createSavedStateHandle(),
                )
            }
        }
    }
}
