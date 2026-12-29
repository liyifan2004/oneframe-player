/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Application、Context、SharedPreferences、Compose UI Test（createComposeRule、onNodeWithText、onNodeWithContentDescription、assertExists/assertDoesNotExist、performTouchInput、down/up/swipe）、Compose geometry.Offset、Compose runtime（CompositionLocalProvider、mutableStateOf、getValue/setValue）、Compose foundation.layout（Box、size、fillMaxSize）、ui.unit.dp、OneFrameTheme、domain（AppAccentId、AppAppearance、AppThemeMode、InteractionTiming）、testing.DebugVariantComposeUiRule、ui.navigation（CurrentAppRoute、RootTab、RootTabShell、Routes）、ui.settings（LocalAppSettingsRepository、CurrentSettingsPage、SettingsPage、SettingsPageRequest）、ui.theme.appDesignPalette、ui.update（UpdateStatusBannerHost、UpdateSettingsCard、UpdateBottomProgressBar、UpdatePromptHost、UpdateBannerDismissState、bannerKey、shouldStartUpdateBannerAutoDismiss、shouldShowUpdateBottomProgress）、update（UpdateManager、UpdateUiState、UpdateGlobalBannerKind、UpdateDownloadSessionStore、UpdateDownloadSession、UpdateDownloadSessionState、UpdateDownloadFiles、UpdateDownloader、UpdateReadyPackageVerifier）与测试替身 FakeHttpTransport/CountingReleaseSource；读取 ui/update/UpdatePrompt.kt 与 ui/navigation/RootTabShell.kt 源码
[OUTPUT]: 导出 Q8UpdateFeedbackTest（G-20 底部下载进度细线可见性、2dp 线高与无卡片结构门禁、完成/失败后淡出消失；G-21 横幅 5 秒无操作自动淡出、5 秒前不收起、用户触摸/滑动取消本次计时、就绪态同样自动收起且设置页保留立即更新入口、同一次更新不重复弹出；自动收起与细线源码门禁，9 个用例）
[POS]: test/ui/update 的 Q8 反馈批次（G-20、G-21）纯规则、源码门禁与 Robolectric + Compose 真实交互测试。锁定底部进度细线与更新提示自动收起行为。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.update

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.data.AppSettingsRepository
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.InteractionTiming
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.navigation.CurrentAppRoute
import com.liyifan.oneframe.ui.navigation.RootTab
import com.liyifan.oneframe.ui.navigation.RootTabShell
import com.liyifan.oneframe.ui.navigation.Routes
import com.liyifan.oneframe.ui.settings.CurrentSettingsPage
import com.liyifan.oneframe.ui.settings.LocalAppSettingsRepository
import com.liyifan.oneframe.ui.settings.SettingsPageRequest
import com.liyifan.oneframe.ui.theme.OneFrameTheme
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi", application = Application::class)
class Q8UpdateFeedbackTest {
    private val composeRule = createComposeRule()
    private lateinit var context: Context
    private lateinit var preferences: SharedPreferences
    private lateinit var updatesDirectory: File
    private var manager: UpdateManager? = null

    private val lightAppearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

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

    private fun source(relativePath: String): String {
        val file = File(mainJavaDir, "com/liyifan/oneframe/$relativePath")
        assertTrue("找不到源码：$relativePath", file.isFile)
        return KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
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
        val stateFlow = stateField.get(manager) as MutableStateFlow<UpdateUiState>
        stateFlow.value = transform(stateFlow.value)
    }

    private fun advanceClock(millis: Long) {
        composeRule.mainClock.advanceTimeBy(millis)
        composeRule.waitForIdle()
    }

    private fun mountBannerHost(created: UpdateManager, withSettingsCard: Boolean = false) {
        val settingsRepository = AppSettingsRepository(context.applicationContext)
        composeRule.setContent {
            OneFrameTheme(appearance = lightAppearance, fontScale = 1f) {
                CompositionLocalProvider(
                    LocalUpdateManager provides created,
                    LocalAppSettingsRepository provides settingsRepository,
                ) {
                    Box(Modifier.fillMaxSize()) {
                        UpdateStatusBannerHost(created)
                        if (withSettingsCard) {
                            UpdateSettingsCard(created)
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun auto_dismiss_pure_rule_requires_visible_key_without_user_interaction() {
        assertTrue(
            "可见且未操作时启动自动收起计时",
            shouldStartUpdateBannerAutoDismiss(visible = true, currentKey = "DOWNLOADING:0.11.5", userInteractedKey = null),
        )
        assertTrue(
            "换新更新键后重新计时",
            shouldStartUpdateBannerAutoDismiss(
                visible = true,
                currentKey = "READY_SUSPENDED:0.11.5",
                userInteractedKey = "DOWNLOADING:0.11.5",
            ),
        )
        assertFalse(
            "不可见时不启动计时",
            shouldStartUpdateBannerAutoDismiss(visible = false, currentKey = "DOWNLOADING:0.11.5", userInteractedKey = null),
        )
        assertFalse(
            "用户已操作当前横幅后不再启动计时",
            shouldStartUpdateBannerAutoDismiss(
                visible = true,
                currentKey = "DOWNLOADING:0.11.5",
                userInteractedKey = "DOWNLOADING:0.11.5",
            ),
        )
        assertFalse(
            "无横幅键时不启动计时",
            shouldStartUpdateBannerAutoDismiss(visible = true, currentKey = null, userInteractedKey = null),
        )
        assertEquals("自动收起时长固定 5 秒", 5_000L, InteractionTiming.UpdateBannerAutoDismissMs)
    }

    @Test
    fun banner_host_source_uses_timer_pointer_cancellation_and_fade_exit() {
        val update = source("ui/update/UpdatePrompt.kt")
        val host = update.substring(
            update.indexOf("fun UpdateStatusBannerHost("),
            update.indexOf("internal fun resolveGlobalBannerVisible("),
        )
        assertTrue(
            "横幅宿主必须以 InteractionTiming.UpdateBannerAutoDismissMs 延迟并写入 dismissedKey",
            host.contains("delay(InteractionTiming.UpdateBannerAutoDismissMs)") &&
                host.contains("dismissedKey = currentKey") &&
                host.contains("shouldStartUpdateBannerAutoDismiss(visible, currentKey, userInteractedKey)"),
        )
        assertTrue(
            "横幅宿主必须以 Initial 阶段监听 Press 事件取消本次自动收起计时且不消费事件",
            host.contains("PointerEventPass.Initial") &&
                host.contains("PointerEventType.Press") &&
                host.contains("userInteractedKey = currentKey") &&
                host.contains("pointerInput(currentKey)"),
        )
        assertTrue(
            "横幅自动收起走淡出动画（Motion.Exit 弹簧约 200ms）而非生硬移除",
            host.contains("fadeOut(animationSpec = Motion.Exit.spec)"),
        )
        assertFalse(
            "横幅宿主不得再以整条高度位移或直接硬切收起",
            host.contains("-it"),
        )
        assertTrue(
            "自动收起只记录当前键而不同步取消下载或清除状态",
            host.contains("delay(InteractionTiming.UpdateBannerAutoDismissMs)\n            dismissedKey = currentKey") &&
                !host.contains("onCancelAutoDownload = { dismissedKey"),
        )
        val pureRule = update.substringAfter("internal fun shouldStartUpdateBannerAutoDismiss(")
            .substringBefore("/** 横幅滑动位移限制")
        assertTrue(
            "自动收起纯规则仅在可见、有键且用户未操作时返回真",
            pureRule.contains("visible && currentKey != null && userInteractedKey != currentKey"),
        )
    }

    @Test
    fun banner_auto_dismisses_after_five_seconds_of_inactivity_and_does_not_reappear_for_same_update() {
        val created = createDownloadingManager()
        CurrentAppRoute.route = Routes.HOME
        mountBannerHost(created)
        composeRule.onNodeWithText("正在下载新版本 v99.0.0").assertExists()

        advanceClock(4_800L)
        composeRule.onNodeWithText("正在下载新版本 v99.0.0").assertExists()
        assertTrue("5 秒前横幅仍可见", UpdateBannerDismissState.dismissedKey == null)

        advanceClock(400L)
        composeRule.onNodeWithText("正在下载新版本 v99.0.0").assertDoesNotExist()
        val key = bannerKey(UpdateGlobalBannerKind.DOWNLOADING, created.state.value)
        assertEquals("自动收起后记录当前横幅键", key, UpdateBannerDismissState.dismissedKey)

        overrideManagerState(created) { it.copy(downloadProgress = 0.5f) }
        composeRule.waitForIdle()
        advanceClock(6_000L)
        composeRule.onNodeWithText("正在下载新版本 v99.0.0").assertDoesNotExist()
    }

    @Test
    fun touch_on_banner_cancels_auto_dismiss_timer() {
        val created = createDownloadingManager()
        CurrentAppRoute.route = Routes.HOME
        mountBannerHost(created)
        val bannerText = composeRule.onNodeWithText("正在下载新版本 v99.0.0")
        bannerText.assertExists()
        bannerText.performTouchInput {
            down(center)
            up()
        }
        composeRule.waitForIdle()
        advanceClock(6_000L)
        composeRule.onNodeWithText("正在下载新版本 v99.0.0").assertExists()
        assertTrue("用户操作后本次自动收起取消", UpdateBannerDismissState.dismissedKey == null)
    }

    @Test
    fun swipe_on_banner_cancels_auto_dismiss_timer() {
        val created = createDownloadingManager()
        CurrentAppRoute.route = Routes.HOME
        mountBannerHost(created)
        val bannerText = composeRule.onNodeWithText("正在下载新版本 v99.0.0")
        bannerText.assertExists()
        bannerText.performTouchInput {
            swipe(start = center, end = center + Offset(40f, 0f), durationMillis = 120L)
        }
        composeRule.waitForIdle()
        advanceClock(6_000L)
        composeRule.onNodeWithText("正在下载新版本 v99.0.0").assertExists()
        assertTrue("用户滑动后本次自动收起取消", UpdateBannerDismissState.dismissedKey == null)
    }

    @Test
    fun ready_banner_also_auto_dismisses_and_settings_keeps_install_action() {
        val created = createReadyManager()
        overrideManagerState(created) {
            it.copy(promptSuspended = true, promptDismissed = false, needsInstallPermission = false)
        }
        CurrentAppRoute.route = Routes.HOME
        mountBannerHost(created, withSettingsCard = true)
        composeRule.onNodeWithText("新版本 v99.0.0 已下载完成").assertExists()

        advanceClock(5_400L)
        composeRule.onNodeWithText("新版本 v99.0.0 已下载完成").assertDoesNotExist()
        assertEquals("就绪状态保留供设置页操作", "99.0.0", created.state.value.readyVersionName)
        val installActions = composeRule.onAllNodesWithText("立即更新到 v99.0.0").fetchSemanticsNodes()
        assertTrue("自动收起后设置页仍保留立即更新入口", installActions.isNotEmpty())
    }

    @Test
    fun bottom_progress_line_is_visible_while_downloading_and_fades_out_on_completion_or_failure() {
        val created = createDownloadingManager()
        CurrentAppRoute.route = Routes.HOME
        val key = bannerKey(UpdateGlobalBannerKind.DOWNLOADING, created.state.value)
        UpdateBannerDismissState.dismissedKey = key
        composeRule.setContent {
            OneFrameTheme(appearance = lightAppearance, fontScale = 1f) {
                CompositionLocalProvider(LocalUpdateManager provides created) {
                    Box(Modifier.size(width = 400.dp, height = 100.dp)) {
                        UpdateBottomProgressBar(created)
                    }
                }
            }
        }
        composeRule.waitForIdle()
        val line = composeRule.onNodeWithContentDescription("更新下载进度").assertExists()
        val bounds = line.getUnclippedBoundsInRoot()
        assertEquals("下载中细线高 2dp", 2f, (bounds.bottom - bounds.top).value, 0.5f)
        assertEquals("下载中细线横跨整宽", 400f, (bounds.right - bounds.left).value, 0.5f)

        overrideManagerState(created) {
            it.copy(downloading = false, downloadProgress = null, waitingForWifi = false)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("更新下载进度").assertDoesNotExist()

        UpdateBannerDismissState.dismissedKey = key
        overrideManagerState(created) {
            it.copy(
                availableVersionName = "99.0.0",
                downloading = true,
                downloadProgress = 0.3f,
                errorMessage = null,
                errorKind = null,
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("更新下载进度").assertExists()
        overrideManagerState(created) {
            it.copy(
                downloading = false,
                waitingForWifi = false,
                errorMessage = "下载未完成",
                errorKind = com.liyifan.oneframe.update.UpdateErrorKind.DOWNLOAD_FAILED,
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("更新下载进度").assertDoesNotExist()
    }

    @Test
    fun root_tab_shell_mounts_line_at_nav_bar_top_boundary_and_does_not_enter_tabs() {
        val created = createDownloadingManager()
        CurrentAppRoute.route = Routes.HOME
        UpdateBannerDismissState.dismissedKey = bannerKey(UpdateGlobalBannerKind.DOWNLOADING, created.state.value)
        composeRule.setContent {
            OneFrameTheme(appearance = lightAppearance, fontScale = 1f) {
                CompositionLocalProvider(LocalUpdateManager provides created) {
                    RootTabShell(
                        currentTab = RootTab.LIBRARY,
                        onTabSelected = {},
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Box(Modifier.fillMaxSize())
                    }
                }
            }
        }
        composeRule.waitForIdle()
        val lineBounds = composeRule.onNodeWithContentDescription("更新下载进度")
            .assertExists()
            .getUnclippedBoundsInRoot()
        val tabBounds = composeRule.onNodeWithText("媒体库").assertExists().getUnclippedBoundsInRoot()
        assertEquals("细线高 2dp", 2f, (lineBounds.bottom - lineBounds.top).value, 0.5f)
        assertEquals("细线横跨导航条整宽", 400f, (lineBounds.right - lineBounds.left).value, 0.5f)
        assertTrue(
            "细线位于导航条上边界且不进入页签按压/选中胶囊区域：line=$lineBounds tab=$tabBounds",
            lineBounds.bottom.value <= tabBounds.top.value + 0.5f,
        )
    }

    @Test
    fun bottom_progress_line_hidden_when_banner_visible_or_on_player_route() {
        val downloading = UpdateUiState(
            currentVersionName = "0.11.4",
            availableVersionName = "0.11.5",
            downloading = true,
            downloadProgress = 0.13f,
        )
        val key = bannerKey(UpdateGlobalBannerKind.DOWNLOADING, downloading)
        assertFalse(
            "横幅尚未收起时细线隐藏",
            shouldShowUpdateBottomProgress(downloading, dismissedKey = null, route = Routes.HOME),
        )
        assertTrue(
            "横幅自动/手动收起后下载中细线显示",
            shouldShowUpdateBottomProgress(downloading, dismissedKey = key, route = Routes.HOME),
        )
        assertFalse(
            "播放页不显示细线",
            shouldShowUpdateBottomProgress(downloading, dismissedKey = key, route = "player/7"),
        )
        assertFalse(
            "下载失败后细线消失",
            shouldShowUpdateBottomProgress(
                downloading.copy(
                    downloading = false,
                    waitingForWifi = false,
                    errorMessage = "下载未完成",
                    errorKind = com.liyifan.oneframe.update.UpdateErrorKind.DOWNLOAD_FAILED,
                ),
                dismissedKey = key,
                route = Routes.HOME,
            ),
        )
        assertFalse(
            "下载完成后细线消失",
            shouldShowUpdateBottomProgress(
                UpdateUiState(currentVersionName = "0.11.4", readyVersionName = "0.11.5"),
                dismissedKey = key,
                route = Routes.HOME,
            ),
        )
    }
}
