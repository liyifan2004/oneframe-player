/*
[INPUT]: 依赖 Compose runtime（getValue/setValue、mutableStateOf、remember、Stable）与 Compose ui.focus.FocusRequester
[OUTPUT]: 导出 internal class FolderRouteFocusState（目录路由焦点 requester 与单条触发 requester 状态）与 rememberFolderRouteFocusState 组合函数
[POS]: ui/folder 的目录路由焦点持有层。FolderRoute 用它记录多选底栏重命名、搜索按钮持久锚点、队列菜单与单条重命名/标签菜单的实际触发 requester，供弹层关闭归还焦点。不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester

@Stable
internal class FolderRouteFocusState(
    val tagActionFocusRequester: FocusRequester,
    val selectionBarRenameFocusRequester: FocusRequester,
    val searchButtonAnchorRequester: FocusRequester,
    val queueMenuFocusRequester: FocusRequester,
) {
    var singleItemRenameTriggerRequester by mutableStateOf<FocusRequester?>(null)
    var singleItemTagTriggerRequester by mutableStateOf<FocusRequester?>(null)
}

@Composable
internal fun rememberFolderRouteFocusState(): FolderRouteFocusState {
    val tagActionFocusRequester = remember { FocusRequester() }
    val selectionBarRenameFocusRequester = remember { FocusRequester() }
    val searchButtonAnchorRequester = remember { FocusRequester() }
    val queueMenuFocusRequester = remember { FocusRequester() }
    return remember {
        FolderRouteFocusState(
            tagActionFocusRequester = tagActionFocusRequester,
            selectionBarRenameFocusRequester = selectionBarRenameFocusRequester,
            searchButtonAnchorRequester = searchButtonAnchorRequester,
            queueMenuFocusRequester = queueMenuFocusRequester,
        )
    }
}
