/*
[INPUT]: 依赖 Compose runtime（Composable、stringResource）、R.string.home_internal_storage、domain（MediaFolderTree、M3uEntry、QueuePlaybackPolicy）、ui.player.PlaybackQueueHandoff 与同包 FolderViewModel、FolderUiState、rememberFolderPlaylistImport、rememberFolderPlaylistExport、playlistSourceName、FolderPlaylistImport、FolderPlaylistExport
[OUTPUT]: 导出 internal data class FolderRoutePlaybackActions 与 rememberFolderRouteImport、rememberFolderRoutePlaybackActions 组合函数
[POS]: ui/folder 的目录路由播放列表与播放交接层。FolderRoute 用它装配 M3U 导入/导出协调器、播放全部/随机播放的可见顺序交接与导出可见条目快照；播放交接写入由来源文件夹、路径、搜索、筛选与排序条件生成的 QueueOrderIdentity 队列标识供队列顺序持久化，动作闭包不在此持有状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.M3uEntry
import com.liyifan.oneframe.domain.MediaFolderTree
import com.liyifan.oneframe.domain.QueuePlaybackPolicy
import com.liyifan.oneframe.ui.player.PlaybackQueueHandoff
import com.liyifan.oneframe.ui.player.QueueOrderFolderScope
import com.liyifan.oneframe.ui.player.QueueOrderIdentity

@Composable
internal fun rememberFolderRouteImport(
    viewModel: FolderViewModel,
    uiState: FolderUiState,
    onItemClick: (Long) -> Unit,
): FolderPlaylistImport = rememberFolderPlaylistImport(
    libraryItems = { uiState.allItems },
    onPlayQueue = { mediaIds ->
        val firstId = mediaIds.firstOrNull()
        if (firstId != null) {
            PlaybackQueueHandoff.set(
                mediaIds = mediaIds,
                initialMediaId = firstId,
                queueKey = QueueOrderIdentity.playlist(uiState.folder?.id, uiState.currentPath),
            )
            onItemClick(firstId)
        }
    },
    onMessage = viewModel::postInfoMessage,
    resetKey = uiState.folder?.id to uiState.currentPath,
)

@Composable
internal fun rememberFolderRoutePlaybackActions(
    uiState: FolderUiState,
    onItemClick: (Long) -> Unit,
    viewModel: FolderViewModel,
): FolderRoutePlaybackActions {
    val startVisiblePlayback: (Boolean) -> Unit = { shuffle ->
        val order = QueuePlaybackPolicy.buildPlayOrder(
            mediaIds = uiState.items.map { item -> item.id },
            shuffle = shuffle,
        )
        val firstId = order.firstOrNull()
        if (firstId != null) {
            PlaybackQueueHandoff.set(order, queueKey = if (shuffle) null else uiState.queueOrderKey())
            onItemClick(firstId)
        }
    }
    val rootFolderLabel = stringResource(R.string.home_internal_storage)
    val playlistExport = rememberFolderPlaylistExport(onMessage = viewModel::postInfoMessage)
    val exportVisiblePlaylist: () -> Unit = {
        val sourceFolderName = uiState.folder?.let { folder ->
            if (MediaFolderTree.normalizePath(folder.sourcePath).isEmpty()) {
                rootFolderLabel
            } else {
                folder.name
            }
        }
        playlistExport.onExportRequested(
            playlistSourceName(sourceFolderName, uiState.currentPath),
            uiState.items.map { item ->
                M3uEntry(title = item.title, uri = item.uri, durationMs = item.durationMs)
            },
        )
    }
    return FolderRoutePlaybackActions(
        playlistExport = playlistExport,
        startVisiblePlayback = startVisiblePlayback,
        exportVisiblePlaylist = exportVisiblePlaylist,
    )
}

/** 目录页当前可见队列的持久化标识：来源文件夹与路径加搜索、筛选、排序条件。 */
internal fun FolderUiState.queueOrderKey(): String = QueueOrderIdentity.folder(
    QueueOrderFolderScope(
        folderId = folder?.id,
        relativePath = currentPath,
        searchQuery = searchQuery,
        searchRecursive = searchRecursive,
        playbackFilter = playbackFilter.name,
        mediaTypeFilter = mediaTypeFilter.name,
        onlyFavorites = onlyFavorites,
        selectedTagId = selectedTagId,
        sortField = sortField.name,
        sortDirection = sortDirection.name,
    ),
)
