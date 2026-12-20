/*
[INPUT]: 依赖 Compose runtime.Composable、ui.components.rememberFocusReturnOnDismiss 与同包 FolderViewModel、FolderUiState、FolderTitleEditState、FolderTagUiState、FolderPlaylistImport、FolderRouteFocusState、FolderTagDialog、RenameMediaDialog、PlaylistImportConfirmDialog
[OUTPUT]: 导出 internal data class FolderRouteDialogInput 与 FolderRouteDialogs 组合函数（按状态挂载标签弹层、重命名弹窗与待确认 M3U 导入弹窗并归还各自触发焦点）
[POS]: ui/folder 的目录路由弹层挂载层。FolderRoute 在屏幕下方按 tagState/titleEditState/playlistImport 状态装配三个弹层，标签弹层关闭经 rememberFocusReturnOnDismiss 归还实际触发 requester。不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.compose.runtime.Composable
import androidx.compose.ui.focus.FocusRequester
import com.liyifan.oneframe.ui.components.rememberFocusReturnOnDismiss

@Composable
internal fun FolderRouteDialogs(
    input: FolderRouteDialogInput,
    focusState: FolderRouteFocusState,
    selectionRenameFocusRequester: FocusRequester,
) {
    val viewModel = input.viewModel
    val tagState = input.tagState
    val titleEditState = input.titleEditState
    val playlistImport = input.playlistImport
    val singleItemTagTriggerRequester = focusState.singleItemTagTriggerRequester
    val tagReturnFocusRequester = if (input.uiState.selectionMode) {
        focusState.tagActionFocusRequester
    } else {
        singleItemTagTriggerRequester ?: selectionRenameFocusRequester
    }
    rememberFocusReturnOnDismiss(
        visible = tagState.visible,
        restoreRequester = tagReturnFocusRequester,
    )
    if (tagState.visible) {
        FolderTagDialog(
            state = tagState,
            onDismiss = viewModel::dismissTagDialog,
            onToggleTag = viewModel::toggleTagForSelected,
            onCreateTag = viewModel::createTagForSelected,
            returnFocusRequester = tagReturnFocusRequester,
        )
    }
    if (titleEditState.visible) {
        val singleItemRenameTriggerRequester = focusState.singleItemRenameTriggerRequester
        RenameMediaDialog(
            state = titleEditState,
            onConfirm = viewModel::renameMediaTitle,
            onInputChange = viewModel::clearTitleEditError,
            onDismiss = viewModel::dismissTitleEditor,
            returnFocusRequester = singleItemRenameTriggerRequester ?: selectionRenameFocusRequester,
        )
    }
    playlistImport.pendingImport?.let { pending ->
        PlaylistImportConfirmDialog(
            pending = pending,
            onConfirm = playlistImport.onConfirmPendingImport,
            onDismiss = playlistImport.onDismissPendingImport,
            returnFocusRequester = focusState.queueMenuFocusRequester,
        )
    }
}
