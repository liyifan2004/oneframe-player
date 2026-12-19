/*
[INPUT]: 依赖 Compose Material3.Scaffold、foundation LazyColumn/布局（Box、PaddingValues、WindowInsets.safeDrawing、calculateStart/EndPadding、padding、widthIn）、animation（AnimatedContent 横向推入/返回）、runtime（remember、rememberUpdatedState、rememberSaveable、rememberSaveableStateHolder、mutableIntStateOf、mutableStateMapOf、withFrameNanos、SideEffect、collectAsStateWithLifecycle、LifecycleResumeEffect）、activity-compose AppNavigationBackHandler、ui.focus（focusRestorer、onFocusChanged）、semantics（paneTitle、semantics）、平台上下文与 ui.res.stringResource、android.content.Intent、android.provider.Settings、androidx.core.app.NotificationManagerCompat、kotlinx.coroutines（Dispatchers、withContext、flow.flowOf）、ui.player（PipModeState、launchAppInitiatedExternalActivity、markAppInitiatedExternalIntent）；依赖 ui.home.HomeViewModel 在应用语言切换时通知首页刷新本地化名称；依赖 ui.notice（AppNotice、AppNoticeBus、AppNoticeTone）；依赖同包 LocalAppSettingsRepository、LocalMediaRepository、SettingsScreenState、SettingsActions、SettingsPageFocus、SettingsOverviewPageState、settingsOverviewItems、settingsAppearanceItems、settingsPlaybackItems、settingsGesturesItems、settingsSubtitlesItems、settingsLibraryItems、settingsUpdatesItems、settingsAboutItems、SettingsOverviewSearchEntry、buildSettingsOverviewCategories、rememberSettingsBackupControls、BackupImportConfirmDialog、rememberThumbnailCacheControls、rememberMissingMediaControls、MissingMediaControls、MissingMediaConfirmDialog、rememberSettingsResetControls、SettingsResetControls、SettingsResetConfirmDialog、rememberLibraryStatsState、LibraryStatsUiState、ThumbnailCacheUiState、SettingsBackupOperation、isPlayerOrientationApplicable、rememberUpdateUiState、updateSettingsCardHasFocusableAction、AppIconStyleApply 与 ui.update.LocalUpdateManager、ui.components（AppTopBar、LocalThumbnailStore、rememberAppWindowSize、rememberInitialScreenFocusRequester、rememberFocusReturnOnDismiss、requestFocusVerified、requestFocusBestEffort、moveFocusOrClear、rememberTelevisionDevice、rememberTelevisionOrKeyboardInput）、ui.theme（AppLayout、AppSpacing、MotionDuration、MotionEasing、Spacing、appDesignPalette）、system.AppIconManager 与 domain（AppIconStyle、AppThemeId、ScreenLayoutPolicy、StartupThemePolicy、TagSummary）
[OUTPUT]: 导出 SettingsRoute（含 showBack 是否显示顶栏返回键、onAboutClick、onTagsClick 与 onHiddenClick 回调）可组合函数、applyAppIconStyleOnIo、SettingsPage 枚举与 themeToPersistOnFollowSystemChange、shouldRestoreSettingsOverviewFocus 纯规则
[POS]: ui/settings 的设置页面入口、顶栏与页面切换编排。顶栏返回由 showBack 控制，作为一级页签根页面时隐藏；SettingsRoute 汇聚设置仓库、缩略图仓库、更新管理器、标签摘要数量、隐藏计数、SQL 聚合统计、失效媒体清理、恢复默认设置、备份待确认导入、设置/媒体库备份忙碌态与缓存重试回调，构造 SettingsScreenState 与 SettingsActions 后传入 SettingsScreen；应用图标切换失败经 AppNoticeBus 投递 AppNotice.resource(id = settings-app-icon-apply-failed-$revision, settings_app_icon_apply_failed, AppNoticeTone.DANGER)，页面不自建 Snackbar 宿主；备份导入确认弹层经 rememberFocusReturnOnDismiss 把焦点归还最近一次设置/媒体库导入触发 requester；SettingsScreen 负责应用语言切换后刷新更新通知/通知渠道/桌面挂件/首页本地化再重建 Activity、离线模式单点同步 UpdateManager、应用图标协调器状态与失败回滚、返回焦点恢复、二级页焦点判定与恢复、概览搜索状态、AnimatedContent 横向推入/返回、LazyColumn 内边距与按 page 保存的 rememberLazyListState、页面标题映射，并把状态、动作与焦点目标传给各页面渲染函数；容器底色取 appDesignPalette.bg；本文件外挂失效媒体清理与恢复默认设置两个 AppAlertDialog 确认弹窗，以及备份导入 AppConfirmSheet 确认弹层；全部 Compose 文案经 stringResource 读取。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppIconStyle
import com.liyifan.oneframe.domain.AppThemeId
import com.liyifan.oneframe.domain.ScreenLayoutPolicy
import com.liyifan.oneframe.domain.StartupThemePolicy
import com.liyifan.oneframe.domain.TagSummary
import com.liyifan.oneframe.playback.ensurePlaybackNotificationChannel
import com.liyifan.oneframe.recording.ensureRecordingNotificationChannel
import com.liyifan.oneframe.system.AppIconApplyResult
import com.liyifan.oneframe.system.AppIconManager
import com.liyifan.oneframe.ui.components.AppNavigationBackHandler
import com.liyifan.oneframe.ui.components.AppTopBar
import com.liyifan.oneframe.ui.components.LocalThumbnailStore
import com.liyifan.oneframe.ui.components.moveFocusOrClear
import com.liyifan.oneframe.ui.components.rememberAppWindowSize
import com.liyifan.oneframe.ui.components.rememberFocusReturnOnDismiss
import com.liyifan.oneframe.ui.components.rememberInitialScreenFocusRequester
import com.liyifan.oneframe.ui.components.rememberTelevisionDevice
import com.liyifan.oneframe.ui.components.rememberTelevisionOrKeyboardInput
import com.liyifan.oneframe.ui.components.requestFocusBestEffort
import com.liyifan.oneframe.ui.components.requestFocusVerified
import com.liyifan.oneframe.ui.findActivity
import com.liyifan.oneframe.ui.home.HomeViewModel
import com.liyifan.oneframe.ui.notice.AppNotice
import com.liyifan.oneframe.ui.notice.AppNoticeBus
import com.liyifan.oneframe.ui.notice.AppNoticeTone
import com.liyifan.oneframe.ui.player.PipModeState
import com.liyifan.oneframe.ui.player.launchAppInitiatedExternalActivity
import com.liyifan.oneframe.ui.player.markAppInitiatedExternalIntent
import com.liyifan.oneframe.ui.theme.AppLayout
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.MotionDuration
import com.liyifan.oneframe.ui.theme.MotionEasing
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.update.LocalUpdateManager
import com.liyifan.oneframe.ui.update.rememberUpdateUiState
import com.liyifan.oneframe.ui.update.updateSettingsCardHasFocusableAction
import com.liyifan.oneframe.widget.ContinueWatchingWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.provider.Settings as AndroidSettings

@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    showBack: Boolean = true,
    onAboutClick: () -> Unit = {},
    onTagsClick: () -> Unit = {},
    onHiddenClick: () -> Unit = {},
) {
    val repository = LocalAppSettingsRepository.current
    val mediaRepository = LocalMediaRepository.current
    val updateManager = LocalUpdateManager.current
    val thumbnailStore = LocalThumbnailStore.current
    val context = LocalContext.current
    val settings by repository.settings.collectAsStateWithLifecycle()
    val systemDark = isSystemInDarkTheme()
    val tagSummariesFlow = remember(mediaRepository) {
        mediaRepository?.tags?.observeSummaries() ?: flowOf<List<TagSummary>>(emptyList())
    }
    val tagSummaries by tagSummariesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val tagCount = if (mediaRepository != null) tagSummaries.size else null
    val hiddenCountFlow = remember(mediaRepository) {
        mediaRepository?.observeHiddenCount() ?: flowOf(0)
    }
    val observedHiddenCount by hiddenCountFlow.collectAsStateWithLifecycle(initialValue = 0)
    val hiddenCount = if (mediaRepository != null) observedHiddenCount else null
    var syncedOfflineMode by remember { mutableStateOf(settings.offlineMode) }
    LaunchedEffect(settings.offlineMode) {
        if (settings.offlineMode == syncedOfflineMode) return@LaunchedEffect
        syncedOfflineMode = settings.offlineMode
        updateManager?.setOfflineMode(settings.offlineMode)
    }
    val appIconCoordinator = remember(context, repository) {
        AppIconStyleApply.get(context.applicationContext) { rollbackStyle ->
            repository.setAppIconStyle(rollbackStyle)
        }
    }
    val appIconState by appIconCoordinator.state.collectAsStateWithLifecycle()
    var lastAppliedIconStyle by remember { mutableStateOf(settings.appIconStyle) }
    var appIconApplying by remember { mutableStateOf(false) }
    var handledAppIconFailureRevision by rememberSaveable { mutableStateOf(0L) }
    LaunchedEffect(appIconState.applying) {
        if (appIconState.applying) {
            appIconApplying = true
        } else {
            appIconApplying = false
        }
    }
    LaunchedEffect(settings.appIconStyle, appIconState.appliedStyle) {
        val requested = settings.appIconStyle
        if (appIconState.appliedStyle == requested) {
            lastAppliedIconStyle = requested
        }
    }
    LaunchedEffect(appIconState.failureRevision) {
        val revision = appIconState.failureRevision
        if (revision == 0L || revision == handledAppIconFailureRevision) return@LaunchedEffect
        handledAppIconFailureRevision = revision
        appIconApplying = false
        val rollbackStyle = appIconState.rollbackStyle
        if (rollbackStyle != null) {
            lastAppliedIconStyle = rollbackStyle
            repository.setAppIconStyle(lastAppliedIconStyle)
        }
        AppNoticeBus.post(
            AppNotice.resource(
                id = "settings-app-icon-apply-failed-$revision",
                resId = R.string.settings_app_icon_apply_failed,
                tone = AppNoticeTone.DANGER,
            ),
        )
    }
    LaunchedEffect(settings.appIconStyle) {
        appIconCoordinator.requestApply(settings.appIconStyle)
    }
    val backupControls = rememberSettingsBackupControls(
        repository = repository,
        mediaRepository = mediaRepository,
    )
    val thumbnailCacheControls = rememberThumbnailCacheControls(
        thumbnailStore = thumbnailStore,
    )
    val libraryStatsState = rememberLibraryStatsState(mediaRepository = mediaRepository)
    val missingMediaControls = rememberMissingMediaControls(
        mediaRepository = mediaRepository,
    )
    val resetControls = rememberSettingsResetControls(
        repository = repository,
    )
    val notificationManager = remember(context) {
        NotificationManagerCompat.from(context.applicationContext)
    }
    var notificationsEnabled by remember(notificationManager) {
        mutableStateOf(notificationManager.areNotificationsEnabled())
    }
    LifecycleResumeEffect(notificationManager) {
        notificationsEnabled = notificationManager.areNotificationsEnabled()
        onPauseOrDispose {}
    }
    val openNotificationSettings: () -> Unit = {
        val appContext = context.applicationContext
        val intent = markAppInitiatedExternalIntent(
            Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(AndroidSettings.EXTRA_APP_PACKAGE, appContext.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
        val opened = launchAppInitiatedExternalActivity(suppressPause = false) {
            appContext.startActivity(intent)
        }
        if (!opened) {
            val fallbackIntent = markAppInitiatedExternalIntent(
                Intent(
                    AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:${appContext.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            val fallbackOpened = launchAppInitiatedExternalActivity(suppressPause = false) {
                appContext.startActivity(fallbackIntent)
            }
            if (!fallbackOpened) {
                PipModeState.clearAppInitiatedActivityLaunch()
            }
        }
    }

    SettingsScreen(
        state = SettingsScreenState(
            settings = settings,
            systemDark = systemDark,
            updateManager = updateManager,
            tagCount = tagCount,
            hiddenCount = hiddenCount,
            libraryBackupEnabled = backupControls.libraryBackupEnabled,
            pendingBackupImport = backupControls.pendingImport,
            backupImportInProgress = backupControls.importInProgress,
            settingsBackupBusy = backupControls.settingsBusy,
            libraryBackupBusy = backupControls.libraryBusy,
            settingsBackupOperation = backupControls.settingsOperation,
            libraryBackupOperation = backupControls.libraryOperation,
            thumbnailCacheState = thumbnailCacheControls.state,
            libraryStatsState = libraryStatsState,
            missingMediaControls = missingMediaControls,
            resetControls = resetControls,
            notificationsEnabled = notificationsEnabled,
            appIconApplying = appIconApplying,
        ),
        showBack = showBack,
        actions = SettingsActions(
            onBack = onBack,
            onThemeSelect = repository::setTheme,
            onFollowSystemThemeChange = { enabled ->
                val themeToSave = themeToPersistOnFollowSystemChange(
                    currentTheme = settings.themeId,
                    currentlyFollowing = settings.followSystemTheme,
                    nextFollowing = enabled,
                    systemDark = systemDark,
                )
                if (themeToSave != null) {
                    repository.setTheme(themeToSave)
                }
                repository.setFollowSystemTheme(enabled)
            },
            onFontScaleSelect = repository::setFontScale,
            onAppIconStyleSelect = repository::setAppIconStyle,
            onDoubleTapStepSelect = repository::setDoubleTapStepMs,
            onGestureHorizontalSeekChange = repository::setGestureHorizontalSeekEnabled,
            onGestureDoubleTapSeekChange = repository::setGestureDoubleTapSeekEnabled,
            onGestureLongPressSpeedChange = repository::setGestureLongPressSpeedEnabled,
            onHapticsEnabledChange = repository::setHapticsEnabled,
            onResumeRewindSecondsSelect = repository::setResumeRewindSeconds,
            onLongPressSpeedChange = repository::setLongPressSpeed,
            onSpeedScopeSelect = repository::setSpeedScope,
            onPlayerOrientationSelect = repository::setPlayerOrientation,
            onPreferredAudioLanguageSelect = repository::setPreferredAudioLanguage,
            onPreferredSubtitleLanguageSelect = repository::setPreferredSubtitleLanguage,
            onAppLanguageSelect = repository::setAppLanguage,
            onKeepScreenOnChange = repository::setKeepScreenOnVideo,
            onBackgroundPlaybackChange = repository::setBackgroundPlayback,
            onIncognitoPlaybackChange = repository::setIncognitoPlayback,
            onAutoPipEnabledChange = repository::setAutoPipEnabled,
            onAutoPlayNextChange = repository::setAutoPlayNext,
            onPersistentPlayerChromeChange = repository::setPersistentPlayerChrome,
            onAbRepeatEnabledChange = repository::setAbRepeatEnabled,
            onSubtitleSizeSelect = repository::setSubtitleSize,
            onSubtitlePositionSelect = repository::setSubtitlePosition,
            onSubtitleBackgroundSelect = repository::setSubtitleBackground,
            onSubtitleTextColorSelect = repository::setSubtitleTextColor,
            onOfflineModeChange = { enabled ->
                repository.setOfflineMode(enabled)
            },
            onTagsClick = onTagsClick,
            onHiddenClick = onHiddenClick,
            onAboutClick = onAboutClick,
            onExportSettings = backupControls.onExportSettings,
            onImportSettings = backupControls.onImportSettings,
            onExportLibrary = backupControls.onExportLibrary,
            onImportLibrary = backupControls.onImportLibrary,
            onConfirmPendingBackupImport = backupControls.onConfirmPendingImport,
            onDismissPendingBackupImport = backupControls.onDismissPendingImport,
            onClearThumbnailCache = thumbnailCacheControls.onClear,
            onRetryThumbnailCache = thumbnailCacheControls.onRetry,
            onOpenNotificationSettings = openNotificationSettings,
        ),
    )
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun SettingsScreen(
    state: SettingsScreenState,
    actions: SettingsActions,
    showBack: Boolean = true,
) {
    val settings = state.settings
    val updateManager = state.updateManager
    val missingMediaControls = state.missingMediaControls
    val resetControls = state.resetControls
    var page by rememberSaveable { mutableStateOf(SettingsPage.OVERVIEW) }
    var lastOpenedPage by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
    val televisionDevice = rememberTelevisionDevice()
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    var appliedAppLanguage by remember { mutableStateOf(settings.appLanguage) }
    LaunchedEffect(settings.appLanguage) {
        if (settings.appLanguage == appliedAppLanguage) return@LaunchedEffect
        appliedAppLanguage = settings.appLanguage
        val appContext = context.applicationContext
        updateManager?.refreshLocalization()
        ensurePlaybackNotificationChannel(appContext)
        ensureRecordingNotificationChannel(appContext)
        ContinueWatchingWidgetProvider.updateAll(appContext)
        HomeViewModel.notifyAppLanguageChanged()
        activity?.recreate()
    }
    val windowSize = rememberAppWindowSize()
    val orientationApplicable = isPlayerOrientationApplicable(
        televisionDevice = televisionDevice,
        windowWidthDp = windowSize.widthDp,
        windowHeightDp = windowSize.heightDp,
        inMultiWindow = context.findActivity()?.isInMultiWindowMode == true,
    )
    val resetTriggerRequester = remember { FocusRequester() }
    val missingScanTriggerRequester = remember { FocusRequester() }
    val settingsImportTriggerRequester = remember { FocusRequester() }
    val libraryImportTriggerRequester = remember { FocusRequester() }
    val pendingBackupImport = state.pendingBackupImport
    var backupImportReturnRequester by remember { mutableStateOf<FocusRequester?>(null) }
    SideEffect {
        if (pendingBackupImport != null) {
            backupImportReturnRequester = when (pendingBackupImport) {
                is PendingBackupImport.SettingsImport -> settingsImportTriggerRequester
                is PendingBackupImport.LibraryImport -> libraryImportTriggerRequester
            }
        }
    }
    rememberFocusReturnOnDismiss(
        visible = pendingBackupImport != null,
        restoreRequester = backupImportReturnRequester,
    )
    val overviewFocusTarget = lastOpenedPage ?: SettingsPage.APPEARANCE
    var overviewFocusEpoch by rememberSaveable { mutableIntStateOf(0) }
    val overviewFocusRequester = rememberInitialScreenFocusRequester(
        isReady = page == SettingsPage.OVERVIEW,
        key = "$overviewFocusTarget:$overviewFocusEpoch",
    )
    val subPageFocusRequester = remember { FocusRequester() }
    val subPageFocusStates = remember { mutableStateMapOf<SettingsPage, Boolean>() }
    val subPageFocusEnabled = rememberTelevisionOrKeyboardInput()
    val currentSubPageFocusEnabled by rememberUpdatedState(subPageFocusEnabled)
    val updateState = rememberUpdateUiState(updateManager)
    val updateCardActionFocusable = updateState != null &&
        updateSettingsCardHasFocusableAction(updateState)
    var previousUpdateCardActionFocusable by remember { mutableStateOf(updateCardActionFocusable) }
    val rootFocusHolder = remember { RootFocusHolder() }
    val currentOverviewFocusRequester by rememberUpdatedState(overviewFocusRequester)
    val currentSubPageFocusRequester by rememberUpdatedState(subPageFocusRequester)
    val currentPage by rememberUpdatedState(page)
    val focusManager = LocalFocusManager.current
    val resumeFocusScope = rememberCoroutineScope()
    LifecycleResumeEffect(Unit) {
        if (currentSubPageFocusEnabled && !rootFocusHolder.hasFocus) {
            resumeFocusScope.launch {
                withFrameNanos { }
                if (!rootFocusHolder.hasFocus) {
                    val requester = if (currentPage == SettingsPage.OVERVIEW) {
                        currentOverviewFocusRequester
                    } else {
                        currentSubPageFocusRequester
                    }
                    requester.requestFocusVerified(
                        focusManager = focusManager,
                        hasFocus = { rootFocusHolder.hasFocus },
                        tag = "SettingsScreen",
                    )
                }
            }
        }
        onPauseOrDispose { }
    }
    var lastFocusedSubPage by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
    LaunchedEffect(page, updateCardActionFocusable) {
        val recoveredUpdateCard = page == SettingsPage.UPDATES &&
            updateCardActionFocusable &&
            !previousUpdateCardActionFocusable
        previousUpdateCardActionFocusable = updateCardActionFocusable
        if (!currentSubPageFocusEnabled) return@LaunchedEffect
        if (page == SettingsPage.OVERVIEW) {
            lastFocusedSubPage = null
            return@LaunchedEffect
        }
        if (lastFocusedSubPage == page && !recoveredUpdateCard) return@LaunchedEffect
        val focused = subPageFocusRequester.requestFocusVerified(
            focusManager = focusManager,
            hasFocus = { subPageFocusStates[page] == true },
            tag = "SettingsScreen",
        )
        if (focused) lastFocusedSubPage = page
    }
    val returnToOverview: () -> Unit = {
        if (page != SettingsPage.OVERVIEW) {
            lastFocusedSubPage = null
            if (shouldRestoreSettingsOverviewFocus(
                    previousPage = page,
                    currentPage = SettingsPage.OVERVIEW,
                    inputEnabled = subPageFocusEnabled,
                )
            ) {
                overviewFocusEpoch += 1
            }
            page = SettingsPage.OVERVIEW
        }
    }
    val navigateTo: (from: SettingsPage, target: SettingsPage) -> Unit = { from, target ->
        if (page == from) {
            lastOpenedPage = target
            page = target
        }
    }
    val pageFocus = SettingsPageFocus(
        subPageFocusRequester = subPageFocusRequester,
        subPageFocusStates = subPageFocusStates,
        resetTriggerRequester = resetTriggerRequester,
        missingScanTriggerRequester = missingScanTriggerRequester,
        settingsImportTriggerRequester = settingsImportTriggerRequester,
        libraryImportTriggerRequester = libraryImportTriggerRequester,
    )
    val listStateHolder = rememberSaveableStateHolder()
    val rtlSign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    AppNavigationBackHandler(enabled = page != SettingsPage.OVERVIEW) {
        returnToOverview()
    }
    val pageTitle = stringResource(
        when (page) {
            SettingsPage.OVERVIEW -> R.string.settings_title
            SettingsPage.APPEARANCE -> R.string.settings_section_appearance
            SettingsPage.PLAYBACK -> R.string.settings_section_playback
            SettingsPage.GESTURES -> R.string.settings_section_gestures
            SettingsPage.SUBTITLES -> R.string.settings_section_subtitles
            SettingsPage.LIBRARY -> R.string.settings_section_library
            SettingsPage.UPDATES -> R.string.settings_section_updates
            SettingsPage.ABOUT -> R.string.settings_section_about_data
        },
    )
    val overviewCategoryItems = buildSettingsOverviewCategories(
        settings = settings,
        systemDark = state.systemDark,
        includeUpdates = updateManager != null,
        tagCount = state.tagCount,
        hiddenCount = state.hiddenCount,
    )
    val overviewSearchEntries = remember(overviewCategoryItems) {
        overviewCategoryItems.map { category ->
            SettingsOverviewSearchEntry(
                page = category.page,
                title = category.title,
                summary = category.subtitle,
                keywords = category.keywords,
            )
        }
    }
    var overviewSearchQuery by rememberSaveable { mutableStateOf("") }
    val overviewSearchFocusRequester = remember { FocusRequester() }
    val overviewSearchFocusScope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val clearOverviewSearch: () -> Unit = {
        overviewSearchQuery = ""
        if (subPageFocusEnabled) {
            overviewSearchFocusScope.launch {
                if (!overviewSearchFocusRequester.requestFocusBestEffort()) {
                    focusManager.moveFocusOrClear()
                }
            }
        } else {
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }
    val overviewState = SettingsOverviewPageState(
        categories = overviewCategoryItems,
        searchEntries = overviewSearchEntries,
        searchQuery = overviewSearchQuery,
        onSearchQueryChange = { overviewSearchQuery = it },
        onClearSearch = clearOverviewSearch,
        searchFocusRequester = overviewSearchFocusRequester,
        focusTarget = overviewFocusTarget,
        focusRequester = overviewFocusRequester,
        includeUpdates = updateManager != null,
        onNavigate = navigateTo,
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onFocusChanged { rootFocusHolder.hasFocus = it.hasFocus },
    ) {
        Scaffold(
            modifier = Modifier.semantics { paneTitle = pageTitle },
            containerColor = appDesignPalette.bg,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                AppTopBar(
                    title = pageTitle,
                    onBack = if (page != SettingsPage.OVERVIEW || showBack) {
                        {
                            if (page == SettingsPage.OVERVIEW) actions.onBack() else returnToOverview()
                        }
                    } else {
                        null
                    },
                )
            },
        ) { padding ->
            val layoutDirection = LocalLayoutDirection.current
            val bottomInset = padding.calculateBottomPadding()
            AnimatedContent(
                targetState = page,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = padding.calculateStartPadding(layoutDirection),
                        end = padding.calculateEndPadding(layoutDirection),
                        top = padding.calculateTopPadding(),
                    ),
                transitionSpec = {
                    val forward = targetState.ordinal > initialState.ordinal
                    val direction = (if (forward) 1 else -1) * rtlSign
                    (
                        fadeIn(tween(MotionDuration.Comfortable, easing = MotionEasing.EmphasizedDecelerate)) +
                            slideInHorizontally(
                                tween(MotionDuration.Entrance, easing = MotionEasing.EmphasizedDecelerate),
                            ) { width -> direction * width / 10 }
                        ).togetherWith(
                        fadeOut(tween(MotionDuration.Fast, easing = MotionEasing.EmphasizedAccelerate)) +
                            slideOutHorizontally(
                                tween(MotionDuration.Fast, easing = MotionEasing.EmphasizedAccelerate),
                            ) { width -> -direction * width / 20 },
                    )
                },
                label = "settings-page-transition",
            ) { currentPage ->
                listStateHolder.SaveableStateProvider(currentPage.name) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        val listState = rememberLazyListState()
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxHeight()
                                .widthIn(max = ScreenLayoutPolicy.WIDE_CONTENT_MAX_WIDTH_DP.dp)
                                .fillMaxWidth()
                                .focusRestorer(),
                            contentPadding = PaddingValues(
                                start = AppLayout.screenHorizontal,
                                end = AppLayout.screenHorizontal,
                                top = AppLayout.topBarDividerGap,
                                bottom = AppLayout.screenBottom + bottomInset,
                            ),
                            verticalArrangement = Arrangement.spacedBy(
                                if (currentPage == SettingsPage.OVERVIEW) Spacing.none else AppSpacing.blockGap,
                            ),
                        ) {
                            when (currentPage) {
                                SettingsPage.OVERVIEW -> settingsOverviewItems(overviewState)
                                SettingsPage.APPEARANCE -> settingsAppearanceItems(state, actions, pageFocus)
                                SettingsPage.PLAYBACK -> settingsPlaybackItems(state, actions, pageFocus, orientationApplicable)
                                SettingsPage.GESTURES -> settingsGesturesItems(state, actions, pageFocus)
                                SettingsPage.SUBTITLES -> settingsSubtitlesItems(state, actions, pageFocus)
                                SettingsPage.LIBRARY -> settingsLibraryItems(state, actions, pageFocus)
                                SettingsPage.UPDATES -> settingsUpdatesItems(state, pageFocus)
                                SettingsPage.ABOUT -> settingsAboutItems(state, actions, pageFocus)
                            }
                        }
                    }
                }
            }
            val pendingMissing = missingMediaControls?.state?.pendingMissing
            if (missingMediaControls != null && pendingMissing != null) {
                MissingMediaConfirmDialog(
                    missingCount = pendingMissing.missingIds.size,
                    unknownCount = pendingMissing.unknownCount,
                    removing = missingMediaControls.state.removing,
                    onConfirm = missingMediaControls.onConfirmRemove,
                    onDismiss = missingMediaControls.onDismissDialog,
                    returnFocusRequester = missingScanTriggerRequester,
                )
            }
            if (resetControls.state.confirming) {
                SettingsResetConfirmDialog(
                    resetting = resetControls.state.resetting,
                    onConfirm = resetControls.onConfirmReset,
                    onDismiss = resetControls.onDismissDialog,
                    returnFocusRequester = resetTriggerRequester,
                )
            }
            pendingBackupImport?.let { pending ->
                BackupImportConfirmDialog(
                    pending = pending,
                    importInProgress = state.backupImportInProgress,
                    onConfirm = actions.onConfirmPendingBackupImport,
                    onDismiss = actions.onDismissPendingBackupImport,
                )
            }
        }
    }
}

/**
 * 切换「跟随系统深浅」时需保存的主题：开启时把当前解析出的有效主题写为基础主题；
 * 关闭时把当前生效的浅/深主题冻结为显式主题，避免系统切换深浅后跳回旧主题；未跟随且不开启时返回 null。
 */
internal fun themeToPersistOnFollowSystemChange(
    currentTheme: AppThemeId,
    currentlyFollowing: Boolean,
    nextFollowing: Boolean,
    systemDark: Boolean,
): AppThemeId? = when {
    nextFollowing || currentlyFollowing ->
        StartupThemePolicy.resolve(currentTheme.storageKey, true, systemDark)
    else -> null
}

/** 从二级页返回概览且处于 TV/键盘输入时重新请求原分区入口焦点；触屏不抢焦点。 */
internal fun shouldRestoreSettingsOverviewFocus(
    previousPage: SettingsPage?,
    currentPage: SettingsPage,
    inputEnabled: Boolean,
): Boolean = inputEnabled &&
    currentPage == SettingsPage.OVERVIEW &&
    previousPage != null &&
    previousPage != SettingsPage.OVERVIEW

internal enum class SettingsPage {
    OVERVIEW,
    APPEARANCE,
    PLAYBACK,
    GESTURES,
    SUBTITLES,
    LIBRARY,
    UPDATES,
    ABOUT,
}

private class RootFocusHolder {
    var hasFocus: Boolean = false
}

/** 在 IO 线程切换系统应用图标别名，供进程级应用图标协调器调用。 */
internal suspend fun applyAppIconStyleOnIo(
    context: Context,
    requested: AppIconStyle,
): AppIconApplyResult = withContext(Dispatchers.IO) {
    AppIconManager.apply(context.applicationContext, requested)
}
