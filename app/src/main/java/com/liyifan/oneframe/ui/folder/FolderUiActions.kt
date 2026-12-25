/*
[INPUT]: 依赖 Compose ui.focus.FocusRequester 与 domain（MediaSortField、SortDirection、PlaybackFilter、MediaTypeFilter）与 data.MediaItemEntity
[OUTPUT]: 导出 internal data class FolderUiActions（目录页全部交互回调的收敛容器，含 onOpenHidden 前往隐藏媒体页与 onOpenPlaybackHistory 打开播放记录详情）
[POS]: ui/folder 的目录页交互回调模型。FolderRoute 构造并传入 FolderScreen 与各子组件；FolderScreen 只读取状态与 actions，便于预览与无状态测试。不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.compose.ui.focus.FocusRequester
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.MediaSortField
import com.liyifan.oneframe.domain.MediaTypeFilter
import com.liyifan.oneframe.domain.PlaybackFilter
import com.liyifan.oneframe.domain.SortDirection

/** 目录页全部交互回调的收敛容器；FolderScreen 只读取状态与 actions，便于预览与无状态测试。 */
internal data class FolderUiActions(
    val onToggleViewMode: () -> Unit,
    val onOpenSearch: () -> Unit,
    val onCloseSearch: () -> Unit,
    val onSearchQueryChange: (String) -> Unit,
    val onToggleSearchRecursive: () -> Unit,
    val onClearSearch: () -> Unit,
    val onSortFieldChange: (MediaSortField) -> Unit,
    val onSortDirectionChange: (SortDirection) -> Unit,
    val onPlaybackFilterChange: (PlaybackFilter) -> Unit,
    val onMediaTypeFilterChange: (MediaTypeFilter) -> Unit,
    val onOnlyFavoritesChange: (Boolean) -> Unit,
    val onTagFilterChange: (Long?) -> Unit,
    val onToggleFavorite: (MediaItemEntity) -> Unit,
    val onEditMediaTags: (Long, FocusRequester) -> Unit,
    val onClearFilters: () -> Unit,
    val onNavigateUp: () -> Unit,
    val onOpenDirectory: (String) -> Unit,
    val onItemClick: (Long) -> Unit,
    val onPlayAll: () -> Unit,
    val onShuffleAll: () -> Unit,
    val onExportPlaylist: () -> Unit,
    val isExportingPlaylist: Boolean,
    val onImportPlaylist: () -> Unit,
    val isImportingPlaylist: Boolean,
    val onEnterSelection: () -> Unit,
    val onToggleSelection: (Long) -> Unit,
    val onSelectAll: () -> Unit,
    val onDeselectAll: () -> Unit,
    val onClearSelection: () -> Unit,
    val onSetSelectedFavorite: (Boolean) -> Unit,
    val onRequestRenameTitle: () -> Unit,
    val onRequestRenameItem: (Long, FocusRequester) -> Unit,
    val onRequestTags: () -> Unit,
    val onMarkSelectedWatched: () -> Unit,
    val onMarkSelectedUnwatched: () -> Unit,
    val onHideSelected: () -> Unit,
    val onRemoveSelected: () -> Unit,
    val onBack: () -> Unit,
    val onRetryLoad: () -> Unit = {},
    val onHideItem: (Long) -> Unit = {},
    val onRequestRemoveItem: (Long, FocusRequester) -> Unit = { _, _ -> },
    val onOpenPlaybackHistory: (Long) -> Unit = {},
    val onOpenHidden: () -> Unit = {},
)
