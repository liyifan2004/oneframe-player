/*
[INPUT]: 依赖 data（ImportedFolderEntity、MediaItemEntity）；依赖 domain（FolderDirectoryNode、FolderSearchPolicy、MediaSelectionTarget、MediaSortField、MediaTypeFilter、PlaybackFilter、SortDirection、TagSummary）；依赖 ui.components（AppUiMessage、appUiResource、appUiText）
[OUTPUT]: 导出 toSelectionTarget、FolderMessage（Info / LocalizedInfo，携带资源与可选复数 quantity）、FolderMessage.toUiMessage() 统一消息薄映射与 FolderUiState（含显式 selectionMode 标志与 loadFailed 加载失败标志）
[POS]: ui/folder 的页面状态与非撤销提示消息模型。FolderMessage 经 toUiMessage 映射到共享 AppUiMessage；FolderViewModel 计算并暴露 FolderUiState 与 FolderMessage，Localized 消息携带字符串资源、参数与可选复数 quantity 供 FolderMessages 按当前语言渲染；FolderScreen 据 FolderUiState 渲染（loadFailed 展示错误重试态，hiddenCount 表示当前目录直属隐藏条目数，支持空目录区分全部媒体被隐藏），FolderTagController 与 FolderTitleController 回传提示消息。FolderUiState.allItems 保存当前导入文件夹全部媒体供播放列表导入匹配，subfolders 保存当前目录直接子文件夹，items 仅保存当前目录或搜索筛选后可见媒体，单栏与展开宽度双窗格共用同一状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.FolderDirectoryNode
import com.liyifan.oneframe.domain.FolderSearchPolicy
import com.liyifan.oneframe.domain.MediaSelectionTarget
import com.liyifan.oneframe.domain.MediaSortField
import com.liyifan.oneframe.domain.MediaTypeFilter
import com.liyifan.oneframe.domain.PlaybackFilter
import com.liyifan.oneframe.domain.SortDirection
import com.liyifan.oneframe.domain.TagSummary
import com.liyifan.oneframe.ui.components.AppUiMessage
import com.liyifan.oneframe.ui.components.appUiResource
import com.liyifan.oneframe.ui.components.appUiText

internal fun MediaItemEntity.toSelectionTarget(): MediaSelectionTarget = MediaSelectionTarget(
    id = id,
    isMediaItem = true,
    isFavorite = isFavorite,
    durationMs = durationMs,
)

/** 目录页一次性提示消息；Localized 消息由 resolveText 按当前语言资源解析。 */
sealed interface FolderMessage {
    data class Info(val text: String) : FolderMessage

    data class LocalizedInfo(
        val resId: Int,
        val args: List<Any> = emptyList(),
        val quantity: Int? = null,
    ) : FolderMessage
}

/** 目录消息到统一一次性消息模型的薄映射：保留复数参数，不含撤销动作。 */
internal fun FolderMessage.toUiMessage(): AppUiMessage = when (this) {
    is FolderMessage.Info -> appUiText(text)
    is FolderMessage.LocalizedInfo -> appUiResource(
        resId = resId,
        args = args,
        quantity = quantity,
    )
}

data class FolderUiState(
    val isLoading: Boolean = true,
    val notFound: Boolean = false,
    /** 媒体库读取失败时为 true，页面展示错误态与重试入口。 */
    val loadFailed: Boolean = false,
    val folder: ImportedFolderEntity? = null,
    val currentPath: String = "",
    val subfolders: List<FolderDirectoryNode> = emptyList(),
    /** 当前筛选与目录范围下可见的媒体，供列表渲染与播放/导出使用。 */
    val items: List<MediaItemEntity> = emptyList(),
    /** 当前导入文件夹内的全部媒体（含子目录与筛选外条目），供播放列表导入按 URI 匹配。 */
    val allItems: List<MediaItemEntity> = emptyList(),
    val totalMediaCount: Int = 0,
    val sortField: MediaSortField = MediaSortField.NAME,
    val sortDirection: SortDirection = SortDirection.ASC,
    /** 网格视图为 true，列表视图为 false；跨会话持久化。 */
    val gridMode: Boolean = true,
    val playbackFilter: PlaybackFilter = PlaybackFilter.ALL,
    val mediaTypeFilter: MediaTypeFilter = MediaTypeFilter.ALL,
    val onlyFavorites: Boolean = false,
    /** 当前选中的标签筛选 id；null 表示不按标签筛选。 */
    val selectedTagId: Long? = null,
    /** 可供筛选的标签摘要列表，来自 repository.tags.observeSummaries，按名称自然序。 */
    val tags: List<TagSummary> = emptyList(),
    /** 媒体 id 到已关联标签摘要的映射，供媒体卡片显示标签。 */
    val tagsByMediaId: Map<Long, List<TagSummary>> = emptyMap(),
    val searchQuery: String = "",
    val searchRecursive: Boolean = false,
    /** 当前目录筛选前的直属媒体数；用于区分「目录没有媒体」与「筛选后无结果」。 */
    val mediaInDirectoryCount: Int = 0,
    /** 当前可见媒体中被选中的条目 id 集合；只包含当前可见项。 */
    val selectedIds: Set<Long> = emptySet(),
    /** 显式多选模式标志；可由顶栏「选择」入口在零选中时进入，返回键或清空选择退出。 */
    val selectionMode: Boolean = false,
    /** 当前目录子树隐藏条目数（同文件夹且 parentPath 位于当前路径或其子目录），供空目录区分「文件移走」与「全部被隐藏」。 */
    val hiddenCount: Int = 0,
) {
    /** 搜索词去除首尾空白后非空即处于搜索态；空白回退正常目录浏览。 */
    val isSearchActive: Boolean
        get() = FolderSearchPolicy.isSearchActive(searchQuery)

    /** 当前是否启用了标签筛选。 */
    val tagFilterActive: Boolean
        get() = selectedTagId != null

    /** 观看状态、媒体类型、仅收藏或标签任一筛选生效。 */
    val hasActiveFilters: Boolean
        get() = playbackFilter != PlaybackFilter.ALL ||
            mediaTypeFilter != MediaTypeFilter.ALL ||
            onlyFavorites ||
            selectedTagId != null
}
