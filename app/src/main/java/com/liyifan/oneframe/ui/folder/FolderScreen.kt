/*
[INPUT]: 依赖 Compose（AnimatedVisibility、fadeIn/fadeOut、slideInVertically/slideOutVertically、SpringSpec、Scaffold、FlowRow、布局/滚动/语义/图标尺寸）、lifecycle-runtime-compose、saveable、ui.components（AppTopBar、AppIconButton、AppIconButtonOptions、AppTextButton、AppPrimaryButton、AppSortMenu、AppPlayQueueMenu、AppPlayQueueMenuItem、BreadcrumbBar、DelayedLoadingIndicator、EmptyState、AppNavigationBackHandler、焦点/窗口尺寸/焦点归还辅助）、ui.notice（AppNotice、LocalAppNoticeController）、ui.navigation.AppTopBarObstruction、ui.player.PlaybackQueueHandoff、ui.theme（AppComponentTokens、AppIcons、AppSpacing、AppTextStyles、Motion、Spacing、OneFrameTheme、appDesignPalette）、data、domain 与 R.string/R.plurals 的 folder_* 字符串资源；依赖同包状态、控制器、消息（resolveText）、控件、内容、搜索栏、FolderDualPane、shouldShowFolderDualPane、FolderSelectionActionBar 与播放列表导入导出
[OUTPUT]: 导出 FolderRoute（含 onOpenHidden 前往隐藏媒体页回调）、internal FolderScreen（含仅在点击展开时置位的 searchAutoFocus 与处理回调，支持外部注入 searchButtonFocusRequester 作为关闭弹窗的持久锚点）与 internal FolderUiActions（收敛目录页全部交互回调含 onOpenHidden）与 internal shouldCollapseFolderSearch；internal FolderScrollMemory（按不含布局后缀的记忆键保存布局形态、索引、偏移与首个可见媒体 id 锚点）；文件内私有 buildBreadcrumbs、空目录 @Preview 与展开宽度双窗格 @Preview
[POS]: ui/folder 的目录浏览页顶层编排。顶栏经同一 AppTopBar 在浏览态与多选态间就地切换：浏览态标题为当前目录名、副标题为当前目录子树可见媒体数复数资源并展示播放队列菜单（QueueMusic 触发器、PlaylistPlay 播放全部、Shuffle 随机播放、Download 导出、FileUpload 导入，加载中/失败/不存在或 folder 为空时隐藏）与搜索图标按钮；多选态标题为已选数量、副标题保留当前目录相对路径（根目录取导入文件夹显示名或内部存储名，子目录取 currentPath），返回回退为退出多选，顶栏无队列与搜索操作；搜索、视图切换与多选底栏图标按钮全部使用 W0 AppIconButton 并传必填 hint，状态切换共享同一元素。搜索展开状态、上次路径与 searchAutoFocus 经 rememberSaveable 保留，仅 shouldCollapseFolderSearch 判定 currentPath 实际变化时收起搜索，searchAutoFocus 仅用户点击搜索图标时置位并在处理/关闭/收起/进入多选后清除。工具栏经 FlowRow 排列共享 AppSortMenu（footer 承载文件夹按名称排序说明）、视图切换 AppIconButton、FolderFilterToggle 与进入多选文本按钮，横向/纵向间距 AppSpacing.controlGap，窄屏与大字号自动换行不挤压；筛选面板经 AnimatedVisibility 以 Motion.Enter/Motion.Exit 淡入淡出并位移显隐，展开时隐藏单栏列表头筛选摘要行；双窗格右栏筛选摘要在其面板展开时隐藏且面板状态由 dualPaneFiltersExpanded 控制。面包屑与筛选摘要经 listHeader 移入 Lazy 列表首项，双窗格 dualPaneHeader 承载右栏筛选摘要与 FilterChipsRow。目录页不再自建 Snackbar 宿主：FolderRoute 以 collectLatest 收集 viewModel.messages，经 FolderMessage.resolveText(context) 解析后以 AppNotice.plain 投递 LocalAppNoticeController，由根部唯一 AppNoticeHost 呈现；可逆操作（移除单条/批量、隐藏、重置进度、标记已看/未看）直接执行不弹确认，单条移除直连 viewModel.removeMedia，撤销由 data.undo 基座与全局提示宿主负责。多选底栏经 Scaffold bottomBar 与 AnimatedVisibility（Motion.Enter/Motion.Exit）挂载 FolderSelectionActionBar（W0 SelectionActionBar 固定高度，主操作收藏、标签、更多、移除，低频重命名/全选/标记已看/未看/隐藏收进更多菜单），进入多选时聚焦更多菜单触发器。系统返回经 AppNavigationBackHandler 仅在存在弹层/多选/搜索/子目录时启用并消费完整进度后按待确认导入→标题编辑→标签弹层→多选→搜索→上级目录优先级处理，顶栏返回与系统返回都直接返回上级目录。加载失败/不存在/空目录全屏空态可垂直滚动并把 Scaffold safeDrawing 内边距（顶部、起止横向与底部/IME）放进滚动内容内边距，加载态居中保留 Scaffold 内边距，空目录面包屑保留顶部与横向安全区，内容可滚到系统栏后且不叠加 imePadding；空目录态仅当当前目录直属 hiddenCount 大于 0 时展示隐藏说明与前往隐藏媒体主按钮（onOpenHidden）。展开宽度经 rememberAppWindowSize 与 shouldShowFolderDualPane(windowSize.widthClass, uiState.isSearchActive, searchExpanded) 判定，叶目录不再整块卸载双窗格，传入 leftPaneVisible = !isSearchActive && !searchExpanded；右栏复用网格或列表渲染 uiState.items 与 dualPaneHeader，多选、队列、导出与播放交接统一使用 uiState.items。搜索展开时测量搜索块高度换算 dp 并经 SideEffect 写入 AppTopBarObstruction.extraHeightDp，关闭或离开页面重置 0。标签弹层经 rememberFocusReturnOnDismiss 与 returnFocusRequester 归还实际触发节点；单条重命名透传实际触发 requester 并在旋转后按选择模式回退多选更多触发器或搜索按钮持久锚点；paneTitle、首项焦点与返回补充、滚动记忆 FolderScrollMemory、空态与筛选空态保持既有行为；支持单条媒体长按菜单直出重命名/编辑标签/隐藏/移除；FolderScreen 通过 FolderUiActions 保持无状态可预览，TV/键盘下按错误态/空态动作与内容首项请求初始焦点。 页面级预览经 OneFrameTheme(appearance = AppAppearance()) 组合主题。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.Breadcrumb
import com.liyifan.oneframe.domain.FolderDirectoryNode
import com.liyifan.oneframe.domain.M3uEntry
import com.liyifan.oneframe.domain.MediaFolderTree
import com.liyifan.oneframe.domain.MediaSelectionPolicy
import com.liyifan.oneframe.domain.MediaSortField
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.MediaTypeFilter
import com.liyifan.oneframe.domain.PlaybackFilter
import com.liyifan.oneframe.domain.QueuePlaybackPolicy
import com.liyifan.oneframe.domain.SortDirection
import com.liyifan.oneframe.ui.components.AppIconButton
import com.liyifan.oneframe.ui.components.AppIconButtonOptions
import com.liyifan.oneframe.ui.components.AppNavigationBackHandler
import com.liyifan.oneframe.ui.components.AppPlayQueueMenu
import com.liyifan.oneframe.ui.components.AppPlayQueueMenuItem
import com.liyifan.oneframe.ui.components.AppPrimaryButton
import com.liyifan.oneframe.ui.components.AppSortMenu
import com.liyifan.oneframe.ui.components.AppTextButton
import com.liyifan.oneframe.ui.components.AppTopBar
import com.liyifan.oneframe.ui.components.BreadcrumbBar
import com.liyifan.oneframe.ui.components.DelayedLoadingIndicator
import com.liyifan.oneframe.ui.components.EmptyState
import com.liyifan.oneframe.ui.components.initialFocusGroup
import com.liyifan.oneframe.ui.components.moveFocusOrClear
import com.liyifan.oneframe.ui.components.rememberAppWindowSize
import com.liyifan.oneframe.ui.components.rememberFocusReturnOnDismiss
import com.liyifan.oneframe.ui.components.rememberTelevisionOrKeyboardInput
import com.liyifan.oneframe.ui.components.requestFocusBestEffort
import com.liyifan.oneframe.ui.components.requestFocusVerified
import com.liyifan.oneframe.ui.components.shouldStartInitialScreenFocus
import com.liyifan.oneframe.ui.navigation.AppTopBarObstruction
import com.liyifan.oneframe.ui.notice.AppNotice
import com.liyifan.oneframe.ui.notice.LocalAppNoticeController
import com.liyifan.oneframe.ui.player.PlaybackQueueHandoff
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

@Composable
fun FolderRoute(
    viewModel: FolderViewModel,
    onBack: () -> Unit,
    onItemClick: (Long) -> Unit,
    onOpenHidden: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val tagState by viewModel.tagState.collectAsStateWithLifecycle()
    val titleEditState by viewModel.titleEditState.collectAsStateWithLifecycle()
    val noticeController = LocalAppNoticeController.current
    val noticeIds = remember { AtomicLong(0L) }
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    var searchAutoFocus by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val tagActionFocusRequester = remember { FocusRequester() }

    LaunchedEffect(viewModel, context, noticeController) {
        viewModel.messages.collectLatest { message ->
            noticeController.post(
                AppNotice.plain(
                    id = "folder-notice-${noticeIds.incrementAndGet()}",
                    text = message.resolveText(context),
                ),
            )
        }
    }
    var lastSearchPath by rememberSaveable { mutableStateOf(uiState.currentPath) }
    LaunchedEffect(uiState.currentPath) {
        if (!shouldCollapseFolderSearch(lastSearchPath, uiState.currentPath)) return@LaunchedEffect
        lastSearchPath = uiState.currentPath
        searchAutoFocus = false
        searchExpanded = false
    }

    val playlistImport = rememberFolderPlaylistImport(
        libraryItems = { uiState.allItems },
        onPlayQueue = { mediaIds ->
            val firstId = mediaIds.firstOrNull()
            if (firstId != null) {
                PlaybackQueueHandoff.set(mediaIds, initialMediaId = firstId)
                onItemClick(firstId)
            }
        },
        onMessage = viewModel::postInfoMessage,
        resetKey = uiState.folder?.id to uiState.currentPath,
    )

    val canHandleBack = playlistImport.pendingImport != null ||
        titleEditState.visible ||
        tagState.visible ||
        uiState.selectionMode ||
        (uiState.folder != null && (searchExpanded || uiState.isSearchActive)) ||
        (uiState.folder != null && uiState.currentPath.isNotEmpty())
    AppNavigationBackHandler(enabled = canHandleBack) {
        if (playlistImport.pendingImport != null) {
            playlistImport.onDismissPendingImport()
        } else if (titleEditState.visible) {
            viewModel.dismissTitleEditor()
        } else if (tagState.visible) {
            viewModel.dismissTagDialog()
        } else if (uiState.selectionMode) {
            viewModel.exitSelection()
        } else if (uiState.folder != null && (searchExpanded || uiState.isSearchActive)) {
            if (uiState.searchQuery.isNotEmpty()) {
                viewModel.clearSearch()
            } else {
                searchAutoFocus = false
                searchExpanded = false
            }
        } else if (!viewModel.navigateUp()) {
            onBack()
        }
    }

    val startVisiblePlayback: (shuffle: Boolean) -> Unit = { shuffle ->
        val order = QueuePlaybackPolicy.buildPlayOrder(
            mediaIds = uiState.items.map { item -> item.id },
            shuffle = shuffle,
        )
        val firstId = order.firstOrNull()
        if (firstId != null) {
            PlaybackQueueHandoff.set(order)
            onItemClick(firstId)
        }
    }
    val rootFolderLabel = stringResource(R.string.home_internal_storage)
    val playlistExport = rememberFolderPlaylistExport(onMessage = viewModel::postInfoMessage)
    val exportVisiblePlaylist: () -> Unit = {
        val sourceFolderName = uiState.folder?.let { folder ->
            if (MediaFolderTree.normalizePath(folder.sourcePath).isEmpty()) {
                rootFolderLabel
            } else {
                folder.name
            }
        }
        playlistExport.onExportRequested(
            playlistSourceName(sourceFolderName, uiState.currentPath),
            uiState.items.map { item ->
                M3uEntry(title = item.title, uri = item.uri, durationMs = item.durationMs)
            },
        )
    }
    val selectionBarRenameFocusRequester = remember { FocusRequester() }
    val searchButtonAnchorRequester = remember { FocusRequester() }
    val selectionRenameFocusRequester = if (uiState.selectionMode) {
        selectionBarRenameFocusRequester
    } else {
        searchButtonAnchorRequester
    }
    val queueMenuFocusRequester = remember { FocusRequester() }
    var singleItemRenameTriggerRequester by remember { mutableStateOf<FocusRequester?>(null) }
    var singleItemTagTriggerRequester by remember { mutableStateOf<FocusRequester?>(null) }
    val tagReturnFocusRequester = if (uiState.selectionMode) {
        tagActionFocusRequester
    } else {
        singleItemTagTriggerRequester ?: selectionRenameFocusRequester
    }
    rememberFocusReturnOnDismiss(
        visible = tagState.visible,
        restoreRequester = tagReturnFocusRequester,
    )
    FolderScreen(
        uiState = uiState,
        searchExpanded = searchExpanded,
        searchAutoFocus = searchAutoFocus,
        onSearchAutoFocusHandled = { searchAutoFocus = false },
        titleRenameFocusRequester = selectionRenameFocusRequester,
        queueMenuFocusRequester = queueMenuFocusRequester,
        searchButtonFocusRequester = searchButtonAnchorRequester,
        actions = FolderUiActions(
            onToggleViewMode = { viewModel.setGridMode(!uiState.gridMode) },
            onOpenSearch = {
                searchAutoFocus = true
                searchExpanded = true
            },
            onCloseSearch = {
                searchAutoFocus = false
                viewModel.clearSearch()
                searchExpanded = false
            },
            onSearchQueryChange = viewModel::setSearchQuery,
            onToggleSearchRecursive = viewModel::toggleSearchRecursive,
            onClearSearch = viewModel::clearSearch,
            onSortFieldChange = viewModel::setSortField,
            onSortDirectionChange = viewModel::setSortDirection,
            onPlaybackFilterChange = viewModel::setPlaybackFilter,
            onMediaTypeFilterChange = viewModel::setMediaTypeFilter,
            onOnlyFavoritesChange = viewModel::setOnlyFavorites,
            onTagFilterChange = viewModel::setTagFilter,
            onToggleFavorite = viewModel::toggleFavorite,
            onEditMediaTags = { mediaId, triggerRequester ->
                singleItemTagTriggerRequester = triggerRequester
                viewModel.openTagDialogForMedia(mediaId)
            },
            onClearFilters = viewModel::clearFilters,
            onNavigateUp = { if (!viewModel.navigateUp()) onBack() },
            onOpenDirectory = viewModel::openDirectory,
            onItemClick = { mediaId ->
                val visibleIds = uiState.items.map { item -> item.id }
                if (visibleIds.isNotEmpty() && mediaId in visibleIds) {
                    PlaybackQueueHandoff.set(visibleIds, initialMediaId = mediaId)
                } else {
                    PlaybackQueueHandoff.clear()
                }
                onItemClick(mediaId)
            },
            onPlayAll = { startVisiblePlayback(false) },
            onShuffleAll = { startVisiblePlayback(true) },
            onExportPlaylist = exportVisiblePlaylist,
            isExportingPlaylist = playlistExport.isExporting,
            onImportPlaylist = playlistImport.onImportRequested,
            isImportingPlaylist = playlistImport.isImporting,
            onEnterSelection = {
                searchAutoFocus = false
                viewModel.enterSelectionMode()
            },
            onToggleSelection = viewModel::toggleSelection,
            onSelectAll = viewModel::selectAll,
            onDeselectAll = viewModel::deselectAll,
            onClearSelection = viewModel::exitSelection,
            onSetSelectedFavorite = viewModel::setSelectedFavorite,
            onRequestRenameTitle = {
                singleItemRenameTriggerRequester = null
                viewModel.openTitleEditor()
            },
            onRequestRenameItem = { mediaId, triggerRequester ->
                singleItemRenameTriggerRequester = triggerRequester
                viewModel.openTitleEditorForMedia(mediaId)
            },
            onHideItem = viewModel::hideMedia,
            onRequestRemoveItem = { mediaId, _ -> viewModel.removeMedia(mediaId) },
            onRequestTags = {
                singleItemTagTriggerRequester = null
                viewModel.openTagDialog()
            },
            onMarkSelectedWatched = viewModel::markSelectedWatched,
            onMarkSelectedUnwatched = viewModel::resetSelectedWatched,
            onHideSelected = viewModel::hideSelectedMedia,
            onRemoveSelected = viewModel::removeSelectedMedia,
            onBack = onBack,
            onRetryLoad = viewModel::retryLoad,
            onOpenHidden = onOpenHidden,
        ),
        tagActionFocusRequester = tagActionFocusRequester,
    )
    if (tagState.visible) {
        FolderTagDialog(
            state = tagState,
            onDismiss = viewModel::dismissTagDialog,
            onToggleTag = viewModel::toggleTagForSelected,
            onCreateTag = viewModel::createTagForSelected,
            returnFocusRequester = tagReturnFocusRequester,
        )
    }
    if (titleEditState.visible) {
        RenameMediaDialog(
            state = titleEditState,
            onConfirm = viewModel::renameMediaTitle,
            onInputChange = viewModel::clearTitleEditError,
            onDismiss = viewModel::dismissTitleEditor,
            returnFocusRequester = singleItemRenameTriggerRequester ?: selectionRenameFocusRequester,
        )
    }
    playlistImport.pendingImport?.let { pending ->
        PlaylistImportConfirmDialog(
            pending = pending,
            onConfirm = playlistImport.onConfirmPendingImport,
            onDismiss = playlistImport.onDismissPendingImport,
            returnFocusRequester = queueMenuFocusRequester,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FolderScreen(
    uiState: FolderUiState,
    searchExpanded: Boolean,
    actions: FolderUiActions,
    tagActionFocusRequester: FocusRequester? = null,
    searchAutoFocus: Boolean = false,
    onSearchAutoFocusHandled: () -> Unit = {},
    titleRenameFocusRequester: FocusRequester? = null,
    queueMenuFocusRequester: FocusRequester? = null,
    searchButtonFocusRequester: FocusRequester? = null,
) {
    val palette = appDesignPalette
    val onToggleViewMode = actions.onToggleViewMode
    val onOpenSearch = actions.onOpenSearch
    val onCloseSearch = actions.onCloseSearch
    val onSearchQueryChange = actions.onSearchQueryChange
    val onToggleSearchRecursive = actions.onToggleSearchRecursive
    val onClearSearch = actions.onClearSearch
    val onSortFieldChange = actions.onSortFieldChange
    val onSortDirectionChange = actions.onSortDirectionChange
    val onPlaybackFilterChange = actions.onPlaybackFilterChange
    val onMediaTypeFilterChange = actions.onMediaTypeFilterChange
    val onOnlyFavoritesChange = actions.onOnlyFavoritesChange
    val onTagFilterChange = actions.onTagFilterChange
    val onToggleFavorite = actions.onToggleFavorite
    val onEditMediaTags = actions.onEditMediaTags
    val onClearFilters = actions.onClearFilters
    val onNavigateUp = actions.onNavigateUp
    val onOpenDirectory = actions.onOpenDirectory
    val onItemClick = actions.onItemClick
    val onPlayAll = actions.onPlayAll
    val onShuffleAll = actions.onShuffleAll
    val onExportPlaylist = actions.onExportPlaylist
    val isExportingPlaylist = actions.isExportingPlaylist
    val onImportPlaylist = actions.onImportPlaylist
    val isImportingPlaylist = actions.isImportingPlaylist
    val onEnterSelection = actions.onEnterSelection
    val onToggleSelection = actions.onToggleSelection
    val onSelectAll = actions.onSelectAll
    val onDeselectAll = actions.onDeselectAll
    val onClearSelection = actions.onClearSelection
    val onSetSelectedFavorite = actions.onSetSelectedFavorite
    val onRequestRenameTitle = actions.onRequestRenameTitle
    val onRequestRenameItem = actions.onRequestRenameItem
    val onHideItem = actions.onHideItem
    val onRequestRemoveItem = actions.onRequestRemoveItem
    val onRequestTags = actions.onRequestTags
    val onMarkSelectedWatched = actions.onMarkSelectedWatched
    val onMarkSelectedUnwatched = actions.onMarkSelectedUnwatched
    val onHideSelected = actions.onHideSelected
    val onRemoveSelected = actions.onRemoveSelected
    val onBack = actions.onBack
    val onOpenHidden = actions.onOpenHidden
    val folder = uiState.folder
    val windowSize = rememberAppWindowSize()
    val dualPane = shouldShowFolderDualPane(
        widthClass = windowSize.widthClass,
        searchActive = uiState.isSearchActive,
        searchExpanded = searchExpanded,
    )
    val notFoundShown = !uiState.isLoading && !uiState.loadFailed && (uiState.notFound || folder == null)
    val emptyDirectoryShown = !uiState.isLoading &&
        folder != null &&
        !uiState.notFound &&
        isFolderDirectoryEmpty(
            subfolderCount = uiState.subfolders.size,
            itemCount = uiState.items.size,
            directMediaCount = uiState.mediaInDirectoryCount,
            searchActive = uiState.isSearchActive,
        )
    val searchFocused = searchExpanded || uiState.isSearchActive
    val density = LocalDensity.current
    var searchBlockHeightDp by remember { mutableStateOf(0f) }
    val topBarExtraHeightDp = if (!uiState.selectionMode && searchExpanded && folder != null) {
        searchBlockHeightDp
    } else {
        0f
    }
    SideEffect { AppTopBarObstruction.extraHeightDp = topBarExtraHeightDp }
    DisposableEffect(Unit) {
        onDispose { AppTopBarObstruction.extraHeightDp = 0f }
    }
    val initialFocusKey: String? = when {
        uiState.isLoading -> null
        uiState.loadFailed -> "load-failed"
        notFoundShown -> "not-found"
        emptyDirectoryShown && !searchFocused -> {
            if (uiState.currentPath.isEmpty()) "empty-root" else "empty-nested"
        }
        searchFocused -> null
        else -> "content:${uiState.currentPath}"
    }
    var rootHasFocus by remember { mutableStateOf(false) }
    val initialFocusRequester = rememberFirstEntryFocusRequester(
        isReady = initialFocusKey != null,
        key = initialFocusKey,
        hasFocus = { rootHasFocus },
    )
    val contentFocusModifier = if (initialFocusKey?.startsWith("content") == true) {
        Modifier.initialFocusGroup(initialFocusRequester)
    } else {
        Modifier
    }
    val rootFolderLabel = stringResource(R.string.home_internal_storage)
    val folderTitleFallback = stringResource(R.string.folder_title_fallback)
    val displayFolderName = when {
        folder == null -> folderTitleFallback
        MediaFolderTree.normalizePath(folder.sourcePath).isEmpty() -> rootFolderLabel
        else -> folder.name
    }
    val crumbs = remember(displayFolderName, uiState.currentPath) {
        buildBreadcrumbs(displayFolderName, uiState.currentPath)
    }
    val directoryTitle = folderDirectoryTitle(displayFolderName, uiState.currentPath)
    val directoryMediaCount = folderDirectoryMediaCount(uiState.allItems, uiState.currentPath)
    val selectionTargets = remember(uiState.items) {
        uiState.items.map { it.toSelectionTarget() }
    }
    val selectionSummary = remember(selectionTargets, uiState.selectedIds) {
        MediaSelectionPolicy.summary(uiState.selectedIds, selectionTargets)
    }
    val desiredFavorite = remember(selectionTargets, uiState.selectedIds) {
        MediaSelectionPolicy.desiredFavorite(uiState.selectedIds, selectionTargets)
    }
    val scrollMemory = rememberSaveable(
        saver = FolderScrollMemory.Saver,
    ) { FolderScrollMemory() }
    val layoutTag = if (dualPane) "dual" else "single"
    val scrollKey = buildString {
        append(if (uiState.gridMode) "grid" else "list")
        append(':').append(uiState.currentPath)
        append(':').append(uiState.sortField.name)
        append(':').append(uiState.sortDirection.name)
        append(':').append(uiState.playbackFilter.name)
        append(':').append(uiState.mediaTypeFilter.name)
        append(':').append(uiState.onlyFavorites)
        append(':').append(uiState.selectedTagId?.toString() ?: "all-tags")
        append(':').append(if (uiState.isSearchActive) "search" else "browse")
        append(':').append(uiState.searchRecursive)
        append(':').append(uiState.searchQuery)
        append(':').append(layoutTag)
    }
    val memoryKey = scrollKey.dropLast(layoutTag.length + 1)
    val scrollRestore = resolveFolderScrollRestore(scrollMemory[memoryKey], layoutTag)
    val initialScroll = scrollRestore.initialScroll
    val anchorMediaId = scrollRestore.anchorMediaId
    val fallbackSearchButtonFocusRequester = remember { FocusRequester() }
    val effectiveSearchButtonFocusRequester =
        searchButtonFocusRequester ?: fallbackSearchButtonFocusRequester
    val localTitleRenameFocusRequester = remember { FocusRequester() }
    val localQueueMenuFocusRequester = remember { FocusRequester() }
    val selectionRenameFocusRequester =
        titleRenameFocusRequester ?: localTitleRenameFocusRequester
    val effectiveQueueMenuFocusRequester =
        queueMenuFocusRequester ?: localQueueMenuFocusRequester
    val televisionOrKeyboardInput = rememberTelevisionOrKeyboardInput()
    val currentTelevisionOrKeyboardInput by rememberUpdatedState(televisionOrKeyboardInput)
    val currentRootHasFocus by rememberUpdatedState(rootHasFocus)
    val currentInitialFocusRequester by rememberUpdatedState(initialFocusRequester)
    val currentInitialFocusKey by rememberUpdatedState(initialFocusKey)
    val focusManager = LocalFocusManager.current
    val resumeFocusScope = rememberCoroutineScope()
    LifecycleResumeEffect(initialFocusKey) {
        if (currentTelevisionOrKeyboardInput && currentInitialFocusKey != null && !currentRootHasFocus) {
            resumeFocusScope.launch {
                withFrameNanos { }
                if (!currentRootHasFocus) {
                    currentInitialFocusRequester.requestFocusVerified(
                        focusManager = focusManager,
                        hasFocus = { rootHasFocus },
                        tag = "FolderScreen",
                    )
                }
            }
        }
        onPauseOrDispose { }
    }
    var wasSearchExpanded by remember { mutableStateOf(false) }
    LaunchedEffect(searchExpanded) {
        if (televisionOrKeyboardInput && wasSearchExpanded && !searchExpanded && folder != null) {
            if (!effectiveSearchButtonFocusRequester.requestFocusBestEffort()) {
                focusManager.moveFocusOrClear()
            }
        }
        wasSearchExpanded = searchExpanded
    }
    var previousSelectionMode by rememberSaveable { mutableStateOf(uiState.selectionMode) }
    LaunchedEffect(uiState.selectionMode) {
        if (previousSelectionMode == uiState.selectionMode) return@LaunchedEffect
        previousSelectionMode = uiState.selectionMode
        if (!televisionOrKeyboardInput) return@LaunchedEffect
        withFrameNanos { }
        val requester = when {
            uiState.selectionMode -> selectionRenameFocusRequester
            searchFocused -> effectiveSearchButtonFocusRequester
            else -> initialFocusRequester
        }
        requester.requestFocusVerified(
            focusManager = focusManager,
            hasFocus = { rootHasFocus },
            tag = "FolderScreen",
        )
    }
    val paneTitleText = directoryTitle
    var filtersExpanded by rememberSaveable { mutableStateOf(false) }
    var dualPaneFiltersExpanded by rememberSaveable { mutableStateOf(false) }
    val listHeader: (@Composable () -> Unit)? = if (uiState.selectionMode || folder == null) {
        null
    } else {
        {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (uiState.currentPath.isNotEmpty()) {
                    BreadcrumbBar(
                        crumbs = crumbs,
                        onNavigate = onOpenDirectory,
                        modifier = Modifier.padding(bottom = Spacing.s4),
                    )
                }
                if (uiState.hasActiveFilters && !filtersExpanded) {
                    ActiveFiltersSummaryRow(
                        playbackFilter = uiState.playbackFilter,
                        mediaTypeFilter = uiState.mediaTypeFilter,
                        onlyFavorites = uiState.onlyFavorites,
                        tags = uiState.tags,
                        selectedTagId = uiState.selectedTagId,
                        onClearFilters = onClearFilters,
                    )
                }
            }
        }
    }
    val dualPaneHeader: (@Composable () -> Unit)? = if (uiState.selectionMode || folder == null) {
        null
    } else {
        {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (uiState.hasActiveFilters && !dualPaneFiltersExpanded) {
                    ActiveFiltersSummaryRow(
                        playbackFilter = uiState.playbackFilter,
                        mediaTypeFilter = uiState.mediaTypeFilter,
                        onlyFavorites = uiState.onlyFavorites,
                        tags = uiState.tags,
                        selectedTagId = uiState.selectedTagId,
                        onClearFilters = onClearFilters,
                    )
                }
                if (
                    uiState.isSearchActive ||
                    uiState.mediaInDirectoryCount > 0 ||
                    uiState.tagFilterActive
                ) {
                    FilterChipsRow(
                        playbackFilter = uiState.playbackFilter,
                        mediaTypeFilter = uiState.mediaTypeFilter,
                        onlyFavorites = uiState.onlyFavorites,
                        tags = uiState.tags,
                        selectedTagId = uiState.selectedTagId,
                        onPlaybackFilterChange = onPlaybackFilterChange,
                        onMediaTypeFilterChange = onMediaTypeFilterChange,
                        onOnlyFavoritesChange = onOnlyFavoritesChange,
                        onTagFilterChange = onTagFilterChange,
                        expanded = dualPaneFiltersExpanded,
                        onExpandedChange = { dualPaneFiltersExpanded = it },
                    )
                }
            }
        }
    }
    val enterOffsetPx = with(density) { Motion.Enter.offsetY.roundToPx() }
    val exitOffsetPx = with(density) { Motion.Exit.offsetY.roundToPx() }
    val visibilityEnter = fadeIn(animationSpec = Motion.Enter.spec) +
        slideInVertically(
            animationSpec = Motion.Enter.spec.forOffsetType<IntOffset>(),
            initialOffsetY = { enterOffsetPx },
        )
    val visibilityExit = fadeOut(animationSpec = Motion.Exit.spec) +
        slideOutVertically(
            animationSpec = Motion.Exit.spec.forOffsetType<IntOffset>(),
            targetOffsetY = { exitOffsetPx },
        )
    Scaffold(
        modifier = Modifier
            .semantics { paneTitle = paneTitleText }
            .onFocusChanged { rootHasFocus = it.hasFocus },
        containerColor = palette.bg,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Column(
                modifier = Modifier
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
                    )
                    .background(palette.bg),
            ) {
                val topBarTitle = if (uiState.selectionMode) {
                    pluralStringResource(
                        R.plurals.folder_selected_count_title,
                        uiState.selectedIds.size,
                        uiState.selectedIds.size,
                    )
                } else {
                    directoryTitle
                }
                val selectionPathLabel = if (uiState.currentPath.isEmpty()) {
                    displayFolderName
                } else {
                    uiState.currentPath
                }
                val topBarSubtitle = when {
                    uiState.selectionMode -> selectionPathLabel
                    folder != null -> pluralStringResource(
                        R.plurals.folder_media_total_format,
                        directoryMediaCount,
                        directoryMediaCount,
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
                    onBack = if (uiState.selectionMode) onClearSelection else onNavigateUp,
                    backContentDescription = backDescription,
                    actions = {
                        if (!uiState.selectionMode) {
                            val showQueueMenu = folder != null &&
                                !uiState.isLoading &&
                                !uiState.loadFailed &&
                                !uiState.notFound
                            if (showQueueMenu) {
                                val visibleMediaCount = uiState.items.size
                                val hasVisibleMedia = visibleMediaCount > 0
                                val queueStateDescription = pluralStringResource(
                                    R.plurals.folder_play_queue_state_description,
                                    visibleMediaCount,
                                    visibleMediaCount,
                                )
                                val playAllStateDescription = pluralStringResource(
                                    R.plurals.folder_play_all_state_description,
                                    visibleMediaCount,
                                    visibleMediaCount,
                                )
                                val shuffleAllStateDescription = pluralStringResource(
                                    R.plurals.folder_shuffle_all_state_description,
                                    visibleMediaCount,
                                    visibleMediaCount,
                                )
                                val exportStateDescription = if (isExportingPlaylist) {
                                    stringResource(R.string.folder_export_playlist_state_exporting)
                                } else {
                                    pluralStringResource(
                                        R.plurals.folder_export_playlist_state_description,
                                        visibleMediaCount,
                                        visibleMediaCount,
                                    )
                                }
                                val importStateDescription = if (isImportingPlaylist) {
                                    stringResource(R.string.folder_import_playlist_state_importing)
                                } else {
                                    stringResource(R.string.folder_import_playlist_state_description)
                                }
                                AppPlayQueueMenu(
                                    triggerIcon = AppIcons.QueueMusic,
                                    triggerContentDescription = stringResource(
                                        R.string.folder_play_queue_content_description,
                                    ),
                                    triggerStateDescription = queueStateDescription,
                                    groups = listOf(
                                        listOf(
                                            AppPlayQueueMenuItem(
                                                label = stringResource(R.string.folder_play_all),
                                                icon = AppIcons.PlaylistPlay,
                                                stateDescription = playAllStateDescription,
                                                enabled = hasVisibleMedia,
                                                onClick = onPlayAll,
                                            ),
                                            AppPlayQueueMenuItem(
                                                label = stringResource(R.string.folder_shuffle_all),
                                                icon = AppIcons.Shuffle,
                                                stateDescription = shuffleAllStateDescription,
                                                enabled = hasVisibleMedia,
                                                onClick = onShuffleAll,
                                            ),
                                            AppPlayQueueMenuItem(
                                                label = pluralStringResource(
                                                    R.plurals.folder_export_playlist_format,
                                                    visibleMediaCount,
                                                    visibleMediaCount,
                                                ),
                                                icon = AppIcons.Download,
                                                stateDescription = exportStateDescription,
                                                enabled = hasVisibleMedia && !isExportingPlaylist,
                                                onClick = onExportPlaylist,
                                            ),
                                            AppPlayQueueMenuItem(
                                                label = stringResource(R.string.folder_import_playlist),
                                                icon = AppIcons.FileUpload,
                                                stateDescription = importStateDescription,
                                                enabled = !isImportingPlaylist,
                                                onClick = onImportPlaylist,
                                            ),
                                        ),
                                    ),
                                    triggerFocusRequester = effectiveQueueMenuFocusRequester,
                                )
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
                                        if (searchExpanded) onCloseSearch() else onOpenSearch()
                                    },
                                    modifier = Modifier.focusRequester(effectiveSearchButtonFocusRequester),
                                    options = AppIconButtonOptions(
                                        tint = if (searchExpanded) palette.accent else null,
                                    ),
                                )
                            }
                        }
                    },
                )
                if (folder != null && !uiState.selectionMode) {
                    val showFilterEntry = !dualPane &&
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
                        if (showFilterEntry) {
                            FolderFilterToggle(
                                activeFilterCount = activeFolderFilterCount(
                                    playbackFilter = uiState.playbackFilter,
                                    mediaTypeFilter = uiState.mediaTypeFilter,
                                    onlyFavorites = uiState.onlyFavorites,
                                    selectedTagId = uiState.selectedTagId,
                                ),
                                expanded = filtersExpanded,
                                onClick = { filtersExpanded = !filtersExpanded },
                            )
                        }
                        if (uiState.items.isNotEmpty()) {
                            val enterSelectionState = stringResource(
                                R.string.folder_enter_selection_state,
                            )
                            AppTextButton(
                                onClick = onEnterSelection,
                                modifier = Modifier
                                    .heightIn(min = AppComponentTokens.TouchTarget)
                                    .semantics { stateDescription = enterSelectionState },
                            ) {
                                Text(
                                    text = stringResource(R.string.folder_enter_selection),
                                    color = palette.textSecondary,
                                )
                            }
                        }
                    }
                    AnimatedVisibility(
                        visible = showFilterEntry && filtersExpanded,
                        enter = visibilityEnter,
                        exit = visibilityExit,
                    ) {
                        FilterChipsRow(
                            playbackFilter = uiState.playbackFilter,
                            mediaTypeFilter = uiState.mediaTypeFilter,
                            onlyFavorites = uiState.onlyFavorites,
                            tags = uiState.tags,
                            selectedTagId = uiState.selectedTagId,
                            onPlaybackFilterChange = onPlaybackFilterChange,
                            onMediaTypeFilterChange = onMediaTypeFilterChange,
                            onOnlyFavoritesChange = onOnlyFavoritesChange,
                            onTagFilterChange = onTagFilterChange,
                            expanded = true,
                            onExpandedChange = { filtersExpanded = it },
                            showToggle = false,
                            modifier = Modifier.padding(horizontal = AppSpacing.screenHorizontal),
                        )
                    }
                }
                if (!uiState.selectionMode && folder != null && searchExpanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coordinates ->
                                val heightDp = with(density) {
                                    coordinates.size.height.toDp().value
                                }
                                if (searchBlockHeightDp != heightDp) {
                                    searchBlockHeightDp = heightDp
                                }
                            },
                    ) {
                        FolderSearchInput(
                            query = uiState.searchQuery,
                            onQueryChange = onSearchQueryChange,
                            onClearQuery = onClearSearch,
                            autoFocus = searchAutoFocus,
                            onAutoFocusHandled = onSearchAutoFocusHandled,
                        )
                        if (uiState.isSearchActive) {
                            FolderSearchOptionsRow(
                                recursive = uiState.searchRecursive,
                                resultCount = uiState.items.size,
                                onToggleRecursive = onToggleSearchRecursive,
                            )
                        }
                    }
                }
            }
        },
        bottomBar = {
            AnimatedVisibility(
                visible = uiState.selectionMode,
                enter = visibilityEnter,
                exit = visibilityExit,
            ) {
                FolderSelectionActionBar(
                    summary = selectionSummary,
                    desiredFavorite = desiredFavorite,
                    onToggleSelectAll = {
                        if (selectionSummary.allSelected) onDeselectAll() else onSelectAll()
                    },
                    onSetFavorite = onSetSelectedFavorite,
                    onRequestRename = onRequestRenameTitle,
                    onRequestTags = onRequestTags,
                    onRequestMarkWatched = onMarkSelectedWatched,
                    onRequestMarkUnwatched = onMarkSelectedUnwatched,
                    onRequestHide = onHideSelected,
                    onRequestRemove = onRemoveSelected,
                    tagsFocusRequester = tagActionFocusRequester,
                    moreActionsFocusRequester = selectionRenameFocusRequester,
                )
            }
        },
    ) { padding ->
        val layoutDirection = LocalLayoutDirection.current
        val safeStart = padding.calculateStartPadding(layoutDirection)
        val safeEnd = padding.calculateEndPadding(layoutDirection)
        when {
            uiState.isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center,
                ) {
                    DelayedLoadingIndicator()
                }
            }

            uiState.loadFailed -> {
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
                                onClick = actions.onRetryLoad,
                                modifier = Modifier.focusRequester(initialFocusRequester),
                            )
                        },
                    )
                }
            }

            uiState.notFound || folder == null -> {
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

            emptyDirectoryShown -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = padding.calculateTopPadding())
                        .consumeWindowInsets(padding),
                ) {
                    if (uiState.currentPath.isNotEmpty()) {
                        BreadcrumbBar(
                            crumbs = crumbs,
                            onNavigate = onOpenDirectory,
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
                }
            }

            else -> {
                val saveScroll: (String, Int, Int, Long?) -> Unit = { _, index, offset, anchor ->
                    scrollMemory.put(memoryKey, layoutTag, index, offset, anchor)
                }
                if (dualPane) {
                    FolderDualPane(
                        uiState = uiState,
                        crumbs = crumbs,
                        header = dualPaneHeader,
                        actions = actions,
                        scrollKey = scrollKey,
                        initialScroll = initialScroll,
                        anchorMediaId = anchorMediaId,
                        onSaveScroll = saveScroll,
                        innerPadding = padding,
                        modifier = Modifier
                            .fillMaxSize()
                            .consumeWindowInsets(padding)
                            .then(contentFocusModifier),
                        leftPaneVisible = !uiState.isSearchActive && !searchExpanded,
                    )
                } else if (uiState.gridMode) {
                    FolderGridContent(
                        uiState = uiState,
                        onOpenDirectory = onOpenDirectory,
                        onItemClick = onItemClick,
                        onToggleFavorite = onToggleFavorite,
                        onEditMediaTags = onEditMediaTags,
                        onRequestRenameItem = onRequestRenameItem,
                        onHideItem = onHideItem,
                        onRequestRemoveItem = onRequestRemoveItem,
                        onToggleSelection = onToggleSelection,
                        onClearFilters = onClearFilters,
                        onClearSearch = onClearSearch,
                        initialScroll = initialScroll,
                        anchorMediaId = anchorMediaId,
                        onSaveScroll = saveScroll,
                        scrollKey = scrollKey,
                        innerPadding = padding,
                        header = listHeader,
                        modifier = Modifier
                            .fillMaxSize()
                            .consumeWindowInsets(padding)
                            .then(contentFocusModifier),
                    )
                } else {
                    FolderListContent(
                        uiState = uiState,
                        onOpenDirectory = onOpenDirectory,
                        onItemClick = onItemClick,
                        onToggleFavorite = onToggleFavorite,
                        onEditMediaTags = onEditMediaTags,
                        onRequestRenameItem = onRequestRenameItem,
                        onHideItem = onHideItem,
                        onRequestRemoveItem = onRequestRemoveItem,
                        onToggleSelection = onToggleSelection,
                        onClearFilters = onClearFilters,
                        onClearSearch = onClearSearch,
                        initialScroll = initialScroll,
                        anchorMediaId = anchorMediaId,
                        onSaveScroll = saveScroll,
                        scrollKey = scrollKey,
                        innerPadding = padding,
                        header = listHeader,
                        contentAlignment = Alignment.TopStart,
                        modifier = Modifier
                            .fillMaxSize()
                            .consumeWindowInsets(padding)
                            .then(contentFocusModifier),
                    )
                }
            }
        }
    }
}

/** 目录页全部交互回调的收敛容器；FolderScreen 只读取状态与 actions，便于预览与无状态测试。 */
internal data class FolderUiActions(
    val onToggleViewMode: () -> Unit,
    val onOpenSearch: () -> Unit,
    val onCloseSearch: () -> Unit,
    val onSearchQueryChange: (String) -> Unit,
    val onToggleSearchRecursive: () -> Unit,
    val onClearSearch: () -> Unit,
    val onSortFieldChange: (MediaSortField) -> Unit,
    val onSortDirectionChange: (SortDirection) -> Unit,
    val onPlaybackFilterChange: (PlaybackFilter) -> Unit,
    val onMediaTypeFilterChange: (MediaTypeFilter) -> Unit,
    val onOnlyFavoritesChange: (Boolean) -> Unit,
    val onTagFilterChange: (Long?) -> Unit,
    val onToggleFavorite: (MediaItemEntity) -> Unit,
    val onEditMediaTags: (Long, FocusRequester) -> Unit,
    val onClearFilters: () -> Unit,
    val onNavigateUp: () -> Unit,
    val onOpenDirectory: (String) -> Unit,
    val onItemClick: (Long) -> Unit,
    val onPlayAll: () -> Unit,
    val onShuffleAll: () -> Unit,
    val onExportPlaylist: () -> Unit,
    val isExportingPlaylist: Boolean,
    val onImportPlaylist: () -> Unit,
    val isImportingPlaylist: Boolean,
    val onEnterSelection: () -> Unit,
    val onToggleSelection: (Long) -> Unit,
    val onSelectAll: () -> Unit,
    val onDeselectAll: () -> Unit,
    val onClearSelection: () -> Unit,
    val onSetSelectedFavorite: (Boolean) -> Unit,
    val onRequestRenameTitle: () -> Unit,
    val onRequestRenameItem: (Long, FocusRequester) -> Unit,
    val onRequestTags: () -> Unit,
    val onMarkSelectedWatched: () -> Unit,
    val onMarkSelectedUnwatched: () -> Unit,
    val onHideSelected: () -> Unit,
    val onRemoveSelected: () -> Unit,
    val onBack: () -> Unit,
    val onRetryLoad: () -> Unit = {},
    val onHideItem: (Long) -> Unit = {},
    val onRequestRemoveItem: (Long, FocusRequester) -> Unit = { _, _ -> },
    val onOpenHidden: () -> Unit = {},
)

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun FolderScreenEmptyPreview() {
    OneFrameTheme(appearance = AppAppearance()) {
        FolderScreen(
            uiState = FolderUiState(
                isLoading = false,
                folder = ImportedFolderEntity(
                    id = 1L,
                    name = "Movies",
                    sourcePath = "/storage/emulated/0/Movies",
                    importedAt = 0L,
                ),
                totalMediaCount = 0,
                mediaInDirectoryCount = 0,
            ),
            searchExpanded = false,
            actions = folderPreviewActions(),
        )
    }
}

@Preview(showBackground = true, widthDp = 1280, heightDp = 800)
@Composable
private fun FolderScreenDualPanePreview() {
    OneFrameTheme(appearance = AppAppearance()) {
        val currentItems = listOf(
            MediaItemEntity(
                id = 1L,
                folderId = 1L,
                uri = "content://media/1",
                title = "Alpha",
                fileName = "alpha.mp4",
                mediaType = MediaType.VIDEO,
                durationMs = 60_000L,
                sizeBytes = 1_000L,
                relativePath = "alpha.mp4",
                parentPath = "",
                addedAt = 1L,
            ),
        )
        FolderScreen(
            uiState = FolderUiState(
                isLoading = false,
                folder = ImportedFolderEntity(
                    id = 1L,
                    name = "Movies",
                    sourcePath = "/storage/emulated/0/Movies",
                    importedAt = 0L,
                ),
                subfolders = listOf(
                    FolderDirectoryNode(
                        path = "Season",
                        name = "Season",
                        mediaCount = 1,
                        subfolderCount = 0,
                    ),
                    FolderDirectoryNode(
                        path = "Extras",
                        name = "Extras",
                        mediaCount = 2,
                        subfolderCount = 0,
                    ),
                ),
                items = currentItems,
                totalMediaCount = 1,
                mediaInDirectoryCount = 1,
            ),
            searchExpanded = false,
            actions = folderPreviewActions(),
        )
    }
}

private fun folderPreviewActions(): FolderUiActions = FolderUiActions(
    onToggleViewMode = {},
    onOpenSearch = {},
    onCloseSearch = {},
    onSearchQueryChange = {},
    onToggleSearchRecursive = {},
    onClearSearch = {},
    onSortFieldChange = {},
    onSortDirectionChange = {},
    onPlaybackFilterChange = {},
    onMediaTypeFilterChange = {},
    onOnlyFavoritesChange = {},
    onTagFilterChange = {},
    onToggleFavorite = {},
    onEditMediaTags = { _, _ -> },
    onClearFilters = {},
    onNavigateUp = {},
    onOpenDirectory = {},
    onItemClick = {},
    onPlayAll = {},
    onShuffleAll = {},
    onExportPlaylist = {},
    isExportingPlaylist = false,
    onImportPlaylist = {},
    isImportingPlaylist = false,
    onEnterSelection = {},
    onToggleSelection = {},
    onSelectAll = {},
    onDeselectAll = {},
    onClearSelection = {},
    onSetSelectedFavorite = {},
    onRequestRenameTitle = {},
    onRequestRenameItem = { _, _ -> },
    onRequestTags = {},
    onMarkSelectedWatched = {},
    onMarkSelectedUnwatched = {},
    onHideSelected = {},
    onRemoveSelected = {},
    onHideItem = {},
    onRequestRemoveItem = { _, _ -> },
    onBack = {},
)

/** 业务 key（如 currentPath）变化时重新请求首项焦点；同一 key 返回页面时保留焦点记忆。 */
@Composable
private fun rememberFirstEntryFocusRequester(
    isReady: Boolean,
    key: String? = null,
    hasFocus: () -> Boolean,
): FocusRequester {
    val enabled = rememberTelevisionOrKeyboardInput()
    val currentEnabled by rememberUpdatedState(enabled)
    val focusManager = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    var lastRequestedKey by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(isReady, key) {
        val targetKey = key ?: return@LaunchedEffect
        if (!shouldStartInitialScreenFocus(isReady, currentEnabled, lastRequestedKey, targetKey)) {
            return@LaunchedEffect
        }
        val focused = requester.requestFocusVerified(
            focusManager = focusManager,
            hasFocus = hasFocus,
            tag = "FolderScreen",
        )
        if (focused) lastRequestedKey = targetKey
    }
    return requester
}

/** 仅当目录路径实际变化时收起搜索栏；配置重建与从播放页返回保持搜索展开与输入。 */
internal fun shouldCollapseFolderSearch(previousPath: String, currentPath: String): Boolean = previousPath != currentPath

/** 把 Motion 的浮点 spring 令牌转换为位移动画所需的 IntOffset 规格，保持同一阻尼比与刚度。 */
private fun <T> SpringSpec<Float>.forOffsetType(): SpringSpec<T> = SpringSpec(
    dampingRatio = dampingRatio,
    stiffness = stiffness,
)

private fun buildBreadcrumbs(rootLabel: String, currentPath: String): List<Breadcrumb> {
    val result = mutableListOf(Breadcrumb(path = "", label = rootLabel))
    var prefix = ""
    for (segment in currentPath.split('/').filter { it.isNotEmpty() }) {
        prefix = if (prefix.isEmpty()) segment else "$prefix/$segment"
        result += Breadcrumb(path = prefix, label = segment)
    }
    return result
}

/** 记忆每个「视图+目录路径」的滚动位置：布局形态、惰性索引与偏移，以及首个可见媒体 id 锚点。 */
internal class FolderScrollMemory(initial: Map<String, List<Any>> = emptyMap()) {
    private val entries: MutableMap<String, FolderScrollEntry> = LinkedHashMap()

    init {
        initial.forEach { (key, raw) ->
            decode(raw)?.let { entries[key] = it }
        }
    }

    operator fun get(key: String): FolderScrollEntry? = entries[key]

    fun put(key: String, layout: String, index: Int, offset: Int, anchorMediaId: Long?) {
        entries[key] = FolderScrollEntry(layout, index, offset, anchorMediaId)
    }

    fun snapshot(): Map<String, List<Any>> = entries.mapValues { (_, entry) -> encode(entry) }

    companion object {
        private const val NO_ANCHOR = Long.MIN_VALUE

        val Saver: Saver<FolderScrollMemory, Map<String, List<Any>>> = Saver(
            save = { it.snapshot() },
            restore = { FolderScrollMemory(it) },
        )

        private fun encode(entry: FolderScrollEntry): List<Any> = listOf(entry.layout, entry.index, entry.offset, entry.anchorMediaId ?: NO_ANCHOR)

        private fun decode(raw: List<Any>): FolderScrollEntry? {
            val layout = raw.getOrNull(0) as? String ?: return null
            val index = raw.getOrNull(1) as? Int ?: return null
            val offset = raw.getOrNull(2) as? Int ?: return null
            val anchor = (raw.getOrNull(3) as? Long)?.takeIf { it != NO_ANCHOR }
            return FolderScrollEntry(layout, index, offset, anchor)
        }
    }
}
