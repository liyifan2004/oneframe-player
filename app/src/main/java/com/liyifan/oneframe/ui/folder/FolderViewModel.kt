/*
[INPUT]: 依赖 androidx.lifecycle（ViewModel、ViewModelProvider、SavedStateHandle）、kotlinx.coroutines（Dispatchers、ExperimentalCoroutinesApi、flow 操作符含 combine 四源/flatMapLatest/catch/first）；依赖 R.string 的 folder_* 字符串资源；依赖 data（MediaRepository、ImportedFolderEntity、MediaItemEntity）；依赖 domain（RelativeFolderTree、FolderSearchPolicy、MediaBrowsePolicy、MediaSelectionPolicy、TagSummary 与排序/筛选类型）；依赖 ui.components（UiActionResult、runUiAction、launchUiAction）；依赖同包 FolderPreferences、FolderPreferencesStore、SharedPreferencesFolderPreferencesStore、FolderMessage（FolderUiState.kt）、FolderTagError、FolderTagController、FolderTitleController、FolderBrowseContent、FolderMediaActionController
[OUTPUT]: 导出 FolderViewModel、tagState（FolderTagUiState）与显示标题编辑入口 openTitleEditor/openTitleEditorForMedia/titleEditState/dismissTitleEditor/clearTitleEditError/renameMediaTitle、标签弹层入口 openTagDialog/openTagDialogForMedia/dismissTagDialog/toggleTagForSelected/createTagForSelected，以及排序筛选与多选批量操作方法（enterSelectionMode/setSortField/setSortDirection/setGridMode/setSearchQuery/toggleSearchRecursive/clearSearch/setTagFilter/clearFilters/toggleFavorite/deselectAll/hideMedia/removeMedia/hideSelectedMedia/removeSelectedMedia/retryLoad）与消息发送入口 postInfoMessage；messages 为 Channel 驱动的 Flow
[POS]: ui/folder 的状态持有者。初始化偏好读取与初始路径校验经共享 runUiAction 统一取消重抛与 AppLog 失败记录；偏好恢复与持久化并从 SavedStateHandle 恢复目录路径/搜索词/筛选与网格状态，创建即把当前路径写入 FOLDER_STATE_CURRENT_PATH 供导航层读取目录条目真实路径；folderContent 在后台经 FolderBrowseContent.computeFolderContent 计算当前目录直接子目录、直属媒体过滤排序与标签映射，选中集合独立叠加避免每次勾选重算；uiState 结合 repository.observeHiddenItems 按当前目录子树统计 hiddenCount；可见媒体选中/全选/标题编辑/标签弹层统一读取当前 uiState.items；批量收藏/观看/隐藏/移除委托 FolderMediaActionController 执行，撤销反馈由 data.undo 基座经全局提示通道发出；标签被删除回落筛选时发送「已清除筛选」提示；标题编辑与标签弹层分别委托 FolderTagController 与 FolderTitleController。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.domain.MediaSelectionPolicy
import com.liyifan.oneframe.domain.MediaSortField
import com.liyifan.oneframe.domain.MediaTypeFilter
import com.liyifan.oneframe.domain.PlaybackFilter
import com.liyifan.oneframe.domain.RelativeFolderTree
import com.liyifan.oneframe.domain.SortDirection
import com.liyifan.oneframe.domain.TagSummary
import com.liyifan.oneframe.ui.components.runUiAction
import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class FolderViewModel(
    private val repository: MediaRepository,
    private val folderId: Long,
    initialPath: String,
    private val preferencesStore: FolderPreferencesStore? = null,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val preferencesDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val savedStateHandle: SavedStateHandle? = null,
) : ViewModel() {
    private val savedSortField = savedStateHandle?.get<String>(STATE_SORT_FIELD)
    private val savedSortDirection = savedStateHandle?.get<String>(STATE_SORT_DIRECTION)
    private val savedGridMode = savedStateHandle?.get<Boolean>(STATE_GRID_MODE)
    private var sortFieldTouched = false
    private var sortDirectionTouched = false
    private var gridModeTouched = false
    private val currentPath = MutableStateFlow(
        RelativeFolderTree.normalizePath(
            savedStateHandle?.get<String>(FOLDER_STATE_CURRENT_PATH) ?: initialPath,
        ),
    )
    private val browseOptions = MutableStateFlow(
        BrowseOptions(
            sortField = parseSavedEnum(
                savedSortField,
                MediaSortField.entries,
                MediaSortField.NAME,
            ),
            sortDirection = parseSavedEnum(
                savedSortDirection,
                SortDirection.entries,
                SortDirection.ASC,
            ),
            gridMode = savedGridMode ?: true,
            playbackFilter = parseSavedEnum(
                savedStateHandle?.get<String>(STATE_PLAYBACK_FILTER),
                PlaybackFilter.entries,
                PlaybackFilter.ALL,
            ),
            mediaTypeFilter = parseSavedEnum(
                savedStateHandle?.get<String>(STATE_MEDIA_TYPE_FILTER),
                MediaTypeFilter.entries,
                MediaTypeFilter.ALL,
            ),
            onlyFavorites = savedStateHandle?.get<Boolean>(STATE_ONLY_FAVORITES) ?: false,
            selectedTagId = savedStateHandle?.get<Long>(STATE_TAG_ID),
            searchQuery = savedStateHandle?.get<String>(STATE_SEARCH_QUERY) ?: "",
            searchRecursive = savedStateHandle?.get<Boolean>(STATE_SEARCH_RECURSIVE) ?: false,
        ),
    )
    private val selectedIds = MutableStateFlow<Set<Long>>(emptySet())
    private val selectionModeEnabled = MutableStateFlow(false)
    private val selectionState = combine(selectedIds, selectionModeEnabled) { ids, mode ->
        SelectionState(ids = ids, mode = mode)
    }
    private val _messages = Channel<FolderMessage>(Channel.BUFFERED)
    private val tagSummaries = MutableStateFlow<List<TagSummary>>(emptyList())
    private val tagContext = combine(
        repository.tags.observeMediaTagPairs(),
        tagSummaries,
    ) { pairs, tags -> TagContext(pairs = pairs, tags = tags) }
    private val loadRetry = MutableStateFlow(0)
    private val folderItems = loadRetry.flatMapLatest {
        combine(
            repository.observeFolderById(folderId),
            repository.observeItemsByFolder(folderId),
        ) { folder, items -> FolderItems(folder = folder, items = items) }
            .catch { error ->
                AppLog.failure("Folder", "observeFolder", error, "folderId=$folderId")
                emit(FolderItems(failed = true))
            }
    }
    private val tagController = FolderTagController(repository, viewModelScope) { message ->
        postMessage(message)
    }
    private val titleController = FolderTitleController(
        repository = repository,
        scope = viewModelScope,
        messageSink = { message -> postMessage(message) },
        onRenamed = { clearSelection() },
    )

    init {
        // 创建即写入当前路径，保证从目录进入播放页后导航层可读取同一路径判断能否复用目录条目。
        savedStateHandle?.let { handle ->
            if (handle.get<String>(FOLDER_STATE_CURRENT_PATH) != currentPath.value) {
                handle[FOLDER_STATE_CURRENT_PATH] = currentPath.value
            }
        }
        viewModelScope.launch {
            val loadedOutcome = runUiAction(
                tag = "Folder",
                action = "loadPreferences",
            ) {
                withContext(preferencesDispatcher) { preferencesStore?.load() }
            }
            val loadedPreferences = (
                if (loadedOutcome.isSuccess) loadedOutcome.value else null
                ) ?: FolderPreferences()
            applyLoadedPreferences(loadedPreferences)
        }
        viewModelScope.launch {
            val requestedPath = currentPath.value
            if (requestedPath.isNotEmpty()) {
                val pathOutcome = runUiAction(
                    tag = "Folder",
                    action = "resolveInitialPath",
                    detail = { "folderId=$folderId" },
                ) {
                    val folder = repository.observeFolderById(folderId).first()
                    if (folder == null) null else repository.observeItemsByFolder(folderId).first()
                }
                val items = if (pathOutcome.isSuccess) pathOutcome.value else null
                if (items != null) {
                    val resolved = resolveFolderInitialPath(requestedPath, items.map { it.parentPath })
                    if (resolved != requestedPath) {
                        if (currentPath.value == requestedPath) {
                            currentPath.value = resolved
                            persistState()
                            postMessage(FolderMessage.LocalizedInfo(R.string.folder_path_fallback_root))
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            repository.tags.observeSummaries().collect { summaries ->
                tagSummaries.value = summaries
                val selectedTagId = browseOptions.value.selectedTagId
                if (selectedTagId != null && summaries.none { tag -> tag.id == selectedTagId }) {
                    browseOptions.update { options ->
                        if (options.selectedTagId == selectedTagId) {
                            options.copy(selectedTagId = null)
                        } else {
                            options
                        }
                    }
                    if (browseOptions.value.selectedTagId == null) {
                        postMessage(FolderMessage.LocalizedInfo(R.string.folder_tag_filter_removed))
                    }
                }
            }
        }
    }

    /** 批量操作结果的单次提示消息，由目录页以 Snackbar 展示。 */
    val messages: Flow<FolderMessage> = _messages.receiveAsFlow()

    private fun postMessage(message: FolderMessage) {
        if (_messages.trySend(message).isFailure) {
            AppLog.w("Folder", "messageDropped: $message")
        }
    }

    private val mediaActions = FolderMediaActionController(
        repository = repository,
        scope = viewModelScope,
        currentState = { uiState.value },
        clearSelection = { clearSelection() },
        postMessage = { message -> postMessage(message) },
    )

    /** 多选批量打标签弹层状态。 */
    val tagState: StateFlow<FolderTagUiState> = tagController.state

    /** 单条媒体显示标题编辑弹窗状态。 */
    val titleEditState: StateFlow<FolderTitleEditState> = titleController.state

    /** 向目录页 Snackbar 消息通道发送一条普通提示。 */
    fun postInfoMessage(text: String) {
        postMessage(FolderMessage.Info(text))
    }

    /**
     * 与选中集合无关的目录内容：仅在文件夹条目、路径、浏览选项或标签上下文变化时重算过滤排序与标签映射。
     */
    private val folderContent: Flow<FolderContent> = combine(
        folderItems,
        currentPath,
        browseOptions,
        tagContext,
    ) { folderAndItems, path, options, tagContextValue ->
        computeFolderContent(
            folderAndItems = folderAndItems,
            path = path,
            options = options,
            tagContextValue = tagContextValue,
        )
    }.flowOn(computeDispatcher)

    private val hiddenItems: StateFlow<List<MediaItemEntity>> = repository.observeHiddenItems()
        .catch { error ->
            AppLog.failure("Folder", "observeHiddenItems", error, "folderId=$folderId")
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList(),
        )

    val uiState: StateFlow<FolderUiState> = combine(
        folderContent,
        selectionState,
        hiddenItems,
    ) { content, rawSelection, hiddenItemsValue ->
        val hiddenCountValue = hiddenItemsValue.count { item ->
            item.folderId == folderId &&
                RelativeFolderTree.isWithinDirectory(item.parentPath, content.normalizedPath)
        }
        val options = content.options
        if (content.failed) {
            FolderUiState(
                isLoading = false,
                loadFailed = true,
                currentPath = content.currentPath,
                sortField = options.sortField,
                sortDirection = options.sortDirection,
                gridMode = options.gridMode,
                playbackFilter = options.playbackFilter,
                mediaTypeFilter = options.mediaTypeFilter,
                onlyFavorites = options.onlyFavorites,
                selectedTagId = content.effectiveTagId,
                tags = content.tags,
                searchQuery = options.searchQuery,
                searchRecursive = options.searchRecursive,
            )
        } else if (content.folder == null) {
            FolderUiState(
                isLoading = false,
                notFound = true,
                currentPath = content.currentPath,
                sortField = options.sortField,
                sortDirection = options.sortDirection,
                gridMode = options.gridMode,
                playbackFilter = options.playbackFilter,
                mediaTypeFilter = options.mediaTypeFilter,
                onlyFavorites = options.onlyFavorites,
                selectedTagId = content.effectiveTagId,
                tags = content.tags,
                searchQuery = options.searchQuery,
                searchRecursive = options.searchRecursive,
            )
        } else {
            val selectionTargets = content.filteredItems.map { it.toSelectionTarget() }
            val visibleSelectedIds = MediaSelectionPolicy.retainSelectable(
                selectedIds = rawSelection.ids,
                targets = selectionTargets,
            )
            FolderUiState(
                isLoading = false,
                folder = content.folder,
                currentPath = content.normalizedPath,
                subfolders = content.subfolders,
                items = content.filteredItems,
                allItems = content.allItems,
                totalMediaCount = content.allItems.size,
                sortField = options.sortField,
                sortDirection = options.sortDirection,
                gridMode = options.gridMode,
                playbackFilter = options.playbackFilter,
                mediaTypeFilter = options.mediaTypeFilter,
                onlyFavorites = options.onlyFavorites,
                selectedTagId = content.effectiveTagId,
                tags = content.tags,
                tagsByMediaId = content.tagsByMediaId,
                searchQuery = options.searchQuery,
                searchRecursive = options.searchRecursive,
                mediaInDirectoryCount = content.directoryItemCount,
                selectedIds = visibleSelectedIds,
                selectionMode = rawSelection.mode,
                hiddenCount = hiddenCountValue,
            )
        }
    }.flowOn(computeDispatcher).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = FolderUiState(
            currentPath = currentPath.value,
            sortField = browseOptions.value.sortField,
            sortDirection = browseOptions.value.sortDirection,
            gridMode = browseOptions.value.gridMode,
        ),
    )

    /** 重新订阅媒体库 Flow；用于加载失败后的重试。 */
    fun retryLoad() {
        loadRetry.update { it + 1 }
    }

    fun openDirectory(path: String) {
        val normalized = RelativeFolderTree.normalizePath(path)
        if (normalized == currentPath.value) return
        currentPath.value = normalized
        resetSearchAndSelection()
        persistState()
    }

    /** 返回上一级相对目录；已在根目录时返回 false。 */
    fun navigateUp(): Boolean {
        val current = currentPath.value
        if (current.isEmpty()) return false
        currentPath.value = RelativeFolderTree.parentDirectory(current)
        resetSearchAndSelection()
        persistState()
        return true
    }

    /** 更新当前文件夹内搜索关键词；切换关键词时清空选择，空白关键词回退正常目录浏览。 */
    fun setSearchQuery(query: String) {
        if (browseOptions.value.searchQuery == query) return
        browseOptions.update { it.copy(searchQuery = query) }
        clearSelection()
        persistState()
    }

    /** 切换是否递归搜索子文件夹；切换时清空选择，避免批量操作作用于不可见结果。 */
    fun toggleSearchRecursive() {
        browseOptions.update { it.copy(searchRecursive = !it.searchRecursive) }
        clearSelection()
        persistState()
    }

    /** 清除搜索关键词并清空选择，返回正常目录浏览；空白关键词时保持现状。 */
    fun clearSearch() {
        if (browseOptions.value.searchQuery.isEmpty()) return
        browseOptions.update { it.copy(searchQuery = "") }
        clearSelection()
        persistState()
    }

    fun setSortField(field: MediaSortField) {
        sortFieldTouched = true
        browseOptions.update { it.copy(sortField = field) }
        persistPreferences()
        persistState()
    }

    fun setSortDirection(direction: SortDirection) {
        sortDirectionTouched = true
        browseOptions.update { it.copy(sortDirection = direction) }
        persistPreferences()
        persistState()
    }

    /** 切换网格/列表视图并持久化；true 为网格，false 为列表。 */
    fun setGridMode(gridMode: Boolean) {
        gridModeTouched = true
        if (browseOptions.value.gridMode == gridMode) return
        browseOptions.update { it.copy(gridMode = gridMode) }
        persistPreferences()
        persistState()
    }

    /** 合并异步加载的偏好：仅填充未被 SavedStateHandle 或用户操作覆盖的字段。 */
    private fun applyLoadedPreferences(loaded: FolderPreferences) {
        browseOptions.update { options ->
            options.copy(
                sortField = if (!sortFieldTouched && savedSortField == null) {
                    loaded.sortField
                } else {
                    options.sortField
                },
                sortDirection = if (!sortDirectionTouched && savedSortDirection == null) {
                    loaded.sortDirection
                } else {
                    options.sortDirection
                },
                gridMode = if (!gridModeTouched && savedGridMode == null) {
                    loaded.gridMode
                } else {
                    options.gridMode
                },
            )
        }
    }

    fun setPlaybackFilter(filter: PlaybackFilter) {
        if (browseOptions.value.playbackFilter == filter) return
        browseOptions.update { it.copy(playbackFilter = filter) }
        clearSelection()
        persistState()
    }

    fun setMediaTypeFilter(filter: MediaTypeFilter) {
        if (browseOptions.value.mediaTypeFilter == filter) return
        browseOptions.update { it.copy(mediaTypeFilter = filter) }
        clearSelection()
        persistState()
    }

    fun setOnlyFavorites(enabled: Boolean) {
        if (browseOptions.value.onlyFavorites == enabled) return
        browseOptions.update { it.copy(onlyFavorites = enabled) }
        clearSelection()
        persistState()
    }

    /** 设置标签筛选；null 清除标签筛选，切换时清空选择。 */
    fun setTagFilter(tagId: Long?) {
        if (browseOptions.value.selectedTagId == tagId) return
        browseOptions.update { it.copy(selectedTagId = tagId) }
        clearSelection()
        persistState()
    }

    /** 切换条目收藏标记并写库；同一媒体写库进行中时忽略重复点击，失败提示重试。 */
    fun toggleFavorite(item: MediaItemEntity) = mediaActions.toggleFavorite(item)

    /** 仅清空筛选条件（含标签筛选），保留排序设置。 */
    fun clearFilters() {
        browseOptions.update {
            it.copy(
                playbackFilter = PlaybackFilter.ALL,
                mediaTypeFilter = MediaTypeFilter.ALL,
                onlyFavorites = false,
                selectedTagId = null,
            )
        }
        clearSelection()
        persistState()
    }

    /** 进入多选模式（允许零选中），由顶栏「选择」入口调用。 */
    fun enterSelectionMode() {
        selectionModeEnabled.value = true
    }

    /** 切换当前可见媒体的选中状态；长按或选择模式下点按调用，并自动进入多选模式。 */
    fun toggleSelection(id: Long) {
        val target = uiState.value.items
            .firstOrNull { it.id == id }
            ?.toSelectionTarget()
            ?: return
        selectionModeEnabled.value = true
        selectedIds.update { current ->
            MediaSelectionPolicy.toggle(current, target)
        }
    }

    /** 全选当前可见的全部媒体条目并保持多选模式。 */
    fun selectAll() {
        val targets = uiState.value.items.map { it.toSelectionTarget() }
        if (targets.isEmpty()) return
        selectionModeEnabled.value = true
        selectedIds.value = MediaSelectionPolicy.selectAll(targets)
    }

    /** 只清空已选条目并保持多选模式，供操作栏「取消全选」使用。 */
    fun deselectAll() {
        selectedIds.value = emptySet()
    }

    /** 清空多选集合并退出多选模式，同时关闭打标签与编辑标题弹层并清理临时状态。 */
    fun clearSelection() {
        selectedIds.value = emptySet()
        selectionModeEnabled.value = false
        tagController.reset()
        titleController.reset()
    }

    /** 为当前恰好选中的单个可见媒体打开标题编辑弹窗；仅选中单个媒体时生效。 */
    fun openTitleEditor() {
        val state = uiState.value
        val visibleItems = state.items
        val mediaIds = MediaSelectionPolicy.selectedMediaIds(
            state.selectedIds,
            visibleItems.map { it.toSelectionTarget() },
        )
        if (mediaIds.size != 1) return
        val mediaId = mediaIds.single()
        val item = visibleItems.firstOrNull { it.id == mediaId } ?: return
        titleController.open(mediaId = item.id, title = item.title, fileName = item.fileName)
    }

    /** 直接为单个媒体打开标题编辑弹窗，不要求先进入多选；与批量编辑共用同一控制器。 */
    fun openTitleEditorForMedia(mediaId: Long) {
        val item = uiState.value.allItems.firstOrNull { it.id == mediaId } ?: return
        titleController.open(mediaId = item.id, title = item.title, fileName = item.fileName)
    }

    /** 关闭标题编辑弹窗并清理临时状态；保存中忽略关闭请求。 */
    fun dismissTitleEditor() = titleController.dismiss()

    /** 清除标题编辑弹窗内的服务端结果错误。 */
    fun clearTitleEditError() = titleController.clearError()

    /** 提交标题编辑；成功后关闭弹窗、清空多选并发送「标题已更新」消息，失败保留弹窗并显示错误。 */
    fun renameMediaTitle(newTitle: String) = titleController.rename(newTitle)

    /** 为当前可见选中媒体打开标签弹层；没有选中项时不操作。 */
    fun openTagDialog() {
        val state = uiState.value
        val mediaIds = MediaSelectionPolicy.selectedMediaIds(
            state.selectedIds,
            state.items.map { it.toSelectionTarget() },
        )
        if (mediaIds.isEmpty()) return
        tagController.open(mediaIds)
    }

    /** 直接为单个媒体打开标签弹层，不改动多选集合。 */
    fun openTagDialogForMedia(mediaId: Long) {
        if (mediaId <= 0L) return
        tagController.open(listOf(mediaId))
    }

    /** 关闭标签弹层并清理临时状态，保留当前选择。 */
    fun dismissTagDialog() {
        tagController.dismiss()
    }

    /** 切换单个标签在所选媒体集合上的关联状态；写库失败回滚并提示。 */
    fun toggleTagForSelected(tagId: Long) {
        tagController.toggleTag(tagId)
    }

    /** 在标签弹层内快速新建标签并自动关联到当前所选媒体。 */
    fun createTagForSelected(rawName: String, onResult: (FolderTagError?) -> Unit) {
        tagController.createTag(rawName, onResult)
    }

    /** 退出多选模式的语义别名，供系统返回键与关闭按钮调用。 */
    fun exitSelection() = clearSelection()

    /**
     * 把当前可见选中项批量设为 [favorite]。
     * 成功后清空选择并发出结果消息；写库失败保留选择并提示重试。
     */
    fun setSelectedFavorite(favorite: Boolean) = mediaActions.setSelectedFavorite(favorite)

    /** 把当前可见选中项批量标记为未观看：进度归零并移出历史，清空选择并提示结果。 */
    fun resetSelectedWatched() = mediaActions.resetSelectedWatched()

    /** 把当前可见选中项批量标记为已看完：写 positionMs=durationMs 并清空选择，失败提示重试。 */
    fun markSelectedWatched() = mediaActions.markSelectedWatched()

    /**
     * 把当前可见选中项批量设为隐藏（仅改 isHidden，不删库与原始文件）。
     * 成功后清空选择，可撤销反馈由基座全局提示发出；写库失败保留选择并提示重试。
     */
    fun hideSelectedMedia() = mediaActions.hideSelectedMedia()

    /** 隐藏单个媒体（不要求进入多选）；与批量隐藏共用数据层可逆方法。 */
    fun hideMedia(mediaId: Long) = hideMediaIds(listOf(mediaId))

    private fun hideMediaIds(ids: List<Long>) = mediaActions.hideMediaIds(ids)

    /**
     * 从媒体库批量移除当前可见选中的媒体条目。
     * 成功后清空选择，可撤销反馈由基座全局提示发出；移除失败保留选择并提示重试。
     */
    fun removeSelectedMedia() = mediaActions.removeSelectedMedia()

    /** 从媒体库移除单个媒体条目（不要求进入多选）；与批量移除共用可逆移除管线。 */
    fun removeMedia(mediaId: Long) = removeMediaIds(listOf(mediaId))

    private fun removeMediaIds(mediaIds: List<Long>) = mediaActions.removeMediaIds(mediaIds)

    private fun persistPreferences() {
        val options = browseOptions.value
        val preferences = FolderPreferences(options.sortField, options.sortDirection, options.gridMode)
        runCatching { preferencesStore?.save(preferences) }
    }

    private fun persistState() {
        val handle = savedStateHandle ?: return
        val options = browseOptions.value
        handle[FOLDER_STATE_CURRENT_PATH] = currentPath.value
        handle[STATE_SORT_FIELD] = options.sortField.name
        handle[STATE_SORT_DIRECTION] = options.sortDirection.name
        handle[STATE_GRID_MODE] = options.gridMode
        handle[STATE_PLAYBACK_FILTER] = options.playbackFilter.name
        handle[STATE_MEDIA_TYPE_FILTER] = options.mediaTypeFilter.name
        handle[STATE_ONLY_FAVORITES] = options.onlyFavorites
        handle[STATE_TAG_ID] = options.selectedTagId
        handle[STATE_SEARCH_QUERY] = options.searchQuery
        handle[STATE_SEARCH_RECURSIVE] = options.searchRecursive
    }

    private fun resetSearchAndSelection() {
        browseOptions.update { it.copy(searchQuery = "") }
        clearSelection()
    }

    companion object {
        fun factory(
            repository: MediaRepository,
            folderId: Long,
            initialPath: String,
            preferencesStore: FolderPreferencesStore? = null,
            savedStateHandle: SavedStateHandle? = null,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                val store = preferencesStore
                    ?: application?.let { SharedPreferencesFolderPreferencesStore(it) }
                FolderViewModel(
                    repository = repository,
                    folderId = folderId,
                    initialPath = initialPath,
                    preferencesStore = store,
                    savedStateHandle = savedStateHandle,
                )
            }
        }

        private const val STATE_SORT_FIELD = "folder_sort_field"
        private const val STATE_SORT_DIRECTION = "folder_sort_direction"
        private const val STATE_GRID_MODE = "folder_grid_mode"
        private const val STATE_PLAYBACK_FILTER = "folder_playback_filter"
        private const val STATE_MEDIA_TYPE_FILTER = "folder_media_type_filter"
        private const val STATE_ONLY_FAVORITES = "folder_only_favorites"
        private const val STATE_TAG_ID = "folder_tag_id"
        private const val STATE_SEARCH_QUERY = "folder_search_query"
        private const val STATE_SEARCH_RECURSIVE = "folder_search_recursive"
    }
}
