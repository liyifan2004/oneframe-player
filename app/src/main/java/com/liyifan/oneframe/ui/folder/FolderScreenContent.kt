/*
[INPUT]: 依赖 Compose animation.AnimatedVisibility、foundation 布局（consumeWindowInsets、fillMaxSize、PaddingValues）、ui.focus.FocusRequester、domain.MediaSelectionSummary 与同包 FolderUiState、FolderUiActions、FolderScreenLayout、FolderScreenScroll、FolderScreenFocus、FolderVisibilityTransition、FolderLoadingState、FolderLoadFailedState、FolderNotFoundState、FolderEmptyDirectoryState、FolderDualPane、FolderGridContent、FolderListContent、FolderSelectionActionBar
[OUTPUT]: 导出 internal FolderScreenBodyState、FolderSelectionBarState 数据类与 FolderScreenBody、FolderSelectionBarHost 组合函数；文件内私有 FolderMediaContent、FolderDualPaneBranch、FolderGridBranch、FolderListBranch
[POS]: ui/folder 的目录页主体与多选底栏装配层。FolderScreenBody 按加载/失败/不存在/空目录/正常状态切换对应视图；正常态按双窗格、网格或列表委托对应内容组件并透传滚动键、锚点与 header；FolderSelectionBarHost 在多选态经 AnimatedVisibility 挂载 FolderSelectionActionBar。不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

@Composable
internal fun FolderScreenBody(state: FolderScreenBodyState, padding: PaddingValues) {
    val uiState = state.uiState
    val layout = state.layout
    when {
        uiState.isLoading -> FolderLoadingState(padding)

        uiState.loadFailed -> FolderLoadFailedState(
            onRetryLoad = state.actions.onRetryLoad,
            initialFocusRequester = state.focus.initialFocusRequester,
            padding = padding,
        )

        layout.notFoundShown -> FolderNotFoundState(
            onBack = state.actions.onBack,
            initialFocusRequester = state.focus.initialFocusRequester,
            padding = padding,
        )

        layout.emptyDirectoryShown -> FolderEmptyDirectoryState(
            uiState = uiState,
            crumbs = layout.crumbs,
            actions = state.actions,
            initialFocusRequester = state.focus.initialFocusRequester,
            padding = padding,
        )

        else -> {
            FolderMediaContent(state, padding)
        }
    }
}

@Composable
private fun FolderMediaContent(state: FolderScreenBodyState, padding: PaddingValues) {
    val uiState = state.uiState
    val layout = state.layout
    val scroll = state.scroll
    val dualPane = layout.dualPane
    val scrollMemory = scroll.scrollMemory
    val memoryKey = scroll.memoryKey
    val layoutTag = scroll.layoutTag
    val saveScroll: (String, Int, Int, Long?) -> Unit = { _, index, offset, anchor ->
        scrollMemory.put(memoryKey, layoutTag, index, offset, anchor)
    }
    if (dualPane) {
        FolderDualPaneBranch(state, padding, saveScroll)
    } else if (uiState.gridMode) {
        FolderGridBranch(state, padding, saveScroll)
    } else {
        FolderListBranch(state, padding, saveScroll)
    }
}

@Composable
private fun FolderDualPaneBranch(
    state: FolderScreenBodyState,
    padding: PaddingValues,
    saveScroll: (String, Int, Int, Long?) -> Unit,
) {
    val uiState = state.uiState
    val layout = state.layout
    val scroll = state.scroll
    val searchExpanded = state.searchExpanded
    val dualPaneHeader = state.dualPaneHeader
    FolderDualPane(
        uiState = uiState,
        crumbs = layout.crumbs,
        header = dualPaneHeader,
        actions = state.actions,
        scrollKey = scroll.scrollKey,
        initialScroll = scroll.restore.initialScroll,
        anchorMediaId = scroll.restore.anchorMediaId,
        onSaveScroll = saveScroll,
        innerPadding = padding,
        modifier = Modifier
            .fillMaxSize()
            .consumeWindowInsets(padding)
            .then(state.focus.contentFocusModifier),
        leftPaneVisible = !uiState.isSearchActive && !searchExpanded,
    )
}

@Composable
private fun FolderGridBranch(
    state: FolderScreenBodyState,
    padding: PaddingValues,
    saveScroll: (String, Int, Int, Long?) -> Unit,
) {
    val actions = state.actions
    val layout = state.layout
    val scroll = state.scroll
    val listHeader = state.listHeader
    FolderGridContent(
        uiState = state.uiState,
        onOpenDirectory = actions.onOpenDirectory,
        onItemClick = actions.onItemClick,
        onToggleFavorite = actions.onToggleFavorite,
        onEditMediaTags = actions.onEditMediaTags,
        onRequestRenameItem = actions.onRequestRenameItem,
        onHideItem = actions.onHideItem,
        onRequestRemoveItem = actions.onRequestRemoveItem,
        onOpenPlaybackHistory = actions.onOpenPlaybackHistory,
        onToggleSelection = actions.onToggleSelection,
        onClearFilters = actions.onClearFilters,
        onClearSearch = actions.onClearSearch,
        initialScroll = scroll.restore.initialScroll,
        anchorMediaId = scroll.restore.anchorMediaId,
        onSaveScroll = saveScroll,
        scrollKey = scroll.scrollKey,
        innerPadding = padding,
        header = listHeader,
        modifier = Modifier
            .fillMaxSize()
            .consumeWindowInsets(padding)
            .then(state.focus.contentFocusModifier),
    )
}

@Composable
private fun FolderListBranch(
    state: FolderScreenBodyState,
    padding: PaddingValues,
    saveScroll: (String, Int, Int, Long?) -> Unit,
) {
    val actions = state.actions
    val scroll = state.scroll
    val listHeader = state.listHeader
    FolderListContent(
        uiState = state.uiState,
        onOpenDirectory = actions.onOpenDirectory,
        onItemClick = actions.onItemClick,
        onToggleFavorite = actions.onToggleFavorite,
        onEditMediaTags = actions.onEditMediaTags,
        onRequestRenameItem = actions.onRequestRenameItem,
        onHideItem = actions.onHideItem,
        onRequestRemoveItem = actions.onRequestRemoveItem,
        onOpenPlaybackHistory = actions.onOpenPlaybackHistory,
        onToggleSelection = actions.onToggleSelection,
        onClearFilters = actions.onClearFilters,
        onClearSearch = actions.onClearSearch,
        initialScroll = scroll.restore.initialScroll,
        anchorMediaId = scroll.restore.anchorMediaId,
        onSaveScroll = saveScroll,
        scrollKey = scroll.scrollKey,
        innerPadding = padding,
        header = listHeader,
        contentAlignment = Alignment.TopStart,
        modifier = Modifier
            .fillMaxSize()
            .consumeWindowInsets(padding)
            .then(state.focus.contentFocusModifier),
    )
}

@Composable
internal fun FolderSelectionBarHost(
    state: FolderSelectionBarState,
    visibility: FolderVisibilityTransition,
) {
    val visibilityEnter = visibility.enter
    val visibilityExit = visibility.exit
    val actions = state.actions
    val onMarkSelectedWatched = actions.onMarkSelectedWatched
    val onMarkSelectedUnwatched = actions.onMarkSelectedUnwatched
    val onHideSelected = actions.onHideSelected
    val onRemoveSelected = actions.onRemoveSelected
    AnimatedVisibility(
        visible = state.uiState.selectionMode,
        enter = visibilityEnter,
        exit = visibilityExit,
    ) {
        FolderSelectionActionBar(
            summary = state.selectionSummary,
            desiredFavorite = state.desiredFavorite,
            onToggleSelectAll = {
                if (state.selectionSummary.allSelected) {
                    actions.onDeselectAll()
                } else {
                    actions.onSelectAll()
                }
            },
            onSetFavorite = actions.onSetSelectedFavorite,
            onRequestRename = actions.onRequestRenameTitle,
            onRequestTags = actions.onRequestTags,
            onRequestMarkWatched = onMarkSelectedWatched,
            onRequestMarkUnwatched = onMarkSelectedUnwatched,
            onRequestHide = onHideSelected,
            onRequestRemove = onRemoveSelected,
            tagsFocusRequester = state.tagActionFocusRequester,
            moreActionsFocusRequester = state.selectionRenameFocusRequester,
        )
    }
}
