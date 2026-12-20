/*
[INPUT]: 依赖 Compose UI Test（createAndroidComposeRule、ComponentActivity、waitUntil、onAllNodesWithText/onAllNodesWithContentDescription、onAllNodes、SemanticsMatcher、hasText/hasClickAction/isHeading、performClick、assertIsDisplayed）、CompositionLocalProvider、OneFrameTheme、AppNavHost、PendingDeepLink、PendingExternalMedia、AppShortcut、Routes、LocalThumbnailStore、LocalPlaybackEngine、LocalAppSettingsRepository、ImportRoute、ImportViewModel、MediaPermissions、R.string（home_title、folder_back、player_back、components_back、search_title、import_title 与导入权限文案）与 JourneyHarness/ImportedJourneyMedia
[OUTPUT]: 导出 SystemJourneyTest（目录深链返回首页、播放器深链返回首页、搜索快捷方式返回首页、空库继续观看快捷方式进入导入页（以导入页标题 heading 唯一识别）、无效深链停留首页、外部分享音频临时文件进入播放器并返回、无媒体权限导入页引导与暂不授权返回，7 个端到端旅程仪器测试）
[POS]: androidTest/flow 的系统入口旅程测试。用内存 Room + 真实 ExoPlayer + 生产 AppNavHost 验证深链、快捷方式与外部分享三类系统入口的导航与返回栈，并验证未授权导入引导。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.flow

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.playback.LocalPlaybackEngine
import com.liyifan.oneframe.ui.components.LocalThumbnailStore
import com.liyifan.oneframe.ui.importflow.ImportRoute
import com.liyifan.oneframe.ui.importflow.ImportViewModel
import com.liyifan.oneframe.ui.importflow.MediaPermissions
import com.liyifan.oneframe.ui.navigation.AppNavHost
import com.liyifan.oneframe.ui.navigation.AppShortcut
import com.liyifan.oneframe.ui.navigation.PendingDeepLink
import com.liyifan.oneframe.ui.navigation.PendingExternalMedia
import com.liyifan.oneframe.ui.settings.LocalAppSettingsRepository
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean

class SystemJourneyTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var harness: JourneyHarness

    @Before
    fun setUp() {
        harness = JourneyHarness()
        harness.setUp()
    }

    @After
    fun tearDown() {
        harness.tearDown()
    }

    private val context get() = harness.context

    @Test
    fun folder_deep_link_opens_folder_and_back_returns_home() {
        val imported = harness.importFolder(
            folderName = "深链文件夹",
            sourcePath = "Movies/DeepLink",
            mediaTitle = "深链音轨",
            fileName = "deep_link_tone.wav",
        )
        val handled = AtomicBoolean(false)
        launchAppNavHost(
            pendingDeepLink = PendingDeepLink("oneframe://folder/${imported.folderId}", 1L),
            onDeepLinkHandled = { handled.set(true) },
        )

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            handled.get() && hasNodeWithText("深链音轨")
        }
        composeRule.onNode(hasText("深链音轨") and hasClickAction()).assertIsDisplayed()

        composeRule.onNodeWithContentDescription(context.getString(R.string.folder_back)).performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            hasNodeWithText(context.getString(R.string.home_title)) && hasNodeWithText("深链文件夹")
        }
    }

    @Test
    fun player_deep_link_opens_player_and_back_returns_home() {
        val imported = harness.importFolder(
            folderName = "播放深链文件夹",
            sourcePath = "Movies/PlayerDeepLink",
            mediaTitle = "深链播放音轨",
            fileName = "deep_link_player.wav",
        )
        val handled = AtomicBoolean(false)
        launchAppNavHost(
            pendingDeepLink = PendingDeepLink("oneframe://player/${imported.mediaItemId}", 2L),
            onDeepLinkHandled = { handled.set(true) },
        )

        composeRule.waitUntil(timeoutMillis = 15_000L) {
            handled.get() &&
                hasNodeWithText("deep_link_player") &&
                hasNodeWithContentDescription(context.getString(R.string.player_back))
        }
        composeRule.onNodeWithText("deep_link_player").assertIsDisplayed()

        composeRule.onNodeWithContentDescription(context.getString(R.string.player_back)).performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            hasNodeWithText(context.getString(R.string.home_title))
        }
    }

    @Test
    fun search_shortcut_opens_search_and_back_returns_home() {
        val handled = AtomicBoolean(false)
        launchAppNavHost(
            pendingShortcut = AppShortcut.SEARCH,
            onShortcutHandled = { handled.set(true) },
        )

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            handled.get() && hasNodeWithText(context.getString(R.string.search_title))
        }
        composeRule.onNodeWithText(context.getString(R.string.search_title)).assertIsDisplayed()

        composeRule.onNodeWithContentDescription(context.getString(R.string.components_back)).performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            hasNodeWithText(context.getString(R.string.home_title))
        }
    }

    @Test
    fun continue_watching_shortcut_with_empty_library_opens_import() {
        val handled = AtomicBoolean(false)
        launchAppNavHost(
            pendingShortcut = AppShortcut.CONTINUE_WATCHING,
            onShortcutHandled = { handled.set(true) },
        )

        val importTitle = context.getString(R.string.import_title)
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            handled.get() && hasNode(hasText(importTitle) and isHeading())
        }
        composeRule.onNode(hasText(importTitle) and isHeading()).assertIsDisplayed()
    }

    @Test
    fun invalid_deep_link_keeps_home_and_invokes_handler() {
        val handled = AtomicBoolean(false)
        launchAppNavHost(
            pendingDeepLink = PendingDeepLink("oneframe://folder/not-a-number", 3L),
            onDeepLinkHandled = { handled.set(true) },
        )

        composeRule.waitUntil(timeoutMillis = 5_000L) { handled.get() }
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            hasNodeWithText(context.getString(R.string.home_title))
        }
        composeRule.onNodeWithText(context.getString(R.string.home_title)).assertIsDisplayed()
    }

    @Test
    fun external_shared_audio_opens_player_and_back_returns_home() {
        val fileUri = harness.writeExternalWavFile("journey_share_tone.wav")
        assumeTrue("设备需要可写的外部文件目录", fileUri != null)
        val handled = AtomicBoolean(false)
        launchAppNavHost(
            pendingExternalMedia = PendingExternalMedia(
                uris = listOf(fileUri!!),
                mimeType = "audio/wav",
                requestId = 4L,
            ),
            onExternalMediaHandled = { handled.set(true) },
        )

        composeRule.waitUntil(timeoutMillis = 15_000L) {
            handled.get() &&
                hasNodeWithText("journey_share_tone") &&
                hasNodeWithContentDescription(context.getString(R.string.player_back))
        }
        composeRule.onNodeWithText("journey_share_tone").assertIsDisplayed()

        composeRule.onNodeWithContentDescription(context.getString(R.string.player_back)).performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            hasNodeWithText(context.getString(R.string.home_title))
        }
    }

    @Test
    fun import_without_media_permission_shows_guidance_and_skip_returns() {
        assumeFalse("设备已授予媒体权限时跳过未授权引导用例", MediaPermissions.hasPermission(context))
        val application = context.applicationContext as Application
        val viewModel = ImportViewModel(
            application = application,
            repository = harness.repository,
        )
        val backInvoked = AtomicBoolean(false)
        composeRule.setContent {
            CompositionLocalProvider(
                LocalThumbnailStore provides harness.thumbnailStore,
                LocalAppSettingsRepository provides harness.settingsRepository,
            ) {
                OneFrameTheme(appearance = AppAppearance()) {
                    ImportRoute(
                        viewModel = viewModel,
                        onBack = { backInvoked.set(true) },
                        onImported = { _, _ -> },
                    )
                }
            }
        }

        val permissionTitle = context.getString(R.string.import_permission_title)
        val permissionDescription = context.getString(R.string.import_permission_description)
        val allowLabel = context.getString(R.string.import_allow_media_access)
        val skipLabel = context.getString(R.string.import_permission_skip)
        composeRule.waitUntil(timeoutMillis = 5_000L) { hasNodeWithText(permissionTitle) }
        composeRule.onNodeWithText(permissionTitle).assertIsDisplayed()
        composeRule.onNodeWithText(permissionDescription).assertExists()
        composeRule.onNodeWithText(allowLabel).assertIsDisplayed()
        composeRule.onNodeWithText(skipLabel).assertIsDisplayed()

        composeRule.onNodeWithText(skipLabel).performClick()
        composeRule.runOnIdle { assertTrue("暂不授权应触发返回回调", backInvoked.get()) }
    }

    private fun launchAppNavHost(
        pendingShortcut: AppShortcut? = null,
        onShortcutHandled: () -> Unit = {},
        pendingExternalMedia: PendingExternalMedia? = null,
        onExternalMediaHandled: () -> Unit = {},
        pendingDeepLink: PendingDeepLink? = null,
        onDeepLinkHandled: () -> Unit = {},
    ) {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalThumbnailStore provides harness.thumbnailStore,
                LocalPlaybackEngine provides harness.playbackEngine,
                LocalAppSettingsRepository provides harness.settingsRepository,
            ) {
                OneFrameTheme(appearance = AppAppearance()) {
                    AppNavHost(
                        dependencies = harness.dependencies,
                        pendingShortcut = pendingShortcut,
                        onShortcutHandled = onShortcutHandled,
                        pendingExternalMedia = pendingExternalMedia,
                        onExternalMediaHandled = onExternalMediaHandled,
                        pendingDeepLink = pendingDeepLink,
                        onDeepLinkHandled = onDeepLinkHandled,
                    )
                }
            }
        }
    }

    private fun hasNodeWithText(text: String): Boolean = composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun hasNode(matcher: SemanticsMatcher): Boolean = composeRule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()

    private fun hasNodeWithContentDescription(description: String): Boolean = composeRule.onAllNodesWithContentDescription(description)
        .fetchSemanticsNodes()
        .isNotEmpty()
}
