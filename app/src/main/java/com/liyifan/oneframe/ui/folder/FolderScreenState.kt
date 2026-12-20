/*
[INPUT]: 依赖 Compose runtime（Composable、remember、saveable.rememberSaveable、通过 ui.components 读取窗口尺寸）、ui.components.rememberAppWindowSize、domain（MediaFolderTree、MediaSelectionPolicy、MediaSelectionSummary、MediaSelectionTarget、Breadcrumb、ImportedFolderEntity）、data 与 R.string 的 folder_* 资源
[OUTPUT]: 导出 FolderScreenLayout、FolderScreenScroll、FolderScreenFocusRequesters 数据类与 rememberFolderScreenLayout、rememberFolderScreenScroll、rememberFolderScreenFocusRequesters 组合函数
[POS]: ui/folder 的目录页派生状态层。FolderScreen 用它计算双窗格判定、空/不存在态、初始焦点 key、目录标题与选择摘要、滚动键与记忆恢复、焦点 requester 回退；各子组件只接收结果数据。不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.Breadcrumb
import com.liyifan.oneframe.domain.MediaFolderTree
import com.liyifan.oneframe.domain.MediaSelectionPolicy
import com.liyifan.oneframe.ui.components.rememberAppWindowSize

private data class FolderScreenLabels(
    val displayFolderName: String,
    val crumbs: List<Breadcrumb>,
    val directoryTitle: String,
    val directoryMediaCount: Int,
)

@Composable
internal fun rememberFolderScreenLayout(
    uiState: FolderUiState,
    searchExpanded: Boolean,
): FolderScreenLayout {
    val folder = uiState.folder
    val windowSize = rememberAppWindowSize()
    val dualPane = shouldShowFolderDualPane(
        widthClass = windowSize.widthClass,
        searchActive = uiState.isSearchActive,
        searchExpanded = searchExpanded,
    )
    val notFoundShown = !uiState.isLoading && !uiState.loadFailed && (uiState.notFound || folder == null)
    val emptyDirectoryShown = !uiState.isLoading &&
        folder != null &&
        !uiState.notFound &&
        isFolderDirectoryEmpty(
            subfolderCount = uiState.subfolders.size,
            itemCount = uiState.items.size,
            directMediaCount = uiState.mediaInDirectoryCount,
            searchActive = uiState.isSearchActive,
        )
    val searchFocused = searchExpanded || uiState.isSearchActive
    val initialFocusKey = resolveFolderScreenInitialFocusKey(
        uiState = uiState,
        notFoundShown = notFoundShown,
        emptyDirectoryShown = emptyDirectoryShown,
        searchFocused = searchFocused,
    )
    val labels = rememberFolderScreenLabels(uiState)
    val selectionTargets = remember(uiState.items) {
        uiState.items.map { it.toSelectionTarget() }
    }
    val selectionSummary = remember(selectionTargets, uiState.selectedIds) {
        MediaSelectionPolicy.summary(uiState.selectedIds, selectionTargets)
    }
    val desiredFavorite = remember(selectionTargets, uiState.selectedIds) {
        MediaSelectionPolicy.desiredFavorite(uiState.selectedIds, selectionTargets)
    }
    return FolderScreenLayout(
        folder = folder,
        dualPane = dualPane,
        notFoundShown = notFoundShown,
        emptyDirectoryShown = emptyDirectoryShown,
        searchFocused = searchFocused,
        initialFocusKey = initialFocusKey,
        displayFolderName = labels.displayFolderName,
        crumbs = labels.crumbs,
        directoryTitle = labels.directoryTitle,
        directoryMediaCount = labels.directoryMediaCount,
        selectionTargets = selectionTargets,
        selectionSummary = selectionSummary,
        desiredFavorite = desiredFavorite,
    )
}

@Composable
private fun rememberFolderScreenLabels(uiState: FolderUiState): FolderScreenLabels {
    val folder = uiState.folder
    val rootFolderLabel = stringResource(R.string.home_internal_storage)
    val folderTitleFallback = stringResource(R.string.folder_title_fallback)
    val displayFolderName = when {
        folder == null -> folderTitleFallback
        MediaFolderTree.normalizePath(folder.sourcePath).isEmpty() -> rootFolderLabel
        else -> folder.name
    }
    val crumbs = remember(displayFolderName, uiState.currentPath) {
        buildBreadcrumbs(displayFolderName, uiState.currentPath)
    }
    val directoryTitle = folderDirectoryTitle(displayFolderName, uiState.currentPath)
    val directoryMediaCount = folderDirectoryMediaCount(uiState.allItems, uiState.currentPath)
    return FolderScreenLabels(
        displayFolderName = displayFolderName,
        crumbs = crumbs,
        directoryTitle = directoryTitle,
        directoryMediaCount = directoryMediaCount,
    )
}

@Composable
internal fun rememberFolderScreenScroll(
    uiState: FolderUiState,
    dualPane: Boolean,
): FolderScreenScroll {
    val scrollMemory = rememberSaveable(
        saver = FolderScrollMemory.Saver,
    ) { FolderScrollMemory() }
    val layoutTag = if (dualPane) "dual" else "single"
    val scrollKey = buildString {
        append(if (uiState.gridMode) "grid" else "list")
        append(':').append(uiState.currentPath)
        append(':').append(uiState.sortField.name)
        append(':').append(uiState.sortDirection.name)
        append(':').append(uiState.playbackFilter.name)
        append(':').append(uiState.mediaTypeFilter.name)
        append(':').append(uiState.onlyFavorites)
        append(':').append(uiState.selectedTagId?.toString() ?: "all-tags")
        append(':').append(if (uiState.isSearchActive) "search" else "browse")
        append(':').append(uiState.searchRecursive)
        append(':').append(uiState.searchQuery)
        append(':').append(layoutTag)
    }
    val memoryKey = scrollKey.dropLast(layoutTag.length + 1)
    val scrollRestore = resolveFolderScrollRestore(scrollMemory[memoryKey], layoutTag)
    return FolderScreenScroll(
        scrollMemory = scrollMemory,
        memoryKey = memoryKey,
        layoutTag = layoutTag,
        scrollKey = scrollKey,
        restore = scrollRestore,
    )
}

@Composable
internal fun rememberFolderScreenFocusRequesters(
    searchButtonFocusRequester: FocusRequester?,
    titleRenameFocusRequester: FocusRequester?,
    queueMenuFocusRequester: FocusRequester?,
): FolderScreenFocusRequesters {
    val fallbackSearchButtonFocusRequester = remember { FocusRequester() }
    val effectiveSearchButtonFocusRequester =
        searchButtonFocusRequester ?: fallbackSearchButtonFocusRequester
    val localTitleRenameFocusRequester = remember { FocusRequester() }
    val localQueueMenuFocusRequester = remember { FocusRequester() }
    val selectionRenameFocusRequester =
        titleRenameFocusRequester ?: localTitleRenameFocusRequester
    val effectiveQueueMenuFocusRequester =
        queueMenuFocusRequester ?: localQueueMenuFocusRequester
    return FolderScreenFocusRequesters(
        searchButtonFocusRequester = effectiveSearchButtonFocusRequester,
        queueMenuFocusRequester = effectiveQueueMenuFocusRequester,
        selectionRenameFocusRequester = selectionRenameFocusRequester,
    )
}
