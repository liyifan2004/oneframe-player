/*
[INPUT]: 依赖 ui.focus.FocusRequester、ui.player.PlaybackQueueHandoff 与同包 FolderRouteActionEnv、FolderUiActions、FolderRouteFocusState、FolderRouteSearchState
[OUTPUT]: 导出 internal fun buildFolderUiActions（按 FolderRouteActionEnv 构造目录页 FolderUiActions），文件内私有动作工厂 openSearchAction、closeSearchAction、editMediaTagsAction、navigateUpAction、itemClickAction、enterSelectionAction、requestRenameTitleAction、requestRenameItemAction、requestTagsAction
[POS]: ui/folder 的目录路由动作装配层。FolderRoute 把视图模型、播放列表协调器、焦点状态与搜索状态交入，由本文件逐项构造 FolderUiActions 并保持可逆操作直连 ViewModel、单条重命名/标签记录触发 requester；条目点击写入带 uiState.queueOrderKey() 的播放队列交接。不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.compose.ui.focus.FocusRequester
import com.liyifan.oneframe.ui.player.PlaybackQueueHandoff

internal fun buildFolderUiActions(env: FolderRouteActionEnv): FolderUiActions = with(env) {
    FolderUiActions(
        onToggleViewMode = { viewModel.setGridMode(!uiState.gridMode) },
        onOpenSearch = openSearchAction(env),
        onCloseSearch = closeSearchAction(env),
        onSearchQueryChange = viewModel::setSearchQuery,
        onToggleSearchRecursive = viewModel::toggleSearchRecursive,
        onClearSearch = viewModel::clearSearch,
        onSortFieldChange = viewModel::setSortField,
        onSortDirectionChange = viewModel::setSortDirection,
        onPlaybackFilterChange = viewModel::setPlaybackFilter,
        onMediaTypeFilterChange = viewModel::setMediaTypeFilter,
        onOnlyFavoritesChange = viewModel::setOnlyFavorites,
        onTagFilterChange = viewModel::setTagFilter,
        onToggleFavorite = viewModel::toggleFavorite,
        onEditMediaTags = editMediaTagsAction(env),
        onClearFilters = viewModel::clearFilters,
        onNavigateUp = navigateUpAction(env),
        onOpenDirectory = viewModel::openDirectory,
        onItemClick = itemClickAction(env),
        onPlayAll = { playlist.startVisiblePlayback(false) },
        onShuffleAll = { playlist.startVisiblePlayback(true) },
        onExportPlaylist = playlist.exportVisiblePlaylist,
        isExportingPlaylist = playlist.playlistExport.isExporting,
        onImportPlaylist = playlistImport.onImportRequested,
        isImportingPlaylist = playlistImport.isImporting,
        onEnterSelection = enterSelectionAction(env),
        onToggleSelection = viewModel::toggleSelection,
        onSelectAll = viewModel::selectAll,
        onDeselectAll = viewModel::deselectAll,
        onClearSelection = viewModel::exitSelection,
        onSetSelectedFavorite = viewModel::setSelectedFavorite,
        onRequestRenameTitle = requestRenameTitleAction(env),
        onRequestRenameItem = requestRenameItemAction(env),
        onHideItem = viewModel::hideMedia,
        onRequestRemoveItem = { mediaId, _ -> viewModel.removeMedia(mediaId) },
        onOpenPlaybackHistory = onOpenPlaybackHistory,
        onRequestTags = requestTagsAction(env),
        onMarkSelectedWatched = viewModel::markSelectedWatched,
        onMarkSelectedUnwatched = viewModel::resetSelectedWatched,
        onHideSelected = viewModel::hideSelectedMedia,
        onRemoveSelected = viewModel::removeSelectedMedia,
        onBack = onBack,
        onRetryLoad = viewModel::retryLoad,
        onOpenHidden = onOpenHidden,
    )
}

private fun openSearchAction(env: FolderRouteActionEnv): () -> Unit = with(env) {
    {
        searchState.searchAutoFocus = true
        searchState.searchExpanded = true
    }
}

private fun closeSearchAction(env: FolderRouteActionEnv): () -> Unit = with(env) {
    {
        searchState.searchAutoFocus = false
        viewModel.clearSearch()
        searchState.searchExpanded = false
    }
}

private fun editMediaTagsAction(env: FolderRouteActionEnv): (Long, FocusRequester) -> Unit = with(env) {
    { mediaId, triggerRequester ->
        focusState.singleItemTagTriggerRequester = triggerRequester
        viewModel.openTagDialogForMedia(mediaId)
    }
}

private fun navigateUpAction(env: FolderRouteActionEnv): () -> Unit = with(env) {
    { if (!viewModel.navigateUp()) onBack() }
}

private fun itemClickAction(env: FolderRouteActionEnv): (Long) -> Unit = with(env) {
    { mediaId ->
        val visibleIds = uiState.items.map { item -> item.id }
        if (visibleIds.isNotEmpty() && mediaId in visibleIds) {
            PlaybackQueueHandoff.set(visibleIds, initialMediaId = mediaId, queueKey = uiState.queueOrderKey())
        } else {
            PlaybackQueueHandoff.clear()
        }
        onItemClick(mediaId)
    }
}

private fun enterSelectionAction(env: FolderRouteActionEnv): () -> Unit = with(env) {
    {
        searchState.searchAutoFocus = false
        viewModel.enterSelectionMode()
    }
}

private fun requestRenameTitleAction(env: FolderRouteActionEnv): () -> Unit = with(env) {
    {
        focusState.singleItemRenameTriggerRequester = null
        viewModel.openTitleEditor()
    }
}

private fun requestRenameItemAction(env: FolderRouteActionEnv): (Long, FocusRequester) -> Unit = with(env) {
    { mediaId, triggerRequester ->
        focusState.singleItemRenameTriggerRequester = triggerRequester
        viewModel.openTitleEditorForMedia(mediaId)
    }
}

private fun requestTagsAction(env: FolderRouteActionEnv): () -> Unit = with(env) {
    {
        focusState.singleItemTagTriggerRequester = null
        viewModel.openTagDialog()
    }
}
