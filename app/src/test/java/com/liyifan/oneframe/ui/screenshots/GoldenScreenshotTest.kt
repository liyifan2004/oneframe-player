/*
[INPUT]: 依赖 Compose UI Test（createComposeRule、onRoot）、Robolectric（AndroidJUnit4、@Config、@GraphicsMode、ApplicationProvider）、Roborazzi（captureRoboImage、RoborazziOptions）、OneFrameTheme、AppThemeId、ThumbnailStore、LocalThumbnailStore、MediaRepository 与 testing（makeMediaItem、FakeImportedFolderDao、FakeMediaItemDao、FakeTagDao、cancelAndJoinScope、cancelViewModelScopeAndJoin）、kotlinx.coroutines（CoroutineScope、Dispatchers.Main、SupervisorJob、launch）、kotlinx-coroutines-test.UnconfinedTestDispatcher、HomeScreen/HomeUiState/ContinueCardState/FolderSummary、FolderScreen/FolderUiActions/FolderGridContent/FolderUiState、SettingsOverviewPreviewContent、AudioPlayerLayout/PlayerCenterControls/PlayerBottomControls/TopBarOverlay/TrackSelectionSheetContent/LocalPlayerMediaType/SubtitleEncodingOption、SearchRoute/SearchViewModel/SearchHistoryStore/SearchSessionStore 与 MediaOverlayTokens
[OUTPUT]: 导出 GoldenScreenshotTest（浅色与深色 Zinc 主题下宽度 400/600/840dp × 字体倍率 1.0/1.5 覆盖首页、目录网格、设置概览与音频播放页；另覆盖音轨/字幕弹层两态 × 1.0/1.5/2.0、视频播放控制层、搜索页、目录空态、首页错误态与首页 RTL、顶部固定手势提示栈的倍速引导态与下划锁定态 × 1.0/1.5，共 76 张 golden 截图）
[POS]: test/ui/screenshots 的 Roborazzi 截图回归测试。仅在 recordRoborazzi/verifyRoborazzi/compareRoborazzi 任务下执行，普通 testDebugUnitTest 经 RuleChain 前置假设直接跳过；golden 输出到 app/src/test/screenshots，文件名固定携带屏幕名、主题标记（深色主题带 _dark）、宽度与字体倍率；播放页夹具传入已导入文件夹名以覆盖含文件夹名的路径行与根目录音频路径。截图用的 SearchViewModel 与其仓库外部作用域注入共享 TestCoroutineScheduler 的 UnconfinedTestDispatcher 保持同步渲染，用例结束前在主线程协程发起 viewModelScope 与外部作用域取消并等待完成，循环 idle Robolectric 主线程消息避免 runBlocking 阻塞死锁。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.screenshots

import android.app.Application
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.data.MediaTagCrossRef
import com.liyifan.oneframe.data.TagEntity
import com.liyifan.oneframe.data.ThumbnailStore
import com.liyifan.oneframe.domain.AppThemeId
import com.liyifan.oneframe.domain.FolderDirectoryNode
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.TrackChoice
import com.liyifan.oneframe.testing.FakeImportedFolderDao
import com.liyifan.oneframe.testing.FakeMediaItemDao
import com.liyifan.oneframe.testing.FakeTagDao
import com.liyifan.oneframe.testing.cancelAndJoinScope
import com.liyifan.oneframe.testing.cancelViewModelScopeAndJoin
import com.liyifan.oneframe.testing.makeMediaItem
import com.liyifan.oneframe.ui.components.LocalThumbnailStore
import com.liyifan.oneframe.ui.folder.FolderGridContent
import com.liyifan.oneframe.ui.folder.FolderScreen
import com.liyifan.oneframe.ui.folder.FolderUiActions
import com.liyifan.oneframe.ui.folder.FolderUiState
import com.liyifan.oneframe.ui.home.ContinueCardState
import com.liyifan.oneframe.ui.home.FolderSummary
import com.liyifan.oneframe.ui.home.HomeScreen
import com.liyifan.oneframe.ui.home.HomeUiState
import com.liyifan.oneframe.ui.player.AudioPlayerLayout
import com.liyifan.oneframe.ui.player.AutoMatchDirectoryState
import com.liyifan.oneframe.ui.player.LocalPlayerMediaType
import com.liyifan.oneframe.ui.player.PlayerBottomControls
import com.liyifan.oneframe.ui.player.PlayerCenterControls
import com.liyifan.oneframe.ui.player.PlayerGestureFeedbackStack
import com.liyifan.oneframe.ui.player.PlayerGestureFeedbackState
import com.liyifan.oneframe.ui.player.PlayerSpeedLockRing
import com.liyifan.oneframe.ui.player.PlayerTemporarySpeedHud
import com.liyifan.oneframe.ui.player.SubtitleEncodingOption
import com.liyifan.oneframe.ui.player.TopBarOverlay
import com.liyifan.oneframe.ui.player.TrackSelectionSheetContent
import com.liyifan.oneframe.ui.search.SearchHistoryStore
import com.liyifan.oneframe.ui.search.SearchRoute
import com.liyifan.oneframe.ui.search.SearchSession
import com.liyifan.oneframe.ui.search.SearchSessionStore
import com.liyifan.oneframe.ui.search.SearchViewModel
import com.liyifan.oneframe.ui.settings.SettingsOverviewPreviewContent
import com.liyifan.oneframe.ui.theme.AppPlayerLayout
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.appColors
import com.liyifan.oneframe.ui.update.UpdateStatusBanner
import com.liyifan.oneframe.update.UpdateGlobalBannerKind
import com.liyifan.oneframe.update.UpdateUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class GoldenScreenshotTest {
    private val composeRule = createComposeRule()

    private val roborazziTaskGate = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val enabled = ROBORAZZI_TASK_PROPERTIES.any { property ->
                    System.getProperty(property) == "true"
                }
                assumeTrue(
                    "Golden 截图仅在 Roborazzi record/verify/compare 任务下执行",
                    enabled,
                )
                base.evaluate()
            }
        }
    }

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(roborazziTaskGate).around(composeRule)

    private var searchFixture: SearchFixture? = null

    @After
    fun tearDownSearchFixture() {
        cleanupSearchFixture()
    }

    // maxDistance 容忍跨平台 Skia 光栅化的 1–2 级通道差异；changeThreshold 允许 0.01% 像素差异，吸收 Linux 与 macOS 光栅化的细小像素偏移。
    private val roborazziOptions = RoborazziOptions(
        compareOptions = RoborazziOptions.CompareOptions(
            imageComparator = SimpleImageComparator(maxDistance = 0.02F),
            changeThreshold = 0.0001F,
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_matrix_at_width_400dp() {
        captureScreenMatrix(widthDp = 400)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w600dp-h900dp-xhdpi")
    fun capture_matrix_at_width_600dp() {
        captureScreenMatrix(widthDp = 600)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w840dp-h1000dp-xhdpi")
    fun capture_matrix_at_width_840dp() {
        captureScreenMatrix(widthDp = 840)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_update_banner_states() {
        var kind by mutableStateOf(UpdateGlobalBannerKind.DOWNLOADING)
        var uiState by mutableStateOf(
            UpdateUiState(
                currentVersionName = "0.11.4",
                availableVersionName = "0.11.5",
                downloading = true,
                downloadProgress = 0.23f,
            ),
        )
        var theme by mutableStateOf(AppThemeId.ZINC_DARK)
        composeRule.setContent {
            OneFrameTheme(themeId = theme, followSystemTheme = false, fontScale = 1f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(appColors.background)
                        .padding(horizontal = AppSpacing.screenHorizontal, vertical = 56.dp),
                ) {
                    UpdateStatusBanner(
                        kind = kind,
                        state = uiState,
                        onRetry = {},
                        onInstall = {},
                        onDownloadOnMobile = {},
                        onCancelAutoDownload = {},
                        onDismiss = {},
                    )
                }
            }
        }
        fun captureBanner(name: String, newKind: UpdateGlobalBannerKind, state: UpdateUiState, newTheme: AppThemeId) {
            composeRule.runOnUiThread {
                kind = newKind
                uiState = state
                theme = newTheme
            }
            composeRule.waitForIdle()
            composeRule.onRoot().captureRoboImage(filePath = name, roborazziOptions = roborazziOptions)
        }
        val downloading = UpdateUiState(
            currentVersionName = "0.11.4",
            availableVersionName = "0.11.5",
            downloading = true,
            downloadProgress = 0.23f,
        )
        val waitingWifi = UpdateUiState(
            currentVersionName = "0.11.4",
            availableVersionName = "0.11.5",
            waitingForWifi = true,
        )
        val ready = UpdateUiState(
            currentVersionName = "0.11.4",
            readyVersionName = "0.11.5",
        )
        captureBanner("update_banner_downloading_dark_w400dp.png", UpdateGlobalBannerKind.DOWNLOADING, downloading, AppThemeId.ZINC_DARK)
        captureBanner("update_banner_downloading_light_w400dp.png", UpdateGlobalBannerKind.DOWNLOADING, downloading, AppThemeId.ZINC_LIGHT)
        captureBanner("update_banner_waiting_wifi_dark_w400dp.png", UpdateGlobalBannerKind.WAITING_WIFI, waitingWifi, AppThemeId.ZINC_DARK)
        captureBanner("update_banner_ready_dark_w400dp.png", UpdateGlobalBannerKind.READY_SUSPENDED, ready, AppThemeId.ZINC_DARK)
    }

    private fun captureScreenMatrix(widthDp: Int) {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val thumbnailStore = ThumbnailStore(context)
        val homeState = sampleHomeState()
        val folderState = sampleFolderState()
        val folderEmptyState = sampleFolderEmptyState()
        val audioItem = sampleAudioItem()
        val videoItem = sampleVideoItem()
        val audioFolderName = "音乐现场"
        val videoFolderName = "电影收藏"
        val searchFixture = createSearchFixture()
        this.searchFixture = searchFixture
        val searchViewModel = searchFixture.viewModel
        var currentScreen by mutableStateOf(GoldenScreen.HOME)
        var currentTheme by mutableStateOf(AppThemeId.ZINC_LIGHT)
        var currentFontScale by mutableFloatStateOf(1f)

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalThumbnailStore provides thumbnailStore) {
                CompositionLocalProvider(
                    LocalDensity provides Density(
                        density = baseDensity.density,
                        fontScale = currentFontScale,
                    ),
                ) {
                    OneFrameTheme(
                        themeId = currentTheme,
                        followSystemTheme = false,
                        fontScale = 1f,
                    ) {
                        val layoutDirection = if (currentScreen == GoldenScreen.HOME_RTL) {
                            LayoutDirection.Rtl
                        } else {
                            LayoutDirection.Ltr
                        }
                        CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(appColors.background),
                            ) {
                                key(currentScreen, currentTheme, currentFontScale) {
                                    when (currentScreen) {
                                        GoldenScreen.HOME -> HomeSample(homeState)
                                        GoldenScreen.FOLDER -> FolderSample(folderState)
                                        GoldenScreen.SETTINGS -> SettingsOverviewPreviewContent(
                                            themeId = currentTheme,
                                            versionName = "0.0.0",
                                        )
                                        GoldenScreen.AUDIO -> AudioPlayerSample(audioItem, audioFolderName)
                                        GoldenScreen.TRACK_SELECTION_NO_EXTERNAL -> TrackSelectionSample(
                                            linkedExternalSubtitle = false,
                                        )
                                        GoldenScreen.TRACK_SELECTION_LINKED -> TrackSelectionSample(
                                            linkedExternalSubtitle = true,
                                        )
                                        GoldenScreen.VIDEO_CONTROLS -> VideoPlayerControlsSample(videoItem, videoFolderName)
                                        GoldenScreen.SPEED_HUD_GUIDE -> SpeedHudSample(lockInProgress = false)
                                        GoldenScreen.SPEED_HUD_LOCK -> SpeedHudSample(lockInProgress = true)
                                        GoldenScreen.SEARCH -> SearchSample(searchViewModel)
                                        GoldenScreen.FOLDER_EMPTY -> FolderEmptySample(folderEmptyState)
                                        GoldenScreen.HOME_ERROR -> HomeSample(HomeUiState.Error)
                                        GoldenScreen.HOME_RTL -> HomeSample(homeState)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        fun capture(screen: GoldenScreen, theme: AppThemeId, fontScale: Float, fileName: String) {
            composeRule.runOnUiThread {
                currentScreen = screen
                currentTheme = theme
                currentFontScale = fontScale
            }
            composeRule.waitForIdle()
            composeRule.onRoot().captureRoboImage(
                filePath = fileName,
                roborazziOptions = roborazziOptions,
            )
        }

        BASE_SCREENS.forEach { screen ->
            FONT_SCALES.forEach { (fontLabel, fontScale) ->
                capture(
                    screen = screen,
                    theme = AppThemeId.ZINC_LIGHT,
                    fontScale = fontScale,
                    fileName = "${screen.filePrefix}_w${widthDp}dp_font$fontLabel.png",
                )
                capture(
                    screen = screen,
                    theme = AppThemeId.ZINC_DARK,
                    fontScale = fontScale,
                    fileName = "${screen.filePrefix}_dark_w${widthDp}dp_font$fontLabel.png",
                )
                if (widthDp == 400 && fontLabel == "1.0") {
                    capture(
                        screen = screen,
                        theme = AppThemeId.PAPER_CINNABAR,
                        fontScale = fontScale,
                        fileName = "${screen.filePrefix}_paper_w400dp_font1.0.png",
                    )
                    capture(
                        screen = screen,
                        theme = AppThemeId.INK_GILT,
                        fontScale = fontScale,
                        fileName = "${screen.filePrefix}_ink_w400dp_font1.0.png",
                    )
                }
                if (widthDp == 400 && screen == GoldenScreen.HOME) {
                    capture(
                        screen = GoldenScreen.HOME_RTL,
                        theme = AppThemeId.ZINC_LIGHT,
                        fontScale = fontScale,
                        fileName = "home_rtl_w400dp_font$fontLabel.png",
                    )
                }
            }
        }

        FONT_SCALES.forEach { (fontLabel, fontScale) ->
            capture(
                screen = GoldenScreen.SEARCH,
                theme = AppThemeId.ZINC_LIGHT,
                fontScale = fontScale,
                fileName = "search_w${widthDp}dp_font$fontLabel.png",
            )
            capture(
                screen = GoldenScreen.VIDEO_CONTROLS,
                theme = AppThemeId.ZINC_DARK,
                fontScale = fontScale,
                fileName = "player_video_controls_w${widthDp}dp_font$fontLabel.png",
            )
        }

        if (widthDp == 400) {
            TRACK_FONT_SCALES.forEach { (fontLabel, fontScale) ->
                capture(
                    screen = GoldenScreen.TRACK_SELECTION_NO_EXTERNAL,
                    theme = AppThemeId.ZINC_LIGHT,
                    fontScale = fontScale,
                    fileName = "track_selection_no_external_w400dp_font$fontLabel.png",
                )
                capture(
                    screen = GoldenScreen.TRACK_SELECTION_LINKED,
                    theme = AppThemeId.ZINC_LIGHT,
                    fontScale = fontScale,
                    fileName = "track_selection_linked_subtitle_w400dp_font$fontLabel.png",
                )
            }
            FONT_SCALES.forEach { (fontLabel, fontScale) ->
                capture(
                    screen = GoldenScreen.SPEED_HUD_GUIDE,
                    theme = AppThemeId.ZINC_DARK,
                    fontScale = fontScale,
                    fileName = "player_speed_hud_guide_w400dp_font$fontLabel.png",
                )
                capture(
                    screen = GoldenScreen.SPEED_HUD_LOCK,
                    theme = AppThemeId.ZINC_DARK,
                    fontScale = fontScale,
                    fileName = "player_speed_hud_lock_w400dp_font$fontLabel.png",
                )
                capture(
                    screen = GoldenScreen.FOLDER_EMPTY,
                    theme = AppThemeId.ZINC_LIGHT,
                    fontScale = fontScale,
                    fileName = "folder_empty_w400dp_font$fontLabel.png",
                )
                capture(
                    screen = GoldenScreen.HOME_ERROR,
                    theme = AppThemeId.ZINC_LIGHT,
                    fontScale = fontScale,
                    fileName = "home_error_w400dp_font$fontLabel.png",
                )
            }
        }
        cleanupSearchFixture()
    }

    private fun cleanupSearchFixture() {
        val fixture = searchFixture ?: return
        searchFixture = null
        var cleanupFinished = false
        CoroutineScope(Dispatchers.Main.immediate).launch {
            try {
                fixture.viewModel.cancelViewModelScopeAndJoin()
                fixture.externalScope.cancelAndJoinScope()
            } finally {
                cleanupFinished = true
            }
        }
        val deadlineNanos = System.nanoTime() + CLEANUP_TIMEOUT_MS * 1_000_000L
        while (!cleanupFinished && System.nanoTime() < deadlineNanos) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(1L)
        }
        check(cleanupFinished) { "截图夹具的 viewModelScope 未在 ${CLEANUP_TIMEOUT_MS}ms 内取消完成" }
    }

    @Composable
    private fun HomeSample(state: HomeUiState) {
        HomeScreen(
            uiState = state,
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

    @Composable
    private fun FolderSample(state: FolderUiState) {
        FolderGridContent(
            uiState = state,
            onOpenDirectory = {},
            onItemClick = {},
            onToggleFavorite = {},
            onToggleSelection = {},
            onClearFilters = {},
            onClearSearch = {},
            initialScroll = null,
            onSaveScroll = { _, _, _, _ -> },
        )
    }

    @Composable
    private fun FolderEmptySample(state: FolderUiState) {
        FolderScreen(
            uiState = state,
            searchExpanded = false,
            actions = folderEmptyActions(),
        )
    }

    @Composable
    private fun AudioPlayerSample(item: MediaItemEntity, folderName: String) {
        val applicationContext = LocalContext.current.applicationContext
        // 播放布局经 LocalContext.findActivity 决定是否订阅 WindowInfoTracker 折叠姿态流；
        // 截图回归不需要 Activity 级窗口信息流，提供应用上下文避免 Robolectric 拆除后残留异步收集。
        CompositionLocalProvider(LocalContext provides applicationContext) {
            AudioPlayerSampleContent(item, folderName)
        }
    }

    @Composable
    private fun AudioPlayerSampleContent(item: MediaItemEntity, folderName: String) {
        Box(modifier = Modifier.fillMaxSize()) {
            AudioPlayerLayout(
                item = item,
                folderName = folderName,
                artworkSizeDp = 196,
                isLandscape = false,
                controlsShown = true,
                centerControls = { _ ->
                    PlayerCenterControls(
                        isPlaying = true,
                        hasPrevious = true,
                        hasNext = true,
                        stepMs = 10_000L,
                        onPrevious = {},
                        onRewind = {},
                        onTogglePlayPause = {},
                        onForward = {},
                        onNext = {},
                        controlBackground = appColors.surfaceElevated,
                        foreground = appColors.textPrimary,
                    )
                },
                bottomControls = {
                    PlayerBottomControls(
                        displayedPositionMs = 82_000L,
                        bufferedPositionMs = 140_000L,
                        durationMs = 210_000L,
                        speed = 1.0f,
                        volumeLevel = 1.0f,
                        timerLabel = null,
                        isScrubbing = false,
                        onScrubStart = {},
                        onScrub = {},
                        onScrubEnd = {},
                        onSpeedClick = {},
                        onVolumeClick = {},
                        onTimerClick = {},
                        onLockClick = {},
                        darkOverlay = false,
                    )
                },
            )
            Box(modifier = Modifier.align(Alignment.TopCenter)) {
                TopBarOverlay(
                    item = item,
                    folderName = folderName,
                    withScrim = false,
                    showTitle = true,
                    onBack = {},
                )
            }
        }
    }

    @Composable
    private fun TrackSelectionSample(linkedExternalSubtitle: Boolean) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(appColors.background),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .heightIn(max = maxHeight * 0.92f)
                    .clip(MaterialTheme.shapes.extraLarge)
                    .background(appColors.surface)
                    .padding(top = AppSpacing.blockGap),
            ) {
                CompositionLocalProvider(LocalPlayerMediaType provides MediaType.VIDEO) {
                    TrackSelectionSheetContent(
                        audioChoices = TRACK_SAMPLE_AUDIO,
                        subtitleChoices = TRACK_SAMPLE_SUBTITLES,
                        onAudioSelect = {},
                        onSubtitleSelect = {},
                        onClose = {},
                        externalSubtitleLabel = if (linkedExternalSubtitle) {
                            "深潜第一集.srt"
                        } else {
                            null
                        },
                        onPickSubtitleFile = {},
                        onRemoveExternalSubtitle = {},
                        subtitleEncoding = if (linkedExternalSubtitle) {
                            SubtitleEncodingOption.UTF_8
                        } else {
                            SubtitleEncodingOption.AUTO
                        },
                        subtitleOffsetMs = if (linkedExternalSubtitle) 500L else 0L,
                        onSubtitleEncodingChange = {},
                        onSubtitleOffsetChange = {},
                        onAuthorizeSubtitleDirectory = {},
                        // 无外挂字幕态展示授权入口与选择范围说明；已关联态展示已授权文件夹列表与移除入口。
                        subtitleAutoMatchDirectory = if (linkedExternalSubtitle) {
                            AutoMatchDirectoryState(
                                eligible = true,
                                covered = true,
                                trees = listOf(
                                    "content://com.android.externalstorage.documents/tree/primary%3AMovies%2FSeason%201",
                                ),
                            )
                        } else {
                            AutoMatchDirectoryState(eligible = true)
                        },
                        onRemoveAuthorizedTree = {},
                    )
                }
            }
        }
    }

    @Composable
    private fun VideoPlayerControlsSample(item: MediaItemEntity, folderName: String) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MediaOverlayTokens.SubtitlePreviewBackground),
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(MediaOverlayTokens.scrimSoft),
            )
            Box(modifier = Modifier.align(Alignment.TopCenter)) {
                TopBarOverlay(
                    item = item, folderName = folderName,
                    onBack = {},
                    withScrim = true,
                    showTitle = true,
                    showPipButton = true,
                    showFullscreenButton = true,
                    showSettingsButton = true,
                    isLandscape = false,
                )
            }
            PlayerCenterControls(
                isPlaying = true,
                hasPrevious = true,
                hasNext = true,
                stepMs = 10_000L,
                onPrevious = {},
                onRewind = {},
                onTogglePlayPause = {},
                onForward = {},
                onNext = {},
                controlBackground = Color.Transparent,
                foreground = MediaOverlayTokens.OverlayTextPrimary,
                transparentBackground = true,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = AppSpacing.sectionGap),
            )
            PlayerBottomControls(
                displayedPositionMs = 754_000L,
                bufferedPositionMs = 1_200_000L,
                durationMs = 2_700_000L,
                speed = 1.0f,
                volumeLevel = 1.0f,
                timerLabel = "15:00",
                isScrubbing = false,
                onScrubStart = {},
                onScrub = {},
                onScrubEnd = {},
                onSpeedClick = {},
                onVolumeClick = {},
                onTimerClick = {},
                darkOverlay = true,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }

    @Composable
    private fun SpeedHudSample(lockInProgress: Boolean) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MediaOverlayTokens.SubtitlePreviewBackground),
        ) {
            PlayerGestureFeedbackStack(
                state = PlayerGestureFeedbackState(
                    guideVisible = !lockInProgress,
                    guideFirstTime = false,
                    lockInProgress = lockInProgress,
                ),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = AppPlayerLayout.recordingIndicatorTop),
                speedCapsule = {
                    PlayerTemporarySpeedHud(visible = true, speed = 2f)
                },
                lockRing = {
                    PlayerSpeedLockRing(
                        visible = lockInProgress,
                        progress = if (lockInProgress) 0.6f else 0f,
                        locked = false,
                    )
                },
            )
        }
    }

    @Composable
    private fun SearchSample(viewModel: SearchViewModel) {
        SearchRoute(
            viewModel = viewModel,
            onBack = {},
            onPlayItem = {},
            onImportClick = {},
            onOpenHidden = {},
        )
    }

    private class SearchFixture(
        val viewModel: SearchViewModel,
        val externalScope: CoroutineScope,
    )

    private fun createSearchFixture(): SearchFixture {
        val testDispatcher = UnconfinedTestDispatcher(TestCoroutineScheduler())
        val externalScope = CoroutineScope(SupervisorJob() + testDispatcher)
        val mediaDao = createSearchMediaDao()
        val repository = MediaRepository(
            folderDao = createSearchFolderDao(mediaDao),
            mediaItemDao = mediaDao,
            externalScope = externalScope,
            tagDao = FakeTagDao(
                initialTags = listOf(TagEntity(id = 5L, name = "纪录片", createdAt = 1L)),
                initialRefs = listOf(MediaTagCrossRef(mediaId = 10L, tagId = 5L)),
            ),
        )
        val viewModel = SearchViewModel(
            repository = repository,
            historyStore = object : SearchHistoryStore {
                override fun load(): List<String> = listOf("纪录片", "演唱会")

                override fun save(history: List<String>) = Unit
            },
            sessionStore = object : SearchSessionStore {
                override fun load(): SearchSession? = null

                override fun save(session: SearchSession?) = Unit
            },
            computationDispatcher = testDispatcher,
            ioDispatcher = testDispatcher,
        )
        viewModel.onQueryChange("设计")
        viewModel.submitQuery()
        return SearchFixture(viewModel = viewModel, externalScope = externalScope)
    }

    private fun createSearchMediaDao(): FakeMediaItemDao = FakeMediaItemDao(
        initial = listOf(
            makeMediaItem(
                id = 10L,
                folderId = 1L,
                title = "设计模式第一集",
                fileName = "设计模式第一集.mp4",
                mediaType = MediaType.VIDEO,
                relativePath = "第 1 季/设计模式第一集.mp4",
                parentPath = "第 1 季",
                addedAt = 1_700_000_000_000L,
                durationMs = 2_700_000L,
                sizeBytes = 64_000_000L,
                positionMs = 754_000L,
                lastPlayedAt = 1_700_000_500_000L,
                isFavorite = true,
                uri = "content://sample/10",
            ),
            makeMediaItem(
                id = 11L,
                folderId = 2L,
                title = "设计原声带",
                fileName = "设计原声带.mp3",
                mediaType = MediaType.AUDIO,
                relativePath = "设计原声带.mp3",
                parentPath = "",
                addedAt = 1_700_000_100_000L,
                durationMs = 1_542_000L,
                sizeBytes = 8_000_000L,
                lastPlayedAt = 1_700_000_400_000L,
                uri = "content://sample/11",
            ),
        ),
    )

    private fun createSearchFolderDao(mediaDao: FakeMediaItemDao): FakeImportedFolderDao = FakeImportedFolderDao(
        initial = listOf(
            ImportedFolderEntity(
                id = 1L,
                name = "电影收藏",
                sourcePath = "Movies",
                importedAt = 1_700_000_000_000L,
            ),
            ImportedFolderEntity(
                id = 2L,
                name = "音乐现场",
                sourcePath = "Music",
                importedAt = 1_700_000_100_000L,
            ),
        ),
        mediaDao = mediaDao,
    )

    private fun folderEmptyActions(): FolderUiActions = FolderUiActions(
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
        onBack = {},
    )

    private fun sampleHomeState(): HomeUiState.Ready {
        val continueItem = makeMediaItem(
            id = 1L,
            folderId = 1L,
            title = "深潜第一集",
            fileName = "深潜第一集.mp4",
            mediaType = MediaType.VIDEO,
            relativePath = "第 1 季/深潜第一集.mp4",
            parentPath = "第 1 季",
            durationMs = 2_700_000L,
            sizeBytes = 64_000_000L,
            positionMs = 754_000L,
            lastPlayedAt = 1_700_000_500_000L,
        )
        val nextItem = continueItem.copy(
            id = 2L,
            title = "深潜第二集",
            fileName = "深潜第二集.mp4",
            relativePath = "第 1 季/深潜第二集.mp4",
            positionMs = 0L,
            lastPlayedAt = null,
        )
        val recentAudio = makeMediaItem(
            id = 3L,
            folderId = 2L,
            title = "雨夜爵士现场 · 第三乐章",
            fileName = "雨夜爵士现场.mp3",
            mediaType = MediaType.AUDIO,
            relativePath = "音乐现场/雨夜爵士现场.mp3",
            parentPath = "音乐现场",
            durationMs = 1_542_000L,
            sizeBytes = 8_000_000L,
            positionMs = 600_000L,
            lastPlayedAt = 1_700_000_400_000L,
        )
        val recentVideo = makeMediaItem(
            id = 4L,
            folderId = 1L,
            title = "海边日落 4K 延时摄影",
            fileName = "海边日落 4K 延时摄影.mp4",
            mediaType = MediaType.VIDEO,
            relativePath = "电影收藏/海边日落 4K 延时摄影.mp4",
            parentPath = "电影收藏",
            durationMs = 270_000L,
            sizeBytes = 96_000_000L,
            positionMs = 0L,
            lastPlayedAt = 1_700_000_300_000L,
        )
        val folders = listOf(
            FolderSummary(
                folder = ImportedFolderEntity(
                    id = 1L,
                    name = "电影收藏",
                    sourcePath = "Movies",
                    importedAt = 1_700_000_000_000L,
                ),
                videoCount = 24,
                audioCount = 0,
                subfolderCount = 3,
                totalSizeBytes = 12_000_000_000L,
                coverItems = emptyList(),
            ),
            FolderSummary(
                folder = ImportedFolderEntity(
                    id = 2L,
                    name = "音乐现场",
                    sourcePath = "Music",
                    importedAt = 1_700_000_100_000L,
                ),
                videoCount = 0,
                audioCount = 18,
                subfolderCount = 2,
                totalSizeBytes = 2_400_000_000L,
                coverItems = emptyList(),
            ),
            FolderSummary(
                folder = ImportedFolderEntity(
                    id = 3L,
                    name = "纪录片",
                    sourcePath = "Documentaries",
                    importedAt = 1_700_000_200_000L,
                ),
                videoCount = 9,
                audioCount = 0,
                subfolderCount = 1,
                totalSizeBytes = 8_600_000_000L,
                coverItems = emptyList(),
            ),
        )
        return HomeUiState.Ready(
            folders = folders,
            continueCard = ContinueCardState(
                primaryItem = continueItem,
                nextItem = nextItem,
                isResume = true,
                lastPlayedItem = continueItem,
            ),
            recentlyPlayed = listOf(continueItem, nextItem, recentAudio, recentVideo),
            favorites = listOf(recentAudio, recentVideo),
            totalMediaCount = 51,
        )
    }

    private fun sampleFolderState(): FolderUiState {
        val folder = ImportedFolderEntity(
            id = 1L,
            name = "示例文件夹",
            sourcePath = "Movies/Sample",
            importedAt = 1L,
        )
        val items = listOf(
            sampleFolderItem(1L, "晨间片段", MediaType.VIDEO, "晨间片段.mp4", positionMs = 60_000L),
            sampleFolderItem(2L, "夜间配乐", MediaType.AUDIO, "夜间配乐.mp3", isFavorite = true),
            sampleFolderItem(3L, "胶片记录", MediaType.VIDEO, "胶片记录.mkv"),
            sampleFolderItem(4L, "旅行声音", MediaType.AUDIO, "旅行声音.flac", isFavorite = true),
        )
        return FolderUiState(
            isLoading = false,
            folder = folder,
            subfolders = listOf(
                FolderDirectoryNode(
                    path = "第一季",
                    name = "第一季",
                    mediaCount = 6,
                    subfolderCount = 1,
                ),
            ),
            items = items,
            allItems = items,
            totalMediaCount = items.size,
            mediaInDirectoryCount = items.size,
        )
    }

    private fun sampleFolderEmptyState(): FolderUiState = FolderUiState(
        isLoading = false,
        folder = ImportedFolderEntity(
            id = 1L,
            name = "示例文件夹",
            sourcePath = "Movies/Sample",
            importedAt = 1L,
        ),
        totalMediaCount = 0,
        mediaInDirectoryCount = 0,
    )

    private fun sampleFolderItem(
        id: Long,
        title: String,
        mediaType: MediaType,
        fileName: String,
        positionMs: Long = 0L,
        isFavorite: Boolean = false,
    ): MediaItemEntity = makeMediaItem(
        id = id,
        folderId = 1L,
        title = title,
        fileName = fileName,
        mediaType = mediaType,
        relativePath = fileName,
        parentPath = "",
        addedAt = 100L + id,
        durationMs = 180_000L + id * 15_000L,
        sizeBytes = 4_000_000L + id * 1_000_000L,
        positionMs = positionMs,
        isFavorite = isFavorite,
        uri = "content://sample/$id",
    )

    private fun sampleAudioItem(): MediaItemEntity = makeMediaItem(
        id = 2L,
        folderId = 2L,
        title = "夜间配乐",
        fileName = "夜间配乐.mp3",
        mediaType = MediaType.AUDIO,
        relativePath = "夜间配乐.mp3",
        parentPath = "",
        addedAt = 102L,
        durationMs = 210_000L,
        sizeBytes = 6_000_000L,
        positionMs = 82_000L,
        uri = "content://sample/2",
    )

    private fun sampleVideoItem(): MediaItemEntity = makeMediaItem(
        id = 5L,
        folderId = 1L,
        title = "深潜第一集",
        fileName = "深潜第一集.mp4",
        mediaType = MediaType.VIDEO,
        relativePath = "第 1 季/深潜第一集.mp4",
        parentPath = "第 1 季",
        addedAt = 105L,
        durationMs = 2_700_000L,
        sizeBytes = 64_000_000L,
        positionMs = 754_000L,
        lastPlayedAt = 1_700_000_500_000L,
        uri = "content://sample/5",
    )

    private enum class GoldenScreen(val filePrefix: String) {
        HOME("home"),
        FOLDER("folder_grid"),
        SETTINGS("settings_overview"),
        AUDIO("player_audio"),
        TRACK_SELECTION_NO_EXTERNAL("track_selection_no_external"),
        TRACK_SELECTION_LINKED("track_selection_linked_subtitle"),
        VIDEO_CONTROLS("player_video_controls"),
        SPEED_HUD_GUIDE("player_speed_hud_guide"),
        SPEED_HUD_LOCK("player_speed_hud_lock"),
        SEARCH("search"),
        FOLDER_EMPTY("folder_empty"),
        HOME_ERROR("home_error"),
        HOME_RTL("home_rtl"),
    }

    private companion object {
        val BASE_SCREENS: List<GoldenScreen> = listOf(
            GoldenScreen.HOME,
            GoldenScreen.FOLDER,
            GoldenScreen.SETTINGS,
            GoldenScreen.AUDIO,
        )
        val FONT_SCALES: List<Pair<String, Float>> = listOf(
            "1.0" to 1.0f,
            "1.5" to 1.5f,
        )
        val TRACK_FONT_SCALES: List<Pair<String, Float>> = listOf(
            "1.0" to 1.0f,
            "1.5" to 1.5f,
            "2.0" to 2.0f,
        )
        val TRACK_SAMPLE_AUDIO: List<TrackChoice> = listOf(
            TrackChoice(id = "0", label = "中文 · AAC · 立体声", isSelected = true),
            TrackChoice(id = "1", label = "English · AC-3 · 5.1", isSelected = false),
        )
        val TRACK_SAMPLE_SUBTITLES: List<TrackChoice> = listOf(
            TrackChoice(id = null, label = "关闭", isSelected = false),
            TrackChoice(id = "2", label = "中文（简体） · PGS", isSelected = true),
            TrackChoice(id = "3", label = "English · SubRip", isSelected = false),
        )
        const val CLEANUP_TIMEOUT_MS: Long = 5_000L
        val ROBORAZZI_TASK_PROPERTIES: List<String> = listOf(
            "roborazzi.test.record",
            "roborazzi.test.verify",
            "roborazzi.test.compare",
        )
    }
}
