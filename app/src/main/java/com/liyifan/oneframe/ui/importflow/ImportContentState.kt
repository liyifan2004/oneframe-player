/*
[INPUT]: 依赖 Compose runtime（Composable、remember、mutableStateOf、getValue/setValue、rememberSaveable）、foundation.lazy.rememberLazyListState、ui.platform.LocalFocusManager、ui.focus.FocusRequester、ui.res.stringResource 与 R.string 导入页资源、rememberCoroutineScope；依赖 domain.MediaFolderTree、ImportFolderTreeNode、ImportedFolderStatus；依赖 ui.components.rememberInitialScreenFocusRequester、rememberTelevisionOrKeyboardInput；依赖同包 ImportUiState、ImportContentInput/ImportContentDerived/ImportContentLocalState、ImportPolicy.resolveImportInitialFocusKey、ImportComponents（shouldShowImportBottomBar、shouldShowImportTopBarRefresh、normalizeImportedFolderPaths、importedFolderStatus、selectedFolderRelativeLabel、rememberImportEnterTransition/rememberImportExitTransition）、ImportContentStates.importErrorMessageText
[OUTPUT]: 导出 internal rememberImportContentDerived（派生导入页旗标、焦点 key/请求器、文案与已选条目）、rememberImportContentLocalState（持有 Lazy 状态、焦点请求器、过渡与 rememberSaveable 滚动路径/弹层开关）；文件内私有 rememberImportErrorMessageText、rememberImportProgressLabel、rememberImportedStatusResolver 与 rememberImportSelectedFolderEntries
[POS]: ui/importflow 的导入内容状态派生层。ImportContent 每次组合调用这两个函数得到只读派生态与本地状态载体，再交给效果层与脚手架；不包含布局渲染与副作用。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.importflow

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.ImportFolderTreeNode
import com.liyifan.oneframe.domain.ImportedFolderStatus
import com.liyifan.oneframe.domain.MediaFolderTree
import com.liyifan.oneframe.ui.components.rememberInitialScreenFocusRequester
import com.liyifan.oneframe.ui.components.rememberTelevisionOrKeyboardInput

@Composable
private fun rememberImportErrorMessageText(errorMessage: ImportError?): String? = if (errorMessage == null) {
    null
} else {
    importErrorMessageText(errorMessage)
}

@Composable
private fun rememberImportProgressLabel(uiState: ImportUiState): String? {
    val importProgress = uiState.importProgress
    return when {
        !uiState.isImporting -> null
        importProgress != null -> stringResource(
            R.string.import_importing_progress_format,
            importProgress.completedFolders,
            importProgress.totalFolders,
        )
        else -> stringResource(R.string.import_importing)
    }
}

@Composable
private fun rememberImportedStatusResolver(importedSourcePaths: Set<String>): (String) -> ImportedFolderStatus {
    val normalizedImportedPaths = remember(importedSourcePaths) {
        normalizeImportedFolderPaths(importedSourcePaths)
    }
    return { path -> importedFolderStatus(path, normalizedImportedPaths) }
}

@Composable
private fun rememberImportSelectedFolderEntries(
    root: ImportFolderTreeNode?,
    selectedPaths: Set<String>,
    rootName: String,
    folderPathSeparator: String,
): List<SelectedFolderEntry> = remember(root, selectedPaths, rootName, folderPathSeparator) {
    if (root == null) {
        emptyList()
    } else {
        selectedPaths.mapNotNull { path ->
            MediaFolderTree.findNode(root, path)?.let { node ->
                SelectedFolderEntry(
                    path = path,
                    relativePath = selectedFolderRelativeLabel(rootName, path, folderPathSeparator),
                )
            }
        }
    }
}

@Composable
internal fun rememberImportContentDerived(input: ImportContentInput): ImportContentDerived {
    val uiState = input.uiState
    val root = uiState.root
    val scanProgress = uiState.scanProgress
    val importProgress = uiState.importProgress
    val hasMedia = root != null && root.recursiveMediaCount > 0
    val searchActive = uiState.isSearchResultsShown
    val selectedPaths = remember(uiState.selectedPaths) {
        MediaFolderTree.normalizeSelection(uiState.selectedPaths)
    }
    val importingWithoutTree = !uiState.isLoading && uiState.isImporting && root == null
    val rootName = stringResource(R.string.home_internal_storage)
    val folderPathSeparator = stringResource(R.string.import_folder_path_separator)
    val initialFocusKey = resolveImportInitialFocusKey(uiState, hasMedia, importingWithoutTree, input.searchExpanded)
    val initialFocusRequester = rememberInitialScreenFocusRequester(
        isReady = initialFocusKey != null,
        key = initialFocusKey,
    )
    val folderCount = uiState.selectedFolderCount
    return ImportContentDerived(
        root = root,
        scanProgress = scanProgress,
        importProgress = importProgress,
        hasMedia = hasMedia,
        searchActive = searchActive,
        selectedPaths = selectedPaths,
        folderCount = folderCount,
        errorMessage = uiState.errorMessage,
        errorMessageText = rememberImportErrorMessageText(uiState.errorMessage),
        importedStatusForPath = rememberImportedStatusResolver(uiState.importedSourcePaths),
        rootName = rootName,
        televisionOrKeyboardInput = rememberTelevisionOrKeyboardInput(),
        importingWithoutTree = importingWithoutTree,
        importProgressLabel = rememberImportProgressLabel(uiState),
        initialFocusKey = initialFocusKey,
        initialFocusRequester = initialFocusRequester,
        selectedFolderEntries = rememberImportSelectedFolderEntries(
            root = root,
            selectedPaths = selectedPaths,
            rootName = rootName,
            folderPathSeparator = folderPathSeparator,
        ),
        showBottomBar = shouldShowImportBottomBar(
            hasMedia = hasMedia,
            folderCount = folderCount,
            isLoading = uiState.isLoading,
        ),
        showRefreshAction = shouldShowImportTopBarRefresh(
            hasMedia = hasMedia,
            isLoading = uiState.isLoading,
            isImporting = uiState.isImporting,
            scanFailed = uiState.errorMessage is ImportError.ScanFailed,
        ),
        importTitle = stringResource(R.string.import_title),
    )
}

@Composable
internal fun rememberImportContentLocalState(uiState: ImportUiState): ImportContentLocalState {
    val contentListState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    val resumeFocusScope = rememberCoroutineScope()
    val searchButtonFocusRequester = remember { FocusRequester() }
    val importButtonFocusRequester = remember { FocusRequester() }
    val selectionsButtonFocusRequester = remember { FocusRequester() }
    val enterTransition = rememberImportEnterTransition()
    val exitTransition = rememberImportExitTransition()
    var previousScrollPath by rememberSaveable { mutableStateOf(uiState.currentPath) }
    var showSelectedFoldersSheet by rememberSaveable { mutableStateOf(false) }
    return remember {
        ImportContentLocalState(
            contentListState = contentListState,
            focusManager = focusManager,
            resumeFocusScope = resumeFocusScope,
            searchButtonFocusRequester = searchButtonFocusRequester,
            importButtonFocusRequester = importButtonFocusRequester,
            selectionsButtonFocusRequester = selectionsButtonFocusRequester,
            enterTransition = enterTransition,
            exitTransition = exitTransition,
            readPreviousScrollPath = { previousScrollPath },
            writePreviousScrollPath = { previousScrollPath = it },
            readSheetVisible = { showSelectedFoldersSheet },
            writeSheetVisible = { showSelectedFoldersSheet = it },
        )
    }
}
