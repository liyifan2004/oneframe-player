/*
[INPUT]: 依赖 Compose foundation（Column、fillMaxWidth、padding）、runtime.Composable、onGloballyPositioned、LocalDensity 与同包 FolderTopBarState、FolderUiActions、FolderSearchInput、FolderSearchOptionsRow
[OUTPUT]: 导出 internal FolderSearchBlock 组合函数（渲染目录内搜索输入与递归选项行并上报实测搜索块高度）
[POS]: ui/folder 的目录页搜索区块层。FolderTopBar 在浏览态且搜索展开时挂载，经 onGloballyPositioned 测量高度交给 FolderScreen 写入 AppTopBarObstruction，输入接入一次性自动聚焦与清除回焦。不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity

@Composable
internal fun FolderSearchBlock(
    state: FolderTopBarState,
    actions: FolderUiActions,
) {
    val uiState = state.uiState
    val density = LocalDensity.current
    val searchAutoFocus = state.searchAutoFocus
    val onSearchAutoFocusHandled = state.onSearchAutoFocusHandled
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coordinates ->
                val heightDp = with(density) {
                    coordinates.size.height.toDp().value
                }
                state.onSearchBlockHeightChange(heightDp)
            },
    ) {
        FolderSearchInput(
            query = uiState.searchQuery,
            onQueryChange = actions.onSearchQueryChange,
            onClearQuery = actions.onClearSearch,
            autoFocus = searchAutoFocus,
            onAutoFocusHandled = onSearchAutoFocusHandled,
        )
        if (uiState.isSearchActive) {
            FolderSearchOptionsRow(
                recursive = uiState.searchRecursive,
                resultCount = uiState.items.size,
                onToggleRecursive = actions.onToggleSearchRecursive,
            )
        }
    }
}
