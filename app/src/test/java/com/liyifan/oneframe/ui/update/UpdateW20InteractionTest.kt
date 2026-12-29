/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Compose UI Test（createComposeRule、onNodeWithContentDescription、onNodeWithText、onAllNodesWithText、assertExists/assertDoesNotExist/assertIsDisplayed/assertHasNoClickAction/getUnclippedBoundsInRoot）、Compose foundation.layout（Box、fillMaxSize、size）与 ui.unit.dp、Compose runtime（CompositionLocalProvider）、OneFrameTheme、domain.AppAppearance/AppAccentId/AppThemeMode、ui.navigation（CurrentAppRoute、RootTab、RootTabShell、Routes）、ui.settings（CurrentSettingsPage、SettingsPage、SettingsPageRequest）、ui.update（UpdateBottomProgressBarContent、UpdatePromptHost、UpdateBannerDismissState、LocalUpdateManager、bannerKey）、update（UpdateManager、UpdateDownloadSessionStore、UpdateDownloadSession、UpdateDownloadSessionState、UpdateGlobalBannerKind、UpdateReadyPackageVerifier、UpdateDownloader、UpdateDownloadFiles）与测试替身 FakeHttpTransport/CountingReleaseSource
[OUTPUT]: 导出 UpdateW20InteractionTest（底栏 2dp 进度细线 2dp 高、全宽、带无障碍进度描述且不可点击；横幅收起后 RootTabShell 导航条上边界显示细线且不重叠页签、清除收起键后淡出消失；设置软件更新页内不弹更新提示卡且离开页面恢复，3 个用例）
[POS]: test/ui/update 的更新体验 Robolectric 交互行为测试。锁定 G-20 底栏下载进度细线挂载几何与无交互干扰、C2 设置软件更新页内抑制弹窗。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.update

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.navigation.CurrentAppRoute
import com.liyifan.oneframe.ui.navigation.RootTab
import com.liyifan.oneframe.ui.navigation.RootTabShell
import com.liyifan.oneframe.ui.navigation.Routes
import com.liyifan.oneframe.ui.settings.CurrentSettingsPage
import com.liyifan.oneframe.ui.settings.SettingsPage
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi", application = android.app.Application::class)
class UpdateW20InteractionTest {
    private val composeRule = createComposeRule()
    private lateinit var context: Context
    private lateinit var preferences: SharedPreferences
    private lateinit var updatesDirectory: File
    private var manager: UpdateManager? = null

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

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

    @Test
    fun bottom_progress_line_is_two_dp_full_width_with_progress_description_and_no_click_action() {
        composeRule.setContent {
            OneFrameTheme(
                appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER),
                fontScale = 1f,
            ) {
                Box(modifier = Modifier.size(width = 400.dp, height = 100.dp)) {
                    UpdateBottomProgressBarContent(progress = 0.42f)
                }
            }
        }
        composeRule.waitForIdle()
        val line = composeRule.onNodeWithContentDescription("更新下载进度").assertIsDisplayed()
        line.assertHasNoClickAction()
        val bounds = line.getUnclippedBoundsInRoot()
        assertEquals("底栏进度细线必须全宽铺满", 400f, (bounds.right - bounds.left).value, 0.5f)
        assertEquals("底栏进度细线高 2dp", 2f, (bounds.bottom - bounds.top).value, 0.5f)
        assertTrue("底栏进度细线位于顶部边界而不是卡片位置", bounds.top.value <= 0.5f)
    }

    @Test
    fun dismissed_banner_shows_bottom_progress_line_at_nav_bar_top_without_overlapping_tabs() {
        val created = createDownloadingManager()
        CurrentAppRoute.route = Routes.HOME
        UpdateBannerDismissState.dismissedKey = bannerKey(
            UpdateGlobalBannerKind.DOWNLOADING,
            created.state.value,
        )
        var selectedTab: RootTab? = null
        composeRule.setContent {
            OneFrameTheme(
                appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER),
                fontScale = 1f,
            ) {
                CompositionLocalProvider(LocalUpdateManager provides created) {
                    RootTabShell(
                        currentTab = RootTab.LIBRARY,
                        onTabSelected = { selectedTab = it },
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Box(Modifier.fillMaxSize())
                    }
                }
            }
        }
        composeRule.waitForIdle()
        val line = composeRule.onNodeWithContentDescription("更新下载进度").assertExists()
        line.assertHasNoClickAction()
        val lineBounds = line.getUnclippedBoundsInRoot()
        val libraryTabBounds = composeRule.onNodeWithText("媒体库").assertExists().getUnclippedBoundsInRoot()
        assertEquals("底栏进度细线高 2dp", 2f, (lineBounds.bottom - lineBounds.top).value, 0.5f)
        assertEquals("底栏进度细线横跨导航条整宽", 400f, (lineBounds.right - lineBounds.left).value, 0.5f)
        assertEquals("底栏进度细线左缘贴屏幕左缘", 0f, lineBounds.left.value, 0.5f)
        assertTrue(
            "底栏进度细线位于导航条上边界且不进入页签/选中胶囊区域：line=$lineBounds tab=$libraryTabBounds",
            lineBounds.bottom.value <= libraryTabBounds.top.value + 0.5f,
        )

        composeRule.runOnIdle { UpdateBannerDismissState.dismissedKey = null }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("更新下载进度").assertDoesNotExist()
        assertEquals("底栏进度细线不承担页签切换", null, selectedTab)
        assertEquals("底栏进度细线不请求打开设置软件更新页", null, SettingsPageRequest.pending)
    }

    @Test
    fun prompt_suppressed_on_settings_updates_page_and_restored_after_leaving() {
        val created = createReadyManager()
        CurrentAppRoute.route = Routes.SETTINGS
        CurrentSettingsPage.page = SettingsPage.UPDATES
        composeRule.setContent {
            OneFrameTheme(
                appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER),
                fontScale = 1f,
            ) {
                UpdatePromptHost(created)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("新版本 v99.0.0 已就绪").assertDoesNotExist()

        composeRule.runOnIdle { CurrentSettingsPage.page = SettingsPage.OVERVIEW }
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("新版本 v99.0.0 已就绪").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("新版本 v99.0.0 已就绪").assertExists()

        composeRule.runOnIdle {
            CurrentSettingsPage.page = SettingsPage.UPDATES
            assertNull(SettingsPageRequest.pending)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("新版本 v99.0.0 已就绪").assertDoesNotExist()
    }
}
