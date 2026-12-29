/*
[INPUT]: 依赖 Compose UI Test（createComposeRule、onRoot、onNodeWithText、assertDoesNotExist）、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Roborazzi（captureRoboImage、RoborazziOptions）、OneFrameTheme、domain（AppAccentId、AppAppearance、AppThemeMode）、ui.navigation（CurrentAppRoute、RootTab、RootTabShell、Routes）、ui.settings（CurrentSettingsPage、SettingsPage、SettingsPageRequest）、ui.theme（AppSpacing、AppTextStyles、appDesignPalette）、ui.update（LocalUpdateManager、UpdateBannerCallbacks、UpdateBannerDismissState、UpdatePromptHost、UpdateSettingsCard、UpdateStatusBanner、bannerKey）、ui.components.AppTopBar、update（UpdateDownloadSessionStore、UpdateDownloadSession、UpdateDownloadSessionState、UpdateDownloadFiles、UpdateDownloader、UpdateManager、UpdateReadyPackageVerifier、UpdateGlobalBannerKind、UpdateUiState）、同包 ScreenshotVersionFixture（pinUpdateManagerVersion 把当前版本固定为 0.0.0）与测试替身 CountingReleaseSource/FakeHttpTransport，R.string.settings_section_updates
[OUTPUT]: 导出 UpdateW20ScreenshotTest（W20 更新体验 golden 截图：提示卡收起后导航条上边界 2dp 下载进度细线下载中/完成 × 浅深、设置软件更新页内更新不弹提示卡 × 浅深、设置卡等待 Wi-Fi 两动作并排 × 浅深、手动与自动取消文案 × 浅深，共 14 张 PNG 到 app/src/test/screenshots）
[POS]: test/ui/screenshots 的 W20 更新体验 Roborazzi 截图回归测试。仅在 Roborazzi record/verify/compare 任务下执行，普通 testDebugUnitTest 经前置假设跳过；使用真实 RootTabShell、UpdateSettingsCard、UpdatePromptHost 与 UpdateStatusBanner 组合验证。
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.AppSettingsRepository
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.components.AppTopBar
import com.liyifan.oneframe.ui.navigation.CurrentAppRoute
import com.liyifan.oneframe.ui.navigation.RootTab
import com.liyifan.oneframe.ui.navigation.RootTabShell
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
import com.liyifan.oneframe.ui.update.UpdateBannerCallbacks
import com.liyifan.oneframe.ui.update.UpdateBannerDismissState
import com.liyifan.oneframe.ui.update.UpdateBannerPresentation
import com.liyifan.oneframe.ui.update.UpdatePromptHost
import com.liyifan.oneframe.ui.update.UpdateSettingsCard
import com.liyifan.oneframe.ui.update.UpdateStatusBanner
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
class UpdateW20ScreenshotTest {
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
                assumeTrue(
                    "W20 更新体验 golden 截图仅在 Roborazzi record/verify/compare 任务下执行",
                    enabled,
                )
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

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_bottom_progress_bar_downloading() {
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
        composeRule.onRoot().captureRoboImage(
            filePath = "update_bottom_progress_downloading_light_w400dp.png",
            roborazziOptions = roborazziOptions,
        )
        composeRule.runOnUiThread { currentAppearance = darkAppearance }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            filePath = "update_bottom_progress_downloading_dark_w400dp.png",
            roborazziOptions = roborazziOptions,
        )
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_bottom_progress_bar_completed() {
        val created = createReadyManager()
        CurrentAppRoute.route = Routes.HOME
        UpdateBannerDismissState.dismissedKey = null
        val readyState = created.state.value.copy(promptSuspended = true, needsInstallPermission = false)
        var currentAppearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = currentAppearance, fontScale = 1f) {
                CompositionLocalProvider(LocalUpdateManager provides created) {
                    RootTabShell(
                        currentTab = RootTab.LIBRARY,
                        onTabSelected = {},
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(appDesignPalette.bg)
                                .padding(AppSpacing.screenHorizontal),
                        ) {
                            UpdateStatusBanner(
                                kind = UpdateGlobalBannerKind.READY_SUSPENDED,
                                state = readyState,
                                callbacks = UpdateBannerCallbacks(
                                    onRetry = {},
                                    onInstall = {},
                                    onDownloadOnMobile = {},
                                    onCancelAutoDownload = {},
                                    onDismiss = {},
                                ),
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            filePath = "update_bottom_progress_completed_light_w400dp.png",
            roborazziOptions = roborazziOptions,
        )
        composeRule.runOnUiThread { currentAppearance = darkAppearance }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            filePath = "update_bottom_progress_completed_dark_w400dp.png",
            roborazziOptions = roborazziOptions,
        )
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_settings_updates_no_prompt() {
        val created = createReadyManager()
        CurrentAppRoute.route = Routes.SETTINGS
        CurrentSettingsPage.page = SettingsPage.UPDATES
        var currentAppearance by mutableStateOf(lightAppearance)
        val settingsRepository = AppSettingsRepository(context.applicationContext)
        composeRule.setContent {
            OneFrameTheme(appearance = currentAppearance, fontScale = 1f) {
                CompositionLocalProvider(
                    LocalUpdateManager provides created,
                    LocalAppSettingsRepository provides settingsRepository,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(appDesignPalette.bg),
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            AppTopBar(
                                title = stringResource(R.string.settings_section_updates),
                                onBack = null,
                            )
                            Box(Modifier.padding(AppSpacing.screenHorizontal)) {
                                UpdateSettingsCard(created)
                            }
                        }
                        UpdatePromptHost(created)
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("新版本 v99.0.0 已就绪").assertDoesNotExist()
        composeRule.onNodeWithText("当前版本", substring = true).assertExists()
        composeRule.onRoot().captureRoboImage(
            filePath = "update_settings_updates_no_prompt_light_w400dp.png",
            roborazziOptions = roborazziOptions,
        )
        composeRule.runOnUiThread { currentAppearance = darkAppearance }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            filePath = "update_settings_updates_no_prompt_dark_w400dp.png",
            roborazziOptions = roborazziOptions,
        )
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
    fun capture_settings_card_waiting_wifi() {
        val created = createReadyManager()
        overrideManagerState(created) { state ->
            state.copy(
                readyVersionName = null,
                readyApkPath = null,
                availableVersionName = "99.0.0",
                waitingForWifi = true,
                needsInstallPermission = false,
                promptSuspended = true,
            )
        }
        var currentAppearance by mutableStateOf(lightAppearance)
        val settingsRepository = AppSettingsRepository(context.applicationContext)
        composeRule.setContent {
            OneFrameTheme(appearance = currentAppearance, fontScale = 1f) {
                CompositionLocalProvider(
                    LocalUpdateManager provides created,
                    LocalAppSettingsRepository provides settingsRepository,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(appDesignPalette.bg),
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            AppTopBar(
                                title = stringResource(R.string.settings_section_updates),
                                onBack = null,
                            )
                            Box(Modifier.padding(AppSpacing.screenHorizontal)) {
                                UpdateSettingsCard(created)
                            }
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("连接 Wi-Fi 后自动下载新版本").assertExists()
        composeRule.onNodeWithText("使用移动网络下载").assertExists()
        composeRule.onRoot().captureRoboImage(
            filePath = "update_settings_card_waiting_light_w400dp.png",
            roborazziOptions = roborazziOptions,
        )
        composeRule.runOnUiThread { currentAppearance = darkAppearance }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            filePath = "update_settings_card_waiting_dark_w400dp.png",
            roborazziOptions = roborazziOptions,
        )
    }

    private fun captureCancelCopyTest(manual: Boolean, prefix: String) {
        val state = UpdateUiState(
            currentVersionName = "0.11.4",
            availableVersionName = "0.11.5",
            downloading = true,
            downloadProgress = 0.23f,
            downloadUserInitiated = manual,
        )
        var currentAppearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = currentAppearance, fontScale = 1f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(appDesignPalette.bg)
                        .padding(AppSpacing.screenHorizontal),
                ) {
                    UpdateStatusBanner(
                        kind = UpdateGlobalBannerKind.DOWNLOADING,
                        state = state,
                        callbacks = UpdateBannerCallbacks(
                            onRetry = {},
                            onInstall = {},
                            onDownloadOnMobile = {},
                            onCancelAutoDownload = {},
                            onDismiss = {},
                        ),
                        presentation = UpdateBannerPresentation(dragKey = "DOWNLOADING:0.11.5"),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val expectedLabel = if (manual) "取消下载" else "取消自动下载"
        composeRule.onNodeWithText(expectedLabel).assertExists()
        if (!manual) {
            composeRule.onNodeWithText("取消下载").assertDoesNotExist()
        }
        composeRule.onRoot().captureRoboImage(
            filePath = "${prefix}_light_w400dp.png",
            roborazziOptions = roborazziOptions,
        )
        composeRule.runOnUiThread { currentAppearance = darkAppearance }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            filePath = "${prefix}_dark_w400dp.png",
            roborazziOptions = roborazziOptions,
        )
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_cancel_copy_manual() {
        captureCancelCopyTest(manual = true, prefix = "update_cancel_copy_manual")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
    fun capture_cancel_copy_auto() {
        captureCancelCopyTest(manual = false, prefix = "update_cancel_copy_auto")
    }

    private companion object {
        val ROBORAZZI_TASK_PROPERTIES: List<String> = listOf(
            "roborazzi.test.record",
            "roborazzi.test.verify",
            "roborazzi.test.compare",
        )
    }
}
