/*
[INPUT]: 依赖 Compose（Scaffold、SideEffect、DisposableEffect、getValue/setValue、mutableStateOf、remember、rememberSaveable、semantics.paneTitle、focus.onFocusChanged、safeDrawing）、ui.navigation.AppTopBarObstruction、ui.components.AppNavigationBackHandler 以外的布局组件与同包 FolderScreenLayout、FolderScreenScroll、FolderScreenFocusRequesters、FolderScreenFocus、FolderVisibilityTransition、FolderTopBar、FolderSelectionBarHost、FolderScreenBody、FolderListHeader、FolderDualPaneHeader
[OUTPUT]: 导出 internal data class FolderScreenScaffoldInput 与 FolderScreenScaffold 组合函数；文件内私有 rememberFolderFilterUiState、folderListHeaderLambda、dualPaneHeaderLambda、folderTopBarState、folderSelectionBarState、folderScreenBodyState
[POS]: ui/folder 的目录页 Scaffold 装配层。FolderScreen 把派生状态交由本层：测量搜索块高度并写入 AppTopBarObstruction、按多选与目录存在性构造列表头/双窗格头，装配顶栏、多选底栏与内容主体。不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import com.liyifan.oneframe.ui.navigation.AppTopBarObstruction
import com.liyifan.oneframe.ui.theme.appDesignPalette

@Composable
internal fun FolderScreenScaffold(input: FolderScreenScaffoldInput) {
    val uiState = input.uiState
    val actions = input.actions
    val layout = input.layout
    val folder = layout.folder
    var searchBlockHeightDp by remember { mutableStateOf(0f) }
    val searchExpanded = input.searchExpanded
    val topBarExtraHeightDp = if (!uiState.selectionMode && searchExpanded && folder != null) {
        searchBlockHeightDp
    } else {
        0f
    }
    SideEffect { AppTopBarObstruction.extraHeightDp = topBarExtraHeightDp }
    DisposableEffect(Unit) {
        onDispose { AppTopBarObstruction.extraHeightDp = 0f }
    }
    val filterState = rememberFolderFilterUiState()
    val listHeader = folderListHeaderLambda(uiState, layout, actions, filterState.filtersExpanded)
    val dualPaneHeader = folderDualPaneHeaderLambda(uiState, layout, actions, filterState)
    Scaffold(
        modifier = Modifier
            .semantics { paneTitle = layout.directoryTitle }
            .onFocusChanged { input.focus.rootFocus.rootHasFocus = it.hasFocus },
        containerColor = appDesignPalette.bg,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            FolderTopBar(
                state = folderTopBarState(
                    input = input,
                    filterState = filterState,
                    onSearchBlockHeightChange = { heightDp ->
                        if (searchBlockHeightDp != heightDp) {
                            searchBlockHeightDp = heightDp
                        }
                    },
                ),
                actions = actions,
                visibility = input.visibility,
            )
        },
        bottomBar = {
            FolderSelectionBarHost(
                state = folderSelectionBarState(input),
                visibility = input.visibility,
            )
        },
    ) { padding ->
        FolderScreenBody(
            state = folderScreenBodyState(input, listHeader, dualPaneHeader),
            padding = padding,
        )
    }
}

@Composable
private fun rememberFolderFilterUiState(): FolderFilterUiState {
    var filtersExpanded by rememberSaveable { mutableStateOf(false) }
    var dualPaneFiltersExpanded by rememberSaveable { mutableStateOf(false) }
    return FolderFilterUiState(
        filtersExpanded = filtersExpanded,
        dualPaneFiltersExpanded = dualPaneFiltersExpanded,
        onFiltersExpandedChange = { filtersExpanded = it },
        onDualPaneFiltersExpandedChange = { dualPaneFiltersExpanded = it },
    )
}

private fun folderListHeaderLambda(
    uiState: FolderUiState,
    layout: FolderScreenLayout,
    actions: FolderUiActions,
    filtersExpanded: Boolean,
): (@Composable () -> Unit)? = if (uiState.selectionMode || layout.folder == null) {
    null
} else {
    {
        FolderListHeader(
            uiState = uiState,
            crumbs = layout.crumbs,
            onOpenDirectory = actions.onOpenDirectory,
            onClearFilters = actions.onClearFilters,
            filtersExpanded = filtersExpanded,
        )
    }
}

private fun folderDualPaneHeaderLambda(
    uiState: FolderUiState,
    layout: FolderScreenLayout,
    actions: FolderUiActions,
    filterState: FolderFilterUiState,
): (@Composable () -> Unit)? = if (uiState.selectionMode || layout.folder == null) {
    null
} else {
    {
        FolderDualPaneHeader(
            uiState = uiState,
            actions = actions,
            dualPaneFiltersExpanded = filterState.dualPaneFiltersExpanded,
            onFiltersExpandedChange = filterState.onDualPaneFiltersExpandedChange,
        )
    }
}

private fun folderTopBarState(
    input: FolderScreenScaffoldInput,
    filterState: FolderFilterUiState,
    onSearchBlockHeightChange: (Float) -> Unit,
): FolderTopBarState = FolderTopBarState(
    uiState = input.uiState,
    filterChipsExpanded = filterState.dualPaneFiltersExpanded,
    onFilterChipsExpandedChange = filterState.onDualPaneFiltersExpandedChange,
    searchExpanded = input.searchExpanded,
    searchAutoFocus = input.searchAutoFocus,
    onSearchAutoFocusHandled = input.onSearchAutoFocusHandled,
    onSearchBlockHeightChange = onSearchBlockHeightChange,
    directoryTitle = input.layout.directoryTitle,
    directoryMediaCount = input.layout.directoryMediaCount,
    displayFolderName = input.layout.displayFolderName,
    dualPane = input.layout.dualPane,
    filtersExpanded = filterState.filtersExpanded,
    onFiltersExpandedChange = filterState.onFiltersExpandedChange,
    queueMenuFocusRequester = input.requesters.queueMenuFocusRequester,
    searchButtonFocusRequester = input.requesters.searchButtonFocusRequester,
)

private fun folderSelectionBarState(input: FolderScreenScaffoldInput): FolderSelectionBarState = FolderSelectionBarState(
    uiState = input.uiState,
    selectionSummary = input.layout.selectionSummary,
    desiredFavorite = input.layout.desiredFavorite,
    actions = input.actions,
    tagActionFocusRequester = input.tagActionFocusRequester,
    selectionRenameFocusRequester = input.requesters.selectionRenameFocusRequester,
)

private fun folderScreenBodyState(
    input: FolderScreenScaffoldInput,
    listHeader: (@Composable () -> Unit)?,
    dualPaneHeader: (@Composable () -> Unit)?,
): FolderScreenBodyState = FolderScreenBodyState(
    uiState = input.uiState,
    actions = input.actions,
    layout = input.layout,
    scroll = input.scroll,
    focus = input.focus,
    visibility = input.visibility,
    searchExpanded = input.searchExpanded,
    listHeader = listHeader,
    dualPaneHeader = dualPaneHeader,
)
