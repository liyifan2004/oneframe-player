/*
[INPUT]: 依赖 Compose runtime（Composable、remember、LaunchedEffect、rememberUpdatedState、getValue/setValue、rememberSaveable、mutableStateOf）、ui.platform.LocalContext、lifecycle.compose.collectAsStateWithLifecycle；依赖 ui.components.AppNavigationBackHandler、ui.notice（LocalAppNoticeController、AppNotice、AppNoticeController）；依赖同包 ImportViewModel、ImportUiState、ImportNotice 映射（formatImportNotice、importNoticeId/importNoticeTone）、ImportRoutePermission、ImportPolicy 的 importBackAction/ImportBackAction、ImportModels 的路由模型与 PermissionContent/ImportContent
[OUTPUT]: 导出 fun ImportRoute（导入页入口：收集 uiState、注册搜索状态与权限协调、挂载提示/完成导入效果、系统返回分派与权限/内容切换）；文件内私有 rememberImportRouteSearchState、ImportRouteNoticeEffect、ImportRouteCompletedImportEffect、ImportRouteBackHandler 与 ImportRouteStage
[POS]: ui/importflow 的导入页路由入口。AppNavHost 调用 ImportRoute；系统返回经 AppNavigationBackHandler 与 importBackAction 优先关闭搜索；全部瞬时结果与权限无变化提示经 LocalAppNoticeController 投递全局提示通道。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.importflow

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liyifan.oneframe.domain.ImportSummary
import com.liyifan.oneframe.ui.components.AppNavigationBackHandler
import com.liyifan.oneframe.ui.notice.AppNotice
import com.liyifan.oneframe.ui.notice.AppNoticeController
import com.liyifan.oneframe.ui.notice.LocalAppNoticeController

@Composable
fun ImportRoute(
    viewModel: ImportViewModel,
    onBack: () -> Unit,
    onImported: (ImportSummary, List<String>) -> Unit,
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val noticeController = LocalAppNoticeController.current
    val search = rememberImportRouteSearchState()
    val permission = rememberImportRoutePermission(viewModel, context, noticeController)
    ImportRouteNoticeEffect(uiState, viewModel, context, noticeController)
    ImportRouteCompletedImportEffect(uiState, viewModel, onImported)
    ImportRouteBackHandler(
        ImportBackState(
            uiState = uiState,
            hasPermission = permission.hasPermission,
            search = search,
            viewModel = viewModel,
            onBack = onBack,
        ),
    )
    ImportRouteStage(
        ImportRouteStageInput(
            uiState = uiState,
            permission = permission,
            search = search,
            context = context,
            viewModel = viewModel,
            onBack = onBack,
        ),
    )
}

@Composable
private fun rememberImportRouteSearchState(): ImportRouteSearchState {
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    var searchAutoFocus by rememberSaveable { mutableStateOf(false) }
    return remember {
        ImportRouteSearchState(
            readExpanded = { searchExpanded },
            writeExpanded = { searchExpanded = it },
            readAutoFocus = { searchAutoFocus },
            writeAutoFocus = { searchAutoFocus = it },
        )
    }
}

@Composable
private fun ImportRouteNoticeEffect(
    uiState: ImportUiState,
    viewModel: ImportViewModel,
    context: Context,
    noticeController: AppNoticeController,
) {
    LaunchedEffect(uiState.pendingNotice, context, noticeController) {
        val notice = uiState.pendingNotice ?: return@LaunchedEffect
        val message = formatImportNotice(context, notice)
        viewModel.consumeNotice()
        noticeController.post(
            AppNotice.plain(
                id = importNoticeId(notice),
                text = message,
                tone = importNoticeTone(notice),
            ),
        )
    }
}

@Composable
private fun ImportRouteCompletedImportEffect(
    uiState: ImportUiState,
    viewModel: ImportViewModel,
    onImported: (ImportSummary, List<String>) -> Unit,
) {
    val currentOnImported by rememberUpdatedState(onImported)
    LaunchedEffect(uiState.completedImportResult) {
        val completion = uiState.completedImportResult ?: return@LaunchedEffect
        currentOnImported(completion.summary, completion.sourcePaths)
        viewModel.consumeCompletedImportResult()
    }
}

@Composable
private fun ImportRouteBackHandler(state: ImportBackState) {
    val uiState = state.uiState
    val search = state.search
    val viewModel = state.viewModel
    val onBack = state.onBack
    val hasPermission = state.hasPermission
    val searchExpanded = search.searchExpanded
    AppNavigationBackHandler(
        enabled = hasPermission &&
            (
                searchExpanded ||
                    uiState.searchQuery.isNotEmpty() ||
                    uiState.currentPath.isNotEmpty()
                ),
    ) {
        when (importBackAction(searchExpanded, uiState.searchQuery, uiState.currentPath)) {
            ImportBackAction.CLOSE_SEARCH -> {
                if (uiState.searchQuery.isNotEmpty()) viewModel.clearSearch()
                search.searchExpanded = false
                search.searchAutoFocus = false
            }
            ImportBackAction.NAVIGATE_UP -> viewModel.navigateUp()
            ImportBackAction.LEAVE -> onBack()
        }
    }
}

@Composable
private fun ImportRouteStage(input: ImportRouteStageInput) {
    val context = input.context
    val viewModel = input.viewModel
    val onBack = input.onBack
    val search = input.search
    val permission = input.permission
    if (!permission.hasPermission) {
        PermissionContent(
            permanentlyDenied = permission.permanentlyDenied,
            deniedOnce = permission.deniedOnce,
            onBack = onBack,
            onRequestPermission = permission.requestMediaPermissions,
            onOpenSettings = { context.openAppSettings() },
        )
        return
    }
    val enterDirectory: (String) -> Unit = { path ->
        viewModel.enterDirectory(path)
        search.searchExpanded = false
        search.searchAutoFocus = false
    }
    ImportContent(
        uiState = input.uiState,
        limitedAccess = permission.limitedAccess,
        searchExpanded = search.searchExpanded,
        searchAutoFocus = search.searchAutoFocus,
        onSearchAutoFocusHandled = { search.searchAutoFocus = false },
        onBack = onBack,
        onNavigateUp = { if (!viewModel.navigateUp()) onBack() },
        onRefresh = { viewModel.loadCandidates(force = true) },
        onCancelScan = viewModel::cancelScan,
        onCancelImport = viewModel::cancelImport,
        onOpenSettings = { context.openAppSettings() },
        onRequestMoreAccess = permission.requestMediaPermissions,
        onOpenSearch = {
            search.searchExpanded = true
            search.searchAutoFocus = true
        },
        onCloseSearch = {
            viewModel.clearSearch()
            search.searchExpanded = false
            search.searchAutoFocus = false
        },
        onSearchQueryChange = viewModel::setSearchQuery,
        onClearSearch = viewModel::clearSearch,
        onSubmitSearch = viewModel::showSearchResults,
        onEnterDirectory = enterDirectory,
        onToggleSelection = viewModel::toggleSelection,
        onImportClick = viewModel::importSelected,
    )
}
