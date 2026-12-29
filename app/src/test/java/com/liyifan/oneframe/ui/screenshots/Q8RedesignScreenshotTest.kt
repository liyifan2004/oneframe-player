/*
[INPUT]: 依赖 Compose UI Test（createComposeRule、onRoot、onNodeWithText、assertDoesNotExist/assertExists）、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Roborazzi（captureRoboImage、RoborazziOptions）、Application、Context、SharedPreferences、Compose foundation（background、Box、fillMaxSize、fillMaxWidth、padding）、runtime（CompositionLocalProvider、getValue、mutableFloatStateOf、mutableStateOf、remember、setValue）、ui（Alignment、Modifier、unit.dp）、Material3.Text、OneFrameTheme、domain（AbRepeatState、AppAccentId、AppAppearance、AppThemeMode）、testing.DebugVariantComposeUiRule、ui.navigation（CurrentAppRoute、RootTab、RootTabShell、Routes）、ui.settings（CurrentSettingsPage、LocalAppSettingsRepository、SettingsPage、SettingsPageRequest）、ui.theme（AppSpacing、AppTextStyles、MediaOverlayTokens、OneFrameTheme、appDesignPalette）、ui.player（PlayerUnifiedSeekBar、PlayerGestureProgressBubble）、ui.update（LocalUpdateManager、UpdateBannerDismissState、UpdateStatusBannerHost、bannerKey）、update（UpdateDownloadSessionStore、UpdateDownloadSession、UpdateDownloadSessionState、UpdateDownloadFiles、UpdateDownloader、UpdateManager、UpdateReadyPackageVerifier、UpdateGlobalBannerKind、UpdateUiState）、同包 ScreenshotVersionFixture 与测试替身 FakeHttpTransport/CountingReleaseSource
[OUTPUT]: 导出 Q8RedesignScreenshotTest（Q8 反馈批次 G-20–G-22 浅深证据截图 14 张：G-20 下载中导航条上边界 2dp 细线 2 张 + 完成无细线 2 张；G-21 更新提示出现 2 张 + 无操作 5 秒自动收起后（横幅消失且底部细线出现）2 张；G-22 手势气泡三态（临时倍速 / 逐秒位移 / 双击累加）浅深 6 张，输出 q8_* PNG 到 app/src/test/screenshots）
[POS]: test/ui/screenshots 的 Q8 反馈批次 Roborazzi 验收证据测试。仅在 Roborazzi record/verify/compare 任务下执行，普通单测经 RuleChain 前置假设跳过；复用真实 RootTabShell、UpdateStatusBannerHost、UpdateManager 与 PlayerUnifiedSeekBar。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.screenshots

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.liyifan.oneframe.data.AppSettingsRepository
import com.liyifan.oneframe.domain.AbRepeatState
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.navigation.CurrentAppRoute
import com.liyifan.oneframe.ui.navigation.RootTab
import com.liyifan.oneframe.ui.navigation.RootTabShell
import com.liyifan.oneframe.ui.navigation.Routes
import com.liyifan.oneframe.ui.player.PlayerGestureProgressBubble
import com.liyifan.oneframe.ui.player.PlayerUnifiedSeekBar
import com.liyifan.oneframe.ui.settings.CurrentSettingsPage
import com.liyifan.oneframe.ui.settings.LocalAppSettingsRepository
import com.liyifan.oneframe.ui.settings.SettingsPageRequest
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.update.LocalUpdateManager
import com.liyifan.oneframe.ui.update.UPDATE_BOTTOM_PROGRESS_TAG
import com.liyifan.oneframe.ui.update.UpdateBannerDismissState
import com.liyifan.oneframe.ui.update.UpdateStatusBannerHost
import com.liyifan.oneframe.ui.update.bannerKey
import com.liyifan.oneframe.update.CountingReleaseSource
import com.liyifan.oneframe.update.FakeHttpTransport
import com.liyifan.oneframe.update.UpdateDownloadFiles
import com.liyifan.oneframe.update.UpdateDownloadSession
import com.liyifan.oneframe.update.UpdateDownloadSessionKeys
import com.liyifan.oneframe.update.UpdateDownloadSessionState
import com.liyifan.oneframe.update.UpdateDownloadSessionStore
import com.liyifan.oneframe.update.UpdateDownloader
import com.liyifan.oneframe.update.UpdateGlobalBannerKind
import com.liyifan.oneframe.update.UpdateManager
import com.liyifan.oneframe.update.UpdateReadyPackageVerifier
import com.liyifan.oneframe.update.UpdateUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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
class Q8RedesignScreenshotTest {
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
                assumeTrue("Q8 反馈截图仅在 Roborazzi record/verify/compare 任务下执行", enabled)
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

    private fun createDownloadingManager(): UpdateManager {
        val tempFile = UpdateDownloadFiles.tempFile(updatesDirectory, "99.0.0")
        tempFile.writeBytes(ByteArray(42) { 1 })
        UpdateDownloadSessionStore(preferences).save(
            UpdateDownloadSession(
                versionName = "99.0.0",
                apkUrl = "https://github.com/liyifan2004/oneframe-player/releases/download/v99.0.0/app-release.apk",
                expectedTotalBytes = 100L,
                resumeValidator = "\"etag-1\"",
                requireUnmetered = true,
                state = UpdateDownloadSessionState.IN_PROGRESS,
            ),
        )
        val created = UpdateManager(
            context = context,
            releaseSource = CountingReleaseSource(),
            downloader = UpdateDownloader(context, FakeHttpTransport(emptyList())),
        )
        pinUpdateManagerVersion(created)
        manager = created
        runBlocking {
            withTimeout(5_000L) {
                created.state.first { it.downloading && it.downloadProgress != null }
            }
        }
        return created
    }

    private fun createReadyManager(): UpdateManager {
        val apkFile = File(updatesDirectory, "update-99.0.0.apk").apply { writeBytes(ByteArray(12) { 3 }) }
        val store = UpdateDownloadSessionStore(preferences)
        store.save(
            UpdateDownloadSession(
                versionName = "99.0.0",
                apkUrl = "https://github.com/liyifan2004/oneframe-player/releases/download/v99.0.0/app-release.apk",
                expectedTotalBytes = apkFile.length(),
                resumeValidator = "",
                requireUnmetered = true,
                state = UpdateDownloadSessionState.VERIFIED,
                verifiedLength = apkFile.length(),
                verifiedLastModifiedMs = apkFile.lastModified(),
            ),
        )
        preferences.edit()
            .putString("ready_version", "99.0.0")
            .putString("ready_apk_path", apkFile.absolutePath)
            .commit()
        val created = UpdateManager(
            context = context,
            releaseSource = CountingReleaseSource(),
            downloader = UpdateDownloader(context, FakeHttpTransport(emptyList())),
            readyPackageVerifierOverride = UpdateReadyPackageVerifier(
                context = context,
                sessionStore = store,
                apkValidator = { _, _ -> },
            ),
        )
        pinUpdateManagerVersion(created)
        manager = created
        runBlocking {
            withTimeout(5_000L) {
                created.state.first { it.readyVersionName == "99.0.0" }
            }
        }
        return created
    }

    @Suppress("UNCHECKED_CAST")
    private fun overrideManagerState(manager: UpdateManager, transform: (UpdateUiState) -> UpdateUiState) {
        val stateField = UpdateManager::class.java.getDeclaredField("_state")
        stateField.isAccessible = true
        val stateFlow = stateField.get(manager) as kotlinx.coroutines.flow.MutableStateFlow<UpdateUiState>
        stateFlow.value = transform(stateFlow.value)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_g20_downloading_line_light_and_dark() {
        val created = createDownloadingManager()
        CurrentAppRoute.route = Routes.HOME
        UpdateBannerDismissState.dismissedKey = bannerKey(UpdateGlobalBannerKind.DOWNLOADING, created.state.value)
        var currentAppearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = currentAppearance, fontScale = 1f) {
                CompositionLocalProvider(LocalUpdateManager provides created) {
                    RootTabShell(
                        currentTab = RootTab.LIBRARY,
                        onTabSelected = {},
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(appDesignPalette.bg),
                        ) {
                            Text(
                                text = "媒体库",
                                style = AppTextStyles.title,
                                color = appDesignPalette.textPrimary,
                                modifier = Modifier.padding(AppSpacing.screenHorizontal),
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(UPDATE_BOTTOM_PROGRESS_TAG).assertExists()
        composeRule.onRoot().captureRoboImage(
            filePath = "q8_g20_downloading_line_light_w400dp.png",
            roborazziOptions = roborazziOptions,
        )
        composeRule.runOnUiThread { currentAppearance = darkAppearance }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            filePath = "q8_g20_downloading_line_dark_w400dp.png",
            roborazziOptions = roborazziOptions,
        )
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_g20_completed_no_line_light_and_dark() {
        val created = createReadyManager()
        overrideManagerState(created) {
            it.copy(promptSuspended = true, promptDismissed = false, needsInstallPermission = false)
        }
        CurrentAppRoute.route = Routes.HOME
        UpdateBannerDismissState.dismissedKey = null
        var currentAppearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = currentAppearance, fontScale = 1f) {
                CompositionLocalProvider(LocalUpdateManager provides created) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        RootTabShell(
                            currentTab = RootTab.LIBRARY,
                            onTabSelected = {},
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(appDesignPalette.bg),
                            ) {
                                Text(
                                    text = "媒体库",
                                    style = AppTextStyles.title,
                                    color = appDesignPalette.textPrimary,
                                    modifier = Modifier.padding(AppSpacing.screenHorizontal),
                                )
                            }
                        }
                        UpdateStatusBannerHost(created)
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(UPDATE_BOTTOM_PROGRESS_TAG).assertDoesNotExist()
        composeRule.onNodeWithText("新版本 v99.0.0 已下载完成").assertExists()
        composeRule.onRoot().captureRoboImage(
            filePath = "q8_g20_completed_no_line_light_w400dp.png",
            roborazziOptions = roborazziOptions,
        )
        composeRule.runOnUiThread { currentAppearance = darkAppearance }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            filePath = "q8_g20_completed_no_line_dark_w400dp.png",
            roborazziOptions = roborazziOptions,
        )
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_g21_banner_visible_and_auto_collapsed_light_and_dark() {
        val created = createDownloadingManager()
        CurrentAppRoute.route = Routes.HOME
        var currentAppearance by mutableStateOf(lightAppearance)
        setHomeWithBannerHost(created) { currentAppearance }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("正在下载新版本 v99.0.0").assertExists()
        composeRule.onNodeWithTag(UPDATE_BOTTOM_PROGRESS_TAG).assertDoesNotExist()
        captureImage("q8_g21_banner_visible_light_w400dp.png")
        freezeSwitchTheme(
            appearance = darkAppearance,
            apply = { currentAppearance = it },
        )
        captureImage("q8_g21_banner_visible_dark_w400dp.png")

        composeRule.mainClock.advanceTimeBy(5_400L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("正在下载新版本 v99.0.0").assertDoesNotExist()
        composeRule.onNodeWithTag(UPDATE_BOTTOM_PROGRESS_TAG).assertExists()
        captureImage("q8_g21_banner_auto_collapsed_dark_w400dp.png")
        freezeSwitchTheme(
            appearance = lightAppearance,
            apply = { currentAppearance = it },
        )
        captureImage("q8_g21_banner_auto_collapsed_light_w400dp.png")
    }

    private fun setHomeWithBannerHost(created: UpdateManager, appearance: () -> AppAppearance) {
        val settingsRepository = AppSettingsRepository(context.applicationContext)
        composeRule.setContent {
            OneFrameTheme(appearance = appearance(), fontScale = 1f) {
                CompositionLocalProvider(
                    LocalUpdateManager provides created,
                    LocalAppSettingsRepository provides settingsRepository,
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        RootTabShell(
                            currentTab = RootTab.LIBRARY,
                            onTabSelected = {},
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(appDesignPalette.bg),
                            ) {
                                Text(
                                    text = "媒体库",
                                    style = AppTextStyles.title,
                                    color = appDesignPalette.textPrimary,
                                    modifier = Modifier.padding(AppSpacing.screenHorizontal),
                                )
                            }
                        }
                        UpdateStatusBannerHost(created)
                    }
                }
            }
        }
    }

    private fun captureImage(fileName: String) {
        composeRule.onRoot().captureRoboImage(
            filePath = fileName,
            roborazziOptions = roborazziOptions,
        )
    }

    private fun freezeSwitchTheme(appearance: AppAppearance, apply: (AppAppearance) -> Unit) {
        composeRule.runOnUiThread { apply(appearance) }
        composeRule.waitForIdle()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_g22_speed_bubble_light_and_dark() {
        captureGestureBubble(
            bubble = PlayerGestureProgressBubble.TemporarySpeed(2f),
            positionMs = 1_184_000L,
            expectedText = "2.0\u00D7",
            fileNameTemplate = "q8_g22_speed_bubble_{theme}_w400dp.png",
        )
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_g22_step_seek_bubble_light_and_dark() {
        captureGestureBubble(
            bubble = PlayerGestureProgressBubble.SeekAccumulation(-3_000L),
            positionMs = 710_400L,
            expectedText = "\u22123s",
            fileNameTemplate = "q8_g22_step_seek_bubble_{theme}_w400dp.png",
        )
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_g22_double_tap_bubble_light_and_dark() {
        captureGestureBubble(
            bubble = PlayerGestureProgressBubble.SeekAccumulation(10_000L),
            positionMs = 710_400L,
            expectedText = "+10s",
            fileNameTemplate = "q8_g22_double_tap_bubble_{theme}_w400dp.png",
        )
    }

    private fun captureGestureBubble(
        bubble: PlayerGestureProgressBubble,
        positionMs: Long,
        expectedText: String,
        fileNameTemplate: String,
    ) {
        var currentAppearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = currentAppearance, fontScale = 1f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MediaOverlayTokens.SubtitlePreviewBackground),
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 26.dp),
                    ) {
                        PlayerUnifiedSeekBar(
                            expanded = false,
                            expansion = remember { mutableFloatStateOf(0f) },
                            positionMs = { positionMs },
                            bufferedPositionMs = { positionMs },
                            durationMs = { 2_368_000L },
                            isScrubbing = false,
                            onScrubStart = {},
                            onScrub = {},
                            onScrubEnd = {},
                            onScrubCancel = {},
                            darkOverlay = true,
                            onAccessibilitySeek = null,
                            scrubPreview = null,
                            keyboardSeekStepMs = 10_000L,
                            abRepeatState = AbRepeatState(),
                            abRepeatEnabled = false,
                            markerColor = MediaOverlayTokens.OverlayTextPrimary,
                            gestureBubble = bubble,
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(expectedText).assertExists()
        listOf(
            lightAppearance to "light",
            darkAppearance to "dark",
        ).forEach { (nextAppearance, themeKey) ->
            composeRule.runOnUiThread { currentAppearance = nextAppearance }
            composeRule.waitForIdle()
            composeRule.onRoot().captureRoboImage(
                filePath = fileNameTemplate.replace("{theme}", themeKey),
                roborazziOptions = roborazziOptions,
            )
        }
    }

    private companion object {
        val ROBORAZZI_TASK_PROPERTIES: List<String> = listOf(
            "roborazzi.test.record",
            "roborazzi.test.verify",
            "roborazzi.test.compare",
        )
    }
}
