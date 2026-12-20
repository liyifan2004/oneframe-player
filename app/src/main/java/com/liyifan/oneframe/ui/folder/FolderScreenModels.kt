/*
[INPUT]: 依赖 Compose runtime（Composable、Stable、getValue/setValue、mutableStateOf）、ui.focus.FocusRequester、ui.Modifier、animation（EnterTransition、ExitTransition）、domain（Breadcrumb、MediaSelectionSummary、MediaSelectionTarget）、data.ImportedFolderEntity 与同包 FolderUiState、FolderUiActions
[OUTPUT]: 导出 internal 数据类 FolderScreenLayout、FolderScreenScroll、FolderScreenFocusRequesters、FolderTopBarState、FolderSelectionBarState、FolderScreenBodyState、FolderScreenScaffoldInput、FolderVisibilityTransition、FolderRootFocusState、FolderScreenFocus、FolderScreenFocusInput
[POS]: ui/folder 的目录页数据模型层。集中声明目录屏幕各子组件的输入数据类，让状态、顶栏、内容、装配与过渡各文件只保留组合函数。不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.domain.Breadcrumb
import com.liyifan.oneframe.domain.MediaSelectionSummary
import com.liyifan.oneframe.domain.MediaSelectionTarget

internal data class FolderScreenLayout(
    val folder: ImportedFolderEntity?,
    val dualPane: Boolean,
    val notFoundShown: Boolean,
    val emptyDirectoryShown: Boolean,
    val searchFocused: Boolean,
    val initialFocusKey: String?,
    val displayFolderName: String,
    val crumbs: List<Breadcrumb>,
    val directoryTitle: String,
    val directoryMediaCount: Int,
    val selectionTargets: List<MediaSelectionTarget>,
    val selectionSummary: MediaSelectionSummary,
    val desiredFavorite: Boolean?,
)

internal data class FolderScreenScroll(
    val scrollMemory: FolderScrollMemory,
    val memoryKey: String,
    val layoutTag: String,
    val scrollKey: String,
    val restore: FolderScrollRestore,
)

internal data class FolderScreenFocusRequesters(
    val searchButtonFocusRequester: FocusRequester,
    val queueMenuFocusRequester: FocusRequester,
    val selectionRenameFocusRequester: FocusRequester,
)

internal data class FolderTopBarState(
    val uiState: FolderUiState,
    val filterChipsExpanded: Boolean,
    val onFilterChipsExpandedChange: (Boolean) -> Unit,
    val searchExpanded: Boolean,
    val searchAutoFocus: Boolean,
    val onSearchAutoFocusHandled: () -> Unit,
    val onSearchBlockHeightChange: (Float) -> Unit,
    val directoryTitle: String,
    val directoryMediaCount: Int,
    val displayFolderName: String,
    val dualPane: Boolean,
    val filtersExpanded: Boolean,
    val onFiltersExpandedChange: (Boolean) -> Unit,
    val queueMenuFocusRequester: FocusRequester,
    val searchButtonFocusRequester: FocusRequester,
)

internal data class FolderSelectionBarState(
    val uiState: FolderUiState,
    val selectionSummary: MediaSelectionSummary,
    val desiredFavorite: Boolean?,
    val actions: FolderUiActions,
    val tagActionFocusRequester: FocusRequester?,
    val selectionRenameFocusRequester: FocusRequester,
)

internal data class FolderScreenBodyState(
    val uiState: FolderUiState,
    val actions: FolderUiActions,
    val layout: FolderScreenLayout,
    val scroll: FolderScreenScroll,
    val focus: FolderScreenFocus,
    val visibility: FolderVisibilityTransition,
    val searchExpanded: Boolean,
    val listHeader: (@Composable () -> Unit)?,
    val dualPaneHeader: (@Composable () -> Unit)?,
)

internal data class FolderScreenScaffoldInput(
    val uiState: FolderUiState,
    val actions: FolderUiActions,
    val layout: FolderScreenLayout,
    val scroll: FolderScreenScroll,
    val focus: FolderScreenFocus,
    val visibility: FolderVisibilityTransition,
    val searchExpanded: Boolean,
    val searchAutoFocus: Boolean,
    val onSearchAutoFocusHandled: () -> Unit,
    val requesters: FolderScreenFocusRequesters,
    val tagActionFocusRequester: FocusRequester?,
)

internal data class FolderVisibilityTransition(
    val enter: EnterTransition,
    val exit: ExitTransition,
)

internal class FolderRootFocusState {
    var rootHasFocus by mutableStateOf(false)
}

internal data class FolderScreenFocus(
    val initialFocusRequester: FocusRequester,
    val contentFocusModifier: Modifier,
    val rootFocus: FolderRootFocusState,
)

internal data class FolderScreenFocusInput(
    val initialFocusKey: String?,
    val searchExpanded: Boolean,
    val folder: ImportedFolderEntity?,
    val selectionMode: Boolean,
    val searchFocused: Boolean,
    val selectionRenameFocusRequester: FocusRequester,
    val searchButtonFocusRequester: FocusRequester,
)

internal data class FolderQueueMenuDescriptions(
    val queueState: String,
    val playAllState: String,
    val shuffleAllState: String,
    val exportState: String,
    val importState: String,
)

internal data class FolderFilterUiState(
    val filtersExpanded: Boolean,
    val dualPaneFiltersExpanded: Boolean,
    val onFiltersExpandedChange: (Boolean) -> Unit,
    val onDualPaneFiltersExpandedChange: (Boolean) -> Unit,
)

internal data class FolderSelectionFocusRequesters(
    val selectionRename: FocusRequester,
    val searchButton: FocusRequester,
    val initial: FocusRequester,
)
