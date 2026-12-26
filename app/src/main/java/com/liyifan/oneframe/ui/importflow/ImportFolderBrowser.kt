/*
[INPUT]: 依赖 Compose foundation（Box/BoxWithConstraints/Column/Row/PaddingValues/fillMaxSize/fillMaxWidth/fillMaxHeight/widthIn/heightIn/padding/consumeWindowInsets/WindowInsets 无关）、animation（AnimatedContent、AnimatedVisibility、togetherWith）、Material3.Text、runtime（Composable、remember）、ui.platform.LocalLayoutDirection、ui.res（stringResource、pluralStringResource）、ui.focus（focusRequester、focusRestorer）、ui.semantics（paneTitle 无关）、ui.unit.dp；依赖 domain（ImportFolderTreeNode、ImportError、FolderTreeSearchPolicy、MediaFolderTree、ScreenLayoutPolicy、ImportFolderTreeNode）；依赖 ui.components（AppStatusBanner、AppStatusBannerOptions、AppStatusBannerTone、AppTextButton、SectionHeader）、ui.theme（appDesignPalette、AppComponentTokens、AppIcons、AppLayout、AppSpacing、AppTextStyles、Spacing、Motion）；依赖同包 ImportComponents（LimitedAccessBanner、CurrentFolderCard、GroupedRowContainer、FolderNodeRow、DirectMediaRow、importStatusLiveRegion）、FolderSearchResults、ImportSearchInput、ImportDirectorySections.ImportDirectoryItems、ImportContentStates 状态函数与 ImportModels
[OUTPUT]: 导出 internal ImportContentBody（按加载/扫描失败/扫描取消/无媒体/浏览态分支分发）；文件内私有 ImportFolderBrowser、ImportScanFailedBanner（对称栅格 Error 档重试条）、ImportSearchVisibility（ImportSearchInput 接入搜索自动聚焦）、ImportBrowserContent（搜索与目录 AnimatedContent 切换）、ImportSearchBranch（FolderSearchResults 传入 bottomInset）与 ImportDirectoryList（BoxWithConstraints 限宽 LazyColumn 与 initialFocusGroup）
[POS]: ui/importflow 的导入内容主体布局层。ImportContentScaffold 的内容槽调用 ImportContentBody；本文件只做场景分发与列表外壳，条目渲染委托 ImportDirectorySections，全屏状态委托 ImportContentStates。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.importflow

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.FolderTreeSearchPolicy
import com.liyifan.oneframe.domain.ImportFolderTreeNode
import com.liyifan.oneframe.domain.ScreenLayoutPolicy
import com.liyifan.oneframe.ui.components.AppStatusBanner
import com.liyifan.oneframe.ui.components.AppStatusBannerOptions
import com.liyifan.oneframe.ui.components.AppStatusBannerTone
import com.liyifan.oneframe.ui.components.AppTextButton
import com.liyifan.oneframe.ui.components.initialFocusGroup
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppLayout
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

@Composable
internal fun ImportContentBody(
    input: ImportContentInput,
    derived: ImportContentDerived,
    local: ImportContentLocalState,
    padding: PaddingValues,
) {
    val uiState = input.uiState
    val layoutDirection = LocalLayoutDirection.current
    val insets = ImportBodyInsets(
        safeStart = padding.calculateStartPadding(layoutDirection),
        safeEnd = padding.calculateEndPadding(layoutDirection),
        padding = padding,
    )
    val context = ImportBodyContext(input, derived, local, insets)
    when {
        uiState.isLoading || derived.importingWithoutTree -> ImportLoadingState(context)
        derived.root == null && uiState.errorMessage != null -> ImportScanErrorState(context)
        derived.root == null && uiState.scanCancelled -> ImportScanCancelledState(context)
        derived.root == null || !derived.hasMedia -> ImportNoMediaState(context)
        else -> ImportFolderBrowser(context)
    }
}

@Composable
private fun ImportFolderBrowser(context: ImportBodyContext) {
    val uiState = context.input.uiState
    val derived = context.derived
    val padding = context.insets.padding
    val root = derived.root ?: return
    val currentNode = uiState.currentNode ?: root
    val errorMessage = derived.errorMessage
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = padding.calculateTopPadding())
            .consumeWindowInsets(padding),
    ) {
        if (errorMessage is ImportError.ScanFailed) {
            ImportScanFailedBanner(context)
        }
        ImportSearchVisibility(context)
        ImportBrowserContent(context, currentNode, Modifier.weight(1f))
    }
}

@Composable
private fun ImportScanFailedBanner(context: ImportBodyContext) {
    val insets = context.insets
    val safeStart = insets.safeStart
    val safeEnd = insets.safeEnd
    val actions = context.input.actions
    val errorMessageText = context.derived.errorMessageText
    val palette = appDesignPalette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = safeStart + AppLayout.groupedInset + AppLayout.rowContentInset,
                end = safeEnd + AppLayout.groupedInset + AppLayout.rowContentInset,
                top = Spacing.s8,
                bottom = Spacing.s8,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
    ) {
        AppStatusBanner(
            title = stringResource(R.string.import_scan_failed_title),
            modifier = Modifier
                .weight(1f)
                .importStatusLiveRegion(),
            options = AppStatusBannerOptions(
                message = errorMessageText.orEmpty(),
                tone = AppStatusBannerTone.Error,
            ),
        )
        AppTextButton(
            onClick = actions.onRefresh,
            modifier = Modifier.heightIn(min = AppComponentTokens.TouchTarget),
        ) {
            Text(
                text = stringResource(R.string.import_retry),
                style = AppTextStyles.label,
                color = palette.textSecondary,
            )
        }
    }
}

@Composable
private fun ImportSearchVisibility(context: ImportBodyContext) {
    val input = context.input
    val uiState = input.uiState
    val insets = context.insets
    val searchExpanded = input.searchExpanded
    val searchAutoFocus = input.searchAutoFocus
    val onSearchAutoFocusHandled = input.onSearchAutoFocusHandled
    AnimatedVisibility(
        visible = searchExpanded || context.derived.searchActive,
        enter = context.local.enterTransition,
        exit = context.local.exitTransition,
    ) {
        ImportSearchInput(
            query = uiState.searchQuery,
            onQueryChange = input.actions.onSearchQueryChange,
            onSubmitSearch = input.actions.onSubmitSearch,
            enabled = !uiState.isImporting,
            autoFocus = searchAutoFocus,
            onAutoFocusHandled = onSearchAutoFocusHandled,
            modifier = Modifier.padding(start = insets.safeStart, end = insets.safeEnd),
        )
    }
}

@Composable
private fun ImportBrowserContent(
    context: ImportBodyContext,
    currentNode: ImportFolderTreeNode,
    modifier: Modifier,
) {
    val local = context.local
    AnimatedContent(
        targetState = context.derived.searchActive,
        modifier = modifier.fillMaxWidth(),
        transitionSpec = { local.enterTransition togetherWith local.exitTransition },
        label = "import-content",
    ) { showSearch ->
        if (showSearch) {
            ImportSearchBranch(context)
        } else {
            ImportDirectoryList(context, currentNode)
        }
    }
}

@Composable
private fun ImportSearchBranch(context: ImportBodyContext) {
    val input = context.input
    val derived = context.derived
    val uiState = input.uiState
    val padding = context.insets.padding
    val insets = context.insets
    val root = derived.root ?: return
    val searchRows = remember(root, uiState.searchQuery) {
        FolderTreeSearchPolicy.visibleRows(root, uiState.searchQuery)
    }
    FolderSearchResults(
        rows = searchRows,
        rootLabel = derived.rootName,
        selectedPaths = derived.selectedPaths,
        importedSourcePaths = uiState.importedSourcePaths,
        limitedAccess = input.limitedAccess,
        onOpenSettings = input.actions.onOpenSettings,
        onRequestMoreAccess = input.actions.onRequestMoreAccess,
        onEnterDirectory = input.actions.onEnterDirectory,
        onToggleSelection = input.actions.onToggleSelection,
        onClearSearch = input.actions.onClearSearch,
        enabled = !uiState.isImporting,
        bottomInset = padding.calculateBottomPadding(),
        modifier = Modifier
            .fillMaxSize()
            .padding(start = insets.safeStart, end = insets.safeEnd),
    )
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun ImportDirectoryList(
    context: ImportBodyContext,
    currentNode: ImportFolderTreeNode,
) {
    val insets = context.insets
    val padding = insets.padding
    val local = context.local
    val derived = context.derived
    val initialFocusRequester = derived.initialFocusRequester
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val maxContentWidth = ScreenLayoutPolicy.contentMaxWidthDp(maxWidth.value)
        LazyColumn(
            state = local.contentListState,
            modifier = Modifier
                .fillMaxHeight()
                .then(
                    if (maxContentWidth != null) {
                        Modifier
                            .widthIn(max = maxContentWidth.dp)
                            .fillMaxWidth()
                    } else {
                        Modifier.fillMaxSize()
                    },
                )
                .focusRestorer()
                .then(
                    if (derived.initialFocusKey?.startsWith("content") == true) {
                        Modifier.initialFocusGroup(initialFocusRequester)
                    } else {
                        Modifier
                    },
                ),
            contentPadding = PaddingValues(
                start = insets.safeStart + AppLayout.groupedInset,
                end = insets.safeEnd + AppLayout.groupedInset,
                top = AppSpacing.screenTop,
                bottom = AppLayout.screenBottom + padding.calculateBottomPadding(),
            ),
        ) {
            importDirectoryItems(context, currentNode)
        }
    }
}
