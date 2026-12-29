/*
[INPUT]: 依赖 android.graphics.Bitmap、android.net.Uri、MainActivity、OneFrameApplication、domain 导入模型、Compose UI Test（createAndroidComposeRule、onAllNodesWithText、onAllNodesWithContentDescription、onNodeWithContentDescription、onRoot、performClick、mainClock、captureToImage）、Robolectric 无关的 androidx.test.ext.junit.runners.AndroidJUnit4、InstrumentationRegistry 与 R.string 播放页文案
[OUTPUT]: 导出 PlayerTransitionEvidenceTest（仅在 instrumentation 参数 q6Capture=true 时执行：逐帧导出竖屏进入/退出与横屏退出回转 + 折叠帧与转场落定帧 PNG 到应用外部目录 q6frames，默认跳过）
[POS]: androidTest/flow 的 G-19 转场逐帧取证辅助测试。复用生产 MainActivity 与 AppNavHost，冻结 Compose 测试时钟逐帧推进并 captureToImage 写盘，供人工验收转场连续性；CI 无 q6Capture 参数时经 Assume 跳过。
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
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import java.io.File
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class PlayerTransitionEvidenceTest {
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

    private fun grantNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val command = "pm grant ${context.packageName} ${Manifest.permission.POST_NOTIFICATIONS}"
        val descriptor = instrumentation.uiAutomation.executeShellCommand(command)
        ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
    }

    private fun seedProductionLibrary() {
        grantNotificationPermissionIfNeeded()
        val application = context as OneFrameApplication
        val container = application.container
        val dark = InstrumentationRegistry.getArguments().getString("q6Appearance") == "dark"
        container.settingsRepository.setAppearance(
            AppAppearance(
                mode = if (dark) AppThemeMode.DARK else AppThemeMode.LIGHT,
                accent = AppAccentId.AMBER,
            ),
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

    private fun frameDirectory(): File {
        val dir = File(context.getExternalFilesDir(null), "q6frames")
        dir.mkdirs()
        return dir
    }

    private fun saveFrame(prefix: String, index: Int): File {
        val descriptor = instrumentation.uiAutomation.executeShellCommand("screencap -p")
        val pngBytes = ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
        val file = File(frameDirectory(), String.format(java.util.Locale.US, "%s_%02d.png", prefix, index))
        file.writeBytes(pngBytes)
        return file
    }

    private fun hasNodeWithText(text: String): Boolean = composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun hasNodeWithContentDescription(description: String): Boolean = composeRule.onAllNodesWithContentDescription(description).fetchSemanticsNodes().isNotEmpty()

    private fun hasFolderContent(): Boolean = composeRule.onAllNodes(hasText("Q6 转场视频") and hasClickAction()).fetchSemanticsNodes().isNotEmpty()

    private fun waitForPlayerReady() {
        val player = onMain {
            (context as OneFrameApplication).container.playbackEngine.player.also {
                it.repeatMode = androidx.media3.common.Player.REPEAT_MODE_ONE
            }
        }
        val pauseLabel = context.getString(R.string.player_pause)
        composeRule.waitUntil(timeoutMillis = 15_000L) {
            onMain { player.isPlaying && player.currentPosition > 0L }
        }
        composeRule.waitUntil(timeoutMillis = 15_000L) { hasNodeWithContentDescription(pauseLabel) }
    }

    private fun ensureControlsVisible() {
        val backLabel = context.getString(R.string.player_back)
        if (!hasNodeWithContentDescription(backLabel)) {
            val showControlsLabel = context.getString(R.string.player_show_controls)
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                hasNodeWithContentDescription(showControlsLabel)
            }
            composeRule.onNodeWithContentDescription(showControlsLabel).performClick()
            composeRule.waitUntil(timeoutMillis = 5_000L) { hasNodeWithContentDescription(backLabel) }
        }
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

    @Test
    fun capture_g19_transition_frames() {
        assumeTrue(
            "仅 q6Capture=true 时导出逐帧截图",
            InstrumentationRegistry.getArguments().getString("q6Capture") == "true",
        )
        val backLabel = context.getString(R.string.player_back)
        val enterLabel = context.getString(R.string.player_force_landscape)
        val exitLabel = context.getString(R.string.player_exit_fullscreen)

        composeRule.waitUntil(timeoutMillis = 15_000L) { hasNodeWithText("Q6 转场素材") }
        composeRule.waitForIdle()
        composeRule.onNode(hasText("Q6 转场素材") and hasClickAction()).performClick()
        composeRule.waitForIdle()
        composeRule.waitUntil(timeoutMillis = 15_000L) { hasNodeWithText("Q6 转场视频") }
        composeRule.waitForIdle()
        saveFrame("tile_start", 0)

        // 竖屏进入：冻结时钟逐帧采集。
        composeRule.mainClock.autoAdvance = false
        composeRule.onNode(hasText("Q6 转场视频") and hasClickAction()).performClick()
        for (index in 0 until 40) {
            composeRule.mainClock.advanceTimeBy(16L)
            saveFrame("enter", index)
        }
        composeRule.mainClock.autoAdvance = true
        waitForPlayerReady()
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(800L)
        composeRule.waitForIdle()

        // 竖屏退出：冻结时钟逐帧采集。
        ensureControlsVisible()
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithContentDescription(backLabel).performClick()
        for (index in 0 until 55) {
            composeRule.mainClock.advanceTimeBy(16L)
            saveFrame("exit", index)
        }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitUntil(timeoutMillis = 15_000L) { hasFolderContent() }
        composeRule.waitForIdle()
        reopenFolderAndSaveSettled("tile_landed_settled")

        // 再次进入并切横屏。
        composeRule.onNode(hasText("Q6 转场视频") and hasClickAction()).performClick()
        waitForPlayerReady()
        composeRule.waitForIdle()
        ensureControlsVisible()
        composeRule.onNodeWithContentDescription(enterLabel).performClick()
        composeRule.waitUntil(timeoutMillis = 15_000L) {
            activityOrientation() == Configuration.ORIENTATION_LANDSCAPE
        }
        composeRule.waitUntil(timeoutMillis = 15_000L) { hasNodeWithContentDescription(exitLabel) }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.waitForIdle()

        // 横屏退出：先保存稳定横屏帧，再冻结时钟逐帧推进（回转与折叠）。
        saveFrame("landscape_player", 0)
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithContentDescription(backLabel).performClick()
        composeRule.mainClock.advanceTimeBy(16L)
        val flipDeadline = System.currentTimeMillis() + 5_000L
        while (activityOrientation() != Configuration.ORIENTATION_PORTRAIT &&
            System.currentTimeMillis() < flipDeadline
        ) {
            Thread.sleep(10L)
        }
        var frame = 0
        var collapseFramesRemaining = -1
        while (frame < 160) {
            composeRule.mainClock.advanceTimeBy(16L)
            saveFrame("landscape_exit", frame)
            if (collapseFramesRemaining < 0 && hasFolderContent()) {
                collapseFramesRemaining = 65
            } else if (collapseFramesRemaining > 0) {
                collapseFramesRemaining -= 1
            } else if (collapseFramesRemaining == 0) {
                break
            }
            frame += 1
        }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        reopenFolderAndSaveSettled("landscape_landed_settled")
    }

    /**
     * 转场完全落定后回到首页再进入同一目录页采集静止落定帧：
     * 转场结束时模拟器键盘输入模式会把焦点还给目录返回键，静止采集会带焦点环与气泡；
     * 重新进入目录页可得到与 tile_start 同源的干净静止页面，仍包含落定后的 Finished 角标且无控件/进度残影。
     */
    private fun reopenFolderAndSaveSettled(prefix: String) {
        val folderBackLabel = context.getString(R.string.folder_back)
        composeRule.onNodeWithContentDescription(folderBackLabel).performClick()
        composeRule.waitUntil(timeoutMillis = 15_000L) { hasNodeWithText("Q6 转场素材") }
        composeRule.waitForIdle()
        composeRule.onNode(hasText("Q6 转场素材") and hasClickAction()).performClick()
        composeRule.waitUntil(timeoutMillis = 15_000L) { hasNodeWithText("Q6 转场视频") }
        composeRule.waitForIdle()
        saveFrame(prefix, 0)
    }
}
