/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Compose UI Test（createComposeRule、onNodeWithContentDescription、onNodeWithText、assertExists/assertDoesNotExist/performClick）、Compose runtime（CompositionLocalProvider）、OneFrameTheme、domain.AppAppearance/AppAccentId/AppThemeMode、ui.navigation（CurrentAppRoute、RootTab、RootTabShell、Routes）、ui.settings（CurrentSettingsPage、SettingsPage、SettingsPageRequest）、ui.update（UpdateBottomProgressBarContent、UpdatePromptHost、UpdateBannerDismissState、LocalUpdateManager、bannerKey）、update（UpdateManager、UpdateDownloadSessionStore、UpdateDownloadSession、UpdateDownloadSessionState、UpdateGlobalBannerKind、UpdateReadyPackageVerifier、UpdateDownloader、UpdateDownloadFiles）与测试替身 FakeHttpTransport/CountingReleaseSource
[OUTPUT]: 导出 UpdateW20InteractionTest（底栏进度条点击回调与无障碍描述、横幅收起后 RootTabShell 分界处显示进度条并可跳转软件更新、设置软件更新页内不弹更新提示卡且离开页面恢复，3 个用例）
[POS]: test/ui/update 的 W20 更新体验 Robolectric 交互行为测试。锁定 C1 底栏进度条真实挂载与点击、C2 设置软件更新页内抑制弹窗。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.update

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
    fun bottom_progress_content_is_clickable_with_progress_description() {
        var clicks = 0
        composeRule.setContent {
            OneFrameTheme(
                appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER),
                fontScale = 1f,
            ) {
                UpdateBottomProgressBarContent(progress = 0.42f, onClick = { clicks++ })
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("更新下载进度").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals("点击底栏进度条触发跳转软件更新回调", 1, clicks)
    }

    @Test
    fun dismissed_banner_shows_bottom_progress_and_opens_updates_page() {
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
        composeRule.onNodeWithContentDescription("更新下载进度").assertExists().performClick()
        composeRule.waitForIdle()
        assertEquals("点击进度条切到设置页签", RootTab.SETTINGS, selectedTab)
        assertEquals("点击进度条请求打开设置软件更新页", SettingsPage.UPDATES, SettingsPageRequest.pending)

        composeRule.runOnIdle { UpdateBannerDismissState.dismissedKey = null }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("更新下载进度").assertDoesNotExist()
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
