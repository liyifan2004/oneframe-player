/*
[INPUT]: 依赖 domain（RelativeFolderTree、FolderSearchPolicy、MediaBrowsePolicy、MediaSortField、MediaSortKey、MediaTagPair、MediaTypeFilter、PlaybackFilter、SortDirection、TagPolicy、TagSummary、FolderDirectoryNode、FolderCover、MediaType、NaturalOrder）与 data（ImportedFolderEntity、MediaItemEntity）
[OUTPUT]: 导出 internal 数据模型 BrowseOptions、FolderItems、TagContext、SelectionState、FolderContent，internal 常量 FOLDER_STATE_CURRENT_PATH，internal 纯函数 resolveFolderInitialPath、computeFolderContent、parseSavedEnum，以及 internal 扩展 MediaItemEntity.matchesBrowseOptions 与 MediaItemEntity.toSortKey
[POS]: ui/folder 的目录浏览纯规则与内容模型层。根据文件夹条目、当前路径、浏览选项与标签上下文在后台计算当前目录直接子目录、直属媒体过滤排序、标签映射与有效标签筛选；为每个子目录按直属媒体（优先视频，按 relativePath 自然序，最多取 4 条）填充 FolderDirectoryNode.covers 供文件夹封面渲染；被 FolderViewModel 组合进 folderContent 流，同时承载初始路径校验与 SavedState 枚举解析。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.FolderCover
import com.liyifan.oneframe.domain.FolderDirectoryNode
import com.liyifan.oneframe.domain.FolderSearchPolicy
import com.liyifan.oneframe.domain.MediaBrowsePolicy
import com.liyifan.oneframe.domain.MediaSortField
import com.liyifan.oneframe.domain.MediaSortKey
import com.liyifan.oneframe.domain.MediaTagPair
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.MediaTypeFilter
import com.liyifan.oneframe.domain.NaturalOrder
import com.liyifan.oneframe.domain.PlaybackFilter
import com.liyifan.oneframe.domain.RelativeFolderTree
import com.liyifan.oneframe.domain.SortDirection
import com.liyifan.oneframe.domain.TagPolicy
import com.liyifan.oneframe.domain.TagSummary

internal data class BrowseOptions(
    val sortField: MediaSortField = MediaSortField.NAME,
    val sortDirection: SortDirection = SortDirection.ASC,
    val gridMode: Boolean = true,
    val playbackFilter: PlaybackFilter = PlaybackFilter.ALL,
    val mediaTypeFilter: MediaTypeFilter = MediaTypeFilter.ALL,
    val onlyFavorites: Boolean = false,
    val selectedTagId: Long? = null,
    val searchQuery: String = "",
    val searchRecursive: Boolean = false,
)

private const val FOLDER_COVER_ITEM_LIMIT: Int = 4

internal data class FolderItems(
    val folder: ImportedFolderEntity? = null,
    val items: List<MediaItemEntity> = emptyList(),
    val failed: Boolean = false,
)

internal data class TagContext(
    val pairs: List<MediaTagPair>,
    val tags: List<TagSummary>,
)

internal data class SelectionState(
    val ids: Set<Long>,
    val mode: Boolean,
)

internal data class FolderContent(
    val folder: ImportedFolderEntity?,
    val allItems: List<MediaItemEntity>,
    val currentPath: String,
    val normalizedPath: String,
    val subfolders: List<FolderDirectoryNode>,
    val directoryItemCount: Int,
    val filteredItems: List<MediaItemEntity>,
    val options: BrowseOptions,
    val effectiveTagId: Long?,
    val tags: List<TagSummary>,
    val tagsByMediaId: Map<Long, List<TagSummary>>,
    val failed: Boolean = false,
)

/** SavedStateHandle 中当前目录相对路径的键，供目录条目持久化并被导航层读取以精确复用目录页。 */
internal const val FOLDER_STATE_CURRENT_PATH = "folder_current_path"

/** 校验初始相对目录是否存在；根目录总是有效，其余须出现在条目父路径构建的目录集合中。 */
internal fun resolveFolderInitialPath(requestedPath: String, parentPaths: List<String>): String {
    val normalized = RelativeFolderTree.normalizePath(requestedPath)
    if (normalized.isEmpty()) return ""
    return if (normalized in RelativeFolderTree.allDirectoryPaths(parentPaths)) normalized else ""
}

internal fun computeFolderContent(
    folderAndItems: FolderItems,
    path: String,
    options: BrowseOptions,
    tagContextValue: TagContext,
): FolderContent {
    val folder = folderAndItems.folder
    val allItems = folderAndItems.items
    val effectiveTagId = options.selectedTagId?.takeIf { tagId ->
        tagContextValue.tags.any { tag -> tag.id == tagId }
    }
    return if (folder == null) {
        FolderContent(
            folder = null,
            allItems = allItems,
            currentPath = path,
            normalizedPath = RelativeFolderTree.normalizePath(path),
            subfolders = emptyList(),
            directoryItemCount = 0,
            filteredItems = emptyList(),
            options = options,
            effectiveTagId = effectiveTagId,
            tags = tagContextValue.tags,
            tagsByMediaId = emptyMap(),
            failed = folderAndItems.failed,
        )
    } else {
        val normalizedPath = RelativeFolderTree.normalizePath(path)
        val searchActive = FolderSearchPolicy.isSearchActive(options.searchQuery)
        val directItemsByDirectory = allItems.groupBy { RelativeFolderTree.normalizePath(it.parentPath) }
        val coversFor: (String) -> List<FolderCover> = { directory ->
            val direct = directItemsByDirectory[directory].orEmpty()
            val pool = direct.filter { it.mediaType == MediaType.VIDEO }.ifEmpty { direct }
            pool.sortedWith { first, second -> NaturalOrder.compare(first.relativePath, second.relativePath) }
                .take(FOLDER_COVER_ITEM_LIMIT)
                .map { item -> FolderCover(uri = item.uri, isVideo = item.mediaType == MediaType.VIDEO) }
        }
        val subfolders = if (searchActive) {
            emptyList()
        } else {
            RelativeFolderTree.childDirectories(
                parentPaths = allItems.map { it.parentPath },
                currentPath = normalizedPath,
            ).let { directories ->
                if (options.sortDirection == SortDirection.DESC) {
                    directories.reversed()
                } else {
                    directories
                }
            }.map { node -> node.copy(covers = coversFor(node.path)) }
        }
        val directoryItems = allItems.filter {
            RelativeFolderTree.normalizePath(it.parentPath) == normalizedPath
        }
        val candidates = if (searchActive) {
            allItems.filter { item ->
                FolderSearchPolicy.matches(
                    title = item.title,
                    fileName = item.fileName,
                    parentPath = item.parentPath,
                    currentPath = normalizedPath,
                    query = options.searchQuery,
                    recursive = options.searchRecursive,
                )
            }
        } else {
            directoryItems
        }
        val tagMediaIds = MediaBrowsePolicy.mediaIdsForTag(effectiveTagId, tagContextValue.pairs)
        val filterAndSort: (List<MediaItemEntity>) -> List<MediaItemEntity> = { source ->
            source
                .filter { item -> MediaBrowsePolicy.matchesTag(item.id, tagMediaIds) }
                .filter { it.matchesBrowseOptions(options) }
                .sortedWith { first, second ->
                    MediaBrowsePolicy.compareMedia(
                        first = first.toSortKey(),
                        second = second.toSortKey(),
                        field = options.sortField,
                        direction = options.sortDirection,
                    )
                }
        }
        val filteredItems = filterAndSort(candidates)
        val tagsById = tagContextValue.tags.associateBy { it.id }
        val tagsByMediaId = tagContextValue.pairs.groupBy { it.mediaId }.mapValues { (_, pairs) ->
            TagPolicy.sortSummaries(pairs.mapNotNull { pair -> tagsById[pair.tagId] })
        }
        FolderContent(
            folder = folder,
            allItems = allItems,
            currentPath = path,
            normalizedPath = normalizedPath,
            subfolders = subfolders,
            directoryItemCount = directoryItems.size,
            filteredItems = filteredItems,
            options = options,
            effectiveTagId = effectiveTagId,
            tags = tagContextValue.tags,
            tagsByMediaId = tagsByMediaId,
        )
    }
}

internal fun MediaItemEntity.matchesBrowseOptions(options: BrowseOptions): Boolean = MediaBrowsePolicy.matchesPlaybackFilter(
    positionMs = positionMs,
    durationMs = durationMs,
    filter = options.playbackFilter,
    lastPlayedAt = lastPlayedAt,
    isWatchedCompleted = isWatchedCompleted,
) &&
    MediaBrowsePolicy.matchesMediaTypeFilter(
        mediaType = mediaType,
        filter = options.mediaTypeFilter,
    ) &&
    MediaBrowsePolicy.matchesFavorite(
        isFavorite = isFavorite,
        onlyFavorites = options.onlyFavorites,
    )

internal fun MediaItemEntity.toSortKey(): MediaSortKey = MediaSortKey(
    id = id,
    fileName = fileName,
    addedAt = addedAt,
    durationMs = durationMs,
    sizeBytes = sizeBytes,
    positionMs = positionMs,
)

internal fun <T : Enum<T>> parseSavedEnum(raw: String?, entries: List<T>, default: T): T = entries.firstOrNull { entry -> entry.name == raw } ?: default
