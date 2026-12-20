/*
[INPUT]: 依赖 Compose foundation 布局与 padding、ui.components（BreadcrumbBar、ActiveFiltersSummaryRow 经同包 FolderControls）、domain.Breadcrumb 与同包 FolderUiState、FolderUiActions、FolderControls.FilterChipsRow
[OUTPUT]: 导出 internal FolderListHeader 与 FolderDualPaneHeader 组合函数
[POS]: ui/folder 的目录页列表头渲染层。FolderListHeader 供单栏网格/列表首项展示面包屑与折叠态筛选摘要；FolderDualPaneHeader 供双窗格右栏首项展示筛选摘要与受控筛选芯片行。FolderScreen 在非多选且有目录时把二者作为 header 槽位传给内容组件。不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.liyifan.oneframe.domain.Breadcrumb
import com.liyifan.oneframe.ui.components.BreadcrumbBar
import com.liyifan.oneframe.ui.theme.Spacing

@Composable
internal fun FolderListHeader(
    uiState: FolderUiState,
    crumbs: List<Breadcrumb>,
    onOpenDirectory: (String) -> Unit,
    onClearFilters: () -> Unit,
    filtersExpanded: Boolean,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        if (uiState.currentPath.isNotEmpty()) {
            BreadcrumbBar(
                crumbs = crumbs,
                onNavigate = onOpenDirectory,
                modifier = Modifier.padding(bottom = Spacing.s4),
            )
        }
        if (uiState.hasActiveFilters && !filtersExpanded) {
            ActiveFiltersSummaryRow(
                playbackFilter = uiState.playbackFilter,
                mediaTypeFilter = uiState.mediaTypeFilter,
                onlyFavorites = uiState.onlyFavorites,
                tags = uiState.tags,
                selectedTagId = uiState.selectedTagId,
                onClearFilters = onClearFilters,
            )
        }
    }
}

@Composable
internal fun FolderDualPaneHeader(
    uiState: FolderUiState,
    actions: FolderUiActions,
    dualPaneFiltersExpanded: Boolean,
    onFiltersExpandedChange: (Boolean) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        if (uiState.hasActiveFilters && !dualPaneFiltersExpanded) {
            ActiveFiltersSummaryRow(
                playbackFilter = uiState.playbackFilter,
                mediaTypeFilter = uiState.mediaTypeFilter,
                onlyFavorites = uiState.onlyFavorites,
                tags = uiState.tags,
                selectedTagId = uiState.selectedTagId,
                onClearFilters = actions.onClearFilters,
            )
        }
        if (
            uiState.isSearchActive ||
            uiState.mediaInDirectoryCount > 0 ||
            uiState.tagFilterActive
        ) {
            FilterChipsRow(
                playbackFilter = uiState.playbackFilter,
                mediaTypeFilter = uiState.mediaTypeFilter,
                onlyFavorites = uiState.onlyFavorites,
                tags = uiState.tags,
                selectedTagId = uiState.selectedTagId,
                onPlaybackFilterChange = actions.onPlaybackFilterChange,
                onMediaTypeFilterChange = actions.onMediaTypeFilterChange,
                onOnlyFavoritesChange = actions.onOnlyFavoritesChange,
                onTagFilterChange = actions.onTagFilterChange,
                expanded = dualPaneFiltersExpanded,
                onExpandedChange = onFiltersExpandedChange,
            )
        }
    }
}
