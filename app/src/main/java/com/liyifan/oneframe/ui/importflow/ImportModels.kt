/*
[INPUT]: 依赖 Compose runtime（mutableStateOf、getValue/setValue、Stable）与 foundation.layout.PaddingValues、foundation.lazy.LazyListState、ui.focus.FocusRequester、ui.platform.FocusManager、animation（EnterTransition、ExitTransition）、kotlinx.coroutines.CoroutineScope、android.content.Context；依赖同包 ImportViewModel、ImportUiState、ImportError、ImportProgress、ImportFolderTreeNode、ImportedFolderStatus、AppNoticeController
[OUTPUT]: 导出导入页数据模型：ImportRoutePermission、ImportPermissionSetters、ImportPermissionLiveState、ImportPermissionResultInput、ImportRouteSearchState（经 rememberSaveable 委托的搜索展开/自动聚焦状态）、ImportBackState、ImportRouteStageInput、ImportContentActions、ImportContentInput、ImportContentDerived、ImportContentLocalState、ImportBodyInsets、ImportBodyContext、SelectedFolderEntry
[POS]: ui/importflow 的数据模型与状态载体层。ImportRoute、ImportRoutePermission、ImportContent 状态派生、效果与脚手架共享这些类型；不包含可组合函数与业务逻辑。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.importflow

import android.content.Context
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.Dp
import com.liyifan.oneframe.domain.ImportFolderTreeNode
import com.liyifan.oneframe.domain.ImportedFolderStatus
import com.liyifan.oneframe.domain.MediaScanProgress
import com.liyifan.oneframe.ui.notice.AppNoticeController
import kotlinx.coroutines.CoroutineScope

internal data class ImportRoutePermission(
    val hasPermission: Boolean,
    val limitedAccess: Boolean,
    val permanentlyDenied: Boolean,
    val deniedOnce: Boolean,
    val requestMediaPermissions: () -> Unit,
)

internal data class ImportPermissionSetters(
    val setGranted: (Boolean, Boolean) -> Unit,
    val setDeniedOnce: (Boolean) -> Unit,
)

internal data class ImportPermissionLiveState(
    val hasPermission: Boolean,
    val limitedAccess: Boolean,
    val deniedOnce: Boolean,
    val permanentlyDenied: Boolean,
)

internal data class ImportPermissionResultInput(
    val previous: PermissionSnapshot?,
    val current: PermissionSnapshot,
    val context: Context,
    val viewModel: ImportViewModel,
    val noticeController: AppNoticeController,
    val permissionSettingsAction: String,
    val onDeniedOnceChange: (Boolean) -> Unit,
)

@Stable
internal class ImportRouteSearchState(
    private val readExpanded: () -> Boolean,
    private val writeExpanded: (Boolean) -> Unit,
    private val readAutoFocus: () -> Boolean,
    private val writeAutoFocus: (Boolean) -> Unit,
) {
    var searchExpanded: Boolean
        get() = readExpanded()
        set(value) = writeExpanded(value)

    var searchAutoFocus: Boolean
        get() = readAutoFocus()
        set(value) = writeAutoFocus(value)
}

internal data class ImportBackState(
    val uiState: ImportUiState,
    val hasPermission: Boolean,
    val search: ImportRouteSearchState,
    val viewModel: ImportViewModel,
    val onBack: () -> Unit,
)

internal data class ImportRouteStageInput(
    val uiState: ImportUiState,
    val permission: ImportRoutePermission,
    val search: ImportRouteSearchState,
    val context: Context,
    val viewModel: ImportViewModel,
    val onBack: () -> Unit,
)

internal data class ImportContentActions(
    val onBack: () -> Unit,
    val onNavigateUp: () -> Unit,
    val onRefresh: () -> Unit,
    val onCancelScan: () -> Unit,
    val onCancelImport: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onRequestMoreAccess: () -> Unit,
    val onOpenSearch: () -> Unit,
    val onCloseSearch: () -> Unit,
    val onSearchQueryChange: (String) -> Unit,
    val onClearSearch: () -> Unit,
    val onSubmitSearch: () -> Unit,
    val onEnterDirectory: (String) -> Unit,
    val onToggleSelection: (String) -> Unit,
    val onImportClick: () -> Unit,
)

internal data class ImportContentInput(
    val uiState: ImportUiState,
    val limitedAccess: Boolean,
    val searchExpanded: Boolean,
    val searchAutoFocus: Boolean,
    val onSearchAutoFocusHandled: () -> Unit,
    val actions: ImportContentActions,
)

internal data class ImportContentDerived(
    val root: ImportFolderTreeNode?,
    val scanProgress: MediaScanProgress?,
    val importProgress: ImportProgress?,
    val hasMedia: Boolean,
    val searchActive: Boolean,
    val selectedPaths: Set<String>,
    val folderCount: Int,
    val errorMessage: ImportError?,
    val errorMessageText: String?,
    val importedStatusForPath: (String) -> ImportedFolderStatus,
    val rootName: String,
    val televisionOrKeyboardInput: Boolean,
    val importingWithoutTree: Boolean,
    val importProgressLabel: String?,
    val initialFocusKey: String?,
    val initialFocusRequester: FocusRequester,
    val selectedFolderEntries: List<SelectedFolderEntry>,
    val showBottomBar: Boolean,
    val showRefreshAction: Boolean,
    val importTitle: String,
)

@Stable
internal data class ImportContentLocalState(
    val contentListState: LazyListState,
    val focusManager: FocusManager,
    val resumeFocusScope: CoroutineScope,
    val searchButtonFocusRequester: FocusRequester,
    val importButtonFocusRequester: FocusRequester,
    val selectionsButtonFocusRequester: FocusRequester,
    val enterTransition: EnterTransition,
    val exitTransition: ExitTransition,
    private val readPreviousScrollPath: () -> String,
    private val writePreviousScrollPath: (String) -> Unit,
    private val readSheetVisible: () -> Boolean,
    private val writeSheetVisible: (Boolean) -> Unit,
) {
    var rootHasFocus by mutableStateOf(false)
    var wasSearchExpanded by mutableStateOf(false)
    var wasSheetOpen by mutableStateOf(false)

    var previousScrollPath: String
        get() = readPreviousScrollPath()
        set(value) = writePreviousScrollPath(value)

    var showSelectedFoldersSheet: Boolean
        get() = readSheetVisible()
        set(value) = writeSheetVisible(value)
}

internal data class ImportBodyInsets(
    val safeStart: Dp,
    val safeEnd: Dp,
    val padding: PaddingValues,
)

internal data class ImportBodyContext(
    val input: ImportContentInput,
    val derived: ImportContentDerived,
    val local: ImportContentLocalState,
    val insets: ImportBodyInsets,
)

internal data class SelectedFolderEntry(
    val path: String,
    val relativePath: String,
)
