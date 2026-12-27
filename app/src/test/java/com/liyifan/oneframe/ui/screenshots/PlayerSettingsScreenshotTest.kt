/*
[INPUT]: 依赖 Compose UI Test（createComposeRule、onRoot）、Robolectric（AndroidJUnit4、Config、GraphicsMode）、Roborazzi（captureRoboImage、RoborazziOptions）、Compose foundation（Box、BoxWithConstraints、Column、background、clip、fillMaxSize、fillMaxWidth、heightIn、padding）、runtime（getValue、mutableStateOf、setValue）、ui（Alignment、Modifier）、OneFrameTheme、AppAppearance/AppThemeMode/AppAccentId、domain（AppSettings、MediaType）、testing（DebugVariantComposeUiRule、makeMediaItem）、ui.player（PlayerSettingsSheetContent、PlayerSettingsState、PlayerSettingsCallbacks）与 ui.theme（AppSpacing、appColors）
[OUTPUT]: 导出 PlayerSettingsScreenshotTest（播放设置面板浅色/深色 × 顶部与滚动到常驻显示/步长分区各 1 张、竖屏 400dp 共 6 张 golden 截图，输出到 app/src/test/screenshots）
[POS]: test/ui/screenshots 的播放设置面板 Roborazzi 截图回归测试。仅在 Roborazzi record/verify/compare 任务下执行，普通 testDebugUnitTest 经 RuleChain 前置假设跳过；在底部弹层舞台中渲染 PlayerSettingsSheetContent 全部设置分区。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.screenshots

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppSettings
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.testing.makeMediaItem
import com.liyifan.oneframe.ui.player.PlayerSettingsCallbacks
import com.liyifan.oneframe.ui.player.PlayerSettingsSheetContent
import com.liyifan.oneframe.ui.player.PlayerSettingsState
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.appColors
import com.liyifan.oneframe.ui.theme.controlBorder
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class PlayerSettingsScreenshotTest {
    private val composeRule = createComposeRule()

    private val roborazziTaskGate = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val enabled = ROBORAZZI_TASK_PROPERTIES.any { property ->
                    System.getProperty(property) == "true"
                }
                assumeTrue(
                    "播放设置面板 golden 截图仅在 Roborazzi record/verify/compare 任务下执行",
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

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
    fun capture_player_settings_sheet_light_and_dark() {
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                PlayerSettingsSheetStage()
            }
        }
        composeRule.waitForIdle()
        listOf(
            lightAppearance to "player_settings_sheet_light_w400dp.png",
            darkAppearance to "player_settings_sheet_dark_w400dp.png",
        ).forEach { (nextAppearance, fileName) ->
            composeRule.runOnUiThread { appearance = nextAppearance }
            composeRule.waitForIdle()
            composeRule.onRoot().captureRoboImage(filePath = fileName, roborazziOptions = roborazziOptions)
        }
        // 滚动到常驻显示与步长分区，验证浅深两态下新开关与两个步长行的可读性。
        val context = ApplicationProvider.getApplicationContext<Application>()
        composeRule.onNodeWithText(context.getString(R.string.player_settings_rewind_step_title))
            .performScrollTo()
        composeRule.waitForIdle()
        listOf(
            lightAppearance to "player_settings_sheet_scrolled_light_w400dp.png",
            darkAppearance to "player_settings_sheet_scrolled_dark_w400dp.png",
        ).forEach { (nextAppearance, fileName) ->
            composeRule.runOnUiThread { appearance = nextAppearance }
            composeRule.waitForIdle()
            composeRule.onRoot().captureRoboImage(filePath = fileName, roborazziOptions = roborazziOptions)
        }
        composeRule.onNodeWithText(context.getString(R.string.player_settings_forward_step_title))
            .performScrollTo()
        composeRule.waitForIdle()
        listOf(
            lightAppearance to "player_settings_sheet_steps_light_w400dp.png",
            darkAppearance to "player_settings_sheet_steps_dark_w400dp.png",
        ).forEach { (nextAppearance, fileName) ->
            composeRule.runOnUiThread { appearance = nextAppearance }
            composeRule.waitForIdle()
            composeRule.onRoot().captureRoboImage(filePath = fileName, roborazziOptions = roborazziOptions)
        }
    }

    @Composable
    private fun PlayerSettingsSheetStage() {
        val item = makeMediaItem(id = 7L, title = "测试视频", fileName = "测试视频.mp4", mediaType = MediaType.VIDEO)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(appColors.background),
        ) {
            val maxSheetHeight = maxHeight * 0.9f
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .heightIn(max = maxSheetHeight)
                    .clip(MaterialTheme.shapes.extraLarge)
                    .background(appColors.surface),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PlayerSheetHandleSample()
                Box(
                    modifier = Modifier
                        .fillMaxWidth(),
                ) {
                    PlayerSettingsSheetContent(
                        state = PlayerSettingsState(
                            item = item,
                            isVideo = true,
                            currentSpeed = 1f,
                            brightnessValue = 0.5f,
                            resizeIndex = 0,
                            settings = AppSettings(),
                            positionMs = { 0L },
                            durationMs = { 60_000L },
                        ),
                        callbacks = PlayerSettingsCallbacks(
                            onTracksClick = {},
                            onTagsClick = {},
                            onOpenDirectory = {},
                            onOpenGlobalSettings = {},
                            onToggleScreenRecording = {},
                            onCaptureFrame = {},
                            onStepFrame = {},
                            onSharePlaybackPosition = {},
                            onShareMediaFile = {},
                            onOpenMediaExternally = {},
                        ),
                    )
                }
            }
        }
    }

    @Composable
    private fun PlayerSheetHandleSample() {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AppComponentTokens.TouchTarget),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(width = AppIconSize.s32, height = AppComponentTokens.ProgressHeight)
                    .clip(AppRadii.pill)
                    .background(appColors.controlBorder),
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
