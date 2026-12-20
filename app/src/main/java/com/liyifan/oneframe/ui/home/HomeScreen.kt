/*
[INPUT]: 依赖 Compose foundation（WindowInsets、布局、LazyVerticalGrid、Scaffold）、Material3.Scaffold、lifecycle-runtime-compose、ui.platform.LocalContext/LocalResources、ui.res.stringResource/pluralStringResource 与 R.string/R.plurals 首页资源；依赖同包 HomeViewModel、HomeUiState、HomeMessage、HomeComponents、HomeRails、HomeDialogs、NetworkMediaDialog；依赖 ui.navigation.RootTab、ui.notice（AppNotice、AppNoticeAction、AppNoticeBus）、ui.player（ExternalMediaHandoff、ExternalMediaRequest、launchAppInitiatedExternalActivity、markAppInitiatedExternalIntent）、ui.components（AppTopBar、AppIconButton、AppButton、SectionHeader、HomeSkeletonPlaceholder、EmptyState、rememberInitialScreenFocusRequester、initialFocusGroup、rememberFocusReturnOnDismiss、rememberTelevisionDevice、rememberTelevisionOrKeyboardInput、requestFocusVerified、shouldStartInitialScreenFocus）、ui.theme（AppIcons、AppSpacing、OneFrameTheme、appDesignPalette）、domain
[OUTPUT]: 导出 HomeRoute 与 internal HomeScreen（scanProgress 扫描进度、folderDialogFallbackFocusRequester 参数）与 internal resolveImportedTargetFolder 纯规则；HomeRoute 接收 onOpenTab 经 RootTab 切换一级页签、onOpenNetworkMedia 导航到播放页与 importResultSourcePaths 用于「打开」导入结果
[POS]: ui/home 的首页入口与骨架。HomeRoute 收集状态并连接文件夹整理弹窗（移除文件夹经 AppConfirmSheet 确认并挂 rememberFocusReturnOnDismiss 归还触发焦点，合并确认媒体数汇总 FolderSummary.mediaCount 以包含隐藏条目，旋转后触发 requester 丢失时回退到顶栏导入按钮持久锚点）、网络媒体底部弹层（关闭归还触发按钮焦点，onPlay 回传完整 NetworkMediaEntry 经 playbackFor 保留保存标题/媒体类型并仅缺失回退推导）与全局提示通道；导入结果保留 sourcePaths（含空字符串内部存储根路径）直至 uiState Ready 包含目标文件夹后消费展示，并经 AppNotice.plain 附「打开」动作直达目录，目标解析经 resolveImportedTargetFolder 纯规则；扫描、重命名与文件夹操作消息消费后经 AppNoticeBus 投递全局提示，文件夹撤销消息按 undoFolderId 附「撤销」动作调用 undoRemovedFolder(folderId)，缺权限消息附「去设置」动作并经 markAppInitiatedExternalIntent 与 launchAppInitiatedExternalActivity(suppressPause = false) 打开系统设置（单向启动不抑制后台暂停），清空最近播放先经 AppConfirmSheet 破坏性确认弹层确认再调用 viewModel.clearRecentlyPlayed 并经撤销仓库提示兜底；HomeRoute 在 RESUMED 期间监听后台导入任务终态并以一次性全局提示提示完成或失败；HomeRoute 将 rescanState.scanProgress 透传为 HomeScreen 的 scanProgress 并仅传给正在扫描的文件夹卡；HomeScreen 以 BoxWithConstraints 读取窗口宽度计算列数（按内容约束宽度与 LocalDensity.current.fontScale 经 ScreenLayoutPolicy.gridColumns 计算，大字号降列），顶栏固定搜索、导入文件夹与网络媒体三个 AppIconButton（默认 textSecondary，导入与网络媒体按钮分别挂各自持久焦点 requester），不绘制底栏与侧栏（一级页签导航由 ui/navigation/RootTabShell 统一承接，历史/收藏入口经 onOpenTab 切换 RootTab），宽屏（≥840dp）Hero 经 shouldUseWideHeroLayout 限制到 AppLayout.bannerMaxWidth 并按 16:9 比例显示居中；加载态经 HomeSkeletonPlaceholder 传入按 ScreenLayoutPolicy.gridColumns 计算的列数，占位卡片与 FolderTile 同构避免加载完成跳动；弹窗待处理对象按文件夹 id 与路径经 rememberSaveable 保存并在关闭后归还触发控件焦点；更多操作菜单关闭后焦点归还触发按钮，Scaffold 显式 contentWindowInsets = WindowInsets.safeDrawing 避让显示开孔，bg 底色，内容列表通过 contentPadding 消费 Scaffold 内边距可滚到系统栏后（RootTabShell 已消费 start 安全区），支持 Loading/Error/Ready 三态、错误重试（AppButton Primary 与 EmptyState 默认中性图标样式）、错误态与空态容器可滚动，底部/IME 安全区由 Scaffold safeDrawing 内边距单次提供（不叠加 imePadding）、grid contentType、paneTitle 与单一加载骨架 liveRegion（外层不重复播报），首页按状态 key 变化（loading/error/empty/区块）请求初始焦点（按 HomeLibraryPolicy.visibleSections 首个可见区块定位，首焦 LaunchedEffect 仅以 isReady/key 为键并经 rememberUpdatedState 读取输入模式，以 onFocusChanged 实际焦点状态判定并按需重试、失败 moveFocus(Next) 回退，仅聚焦成功才写入 lastRequestedKey 使失败后同 key 仍可补焦且成功后同一 key 只请求一次，LifecycleResume 以状态 key 注册并经 rememberUpdatedState 读取输入模式、返回不覆盖焦点记忆且页面无焦点时回落请求初始焦点），空态提供导入与播放网络媒体入口；文件夹分组数大于 1 时在对应分组前渲染 FolderGroupHeader（行尾 ghost 合并按钮）。 页面级预览经 OneFrameTheme(appearance = AppAppearance()) 组合主题。

[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
*/

package com.liyifan.oneframe.ui.home

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.FolderAliasPolicy
import com.liyifan.oneframe.domain.HomeLibraryPolicy
import com.liyifan.oneframe.domain.HomeSection
import com.liyifan.oneframe.domain.ImportedFolderOrganizationPolicy
import com.liyifan.oneframe.domain.MediaFolderTree
import com.liyifan.oneframe.domain.MediaScanProgress
import com.liyifan.oneframe.domain.ScreenLayoutPolicy
import com.liyifan.oneframe.ui.components.AppButton
import com.liyifan.oneframe.ui.components.AppButtonVariant
import com.liyifan.oneframe.ui.components.AppConfirmSheet
import com.liyifan.oneframe.ui.components.AppConfirmSheetOptions
import com.liyifan.oneframe.ui.components.AppConfirmSheetTexts
import com.liyifan.oneframe.ui.components.AppIconButton
import com.liyifan.oneframe.ui.components.AppTopBar
import com.liyifan.oneframe.ui.components.EmptyState
import com.liyifan.oneframe.ui.components.HomeSkeletonPlaceholder
import com.liyifan.oneframe.ui.components.SectionHeader
import com.liyifan.oneframe.ui.components.initialFocusGroup
import com.liyifan.oneframe.ui.components.rememberFocusReturnOnDismiss
import com.liyifan.oneframe.ui.components.rememberTelevisionDevice
import com.liyifan.oneframe.ui.components.rememberTelevisionOrKeyboardInput
import com.liyifan.oneframe.ui.components.requestFocusVerified
import com.liyifan.oneframe.ui.components.shouldStartInitialScreenFocus
import com.liyifan.oneframe.ui.importflow.formatImportNotice
import com.liyifan.oneframe.ui.importflow.importTaskStateNotice
import com.liyifan.oneframe.ui.navigation.RootTab
import com.liyifan.oneframe.ui.notice.AppNotice
import com.liyifan.oneframe.ui.notice.AppNoticeAction
import com.liyifan.oneframe.ui.notice.AppNoticeBus
import com.liyifan.oneframe.ui.player.ExternalMediaHandoff
import com.liyifan.oneframe.ui.player.ExternalMediaRequest
import com.liyifan.oneframe.ui.player.launchAppInitiatedExternalActivity
import com.liyifan.oneframe.ui.player.markAppInitiatedExternalIntent
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.appDesignPalette
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

@Composable
fun HomeRoute(
    viewModel: HomeViewModel,
    importResultMessage: String?,
    importResultSourcePaths: List<String> = emptyList(),
    onImportResultMessageShown: () -> Unit,
    onImportClick: () -> Unit,
    onSearchClick: () -> Unit,
    onOpenTab: (RootTab) -> Unit,
    onFolderClick: (folderId: Long, path: String) -> Unit,
    onPlayItem: (Long) -> Unit,
    onOpenNetworkMedia: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val rescanState by viewModel.rescanState.collectAsStateWithLifecycle()
    val renamingFolderId by viewModel.renamingFolderId.collectAsStateWithLifecycle()
    var pendingDeleteId by rememberSaveable { mutableStateOf<Long?>(null) }
    var pendingRenameId by rememberSaveable { mutableStateOf<Long?>(null) }
    var pendingExpandId by rememberSaveable { mutableStateOf<Long?>(null) }
    var pendingMergePath by rememberSaveable { mutableStateOf<String?>(null) }
    var showNetworkMediaDialog by rememberSaveable { mutableStateOf(false) }
    var pendingClearRecent by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val resources = LocalResources.current
    val importNoticeScope = rememberCoroutineScope()
    val latestUiState by rememberUpdatedState(uiState)
    val rootFolderLabel = stringResource(R.string.home_internal_storage)
    val unnamedFolderFallback = stringResource(R.string.settings_stats_unnamed_folder)
    val networkMediaTriggerRequester = remember { FocusRequester() }
    val folderDialogFallbackFocusRequester = remember { FocusRequester() }
    val noticeCounter = remember { AtomicLong() }
    val nextNoticeId: (String) -> String = { prefix -> "$prefix-${noticeCounter.incrementAndGet()}" }
    var folderDialogTriggerRequester by remember { mutableStateOf<FocusRequester?>(null) }
    rememberFocusReturnOnDismiss(
        visible = showNetworkMediaDialog,
        restoreRequester = networkMediaTriggerRequester,
    )
    LifecycleResumeEffect(viewModel, context) {
        val job = importNoticeScope.launch {
            viewModel.importTaskState.collect { state ->
                val notice = importTaskStateNotice(state) ?: return@collect
                if (!viewModel.consumeImportTaskState(state)) return@collect
                val text = formatImportNotice(context, notice)
                viewModel.showHomeMessage(HomeMessage(rawText = text))
            }
        }
        onPauseOrDispose { job.cancel() }
    }

    val importOpenLabel = stringResource(R.string.home_import_result_open_action)
    val readyFolders = (uiState as? HomeUiState.Ready)?.folders
    LaunchedEffect(importResultMessage, importResultSourcePaths, readyFolders, importOpenLabel) {
        val message = importResultMessage ?: return@LaunchedEffect
        val ready = latestUiState as? HomeUiState.Ready ?: return@LaunchedEffect
        val targetFolder = resolveImportedTargetFolder(
            readyFolders = ready.folders,
            sourcePaths = importResultSourcePaths,
        )?.folder
        if (importResultSourcePaths.isNotEmpty() && targetFolder == null) {
            return@LaunchedEffect
        }
        onImportResultMessageShown()
        val action = targetFolder?.let { folder ->
            AppNoticeAction(label = importOpenLabel) { onFolderClick(folder.id, "") }
        }
        AppNoticeBus.post(
            AppNotice.plain(
                id = nextNoticeId("home-import-result"),
                text = message,
                action = action,
            ),
        )
    }

    val undoLabel = stringResource(R.string.home_undo)
    val settingsActionLabel = stringResource(R.string.home_rescan_permission_settings_action)
    LaunchedEffect(rescanState.message, context, undoLabel, settingsActionLabel) {
        val message = rescanState.message ?: return@LaunchedEffect
        val text = message.resolveText(context)
        val action = when {
            message.undoable -> message.undoFolderId?.let { folderId ->
                AppNoticeAction(label = undoLabel) { viewModel.undoRemovedFolder(folderId) }
            }
            message.openSettingsAction -> AppNoticeAction(label = settingsActionLabel) {
                context.openAppSettings()
            }
            else -> null
        }
        viewModel.consumeRescanMessage()
        AppNoticeBus.post(
            AppNotice.plain(
                id = nextNoticeId("home-message"),
                text = text,
                action = action,
            ),
        )
    }

    HomeScreen(
        uiState = uiState,
        scanningFolderId = rescanState.scanningFolderId,
        scanProgress = rescanState.scanProgress,
        onImportClick = onImportClick,
        onSearchClick = onSearchClick,
        onOpenTab = onOpenTab,
        onFolderClick = onFolderClick,
        onPlayItem = onPlayItem,
        onRescanFolderRequest = { viewModel.rescanFolder(it) },
        onCancelRescan = viewModel::cancelRescan,
        onExpandFolderRequest = { pendingExpandId = it.folder.id },
        onMergeGroupRequest = { pendingMergePath = it },
        onRenameFolderRequest = { pendingRenameId = it.folder.id },
        onDeleteFolderRequest = { pendingDeleteId = it.folder.id },
        onClearRecentRequest = { pendingClearRecent = true },
        onNetworkMediaClick = { showNetworkMediaDialog = true },
        onRetryLoad = viewModel::retryLoad,
        networkMediaTriggerRequester = networkMediaTriggerRequester,
        folderDialogFallbackFocusRequester = folderDialogFallbackFocusRequester,
        onFolderDialogTrigger = { requester -> folderDialogTriggerRequester = requester },
    )

    if (pendingClearRecent) {
        AppConfirmSheet(
            texts = AppConfirmSheetTexts(
                title = stringResource(R.string.home_clear_recent_dialog_title),
                message = stringResource(R.string.home_clear_recent_dialog_message),
                confirmText = stringResource(R.string.home_clear_confirm),
                dismissText = stringResource(R.string.home_cancel),
            ),
            onConfirm = {
                pendingClearRecent = false
                viewModel.clearRecentlyPlayed()
            },
            onDismiss = { pendingClearRecent = false },
            options = AppConfirmSheetOptions(destructive = true),
        )
    }

    NetworkMediaDialog(
        visible = showNetworkMediaDialog,
        onPlay = { entry ->
            val playback = NetworkMediaHistoryPolicy.playbackFor(
                entry,
                fallbackTitle = resources.getString(R.string.media_fallback_network),
            )
            ExternalMediaHandoff.set(
                ExternalMediaRequest(
                    uri = playback.url,
                    title = playback.title,
                    mediaType = playback.mediaType,
                ),
            )
            onOpenNetworkMedia()
        },
        onDismiss = { showNetworkMediaDialog = false },
    )

    val readyFolderSummaries = readyFolders.orEmpty()
    val pendingDelete = pendingDeleteId?.let { id ->
        readyFolderSummaries.firstOrNull { summary -> summary.folder.id == id }
    }
    val pendingRename = pendingRenameId?.let { id ->
        readyFolderSummaries.firstOrNull { summary -> summary.folder.id == id }
    }
    val pendingExpand = pendingExpandId?.let { id ->
        readyFolderSummaries.firstOrNull { summary -> summary.folder.id == id }
    }
    rememberFocusReturnOnDismiss(
        visible = pendingDelete != null,
        restoreRequester = folderDialogTriggerRequester ?: folderDialogFallbackFocusRequester,
    )
    pendingDelete?.let { summary ->
        DeleteFolderDialog(
            summary = summary,
            onConfirm = {
                viewModel.deleteFolder(summary.folder.id)
                pendingDeleteId = null
            },
            onDismiss = { pendingDeleteId = null },
        )
    }

    pendingRename?.let { summary ->
        RenameFolderDialog(
            summary = summary,
            busy = renamingFolderId == summary.folder.id,
            onConfirm = { newName, onResult ->
                viewModel.renameFolder(summary.folder.id, newName, onResult)
            },
            onDismiss = { pendingRenameId = null },
            returnFocusRequester = folderDialogTriggerRequester ?: folderDialogFallbackFocusRequester,
        )
    }

    pendingExpand?.let { summary ->
        val displayName = if (MediaFolderTree.normalizePath(summary.folder.sourcePath).isEmpty()) {
            rootFolderLabel
        } else {
            FolderAliasPolicy.displayName(
                summary.folder.name,
                summary.folder.sourcePath,
                unnamedFolderFallback,
            )
        }
        FolderOrganizeConfirmDialog(
            title = stringResource(R.string.home_expand_confirm_title),
            message = stringResource(R.string.home_expand_confirm_message, displayName),
            confirmLabel = stringResource(R.string.home_expand_confirm_action),
            onConfirm = {
                viewModel.expandFolderIntoChildren(summary.folder.id)
                pendingExpandId = null
            },
            onDismiss = { pendingExpandId = null },
            returnFocusRequester = folderDialogTriggerRequester ?: folderDialogFallbackFocusRequester,
        )
    }

    pendingMergePath?.let { parentPath ->
        val readyState = uiState as? HomeUiState.Ready
        val group = readyState?.folderGroups?.firstOrNull { it.parentPath == parentPath }
        val folders = group?.folders ?: readyState?.folders
            ?.filter { ImportedFolderOrganizationPolicy.parentGroupKey(it.folder.sourcePath) == parentPath }
            .orEmpty()
        if (folders.isNotEmpty()) {
            val targetName = group?.title
                ?: ImportedFolderOrganizationPolicy.mergeTargetName(parentPath, rootFolderLabel)
            val mediaCount = folders.sumOf { it.mediaCount }
            FolderOrganizeConfirmDialog(
                title = stringResource(R.string.home_merge_confirm_title, targetName),
                message = pluralStringResource(
                    R.plurals.home_merge_confirm_message,
                    folders.size,
                    folders.size,
                    mediaCount,
                    targetName,
                ),
                confirmLabel = stringResource(R.string.home_merge_confirm_action),
                onConfirm = {
                    viewModel.mergeFoldersIntoParent(parentPath)
                    pendingMergePath = null
                },
                onDismiss = { pendingMergePath = null },
                returnFocusRequester = folderDialogTriggerRequester ?: folderDialogFallbackFocusRequester,
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun HomeScreen(
    uiState: HomeUiState,
    scanningFolderId: Long?,
    scanProgress: MediaScanProgress? = null,
    onImportClick: () -> Unit,
    onSearchClick: () -> Unit,
    onOpenTab: (RootTab) -> Unit,
    onFolderClick: (folderId: Long, path: String) -> Unit,
    onPlayItem: (Long) -> Unit,
    onRescanFolderRequest: (Long) -> Unit,
    onCancelRescan: () -> Unit,
    onExpandFolderRequest: (FolderSummary) -> Unit,
    onMergeGroupRequest: (String) -> Unit,
    onRenameFolderRequest: (FolderSummary) -> Unit,
    onDeleteFolderRequest: (FolderSummary) -> Unit,
    onClearRecentRequest: () -> Unit,
    onNetworkMediaClick: () -> Unit,
    onRetryLoad: () -> Unit = {},
    networkMediaTriggerRequester: FocusRequester? = null,
    folderDialogFallbackFocusRequester: FocusRequester? = null,
    onFolderDialogTrigger: (FocusRequester) -> Unit = {},
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val widthDp = maxWidth.value
        val isLandscape = maxWidth > maxHeight
        val wideHero = shouldUseWideHeroLayout(widthDp)
        val televisionDevice = rememberTelevisionDevice()
        val readyState = uiState as? HomeUiState.Ready
        val readySections = readyState?.let { state ->
            HomeLibraryPolicy.visibleSections(
                hasContinueCard = state.continueCard != null,
                recentlyPlayedCount = state.recentlyPlayed.size,
                favoriteCount = state.favorites.size,
                folderCount = state.folders.size,
            )
        }
        val firstVisibleSection = readySections?.firstOrNull()
        val initialFocusKey = when {
            uiState is HomeUiState.Error -> "error"
            readyState == null -> "loading"
            firstVisibleSection == null -> "empty"
            else -> when (firstVisibleSection) {
                HomeSection.CONTINUE_HERO -> "hero"
                HomeSection.RECENTLY_PLAYED -> "recent"
                HomeSection.FAVORITES -> "favorites"
                HomeSection.FOLDERS -> "folders"
            }
        }
        var rootHasFocus by remember { mutableStateOf(false) }
        val initialFocusRequester = rememberFirstEntryFocusRequester(
            isReady = readyState != null || uiState is HomeUiState.Error,
            key = initialFocusKey,
            hasFocus = { rootHasFocus },
        )
        val currentRootHasFocus by rememberUpdatedState(rootHasFocus)
        val currentInitialFocusRequester by rememberUpdatedState(initialFocusRequester)
        val televisionOrKeyboardInput = rememberTelevisionOrKeyboardInput()
        val currentTelevisionOrKeyboardInput by rememberUpdatedState(televisionOrKeyboardInput)
        val resumeFocusScope = rememberCoroutineScope()
        val resumeFocusManager = LocalFocusManager.current
        LifecycleResumeEffect(initialFocusKey) {
            if (currentTelevisionOrKeyboardInput && !currentRootHasFocus) {
                resumeFocusScope.launch {
                    withFrameNanos { }
                    if (!currentRootHasFocus) {
                        currentInitialFocusRequester.requestFocusVerified(
                            focusManager = resumeFocusManager,
                            hasFocus = { currentRootHasFocus },
                            tag = "HomeResumeFocus",
                        )
                    }
                }
            }
            onPauseOrDispose { }
        }
        val homeTitle = stringResource(R.string.home_title)
        val importModifier = if (folderDialogFallbackFocusRequester != null) {
            Modifier.focusRequester(folderDialogFallbackFocusRequester)
        } else {
            Modifier
        }
        val networkModifier = if (networkMediaTriggerRequester != null) {
            Modifier.focusRequester(networkMediaTriggerRequester)
        } else {
            Modifier
        }

        Scaffold(
            modifier = Modifier
                .semantics { paneTitle = homeTitle }
                .onFocusChanged { rootHasFocus = it.hasFocus },
            containerColor = appDesignPalette.bg,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                AppTopBar(
                    title = stringResource(R.string.home_title),
                    actions = {
                        AppIconButton(
                            icon = AppIcons.Search,
                            hint = stringResource(R.string.home_search_media),
                            onClick = onSearchClick,
                        )
                        AppIconButton(
                            icon = AppIcons.Add,
                            hint = stringResource(R.string.home_import_folder),
                            onClick = onImportClick,
                            modifier = importModifier,
                        )
                        AppIconButton(
                            icon = AppIcons.Link,
                            hint = stringResource(R.string.home_network_media),
                            onClick = onNetworkMediaClick,
                            modifier = networkModifier,
                        )
                    },
                )
            },
        ) { padding ->
            Row(modifier = Modifier.fillMaxSize()) {
                val layoutDirection = LocalLayoutDirection.current
                val safeStart = padding.calculateStartPadding(layoutDirection)
                val safeEnd = padding.calculateEndPadding(layoutDirection)
                val contentStart = safeStart
                val contentInsets = PaddingValues(
                    start = contentStart,
                    end = safeEnd,
                    top = padding.calculateTopPadding(),
                    bottom = padding.calculateBottomPadding(),
                )
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                    val contentWidthDp = maxWidth.value
                    when (val state = uiState) {
                        HomeUiState.Loading -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(contentInsets),
                            ) {
                                HomeSkeletonPlaceholder(
                                    modifier = Modifier.fillMaxSize(),
                                    columns = ScreenLayoutPolicy.gridColumns(
                                        contentWidthDp,
                                        if (televisionDevice) 280f else 180f,
                                        fontScale = LocalDensity.current.fontScale,
                                    ),
                                )
                            }
                        }

                        HomeUiState.Error -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(contentInsets)
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = AppSpacing.screenHorizontal)
                                    .padding(bottom = AppSpacing.screenBottom),
                                contentAlignment = Alignment.Center,
                            ) {
                                EmptyState(
                                    icon = AppIcons.ErrorOutline,
                                    title = stringResource(R.string.home_load_failed_title),
                                    description = stringResource(R.string.home_load_failed_description),
                                    action = {
                                        AppButton(
                                            text = stringResource(R.string.home_retry),
                                            onClick = onRetryLoad,
                                            variant = AppButtonVariant.Primary,
                                            modifier = Modifier.focusRequester(initialFocusRequester),
                                        )
                                    },
                                )
                            }
                        }

                        is HomeUiState.Ready -> {
                            val sections = readySections.orEmpty()
                            if (sections.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(contentInsets)
                                        .verticalScroll(rememberScrollState())
                                        .padding(bottom = AppSpacing.screenBottom),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    EmptyHome(
                                        onImportClick = onImportClick,
                                        onNetworkMediaClick = onNetworkMediaClick,
                                        actionModifier = Modifier.focusRequester(initialFocusRequester),
                                    )
                                }
                            } else {
                                val homeColumns = ScreenLayoutPolicy.gridColumns(
                                    contentWidthDp,
                                    if (televisionDevice) 280f else 180f,
                                    fontScale = LocalDensity.current.fontScale,
                                )
                                val unnamedFolderFallback = stringResource(R.string.settings_stats_unnamed_folder)
                                val rootFolderName = stringResource(R.string.home_internal_storage)
                                val folderNames = remember(state.folders, unnamedFolderFallback, rootFolderName) {
                                    state.folders.associate { summary ->
                                        summary.folder.id to if (
                                            MediaFolderTree.normalizePath(summary.folder.sourcePath).isEmpty()
                                        ) {
                                            rootFolderName
                                        } else {
                                            FolderAliasPolicy.displayName(
                                                summary.folder.name,
                                                summary.folder.sourcePath,
                                                unnamedFolderFallback,
                                            )
                                        }
                                    }
                                }
                                val firstFolderId = (state.folderGroups.firstOrNull()?.folders ?: state.folders)
                                    .firstOrNull()
                                    ?.folder
                                    ?.id
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(homeColumns),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .focusRestorer(),
                                    contentPadding = PaddingValues(
                                        start = contentStart + AppSpacing.screenHorizontal,
                                        end = safeEnd + AppSpacing.screenHorizontal,
                                        top = AppSpacing.screenTop + padding.calculateTopPadding(),
                                        bottom = AppSpacing.screenBottom + padding.calculateBottomPadding(),
                                    ),
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.cardGap),
                                    verticalArrangement = Arrangement.spacedBy(AppSpacing.cardGap),
                                ) {
                                    sections.forEach { section ->
                                        when (section) {
                                            HomeSection.CONTINUE_HERO -> {
                                                state.continueCard?.let { card ->
                                                    item(
                                                        key = "continue-hero",
                                                        span = { GridItemSpan(maxLineSpan) },
                                                        contentType = "hero",
                                                    ) {
                                                        Box(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            contentAlignment = Alignment.TopCenter,
                                                        ) {
                                                            ContinueHeroCard(
                                                                card = card,
                                                                onPlayItem = onPlayItem,
                                                                isLandscape = isLandscape,
                                                                wideLayout = wideHero,
                                                                onOpenDirectory = {
                                                                    onFolderClick(
                                                                        card.primaryItem.folderId,
                                                                        card.primaryItem.parentPath,
                                                                    )
                                                                },
                                                                primaryActionModifier = if (initialFocusKey == "hero") {
                                                                    Modifier.focusRequester(initialFocusRequester)
                                                                } else {
                                                                    Modifier
                                                                },
                                                            )
                                                        }
                                                    }
                                                }
                                            }

                                            HomeSection.RECENTLY_PLAYED -> {
                                                item(
                                                    key = "recent-rail",
                                                    span = { GridItemSpan(maxLineSpan) },
                                                    contentType = "recent-rail",
                                                ) {
                                                    val rail: @Composable () -> Unit = {
                                                        RecentRail(
                                                            items = state.recentlyPlayed,
                                                            onPlayItem = onPlayItem,
                                                            onHistoryClick = { onOpenTab(RootTab.HISTORY) },
                                                            onClearRequest = onClearRecentRequest,
                                                        )
                                                    }
                                                    if (initialFocusKey == "recent") {
                                                        Box(modifier = Modifier.initialFocusGroup(initialFocusRequester)) {
                                                            rail()
                                                        }
                                                    } else {
                                                        rail()
                                                    }
                                                }
                                            }

                                            HomeSection.FAVORITES -> {
                                                item(
                                                    key = "favorites-rail",
                                                    span = { GridItemSpan(maxLineSpan) },
                                                    contentType = "favorites-rail",
                                                ) {
                                                    val rail: @Composable () -> Unit = {
                                                        FavoritesRail(
                                                            items = state.favorites,
                                                            folderNames = folderNames,
                                                            onPlayItem = onPlayItem,
                                                            onFavoritesClick = { onOpenTab(RootTab.FAVORITES) },
                                                        )
                                                    }
                                                    if (initialFocusKey == "favorites") {
                                                        Box(modifier = Modifier.initialFocusGroup(initialFocusRequester)) {
                                                            rail()
                                                        }
                                                    } else {
                                                        rail()
                                                    }
                                                }
                                            }

                                            HomeSection.FOLDERS -> {
                                                val singleFolder = state.folders.size == 1
                                                item(
                                                    key = "folders-header",
                                                    span = { GridItemSpan(maxLineSpan) },
                                                    contentType = "folders-header",
                                                ) {
                                                    SectionHeader(
                                                        title = stringResource(R.string.home_folders_section_title),
                                                        meta = pluralStringResource(
                                                            R.plurals.home_folders_meta_folders_format,
                                                            state.folders.size,
                                                            state.folders.size,
                                                        ) + stringResource(R.string.home_meta_separator) +
                                                            pluralStringResource(
                                                                R.plurals.home_folders_meta_media_format,
                                                                state.totalMediaCount,
                                                                state.totalMediaCount,
                                                            ),
                                                        modifier = Modifier.padding(top = AppSpacing.controlGap),
                                                    )
                                                }
                                                val groups = if (state.folderGroups.isNotEmpty()) {
                                                    state.folderGroups
                                                } else {
                                                    listOf(
                                                        FolderGroupSummary(
                                                            parentPath = "",
                                                            title = "",
                                                            folders = state.folders,
                                                        ),
                                                    )
                                                }
                                                groups.forEach { group ->
                                                    if (groups.size > 1) {
                                                        item(
                                                            key = "folder-group-${group.parentPath}",
                                                            span = { GridItemSpan(maxLineSpan) },
                                                            contentType = "folder-group-header",
                                                        ) {
                                                            FolderGroupHeader(
                                                                title = group.title,
                                                                folderCount = group.folders.size,
                                                                mergeTargetName = group.title,
                                                                onMergeClick = {
                                                                    onMergeGroupRequest(group.parentPath)
                                                                },
                                                                modifier = Modifier.padding(top = AppSpacing.controlGap),
                                                            )
                                                        }
                                                    }
                                                    items(
                                                        items = group.folders,
                                                        key = { it.folder.id },
                                                        span = {
                                                            GridItemSpan(
                                                                if (singleFolder) maxLineSpan else 1,
                                                            )
                                                        },
                                                        contentType = { "folder-tile" },
                                                    ) { summary ->
                                                        val parentPath =
                                                            ImportedFolderOrganizationPolicy.parentGroupKey(
                                                                summary.folder.sourcePath,
                                                            )
                                                        FolderTile(
                                                            summary = summary,
                                                            wide = singleFolder,
                                                            isScanning = scanningFolderId == summary.folder.id,
                                                            rescanEnabled = scanningFolderId == null,
                                                            scanProgress = if (scanningFolderId == summary.folder.id) {
                                                                scanProgress
                                                            } else {
                                                                null
                                                            },
                                                            onClick = { onFolderClick(summary.folder.id, "") },
                                                            onRescanRequest = {
                                                                onRescanFolderRequest(summary.folder.id)
                                                            },
                                                            onCancelRescan = onCancelRescan,
                                                            onRenameRequest = { onRenameFolderRequest(summary) },
                                                            onDeleteRequest = { onDeleteFolderRequest(summary) },
                                                            onExpandRequest = {
                                                                onExpandFolderRequest(summary)
                                                            },
                                                            onMergeToParentRequest = if (parentPath.isNotEmpty()) {
                                                                { onMergeGroupRequest(parentPath) }
                                                            } else {
                                                                null
                                                            },
                                                            onMenuActionTrigger = onFolderDialogTrigger,
                                                            cardModifier = if (
                                                                initialFocusKey == "folders" &&
                                                                summary.folder.id == firstFolderId
                                                            ) {
                                                                Modifier.focusRequester(initialFocusRequester)
                                                            } else {
                                                                Modifier
                                                            },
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
                }
            }
        }
    }
}

/**
 * 解析导入结果「打开」动作的目标文件夹：归一化来源路径并保留空字符串以匹配内部存储根目录；
 * 来源列表为空时返回 null，非空但未找到目标由调用方等待 Ready 列表更新。
 */
internal fun resolveImportedTargetFolder(
    readyFolders: List<FolderSummary>,
    sourcePaths: List<String>,
): FolderSummary? {
    if (sourcePaths.isEmpty()) return null
    val normalizedKeys = sourcePaths.map { path -> MediaFolderTree.normalizePath(path) }.toSet()
    return readyFolders.firstOrNull { summary ->
        MediaFolderTree.normalizePath(summary.folder.sourcePath) in normalizedKeys
    }
}

private fun Context.openAppSettings() {
    val intent = markAppInitiatedExternalIntent(
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null),
        ),
    )
    launchAppInitiatedExternalActivity(suppressPause = false) { startActivity(intent) }
}

/** 仅在页面首次就绪时请求一次初始焦点；返回页面时保留焦点记忆，不覆盖焦点恢复。 */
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
        val targetKey = key?.toString() ?: return@LaunchedEffect
        if (!shouldStartInitialScreenFocus(isReady, currentEnabled, lastRequestedKey, targetKey)) {
            return@LaunchedEffect
        }
        val focused = requester.requestFocusVerified(
            focusManager = focusManager,
            hasFocus = hasFocus,
            tag = "HomeInitialFocus",
        )
        if (focused) lastRequestedKey = targetKey
    }
    return requester
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun HomeScreenEmptyPreview() {
    OneFrameTheme(appearance = AppAppearance()) {
        HomeScreen(
            uiState = HomeUiState.Ready(
                folders = emptyList(),
                continueCard = null,
                recentlyPlayed = emptyList(),
                favorites = emptyList(),
                totalMediaCount = 0,
            ),
            scanningFolderId = null,
            onImportClick = {},
            onSearchClick = {},
            onOpenTab = {},
            onFolderClick = { _, _ -> },
            onPlayItem = {},
            onRescanFolderRequest = {},
            onCancelRescan = {},
            onExpandFolderRequest = {},
            onMergeGroupRequest = {},
            onRenameFolderRequest = {},
            onDeleteFolderRequest = {},
            onClearRecentRequest = {},
            onNetworkMediaClick = {},
            onRetryLoad = {},
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun HomeScreenErrorPreview() {
    OneFrameTheme(appearance = AppAppearance()) {
        HomeScreen(
            uiState = HomeUiState.Error,
            scanningFolderId = null,
            onImportClick = {},
            onSearchClick = {},
            onOpenTab = {},
            onFolderClick = { _, _ -> },
            onPlayItem = {},
            onRescanFolderRequest = {},
            onCancelRescan = {},
            onExpandFolderRequest = {},
            onMergeGroupRequest = {},
            onRenameFolderRequest = {},
            onDeleteFolderRequest = {},
            onClearRecentRequest = {},
            onNetworkMediaClick = {},
            onRetryLoad = {},
        )
    }
}
