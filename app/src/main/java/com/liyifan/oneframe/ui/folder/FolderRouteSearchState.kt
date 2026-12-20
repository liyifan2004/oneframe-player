/*
[INPUT]: 依赖 Compose runtime（Composable、LaunchedEffect、getValue/setValue、mutableStateOf、remember、saveable.rememberSaveable、Stable）与同包 FolderUiState、shouldCollapseFolderSearch
[OUTPUT]: 导出 internal class FolderRouteSearchState（searchExpanded/searchAutoFocus 可读写属性）与 rememberFolderRouteSearchState 组合函数
[POS]: ui/folder 的目录路由搜索展开状态层。FolderRoute 用它保存搜索展开与一次性自动聚焦标记，路径实际变化经 shouldCollapseFolderSearch 判定后收起搜索并清除自动聚焦。不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

@Stable
internal class FolderRouteSearchState(
    private val readExpanded: () -> Boolean,
    private val writeExpanded: (Boolean) -> Unit,
    private val readAutoFocus: () -> Boolean,
    private val writeAutoFocus: (Boolean) -> Unit,
) {
    var searchExpanded: Boolean
        get() = readExpanded()
        set(value) = writeExpanded(value)

    var searchAutoFocus: Boolean
        get() = readAutoFocus()
        set(value) = writeAutoFocus(value)
}

@Composable
internal fun rememberFolderRouteSearchState(uiState: FolderUiState): FolderRouteSearchState {
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    var searchAutoFocus by rememberSaveable { mutableStateOf(false) }
    var lastSearchPath by rememberSaveable { mutableStateOf(uiState.currentPath) }
    LaunchedEffect(uiState.currentPath) {
        if (!shouldCollapseFolderSearch(lastSearchPath, uiState.currentPath)) return@LaunchedEffect
        lastSearchPath = uiState.currentPath
        searchAutoFocus = false
        searchExpanded = false
    }
    return remember {
        FolderRouteSearchState(
            readExpanded = { searchExpanded },
            writeExpanded = { searchExpanded = it },
            readAutoFocus = { searchAutoFocus },
            writeAutoFocus = { searchAutoFocus = it },
        )
    }
}
