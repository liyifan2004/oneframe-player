/*
[INPUT]: 依赖 androidx.lifecycle（ViewModel、ViewModelProvider、viewModelScope、SavedStateHandle、initializer、viewModelFactory、createSavedStateHandle）、androidx.annotation（StringRes、PluralsRes）、android.content.Context、OneFrameApplication、util.withAppLocale、kotlinx.coroutines（CoroutineDispatcher、Dispatchers）与 kotlinx.coroutines.flow（SharingStarted、StateFlow、MutableStateFlow、combine、flowOn、stateIn、collect、update）、R.string 与 R.plurals 的 favorites_* 资源；依赖 data.MediaRepository、MediaItemEntity、ImportedFolderEntity、data.undo（UndoRepository、UndoTable）；依赖 domain（HomeLibraryPolicy、FavoritesKey、FavoritesFilter、FavoritesStats、MediaSortField、SortDirection、TagPolicy、TagSummary、MediaTagPair）；依赖 ui.notice（AppNotice、AppNoticeBus、AppNoticeTone）与 ui.components.launchUiAction
[OUTPUT]: 导出 FavoritesViewModel（可选 SavedStateHandle 持久化筛选类型、标签 id 与排序）、FavoritesUiState（Loading / Error / Ready，含 filter、selectedTagId、tags、sortField、sortDirection、allFavoritesCount、hiddenFavoritesCount、totalFavoritesCount）、FavoritesTextResources 资源解析接口、FavoriteEntry 与 FavoriteGroup（含结构化 isLibraryRoot）
[POS]: ui/favorites 的状态持有者。注入 computationDispatcher（默认 Dispatchers.Default）与可选 SavedStateHandle，将收藏筛选排序分组与统计的派生（contentState，仅依赖收藏、文件夹、浏览选项与标签上下文）与 uiState 链经 flowOn(computationDispatcher) 移出主线程，筛选类型、标签 id、排序字段与排序方向经 SavedStateHandle 持久化并在进程重建后恢复；标签摘要与标签关联流同受 retryTrigger.flatMapLatest 驱动，retryLoad 同时重启收藏/文件夹与标签收集；标签删除时自动回落未选标签；用 HomeLibraryPolicy.filterFavorites 生成筛选并排序的收藏项、favoritesStats 按当前标签筛选范围汇总总数与类型计数、groupFavoritesByLocation 生成位置分组并按文件夹 sourcePath 为空且 parentPath 为空写入结构化 isLibraryRoot；Ready.allFavoritesCount 保留未筛选可见收藏总数供空库判定、hiddenFavoritesCount 记录隐藏中的收藏数量与 totalFavoritesCount 提供全量计数；排序变更仅在内存重算不查库；取消收藏（单条与批量）、隐藏收藏与清除全部收藏（含隐藏中的收藏）全部经 undoRepository.perform 单事务执行并 captureUpdated UndoTable.MEDIA_ITEMS 捕获前像，撤销提示由全局 RepositoryUndoOfferSource 展示；全部一次性写库动作经共享 launchUiAction 统一取消重抛、AppLog 失败记录、在途清理与失败提示投递；提示经注入的 noticeSink 投递 AppNotice（默认 AppNoticeBus.post），文案经 FavoritesTextResources 按当前应用语言解析；收藏数据流异常捕获为 Error 状态并支持 retryLoad 重订阅（参考 Home/Hidden）。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.favorites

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
import com.liyifan.oneframe.data.undo.UndoRepository
import com.liyifan.oneframe.data.undo.UndoTable
import com.liyifan.oneframe.domain.FavoritesFilter
import com.liyifan.oneframe.domain.FavoritesKey
import com.liyifan.oneframe.domain.FavoritesStats
import com.liyifan.oneframe.domain.HomeLibraryPolicy
import com.liyifan.oneframe.domain.MediaSortField
import com.liyifan.oneframe.domain.MediaTagPair
import com.liyifan.oneframe.domain.SortDirection
import com.liyifan.oneframe.domain.TagPolicy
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/** 资源文案解析入口：生产实现按当前应用语言读取 Android 资源，单测可注入替身。 */
internal interface FavoritesTextResources {
    fun string(@StringRes resId: Int, vararg args: Any): String

    fun quantity(@PluralsRes resId: Int, quantity: Int, vararg args: Any): String
}

/** 生产实现：每次按当前应用语言包装 Context 后解析字符串与复数资源。 */
internal class AndroidFavoritesTextResources(
    private val context: Context,
) : FavoritesTextResources {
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

data class FavoriteEntry(
    val item: MediaItemEntity,
    val locationLabel: String,
    val tags: List<TagSummary> = emptyList(),
    /** 所在位置是否为媒体库根部（文件夹名与相对路径均为空），由结构化字段判定而非比较本地化文案。 */
    val isLibraryRoot: Boolean = false,
)

data class FavoriteGroup(
    val key: String,
    val locationLabel: String,
    val entries: List<FavoriteEntry>,
    /** 分组位置是否为媒体库根部（文件夹名与相对路径均为空）。 */
    val isLibraryRoot: Boolean = false,
)

sealed interface FavoritesUiState {
    data object Loading : FavoritesUiState
    data object Error : FavoritesUiState
    data class Ready(
        val groups: List<FavoriteGroup>,
        val stats: FavoritesStats = FavoritesStats(0, 0, 0),
        val filter: FavoritesFilter = FavoritesFilter.ALL,
        /** 当前生效的标签筛选 id；null 表示不按标签筛选。 */
        val selectedTagId: Long? = null,
        /** 可供筛选的标签摘要列表，来自 repository.tags.observeSummaries，按名称自然序。 */
        val tags: List<TagSummary> = emptyList(),
        val sortField: MediaSortField = MediaSortField.NAME,
        val sortDirection: SortDirection = SortDirection.ASC,
        /** 未应用标签筛选时的全部可见收藏数量，用于区分空库与筛选无结果。 */
        val allFavoritesCount: Int = 0,
        /** 隐藏媒体中仍标记为收藏的数量，用于清除全部计数与提示说明。 */
        val hiddenFavoritesCount: Int = 0,
    ) : FavoritesUiState {
        /** 当前是否启用了标签筛选。 */
        val tagFilterActive: Boolean
            get() = selectedTagId != null

        /** 全部收藏总数：可见收藏加隐藏中的收藏，供清除全部入口与计数。 */
        val totalFavoritesCount: Int
            get() = allFavoritesCount + hiddenFavoritesCount
    }
}

private data class FavoritesBrowseOptions(
    val filter: FavoritesFilter = FavoritesFilter.ALL,
    val selectedTagId: Long? = null,
    val sortField: MediaSortField = MediaSortField.NAME,
    val sortDirection: SortDirection = SortDirection.ASC,
)

private data class FavoritesSource(
    val favorites: List<MediaItemEntity>,
    val folders: List<ImportedFolderEntity>,
)

private data class FavoritesTagContext(
    val pairs: List<MediaTagPair>,
    val tags: List<TagSummary>,
)

private sealed interface FavoritesLoad {
    data object Loading : FavoritesLoad
    data object Error : FavoritesLoad
    data class Data(val source: FavoritesSource) : FavoritesLoad
}

private sealed interface FavoritesContent {
    data object Loading : FavoritesContent
    data object Error : FavoritesContent
    data class Ready(val state: FavoritesUiState.Ready) : FavoritesContent
}

@OptIn(ExperimentalCoroutinesApi::class)
class FavoritesViewModel internal constructor(
    private val repository: MediaRepository,
    private val undoRepository: UndoRepository,
    private val texts: FavoritesTextResources,
    private val noticeSink: (AppNotice) -> Unit = AppNoticeBus::post,
    private val computationDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val savedStateHandle: SavedStateHandle? = null,
) : ViewModel() {
    private val browseOptions = MutableStateFlow(initialBrowseOptions(savedStateHandle))
    private val tagSummaries = MutableStateFlow<List<TagSummary>>(emptyList())
    private val inFlightFavorites = mutableSetOf<Long>()
    private val inFlightHides = mutableSetOf<Long>()

    @Volatile
    private var allFavoriteIds: List<Long> = emptyList()
    private val hiddenFavoriteIds = MutableStateFlow<List<Long>>(emptyList())
    private var clearingAll = false
    private val retryTrigger = MutableStateFlow(0)
    private val source = retryTrigger.flatMapLatest {
        combine(
            repository.observeFavorites(),
            repository.observeFolders(),
        ) { favorites, folders ->
            FavoritesSource(favorites = favorites, folders = folders)
        }.map<FavoritesSource, FavoritesLoad> { sourceValue ->
            allFavoriteIds = sourceValue.favorites.map { item -> item.id }
            FavoritesLoad.Data(sourceValue)
        }
            .onStart { emit(FavoritesLoad.Loading) }
            .catch { error ->
                AppLog.failure("FavoritesViewModel", "observeFavorites", error)
                emit(FavoritesLoad.Error)
            }
    }
    private val tagContext = retryTrigger.flatMapLatest {
        combine(
            repository.tags.observeMediaTagPairs().catch { error ->
                AppLog.failure("FavoritesViewModel", "observeMediaTagPairs", error)
                emit(emptyList())
            },
            tagSummaries,
        ) { pairs, tags ->
            FavoritesTagContext(pairs = pairs, tags = tags)
        }
    }

    init {
        viewModelScope.launchUiAction(
            tag = "FavoritesViewModel",
            action = "trackHiddenFavoriteIds",
        ) {
            repository.observeHiddenItems().collect { hiddenItems ->
                hiddenFavoriteIds.value = hiddenItems
                    .filter { item -> item.isFavorite }
                    .map { item -> item.id }
            }
        }
        viewModelScope.launchUiAction(
            tag = "FavoritesViewModel",
            action = "observeTags",
        ) {
            retryTrigger.flatMapLatest {
                repository.tags.observeSummaries().catch { error ->
                    AppLog.failure("FavoritesViewModel", "observeTags", error)
                    emit(emptyList())
                }
            }.collect { summaries ->
                tagSummaries.value = summaries
                val selectedTagId = browseOptions.value.selectedTagId
                if (selectedTagId != null && summaries.none { tag -> tag.id == selectedTagId }) {
                    browseOptions.update { options ->
                        if (options.selectedTagId == selectedTagId) {
                            savedStateHandle?.set<Long?>(KEY_TAG_ID, null)
                            options.copy(selectedTagId = null)
                        } else {
                            options
                        }
                    }
                }
            }
        }
    }

    private val contentState = combine(
        source,
        browseOptions,
        tagContext,
    ) { load, options, tagContextValue ->
        when (load) {
            FavoritesLoad.Loading -> FavoritesContent.Loading
            FavoritesLoad.Error -> FavoritesContent.Error
            is FavoritesLoad.Data -> {
                val effectiveTagId = options.selectedTagId?.takeIf { tagId ->
                    tagContextValue.tags.any { tag -> tag.id == tagId }
                }
                FavoritesContent.Ready(
                    buildReadyState(
                        favorites = load.source.favorites,
                        folders = load.source.folders,
                        options = options,
                        effectiveTagId = effectiveTagId,
                        tagContext = tagContextValue,
                    ),
                )
            }
        }
    }.flowOn(computationDispatcher)

    val uiState: StateFlow<FavoritesUiState> =
        combine(
            contentState,
            hiddenFavoriteIds,
        ) { content, hiddenFavorites ->
            when (content) {
                FavoritesContent.Loading -> FavoritesUiState.Loading
                FavoritesContent.Error -> FavoritesUiState.Error
                is FavoritesContent.Ready -> content.state.copy(
                    hiddenFavoritesCount = hiddenFavorites.size,
                )
            }
        }.flowOn(computationDispatcher).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = FavoritesUiState.Loading,
        )

    /** 重新订阅收藏、文件夹与标签流；加载失败后由页面重试调用。 */
    fun retryLoad() {
        retryTrigger.update { it + 1 }
    }

    fun setFilter(next: FavoritesFilter) {
        browseOptions.update { options ->
            if (options.filter == next) {
                options
            } else {
                savedStateHandle?.set(KEY_FILTER, next.name)
                options.copy(filter = next)
            }
        }
    }

    /** 选择标签筛选；传入 null 或标签列表中已不存在的 id 时取消标签筛选。 */
    fun setTagFilter(tagId: Long?) {
        val validTagId = tagId?.takeIf { id -> tagSummaries.value.any { tag -> tag.id == id } }
        browseOptions.update { options ->
            if (options.selectedTagId == validTagId) {
                options
            } else {
                savedStateHandle?.set<Long?>(KEY_TAG_ID, validTagId)
                options.copy(selectedTagId = validTagId)
            }
        }
    }

    /** 切换排序字段并即时重排当前收藏；仅在内存重算，不查库。 */
    fun setSortField(field: MediaSortField) {
        browseOptions.update { options ->
            if (options.sortField == field) {
                options
            } else {
                savedStateHandle?.set(KEY_SORT_FIELD, field.name)
                options.copy(sortField = field)
            }
        }
    }

    /** 切换排序方向并即时重排当前收藏；仅在内存重算，不查库。 */
    fun setSortDirection(direction: SortDirection) {
        browseOptions.update { options ->
            if (options.sortDirection == direction) {
                options
            } else {
                savedStateHandle?.set(KEY_SORT_DIRECTION, direction.name)
                options.copy(sortDirection = direction)
            }
        }
    }

    /** 在升序与降序之间切换并即时重排当前收藏；仅在内存重算，不查库。 */
    fun toggleSortDirection() {
        browseOptions.update { options ->
            val nextDirection = if (options.sortDirection == SortDirection.ASC) {
                SortDirection.DESC
            } else {
                SortDirection.ASC
            }
            savedStateHandle?.set(KEY_SORT_DIRECTION, nextDirection.name)
            options.copy(sortDirection = nextDirection)
        }
    }

    /** 清除类型与标签筛选，保留当前排序。 */
    fun clearFilters() {
        browseOptions.update { options ->
            if (options.filter == FavoritesFilter.ALL && options.selectedTagId == null) {
                options
            } else {
                savedStateHandle?.set(KEY_FILTER, FavoritesFilter.ALL.name)
                savedStateHandle?.set<Long?>(KEY_TAG_ID, null)
                options.copy(filter = FavoritesFilter.ALL, selectedTagId = null)
            }
        }
    }

    /** 取消收藏单条：同媒体防重复提交，经撤销事务写 isFavorite=false 并给出可撤销提示。 */
    fun removeFavorite(item: MediaItemEntity) {
        if (!inFlightFavorites.add(item.id)) return
        viewModelScope.launchUiAction(
            tag = "FavoritesViewModel",
            action = "removeFavorite",
            detail = { "mediaId=${item.id}" },
            onFailure = {
                inFlightFavorites.remove(item.id)
                postFailure(
                    id = "favorites-remove-failed-${item.id}",
                    resId = R.string.favorites_message_remove_failed,
                )
            },
            onFinally = { inFlightFavorites.remove(item.id) },
        ) {
            undoRepository.perform(
                summary = texts.string(R.string.favorites_undo_summary_removed_format, item.title),
                action = ACTION_REMOVE_FAVORITE,
            ) {
                captureUpdated(UndoTable.MEDIA_ITEMS, listOf(item.id))
                repository.setFavorite(item.id, favorite = false)
            }
        }
    }

    /** 批量取消收藏所选条目：去重并防重复提交，经撤销事务批量写 isFavorite=false 并给出可撤销提示。 */
    fun removeFavorites(items: List<MediaItemEntity>) {
        if (clearingAll) return
        val targets = items.distinctBy { it.id }.filter { item -> inFlightFavorites.add(item.id) }
        if (targets.isEmpty()) return
        val ids = targets.map { item -> item.id }
        viewModelScope.launchUiAction(
            tag = "FavoritesViewModel",
            action = "removeFavorites",
            onFailure = {
                targets.forEach { item -> inFlightFavorites.remove(item.id) }
                postFailure(
                    id = "favorites-remove-failed-batch",
                    resId = R.string.favorites_message_remove_failed,
                )
            },
            onFinally = { targets.forEach { item -> inFlightFavorites.remove(item.id) } },
        ) {
            undoRepository.perform(
                summary = texts.quantity(R.plurals.favorites_undo_summary_removed_batch, ids.size, ids.size),
                action = ACTION_REMOVE_FAVORITES,
            ) {
                captureUpdated(UndoTable.MEDIA_ITEMS, ids)
                repository.setFavoriteBatch(ids, favorite = false)
            }
        }
    }

    /** 隐藏收藏条目：同媒体防重复提交，经撤销事务写 isHidden=true 并给出可撤销提示。 */
    fun hideFavorite(item: MediaItemEntity) {
        if (!inFlightHides.add(item.id)) return
        viewModelScope.launchUiAction(
            tag = "FavoritesViewModel",
            action = "hideFavorite",
            detail = { "mediaId=${item.id}" },
            onFailure = {
                inFlightHides.remove(item.id)
                postFailure(
                    id = "favorites-hide-failed-${item.id}",
                    resId = R.string.favorites_message_hide_failed,
                )
            },
            onFinally = { inFlightHides.remove(item.id) },
        ) {
            undoRepository.perform(
                summary = texts.string(R.string.favorites_undo_summary_hidden_format, item.title),
                action = ACTION_HIDE_FAVORITE,
            ) {
                captureUpdated(UndoTable.MEDIA_ITEMS, listOf(item.id))
                check(repository.setHidden(item.id, hidden = true)) { "隐藏收藏失败 mediaId=${item.id}" }
            }
        }
    }

    /** 清除全部收藏（含隐藏中的收藏）：不再确认而直接执行，事务快照全部收藏前像后批量清除并给出可撤销提示。 */
    fun clearAllFavorites() {
        val ids = (allFavoriteIds + hiddenFavoriteIds.value).distinct()
        if (clearingAll || ids.isEmpty()) return
        clearingAll = true
        viewModelScope.launchUiAction(
            tag = "FavoritesViewModel",
            action = "clearAllFavorites",
            onFailure = {
                clearingAll = false
                postFailure(
                    id = "favorites-clear-all-failed",
                    resId = R.string.favorites_message_clear_all_failed,
                )
            },
            onFinally = { clearingAll = false },
        ) {
            undoRepository.perform(
                summary = texts.quantity(R.plurals.favorites_undo_summary_cleared_all, ids.size, ids.size),
                action = ACTION_CLEAR_ALL_FAVORITES,
            ) {
                captureUpdated(UndoTable.MEDIA_ITEMS, ids)
                repository.setFavoriteBatch(ids, favorite = false)
            }
        }
    }

    private fun postFailure(
        id: String,
        @StringRes resId: Int,
    ) {
        noticeSink(
            AppNotice.plain(
                id = id,
                text = texts.string(resId),
                tone = AppNoticeTone.DANGER,
            ),
        )
    }

    private fun buildReadyState(
        favorites: List<MediaItemEntity>,
        folders: List<ImportedFolderEntity>,
        options: FavoritesBrowseOptions,
        effectiveTagId: Long?,
        tagContext: FavoritesTagContext,
    ): FavoritesUiState.Ready {
        val folderNames = folders.associate { it.id to it.name }
        val folderSourcePaths = folders.associate { it.id to it.sourcePath }
        val keys = favorites.map { item ->
            FavoritesKey(
                id = item.id,
                folderId = item.folderId,
                folderName = folderNames[item.folderId].orEmpty(),
                parentPath = item.parentPath,
                relativePath = item.relativePath,
                title = item.title,
                mediaType = item.mediaType,
                addedAt = item.addedAt,
                durationMs = item.durationMs,
                sizeBytes = item.sizeBytes,
                positionMs = item.positionMs,
            )
        }
        val tagsById = tagContext.tags.associateBy { it.id }
        val tagsByMedia = tagContext.pairs.groupBy { it.mediaId }
        val entriesById = favorites.associateBy { it.id }
        val groups = HomeLibraryPolicy.groupFavoritesByLocation(
            HomeLibraryPolicy.filterFavorites(
                favorites = keys,
                filter = options.filter,
                tagId = effectiveTagId,
                tagPairs = tagContext.pairs,
                sortField = options.sortField,
                sortDirection = options.sortDirection,
            ),
        ).mapNotNull { group ->
            val isLibraryRoot = folderSourcePaths[group.folderId]?.isBlank() == true &&
                group.parentPath.isBlank()
            val entries = group.itemIds.mapNotNull { id ->
                entriesById[id]?.let { item ->
                    FavoriteEntry(
                        item = item,
                        locationLabel = group.locationLabel,
                        tags = TagPolicy.sortSummaries(
                            tagsByMedia[item.id].orEmpty().mapNotNull { pair -> tagsById[pair.tagId] },
                        ),
                        isLibraryRoot = isLibraryRoot,
                    )
                }
            }
            if (entries.isEmpty()) {
                null
            } else {
                FavoriteGroup(
                    key = "${group.folderId}|${group.parentPath}",
                    locationLabel = group.locationLabel,
                    entries = entries,
                    isLibraryRoot = isLibraryRoot,
                )
            }
        }
        val tagScopedKeys = if (effectiveTagId == null) {
            keys
        } else {
            HomeLibraryPolicy.filterFavorites(
                favorites = keys,
                filter = FavoritesFilter.ALL,
                tagId = effectiveTagId,
                tagPairs = tagContext.pairs,
                sortField = options.sortField,
                sortDirection = options.sortDirection,
            )
        }
        return FavoritesUiState.Ready(
            groups = groups,
            stats = HomeLibraryPolicy.favoritesStats(tagScopedKeys),
            filter = options.filter,
            selectedTagId = effectiveTagId,
            tags = tagContext.tags,
            sortField = options.sortField,
            sortDirection = options.sortDirection,
            allFavoritesCount = keys.size,
        )
    }

    companion object {
        private const val KEY_FILTER = "favorites_filter"
        private const val KEY_TAG_ID = "favorites_tag_id"
        private const val KEY_SORT_FIELD = "favorites_sort_field"
        private const val KEY_SORT_DIRECTION = "favorites_sort_direction"
        private const val ACTION_ID_PREFIX = "favorites-"
        const val ACTION_REMOVE_FAVORITE = "${ACTION_ID_PREFIX}remove-favorite"
        const val ACTION_REMOVE_FAVORITES = "${ACTION_ID_PREFIX}remove-favorites"
        const val ACTION_HIDE_FAVORITE = "${ACTION_ID_PREFIX}hide-favorite"
        const val ACTION_CLEAR_ALL_FAVORITES = "${ACTION_ID_PREFIX}clear-all-favorites"

        private fun initialBrowseOptions(savedStateHandle: SavedStateHandle?): FavoritesBrowseOptions {
            val storedFilter = savedStateHandle?.get<String>(KEY_FILTER)
            val storedSortField = savedStateHandle?.get<String>(KEY_SORT_FIELD)
            val storedSortDirection = savedStateHandle?.get<String>(KEY_SORT_DIRECTION)
            return FavoritesBrowseOptions(
                filter = FavoritesFilter.entries.firstOrNull { it.name == storedFilter }
                    ?: FavoritesFilter.ALL,
                selectedTagId = savedStateHandle?.get<Long>(KEY_TAG_ID),
                sortField = MediaSortField.entries.firstOrNull { it.name == storedSortField }
                    ?: MediaSortField.NAME,
                sortDirection = SortDirection.entries.firstOrNull { it.name == storedSortDirection }
                    ?: SortDirection.ASC,
            )
        }

        fun factory(repository: MediaRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as? OneFrameApplication
                    ?: error("FavoritesViewModel.factory 需要 OneFrameApplication 提供撤销仓库与资源文案")
                FavoritesViewModel(
                    repository = repository,
                    undoRepository = application.container.undoRepository,
                    texts = AndroidFavoritesTextResources(application),
                    savedStateHandle = createSavedStateHandle(),
                )
            }
        }
    }
}
