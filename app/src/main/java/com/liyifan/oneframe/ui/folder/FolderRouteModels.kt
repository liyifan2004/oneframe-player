/*
[INPUT]: 依赖 Compose ui.focus.FocusRequester、同包 FolderViewModel、FolderUiState、FolderPlaylistImport、FolderPlaylistExport、FolderTitleEditState、FolderTagUiState、FolderRouteFocusState、FolderRouteSearchState、FolderRoutePlaybackActions
[OUTPUT]: 导出 internal 数据类 FolderRouteActionEnv（含 onOpenPlaybackHistory）、FolderRouteDialogInput、FolderRouteBackTargets、FolderRoutePlaybackActions
[POS]: ui/folder 的目录路由数据模型层。集中声明目录路由动作装配、弹层挂载、系统返回处理与播放列表交接的输入数据类，让路由辅助文件只保留装配函数。不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

internal data class FolderRouteActionEnv(
    val viewModel: FolderViewModel,
    val uiState: FolderUiState,
    val playlistImport: FolderPlaylistImport,
    val playlist: FolderRoutePlaybackActions,
    val focusState: FolderRouteFocusState,
    val searchState: FolderRouteSearchState,
    val onBack: () -> Unit,
    val onItemClick: (Long) -> Unit,
    val onOpenHidden: () -> Unit,
    val onOpenPlaybackHistory: (Long) -> Unit = {},
)

internal data class FolderRouteDialogInput(
    val viewModel: FolderViewModel,
    val uiState: FolderUiState,
    val tagState: FolderTagUiState,
    val titleEditState: FolderTitleEditState,
    val playlistImport: FolderPlaylistImport,
)

internal data class FolderRouteBackTargets(
    val uiState: FolderUiState,
    val playlistImport: FolderPlaylistImport,
    val titleEditState: FolderTitleEditState,
    val tagState: FolderTagUiState,
    val searchState: FolderRouteSearchState,
)

internal data class FolderRoutePlaybackActions(
    val playlistExport: FolderPlaylistExport,
    val startVisiblePlayback: (Boolean) -> Unit,
    val exportVisiblePlaylist: () -> Unit,
)
