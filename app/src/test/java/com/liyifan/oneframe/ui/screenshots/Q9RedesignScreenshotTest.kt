/*
[INPUT]: 依赖 Compose UI Test（createComposeRule、onRoot、onNodeWithText、onNodeWithTag、performTouchInput、assertDoesNotExist/assertExists）、Roborazzi（captureRoboImage、RoborazziOptions）、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Application/Context/SharedPreferences、Compose foundation（background、Box、Column、fillMaxSize、fillMaxWidth、padding、height）、runtime（CompositionLocalProvider、mutableStateOf、getValue/setValue）、ui（Modifier、geometry.Offset、unit.dp）、testing.DebugVariantComposeUiRule、ui.components（AppTopBar、AppCardContainer）、ui.navigation（CurrentAppRoute、Routes）、ui.settings（CurrentSettingsPage、LocalAppSettingsRepository、SettingsPage、SettingsPageRequest）、ui.theme（AppSpacing、AppTextStyles、OneFrameTheme、appDesignPalette）、ui.update（LocalUpdateManager、UPDATE_BANNER_CARD_TAG、UpdateBannerDismissState、UpdatePromptHost、UpdateSettingsCard、UpdateStatusBannerHost）、update（UpdateManager、UpdateUiState、UpdateErrorKind、UpdateDownloadSessionStore、UpdateDownloadSession、UpdateDownloadSessionState、UpdateDownloadFiles、UpdateDownloader）与测试替身 FakeHttpTransport/CountingReleaseSource
[OUTPUT]: 导出 Q9RedesignScreenshotTest（Q9 反馈批次 G-23–G-28 浅深证据截图：G-23 横幅三态/已取消重新下载/等待 Wi-Fi/下载中/就绪 × 浅深、G-25 软件更新页等待 Wi-Fi 与离线态 × 浅深、G-28 断网检查失败错误态与重试 × 浅深、G-26 软件更新页内不显示横幅 × 浅深、G-27 横幅滑动关闭逐帧（静止/拖动/松手飞出/淡出消失）× 浅深，输出 q9_* PNG 到 app/src/test/screenshots）
[POS]: test/ui/screenshots 的 Q9 更新流程批次 Roborazzi 验收证据测试。仅在 Roborazzi record/verify/compare 任务下执行，普通单测经 RuleChain 前置假设跳过；复用真实 AppTopBar、UpdateStatusBannerHost、UpdateSettingsCard、UpdatePromptHost 与 UpdateManager。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.screenshots

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.liyifan.oneframe.data.AppSettingsRepository
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.components.AppCardContainer
import com.liyifan.oneframe.ui.components.AppTopBar
import com.liyifan.oneframe.ui.navigation.CurrentAppRoute
import com.liyifan.oneframe.ui.navigation.Routes
import com.liyifan.oneframe.ui.settings.CurrentSettingsPage
import com.liyifan.oneframe.ui.settings.LocalAppSettingsRepository
import com.liyifan.oneframe.ui.settings.SettingsPage
import com.liyifan.oneframe.ui.settings.SettingsPageRequest
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.update.LocalUpdateManager
import com.liyifan.oneframe.ui.update.UPDATE_BANNER_CARD_TAG
import com.liyifan.oneframe.ui.update.UpdateBannerDismissState
import com.liyifan.oneframe.ui.update.UpdatePromptHost
import com.liyifan.oneframe.ui.update.UpdateSettingsCard
import com.liyifan.oneframe.ui.update.UpdateStatusBannerHost
import com.liyifan.oneframe.update.CountingReleaseSource
import com.liyifan.oneframe.update.FakeHttpTransport
import com.liyifan.oneframe.update.UpdateDownloadSessionKeys
import com.liyifan.oneframe.update.UpdateDownloader
import com.liyifan.oneframe.update.UpdateErrorKind
import com.liyifan.oneframe.update.UpdateManager
import com.liyifan.oneframe.update.UpdateUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class Q9RedesignScreenshotTest {
    private val composeRule = createComposeRule()
    private lateinit var context: Context
    private lateinit var preferences: SharedPreferences
    private lateinit var updatesDirectory: File
    private var manager: UpdateManager? = null

    private val roborazziTaskGate = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val enabled = ROBORAZZI_TASK_PROPERTIES.any { property ->
                    System.getProperty(property) == "true"
                }
                assumeTrue("Q9 反馈截图仅在 Roborazzi record/verify/compare 任务下执行", enabled)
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

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        preferences = context.getSharedPreferences(UpdateDownloadSessionKeys.PREFERENCES_NAME, Context.MODE_PRIVATE)
        preferences.edit().clear().commit()
        updatesDirectory = File(context.filesDir, UpdateDownloader.UPDATES_DIRECTORY)
        updatesDirectory.deleteRecursively()
        updatesDirectory.mkdirs()
        CurrentAppRoute.route = null
        CurrentSettingsPage.page = null
        SettingsPageRequest.consume()
        UpdateBannerDismissState.dismissedKey = null
    }

    @After
    fun tearDown() {
        manager?.release()
        manager = null
        preferences.edit().clear().commit()
        updatesDirectory.deleteRecursively()
        CurrentAppRoute.route = null
        CurrentSettingsPage.page = null
        SettingsPageRequest.consume()
        UpdateBannerDismissState.dismissedKey = null
    }

    @Suppress("UNCHECKED_CAST")
    private fun overrideManagerState(manager: UpdateManager, transform: (UpdateUiState) -> UpdateUiState) {
        val stateField = UpdateManager::class.java.getDeclaredField("_state")
        stateField.isAccessible = true
        val stateFlow = stateField.get(manager) as MutableStateFlow<UpdateUiState>
        stateFlow.value = transform(stateFlow.value)
    }

    private fun createManager(transform: (UpdateUiState) -> UpdateUiState): UpdateManager {
        val created = UpdateManager(
            context = context,
            releaseSource = CountingReleaseSource(),
            downloader = UpdateDownloader(context, FakeHttpTransport(emptyList())),
        )
        manager = created
        runBlocking { created.downloadForegroundSpec() }
        overrideManagerState(created) {
            transform(it.copy(currentVersionName = "0.11.46", needsInstallPermission = false))
        }
        return created
    }

    private fun capturePair(prefix: String) {
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            filePath = "${prefix}_light_w400dp.png",
            roborazziOptions = roborazziOptions,
        )
        currentTheme?.let { setTheme ->
            composeRule.runOnUiThread { setTheme(darkAppearance) }
            composeRule.waitForIdle()
            composeRule.onRoot().captureRoboImage(
                filePath = "${prefix}_dark_w400dp.png",
                roborazziOptions = roborazziOptions,
            )
        }
    }

    private var currentTheme: ((AppAppearance) -> Unit)? = null

    private fun captureBannerScenario(stateTransform: (UpdateUiState) -> UpdateUiState, prefix: String) {
        val created = createManager(stateTransform)
        CurrentAppRoute.route = Routes.HOME
        var appearance by mutableStateOf(lightAppearance)
        currentTheme = { appearance = it }
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                CompositionLocalProvider(LocalUpdateManager provides created) {
                    Box(Modifier.fillMaxSize()) {
                        Column(Modifier.fillMaxSize().background(appDesignPalette.bg)) {
                            AppTopBar(title = "媒体库", onBack = null)
                            Box(Modifier.padding(horizontal = AppSpacing.screenHorizontal)) {
                                AppCardContainer(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "继续播放",
                                        style = AppTextStyles.heading,
                                        color = appDesignPalette.textPrimary,
                                    )
                                    Text(
                                        text = "最近播放与已导入文件夹",
                                        style = AppTextStyles.caption,
                                        color = appDesignPalette.textSecondary,
                                        modifier = Modifier.padding(top = AppSpacing.tightGap),
                                    )
                                }
                            }
                        }
                        UpdateStatusBannerHost(created)
                    }
                }
            }
        }
        composeRule.waitForIdle()
        capturePair(prefix)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_g23_banner_cancelled_offer() {
        captureBannerScenario({ state ->
            state.copy(
                availableVersionName = "99.0.0",
                downloading = false,
                waitingForWifi = false,
                downloadProgress = null,
                errorKind = null,
                errorMessage = null,
                readyVersionName = null,
            )
        }, "q9_g23_banner_cancelled")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_g23_banner_waiting_wifi() {
        captureBannerScenario({ state ->
            state.copy(
                availableVersionName = "99.0.0",
                downloading = false,
                waitingForWifi = true,
                downloadProgress = null,
                errorKind = null,
                errorMessage = null,
                readyVersionName = null,
            )
        }, "q9_g23_banner_waiting_wifi")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_g23_banner_downloading() {
        captureBannerScenario({ state ->
            state.copy(
                availableVersionName = "99.0.0",
                downloading = true,
                downloadProgress = 0.42f,
                waitingForWifi = false,
                errorKind = null,
                errorMessage = null,
                readyVersionName = null,
            )
        }, "q9_g23_banner_downloading")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_g23_banner_ready() {
        captureBannerScenario({ state ->
            state.copy(
                availableVersionName = "99.0.0",
                downloading = false,
                waitingForWifi = false,
                downloadProgress = null,
                errorKind = null,
                errorMessage = null,
                readyVersionName = "99.0.0",
                promptSuspended = true,
            )
        }, "q9_g23_banner_ready")
    }

    private fun captureSettingsScenario(
        stateTransform: (UpdateUiState) -> UpdateUiState,
        prefix: String,
        withBannerHost: Boolean = false,
        route: String = Routes.SETTINGS,
        updatesPage: Boolean = true,
    ) {
        val created = createManager(stateTransform)
        CurrentAppRoute.route = route
        CurrentSettingsPage.page = if (updatesPage) SettingsPage.UPDATES else null
        var appearance by mutableStateOf(lightAppearance)
        currentTheme = { appearance = it }
        val settingsRepository = AppSettingsRepository(context.applicationContext)
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                CompositionLocalProvider(
                    LocalUpdateManager provides created,
                    LocalAppSettingsRepository provides settingsRepository,
                ) {
                    Box(Modifier.fillMaxSize().background(appDesignPalette.bg)) {
                        Column(Modifier.fillMaxSize()) {
                            AppTopBar(title = "软件更新", onBack = {})
                            Box(Modifier.padding(horizontal = AppSpacing.screenHorizontal)) {
                                UpdateSettingsCard(created)
                            }
                        }
                        if (withBannerHost) {
                            UpdateStatusBannerHost(created)
                            UpdatePromptHost(created)
                        } else {
                            UpdatePromptHost(created)
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        capturePair(prefix)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_g25_settings_waiting_wifi() {
        captureSettingsScenario({ state ->
            state.copy(
                availableVersionName = "99.0.0",
                waitingForWifi = true,
                downloading = false,
                downloadProgress = null,
                errorKind = null,
                errorMessage = null,
                readyVersionName = null,
            )
        }, "q9_g25_settings_waiting_wifi")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_g25_settings_offline() {
        captureSettingsScenario({ state ->
            state.copy(offlineMode = true, needsInstallPermission = false)
        }, "q9_g25_settings_offline")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_g28_check_failed() {
        captureSettingsScenario({ state ->
            state.copy(
                checking = false,
                availableVersionName = null,
                downloading = false,
                waitingForWifi = false,
                lastCheckedAtMs = 1_700_000_000_000L,
                errorKind = UpdateErrorKind.CHECK_FAILED,
                errorMessage = "检查更新失败，请稍后重试",
                errorDetail = null,
                errorDetailKind = UpdateErrorKind.RETRY_LATER,
            )
        }, "q9_g28_check_failed")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_g26_updates_page_hides_banner_while_downloading() {
        captureSettingsScenario({ state ->
            state.copy(
                availableVersionName = "99.0.0",
                downloading = true,
                downloadProgress = 0.42f,
                waitingForWifi = false,
                errorKind = null,
                errorMessage = null,
                readyVersionName = null,
            )
        }, "q9_g26_updates_page_no_banner", withBannerHost = true)
    }

    private fun captureSwipeFrames(suffix: String, theme: AppAppearance) {
        val created = createManager { state ->
            state.copy(
                availableVersionName = "99.0.0",
                downloading = false,
                waitingForWifi = true,
                downloadProgress = null,
                errorKind = null,
                errorMessage = null,
                readyVersionName = null,
            )
        }
        CurrentAppRoute.route = Routes.HOME
        composeRule.setContent {
            OneFrameTheme(appearance = theme, fontScale = 1f) {
                CompositionLocalProvider(LocalUpdateManager provides created) {
                    Box(Modifier.fillMaxSize().background(appDesignPalette.bg)) {
                        Column(Modifier.fillMaxSize()) {
                            AppTopBar(title = "媒体库", onBack = null)
                            Box(Modifier.padding(horizontal = AppSpacing.screenHorizontal)) {
                                AppCardContainer(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "继续播放",
                                        style = AppTextStyles.heading,
                                        color = appDesignPalette.textPrimary,
                                    )
                                }
                            }
                        }
                        UpdateStatusBannerHost(created)
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("发现新版本 v99.0.0").assertExists()
        recordSwipeFrames(suffix)
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("发现新版本 v99.0.0").assertDoesNotExist()
    }

    private fun recordSwipeFrames(suffix: String) {
        val capture = { name: String ->
            composeRule.onRoot().captureRoboImage(
                filePath = "q9_g27_${name}_${suffix}_w400dp.png",
                roborazziOptions = roborazziOptions,
            )
        }
        capture("frame0_rest")
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithTag(UPDATE_BANNER_CARD_TAG).performTouchInput {
            down(center)
            moveBy(Offset(-70f, 0f))
        }
        composeRule.mainClock.advanceTimeByFrame()
        capture("frame1_drag")
        composeRule.onNodeWithTag(UPDATE_BANNER_CARD_TAG).performTouchInput {
            moveBy(Offset(-160f, 0f))
        }
        composeRule.mainClock.advanceTimeByFrame()
        capture("frame2_drag_past_threshold")
        composeRule.onNodeWithTag(UPDATE_BANNER_CARD_TAG).performTouchInput { up() }
        composeRule.mainClock.advanceTimeBy(60L)
        composeRule.mainClock.advanceTimeByFrame()
        capture("frame3_fly_out_t060")
        composeRule.mainClock.advanceTimeBy(180L)
        composeRule.mainClock.advanceTimeByFrame()
        capture("frame4_dismissed_t240")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_g27_banner_swipe_frames_light() {
        captureSwipeFrames("light", lightAppearance)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_g27_banner_swipe_frames_dark() {
        captureSwipeFrames("dark", darkAppearance)
    }

    private companion object {
        val ROBORAZZI_TASK_PROPERTIES: List<String> = listOf(
            "roborazzi.test.record",
            "roborazzi.test.verify",
            "roborazzi.test.compare",
        )
    }
}
