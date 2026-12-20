/*
[INPUT]: 依赖 Compose foundation（layout、lazy、verticalScroll、background/clip）、animation（AnimatedContent、AnimatedVisibility、togetherWith）、Material3（Scaffold、Text）、activity-result、activity.compose（AppNavigationBackHandler）、ui.focus、semantics、lifecycle-runtime-compose、android.content.pm.PackageManager；依赖 pluralStringResource/stringResource 与 R.string/R.plurals 导入页资源；依赖同包 ImportViewModel/ImportUiState/ImportProgress/ImportNotice/MediaPermissions/ImportComponents/ImportSearchBar/ImportSearchResults/importedFolderStatus/normalizeImportedFolderPaths/importNoticeId/importNoticeTone；依赖 ui.findActivity、ui.theme（appDesignPalette、AppTextStyles、Motion、OneFrameTheme、AppRadii、AppSpacing、Spacing、AppIcons、AppLayout、AppSize）、ui.player（markAppInitiatedExternalIntent/launchAppInitiatedExternalActivity）、util.AppLog、ui.notice（LocalAppNoticeController、AppNotice、AppNoticeAction）、ui.components（AppTopBar、AppPrimaryButton、AppSecondaryButton、AppTextButton、AppIconButton、AppIconButtonOptions、AppBottomSheet、AppStatusBanner、AppStatusBannerOptions、AppStatusBannerTone、AppLinearProgress、AppSpinner、BreadcrumbBar、SectionHeader、EmptyState、DelayedLoadingIndicator、rememberInitialScreenFocusRequester、initialFocusGroup、requestFocusBestEffort、moveFocusOrClear）；依赖 domain.MediaFolderTree、FolderTreeSearchPolicy、ImportSummary、ScreenLayoutPolicy、MediaScanProgress、MediaScanStage
[OUTPUT]: 导出 ImportRoute 与纯规则 importBackAction/ImportBackAction、PermissionRequestOutcome 与 permissionRequestOutcome、PermissionSnapshot 与 encodePermissionSnapshot/decodePermissionSnapshot；文件内私有 AppInitiatedRequestMultiplePermissionsContract、PermissionContent、ImportContent、SelectedFoldersSheetContent、importErrorMessageText 与 scanProgressText；导入结果格式化委托同包 ImportMessages
[POS]: ui/importflow 的导入页面主体。ImportRoute 处理媒体权限、限制访问横幅与空态入口，系统返回经 AppNavigationBackHandler 与 importBackAction 优先关闭搜索；全部瞬时结果与权限无变化提示经 LocalAppNoticeController 投递全局提示通道；权限永久拒绝与扫描/导入失败使用 AppStatusBanner 语义档（Error），权限软拒绝与受限访问使用 Warning 档；已选文件夹清单使用可下滑关闭的 AppBottomSheet，逐行展示相对根路径并可移除；底栏仅在已选时出现（Motion.Enter/Exit），单行展示摘要并提供管理入口、主按钮或导入进度 + 取消；无目录树导入等待态展示进度与取消；扫描中顶栏显示带扫描描述的 AppSpinner，空态与扫描失败时由空态主操作或失败条重试提供刷新；搜索输入使用 W0 AppSearchField 并保留一次性自动聚焦接线；顶栏图标按钮统一使用 AppIconButton 并带必填说明；权限页、加载态、空态与列表 contentPadding 消费 safeDrawing 内边距且全屏状态可滚动；文件尾经 OneFrameTheme 组合真实 PermissionContent 与 ImportContent，附权限引导/加载/扫描失败/无媒体/导入进行中/无目录树导入进行中/已选清单弹层页面级 @Preview。 页面级预览经 OneFrameTheme(appearance = AppAppearance()) 组合主题。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.importflow

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.FolderTreeSearchPolicy
import com.liyifan.oneframe.domain.ImportFolderTreeNode
import com.liyifan.oneframe.domain.ImportSummary
import com.liyifan.oneframe.domain.ImportedFolderStatus
import com.liyifan.oneframe.domain.MediaFolderTree
import com.liyifan.oneframe.domain.MediaScanProgress
import com.liyifan.oneframe.domain.MediaScanStage
import com.liyifan.oneframe.domain.ScreenLayoutPolicy
import com.liyifan.oneframe.ui.components.AppBottomSheet
import com.liyifan.oneframe.ui.components.AppIconButton
import com.liyifan.oneframe.ui.components.AppIconButtonOptions
import com.liyifan.oneframe.ui.components.AppLinearProgress
import com.liyifan.oneframe.ui.components.AppNavigationBackHandler
import com.liyifan.oneframe.ui.components.AppPrimaryButton
import com.liyifan.oneframe.ui.components.AppSecondaryButton
import com.liyifan.oneframe.ui.components.AppSpinner
import com.liyifan.oneframe.ui.components.AppStatusBanner
import com.liyifan.oneframe.ui.components.AppStatusBannerOptions
import com.liyifan.oneframe.ui.components.AppStatusBannerTone
import com.liyifan.oneframe.ui.components.AppTextButton
import com.liyifan.oneframe.ui.components.AppTopBar
import com.liyifan.oneframe.ui.components.BreadcrumbBar
import com.liyifan.oneframe.ui.components.DelayedLoadingIndicator
import com.liyifan.oneframe.ui.components.EmptyState
import com.liyifan.oneframe.ui.components.SectionHeader
import com.liyifan.oneframe.ui.components.initialFocusGroup
import com.liyifan.oneframe.ui.components.moveFocusOrClear
import com.liyifan.oneframe.ui.components.rememberInitialScreenFocusRequester
import com.liyifan.oneframe.ui.components.rememberTelevisionOrKeyboardInput
import com.liyifan.oneframe.ui.components.requestFocusBestEffort
import com.liyifan.oneframe.ui.findActivity
import com.liyifan.oneframe.ui.notice.AppNotice
import com.liyifan.oneframe.ui.notice.AppNoticeAction
import com.liyifan.oneframe.ui.notice.LocalAppNoticeController
import com.liyifan.oneframe.ui.player.launchAppInitiatedExternalActivity
import com.liyifan.oneframe.ui.player.markAppInitiatedExternalIntent
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppLayout
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSize
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.launch

private const val IMPORT_PERMISSION_NO_CHANGE_NOTICE_ID = "import-permission-no-change"

@Composable
fun ImportRoute(
    viewModel: ImportViewModel,
    onBack: () -> Unit,
    onImported: (ImportSummary, List<String>) -> Unit,
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val noticeController = LocalAppNoticeController.current
    var hasPermission by remember { mutableStateOf(MediaPermissions.hasPermission(context)) }
    var limitedAccess by remember { mutableStateOf(MediaPermissions.hasLimitedAccess(context)) }
    val permanentlyDenied by viewModel.permanentlyDenied.collectAsStateWithLifecycle()
    var deniedOnce by rememberSaveable { mutableStateOf(false) }
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    var searchAutoFocus by rememberSaveable { mutableStateOf(false) }
    var lastPermissionRequestSnapshotRaw by rememberSaveable { mutableStateOf<String?>(null) }
    val permissionSettingsAction = stringResource(R.string.import_go_to_settings)

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = AppInitiatedRequestMultiplePermissionsContract,
    ) {
        val current = readPermissionSnapshot(context)
        val previous = decodePermissionSnapshot(lastPermissionRequestSnapshotRaw)
        lastPermissionRequestSnapshotRaw = null
        hasPermission = current.granted
        limitedAccess = current.limited
        val permanent = !current.granted &&
            context.findActivity()?.let { activity ->
                MediaPermissions.requiredPermissions().none { permission ->
                    ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
                }
            } ?: false
        when (
            permissionRequestOutcome(
                previousGranted = previous?.granted ?: false,
                previousLimited = previous?.limited ?: false,
                previousPermissionStates = previous?.permissionStates ?: emptyList(),
                currentGranted = current.granted,
                currentLimited = current.limited,
                currentPermissionStates = current.permissionStates,
                permanentlyDenied = permanent,
            )
        ) {
            PermissionRequestOutcome.RESCAN -> {
                deniedOnce = false
                viewModel.setPermanentlyDenied(false)
                // 部分授权（limitedAccess 仍为 true）时权限快照可能完全不变，统一强制重扫以纳入本次新授权的媒体。
                viewModel.loadCandidates(force = true)
            }
            PermissionRequestOutcome.NO_CHANGE -> {
                deniedOnce = false
                viewModel.setPermanentlyDenied(false)
                noticeController.post(
                    AppNotice.resource(
                        id = IMPORT_PERMISSION_NO_CHANGE_NOTICE_ID,
                        resId = R.string.import_permission_no_change_message,
                        action = AppNoticeAction(label = permissionSettingsAction) {
                            context.openAppSettings()
                        },
                    ),
                )
            }
            PermissionRequestOutcome.DENIED -> {
                deniedOnce = true
            }
            PermissionRequestOutcome.PERMANENTLY_DENIED -> {
                deniedOnce = true
                viewModel.setPermanentlyDenied(true)
            }
        }
    }

    LifecycleResumeEffect(Unit) {
        val granted = MediaPermissions.hasPermission(context)
        val limited = MediaPermissions.hasLimitedAccess(context)
        val permissionChanged = granted != hasPermission || limited != limitedAccess
        hasPermission = granted
        limitedAccess = limited
        if (granted) {
            deniedOnce = false
            if (permanentlyDenied) {
                viewModel.setPermanentlyDenied(false)
            }
            if (permissionChanged) {
                viewModel.loadCandidates(force = true)
            }
        } else if (!permanentlyDenied && deniedOnce) {
            val activity = context.findActivity()
            if (activity != null &&
                MediaPermissions.requiredPermissions().none { permission ->
                    ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
                }
            ) {
                viewModel.setPermanentlyDenied(true)
            }
        }
        onPauseOrDispose { }
    }

    val permissionLevel = when {
        hasPermission && !limitedAccess -> 2
        hasPermission -> 1
        else -> 0
    }
    LaunchedEffect(permissionLevel) {
        if (hasPermission) {
            viewModel.loadCandidates()
        }
    }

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

    val currentOnImported by rememberUpdatedState(onImported)
    LaunchedEffect(uiState.completedImportResult) {
        val completion = uiState.completedImportResult ?: return@LaunchedEffect
        currentOnImported(completion.summary, completion.sourcePaths)
        viewModel.consumeCompletedImportResult()
    }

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
                searchExpanded = false
                searchAutoFocus = false
            }
            ImportBackAction.NAVIGATE_UP -> viewModel.navigateUp()
            ImportBackAction.LEAVE -> onBack()
        }
    }
    val enterDirectory: (String) -> Unit = { path ->
        viewModel.enterDirectory(path)
        searchExpanded = false
        searchAutoFocus = false
    }

    val requestMediaPermissions = {
        lastPermissionRequestSnapshotRaw = encodePermissionSnapshot(readPermissionSnapshot(context))
        val launched = launchAppInitiatedExternalActivity {
            permissionLauncher.launch(MediaPermissions.requiredPermissions())
        }
        if (!launched) {
            lastPermissionRequestSnapshotRaw = null
            AppLog.w(TAG, "启动媒体权限请求失败")
        }
    }
    if (!hasPermission) {
        PermissionContent(
            permanentlyDenied = permanentlyDenied,
            deniedOnce = deniedOnce,
            onBack = onBack,
            onRequestPermission = requestMediaPermissions,
            onOpenSettings = { context.openAppSettings() },
        )
    } else {
        ImportContent(
            uiState = uiState,
            limitedAccess = limitedAccess,
            searchExpanded = searchExpanded,
            searchAutoFocus = searchAutoFocus,
            onBack = onBack,
            onNavigateUp = { if (!viewModel.navigateUp()) onBack() },
            onRefresh = { viewModel.loadCandidates(force = true) },
            onCancelScan = viewModel::cancelScan,
            onCancelImport = viewModel::cancelImport,
            onOpenSettings = { context.openAppSettings() },
            onRequestMoreAccess = requestMediaPermissions,
            onOpenSearch = {
                searchExpanded = true
                searchAutoFocus = true
            },
            onCloseSearch = {
                viewModel.clearSearch()
                searchExpanded = false
                searchAutoFocus = false
            },
            onSearchAutoFocusHandled = { searchAutoFocus = false },
            onSearchQueryChange = viewModel::setSearchQuery,
            onClearSearch = viewModel::clearSearch,
            onSubmitSearch = viewModel::showSearchResults,
            onEnterDirectory = enterDirectory,
            onToggleSelection = viewModel::toggleSelection,
            onImportClick = viewModel::importSelected,
        )
    }
}

private const val TAG = "ImportScreen"

/** 媒体权限系统弹窗 Intent 叠加 NO_USER_ACTION，配合 launchAppInitiatedExternalActivity 避免误暂停后台播放。 */
private object AppInitiatedRequestMultiplePermissionsContract :
    ActivityResultContract<Array<String>, Map<String, Boolean>>() {
    private val delegate = ActivityResultContracts.RequestMultiplePermissions()

    override fun createIntent(context: Context, input: Array<String>): Intent = markAppInitiatedExternalIntent(delegate.createIntent(context, input))

    override fun parseResult(resultCode: Int, intent: Intent?): Map<String, Boolean> = delegate.parseResult(resultCode, intent)

    override fun getSynchronousResult(
        context: Context,
        input: Array<String>,
    ): ActivityResultContract.SynchronousResult<Map<String, Boolean>>? = delegate.getSynchronousResult(context, input)
}

private fun Context.openAppSettings() {
    val intent = markAppInitiatedExternalIntent(
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null),
        ),
    )
    val launched = launchAppInitiatedExternalActivity(suppressPause = false) { startActivity(intent) }
    if (!launched) AppLog.w(TAG, "打开应用设置页失败")
}

private data class PermissionActions(
    val onBack: () -> Unit,
    val onRequestPermission: () -> Unit,
    val onOpenSettings: () -> Unit,
)

@Composable
private fun PermissionContent(
    permanentlyDenied: Boolean,
    deniedOnce: Boolean,
    onBack: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val palette = appDesignPalette
    val initialFocusRequester = rememberInitialScreenFocusRequester(
        isReady = true,
        key = "permission",
    )
    val pageTitle = stringResource(R.string.import_title)
    Scaffold(
        modifier = Modifier
            .semantics { paneTitle = pageTitle },
        containerColor = palette.bg,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            AppTopBar(title = pageTitle, onBack = onBack)
        },
    ) { padding ->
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
                    bottom = padding.calculateBottomPadding(),
                )
                .padding(bottom = AppLayout.screenBottom),
            contentAlignment = Alignment.Center,
        ) {
            PermissionEmptyState(
                permanentlyDenied = permanentlyDenied,
                deniedOnce = deniedOnce,
                initialFocusRequester = initialFocusRequester,
                actions = PermissionActions(
                    onBack = onBack,
                    onRequestPermission = onRequestPermission,
                    onOpenSettings = onOpenSettings,
                ),
            )
        }
    }
}

@Composable
private fun PermissionEmptyState(
    permanentlyDenied: Boolean,
    deniedOnce: Boolean,
    initialFocusRequester: FocusRequester,
    actions: PermissionActions,
) {
    EmptyState(
        icon = if (permanentlyDenied) AppIcons.ErrorOutline else AppIcons.Lock,
        title = stringResource(R.string.import_permission_title),
        description = stringResource(R.string.import_permission_description),
        modifier = Modifier.widthIn(max = AppLayout.singleColumnMaxWidth),
        action = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (permanentlyDenied) {
                    PermissionStatusBanner(
                        message = stringResource(R.string.import_permission_denied_message),
                        tone = AppStatusBannerTone.Error,
                    )
                    Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
                    AppPrimaryButton(
                        text = stringResource(R.string.import_open_system_settings),
                        onClick = actions.onOpenSettings,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(initialFocusRequester),
                    )
                } else {
                    if (deniedOnce) {
                        PermissionStatusBanner(
                            message = stringResource(R.string.import_permission_denied_soft_message),
                            tone = AppStatusBannerTone.Warning,
                        )
                        Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
                    }
                    AppPrimaryButton(
                        text = stringResource(R.string.import_allow_media_access),
                        onClick = actions.onRequestPermission,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(initialFocusRequester),
                    )
                }
                Spacer(Modifier.height(AppSpacing.sectionHeaderGap))
                AppSecondaryButton(
                    text = stringResource(R.string.import_permission_skip),
                    onClick = actions.onBack,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    )
}

@Composable
private fun PermissionStatusBanner(
    message: String,
    tone: AppStatusBannerTone,
) {
    AppStatusBanner(
        title = stringResource(R.string.import_permission_needed_title),
        modifier = Modifier
            .fillMaxWidth()
            .importStatusLiveRegion(),
        options = AppStatusBannerOptions(
            message = message,
            tone = tone,
        ),
    )
}

@Composable
private fun scanProgressText(progress: MediaScanProgress): String {
    val resId = when (progress.stage) {
        MediaScanStage.VIDEO -> R.plurals.import_scanning_video_progress
        MediaScanStage.AUDIO -> R.plurals.import_scanning_audio_progress
    }
    return pluralStringResource(resId, progress.scannedCount, progress.scannedCount)
}

@OptIn(ExperimentalComposeUiApi::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun ImportContent(
    uiState: ImportUiState,
    limitedAccess: Boolean,
    searchExpanded: Boolean,
    searchAutoFocus: Boolean,
    onSearchAutoFocusHandled: () -> Unit,
    onBack: () -> Unit,
    onNavigateUp: () -> Unit,
    onRefresh: () -> Unit,
    onCancelScan: () -> Unit,
    onCancelImport: () -> Unit,
    onOpenSettings: () -> Unit,
    onRequestMoreAccess: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onSubmitSearch: () -> Unit,
    onEnterDirectory: (String) -> Unit,
    onToggleSelection: (String) -> Unit,
    onImportClick: () -> Unit,
) {
    val palette = appDesignPalette
    val root = uiState.root
    val scanProgress = uiState.scanProgress
    val importProgress = uiState.importProgress
    val hasMedia = root != null && root.recursiveMediaCount > 0
    val searchActive = uiState.isSearchResultsShown
    val selectedPaths = remember(uiState.selectedPaths) {
        MediaFolderTree.normalizeSelection(uiState.selectedPaths)
    }
    val folderCount = uiState.selectedFolderCount
    val errorMessage = uiState.errorMessage
    val errorMessageText = if (errorMessage == null) {
        null
    } else {
        importErrorMessageText(errorMessage)
    }
    val normalizedImportedPaths = remember(uiState.importedSourcePaths) {
        normalizeImportedFolderPaths(uiState.importedSourcePaths)
    }
    val importedStatusForPath: (String) -> ImportedFolderStatus = { path ->
        importedFolderStatus(path, normalizedImportedPaths)
    }
    val rootName = stringResource(R.string.home_internal_storage)
    val folderPathSeparator = stringResource(R.string.import_folder_path_separator)
    val televisionOrKeyboardInput = rememberTelevisionOrKeyboardInput()
    val importingWithoutTree = !uiState.isLoading && uiState.isImporting && root == null
    val importProgressLabel = when {
        !uiState.isImporting -> null
        importProgress != null -> stringResource(
            R.string.import_importing_progress_format,
            importProgress.completedFolders,
            importProgress.totalFolders,
        )
        else -> stringResource(R.string.import_importing)
    }
    val initialFocusKey: String? = when {
        uiState.isLoading -> "loading-cancel"
        importingWithoutTree -> null
        root == null && uiState.errorMessage != null -> "error"
        root == null && uiState.scanCancelled -> "cancelled"
        root == null || !hasMedia -> "empty"
        searchExpanded || searchActive -> null
        else -> "content:${uiState.currentPath}"
    }
    var rootHasFocus by remember { mutableStateOf(false) }
    val initialFocusRequester = rememberInitialScreenFocusRequester(
        isReady = initialFocusKey != null,
        key = initialFocusKey,
    )
    val currentRootHasFocus by rememberUpdatedState(rootHasFocus)
    val currentInitialFocusRequester by rememberUpdatedState(initialFocusRequester)
    val currentTelevisionOrKeyboardInput by rememberUpdatedState(televisionOrKeyboardInput)
    val focusManager = LocalFocusManager.current
    val resumeFocusScope = rememberCoroutineScope()
    val contentListState = rememberLazyListState()
    var previousScrollPath by rememberSaveable { mutableStateOf(uiState.currentPath) }
    LaunchedEffect(uiState.currentPath) {
        if (!shouldResetImportScroll(previousScrollPath, uiState.currentPath)) return@LaunchedEffect
        previousScrollPath = uiState.currentPath
        contentListState.scrollToItem(0)
    }
    LifecycleResumeEffect(initialFocusKey) {
        if (currentTelevisionOrKeyboardInput && initialFocusKey != null && !currentRootHasFocus) {
            resumeFocusScope.launch {
                withFrameNanos { }
                if (!currentRootHasFocus) {
                    if (!currentInitialFocusRequester.requestFocusBestEffort()) {
                        focusManager.moveFocusOrClear()
                    }
                }
            }
        }
        onPauseOrDispose { }
    }
    val selectedFolderEntries = remember(root, selectedPaths, rootName, folderPathSeparator) {
        val tree = root
        if (tree == null) {
            emptyList()
        } else {
            selectedPaths.mapNotNull { path ->
                MediaFolderTree.findNode(tree, path)?.let { node ->
                    SelectedFolderEntry(
                        path = path,
                        relativePath = selectedFolderRelativeLabel(rootName, path, folderPathSeparator),
                    )
                }
            }
        }
    }
    var showSelectedFoldersSheet by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(selectedFolderEntries.isEmpty()) {
        if (selectedFolderEntries.isEmpty()) showSelectedFoldersSheet = false
    }
    val searchButtonFocusRequester = remember { FocusRequester() }
    val importButtonFocusRequester = remember { FocusRequester() }
    val selectionsButtonFocusRequester = remember { FocusRequester() }
    var wasSearchExpanded by remember { mutableStateOf(false) }
    LaunchedEffect(searchExpanded) {
        if (televisionOrKeyboardInput && wasSearchExpanded && !searchExpanded && hasMedia) {
            if (!searchButtonFocusRequester.requestFocusBestEffort()) {
                focusManager.moveFocusOrClear()
            }
        }
        wasSearchExpanded = searchExpanded
    }
    var wasSheetOpen by remember { mutableStateOf(false) }
    LaunchedEffect(showSelectedFoldersSheet) {
        if (televisionOrKeyboardInput && wasSheetOpen && !showSelectedFoldersSheet) {
            if (!selectionsButtonFocusRequester.requestFocusBestEffort()) {
                focusManager.moveFocusOrClear()
            }
        }
        wasSheetOpen = showSelectedFoldersSheet
    }
    val enterTransition = rememberImportEnterTransition()
    val exitTransition = rememberImportExitTransition()
    val importTitle = stringResource(R.string.import_title)
    val showBottomBar = shouldShowImportBottomBar(
        hasMedia = hasMedia,
        folderCount = folderCount,
        isLoading = uiState.isLoading,
    )
    val showRefreshAction = shouldShowImportTopBarRefresh(
        hasMedia = hasMedia,
        isLoading = uiState.isLoading,
        isImporting = uiState.isImporting,
        scanFailed = errorMessage is ImportError.ScanFailed,
    )

    Scaffold(
        modifier = Modifier
            .semantics { paneTitle = importTitle }
            .onFocusChanged { rootHasFocus = it.hasFocus },
        containerColor = palette.bg,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            AppTopBar(
                title = importTitle,
                onBack = {
                    if (uiState.currentPath.isEmpty()) onBack() else onNavigateUp()
                },
                backContentDescription = if (uiState.currentPath.isEmpty()) {
                    stringResource(R.string.import_back_to_library)
                } else {
                    stringResource(R.string.import_back_to_parent)
                },
                actions = {
                    if (hasMedia) {
                        AppIconButton(
                            icon = if (searchExpanded) AppIcons.Close else AppIcons.Search,
                            hint = if (searchExpanded) {
                                stringResource(R.string.import_close_search)
                            } else {
                                stringResource(R.string.import_search_folders)
                            },
                            onClick = { if (searchExpanded) onCloseSearch() else onOpenSearch() },
                            modifier = Modifier.focusRequester(searchButtonFocusRequester),
                            options = AppIconButtonOptions(
                                selected = searchExpanded,
                                iconSize = AppIconSize.nav,
                            ),
                        )
                    }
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
                                color = palette.textSecondary,
                            )
                        }
                    } else if (showRefreshAction) {
                        val refreshEnabled = !uiState.isImporting
                        AppIconButton(
                            icon = AppIcons.Refresh,
                            hint = stringResource(R.string.import_rescan),
                            onClick = onRefresh,
                            options = AppIconButtonOptions(
                                enabled = refreshEnabled,
                                iconSize = AppIconSize.nav,
                            ),
                        )
                    }
                },
            )
        },
        bottomBar = {
            AnimatedVisibility(
                visible = showBottomBar,
                enter = enterTransition,
                exit = exitTransition,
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
                        ImportBottomBar(
                            state = ImportBottomBarState(
                                folderCount = folderCount,
                                mediaCount = uiState.selectedMediaCount,
                                totalSizeBytes = uiState.selectedTotalSizeBytes,
                                isImporting = uiState.isImporting,
                                importProgress = importProgress,
                                errorMessage = if (errorMessage is ImportError.ImportFailed) {
                                    errorMessageText
                                } else {
                                    null
                                },
                            ),
                            actions = ImportBottomBarActions(
                                onImportClick = onImportClick,
                                onCancelImport = onCancelImport,
                                onShowSelections = { showSelectedFoldersSheet = true },
                                importButtonModifier = Modifier.focusRequester(importButtonFocusRequester),
                                selectionsButtonModifier = Modifier.focusRequester(selectionsButtonFocusRequester),
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        val layoutDirection = LocalLayoutDirection.current
        val safeStart = padding.calculateStartPadding(layoutDirection)
        val safeEnd = padding.calculateEndPadding(layoutDirection)
        when {
            uiState.isLoading || importingWithoutTree -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        DelayedLoadingIndicator()
                        Spacer(Modifier.height(AppSpacing.blockGap))
                        val loadingLabel = when {
                            importingWithoutTree -> importProgressLabel ?: stringResource(R.string.import_importing)
                            scanProgress != null -> scanProgressText(scanProgress)
                            else -> stringResource(R.string.import_scanning)
                        }
                        Text(
                            text = loadingLabel,
                            style = AppTextStyles.body,
                            color = palette.textSecondary,
                        )
                        if (importingWithoutTree) {
                            Spacer(Modifier.height(AppSpacing.blockGap))
                            AppLinearProgress(
                                fraction = importProgressFraction(
                                    completedFolders = importProgress?.completedFolders ?: 0,
                                    totalFolders = importProgress?.totalFolders ?: 0,
                                ),
                                contentDescription = loadingLabel,
                                modifier = Modifier
                                    .widthIn(max = AppLayout.singleColumnMaxWidth)
                                    .padding(horizontal = AppSpacing.screenHorizontal),
                            )
                            Spacer(Modifier.height(AppSpacing.blockGap))
                            AppSecondaryButton(
                                text = stringResource(R.string.import_cancel_import),
                                onClick = onCancelImport,
                            )
                        }
                        if (uiState.isLoading) {
                            Spacer(Modifier.height(AppSpacing.blockGap))
                            AppSecondaryButton(
                                text = stringResource(R.string.import_cancel_scan),
                                onClick = onCancelScan,
                                modifier = Modifier.focusRequester(initialFocusRequester),
                            )
                        }
                    }
                }
            }

            root == null && uiState.errorMessage != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .consumeWindowInsets(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(
                            start = safeStart,
                            end = safeEnd,
                            top = padding.calculateTopPadding(),
                            bottom = padding.calculateBottomPadding(),
                        )
                        .padding(bottom = AppLayout.screenBottom),
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyState(
                        icon = AppIcons.ErrorOutline,
                        title = stringResource(R.string.import_scan_failed_title),
                        description = errorMessageText.orEmpty(),
                        action = {
                            AppPrimaryButton(
                                text = stringResource(R.string.import_retry),
                                onClick = onRefresh,
                                modifier = Modifier.focusRequester(initialFocusRequester),
                            )
                        },
                    )
                }
            }

            root == null && uiState.scanCancelled -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .consumeWindowInsets(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(
                            start = safeStart,
                            end = safeEnd,
                            top = padding.calculateTopPadding(),
                            bottom = padding.calculateBottomPadding(),
                        )
                        .padding(bottom = AppLayout.screenBottom),
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyState(
                        icon = AppIcons.Info,
                        title = stringResource(R.string.import_scan_cancelled_title),
                        description = stringResource(R.string.import_scan_cancelled_description),
                        action = {
                            AppPrimaryButton(
                                text = stringResource(R.string.import_rescan),
                                onClick = onRefresh,
                                modifier = Modifier.focusRequester(initialFocusRequester),
                            )
                        },
                    )
                }
            }

            root == null || !hasMedia -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .consumeWindowInsets(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(
                            start = safeStart,
                            end = safeEnd,
                            top = padding.calculateTopPadding(),
                            bottom = padding.calculateBottomPadding(),
                        )
                        .padding(bottom = AppLayout.screenBottom),
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyState(
                        icon = if (limitedAccess) AppIcons.WarningAmber else AppIcons.FolderOpen,
                        title = stringResource(R.string.import_no_media_title),
                        description = stringResource(
                            if (limitedAccess) {
                                R.string.import_no_media_limited_description
                            } else {
                                R.string.import_no_media_description
                            },
                        ),
                        action = {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                if (limitedAccess) {
                                    AppPrimaryButton(
                                        text = stringResource(R.string.import_select_more_videos),
                                        onClick = onRequestMoreAccess,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(initialFocusRequester),
                                    )
                                    Spacer(Modifier.height(AppSpacing.tightGap))
                                    AppTextButton(
                                        onClick = onOpenSettings,
                                        modifier = Modifier.heightIn(min = AppSize.TouchTarget),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.import_go_to_settings),
                                            color = palette.accent,
                                        )
                                    }
                                } else {
                                    AppPrimaryButton(
                                        text = stringResource(R.string.import_rescan),
                                        onClick = onRefresh,
                                        modifier = Modifier.focusRequester(initialFocusRequester),
                                    )
                                }
                            }
                        },
                    )
                }
            }

            else -> {
                val currentNode = uiState.currentNode ?: root
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = padding.calculateTopPadding())
                        .consumeWindowInsets(padding),
                ) {
                    if (errorMessage is ImportError.ScanFailed) {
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
                                onClick = onRefresh,
                                modifier = Modifier.heightIn(min = AppComponentTokens.TouchTarget),
                            ) {
                                Text(
                                    text = stringResource(R.string.import_retry),
                                    style = AppTextStyles.label,
                                    color = palette.accent,
                                )
                            }
                        }
                    }
                    AnimatedVisibility(
                        visible = searchExpanded || searchActive,
                        enter = enterTransition,
                        exit = exitTransition,
                    ) {
                        ImportSearchInput(
                            query = uiState.searchQuery,
                            onQueryChange = onSearchQueryChange,
                            onSubmitSearch = onSubmitSearch,
                            enabled = !uiState.isImporting,
                            autoFocus = searchAutoFocus,
                            onAutoFocusHandled = onSearchAutoFocusHandled,
                            modifier = Modifier.padding(start = safeStart, end = safeEnd),
                        )
                    }
                    AnimatedContent(
                        targetState = searchActive,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        transitionSpec = { enterTransition togetherWith exitTransition },
                        label = "import-content",
                    ) { showSearch ->
                        if (showSearch) {
                            val searchRows = remember(root, uiState.searchQuery) {
                                FolderTreeSearchPolicy.visibleRows(root, uiState.searchQuery)
                            }
                            FolderSearchResults(
                                rows = searchRows,
                                rootLabel = rootName,
                                selectedPaths = selectedPaths,
                                importedSourcePaths = uiState.importedSourcePaths,
                                limitedAccess = limitedAccess,
                                onOpenSettings = onOpenSettings,
                                onRequestMoreAccess = onRequestMoreAccess,
                                onEnterDirectory = onEnterDirectory,
                                onToggleSelection = onToggleSelection,
                                onClearSearch = onClearSearch,
                                enabled = !uiState.isImporting,
                                bottomInset = padding.calculateBottomPadding(),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(start = safeStart, end = safeEnd),
                            )
                        } else {
                            BoxWithConstraints(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.TopCenter,
                            ) {
                                val maxContentWidth = ScreenLayoutPolicy.contentMaxWidthDp(maxWidth.value)
                                LazyColumn(
                                    state = contentListState,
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
                                            if (initialFocusKey?.startsWith("content") == true) {
                                                Modifier.initialFocusGroup(initialFocusRequester)
                                            } else {
                                                Modifier
                                            },
                                        ),
                                    contentPadding = PaddingValues(
                                        start = safeStart + AppLayout.groupedInset,
                                        end = safeEnd + AppLayout.groupedInset,
                                        top = AppSpacing.screenTop,
                                        bottom = AppLayout.screenBottom + padding.calculateBottomPadding(),
                                    ),
                                ) {
                                    var hasPrecedingSection = false
                                    fun sectionTopSpacing(): Modifier = if (hasPrecedingSection) Modifier.padding(top = AppSpacing.cardGap) else Modifier

                                    if (limitedAccess) {
                                        item(key = "limited-banner") {
                                            LimitedAccessBanner(
                                                onOpenSettings = onOpenSettings,
                                                onRequestMoreAccess = onRequestMoreAccess,
                                                modifier = Modifier.padding(horizontal = AppLayout.rowContentInset),
                                            )
                                        }
                                        hasPrecedingSection = true
                                    }
                                    if (uiState.currentPath.isNotEmpty()) {
                                        val topSpacing = sectionTopSpacing()
                                        item(key = "breadcrumb") {
                                            BreadcrumbBar(
                                                crumbs = MediaFolderTree.breadcrumbs(
                                                    path = uiState.currentPath,
                                                    rootLabel = rootName,
                                                ),
                                                onNavigate = onEnterDirectory,
                                                modifier = topSpacing,
                                            )
                                        }
                                        hasPrecedingSection = true
                                    }
                                    val currentFolderSpacing = sectionTopSpacing()
                                    item(key = "current-folder") {
                                        CurrentFolderCard(
                                            node = currentNode,
                                            currentPath = uiState.currentPath,
                                            selectedPaths = selectedPaths,
                                            onToggleSelection = { onToggleSelection(uiState.currentPath) },
                                            importedStatus = importedStatusForPath(uiState.currentPath),
                                            modifier = currentFolderSpacing
                                                .animateItem(
                                                    fadeInSpec = Motion.Enter.spec,
                                                    fadeOutSpec = Motion.Exit.spec,
                                                )
                                                .padding(horizontal = AppLayout.rowContentInset),
                                            enabled = !uiState.isImporting,
                                        )
                                    }
                                    hasPrecedingSection = true
                                    if (currentNode.children.isNotEmpty()) {
                                        val headerSpacing = sectionTopSpacing()
                                        item(key = "children-header") {
                                            SectionHeader(
                                                title = stringResource(R.string.import_subfolders_title),
                                                meta = pluralStringResource(
                                                    R.plurals.import_subfolders_meta_format,
                                                    currentNode.children.size,
                                                    currentNode.children.size,
                                                ),
                                                modifier = headerSpacing.padding(horizontal = AppLayout.rowContentInset),
                                            )
                                        }
                                        itemsIndexed(
                                            items = currentNode.children,
                                            key = { _, child -> "dir:" + child.path },
                                            contentType = { _, _ -> "folder-row" },
                                        ) { index, child ->
                                            GroupedRowContainer(
                                                isFirst = index == 0,
                                                isLast = index == currentNode.children.lastIndex,
                                                modifier = Modifier.animateItem(
                                                    fadeInSpec = Motion.Enter.spec,
                                                    fadeOutSpec = Motion.Exit.spec,
                                                ),
                                            ) {
                                                FolderNodeRow(
                                                    node = child,
                                                    selected = child.path in selectedPaths,
                                                    coveredByAncestor = MediaFolderTree.isCoveredBySelectedAncestor(
                                                        child.path,
                                                        selectedPaths,
                                                    ),
                                                    onEnter = { onEnterDirectory(child.path) },
                                                    onToggleSelection = { onToggleSelection(child.path) },
                                                    importedStatus = importedStatusForPath(child.path),
                                                    enabled = !uiState.isImporting,
                                                )
                                            }
                                        }
                                        hasPrecedingSection = true
                                    }
                                    if (currentNode.directMedia.isNotEmpty()) {
                                        val headerSpacing = sectionTopSpacing()
                                        item(key = "media-header") {
                                            SectionHeader(
                                                title = stringResource(R.string.import_direct_media_title),
                                                meta = pluralStringResource(
                                                    R.plurals.import_section_media_meta_format,
                                                    currentNode.directMedia.size,
                                                    currentNode.directMedia.size,
                                                ),
                                                modifier = headerSpacing.padding(horizontal = AppLayout.rowContentInset),
                                            )
                                        }
                                        itemsIndexed(
                                            items = currentNode.directMedia,
                                            key = { _, media -> "media:" + media.uri },
                                            contentType = { _, _ -> "media-row" },
                                        ) { index, media ->
                                            GroupedRowContainer(
                                                isFirst = index == 0,
                                                isLast = index == currentNode.directMedia.lastIndex,
                                                modifier = Modifier.animateItem(
                                                    fadeInSpec = Motion.Enter.spec,
                                                    fadeOutSpec = Motion.Exit.spec,
                                                ),
                                            ) {
                                                DirectMediaRow(candidate = media)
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
    if (showSelectedFoldersSheet) {
        AppBottomSheet(
            onDismissRequest = { showSelectedFoldersSheet = false },
        ) {
            SelectedFoldersSheetContent(
                entries = selectedFolderEntries,
                enabled = !uiState.isImporting,
                onRemove = { path -> onToggleSelection(path) },
                onClose = { showSelectedFoldersSheet = false },
            )
        }
    }
}

@Composable
private fun SelectedFoldersSheetContent(
    entries: List<SelectedFolderEntry>,
    enabled: Boolean,
    onRemove: (String) -> Unit,
    onClose: () -> Unit,
) {
    val palette = appDesignPalette
    Text(
        text = pluralStringResource(
            R.plurals.import_selected_folders_dialog_title,
            entries.size,
            entries.size,
        ),
        style = AppTextStyles.title,
        color = palette.textPrimary,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(AppSpacing.blockGap))
    entries.forEachIndexed { index, entry ->
        SelectedFolderSheetRow(
            entry = entry,
            enabled = enabled,
            onRemove = onRemove,
        )
        if (index < entries.lastIndex) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(AppComponentTokens.HairlineWidth)
                    .background(palette.borderHairline),
            )
        }
    }
    Spacer(Modifier.height(AppSpacing.blockGap))
    AppTextButton(
        onClick = onClose,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AppSize.TouchTarget),
    ) {
        Text(
            text = stringResource(R.string.import_close),
            style = AppTextStyles.label,
            color = palette.accent,
        )
    }
}

@Composable
private fun SelectedFolderSheetRow(
    entry: SelectedFolderEntry,
    enabled: Boolean,
    onRemove: (String) -> Unit,
) {
    val palette = appDesignPalette
    val removeDescription = stringResource(
        R.string.import_selected_folder_remove_description,
        entry.relativePath,
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.s8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = entry.relativePath,
            style = AppTextStyles.item,
            color = palette.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        AppTextButton(
            onClick = { onRemove(entry.path) },
            enabled = enabled,
            modifier = Modifier
                .heightIn(min = AppSize.TouchTarget)
                .semantics { contentDescription = removeDescription },
        ) {
            Text(
                text = stringResource(R.string.import_selected_folder_remove),
                style = AppTextStyles.label,
                color = if (enabled) palette.accent else palette.textTertiary,
            )
        }
    }
}

/** 仅当当前路径相对记住的路径实际变化时把导入列表滚到首项；配置重建保留 LazyListState 位置。 */
internal fun shouldResetImportScroll(previousPath: String, currentPath: String): Boolean = previousPath != currentPath

/** 导入页系统返回动作：搜索态（展开或仍有搜索词）先关闭搜索，搜索未展开才返回上一级目录。 */
internal enum class ImportBackAction {
    CLOSE_SEARCH,
    NAVIGATE_UP,
    LEAVE,
}

internal fun importBackAction(
    searchExpanded: Boolean,
    searchQuery: String,
    currentPath: String,
): ImportBackAction = when {
    searchExpanded || searchQuery.isNotBlank() -> ImportBackAction.CLOSE_SEARCH
    currentPath.isNotEmpty() -> ImportBackAction.NAVIGATE_UP
    else -> ImportBackAction.LEAVE
}

/** 权限申请前后的授权快照：总授权、受限访问与各必需权限授权状态。 */
internal data class PermissionSnapshot(
    val granted: Boolean,
    val limited: Boolean,
    val permissionStates: List<Boolean>,
)

/** 把权限快照编码为可经 rememberSaveable 保存的短字符串：前两位为 granted/limited，后续按位记录各权限状态。 */
internal fun encodePermissionSnapshot(snapshot: PermissionSnapshot): String = buildString {
    append(if (snapshot.granted) '1' else '0')
    append(if (snapshot.limited) '1' else '0')
    if (snapshot.permissionStates.isNotEmpty()) {
        append('|')
        append(snapshot.permissionStates.joinToString(",") { state -> if (state) "1" else "0" })
    }
}

/** 解码权限快照字符串；空值或格式非法返回 null，供权限回调安全回退。 */
internal fun decodePermissionSnapshot(raw: String?): PermissionSnapshot? {
    val value = raw ?: return null
    val parts = value.split('|', limit = 2)
    val flags = parts[0]
    if (flags.length != 2 || flags.any { it != '0' && it != '1' }) return null
    val states = if (parts.size == 2 && parts[1].isNotEmpty()) {
        val tokens = parts[1].split(',')
        if (tokens.any { it != "0" && it != "1" }) return null
        tokens.map { token -> token == "1" }
    } else {
        emptyList()
    }
    return PermissionSnapshot(
        granted = flags[0] == '1',
        limited = flags[1] == '1',
        permissionStates = states,
    )
}

private fun readPermissionSnapshot(context: Context): PermissionSnapshot {
    val states = MediaPermissions.requiredPermissions().map { permission ->
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    }
    return PermissionSnapshot(
        granted = MediaPermissions.hasPermission(context),
        limited = MediaPermissions.hasLimitedAccess(context),
        permissionStates = states,
    )
}

internal enum class PermissionRequestOutcome {
    RESCAN,
    NO_CHANGE,
    DENIED,
    PERMANENTLY_DENIED,
}

/**
 * 权限申请结果判定：拒绝时按永久拒绝标记区分；授权状态下只要当前或此前处于受限访问就一律重扫
 * （Android 14 部分授权再次选择更多视频时布尔快照可能完全不变），否则仅快照实际变化才重扫，
 * 真正无权限变化且非受限访问返回 NO_CHANGE 供页面提示可选择更多视频或去设置。
 */
internal fun permissionRequestOutcome(
    previousGranted: Boolean,
    previousLimited: Boolean,
    previousPermissionStates: List<Boolean>,
    currentGranted: Boolean,
    currentLimited: Boolean,
    currentPermissionStates: List<Boolean>,
    permanentlyDenied: Boolean,
): PermissionRequestOutcome = when {
    !currentGranted -> if (permanentlyDenied) {
        PermissionRequestOutcome.PERMANENTLY_DENIED
    } else {
        PermissionRequestOutcome.DENIED
    }
    currentLimited ||
        previousLimited ||
        currentGranted != previousGranted ||
        currentLimited != previousLimited ||
        currentPermissionStates != previousPermissionStates -> PermissionRequestOutcome.RESCAN
    else -> PermissionRequestOutcome.NO_CHANGE
}

private data class SelectedFolderEntry(
    val path: String,
    val relativePath: String,
)

@Composable
private fun importErrorMessageText(error: ImportError): String = when (error) {
    is ImportError.ScanFailed -> stringResource(R.string.import_error_scan_failed_format)
    is ImportError.ImportFailed -> stringResource(R.string.import_error_import_failed_format)
}

@Composable
private fun ImportContentPreview(
    uiState: ImportUiState,
    fontScale: Float = 1f,
) {
    OneFrameTheme(appearance = AppAppearance(), fontScale = fontScale) {
        ImportContent(
            uiState = uiState,
            limitedAccess = false,
            searchExpanded = false,
            searchAutoFocus = false,
            onSearchAutoFocusHandled = {},
            onBack = {},
            onNavigateUp = {},
            onRefresh = {},
            onCancelScan = {},
            onCancelImport = {},
            onOpenSettings = {},
            onRequestMoreAccess = {},
            onOpenSearch = {},
            onCloseSearch = {},
            onSearchQueryChange = {},
            onClearSearch = {},
            onSubmitSearch = {},
            onEnterDirectory = {},
            onToggleSelection = {},
            onImportClick = {},
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun ImportScreenPermissionPreview() {
    OneFrameTheme(appearance = AppAppearance()) {
        PermissionContent(
            permanentlyDenied = false,
            deniedOnce = false,
            onBack = {},
            onRequestPermission = {},
            onOpenSettings = {},
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun ImportScreenLoadingPreview() {
    ImportContentPreview(ImportUiState(isLoading = true))
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun ImportScreenErrorPreview() {
    ImportContentPreview(
        ImportUiState(
            root = null,
            errorMessage = ImportError.ScanFailed(detail = null),
        ),
    )
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun ImportScreenEmptyPreview() {
    ImportContentPreview(
        ImportUiState(
            root = ImportFolderTreeNode(
                path = "",
                name = "Internal storage",
                directMedia = emptyList(),
                children = emptyList(),
                recursiveMediaCount = 0,
            ),
        ),
    )
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun ImportScreenImportingPreview() {
    ImportContentPreview(
        ImportUiState(
            root = ImportFolderTreeNode(
                path = "",
                name = "Internal storage",
                directMedia = emptyList(),
                children = listOf(
                    ImportFolderTreeNode(
                        path = "Movies",
                        name = "Movies",
                        directMedia = emptyList(),
                        children = emptyList(),
                        recursiveMediaCount = 12,
                    ),
                ),
                recursiveMediaCount = 12,
            ),
            selectedPaths = setOf("Movies"),
            isImporting = true,
            importProgress = ImportProgress(completedFolders = 2, totalFolders = 5),
        ),
    )
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun ImportScreenImportingWithoutTreePreview() {
    ImportContentPreview(
        ImportUiState(
            isImporting = true,
            importProgress = ImportProgress(completedFolders = 1, totalFolders = 4),
        ),
    )
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun ImportScreenSelectedFoldersSheetPreview() {
    OneFrameTheme(appearance = AppAppearance()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Spacing.s24)
                .clip(
                    RoundedCornerShape(
                        topStart = AppRadii.sheet,
                        topEnd = AppRadii.sheet,
                    ),
                )
                .background(appDesignPalette.surface)
                .padding(
                    start = AppSpacing.sheetHorizontal,
                    end = AppSpacing.sheetHorizontal,
                    bottom = AppSpacing.sheetBottom,
                ),
        ) {
            Column {
                SelectedFoldersSheetContent(
                    entries = listOf(
                        SelectedFolderEntry(path = "Movies", relativePath = "Movies"),
                        SelectedFolderEntry(path = "Music/Live", relativePath = "Music / Live"),
                    ),
                    enabled = true,
                    onRemove = {},
                    onClose = {},
                )
            }
        }
    }
}
