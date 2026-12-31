/*
[INPUT]: 依赖 Compose UI Test（createAndroidComposeRule、onRoot）、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、AndroidX Activity（BackEventCompat、ComponentActivity）、Compose（foundation background/Box/fillMaxSize、runtime CompositionLocalProvider/LaunchedEffect/collectAsState/mutableStateOf、ui Modifier）、navigation.compose（NavHost、rememberNavController、composable）、Roborazzi（captureRoboImage、RoborazziOptions）、OneFrameTheme、domain（AppAppearance、AppThemeMode、AppAccentId、MediaType）、data（AppSettingsRepository、ThumbnailStore、MediaRepository、ImportedFolderEntity、TagEntity、MediaTagCrossRef）、testing（DebugVariantComposeUiRule、makeMediaItem、FakeImportedFolderDao、FakeMediaItemDao、FakeTagDao、cancelAndJoinScope、cancelViewModelScopeAndJoin）、ui.settings（LocalAppSettingsRepository、LocalSettingsVersionName、SettingsRoute、SettingsPage、SettingsPageRequest）、ui.components（AppTopBar、LocalThumbnailStore）、ui.search（SearchRoute、SearchViewModel、SearchHistoryStore、SearchSessionStore、SearchSession）、ui.navigation.PageTransitions、ui.theme（Motion、appDesignPalette）与 NoThumbnailStore
[OUTPUT]: 导出 Q12RedesignScreenshotTest（G-34 侧滑返回跟手验收证据：设置七个类别页返回手势中段浅/深 14 张、外观页返回逐帧（静止/p025/p050/p075/完成概览）浅/深 10 张、搜索页 NavHost 预测式返回中段浅/深 2 张，共 26 张 q12_* PNG 到 app/src/test/screenshots）
[POS]: test/ui/screenshots 的 Q12 侧滑返回跟手批次（G-34）Roborazzi 验收证据测试。经 ComponentActivity.onBackPressedDispatcher 派发真实 BackEventCompat 开始/进度/取消/完成事件驱动 SettingsRoute 与 NavHost 的预测式返回，渲染真实 SettingsRoute 与 SearchRoute；SettingsRoute 经 LocalSettingsVersionName 固定概览版本号为 SCREENSHOT_CURRENT_VERSION_NAME，手势跟手阶段关闭 Compose 自动时钟并推进固定帧数后截图；仅在 Roborazzi record/verify/compare 任务下执行，普通单测经 RuleChain 前置假设跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.screenshots

import android.app.Application
import android.content.Context
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.liyifan.oneframe.data.AppSettingsRepository
import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.data.MediaTagCrossRef
import com.liyifan.oneframe.data.TagEntity
import com.liyifan.oneframe.data.ThumbnailStore
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.testing.FakeImportedFolderDao
import com.liyifan.oneframe.testing.FakeMediaItemDao
import com.liyifan.oneframe.testing.FakeTagDao
import com.liyifan.oneframe.testing.cancelAndJoinScope
import com.liyifan.oneframe.testing.cancelViewModelScopeAndJoin
import com.liyifan.oneframe.testing.makeMediaItem
import com.liyifan.oneframe.ui.components.AppTopBar
import com.liyifan.oneframe.ui.components.LocalThumbnailStore
import com.liyifan.oneframe.ui.navigation.PageTransitions
import com.liyifan.oneframe.ui.search.SearchHistoryStore
import com.liyifan.oneframe.ui.search.SearchRoute
import com.liyifan.oneframe.ui.search.SearchSession
import com.liyifan.oneframe.ui.search.SearchSessionStore
import com.liyifan.oneframe.ui.search.SearchViewModel
import com.liyifan.oneframe.ui.settings.LocalAppSettingsRepository
import com.liyifan.oneframe.ui.settings.LocalSettingsVersionName
import com.liyifan.oneframe.ui.settings.SettingsPage
import com.liyifan.oneframe.ui.settings.SettingsPageRequest
import com.liyifan.oneframe.ui.settings.SettingsRoute
import com.liyifan.oneframe.ui.theme.Motion
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.appDesignPalette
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
class Q12RedesignScreenshotTest {
    private val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val roborazziTaskGate = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val enabled = ROBORAZZI_TASK_PROPERTIES.any { property ->
                    System.getProperty(property) == "true"
                }
                assumeTrue("Q12 截图仅在 Roborazzi record/verify/compare 任务下执行", enabled)
                base.evaluate()
            }
        }
    }

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule)
        .around(roborazziTaskGate)
        .around(composeRule)

    private val roborazziOptions = RoborazziOptions(
        compareOptions = RoborazziOptions.CompareOptions(
            imageComparator = SimpleImageComparator(maxDistance = 0.02F),
            changeThreshold = 0.0001F,
        ),
    )

    private val lightAppearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)
    private val darkAppearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.AMBER)

    private var searchFixture: SearchFixture? = null

    @After
    fun tearDownSearchFixture() {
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
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            Thread.sleep(1L)
        }
        check(cleanupFinished) { "Q12 截图夹具的 viewModelScope 未在 ${CLEANUP_TIMEOUT_MS}ms 内取消完成" }
    }

    @Test
    fun capture_settings_seven_categories_predictive_back_mid_frames_light_and_dark() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = AppSettingsRepository(context)
        val thumbnailStore = ThumbnailStore(context)
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            val settings by repository.settings.collectAsState()
            CompositionLocalProvider(
                LocalAppSettingsRepository provides repository,
                LocalThumbnailStore provides thumbnailStore,
                LocalSettingsVersionName provides SCREENSHOT_CURRENT_VERSION_NAME,
            ) {
                OneFrameTheme(appearance = appearance) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        SettingsRoute(onBack = {})
                    }
                }
            }
        }
        composeRule.waitForIdle()
        settingsCategories.forEach { (slug, page) ->
            composeRule.runOnUiThread { SettingsPageRequest.request(page) }
            composeRule.waitForIdle()
            composeRule.mainClock.advanceTimeBy(1_000)
            composeRule.waitForIdle()
            dispatchBackStarted()
            dispatchBackProgress(0.5f)
            captureLightAndDark("q12_settings_${slug}_back_p050", appearanceSetter = { appearance = it })
            resumeAutoAdvance()
            composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
            composeRule.mainClock.advanceTimeBy(1_000)
            composeRule.waitForIdle()
        }
    }

    @Test
    fun capture_settings_appearance_back_frame_sequence_light_and_dark() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = AppSettingsRepository(context)
        val thumbnailStore = ThumbnailStore(context)
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            val settings by repository.settings.collectAsState()
            CompositionLocalProvider(
                LocalAppSettingsRepository provides repository,
                LocalThumbnailStore provides thumbnailStore,
                LocalSettingsVersionName provides SCREENSHOT_CURRENT_VERSION_NAME,
            ) {
                OneFrameTheme(appearance = appearance) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        SettingsRoute(onBack = {})
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.runOnUiThread { SettingsPageRequest.request(SettingsPage.APPEARANCE) }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        captureLightAndDark("q12_settings_appearance_back_frame0_rest", appearanceSetter = { appearance = it })
        dispatchBackStarted()
        listOf(0.25f to "frame1_p025", 0.5f to "frame2_p050", 0.75f to "frame3_p075").forEach { (progress, label) ->
            dispatchBackProgress(progress)
            captureLightAndDark("q12_settings_appearance_back_$label", appearanceSetter = { appearance = it })
        }
        resumeAutoAdvance()
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        captureLightAndDark("q12_settings_appearance_back_frame4_completed", appearanceSetter = { appearance = it })
    }

    @Test
    fun capture_search_predictive_back_mid_frames_light_and_dark() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fixture = createSearchFixture()
        searchFixture = fixture
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            SearchPredictiveBackStage(fixture = fixture, appearance = appearance, context = context)
        }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        dispatchBackStarted()
        dispatchBackProgress(0.5f)
        captureLightAndDark("q12_search_back_p050", appearanceSetter = { appearance = it })
        resumeAutoAdvance()
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.dispatchOnBackCancelled() }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
    }

    @Composable
    private fun SearchPredictiveBackStage(
        fixture: SearchFixture,
        appearance: AppAppearance,
        context: Context,
    ) {
        CompositionLocalProvider(LocalThumbnailStore provides NoThumbnailStore(context)) {
            OneFrameTheme(appearance = appearance) {
                val navController = rememberNavController()
                LaunchedEffect(Unit) { navController.navigate("search") }
                val pageTransitions = remember {
                    PageTransitions(
                        enterOffsetPx = 8,
                        exitOffsetPx = 4,
                        enterSpec = Motion.Enter.spec,
                        exitSpec = Motion.Exit.spec,
                    )
                }
                PredictiveBackNavHost(navController, pageTransitions, fixture)
            }
        }
    }

    @Composable
    private fun PredictiveBackNavHost(
        navController: NavHostController,
        pageTransitions: PageTransitions,
        fixture: SearchFixture,
    ) {
        NavHost(
            navController = navController,
            startDestination = "library",
            enterTransition = {
                pageTransitions.enterRouteTransition(
                    initialState.destination.route,
                    targetState.destination.route,
                    pageTransitions.enterPageTransition(),
                )
            },
            exitTransition = {
                pageTransitions.exitRouteTransition(
                    initialState.destination.route,
                    targetState.destination.route,
                    pageTransitions.exitPageTransition(),
                )
            },
            popEnterTransition = {
                pageTransitions.enterRouteTransition(
                    initialState.destination.route,
                    targetState.destination.route,
                    pageTransitions.enterPageTransition(),
                )
            },
            popExitTransition = {
                pageTransitions.exitRouteTransition(
                    initialState.destination.route,
                    targetState.destination.route,
                    pageTransitions.exitPageTransition(),
                )
            },
        ) {
            composable("library") {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(appDesignPalette.bg),
                ) {
                    AppTopBar(title = "媒体库")
                }
            }
            composable("search") {
                SearchRoute(
                    viewModel = fixture.viewModel,
                    onBack = { navController.popBackStack() },
                    onPlayItem = {},
                    onImportClick = {},
                    onOpenHidden = {},
                )
            }
        }
    }

    private fun dispatchBackStarted() {
        composeRule.mainClock.autoAdvance = false
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.dispatchOnBackStarted(
                BackEventCompat(0f, 0f, 0f, BackEventCompat.EDGE_LEFT),
            )
        }
        advanceGestureFrames()
    }

    private fun dispatchBackProgress(progress: Float) {
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.dispatchOnBackProgressed(
                BackEventCompat(240f, 1200f, progress, BackEventCompat.EDGE_LEFT),
            )
        }
        advanceGestureFrames()
    }

    /** 手势跟手阶段关闭自动时钟，只推进固定帧数，让 snapshotFlow 的 seekTo 与重组在确定的虚拟时刻落定。 */
    private fun advanceGestureFrames() {
        repeat(GESTURE_SETTLE_FRAMES) {
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
        }
    }

    private fun resumeAutoAdvance() {
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
    }

    private fun captureLightAndDark(
        namePrefix: String,
        appearanceSetter: (AppAppearance) -> Unit,
    ) {
        composeRule.runOnUiThread { appearanceSetter(lightAppearance) }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(THEME_SETTLE_MS)
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            filePath = "${namePrefix}_light_w400dp.png",
            roborazziOptions = roborazziOptions,
        )
        composeRule.runOnUiThread { appearanceSetter(darkAppearance) }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(THEME_SETTLE_MS)
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            filePath = "${namePrefix}_dark_w400dp.png",
            roborazziOptions = roborazziOptions,
        )
    }

    private class SearchFixture(
        val viewModel: SearchViewModel,
        val externalScope: CoroutineScope,
    )

    private fun createSearchFixture(): SearchFixture {
        val testDispatcher = UnconfinedTestDispatcher(TestCoroutineScheduler())
        val externalScope = CoroutineScope(SupervisorJob() + testDispatcher)
        val mediaDao = FakeMediaItemDao(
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
            ),
        )
        val folderDao = FakeImportedFolderDao(
            initial = listOf(
                ImportedFolderEntity(
                    id = 1L,
                    name = "电影收藏",
                    sourcePath = "Movies",
                    importedAt = 1_700_000_000_000L,
                ),
            ),
            mediaDao = mediaDao,
        )
        val repository = MediaRepository(
            folderDao = folderDao,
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

    private companion object {
        const val CLEANUP_TIMEOUT_MS: Long = 5_000L
        const val GESTURE_SETTLE_FRAMES: Int = 2
        const val THEME_SETTLE_MS: Long = 500L

        val ROBORAZZI_TASK_PROPERTIES: List<String> = listOf(
            "roborazzi.test.record",
            "roborazzi.test.verify",
            "roborazzi.test.compare",
        )

        val settingsCategories: List<Pair<String, SettingsPage>> = listOf(
            "appearance" to SettingsPage.APPEARANCE,
            "playback" to SettingsPage.PLAYBACK,
            "gestures" to SettingsPage.GESTURES,
            "subtitles" to SettingsPage.SUBTITLES,
            "library" to SettingsPage.LIBRARY,
            "updates" to SettingsPage.UPDATES,
            "about" to SettingsPage.ABOUT,
        )
    }
}
