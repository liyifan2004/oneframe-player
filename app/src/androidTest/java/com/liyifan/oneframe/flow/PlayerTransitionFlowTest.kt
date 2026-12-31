/*
[INPUT]: 依赖 Android 清单权限与 Configuration、ActivityScenario/InstrumentationRegistry、Media3 Player.REPEAT_MODE_ONE、Compose UI Test（hasClickAction、hasText、onAllNodesWithContentDescription、onNodeWithContentDescription、onNodeWithText、performClick、waitUntil）、Room 真实生产容器 OneFrameApplication/AppContainer、AppSettingsRepository、MediaRepository、domain（AppAccentId、AppAppearance、AppThemeMode、MediaCandidate、MediaType、PlannedImportFolder、PlannedImportItem）、PlaybackService、MainActivity 与 R.string 的 player_* 与 folder_* 文案
[OUTPUT]: 导出 PlayerTransitionFlowTest（真实 MainActivity + 应用容器 + ExoPlayer：竖屏目录 ↔ 视频播放页进入退出回到目录且播放器停止、播放器控件层清零；横屏全屏播放页退出时先回转竖屏再出栈回到竖屏目录并铺满窗口，2 个用例）
[POS]: androidTest/flow 的播放页转场端到端仪器测试（使用 Compose Test v2 createAndroidComposeRule 的 StandardTestDispatcher，避免测量期间同步执行 LaunchedEffect 触发布局重入）。经 TestRule 在 MainActivity 启动前向生产容器导入测试视频文件夹（assets/q6_transition_clip.mp4 复制到缓存目录），播放开始即设置 Media3 REPEAT_MODE_ONE 防止慢速无 GPU 模拟器上 6 秒测试片段播完进入终态隐藏控件，横屏切换后经 showPlayerControlsIfHidden 确保退全屏按钮可见；锁定 G-19 共享容器转场入口、横屏退出先回转再返回的时序、落定后播放器控件层无残留以及根内容与窗口的几何铺满关系。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.flow

import android.Manifest
import android.content.Context
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.liyifan.oneframe.MainActivity
import com.liyifan.oneframe.OneFrameApplication
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.MediaCandidate
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.PlannedImportFolder
import com.liyifan.oneframe.domain.PlannedImportItem
import com.liyifan.oneframe.playback.PlaybackService
import com.liyifan.oneframe.ui.player.PLAYER_CHROME_PROGRESS_TAG
import com.liyifan.oneframe.ui.player.PLAYER_CHROME_TOP_ACTIONS_TAG
import com.liyifan.oneframe.ui.player.PLAYER_CHROME_TRANSPORT_TAG
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import java.io.File
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class PlayerTransitionFlowTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context get() = instrumentation.targetContext.applicationContext
    private val composeRule = createAndroidComposeRule<MainActivity>()

    private lateinit var clipFile: File

    private val seedRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                seedProductionLibrary()
                try {
                    base.evaluate()
                } finally {
                    runCatching { PlaybackService.stop(context) }
                    runCatching { clipFile.delete() }
                }
            }
        }
    }

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(seedRule).around(composeRule)

    private fun seedProductionLibrary() {
        grantNotificationPermissionIfNeeded()
        val application = context as OneFrameApplication
        val container = application.container
        container.settingsRepository.setAppearance(
            AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER),
        )
        container.settingsRepository.setOfflineMode(true)
        container.updateManager.setOfflineMode(true)
        clipFile = File(context.cacheDir, "q6_transition_clip.mp4")
        instrumentation.context.assets.open("q6_transition_clip.mp4").use { input ->
            clipFile.outputStream().use { output -> input.copyTo(output) }
        }
        runBlocking {
            container.repository.importFolders(
                listOf(
                    PlannedImportFolder(
                        sourcePath = "Q6/Transition",
                        name = "Q6 转场素材",
                        items = listOf(
                            PlannedImportItem(
                                candidate = MediaCandidate(
                                    uri = Uri.fromFile(clipFile).toString(),
                                    fileName = clipFile.name,
                                    title = "Q6 转场视频",
                                    directoryPath = "Q6/Transition",
                                    mediaType = MediaType.VIDEO,
                                    durationMs = 6_000L,
                                    sizeBytes = clipFile.length(),
                                    dateModifiedMs = 0L,
                                ),
                                relativePath = "Q6 转场视频.mp4",
                                parentPath = "",
                                fileName = clipFile.name,
                            ),
                        ),
                    ),
                ),
            )
            container.repository.observeAllItems().first()
        }
    }

    private fun openFolderAndMedia() {
        val folderName = "Q6 转场素材"
        val mediaTitle = "Q6 转场视频"
        composeRule.waitUntil(timeoutMillis = 15_000L) { hasNodeWithText(folderName) }
        composeRule.waitForIdle()
        composeRule.onNode(hasText(folderName) and hasClickAction()).performClick()
        composeRule.waitForIdle()
        composeRule.waitUntil(timeoutMillis = 15_000L) { hasNodeWithText(mediaTitle) }
        composeRule.waitForIdle()
        composeRule.onNode(hasText(mediaTitle) and hasClickAction()).performClick()
    }

    private fun playbackEnginePlayer(): androidx.media3.common.Player = onMain { (context as OneFrameApplication).container.playbackEngine.player }

    private fun waitForPlaybackStarted() {
        val player = playbackEnginePlayer()
        onMain { player.repeatMode = androidx.media3.common.Player.REPEAT_MODE_ONE }
        val pauseLabel = context.getString(R.string.player_pause)
        composeRule.waitUntil(timeoutMillis = 15_000L) {
            onMain { player.isPlaying && player.currentPosition > 0L }
        }
        composeRule.waitUntil(timeoutMillis = 15_000L) { hasNodeWithContentDescription(pauseLabel) }
    }

    private fun showPlayerControlsIfHidden() {
        val backLabel = context.getString(R.string.player_back)
        if (!hasNodeWithContentDescription(backLabel)) {
            val showControlsLabel = context.getString(R.string.player_show_controls)
            composeRule.waitUntil(timeoutMillis = 15_000L) {
                hasNodeWithContentDescription(showControlsLabel)
            }
            composeRule.onNodeWithContentDescription(showControlsLabel).performClick()
            composeRule.waitUntil(timeoutMillis = 15_000L) { hasNodeWithContentDescription(backLabel) }
        }
    }

    private fun hasFolderContent(): Boolean = composeRule.onAllNodes(hasText("Q6 转场视频") and hasClickAction()).fetchSemanticsNodes().isNotEmpty()

    private fun hasPlayerChrome(): Boolean {
        val chromeTags = listOf(
            PLAYER_CHROME_PROGRESS_TAG,
            PLAYER_CHROME_TOP_ACTIONS_TAG,
            PLAYER_CHROME_TRANSPORT_TAG,
        )
        return chromeTags.any { tag ->
            composeRule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun assertRootFillsWindow(expectLandscape: Boolean) {
        composeRule.waitForIdle()
        val decorView = composeRule.activity.window.decorView
        val windowWidth = decorView.width
        val windowHeight = decorView.height
        val rootBounds = composeRule.onAllNodes(isRoot()).fetchSemanticsNodes()
            .maxBy { node -> node.boundsInRoot.width * node.boundsInRoot.height }
            .boundsInRoot
        assertEquals("根内容宽度必须铺满窗口", windowWidth.toFloat(), rootBounds.width, 1f)
        assertEquals("根内容高度必须铺满窗口", windowHeight.toFloat(), rootBounds.height, 1f)
        if (expectLandscape) {
            assertTrue("横屏窗口宽度必须大于高度", windowWidth > windowHeight)
            assertTrue("横屏根内容必须为横向几何", rootBounds.width > rootBounds.height)
        } else {
            assertTrue("竖屏窗口高度必须大于宽度", windowHeight > windowWidth)
            assertTrue("竖屏根内容必须为纵向几何", rootBounds.height > rootBounds.width)
        }
    }

    @Test
    fun portrait_player_enter_and_exit_returns_to_folder_and_stops_playback() {
        val backLabel = context.getString(R.string.player_back)
        val player = playbackEnginePlayer()

        openFolderAndMedia()
        waitForPlaybackStarted()

        composeRule.waitUntil(timeoutMillis = 15_000L) { !hasFolderContent() }
        assertFalse("进入播放页后目录媒体卡不在台上", hasFolderContent())
        showPlayerControlsIfHidden()
        composeRule.onNodeWithContentDescription(backLabel).performClick()
        composeRule.waitUntil(timeoutMillis = 15_000L) { hasFolderContent() }
        composeRule.waitUntil(timeoutMillis = 15_000L) { !hasPlayerChrome() }
        composeRule.waitUntil(timeoutMillis = 15_000L) {
            onMain { player.currentMediaItem == null && !player.isPlaying }
        }
        assertFalse("竖屏退出落定后播放器控件层不得残留", hasPlayerChrome())
        assertTrue(hasNodeWithText("Q6 转场视频"))
    }

    @Test
    fun landscape_exit_rotates_back_to_portrait_before_popping_to_folder() {
        val backLabel = context.getString(R.string.player_back)
        val enterFullscreenLabel = context.getString(R.string.player_force_landscape)
        val exitFullscreenLabel = context.getString(R.string.player_exit_fullscreen)

        openFolderAndMedia()
        waitForPlaybackStarted()

        showPlayerControlsIfHidden()
        composeRule.waitUntil(timeoutMillis = 15_000L) { hasNodeWithContentDescription(enterFullscreenLabel) }
        composeRule.onNodeWithContentDescription(enterFullscreenLabel).performClick()
        composeRule.waitUntil(timeoutMillis = 15_000L) {
            activityOrientation() == Configuration.ORIENTATION_LANDSCAPE
        }
        composeRule.waitForIdle()
        showPlayerControlsIfHidden()
        composeRule.waitUntil(timeoutMillis = 15_000L) { hasNodeWithContentDescription(exitFullscreenLabel) }
        composeRule.waitForIdle()

        assertTrue("横屏播放页处于横屏窗口", activityOrientation() == Configuration.ORIENTATION_LANDSCAPE)
        assertEquals(Configuration.ORIENTATION_LANDSCAPE, activityOrientation())
        assertRootFillsWindow(expectLandscape = true)
        val player = playbackEnginePlayer()
        composeRule.onNodeWithContentDescription(backLabel).performClick()

        val stillPlayingAtPortraitFlip = java.util.concurrent.atomic.AtomicBoolean(false)
        val observedPortraitFlip = java.util.concurrent.atomic.AtomicBoolean(false)
        composeRule.waitUntil(timeoutMillis = 15_000L) {
            if (activityOrientation() == Configuration.ORIENTATION_PORTRAIT) {
                if (observedPortraitFlip.compareAndSet(false, true)) {
                    stillPlayingAtPortraitFlip.set(onMain { player.currentMediaItem != null })
                }
                true
            } else {
                false
            }
        }
        assertTrue("横屏退出必须先回转竖屏", observedPortraitFlip.get())
        assertTrue(
            "回转落定前不得停播出栈",
            stillPlayingAtPortraitFlip.get(),
        )
        composeRule.waitUntil(timeoutMillis = 15_000L) { hasFolderContent() }
        composeRule.waitUntil(timeoutMillis = 15_000L) { !hasPlayerChrome() }
        composeRule.waitUntil(timeoutMillis = 15_000L) {
            onMain { player.currentMediaItem == null && !player.isPlaying }
        }
        assertFalse("横屏退出落定后播放器控件层不得残留", hasPlayerChrome())
        assertEquals(Configuration.ORIENTATION_PORTRAIT, activityOrientation())
        assertRootFillsWindow(expectLandscape = false)
    }

    private fun activityOrientation(): Int = composeRule.activity.resources.configuration.orientation

    private fun <T> onMain(block: () -> T): T {
        val result = AtomicReference<T>()
        val failure = AtomicReference<Throwable?>()
        instrumentation.runOnMainSync {
            try {
                result.set(block())
            } catch (throwable: Throwable) {
                failure.set(throwable)
            }
        }
        failure.get()?.let { throw it }
        @Suppress("UNCHECKED_CAST")
        return result.get() as T
    }

    private fun hasNodeWithText(text: String): Boolean = composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun hasNodeWithContentDescription(description: String): Boolean = composeRule.onAllNodesWithContentDescription(description).fetchSemanticsNodes().isNotEmpty()

    private fun grantNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val command = "pm grant ${context.packageName} ${Manifest.permission.POST_NOTIFICATIONS}"
        val descriptor = instrumentation.uiAutomation.executeShellCommand(command)
        ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
    }
}
