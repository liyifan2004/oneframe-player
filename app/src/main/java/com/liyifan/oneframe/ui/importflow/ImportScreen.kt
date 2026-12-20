/*
[INPUT]: 依赖 Compose foundation（ExperimentalFoundationApi、ExperimentalLayoutApi、Box/Column/fillMaxWidth/padding/clip/background）、runtime.Composable、ui.tooling.preview.Preview、ui.ExperimentalComposeUiApi、foundation.shape.RoundedCornerShape、ui.unit.dp；依赖 domain（AppAppearance、ImportFolderTreeNode、ImportError、ImportProgress）；依赖 ui.theme（OneFrameTheme、appDesignPalette、AppRadii、AppSpacing、Spacing）；依赖同包 ImportUiState、ImportContentInput/Actions、ImportContentState（rememberImportContentDerived、rememberImportContentLocalState）、ImportContentEffects、ImportContentScaffold、ImportPermissionContent.PermissionContent 与 ImportSelectedFoldersSheet.SelectedFoldersSheetContent/SelectedFolderEntry
[OUTPUT]: 导出 internal ImportContent（保持 20 参数签名的导入内容薄编排：装配动作与输入、派生状态、挂载效果与脚手架）；文件内私有 ImportContentPreview 与 7 个页面级 @Preview（权限引导、加载、扫描失败、无媒体、导入中、无目录树导入中、已选清单弹层）
[POS]: ui/importflow 的导入页内容入口与页面预览层。ImportRoute 在已授权分支调用 ImportContent；本文件只做参数装配与预览，布局拆分在 ImportContentScaffold/ImportFolderBrowser/ImportContentStates，状态与效果分别在同包状态层与效果层。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.importflow

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.tooling.preview.Preview
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.ImportFolderTreeNode
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

@OptIn(ExperimentalComposeUiApi::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun ImportContent(
    uiState: ImportUiState,
    limitedAccess: Boolean,
    searchExpanded: Boolean,
    searchAutoFocus: Boolean,
    onSearchAutoFocusHandled: () -> Unit,
    onBack: () -> Unit,
    onNavigateUp: () -> Unit,
    onRefresh: () -> Unit,
    onCancelScan: () -> Unit,
    onCancelImport: () -> Unit,
    onOpenSettings: () -> Unit,
    onRequestMoreAccess: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onSubmitSearch: () -> Unit,
    onEnterDirectory: (String) -> Unit,
    onToggleSelection: (String) -> Unit,
    onImportClick: () -> Unit,
) {
    val actions = ImportContentActions(
        onBack = onBack,
        onNavigateUp = onNavigateUp,
        onRefresh = onRefresh,
        onCancelScan = onCancelScan,
        onCancelImport = onCancelImport,
        onOpenSettings = onOpenSettings,
        onRequestMoreAccess = onRequestMoreAccess,
        onOpenSearch = onOpenSearch,
        onCloseSearch = onCloseSearch,
        onSearchQueryChange = onSearchQueryChange,
        onClearSearch = onClearSearch,
        onSubmitSearch = onSubmitSearch,
        onEnterDirectory = onEnterDirectory,
        onToggleSelection = onToggleSelection,
        onImportClick = onImportClick,
    )
    val input = ImportContentInput(
        uiState = uiState,
        limitedAccess = limitedAccess,
        searchExpanded = searchExpanded,
        searchAutoFocus = searchAutoFocus,
        onSearchAutoFocusHandled = onSearchAutoFocusHandled,
        actions = actions,
    )
    val derived = rememberImportContentDerived(input)
    val local = rememberImportContentLocalState(uiState)
    ImportContentEffects(input, derived, local)
    ImportContentScaffold(input, derived, local)
}

@Composable
private fun ImportContentPreview(
    uiState: ImportUiState,
    fontScale: Float = 1f,
) {
    OneFrameTheme(appearance = AppAppearance(), fontScale = fontScale) {
        ImportContent(
            uiState = uiState,
            limitedAccess = false,
            searchExpanded = false,
            searchAutoFocus = false,
            onSearchAutoFocusHandled = {},
            onBack = {},
            onNavigateUp = {},
            onRefresh = {},
            onCancelScan = {},
            onCancelImport = {},
            onOpenSettings = {},
            onRequestMoreAccess = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchQueryChange = {},
            onClearSearch = {},
            onSubmitSearch = {},
            onEnterDirectory = {},
            onToggleSelection = {},
            onImportClick = {},
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun ImportScreenPermissionPreview() {
    OneFrameTheme(appearance = AppAppearance()) {
        PermissionContent(
            permanentlyDenied = false,
            deniedOnce = false,
            onBack = {},
            onRequestPermission = {},
            onOpenSettings = {},
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun ImportScreenLoadingPreview() {
    ImportContentPreview(ImportUiState(isLoading = true))
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun ImportScreenErrorPreview() {
    ImportContentPreview(
        ImportUiState(
            root = null,
            errorMessage = ImportError.ScanFailed(detail = null),
        ),
    )
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun ImportScreenEmptyPreview() {
    ImportContentPreview(
        ImportUiState(
            root = ImportFolderTreeNode(
                path = "",
                name = "Internal storage",
                directMedia = emptyList(),
                children = emptyList(),
                recursiveMediaCount = 0,
            ),
        ),
    )
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun ImportScreenImportingPreview() {
    ImportContentPreview(
        ImportUiState(
            root = ImportFolderTreeNode(
                path = "",
                name = "Internal storage",
                directMedia = emptyList(),
                children = listOf(
                    ImportFolderTreeNode(
                        path = "Movies",
                        name = "Movies",
                        directMedia = emptyList(),
                        children = emptyList(),
                        recursiveMediaCount = 12,
                    ),
                ),
                recursiveMediaCount = 12,
            ),
            selectedPaths = setOf("Movies"),
            isImporting = true,
            importProgress = ImportProgress(completedFolders = 2, totalFolders = 5),
        ),
    )
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun ImportScreenImportingWithoutTreePreview() {
    ImportContentPreview(
        ImportUiState(
            isImporting = true,
            importProgress = ImportProgress(completedFolders = 1, totalFolders = 4),
        ),
    )
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun ImportScreenSelectedFoldersSheetPreview() {
    OneFrameTheme(appearance = AppAppearance()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Spacing.s24)
                .clip(
                    RoundedCornerShape(
                        topStart = AppRadii.sheet,
                        topEnd = AppRadii.sheet,
                    ),
                )
                .background(appDesignPalette.surface)
                .padding(
                    start = AppSpacing.sheetHorizontal,
                    end = AppSpacing.sheetHorizontal,
                    bottom = AppSpacing.sheetBottom,
                ),
        ) {
            Column {
                SelectedFoldersSheetContent(
                    entries = listOf(
                        SelectedFolderEntry(path = "Movies", relativePath = "Movies"),
                        SelectedFolderEntry(path = "Music/Live", relativePath = "Music / Live"),
                    ),
                    enabled = true,
                    onRemove = {},
                    onClose = {},
                )
            }
        }
    }
}
