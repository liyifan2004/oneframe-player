/*
[INPUT]: 依赖 Compose runtime（Composable）、ui.focus.FocusRequester 与同包 FolderUiState、FolderUiActions、rememberFolderScreenLayout、rememberFolderScreenScroll、rememberFolderScreenFocusRequesters、rememberFolderScreenFocus、FolderScreenFocusInput、rememberFolderVisibilityTransition、FolderScreenScaffold、FolderScreenScaffoldInput
[OUTPUT]: 导出 internal FolderScreen（目录页顶层可组合屏幕：接收 uiState、searchExpanded、actions 与可选焦点 requester / 自动聚焦回调，支持外部注入 searchButtonFocusRequester 作为关闭弹窗的持久锚点）
[POS]: ui/folder 的目录页顶层可组合入口。FolderScreen 从 FolderUiState 派生布局、滚动与焦点状态后交由 FolderScreenScaffold 装配顶栏、多选底栏与内容主体；FolderRoute 与页面级预览调用它，保持无状态可预览。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.runtime.Composable
import androidx.compose.ui.focus.FocusRequester

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FolderScreen(
    uiState: FolderUiState,
    searchExpanded: Boolean,
    actions: FolderUiActions,
    tagActionFocusRequester: FocusRequester? = null,
    searchAutoFocus: Boolean = false,
    onSearchAutoFocusHandled: () -> Unit = {},
    titleRenameFocusRequester: FocusRequester? = null,
    queueMenuFocusRequester: FocusRequester? = null,
    searchButtonFocusRequester: FocusRequester? = null,
) {
    val layout = rememberFolderScreenLayout(uiState, searchExpanded)
    val scroll = rememberFolderScreenScroll(uiState, layout.dualPane)
    val requesters = rememberFolderScreenFocusRequesters(
        searchButtonFocusRequester = searchButtonFocusRequester,
        titleRenameFocusRequester = titleRenameFocusRequester,
        queueMenuFocusRequester = queueMenuFocusRequester,
    )
    val focus = rememberFolderScreenFocus(
        FolderScreenFocusInput(
            initialFocusKey = layout.initialFocusKey,
            searchExpanded = searchExpanded,
            folder = layout.folder,
            selectionMode = uiState.selectionMode,
            searchFocused = layout.searchFocused,
            selectionRenameFocusRequester = requesters.selectionRenameFocusRequester,
            searchButtonFocusRequester = requesters.searchButtonFocusRequester,
        ),
    )
    FolderScreenScaffold(
        FolderScreenScaffoldInput(
            uiState = uiState,
            actions = actions,
            layout = layout,
            scroll = scroll,
            focus = focus,
            visibility = rememberFolderVisibilityTransition(),
            searchExpanded = searchExpanded,
            searchAutoFocus = searchAutoFocus,
            onSearchAutoFocusHandled = onSearchAutoFocusHandled,
            requesters = requesters,
            tagActionFocusRequester = tagActionFocusRequester,
        ),
    )
}
