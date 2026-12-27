/*
[INPUT]: 依赖 androidx.ui.components.AppNavigationBackHandler、Compose Material3（Scaffold）、LocalLayoutDirection 与 PaddingValues 起止内边距扩展、foundation 布局（含 BoxWithConstraints、verticalScroll、WindowInsetsSides、only、windowInsetsPadding）、ui.focus.focusRequester、图标 AppIcons（StarBorder/VisibilityOff/PlayArrow/PlaylistPlay/Shuffle/Download/DeleteOutline）、lifecycle-runtime-compose、ui.res.stringResource/pluralStringResource 与 R.string/R.plurals 的 favorites_* 字符串资源、runtime（DisposableEffect、SideEffect、launch）、ui.platform.LocalDensity、ui.layout.onGloballyPositioned、ui.navigation.AppTopBarObstruction、ui.notice（AppNotice、LocalAppNoticeController）；依赖同包 FavoritesViewModel、FavoritesUiState、FavoritesFilterRow、FavoritesGroupList、FavoritesSelectionActionBar、favoritesFilterLabel、toggleFavoriteSelection、buildFavoritePlayOrder、buildSelectedFavoritePlayOrder、FavoritesPlaylistExporter（rememberFavoritesPlaylistExport、favoritePlaylistEntries）；依赖 ui.components（AppTopBar、AppButton、AppSortMenu、AppPlayQueueMenu、AppPlayQueueMenuItem、DelayedLoadingIndicator、EmptyState、initialFocusGroup、requestFocusBestEffort、moveFocusOrClear、requestFocusVerified）、ui.player.PlaybackQueueHandoff、ui.theme（AppSpacing、OneFrameTheme、Spacing、appDesignPalette）、domain（FavoritesFilter、MediaSortField、ScreenLayoutPolicy、SortDirection）
[OUTPUT]: 导出 FavoritesRoute（含 showBack 是否显示顶栏返回键、onBrowseLibrary 与 onHiddenClick 回调）可组合函数；内部含 FavoritesScreen（支持加载/错误重试/空态（含全部收藏被隐藏时提示并跳转隐藏媒体页）/列表/多选选择操作栏）
[POS]: ui/favorites 的收藏聚合页。顶栏返回由 showBack 控制，作为一级页签根页面时隐藏；收藏操作结果与导出结果经 LocalAppNoticeController 投递全局提示，撤销由全局 RepositoryUndoOfferSource 兜底，不再持有 Snackbar 宿主、自建消息 Channel 或清除全部确认弹窗；顶栏队列菜单触发使用 PlaylistPlay 图标（与排序箭头语义区分）、导出菜单项使用 Download 图标并保留文字；选择模式顶栏提供已选标题与选择操作栏（全选复选框、danger 取消收藏所选与播放所选），退出多选归还首项焦点并上报操作栏高度供更新横幅避让；内部布局、选择、焦点与无障碍行为保持不变；文件尾经 FavoritesScreenPreview 无状态回调接缝组合真实 FavoritesScreen，附加载/错误/空/正常 4 个页面级 @Preview。 收藏播放交接写入带筛选、标签、排序（多选播放再叠加所选集合）的 QueueOrderIdentity 队列标识供队列顺序持久化；页面级预览经 OneFrameTheme(appearance = AppAppearance()) 组合主题。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.favorites

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.FavoritesFilter
import com.liyifan.oneframe.domain.FavoritesStats
import com.liyifan.oneframe.domain.MediaSortField
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.ScreenLayoutPolicy
import com.liyifan.oneframe.domain.SortDirection
import com.liyifan.oneframe.ui.components.AppButton
import com.liyifan.oneframe.ui.components.AppNavigationBackHandler
import com.liyifan.oneframe.ui.components.AppPlayQueueMenu
import com.liyifan.oneframe.ui.components.AppPlayQueueMenuItem
import com.liyifan.oneframe.ui.components.AppSortMenu
import com.liyifan.oneframe.ui.components.AppTopBar
import com.liyifan.oneframe.ui.components.DelayedLoadingIndicator
import com.liyifan.oneframe.ui.components.EmptyState
import com.liyifan.oneframe.ui.components.initialFocusGroup
import com.liyifan.oneframe.ui.components.moveFocusOrClear
import com.liyifan.oneframe.ui.components.rememberTelevisionOrKeyboardInput
import com.liyifan.oneframe.ui.components.requestFocusBestEffort
import com.liyifan.oneframe.ui.components.requestFocusVerified
import com.liyifan.oneframe.ui.navigation.AppTopBarObstruction
import com.liyifan.oneframe.ui.notice.AppNotice
import com.liyifan.oneframe.ui.notice.LocalAppNoticeController
import com.liyifan.oneframe.ui.player.PlaybackQueueHandoff
import com.liyifan.oneframe.ui.player.QueueOrderIdentity
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import kotlinx.coroutines.launch

@Composable
fun FavoritesRoute(
    viewModel: FavoritesViewModel,
    onBack: () -> Unit,
    showBack: Boolean = true,
    onPlayItem: (Long) -> Unit,
    onBrowseLibrary: () -> Unit,
    onHiddenClick: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val noticeController = LocalAppNoticeController.current
    val queueMenuTriggerRequester = remember { FocusRequester() }
    val playlistExport = rememberFavoritesPlaylistExport(
        onMessage = { text ->
            noticeController.post(
                AppNotice.plain(id = FAVORITES_EXPORT_RESULT_NOTICE_ID, text = text),
            )
        },
    )
    val exportSourceName = stringResource(R.string.favorites_export_source_name)
    val exportVisibleFavorites: () -> Unit = {
        val groups = (uiState as? FavoritesUiState.Ready)?.groups.orEmpty()
        playlistExport.onExportRequested(
            exportSourceName,
            favoritePlaylistEntries(groups),
        )
    }

    val startVisiblePlayback: (shuffle: Boolean) -> Unit = { shuffle ->
        val ready = uiState as? FavoritesUiState.Ready
        val groups = ready?.groups.orEmpty()
        val order = buildFavoritePlayOrder(groups = groups, shuffle = shuffle)
        val firstId = order.firstOrNull()
        if (firstId != null) {
            PlaybackQueueHandoff.set(
                mediaIds = order,
                initialMediaId = firstId,
                queueKey = if (shuffle) {
                    null
                } else {
                    ready?.let {
                        QueueOrderIdentity.favorites(
                            filter = it.filter.name,
                            selectedTagId = it.selectedTagId,
                            sortField = it.sortField.name,
                            sortDirection = it.sortDirection.name,
                        )
                    }
                },
            )
            onPlayItem(firstId)
        }
    }

    val startSelectedPlayback: (List<Long>) -> Unit = { selectedIds ->
        val ready = uiState as? FavoritesUiState.Ready
        val groups = ready?.groups.orEmpty()
        val order = buildSelectedFavoritePlayOrder(groups = groups, selectedIds = selectedIds)
        val firstId = order.firstOrNull()
        if (firstId != null) {
            PlaybackQueueHandoff.set(
                mediaIds = order,
                initialMediaId = firstId,
                queueKey = ready?.let {
                    QueueOrderIdentity.favoritesSelection(
                        filter = it.filter.name,
                        selectedTagId = it.selectedTagId,
                        sortField = it.sortField.name,
                        sortDirection = it.sortDirection.name,
                        selectedIds = selectedIds,
                    )
                },
            )
            onPlayItem(firstId)
        }
    }

    FavoritesScreen(
        uiState = uiState,
        onBack = onBack,
        showBack = showBack,
        onRetryLoad = viewModel::retryLoad,
        onPlayItem = { mediaId ->
            val ready = uiState as? FavoritesUiState.Ready
            val visibleIds = flattenVisibleFavoriteIds(ready?.groups.orEmpty())
            if (visibleIds.isNotEmpty() && mediaId in visibleIds) {
                PlaybackQueueHandoff.set(
                    mediaIds = visibleIds,
                    initialMediaId = mediaId,
                    queueKey = ready?.let {
                        QueueOrderIdentity.favorites(
                            filter = it.filter.name,
                            selectedTagId = it.selectedTagId,
                            sortField = it.sortField.name,
                            sortDirection = it.sortDirection.name,
                        )
                    },
                )
            } else {
                PlaybackQueueHandoff.clear()
            }
            onPlayItem(mediaId)
        },
        onPlayAll = { startVisiblePlayback(false) },
        onShuffleAll = { startVisiblePlayback(true) },
        onExportPlaylist = exportVisibleFavorites,
        isExportingPlaylist = playlistExport.isExporting,
        onClearAll = viewModel::clearAllFavorites,
        onBrowseLibrary = onBrowseLibrary,
        onHiddenClick = onHiddenClick,
        onFilterSelect = viewModel::setFilter,
        onTagFilterChange = viewModel::setTagFilter,
        onClearFilters = viewModel::clearFilters,
        onSortFieldChange = viewModel::setSortField,
        onSortDirectionChange = viewModel::setSortDirection,
        onRemoveFavorite = viewModel::removeFavorite,
        onHideItem = viewModel::hideFavorite,
        onRemoveFavorites = viewModel::removeFavorites,
        onPlaySelected = startSelectedPlayback,
        queueMenuTriggerRequester = queueMenuTriggerRequester,
    )
}

private const val FAVORITES_EXPORT_RESULT_NOTICE_ID = "favorites-export-result"

@Composable
private fun FavoritesScreen(
    uiState: FavoritesUiState,
    onBack: () -> Unit,
    showBack: Boolean = true,
    onRetryLoad: () -> Unit,
    onPlayItem: (Long) -> Unit,
    onPlayAll: () -> Unit,
    onShuffleAll: () -> Unit,
    onExportPlaylist: () -> Unit,
    isExportingPlaylist: Boolean,
    onClearAll: () -> Unit,
    onBrowseLibrary: () -> Unit,
    onHiddenClick: () -> Unit,
    onFilterSelect: (FavoritesFilter) -> Unit,
    onTagFilterChange: (Long?) -> Unit,
    onClearFilters: () -> Unit,
    onSortFieldChange: (MediaSortField) -> Unit,
    onSortDirectionChange: (SortDirection) -> Unit,
    onRemoveFavorite: (MediaItemEntity) -> Unit,
    onHideItem: (MediaItemEntity) -> Unit,
    onRemoveFavorites: (List<MediaItemEntity>) -> Unit,
    onPlaySelected: (List<Long>) -> Unit,
    queueMenuTriggerRequester: FocusRequester,
) {
    val readyState = uiState as? FavoritesUiState.Ready
    val visibleFavoriteCount = readyState
        ?.groups
        ?.sumOf { group -> group.entries.size }
        ?: 0
    var selectionMode by rememberSaveable { mutableStateOf(false) }
    var selectedIds by rememberSaveable { mutableStateOf(emptyList<Long>()) }
    val visibleIds = remember(readyState?.groups) {
        flattenVisibleFavoriteIds(readyState?.groups.orEmpty())
    }
    val activeSelectedIds = remember(selectedIds, visibleIds) {
        val visibleIdSet = visibleIds.toSet()
        selectedIds.filter { id -> id in visibleIdSet }
    }
    val selectedIdSet = remember(activeSelectedIds) { activeSelectedIds.toSet() }
    val allVisibleSelected = visibleIds.isNotEmpty() && visibleIds.all { id -> id in selectedIdSet }
    val exitSelection: () -> Unit = {
        selectionMode = false
        selectedIds = emptyList()
    }
    val toggleSelection: (Long) -> Unit = { id ->
        selectedIds = toggleFavoriteSelection(activeSelectedIds, id)
    }
    val enterSelection: (Long) -> Unit = { id ->
        selectionMode = true
        selectedIds = listOf(id)
    }
    val initialFocusKey: String? = when {
        uiState is FavoritesUiState.Error -> "error"
        readyState == null -> null
        readyState.allFavoritesCount == 0 -> "empty"
        readyState.groups.isEmpty() -> "filtered-empty"
        else -> "list"
    }
    var rootHasFocus by remember { mutableStateOf(false) }
    val initialFocusRequester = rememberFirstEntryFocusRequester(
        isReady = initialFocusKey != null,
        key = initialFocusKey,
        hasFocus = { rootHasFocus },
    )
    val currentRootHasFocus by rememberUpdatedState(rootHasFocus)
    val currentInitialFocusRequester by rememberUpdatedState(initialFocusRequester)
    val resumeFocusScope = rememberCoroutineScope()
    val televisionOrKeyboardInput = rememberTelevisionOrKeyboardInput()
    val currentTelevisionOrKeyboardInput by rememberUpdatedState(televisionOrKeyboardInput)
    val currentInitialFocusKey by rememberUpdatedState(initialFocusKey)
    val focusManager = LocalFocusManager.current
    val selectionBarFocusRequester = remember { FocusRequester() }
    var previousSelectionMode by rememberSaveable { mutableStateOf(false) }
    var selectionExitFocusRequested by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(selectionMode, initialFocusKey) {
        val changed = selectionMode != previousSelectionMode
        previousSelectionMode = selectionMode
        if (!changed || !currentTelevisionOrKeyboardInput) return@LaunchedEffect
        if (selectionMode) {
            selectionExitFocusRequested = false
            withFrameNanos { }
            val focused = selectionBarFocusRequester.requestFocusBestEffort()
            if (!focused) {
                focusManager.moveFocusOrClear()
            }
            return@LaunchedEffect
        }
        if (selectionExitFocusRequested) return@LaunchedEffect
        withFrameNanos { }
        val focused = if (initialFocusKey == "list") {
            initialFocusRequester.requestFocusVerified(
                focusManager = focusManager,
                hasFocus = { rootHasFocus },
                tag = "FavoritesScreen",
            )
        } else {
            focusManager.moveFocusOrClear()
        }
        if (focused) {
            selectionExitFocusRequested = true
        }
    }
    val density = LocalDensity.current
    var selectionActionBarHeightDp by remember { mutableStateOf(0f) }
    val topBarExtraHeightDp = if (selectionMode) selectionActionBarHeightDp else 0f
    SideEffect { AppTopBarObstruction.extraHeightDp = topBarExtraHeightDp }
    DisposableEffect(Unit) {
        onDispose { AppTopBarObstruction.extraHeightDp = 0f }
    }
    AppNavigationBackHandler(enabled = selectionMode) {
        exitSelection()
    }
    LifecycleResumeEffect(Unit) {
        if (currentTelevisionOrKeyboardInput && currentInitialFocusKey != null && !currentRootHasFocus) {
            resumeFocusScope.launch {
                withFrameNanos { }
                if (!currentRootHasFocus) {
                    currentInitialFocusRequester.requestFocusVerified(
                        focusManager = focusManager,
                        hasFocus = { rootHasFocus },
                        tag = "FavoritesScreen",
                    )
                }
            }
        }
        onPauseOrDispose { }
    }
    val palette = appDesignPalette
    val screenTitle = stringResource(R.string.favorites_title)
    Scaffold(
        modifier = Modifier
            .semantics { paneTitle = screenTitle }
            .onFocusChanged { rootHasFocus = it.hasFocus },
        containerColor = palette.bg,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            if (selectionMode) {
                Column(
                    modifier = Modifier.windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
                    ),
                ) {
                    val selectedTitle = pluralStringResource(
                        R.plurals.favorites_selected_count_title,
                        activeSelectedIds.size,
                        activeSelectedIds.size,
                    )
                    AppTopBar(
                        title = selectedTitle,
                        onBack = exitSelection,
                        backContentDescription = stringResource(R.string.favorites_exit_selection),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coordinates ->
                                val heightDp = with(density) {
                                    coordinates.size.height.toDp().value
                                }
                                if (selectionActionBarHeightDp != heightDp) {
                                    selectionActionBarHeightDp = heightDp
                                }
                            },
                    ) {
                        FavoritesSelectionActionBar(
                            selectedCount = activeSelectedIds.size,
                            allSelected = allVisibleSelected,
                            onToggleSelectAll = {
                                if (allVisibleSelected) {
                                    selectedIds = emptyList()
                                } else {
                                    selectedIds = visibleIds
                                }
                            },
                            onRemoveSelected = {
                                val selectedItems = readyState
                                    ?.groups
                                    ?.flatMap { group -> group.entries }
                                    .orEmpty()
                                    .map { entry -> entry.item }
                                    .filter { item -> item.id in selectedIdSet }
                                if (selectedItems.isNotEmpty()) {
                                    onRemoveFavorites(selectedItems)
                                    exitSelection()
                                }
                            },
                            onPlaySelected = {
                                if (activeSelectedIds.isNotEmpty()) {
                                    onPlaySelected(activeSelectedIds)
                                    exitSelection()
                                }
                            },
                            selectAllFocusRequester = selectionBarFocusRequester,
                        )
                    }
                }
            } else {
                AppTopBar(
                    title = screenTitle,
                    onBack = if (showBack) onBack else null,
                    actions = {
                        val hasVisibleFavorites = visibleFavoriteCount > 0
                        val exportStateDescription = if (isExportingPlaylist) {
                            stringResource(R.string.favorites_export_playlist_state_exporting)
                        } else {
                            pluralStringResource(
                                R.plurals.favorites_export_playlist_state_description,
                                visibleFavoriteCount,
                                visibleFavoriteCount,
                            )
                        }
                        AppPlayQueueMenu(
                            triggerIcon = AppIcons.PlaylistPlay,
                            triggerContentDescription = stringResource(
                                R.string.favorites_play_queue_content_description,
                            ),
                            triggerStateDescription = pluralStringResource(
                                R.plurals.favorites_play_queue_state_description,
                                visibleFavoriteCount,
                                visibleFavoriteCount,
                            ),
                            groups = listOfNotNull(
                                if (hasVisibleFavorites) {
                                    listOf(
                                        AppPlayQueueMenuItem(
                                            label = stringResource(R.string.favorites_play_all),
                                            icon = AppIcons.PlaylistPlay,
                                            stateDescription = pluralStringResource(
                                                R.plurals.favorites_play_all_state_description,
                                                visibleFavoriteCount,
                                                visibleFavoriteCount,
                                            ),
                                            onClick = onPlayAll,
                                        ),
                                        AppPlayQueueMenuItem(
                                            label = stringResource(R.string.favorites_shuffle_all),
                                            icon = AppIcons.Shuffle,
                                            stateDescription = pluralStringResource(
                                                R.plurals.favorites_shuffle_all_state_description,
                                                visibleFavoriteCount,
                                                visibleFavoriteCount,
                                            ),
                                            onClick = onShuffleAll,
                                        ),
                                        AppPlayQueueMenuItem(
                                            label = stringResource(R.string.favorites_export_playlist),
                                            icon = AppIcons.Download,
                                            stateDescription = exportStateDescription,
                                            enabled = !isExportingPlaylist,
                                            onClick = onExportPlaylist,
                                        ),
                                    )
                                } else {
                                    null
                                },
                                listOf(
                                    AppPlayQueueMenuItem(
                                        label = stringResource(R.string.favorites_clear_all_action),
                                        icon = AppIcons.DeleteOutline,
                                        destructive = true,
                                        onClick = onClearAll,
                                    ),
                                ),
                            ),
                            visible = (readyState?.totalFavoritesCount ?: 0) > 0,
                            triggerFocusRequester = queueMenuTriggerRequester,
                        )
                    },
                )
            }
        },
    ) { padding ->
        val layoutDirection = LocalLayoutDirection.current
        val safeStart = padding.calculateStartPadding(layoutDirection)
        val safeEnd = padding.calculateEndPadding(layoutDirection)
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            val maxContentWidth = ScreenLayoutPolicy.contentMaxWidthDp(maxWidth.value)
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .then(
                        if (maxContentWidth != null) {
                            Modifier.widthIn(max = maxContentWidth.dp)
                        } else {
                            Modifier.fillMaxSize()
                        },
                    ),
            ) {
                when (val state = uiState) {
                    FavoritesUiState.Loading -> Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding),
                        contentAlignment = Alignment.Center,
                    ) {
                        DelayedLoadingIndicator()
                    }

                    FavoritesUiState.Error -> Box(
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
                            title = stringResource(R.string.favorites_load_failed_title),
                            description = stringResource(R.string.favorites_load_failed_description),
                            action = {
                                AppButton(
                                    text = stringResource(R.string.favorites_retry),
                                    onClick = onRetryLoad,
                                    modifier = Modifier.focusRequester(initialFocusRequester),
                                )
                            },
                        )
                    }

                    is FavoritesUiState.Ready -> if (state.allFavoritesCount == 0) {
                        val hiddenFavoritesCount = state.hiddenFavoritesCount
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
                            if (hiddenFavoritesCount > 0) {
                                EmptyState(
                                    icon = AppIcons.VisibilityOff,
                                    title = stringResource(R.string.favorites_hidden_empty_title),
                                    description = pluralStringResource(
                                        R.plurals.favorites_hidden_empty_description,
                                        hiddenFavoritesCount,
                                        hiddenFavoritesCount,
                                    ),
                                    action = {
                                        AppButton(
                                            text = stringResource(R.string.favorites_hidden_empty_open_hidden),
                                            onClick = onHiddenClick,
                                            modifier = Modifier.focusRequester(initialFocusRequester),
                                        )
                                    },
                                )
                            } else {
                                EmptyState(
                                    icon = AppIcons.StarBorder,
                                    title = stringResource(R.string.favorites_empty_title),
                                    description = stringResource(R.string.favorites_empty_description),
                                    action = {
                                        AppButton(
                                            text = stringResource(R.string.favorites_back_to_library),
                                            onClick = onBrowseLibrary,
                                            modifier = Modifier.focusRequester(initialFocusRequester),
                                        )
                                    },
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(
                                    start = safeStart,
                                    end = safeEnd,
                                    top = padding.calculateTopPadding(),
                                ),
                        ) {
                            if (!selectionMode) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(
                                            start = AppSpacing.screenHorizontal,
                                            end = AppSpacing.screenHorizontal,
                                            top = AppSpacing.screenTop,
                                            bottom = Spacing.s8,
                                        ),
                                    verticalAlignment = Alignment.Bottom,
                                ) {
                                    FavoritesFilterRow(
                                        selected = state.filter,
                                        stats = state.stats,
                                        onSelect = onFilterSelect,
                                        tags = state.tags,
                                        selectedTagId = state.selectedTagId,
                                        onTagFilterChange = onTagFilterChange,
                                        modifier = Modifier.weight(1f),
                                    )
                                    AppSortMenu(
                                        sortField = state.sortField,
                                        sortDirection = state.sortDirection,
                                        onSortFieldChange = onSortFieldChange,
                                        onSortDirectionChange = onSortDirectionChange,
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                            ) {
                                if (state.groups.isEmpty()) {
                                    val selectedTag = state.tags.firstOrNull { tag ->
                                        tag.id == state.selectedTagId
                                    }
                                    val filterLabel = favoritesFilterLabel(state.filter)
                                    val description = when {
                                        selectedTag == null ->
                                            stringResource(
                                                R.string.favorites_filtered_empty_by_filter,
                                                filterLabel,
                                            )
                                        state.filter == FavoritesFilter.ALL ->
                                            stringResource(
                                                R.string.favorites_filtered_empty_by_tag,
                                                selectedTag.name,
                                            )
                                        else ->
                                            stringResource(
                                                R.string.favorites_filtered_empty_by_filter_and_tag,
                                                filterLabel,
                                                selectedTag.name,
                                            )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .verticalScroll(rememberScrollState())
                                            .padding(bottom = padding.calculateBottomPadding() + AppSpacing.screenBottom),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        EmptyState(
                                            icon = AppIcons.StarBorder,
                                            title = stringResource(R.string.favorites_filtered_empty_title),
                                            description = description,
                                            action = {
                                                AppButton(
                                                    text = stringResource(
                                                        if (selectedTag != null) {
                                                            R.string.favorites_clear_filters
                                                        } else {
                                                            R.string.favorites_view_all
                                                        },
                                                    ),
                                                    onClick = {
                                                        if (selectedTag != null) {
                                                            onClearFilters()
                                                        } else {
                                                            onFilterSelect(FavoritesFilter.ALL)
                                                        }
                                                    },
                                                    modifier = Modifier.focusRequester(initialFocusRequester),
                                                )
                                            },
                                        )
                                    }
                                } else {
                                    FavoritesGroupList(
                                        groups = state.groups,
                                        onPlayItem = onPlayItem,
                                        onRemoveFavorite = onRemoveFavorite,
                                        onHideItem = onHideItem,
                                        selectionMode = selectionMode,
                                        selectedIds = selectedIdSet,
                                        onToggleSelection = { entry -> toggleSelection(entry.item.id) },
                                        onEnterSelection = { entry -> enterSelection(entry.item.id) },
                                        bottomInset = padding.calculateBottomPadding(),
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .then(
                                                if (initialFocusKey == "list") {
                                                    Modifier.initialFocusGroup(initialFocusRequester)
                                                } else {
                                                    Modifier
                                                },
                                            ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 仅在页面首次就绪时请求一次初始焦点；返回页面时保留焦点记忆。 */
@Composable
private fun rememberFirstEntryFocusRequester(
    isReady: Boolean,
    key: Any? = Unit,
    hasFocus: () -> Boolean,
): FocusRequester {
    val enabled = rememberTelevisionOrKeyboardInput()
    val currentEnabled by rememberUpdatedState(enabled)
    val focusManager = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    var lastRequestedKey by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(isReady, key) {
        if (!isReady) {
            lastRequestedKey = null
            return@LaunchedEffect
        }
        val targetKey = key?.toString() ?: return@LaunchedEffect
        if (!currentEnabled || targetKey == lastRequestedKey) return@LaunchedEffect
        val focused = requester.requestFocusVerified(
            focusManager = focusManager,
            hasFocus = hasFocus,
            tag = "FavoritesScreen",
        )
        if (focused) lastRequestedKey = targetKey
    }
    return requester
}

@Composable
private fun FavoritesScreenPreview(
    uiState: FavoritesUiState,
    fontScale: Float = 1f,
) {
    OneFrameTheme(appearance = AppAppearance(), fontScale = fontScale) {
        FavoritesScreen(
            uiState = uiState,
            onBack = {},
            onRetryLoad = {},
            onPlayItem = {},
            onPlayAll = {},
            onShuffleAll = {},
            onExportPlaylist = {},
            isExportingPlaylist = false,
            onClearAll = {},
            onBrowseLibrary = {},
            onHiddenClick = {},
            onFilterSelect = {},
            onTagFilterChange = {},
            onClearFilters = {},
            onSortFieldChange = {},
            onSortDirectionChange = {},
            onRemoveFavorite = {},
            onHideItem = {},
            onRemoveFavorites = {},
            onPlaySelected = {},
            queueMenuTriggerRequester = remember { FocusRequester() },
        )
    }
}

private fun previewFavoriteItem(
    id: Long,
    title: String,
    mediaType: MediaType,
): MediaItemEntity = MediaItemEntity(
    id = id,
    folderId = 1L,
    uri = "content://media/external/file/$id",
    title = title,
    fileName = if (mediaType == MediaType.VIDEO) "$title.mp4" else "$title.mp3",
    mediaType = mediaType,
    durationMs = 2_700_000L,
    sizeBytes = 64_000_000L,
    relativePath = "第 1 季",
    parentPath = "第 1 季",
    addedAt = 1_700_000_000_000L,
    positionMs = 754_000L,
    lastPlayedAt = 1_700_000_500_000L,
    isFavorite = true,
)

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun FavoritesScreenLoadingPreview() {
    FavoritesScreenPreview(FavoritesUiState.Loading)
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun FavoritesScreenErrorPreview() {
    FavoritesScreenPreview(FavoritesUiState.Error)
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun FavoritesScreenEmptyPreview() {
    FavoritesScreenPreview(
        FavoritesUiState.Ready(
            groups = emptyList(),
            allFavoritesCount = 0,
        ),
    )
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun FavoritesScreenReadyPreview() {
    FavoritesScreenPreview(
        FavoritesUiState.Ready(
            groups = listOf(
                FavoriteGroup(
                    key = "folder-1",
                    locationLabel = "电影收藏",
                    entries = listOf(
                        FavoriteEntry(
                            item = previewFavoriteItem(1L, "深潜第一集", MediaType.VIDEO),
                            locationLabel = "电影收藏 / 第 1 季",
                        ),
                        FavoriteEntry(
                            item = previewFavoriteItem(2L, "海岸线原声", MediaType.AUDIO),
                            locationLabel = "音乐现场",
                        ),
                    ),
                ),
            ),
            stats = FavoritesStats(totalCount = 2, videoCount = 1, audioCount = 1),
            allFavoritesCount = 2,
        ),
    )
}
