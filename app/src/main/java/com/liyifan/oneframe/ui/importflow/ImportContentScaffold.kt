/*
[INPUT]: 依赖 Compose foundation（Box/BoxWithConstraints/Scaffold 无、WindowInsets.safeDrawing/only/WindowInsetsSides/windowInsetsPadding/imePadding/fillMaxWidth/size/fillMaxSize）、animation.AnimatedVisibility、Material3.Scaffold、runtime.Composable、ui.res.stringResource 与 R.string 导入页资源、ui.semantics（paneTitle、contentDescription、clearAndSetSemantics、semantics）、ui.focus.onFocusChanged/focusRequester、ui.unit.dp；依赖 domain.ScreenLayoutPolicy、ImportError；依赖 ui.components（AppTopBar、AppIconButton、AppIconButtonOptions、AppSpinner）、ui.theme（appDesignPalette、AppIconSize、AppIcons、AppSize、AppLayout 无关）；依赖同包 ImportComponents（ImportBottomBar、ImportBottomBarState、ImportBottomBarActions）、ImportFolderBrowser.ImportContentBody、ImportSelectedFoldersSheet.ImportSelectedFoldersSheetHost 与 ImportModels
[OUTPUT]: 导出 internal ImportContentScaffold（Scaffold 容器：paneTitle、root 焦点采集、safeDrawing 内边距、顶栏/底栏/内容槽与已选清单弹层挂载）；文件内私有 ImportContentTopBar、ImportContentTopBarActions、ImportContentTopBarProgress、ImportContentBottomBarHost 与 ImportContentBottomBarContent
[POS]: ui/importflow 的导入内容脚手架层。ImportContent 组装输入后调用本文件；顶栏搜索按钮与扫描中 AppSpinner/刷新按钮、唯一底栏 imePadding 与 ImportBottomBar 均在此装配；内容槽委托 ImportContentBody。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.importflow

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.ScreenLayoutPolicy
import com.liyifan.oneframe.ui.components.AppIconButton
import com.liyifan.oneframe.ui.components.AppIconButtonOptions
import com.liyifan.oneframe.ui.components.AppSpinner
import com.liyifan.oneframe.ui.components.AppTopBar
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppSize
import com.liyifan.oneframe.ui.theme.appDesignPalette

@Composable
internal fun ImportContentScaffold(
    input: ImportContentInput,
    derived: ImportContentDerived,
    local: ImportContentLocalState,
) {
    Scaffold(
        modifier = Modifier
            .semantics { paneTitle = derived.importTitle }
            .onFocusChanged { local.rootHasFocus = it.hasFocus },
        containerColor = appDesignPalette.bg,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = { ImportContentTopBar(input, derived, local) },
        bottomBar = { ImportContentBottomBarHost(input, derived, local) },
    ) { padding ->
        ImportContentBody(input, derived, local, padding)
    }
    ImportSelectedFoldersSheetHost(input, derived, local)
}

@Composable
private fun ImportContentTopBar(
    input: ImportContentInput,
    derived: ImportContentDerived,
    local: ImportContentLocalState,
) {
    val uiState = input.uiState
    val actions = input.actions
    AppTopBar(
        title = derived.importTitle,
        onBack = {
            if (uiState.currentPath.isEmpty()) actions.onBack() else actions.onNavigateUp()
        },
        backContentDescription = if (uiState.currentPath.isEmpty()) {
            stringResource(R.string.import_back_to_library)
        } else {
            stringResource(R.string.import_back_to_parent)
        },
        actions = { ImportContentTopBarActions(input, derived, local) },
    )
}

@Composable
private fun ImportContentTopBarActions(
    input: ImportContentInput,
    derived: ImportContentDerived,
    local: ImportContentLocalState,
) {
    val actions = input.actions
    val searchExpanded = input.searchExpanded
    if (derived.hasMedia) {
        AppIconButton(
            icon = if (searchExpanded) AppIcons.Close else AppIcons.Search,
            hint = if (searchExpanded) {
                stringResource(R.string.import_close_search)
            } else {
                stringResource(R.string.import_search_folders)
            },
            onClick = { if (searchExpanded) actions.onCloseSearch() else actions.onOpenSearch() },
            modifier = Modifier.focusRequester(local.searchButtonFocusRequester),
            options = AppIconButtonOptions(
                selected = searchExpanded,
                iconSize = AppIconSize.nav,
            ),
        )
    }
    ImportContentTopBarProgress(input, derived)
}

@Composable
private fun ImportContentTopBarProgress(
    input: ImportContentInput,
    derived: ImportContentDerived,
) {
    val uiState = input.uiState
    if (uiState.isLoading) {
        val scanningLabel = stringResource(R.string.import_scanning)
        Box(
            modifier = Modifier
                .size(AppSize.TouchTarget)
                .semantics { contentDescription = scanningLabel },
            contentAlignment = Alignment.Center,
        ) {
            AppSpinner(
                modifier = Modifier.clearAndSetSemantics { },
                size = AppIconSize.control,
                color = appDesignPalette.textSecondary,
            )
        }
    } else if (derived.showRefreshAction) {
        val refreshEnabled = !uiState.isImporting
        AppIconButton(
            icon = AppIcons.Refresh,
            hint = stringResource(R.string.import_rescan),
            onClick = input.actions.onRefresh,
            options = AppIconButtonOptions(
                enabled = refreshEnabled,
                iconSize = AppIconSize.nav,
            ),
        )
    }
}

@Composable
private fun ImportContentBottomBarHost(
    input: ImportContentInput,
    derived: ImportContentDerived,
    local: ImportContentLocalState,
) {
    AnimatedVisibility(
        visible = derived.showBottomBar,
        enter = local.enterTransition,
        exit = local.exitTransition,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
                )
                .imePadding(),
            contentAlignment = Alignment.Center,
        ) {
            val maxContentWidth = ScreenLayoutPolicy.contentMaxWidthDp(maxWidth.value)
            Box(
                modifier = Modifier
                    .then(
                        if (maxContentWidth != null) {
                            Modifier.widthIn(max = maxContentWidth.dp)
                        } else {
                            Modifier
                        },
                    )
                    .fillMaxWidth(),
            ) {
                ImportContentBottomBarContent(input, derived, local)
            }
        }
    }
}

@Composable
private fun ImportContentBottomBarContent(
    input: ImportContentInput,
    derived: ImportContentDerived,
    local: ImportContentLocalState,
) {
    val uiState = input.uiState
    val actions = input.actions
    ImportBottomBar(
        state = ImportBottomBarState(
            folderCount = derived.folderCount,
            mediaCount = uiState.selectedMediaCount,
            totalSizeBytes = uiState.selectedTotalSizeBytes,
            isImporting = uiState.isImporting,
            importProgress = derived.importProgress,
            errorMessage = if (derived.errorMessage is ImportError.ImportFailed) {
                derived.errorMessageText
            } else {
                null
            },
        ),
        actions = ImportBottomBarActions(
            onImportClick = actions.onImportClick,
            onCancelImport = actions.onCancelImport,
            onShowSelections = { local.showSelectedFoldersSheet = true },
            importButtonModifier = Modifier.focusRequester(local.importButtonFocusRequester),
            selectionsButtonModifier = Modifier.focusRequester(local.selectionsButtonFocusRequester),
        ),
    )
}
