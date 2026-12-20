/*
[INPUT]: 依赖 Compose runtime.Composable、foundation.padding、ui.theme.AppSpacing 与同包 FolderTopBarState、FolderUiActions、FilterChipsRow
[OUTPUT]: 导出 internal FolderFilterPanel 组合函数（渲染受控展开的单栏筛选芯片面板）
[POS]: ui/folder 的目录页筛选面板层。FolderTopBarToolbar 在筛选入口展开时经 AnimatedVisibility 挂载，复用 FilterChipsRow 渲染标签、收藏、播放状态与媒体类型芯片。不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.liyifan.oneframe.ui.theme.AppSpacing

@Composable
internal fun FolderFilterPanel(
    state: FolderTopBarState,
    actions: FolderUiActions,
) {
    val uiState = state.uiState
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
        expanded = true,
        onExpandedChange = state.onFiltersExpandedChange,
        showToggle = false,
        modifier = Modifier.padding(horizontal = AppSpacing.screenHorizontal),
    )
}
