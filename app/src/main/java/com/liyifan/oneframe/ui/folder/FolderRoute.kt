/*
[INPUT]: 依赖 Compose（Composable、LaunchedEffect、getValue/setValue、mutableStateOf、remember、saveable.rememberSaveable）、lifecycle-runtime-compose.collectAsStateWithLifecycle、ui.notice（LocalAppNoticeController、AppNoticeController）、java.util.concurrent.atomic.AtomicLong、kotlinx.coroutines.flow.collectLatest 与同包 FolderViewModel、FolderScreen、FolderUiActions、FolderMessages.toNotice、shouldCollapseFolderSearch、FolderRouteSearchState、FolderRouteFocusState、FolderRoutePlaylist、FolderRouteActions、FolderRouteBackDispatcher、FolderRouteDialogs
[OUTPUT]: 导出 fun FolderRoute（目录页路由入口：连接 ViewModel 状态、全局提示通道、搜索展开状态、播放交接、播放记录跳转回调与返回处理，并装配 FolderScreen 与三个弹层）
[POS]: ui/folder 的目录页路由层。FolderRoute 收集 uiState/tagState/titleEditState 与消息流，经 toNotice 投递 LocalAppNoticeController；搜索展开与自动聚焦经 rememberFolderRouteSearchState 保留，路径实际变化时收起；播放列表导入/导出与可见顺序交接经 FolderRoutePlaylist 装配；动作装配交 buildFolderUiActions，返回处理交 FolderRouteBackDispatcher，弹层挂载交 FolderRouteDialogs。不直接持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liyifan.oneframe.ui.notice.AppNoticeController
import com.liyifan.oneframe.ui.notice.LocalAppNoticeController
import kotlinx.coroutines.flow.collectLatest
import java.util.concurrent.atomic.AtomicLong

@Composable
fun FolderRoute(
    viewModel: FolderViewModel,
    onBack: () -> Unit,
    onItemClick: (Long) -> Unit,
    onOpenHidden: () -> Unit = {},
    onOpenPlaybackHistory: (Long) -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val tagState by viewModel.tagState.collectAsStateWithLifecycle()
    val titleEditState by viewModel.titleEditState.collectAsStateWithLifecycle()
    val noticeController = LocalAppNoticeController.current
    val noticeIds = remember { AtomicLong(0L) }
    FolderRouteNoticeEffect(viewModel, noticeController, noticeIds)
    val searchState = rememberFolderRouteSearchState(uiState)
    val playlistImport = rememberFolderRouteImport(viewModel, uiState, onItemClick)
    val playback = rememberFolderRoutePlaybackActions(uiState, onItemClick, viewModel)
    val focusState = rememberFolderRouteFocusState()
    val selectionBarRenameFocusRequester = focusState.selectionBarRenameFocusRequester
    val searchButtonAnchorRequester = focusState.searchButtonAnchorRequester
    val selectionRenameFocusRequester = if (uiState.selectionMode) {
        selectionBarRenameFocusRequester
    } else {
        searchButtonAnchorRequester
    }
    val actions = buildFolderUiActions(
        FolderRouteActionEnv(
            viewModel = viewModel,
            uiState = uiState,
            playlistImport = playlistImport,
            playlist = playback,
            focusState = focusState,
            searchState = searchState,
            onBack = onBack,
            onItemClick = onItemClick,
            onOpenHidden = onOpenHidden, onOpenPlaybackHistory = onOpenPlaybackHistory,
        ),
    )
    FolderRouteBackDispatcher(
        targets = FolderRouteBackTargets(uiState, playlistImport, titleEditState, tagState, searchState),
        viewModel = viewModel,
        onBack = onBack,
    )
    FolderScreen(
        uiState = uiState,
        searchExpanded = searchState.searchExpanded,
        searchAutoFocus = searchState.searchAutoFocus,
        onSearchAutoFocusHandled = { searchState.searchAutoFocus = false },
        titleRenameFocusRequester = selectionRenameFocusRequester,
        queueMenuFocusRequester = focusState.queueMenuFocusRequester,
        searchButtonFocusRequester = searchButtonAnchorRequester,
        actions = actions,
        tagActionFocusRequester = focusState.tagActionFocusRequester,
    )
    FolderRouteDialogs(
        input = FolderRouteDialogInput(
            viewModel = viewModel,
            uiState = uiState,
            tagState = tagState,
            titleEditState = titleEditState,
            playlistImport = playlistImport,
        ),
        focusState = focusState,
        selectionRenameFocusRequester = selectionRenameFocusRequester,
    )
}

@Composable
private fun FolderRouteNoticeEffect(
    viewModel: FolderViewModel,
    noticeController: AppNoticeController,
    noticeIds: AtomicLong,
) {
    LaunchedEffect(viewModel, noticeController) {
        viewModel.messages.collectLatest { message ->
            noticeController.post(
                message.toNotice(id = "folder-notice-${noticeIds.incrementAndGet()}"),
            )
        }
    }
}
