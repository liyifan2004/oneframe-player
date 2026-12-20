/*
[INPUT]: 依赖 Compose foundation（Box、Column、verticalScroll、rememberScrollState、consumeWindowInsets、consumeWindowInsets、padding）、Material3.Text、ui.res（pluralStringResource、stringResource）与 folder_* 资源、ui.components（AppPrimaryButton、BreadcrumbBar、DelayedLoadingIndicator、EmptyState）、ui.theme（AppIcons、AppSpacing、Spacing、appDesignPalette）与同包 FolderUiState、FolderUiActions、FolderScreenLayout、FolderScreenScroll、FolderScreenFocus
[OUTPUT]: 导出 internal FolderLoadingState、FolderLoadFailedState、FolderNotFoundState、FolderEmptyDirectoryState 组合函数
[POS]: ui/folder 的目录页全屏状态层。FolderScreenBody 在加载中、加载失败、不存在与空目录分支调用它们：加载态居中显示延迟加载指示器，失败/不存在/空目录态可垂直滚动并消费 Scaffold safeDrawing 内边距，空目录按 hiddenCount 展示隐藏说明或返回上级/返回上一页主按钮。不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.Breadcrumb
import com.liyifan.oneframe.ui.components.AppPrimaryButton
import com.liyifan.oneframe.ui.components.BreadcrumbBar
import com.liyifan.oneframe.ui.components.DelayedLoadingIndicator
import com.liyifan.oneframe.ui.components.EmptyState
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.Spacing

@Composable
internal fun FolderLoadingState(padding: PaddingValues) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        contentAlignment = Alignment.Center,
    ) {
        DelayedLoadingIndicator()
    }
}

@Composable
internal fun FolderLoadFailedState(
    onRetryLoad: () -> Unit,
    initialFocusRequester: FocusRequester,
    padding: PaddingValues,
) {
    val layoutDirection = LocalLayoutDirection.current
    val safeStart = padding.calculateStartPadding(layoutDirection)
    val safeEnd = padding.calculateEndPadding(layoutDirection)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .consumeWindowInsets(padding)
            .verticalScroll(rememberScrollState())
            .padding(
                start = safeStart + AppSpacing.screenHorizontal,
                end = safeEnd + AppSpacing.screenHorizontal,
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + AppSpacing.screenBottom,
            ),
        contentAlignment = Alignment.Center,
    ) {
        EmptyState(
            icon = AppIcons.ErrorOutline,
            title = stringResource(R.string.folder_load_failed_title),
            description = stringResource(R.string.folder_load_failed_description),
            action = {
                AppPrimaryButton(
                    text = stringResource(R.string.folder_retry),
                    onClick = onRetryLoad,
                    modifier = Modifier.focusRequester(initialFocusRequester),
                )
            },
        )
    }
}

@Composable
internal fun FolderNotFoundState(
    onBack: () -> Unit,
    initialFocusRequester: FocusRequester,
    padding: PaddingValues,
) {
    val layoutDirection = LocalLayoutDirection.current
    val safeStart = padding.calculateStartPadding(layoutDirection)
    val safeEnd = padding.calculateEndPadding(layoutDirection)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .consumeWindowInsets(padding)
            .verticalScroll(rememberScrollState())
            .padding(
                start = safeStart,
                end = safeEnd,
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + AppSpacing.screenBottom,
            ),
        contentAlignment = Alignment.Center,
    ) {
        EmptyState(
            icon = AppIcons.FolderOpen,
            title = stringResource(R.string.folder_not_found_title),
            description = stringResource(R.string.folder_not_found_description),
            action = {
                AppPrimaryButton(
                    text = stringResource(R.string.folder_back),
                    onClick = onBack,
                    modifier = Modifier.focusRequester(initialFocusRequester),
                )
            },
        )
    }
}

@Composable
internal fun FolderEmptyDirectoryState(
    uiState: FolderUiState,
    crumbs: List<Breadcrumb>,
    actions: FolderUiActions,
    initialFocusRequester: FocusRequester,
    padding: PaddingValues,
) {
    val layoutDirection = LocalLayoutDirection.current
    val safeStart = padding.calculateStartPadding(layoutDirection)
    val safeEnd = padding.calculateEndPadding(layoutDirection)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = padding.calculateTopPadding())
            .consumeWindowInsets(padding),
    ) {
        if (uiState.currentPath.isNotEmpty()) {
            BreadcrumbBar(
                crumbs = crumbs,
                onNavigate = actions.onOpenDirectory,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = safeStart + AppSpacing.screenHorizontal,
                        end = safeEnd + AppSpacing.screenHorizontal,
                        top = Spacing.s8,
                        bottom = Spacing.s4,
                    ),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(
                    start = safeStart,
                    end = safeEnd,
                    bottom = padding.calculateBottomPadding() + AppSpacing.screenBottom,
                ),
            contentAlignment = Alignment.Center,
        ) {
            FolderEmptyDirectoryContent(
                uiState = uiState,
                onBack = actions.onBack,
                onNavigateUp = actions.onNavigateUp,
                onOpenHidden = actions.onOpenHidden,
                initialFocusRequester = initialFocusRequester,
            )
        }
    }
}

@Composable
private fun FolderEmptyDirectoryContent(
    uiState: FolderUiState,
    onBack: () -> Unit,
    onNavigateUp: () -> Unit,
    onOpenHidden: () -> Unit,
    initialFocusRequester: FocusRequester,
) {
    val emptyDescription = if (uiState.currentPath.isEmpty()) {
        stringResource(R.string.folder_empty_description_root)
    } else {
        stringResource(R.string.folder_empty_description_nested)
    }
    val hiddenCount = uiState.hiddenCount
    if (hiddenCount > 0) {
        EmptyState(
            icon = AppIcons.VisibilityOff,
            title = stringResource(R.string.folder_hidden_empty_title),
            description = pluralStringResource(
                R.plurals.folder_hidden_empty_description,
                hiddenCount,
                hiddenCount,
            ),
            action = {
                AppPrimaryButton(
                    text = stringResource(R.string.folder_hidden_empty_open_hidden),
                    onClick = onOpenHidden,
                    modifier = Modifier.focusRequester(initialFocusRequester),
                )
            },
        )
    } else {
        EmptyState(
            icon = AppIcons.FolderOpen,
            title = stringResource(R.string.folder_empty_title),
            description = emptyDescription,
            action = {
                if (uiState.currentPath.isNotEmpty()) {
                    AppPrimaryButton(
                        text = stringResource(R.string.folder_back_to_parent),
                        onClick = onNavigateUp,
                        modifier = Modifier.focusRequester(initialFocusRequester),
                    )
                } else {
                    AppPrimaryButton(
                        text = stringResource(R.string.folder_back),
                        onClick = onBack,
                        modifier = Modifier.focusRequester(initialFocusRequester),
                    )
                }
            },
        )
    }
}
