/*
[INPUT]: 依赖 android.content.Context、androidx.annotation.StringRes、androidx.lifecycle.ViewModel/viewModelScope/kotlinx.coroutines.flow；依赖应用根 OneFrameApplication 读取容器撤销仓库；依赖 data.AppPreferences（惰性偏好后端、安全编辑与异常记录）、data.MediaRepository、MediaItemEntity 与 data.undo（UndoRepository、UndoScope、UndoTable）；依赖 domain.MediaSearchPolicy、MediaSearchFilter、MediaBrowsePolicy、MediaSortField、SortDirection、MediaSortKey、TagSummary、MediaTagPair；依赖 ui.components（UiActionResult、runUiAction、launchUiAction）；依赖 util（AppLog、withAppLocale）
[OUTPUT]: 导出 SearchViewModel（含 clearSessionOnLeave 离开清理会话）、SearchUiState、SearchPhase、visibleSearchPlaybackIds 可见结果队列纯函数、SearchError（Failed 保留原始 detail）、SearchMessage（FavoriteUpdateFailed / FavoriteUpdated(title, isFavorite) / HideFailed / HistoryRemoved(query) / HistoryCleared(count)）、SearchResultItem、SearchHistoryStore、SharedPreferencesSearchHistoryStore、SearchSession、SearchSessionStore、SharedPreferencesSearchSessionStore、SearchUndoTransaction/SearchUndoScope/SearchUndoSummaryFormatter、SearchUndoDependencies 与 UndoRepositorySearchTransaction（撤销接线），以及 clearHistory/undoClearHistory/undoRemoveHistory（会话内历史撤销）
[POS]: ui/search 的状态持有者。visibleSearchPlaybackIds 供 SearchRoute 在打开播放页前按当前筛选排序结果写入 PlaybackQueueHandoff；注入 computationDispatcher（默认 Dispatchers.Default）与 ioDispatcher（默认 Dispatchers.IO），结果筛选/排序与标签索引构建经 withContext 移出主线程并以 resultsRevision 阻止过期回写；SharedPreferencesSearchHistoryStore 与 SharedPreferencesSearchSessionStore 经 AppPreferences 惰性获取偏好文件，构造期不读盘，loadPersistedState 在 ioDispatcher 首次访问完成懒加载；构造阶段以 viewModelScope 协程异步加载最近搜索与会话快照，并观察 observeLibraryStats 维护 libraryEmpty 及 observeHiddenCount 维护 hiddenCount；接收输入后进入 Loading 并按 200ms 防抖经 runUiAction 调用 repository.searchItems（取消重抛、异常记录 AppLog 后映射 SearchPhase.Error），空查询不查库；观察文件夹名称与 sourcePath 生成结果位置标签，经 repository.tags 观察标签摘要与媒体标签关联对并缓存 tagsById/tagsByMedia 索引，按 MediaSearchFilter、favoritesOnly 与标签允许集合在内存中筛选排序；隐藏搜索结果经 SearchUndoTransaction.perform 在单事务内 captureUpdated media_items 并写 isHidden，成功后从 rawResults 移除，撤销与提示由持久化撤销仓库与全局提示宿主承接，库观察检测到被隐藏条目恢复时重新查询结果；搜索历史删除与清空使用内存快照加带撤销动作的全局提示（进程被杀后失效），后续新增/删除/清空使旧快照失效；乐观切换结果收藏并对同媒体防重复提交，写库经 launchUiAction 成功写入 SearchMessage.FavoriteUpdated、失败回滚结果并写入 SearchMessage.FavoriteUpdateFailed；仅在 uiState 有订阅者时观察 observeAllItems() 将播放返回后的进度与观看状态同步回 rawResults；clearSessionOnLeave 记录有效查询、取消在途查询、重置状态并清空会话与内存撤销快照；工厂从 OneFrameApplication 容器解析 UndoRepository 并构造按当前应用语言直接解析资源的撤销文案格式化器。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.search

import android.content.Context
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.liyifan.oneframe.OneFrameApplication
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.AppPreferences
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.data.undo.UndoRepository
import com.liyifan.oneframe.data.undo.UndoScope
import com.liyifan.oneframe.data.undo.UndoTable
import com.liyifan.oneframe.domain.MediaBrowsePolicy
import com.liyifan.oneframe.domain.MediaSearchFilter
import com.liyifan.oneframe.domain.MediaSearchPolicy
import com.liyifan.oneframe.domain.MediaSortField
import com.liyifan.oneframe.domain.MediaSortKey
import com.liyifan.oneframe.domain.MediaTagPair
import com.liyifan.oneframe.domain.SortDirection
import com.liyifan.oneframe.domain.TagPolicy
import com.liyifan.oneframe.domain.TagSummary
import com.liyifan.oneframe.ui.components.launchUiAction
import com.liyifan.oneframe.ui.components.runUiAction
import com.liyifan.oneframe.util.AppLog
import com.liyifan.oneframe.util.withAppLocale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SearchResultItem(
    val item: MediaItemEntity,
    val locationLabel: String,
    val tags: List<TagSummary> = emptyList(),
    /** 位置标签是否为根目录（文件夹名与相对路径均为空），由结构化字段判定而非比较本地化文案。 */
    val isRootLocation: Boolean = false,
)

/** 搜索失败原因；detail 保留异常原始信息，null 表示未知错误，由页面按当前语言渲染模板。 */
sealed interface SearchError {
    data class Failed(val detail: String?) : SearchError
}

/** 搜索页一次性操作消息；由搜索页按当前语言映射为全局提示 AppNotice 文案。 */
sealed interface SearchMessage {
    data object FavoriteUpdateFailed : SearchMessage

    /** 收藏状态已成功写库；isFavorite 为切换后的目标状态。 */
    data class FavoriteUpdated(val title: String, val isFavorite: Boolean) : SearchMessage

    data object HideFailed : SearchMessage

    data class HistoryRemoved(val query: String) : SearchMessage

    data class HistoryCleared(val count: Int) : SearchMessage
}

internal interface SearchUndoScope {
    suspend fun captureUpdated(
        table: UndoTable,
        primaryKeys: List<Long>,
        primaryKeyColumn: String = "id",
    )
}

internal interface SearchUndoTransaction {
    suspend fun <T> perform(summary: String, action: String, block: suspend SearchUndoScope.() -> T): T
}

internal fun interface SearchUndoSummaryFormatter {
    fun format(@StringRes resId: Int, args: List<Any>, quantity: Int?): String
}

private val defaultSearchUndoSummaryFormatter: SearchUndoSummaryFormatter = SearchUndoSummaryFormatter { _, args, _ ->
    args.joinToString(" ")
}

/** 搜索撤销接线依赖：事务入口（null 时隐藏结果降级为失败提示）与提示文案格式化器。 */
internal data class SearchUndoDependencies(
    val transaction: SearchUndoTransaction? = null,
    val summaryFormatter: SearchUndoSummaryFormatter = defaultSearchUndoSummaryFormatter,
)

private class SearchUndoScopeAdapter(private val delegate: UndoScope) : SearchUndoScope {
    override suspend fun captureUpdated(table: UndoTable, primaryKeys: List<Long>, primaryKeyColumn: String) {
        delegate.captureUpdated(table = table, primaryKeys = primaryKeys, primaryKeyColumn = primaryKeyColumn)
    }
}

internal class UndoRepositorySearchTransaction(
    private val repository: UndoRepository,
) : SearchUndoTransaction {
    override suspend fun <T> perform(summary: String, action: String, block: suspend SearchUndoScope.() -> T): T = repository.perform(summary = summary, action = action) {
        SearchUndoScopeAdapter(this).block()
    }
}

private fun searchUndoSummaryFormatter(context: Context): SearchUndoSummaryFormatter {
    val localized = context.applicationContext.withAppLocale()
    return SearchUndoSummaryFormatter { resId, args, quantity ->
        with(localized.resources) {
            when {
                quantity != null -> getQuantityString(resId, quantity, *args.toTypedArray())
                args.isEmpty() -> localized.getString(resId)
                else -> localized.getString(resId, *args.toTypedArray())
            }
        }
    }
}

sealed interface SearchPhase {
    data object Idle : SearchPhase
    data object Loading : SearchPhase
    data class Results(
        val items: List<SearchResultItem>,
        val unfilteredCount: Int,
    ) : SearchPhase

    data class Error(val error: SearchError) : SearchPhase
}

/** 搜索结果当前可见顺序（已应用筛选与排序）；点击的媒体不在结果中时返回 null。 */
internal fun visibleSearchPlaybackIds(phase: SearchPhase, mediaId: Long): List<Long>? {
    val items = (phase as? SearchPhase.Results)?.items ?: return null
    val ids = items.map { it.item.id }
    return if (mediaId in ids) ids else null
}

/** 最近搜索持久化边界：只存取规范化后的查询列表，不依赖 Android。 */
interface SearchHistoryStore {
    fun load(): List<String>
    fun save(history: List<String>)
}

/** 搜索会话快照：查询、类型/收藏/标签筛选与排序。 */
data class SearchSession(
    val query: String,
    val filter: MediaSearchFilter = MediaSearchFilter.ALL,
    val favoritesOnly: Boolean = false,
    val selectedTagId: Long? = null,
    val sortField: MediaSortField = MediaSearchPolicy.DEFAULT_SORT_FIELD,
    val sortDirection: SortDirection = MediaSearchPolicy.DEFAULT_SORT_DIRECTION,
)

/** 搜索会话持久化边界：空会话 save(null) 表示清除。 */
interface SearchSessionStore {
    fun load(): SearchSession?
    fun save(session: SearchSession?)

    companion object {
        val None: SearchSessionStore = object : SearchSessionStore {
            override fun load(): SearchSession? = null
            override fun save(session: SearchSession?) = Unit
        }
    }
}

/** 基于 AppPreferences 的搜索会话存储；查询为空时清除所有会话键；偏好文件按需懒获取，load 在 ioDispatcher 调用。 */
class SharedPreferencesSearchSessionStore internal constructor(
    private val preferences: AppPreferences,
) : SearchSessionStore {
    constructor(context: Context) : this(
        AppPreferences(context, SharedPreferencesSearchHistoryStore.PREFERENCES_NAME, TAG),
    )

    override fun load(): SearchSession? {
        val query = preferences.readString(KEY_QUERY, null)
        if (query.isNullOrBlank()) return null
        val filter = MediaSearchFilter.entries.firstOrNull { entry ->
            entry.name == preferences.readString(KEY_FILTER, null)
        } ?: MediaSearchFilter.ALL
        val sortField = MediaSortField.entries.firstOrNull { entry ->
            entry.name == preferences.readString(KEY_SORT_FIELD, null)
        } ?: MediaSearchPolicy.DEFAULT_SORT_FIELD
        val sortDirection = SortDirection.entries.firstOrNull { entry ->
            entry.name == preferences.readString(KEY_SORT_DIRECTION, null)
        } ?: MediaSearchPolicy.DEFAULT_SORT_DIRECTION
        val selectedTagId = if (preferences.contains(KEY_TAG_ID)) {
            preferences.getLong(KEY_TAG_ID, -1L).takeIf { it >= 0L }
        } else {
            null
        }
        return SearchSession(
            query = query,
            filter = filter,
            favoritesOnly = preferences.getBoolean(KEY_FAVORITES_ONLY, false),
            selectedTagId = selectedTagId,
            sortField = sortField,
            sortDirection = sortDirection,
        )
    }

    override fun save(session: SearchSession?) {
        val editor = preferences.edit("保存搜索会话失败")
        if (session == null) {
            editor.remove(KEY_QUERY)
                .remove(KEY_FILTER)
                .remove(KEY_FAVORITES_ONLY)
                .remove(KEY_TAG_ID)
                .remove(KEY_SORT_FIELD)
                .remove(KEY_SORT_DIRECTION)
        } else {
            editor.putString(KEY_QUERY, session.query)
                .putString(KEY_FILTER, session.filter.name)
                .putBoolean(KEY_FAVORITES_ONLY, session.favoritesOnly)
                .putString(KEY_SORT_FIELD, session.sortField.name)
                .putString(KEY_SORT_DIRECTION, session.sortDirection.name)
            if (session.selectedTagId != null) {
                editor.putLong(KEY_TAG_ID, session.selectedTagId)
            } else {
                editor.remove(KEY_TAG_ID)
            }
        }
        editor.apply()
    }

    private companion object {
        const val TAG = "SearchSessionStore"
        const val KEY_QUERY = "session_query"
        const val KEY_FILTER = "session_filter"
        const val KEY_FAVORITES_ONLY = "session_favorites_only"
        const val KEY_TAG_ID = "session_tag_id"
        const val KEY_SORT_FIELD = "session_sort_field"
        const val KEY_SORT_DIRECTION = "session_sort_direction"
    }
}

/** 基于 AppPreferences 的最近搜索存储，以转义文本写入单个键；偏好文件按需懒获取，load 在 ioDispatcher 调用。 */
class SharedPreferencesSearchHistoryStore internal constructor(
    private val preferences: AppPreferences,
) : SearchHistoryStore {
    constructor(context: Context) : this(AppPreferences(context, PREFERENCES_NAME, TAG))

    override fun load(): List<String> = MediaSearchPolicy.decodeHistory(preferences.readString(KEY_HISTORY, null))

    override fun save(history: List<String>) {
        preferences.putString(
            KEY_HISTORY,
            MediaSearchPolicy.encodeHistory(history),
            "保存搜索历史失败",
        )
    }

    companion object {
        const val PREFERENCES_NAME = "oneframe_search"
        const val KEY_HISTORY = "search_history"
        private const val TAG = "SearchHistoryStore"
    }
}

data class SearchUiState(
    val query: String = "",
    val filter: MediaSearchFilter = MediaSearchFilter.ALL,
    val favoritesOnly: Boolean = false,
    val selectedTagId: Long? = null,
    val tags: List<TagSummary> = emptyList(),
    val sortField: MediaSortField = MediaSearchPolicy.DEFAULT_SORT_FIELD,
    val sortDirection: SortDirection = MediaSearchPolicy.DEFAULT_SORT_DIRECTION,
    val phase: SearchPhase = SearchPhase.Idle,
    val history: List<String> = emptyList(),
    val message: SearchMessage? = null,
    /** 媒体库是否为空（可见条目数为 0），供空态展示导入引导。 */
    val libraryEmpty: Boolean = false,
    /** 全库隐藏媒体总数，供空库空态区分「未导入」与「全部被隐藏」。 */
    val hiddenCount: Int = 0,
)

class SearchViewModel internal constructor(
    private val repository: MediaRepository,
    private val historyStore: SearchHistoryStore,
    private val sessionStore: SearchSessionStore = SearchSessionStore.None,
    private val computationDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val undo: SearchUndoDependencies = SearchUndoDependencies(),
) : ViewModel() {
    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var rebuildJob: Job? = null
    private var resultsRevision: Long = 0L
    private var sessionCleared: Boolean = false
    private var lastRequestedQuery: String = ""
    private var rawResults: List<MediaItemEntity> = emptyList()
    private var folderNames: Map<Long, String> = emptyMap()
    private var folderSourcePaths: Map<Long, String> = emptyMap()
    private var tagPairs: List<MediaTagPair> = emptyList()
    private var tagsById: Map<Long, TagSummary> = emptyMap()
    private var tagsByMedia: Map<Long, List<TagSummary>> = emptyMap()
    private var history: List<String> = emptyList()
    private val removedHistorySnapshots = LinkedHashMap<String, HistorySnapshot>()
    private var clearedHistorySnapshot: List<String>? = null
    private data class HistorySnapshot(val query: String, val index: Int)
    private val recentlyHiddenIds = mutableSetOf<Long>()
    private val inFlightHides = mutableSetOf<Long>()
    private val inFlightFavorites = mutableSetOf<Long>()

    init {
        viewModelScope.launch {
            loadPersistedState()
        }
        viewModelScope.launch {
            repository.observeLibraryStats().collect { stats ->
                _uiState.update { it.copy(libraryEmpty = stats.totalCount == 0) }
            }
        }
        viewModelScope.launchUiAction(
            tag = "SearchViewModel",
            action = "observeHiddenCount",
        ) {
            repository.observeHiddenCount().collect { count ->
                _uiState.update { state ->
                    if (state.hiddenCount == count) state else state.copy(hiddenCount = count)
                }
            }
        }
        viewModelScope.launch {
            _uiState.subscriptionCount
                .map { subscribers -> subscribers > 0 }
                .distinctUntilChanged()
                .collectLatest { subscribed ->
                    if (!subscribed) return@collectLatest
                    repository.observeAllItems().collect { items ->
                        syncRawResultsWithLibrary(items)
                    }
                }
        }
        viewModelScope.launch {
            repository.observeFolders().collect { folders ->
                folderNames = withContext(computationDispatcher) {
                    folders.associate { it.id to it.name }
                }
                folderSourcePaths = withContext(computationDispatcher) {
                    folders.associate { it.id to it.sourcePath }
                }
                refreshResultsInCurrentCoroutine()
            }
        }
        viewModelScope.launch {
            repository.tags.observeSummaries().collect { summaries ->
                tagsById = summaries.associateBy { it.id }
                _uiState.update { state ->
                    val selectedTagId = state.selectedTagId?.takeIf { selectedId ->
                        summaries.any { summary -> summary.id == selectedId }
                    }
                    state.copy(tags = summaries, selectedTagId = selectedTagId)
                }
                rebuildTagIndex()
                refreshResultsInCurrentCoroutine()
            }
        }
        viewModelScope.launch {
            repository.tags.observeMediaTagPairs().collect { pairs ->
                tagPairs = pairs
                rebuildTagIndex()
                refreshResultsInCurrentCoroutine()
            }
        }
    }

    /** 在 ioDispatcher 协程中加载最近搜索与会话，避免 ViewModel 构造阶段在主线程序列化磁盘读取。 */
    private suspend fun loadPersistedState() {
        val outcome = runUiAction(
            tag = "SearchViewModel",
            action = "loadPersistedState",
        ) {
            withContext(ioDispatcher) {
                historyStore.load() to sessionStore.load()
            }
        }
        val loaded = if (outcome.isSuccess) outcome.value else null
        val loadedHistory = loaded?.first ?: emptyList()
        val restored = if (sessionCleared) null else loaded?.second
        history = loadedHistory
        if (restored != null) {
            val normalized = MediaSearchPolicy.normalizeQuery(restored.query)
            var shouldSearch = false
            _uiState.update { state ->
                if (state.query.isNotEmpty()) {
                    return@update state.copy(history = loadedHistory)
                }
                shouldSearch = normalized.isNotEmpty() && state.phase is SearchPhase.Idle
                state.copy(
                    query = restored.query,
                    filter = restored.filter,
                    favoritesOnly = restored.favoritesOnly,
                    selectedTagId = restored.selectedTagId,
                    sortField = restored.sortField,
                    sortDirection = restored.sortDirection,
                    phase = if (normalized.isEmpty()) SearchPhase.Idle else SearchPhase.Loading,
                    history = loadedHistory,
                )
            }
            if (shouldSearch) {
                lastRequestedQuery = normalized
                searchJob = viewModelScope.launch {
                    runSearch(normalized)
                }
            }
        } else {
            _uiState.update { it.copy(history = loadedHistory) }
        }
    }

    fun onQueryChange(rawQuery: String) {
        _uiState.update { it.copy(query = rawQuery) }
        val normalized = MediaSearchPolicy.normalizeQuery(rawQuery)
        if (normalized.isEmpty()) {
            resetToIdle()
            persistSession()
            return
        }
        if (normalized == lastRequestedQuery) {
            persistSession()
            return
        }
        lastRequestedQuery = normalized
        searchJob?.cancel()
        _uiState.update { it.copy(phase = SearchPhase.Loading) }
        persistSession()
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            runSearch(normalized)
        }
    }

    /** 键盘搜索动作：跳过剩余防抖时间立即查询并记录最近搜索。 */
    fun submitQuery() {
        val normalized = MediaSearchPolicy.normalizeQuery(_uiState.value.query)
        if (normalized.isEmpty()) {
            resetToIdle()
            persistSession()
            return
        }
        lastRequestedQuery = normalized
        searchJob?.cancel()
        recordHistoryIfEligible(normalized)
        persistSession()
        searchJob = viewModelScope.launch {
            runSearch(normalized)
        }
    }

    fun clearQuery() {
        _uiState.update { it.copy(query = "") }
        resetToIdle()
        persistSession()
    }

    /** 选择最近搜索条目：填入查询并立即执行，不等待防抖。 */
    fun onHistorySelect(rawQuery: String) {
        val normalized = MediaSearchPolicy.normalizeQuery(rawQuery)
        if (normalized.isEmpty()) return
        _uiState.update { it.copy(query = normalized, phase = SearchPhase.Loading) }
        lastRequestedQuery = normalized
        searchJob?.cancel()
        recordHistoryIfEligible(normalized)
        persistSession()
        searchJob = viewModelScope.launch {
            runSearch(normalized)
        }
    }

    /**
     * 返回或离开搜索页时清理会话：先记录当前有效查询到最近搜索，再取消在途查询、重置查询/筛选/标签/排序与结果并清空会话存储。
     * 晚于清理完成的旧会话读盘结果会被忽略，再次进入搜索页时以空闲空查询开始并自动聚焦输入框。
     */
    fun clearSessionOnLeave() {
        recordCurrentQueryToHistory()
        sessionCleared = true
        searchJob?.cancel()
        searchJob = null
        rebuildJob?.cancel()
        rebuildJob = null
        resultsRevision++
        lastRequestedQuery = ""
        rawResults = emptyList()
        removedHistorySnapshots.clear()
        clearedHistorySnapshot = null
        recentlyHiddenIds.clear()
        _uiState.update { state ->
            state.copy(
                query = "",
                filter = MediaSearchFilter.ALL,
                favoritesOnly = false,
                selectedTagId = null,
                sortField = MediaSearchPolicy.DEFAULT_SORT_FIELD,
                sortDirection = MediaSearchPolicy.DEFAULT_SORT_DIRECTION,
                phase = SearchPhase.Idle,
            )
        }
        persistSession()
    }

    override fun onCleared() {
        if (!sessionCleared) clearSessionOnLeave()
        super.onCleared()
    }

    /** 打开结果或离开搜索页时记录当前有效查询；短于 2 个码点的查询不写入。 */
    fun recordCurrentQueryToHistory() {
        val normalized = MediaSearchPolicy.normalizeQuery(_uiState.value.query)
        if (normalized.codePointCount(0, normalized.length) < MIN_HISTORY_QUERY_CODE_POINTS) return
        recordHistory(normalized)
    }

    fun removeHistoryItem(query: String) {
        val normalized = MediaSearchPolicy.normalizeQuery(query)
        if (normalized.isEmpty()) return
        val index = history.indexOfFirst { it.equals(normalized, ignoreCase = true) }
        if (index < 0) return
        val removedQuery = history[index]
        val updated = MediaSearchPolicy.removeHistory(history, removedQuery)
        if (updated == history) return
        // 后续删除、新增或清空都会使既有撤销失效，避免用旧快照覆盖新历史。
        removedHistorySnapshots.clear()
        clearedHistorySnapshot = null
        removedHistorySnapshots[removedQuery] = HistorySnapshot(query = removedQuery, index = index)
        persistHistory(updated)
        _uiState.update { it.copy(message = SearchMessage.HistoryRemoved(removedQuery)) }
    }

    /**
     * 撤销指定查询的搜索历史删除：仅把被删查询重插回原位置，不恢复整份旧快照，
     * 不会丢失后续记录或复活已清空/再次删除的条目；快照失效时静默忽略。
     */
    fun undoRemoveHistory(query: String? = null) {
        val requested = query?.trim()?.takeIf { it.isNotEmpty() }
        val targetKey = if (requested != null) {
            removedHistorySnapshots.keys.firstOrNull { it.equals(requested, ignoreCase = true) } ?: return
        } else {
            removedHistorySnapshots.keys.lastOrNull() ?: return
        }
        val snapshot = removedHistorySnapshots.remove(targetKey) ?: return
        clearedHistorySnapshot = null
        if (history.any { it.equals(snapshot.query, ignoreCase = true) }) return
        val insertIndex = snapshot.index.coerceIn(0, history.size)
        val restored = history.toMutableList().apply { add(insertIndex, snapshot.query) }
        persistHistory(restored.take(MediaSearchPolicy.DEFAULT_HISTORY_LIMIT))
    }

    /** 清空搜索历史：直接执行并保存会话内快照，撤销提示由页面带动作展示，进程被杀后失效。 */
    fun clearHistory() {
        removedHistorySnapshots.clear()
        if (history.isEmpty()) return
        clearedHistorySnapshot = history
        persistHistory(emptyList())
        _uiState.update { it.copy(message = SearchMessage.HistoryCleared(clearedHistorySnapshot?.size ?: 0)) }
    }

    /** 撤销最近一次清空搜索历史；无快照或历史已恢复时忽略。 */
    fun undoClearHistory() {
        val snapshot = clearedHistorySnapshot ?: return
        clearedHistorySnapshot = null
        if (history.isNotEmpty()) return
        persistHistory(snapshot.take(MediaSearchPolicy.DEFAULT_HISTORY_LIMIT))
    }

    /** 乐观切换收藏并写库；写库失败时回滚结果并给出提示。 */
    fun toggleFavorite(item: MediaItemEntity) {
        val current = rawResults.firstOrNull { it.id == item.id } ?: return
        if (!inFlightFavorites.add(current.id)) return
        val target = !current.isFavorite
        rawResults = rawResults.map { item ->
            if (item.id == current.id) item.copy(isFavorite = target) else item
        }
        rebuildResultsInBackground()
        viewModelScope.launchUiAction(
            tag = "SearchViewModel",
            action = "toggleFavorite",
            detail = { "mediaId=${current.id}" },
            onSuccess = {
                _uiState.update {
                    it.copy(message = SearchMessage.FavoriteUpdated(current.title, target))
                }
            },
            onFailure = {
                applyFavorite(current.id, !target)
                _uiState.update { it.copy(message = SearchMessage.FavoriteUpdateFailed) }
            },
            onFinally = { inFlightFavorites.remove(current.id) },
        ) {
            repository.setFavorite(current.id, target)
        }
    }

    /** 隐藏指定搜索结果：经 SearchUndoTransaction 在单事务内捕获前像并写 isHidden，成功后从当前结果与计数移除；同媒体防重复提交。 */
    fun hideResult(item: MediaItemEntity) {
        val current = rawResults.firstOrNull { it.id == item.id } ?: return
        val transaction = undo.transaction
        if (transaction == null) {
            AppLog.w("SearchViewModel", "hideResultSkippedWithoutUndoTransaction mediaId=${current.id}")
            _uiState.update { it.copy(message = SearchMessage.HideFailed) }
            return
        }
        if (!inFlightHides.add(current.id)) return
        val summary = undo.summaryFormatter.format(
            resId = R.string.search_message_hidden_format,
            args = listOf(current.title),
            quantity = null,
        )
        viewModelScope.launchUiAction(
            tag = "SearchViewModel",
            action = "hideResult",
            detail = { "mediaId=${current.id}" },
            onSuccess = {
                recentlyHiddenIds.add(current.id)
                rawResults = rawResults.filterNot { it.id == current.id }
                refreshResultsInCurrentCoroutine()
            },
            onFailure = {
                _uiState.update { it.copy(message = SearchMessage.HideFailed) }
            },
            onFinally = { inFlightHides.remove(current.id) },
        ) {
            transaction.perform(summary = summary, action = "hide_media") {
                captureUpdated(UndoTable.MEDIA_ITEMS, listOf(current.id))
                val hidden = repository.setHidden(current.id, hidden = true)
                check(hidden) { "隐藏搜索结果未写入" }
            }
        }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(message = null) }
    }

    fun onFilterSelect(filter: MediaSearchFilter) {
        if (_uiState.value.filter == filter) return
        _uiState.update { state -> state.copy(filter = filter) }
        persistSession()
        rebuildResultsInBackground()
    }

    /** 切换排序字段并即时重排当前结果；不重新查库，不改写搜索历史。 */
    fun setSortField(field: MediaSortField) {
        if (_uiState.value.sortField == field) return
        _uiState.update { state -> state.copy(sortField = field) }
        persistSession()
        rebuildResultsInBackground()
    }

    /** 切换升序/降序并即时重排当前结果；不重新查库，不改写搜索历史。 */
    fun setSortDirection(direction: SortDirection) {
        if (_uiState.value.sortDirection == direction) return
        _uiState.update { state -> state.copy(sortDirection = direction) }
        persistSession()
        rebuildResultsInBackground()
    }

    fun toggleSortDirection() {
        val next = if (_uiState.value.sortDirection == SortDirection.ASC) {
            SortDirection.DESC
        } else {
            SortDirection.ASC
        }
        setSortDirection(next)
    }

    fun toggleFavoritesOnly() {
        setFavoritesOnly(!_uiState.value.favoritesOnly)
    }

    fun setFavoritesOnly(enabled: Boolean) {
        if (_uiState.value.favoritesOnly == enabled) return
        _uiState.update { state -> state.copy(favoritesOnly = enabled) }
        persistSession()
        rebuildResultsInBackground()
    }

    /** 选择标签筛选；传入 null 或标签列表中已不存在的 id 时取消标签筛选。 */
    fun setTagFilter(tagId: Long?) {
        val validTagId = tagId?.takeIf { id -> _uiState.value.tags.any { it.id == id } }
        if (_uiState.value.selectedTagId == validTagId) return
        _uiState.update { state -> state.copy(selectedTagId = validTagId) }
        persistSession()
        rebuildResultsInBackground()
    }

    fun clearTagFilter() {
        setTagFilter(null)
    }

    /** 清除全部筛选（类型、仅收藏与标签），保留当前查询与搜索历史。 */
    fun clearFilters() {
        _uiState.update { state ->
            state.copy(
                filter = MediaSearchFilter.ALL,
                favoritesOnly = false,
                selectedTagId = null,
            )
        }
        persistSession()
        rebuildResultsInBackground()
    }

    fun retry() {
        val normalized = MediaSearchPolicy.normalizeQuery(_uiState.value.query)
        if (normalized.isEmpty()) {
            resetToIdle()
            return
        }
        lastRequestedQuery = normalized
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            runSearch(normalized)
        }
    }

    /**
     * 把媒体库最新条目同步回当前结果：播放返回后进度、观看状态、收藏或隐藏变化即时反映，
     * 保留当前筛选、排序与查询上下文，不重置筛选状态。
     */
    private suspend fun syncRawResultsWithLibrary(items: List<MediaItemEntity>) {
        val restoredIds = recentlyHiddenIds.filter { id -> items.any { item -> item.id == id } }
        if (restoredIds.isNotEmpty()) {
            recentlyHiddenIds -= restoredIds.toSet()
            if (MediaSearchPolicy.normalizeQuery(_uiState.value.query).isNotEmpty()) {
                retry()
            } else if (_uiState.value.phase is SearchPhase.Results) {
                rawResults = emptyList()
                resetToIdle()
            }
            return
        }
        if (rawResults.isEmpty() || _uiState.value.phase !is SearchPhase.Results) return
        val current = rawResults
        val updated = withContext(computationDispatcher) {
            val itemsById = items.associateBy { it.id }
            current.mapNotNull { item -> itemsById[item.id] }
        }
        if (updated == current) return
        rawResults = updated
        refreshResultsInCurrentCoroutine()
    }

    private fun resetToIdle() {
        searchJob?.cancel()
        rebuildJob?.cancel()
        rebuildJob = null
        resultsRevision++
        lastRequestedQuery = ""
        rawResults = emptyList()
        _uiState.update { it.copy(phase = SearchPhase.Idle) }
    }

    private suspend fun runSearch(normalizedQuery: String) {
        _uiState.update { it.copy(phase = SearchPhase.Loading) }
        val outcome = runUiAction(
            tag = "SearchViewModel",
            action = "searchItems",
            detail = { "query=$normalizedQuery" },
        ) {
            searchAndApplyResults(normalizedQuery)
        }
        if (outcome.isFailure) {
            currentCoroutineContext().ensureActive()
            if (!isCurrentQuery(normalizedQuery)) return
            _uiState.update { state ->
                state.copy(
                    phase = SearchPhase.Error(SearchError.Failed(detail = outcome.error?.message)),
                )
            }
        }
    }

    private suspend fun searchAndApplyResults(normalizedQuery: String) {
        val results = repository.searchItems(normalizedQuery)
        currentCoroutineContext().ensureActive()
        if (!isCurrentQuery(normalizedQuery)) return
        rawResults = results
        resultsRevision++
        val revision = resultsRevision
        var snapshot = _uiState.value
        var allowedIds = allowedMediaIdsFor(snapshot.selectedTagId)
        val tagsSnapshot = tagsByMedia
        val folderSnapshot = folderNames
        val folderSourceSnapshot = folderSourcePaths
        var phase = withContext(computationDispatcher) {
            buildResultsPhase(
                results = results,
                filter = snapshot.filter,
                favoritesOnly = snapshot.favoritesOnly,
                allowedMediaIds = allowedIds,
                sortField = snapshot.sortField,
                sortDirection = snapshot.sortDirection,
                tagsByMedia = tagsSnapshot,
                folderNames = folderSnapshot,
                folderSourcePaths = folderSourceSnapshot,
            )
        }
        currentCoroutineContext().ensureActive()
        if (!isCurrentQuery(normalizedQuery)) return
        val latest = _uiState.value
        if (
            latest.filter != snapshot.filter ||
            latest.favoritesOnly != snapshot.favoritesOnly ||
            latest.selectedTagId != snapshot.selectedTagId ||
            latest.sortField != snapshot.sortField ||
            latest.sortDirection != snapshot.sortDirection
        ) {
            snapshot = latest
            allowedIds = allowedMediaIdsFor(snapshot.selectedTagId)
            phase = withContext(computationDispatcher) {
                buildResultsPhase(
                    results = results,
                    filter = snapshot.filter,
                    favoritesOnly = snapshot.favoritesOnly,
                    allowedMediaIds = allowedIds,
                    sortField = snapshot.sortField,
                    sortDirection = snapshot.sortDirection,
                    tagsByMedia = tagsSnapshot,
                    folderNames = folderSnapshot,
                    folderSourcePaths = folderSourceSnapshot,
                )
            }
        }
        if (revision != resultsRevision) return
        _uiState.update { state ->
            if (!isCurrentQuery(normalizedQuery)) state else state.copy(phase = phase)
        }
    }

    private fun recordHistory(query: String) {
        val updated = MediaSearchPolicy.updateHistory(history, query)
        if (updated == history) return
        removedHistorySnapshots.clear()
        clearedHistorySnapshot = null
        persistHistory(updated)
    }

    private fun recordHistoryIfEligible(query: String) {
        val normalized = MediaSearchPolicy.normalizeQuery(query)
        if (normalized.codePointCount(0, normalized.length) < MIN_HISTORY_QUERY_CODE_POINTS) return
        recordHistory(normalized)
    }

    private fun persistSession() {
        val state = _uiState.value
        val normalized = MediaSearchPolicy.normalizeQuery(state.query)
        if (normalized.isEmpty()) {
            sessionStore.save(null)
        } else {
            sessionStore.save(
                SearchSession(
                    query = state.query,
                    filter = state.filter,
                    favoritesOnly = state.favoritesOnly,
                    selectedTagId = state.selectedTagId,
                    sortField = state.sortField,
                    sortDirection = state.sortDirection,
                ),
            )
        }
    }

    private fun persistHistory(updated: List<String>) {
        history = updated
        historyStore.save(updated)
        _uiState.update { it.copy(history = updated) }
    }

    private suspend fun applyFavorite(mediaId: Long, favorite: Boolean) {
        rawResults = rawResults.map { item ->
            if (item.id == mediaId) item.copy(isFavorite = favorite) else item
        }
        refreshResultsInCurrentCoroutine()
    }

    private fun isCurrentQuery(normalizedQuery: String): Boolean = MediaSearchPolicy.normalizeQuery(_uiState.value.query) == normalizedQuery

    private fun rebuildResultsInBackground() {
        rebuildJob?.cancel()
        rebuildJob = viewModelScope.launch {
            refreshResultsInCurrentCoroutine()
        }
    }

    private suspend fun refreshResultsInCurrentCoroutine() {
        val state = _uiState.value
        if (state.phase !is SearchPhase.Results) return
        resultsRevision++
        val revision = resultsRevision
        val rawSnapshot = rawResults
        val allowedMediaIds = allowedMediaIdsFor(state.selectedTagId)
        val tagsSnapshot = tagsByMedia
        val folderSnapshot = folderNames
        val folderSourceSnapshot = folderSourcePaths
        val phase = withContext(computationDispatcher) {
            buildResultsPhase(
                results = rawSnapshot,
                filter = state.filter,
                favoritesOnly = state.favoritesOnly,
                allowedMediaIds = allowedMediaIds,
                sortField = state.sortField,
                sortDirection = state.sortDirection,
                tagsByMedia = tagsSnapshot,
                folderNames = folderSnapshot,
                folderSourcePaths = folderSourceSnapshot,
            )
        }
        if (revision != resultsRevision) return
        _uiState.update { current ->
            if (current.phase is SearchPhase.Results) current.copy(phase = phase) else current
        }
    }

    private fun allowedMediaIdsFor(tagId: Long?): Set<Long>? = MediaBrowsePolicy.mediaIdsForTag(tagId, tagPairs)

    private fun MediaItemEntity.toSortKey(): MediaSortKey = MediaSortKey(
        id = id,
        fileName = fileName,
        addedAt = addedAt,
        durationMs = durationMs,
        sizeBytes = sizeBytes,
        positionMs = positionMs,
    )

    private suspend fun rebuildTagIndex() {
        val pairsSnapshot = tagPairs
        val tagsSnapshot = tagsById
        tagsByMedia = withContext(computationDispatcher) {
            pairsSnapshot.groupBy { pair -> pair.mediaId }
                .mapValues { (_, pairs) ->
                    TagPolicy.sortSummaries(pairs.mapNotNull { pair -> tagsSnapshot[pair.tagId] })
                }
        }
    }

    private fun buildResultsPhase(
        results: List<MediaItemEntity>,
        filter: MediaSearchFilter,
        favoritesOnly: Boolean,
        allowedMediaIds: Set<Long>?,
        sortField: MediaSortField,
        sortDirection: SortDirection,
        tagsByMedia: Map<Long, List<TagSummary>>,
        folderNames: Map<Long, String>,
        folderSourcePaths: Map<Long, String>,
    ): SearchPhase.Results {
        val filtered = results.filter { item ->
            MediaSearchPolicy.matchesFilter(
                mediaId = item.id,
                mediaType = item.mediaType,
                positionMs = item.positionMs,
                durationMs = item.durationMs,
                isFavorite = item.isFavorite,
                filter = filter,
                favoritesOnly = favoritesOnly,
                allowedMediaIds = allowedMediaIds,
                lastPlayedAt = item.lastPlayedAt,
            )
        }
        val sorted = MediaSearchPolicy.sortSearchResults(
            items = filtered,
            field = sortField,
            direction = sortDirection,
            toSortKey = { item -> item.toSortKey() },
        )
        val items = sorted.map { item ->
            val folderName = folderNames[item.folderId].orEmpty()
            SearchResultItem(
                item = item,
                locationLabel = MediaSearchPolicy.buildLocationLabel(
                    folderName = folderName,
                    parentPath = item.parentPath,
                ),
                tags = tagsByMedia[item.id].orEmpty(),
                isRootLocation = folderSourcePaths[item.folderId]?.isBlank() == true &&
                    item.parentPath.isBlank(),
            )
        }
        return SearchPhase.Results(
            items = items,
            unfilteredCount = results.size,
        )
    }

    companion object {
        private const val SEARCH_DEBOUNCE_MS = 200L
        private const val MIN_HISTORY_QUERY_CODE_POINTS = 2

        internal fun factory(
            repository: MediaRepository,
            historyStore: SearchHistoryStore,
            sessionStore: SearchSessionStore = SearchSessionStore.None,
            undoRepository: UndoRepository? = null,
            undoSummaryFormatter: SearchUndoSummaryFormatter? = null,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                SearchViewModel(
                    repository = repository,
                    historyStore = historyStore,
                    sessionStore = sessionStore,
                    undo = SearchUndoDependencies(
                        transaction = undoRepository?.let(::UndoRepositorySearchTransaction),
                        summaryFormatter = undoSummaryFormatter ?: defaultSearchUndoSummaryFormatter,
                    ),
                )
            }
        }

        fun factory(
            repository: MediaRepository,
            context: Context,
        ): ViewModelProvider.Factory = factory(
            repository = repository,
            historyStore = SharedPreferencesSearchHistoryStore(context),
            sessionStore = SharedPreferencesSearchSessionStore(context),
            undoRepository = (context.applicationContext as? OneFrameApplication)?.container?.undoRepository,
            undoSummaryFormatter = searchUndoSummaryFormatter(context = context.applicationContext),
        )
    }
}
