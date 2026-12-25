/*
[INPUT]: 依赖 Compose ui.tooling.preview.Preview、domain（AppAppearance、FolderDirectoryNode、MediaType）、data（ImportedFolderEntity、MediaItemEntity）、ui.theme.OneFrameTheme 与同包 FolderScreen、FolderUiState、FolderUiActions
[OUTPUT]: 导出 internal FolderScreenEmptyPreview 与 FolderScreenDualPanePreview 页面级 @Preview（360×720 空目录态与 1280×800 展开宽度双窗格态）及文件内私有 folderPreviewActions
[POS]: ui/folder 的目录页页面级预览样本。经 OneFrameTheme(appearance = AppAppearance()) 组合主题，用固定样本状态与空回调演示空目录与双窗格布局，不持有业务状态、不访问 ViewModel。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.FolderDirectoryNode
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.ui.theme.OneFrameTheme

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun FolderScreenEmptyPreview() {
    OneFrameTheme(appearance = AppAppearance()) {
        FolderScreen(
            uiState = FolderUiState(
                isLoading = false,
                folder = ImportedFolderEntity(
                    id = 1L,
                    name = "Movies",
                    sourcePath = "/storage/emulated/0/Movies",
                    importedAt = 0L,
                ),
                totalMediaCount = 0,
                mediaInDirectoryCount = 0,
            ),
            searchExpanded = false,
            actions = folderPreviewActions(),
        )
    }
}

@Preview(showBackground = true, widthDp = 1280, heightDp = 800)
@Composable
private fun FolderScreenDualPanePreview() {
    OneFrameTheme(appearance = AppAppearance()) {
        val currentItems = listOf(
            MediaItemEntity(
                id = 1L,
                folderId = 1L,
                uri = "content://media/1",
                title = "Alpha",
                fileName = "alpha.mp4",
                mediaType = MediaType.VIDEO,
                durationMs = 60_000L,
                sizeBytes = 1_000L,
                relativePath = "alpha.mp4",
                parentPath = "",
                addedAt = 1L,
            ),
        )
        FolderScreen(
            uiState = FolderUiState(
                isLoading = false,
                folder = ImportedFolderEntity(
                    id = 1L,
                    name = "Movies",
                    sourcePath = "/storage/emulated/0/Movies",
                    importedAt = 0L,
                ),
                subfolders = listOf(
                    FolderDirectoryNode(
                        path = "Season",
                        name = "Season",
                        mediaCount = 1,
                        subfolderCount = 0,
                    ),
                    FolderDirectoryNode(
                        path = "Extras",
                        name = "Extras",
                        mediaCount = 2,
                        subfolderCount = 0,
                    ),
                ),
                items = currentItems,
                totalMediaCount = 1,
                mediaInDirectoryCount = 1,
            ),
            searchExpanded = false,
            actions = folderPreviewActions(),
        )
    }
}

private fun folderPreviewActions(): FolderUiActions = FolderUiActions(
    onToggleViewMode = {},
    onOpenSearch = {},
    onCloseSearch = {},
    onSearchQueryChange = {},
    onToggleSearchRecursive = {},
    onClearSearch = {},
    onSortFieldChange = {},
    onSortDirectionChange = {},
    onPlaybackFilterChange = {},
    onMediaTypeFilterChange = {},
    onOnlyFavoritesChange = {},
    onTagFilterChange = {},
    onToggleFavorite = {},
    onEditMediaTags = { _, _ -> },
    onClearFilters = {},
    onNavigateUp = {},
    onOpenDirectory = {},
    onItemClick = {},
    onPlayAll = {},
    onShuffleAll = {},
    onExportPlaylist = {},
    isExportingPlaylist = false,
    onImportPlaylist = {},
    isImportingPlaylist = false,
    onEnterSelection = {},
    onToggleSelection = {},
    onSelectAll = {},
    onDeselectAll = {},
    onClearSelection = {},
    onSetSelectedFavorite = {},
    onRequestRenameTitle = {},
    onRequestRenameItem = { _, _ -> },
    onRequestTags = {},
    onMarkSelectedWatched = {},
    onMarkSelectedUnwatched = {},
    onHideSelected = {},
    onRemoveSelected = {},
    onHideItem = {},
    onRequestRemoveItem = { _, _ -> },
    onOpenPlaybackHistory = {},
    onBack = {},
)
