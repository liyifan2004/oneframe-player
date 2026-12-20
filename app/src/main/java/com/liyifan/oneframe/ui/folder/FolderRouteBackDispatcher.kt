/*
[INPUT]: 依赖 Compose runtime.Composable、ui.components.AppNavigationBackHandler 与同包 FolderUiState、FolderViewModel、FolderPlaylistImport、FolderTitleEditState、FolderTagUiState、FolderRouteSearchState
[OUTPUT]: 导出 internal data class FolderRouteBackTargets 与 FolderRouteBackDispatcher 组合函数
[POS]: ui/folder 的目录路由系统返回处理层。FolderRoute 用它按待确认导入→标题编辑→标签弹层→多选→搜索→上级目录优先级消费返回事件，覆盖条件由 playlistImport.pendingImport、titleEditState.visible、tagState.visible、uiState.selectionMode 与路径/搜索态决定。不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.compose.runtime.Composable
import com.liyifan.oneframe.ui.components.AppNavigationBackHandler

@Composable
internal fun FolderRouteBackDispatcher(
    targets: FolderRouteBackTargets,
    viewModel: FolderViewModel,
    onBack: () -> Unit,
) {
    val uiState = targets.uiState
    val playlistImport = targets.playlistImport
    val titleEditState = targets.titleEditState
    val tagState = targets.tagState
    val searchState = targets.searchState
    val canHandleBack = canFolderHandleBack(
        uiState = uiState,
        playlistImportPending = playlistImport.pendingImport != null,
        titleEditVisible = titleEditState.visible,
        tagVisible = tagState.visible,
        searchExpanded = searchState.searchExpanded,
    )
    AppNavigationBackHandler(enabled = canHandleBack) {
        if (playlistImport.pendingImport != null) {
            playlistImport.onDismissPendingImport()
        } else if (titleEditState.visible) {
            viewModel.dismissTitleEditor()
        } else if (tagState.visible) {
            viewModel.dismissTagDialog()
        } else if (uiState.selectionMode) {
            viewModel.exitSelection()
        } else if (uiState.folder != null && (searchState.searchExpanded || uiState.isSearchActive)) {
            if (uiState.searchQuery.isNotEmpty()) {
                viewModel.clearSearch()
            } else {
                searchState.searchAutoFocus = false
                searchState.searchExpanded = false
            }
        } else if (!viewModel.navigateUp()) {
            onBack()
        }
    }
}
