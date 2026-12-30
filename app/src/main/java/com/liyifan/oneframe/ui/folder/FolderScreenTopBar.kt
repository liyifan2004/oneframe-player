/*
[INPUT]: 依赖 Compose animation.AnimatedVisibility、foundation（background、FlowRow、布局、windowInsetsPadding）、Material3.Text、ui.res（pluralStringResource、stringResource）与 folder_* 资源、ui.components（AppTopBar、AppIconButton、AppIconButtonOptions、AppTextButton、AppSortMenu、AppPlayQueueMenu、AppPlayQueueMenuItem）、ui.theme（appDesignPalette、AppIcons、AppSpacing、AppTextStyles、Spacing）、ui.focus.FocusRequester 与同包 FolderUiState、FolderUiActions、FolderTopBarState、FolderQueueMenuDescriptions、FolderVisibilityTransition、FolderFilterToggle、FilterChipsRow、activeFolderFilterCount
[OUTPUT]: 导出 internal FolderTopBar 组合函数；文件内私有 FolderTopBarMain、FolderTopBarActions、FolderQueueMenuTrigger、folderPlayQueueDescriptions、FolderTopBarToolbar、FolderSortControl、FolderViewModeButton、FolderFilterEntryButton、FolderEnterSelectionButton、FolderFilterPanel
[POS]: ui/folder 的目录页顶栏与工具栏层。FolderScreen 经 Scaffold topBar 挂载 FolderTopBar（AppTopBar 传 reserveBannerSpace=false，根 Column 末尾挂载 AppTopBarBannerReservationSpacer 为全局更新横幅预留占位）：浏览态标题为当前目录名与可见媒体数副标题并展示播放队列菜单与搜索按钮，多选态就地切换为已选数量与相对路径；工具栏经 FlowRow 排布排序、视图切换、筛选入口与进入多选，筛选面板以 AnimatedVisibility 显隐。不持有业务状态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.components.AppIconButton
import com.liyifan.oneframe.ui.components.AppIconButtonOptions
import com.liyifan.oneframe.ui.components.AppPlayQueueMenu
import com.liyifan.oneframe.ui.components.AppPlayQueueMenuItem
import com.liyifan.oneframe.ui.components.AppSortMenu
import com.liyifan.oneframe.ui.components.AppTextButton
import com.liyifan.oneframe.ui.components.AppTopBar
import com.liyifan.oneframe.ui.components.AppTopBarBannerReservationSpacer
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppDesignPalette
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

@Composable
private fun FolderTopBarMain(
    state: FolderTopBarState,
    actions: FolderUiActions,
    palette: AppDesignPalette,
) {
    val uiState = state.uiState
    val folder = uiState.folder
    val topBarTitle = if (uiState.selectionMode) {
        pluralStringResource(
            R.plurals.folder_selected_count_title,
            uiState.selectedIds.size,
            uiState.selectedIds.size,
        )
    } else {
        state.directoryTitle
    }
    val selectionPathLabel = if (uiState.currentPath.isEmpty()) {
        state.displayFolderName
    } else {
        uiState.currentPath
    }
    val topBarSubtitle = when {
        uiState.selectionMode -> selectionPathLabel
        folder != null -> pluralStringResource(
            R.plurals.folder_media_total_format,
            state.directoryMediaCount,
            state.directoryMediaCount,
        )
        else -> null
    }
    val backDescription = when {
        uiState.selectionMode -> stringResource(R.string.folder_exit_selection)
        uiState.currentPath.isEmpty() -> stringResource(R.string.folder_back)
        else -> stringResource(R.string.folder_back_to_parent)
    }
    AppTopBar(
        title = topBarTitle,
        subtitle = topBarSubtitle,
        onBack = if (uiState.selectionMode) actions.onClearSelection else actions.onNavigateUp,
        backContentDescription = backDescription,
        reserveBannerSpace = false,
        actions = { FolderTopBarActions(state, actions, palette) },
    )
}

@Composable
private fun FolderTopBarActions(
    state: FolderTopBarState,
    actions: FolderUiActions,
    palette: AppDesignPalette,
) {
    val uiState = state.uiState
    val folder = uiState.folder
    val searchExpanded = state.searchExpanded
    val effectiveSearchButtonFocusRequester = state.searchButtonFocusRequester
    if (!uiState.selectionMode) {
        val showQueueMenu = folder != null &&
            !uiState.isLoading &&
            !uiState.loadFailed &&
            !uiState.notFound
        if (showQueueMenu) {
            FolderQueueMenuTrigger(state, actions)
        }
        if (folder != null) {
            val folderSearchLabel = stringResource(
                if (searchExpanded) {
                    R.string.folder_close_search
                } else {
                    R.string.folder_search_content_description
                },
            )
            AppIconButton(
                icon = if (searchExpanded) AppIcons.Close else AppIcons.Search,
                hint = folderSearchLabel,
                onClick = {
                    if (searchExpanded) actions.onCloseSearch() else actions.onOpenSearch()
                },
                modifier = Modifier.focusRequester(effectiveSearchButtonFocusRequester),
                options = AppIconButtonOptions(
                    tint = if (searchExpanded) palette.accent else null,
                ),
            )
        }
    }
}

@Composable
private fun folderPlayQueueDescriptions(
    visibleMediaCount: Int,
    isExportingPlaylist: Boolean,
    isImportingPlaylist: Boolean,
): FolderQueueMenuDescriptions = FolderQueueMenuDescriptions(
    queueState = pluralStringResource(
        R.plurals.folder_play_queue_state_description,
        visibleMediaCount,
        visibleMediaCount,
    ),
    playAllState = pluralStringResource(
        R.plurals.folder_play_all_state_description,
        visibleMediaCount,
        visibleMediaCount,
    ),
    shuffleAllState = pluralStringResource(
        R.plurals.folder_shuffle_all_state_description,
        visibleMediaCount,
        visibleMediaCount,
    ),
    exportState = if (isExportingPlaylist) {
        stringResource(R.string.folder_export_playlist_state_exporting)
    } else {
        pluralStringResource(
            R.plurals.folder_export_playlist_state_description,
            visibleMediaCount,
            visibleMediaCount,
        )
    },
    importState = if (isImportingPlaylist) {
        stringResource(R.string.folder_import_playlist_state_importing)
    } else {
        stringResource(R.string.folder_import_playlist_state_description)
    },
)

@Composable
private fun FolderQueueMenuTrigger(
    state: FolderTopBarState,
    actions: FolderUiActions,
) {
    val uiState = state.uiState
    val visibleMediaCount = uiState.items.size
    val hasVisibleMedia = visibleMediaCount > 0
    val isExportingPlaylist = actions.isExportingPlaylist
    val isImportingPlaylist = actions.isImportingPlaylist
    val descriptions = folderPlayQueueDescriptions(
        visibleMediaCount = visibleMediaCount,
        isExportingPlaylist = isExportingPlaylist,
        isImportingPlaylist = isImportingPlaylist,
    )
    AppPlayQueueMenu(
        triggerIcon = AppIcons.QueueMusic,
        triggerContentDescription = stringResource(R.string.folder_play_queue_content_description),
        triggerStateDescription = descriptions.queueState,
        groups = listOf(
            listOf(
                AppPlayQueueMenuItem(
                    label = stringResource(R.string.folder_play_all),
                    icon = AppIcons.PlaylistPlay,
                    stateDescription = descriptions.playAllState,
                    enabled = hasVisibleMedia,
                    onClick = actions.onPlayAll,
                ),
                AppPlayQueueMenuItem(
                    label = stringResource(R.string.folder_shuffle_all),
                    icon = AppIcons.Shuffle,
                    stateDescription = descriptions.shuffleAllState,
                    enabled = hasVisibleMedia,
                    onClick = actions.onShuffleAll,
                ),
                AppPlayQueueMenuItem(
                    label = pluralStringResource(
                        R.plurals.folder_export_playlist_format,
                        visibleMediaCount,
                        visibleMediaCount,
                    ),
                    icon = AppIcons.Download,
                    stateDescription = descriptions.exportState,
                    enabled = hasVisibleMedia && !isExportingPlaylist,
                    onClick = actions.onExportPlaylist,
                ),
                AppPlayQueueMenuItem(
                    label = stringResource(R.string.folder_import_playlist),
                    icon = AppIcons.FileUpload,
                    stateDescription = descriptions.importState,
                    enabled = !isImportingPlaylist,
                    onClick = actions.onImportPlaylist,
                ),
            ),
        ),
        triggerFocusRequester = state.queueMenuFocusRequester,
    )
}

@Composable
private fun FolderSortControl(
    uiState: FolderUiState,
    actions: FolderUiActions,
    palette: AppDesignPalette,
) {
    val onSortFieldChange = actions.onSortFieldChange
    val onSortDirectionChange = actions.onSortDirectionChange
    AppSortMenu(
        sortField = uiState.sortField,
        sortDirection = uiState.sortDirection,
        onSortFieldChange = onSortFieldChange,
        onSortDirectionChange = onSortDirectionChange,
        footer = {
            Text(
                text = stringResource(R.string.folder_sort_folder_note),
                style = AppTextStyles.caption,
                color = palette.textTertiary,
                modifier = Modifier.padding(
                    horizontal = Spacing.s16,
                    vertical = Spacing.s8,
                ),
            )
        },
    )
}

@Composable
private fun FolderViewModeButton(uiState: FolderUiState, onToggleViewMode: () -> Unit) {
    val viewModeLabel = stringResource(
        if (uiState.gridMode) {
            R.string.folder_switch_to_list
        } else {
            R.string.folder_switch_to_grid
        },
    )
    AppIconButton(
        icon = if (uiState.gridMode) AppIcons.ViewAgenda else AppIcons.GridView,
        hint = viewModeLabel,
        onClick = onToggleViewMode,
    )
}

@Composable
private fun FolderFilterEntryButton(
    uiState: FolderUiState,
    filtersExpanded: Boolean,
    onFiltersExpandedChange: (Boolean) -> Unit,
) {
    FolderFilterToggle(
        activeFilterCount = activeFolderFilterCount(
            playbackFilter = uiState.playbackFilter,
            mediaTypeFilter = uiState.mediaTypeFilter,
            onlyFavorites = uiState.onlyFavorites,
            selectedTagId = uiState.selectedTagId,
        ),
        expanded = filtersExpanded,
        onClick = { onFiltersExpandedChange(!filtersExpanded) },
    )
}

@Composable
private fun FolderEnterSelectionButton(onEnterSelection: () -> Unit) {
    val enterSelectionState = stringResource(R.string.folder_enter_selection_state)
    AppTextButton(
        onClick = onEnterSelection,
        modifier = Modifier
            .heightIn(min = AppComponentTokens.TouchTarget)
            .semantics { stateDescription = enterSelectionState },
    ) {
        Text(text = stringResource(R.string.folder_enter_selection))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FolderTopBarToolbar(
    state: FolderTopBarState,
    actions: FolderUiActions,
    visibility: FolderVisibilityTransition,
) {
    val palette = appDesignPalette
    val uiState = state.uiState
    val visibilityEnter = visibility.enter
    val visibilityExit = visibility.exit
    val filtersExpanded = state.filtersExpanded
    val showFilterEntry = !state.dualPane &&
        (uiState.isSearchActive || uiState.mediaInDirectoryCount > 0 || uiState.tagFilterActive)
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = AppSpacing.screenHorizontal,
                end = AppSpacing.screenHorizontal,
                bottom = Spacing.s4,
            ),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        FolderSortControl(uiState, actions, palette)
        FolderViewModeButton(uiState, actions.onToggleViewMode)
        if (showFilterEntry) {
            FolderFilterEntryButton(uiState, filtersExpanded, state.onFiltersExpandedChange)
        }
        if (uiState.items.isNotEmpty()) {
            FolderEnterSelectionButton(actions.onEnterSelection)
        }
    }
    AnimatedVisibility(
        visible = showFilterEntry && filtersExpanded,
        enter = visibilityEnter,
        exit = visibilityExit,
    ) {
        FolderFilterPanel(state, actions)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FolderTopBar(
    state: FolderTopBarState,
    actions: FolderUiActions,
    visibility: FolderVisibilityTransition,
) {
    val palette = appDesignPalette
    val uiState = state.uiState
    val folder = uiState.folder
    val searchExpanded = state.searchExpanded
    Column(
        modifier = Modifier
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
            )
            .background(palette.bg),
    ) {
        FolderTopBarMain(state, actions, palette)
        if (folder != null && !uiState.selectionMode) {
            FolderTopBarToolbar(state, actions, visibility)
        }
        if (!uiState.selectionMode && folder != null && searchExpanded) {
            FolderSearchBlock(state, actions)
        }
        AppTopBarBannerReservationSpacer()
    }
}
