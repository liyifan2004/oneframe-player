/*
[INPUT]: 依赖 Compose UI Test（createComposeRule、onRoot）、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Roborazzi（captureRoboImage、RoborazziOptions）、Compose foundation（background、layout（Box/Column/fillMaxSize/fillMaxWidth/heightIn/padding/size）、shape）、runtime（getValue、key、mutableFloatStateOf、mutableStateOf、setValue）、ui（Alignment、Modifier、draw.clip、unit.dp）、OneFrameTheme、domain（AppAccentId、AppAppearance、AppThemeMode、SleepTimerOption、SleepTimerPolicy、PlaybackSpeedPolicy）、testing.DebugVariantComposeUiRule、ui.components（AppRuler、AppRulerMajorTick、AppRulerOptions）、ui.player（SleepTimerSheetContent、PlayerSpeedSheetContent）与 ui.theme（AppComponentTokens、AppIconSize、AppRadii、AppSheetShape、appDesignPalette）
[OUTPUT]: 导出 Q15RedesignScreenshotTest（G-38 定时面板关闭/开启/倒计时中/定时到本集结束 × 浅深 8 张、G-39 倍速面板 1.0×/1.5×/4.0× 三态 × 浅深 6 张、G-40 刻度尺组件 0/45/倍速 1.5× 三态 × 浅深 6 张，共 20 张 q15_* PNG 到 app/src/test/screenshots）
[POS]: test/ui/screenshots 的 Q15 刻度尺与面板重做批次（G-38–G-40）Roborazzi 验收证据测试。使用真实 SleepTimerSheetContent、PlayerSpeedSheetContent 与 AppRuler 渲染，仅在 Roborazzi record/verify/compare 任务下执行，普通单测经 RuleChain 前置假设跳过。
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.PlaybackSpeedPolicy
import com.liyifan.oneframe.domain.SleepTimerOption
import com.liyifan.oneframe.domain.SleepTimerPolicy
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.components.AppRuler
import com.liyifan.oneframe.ui.components.AppRulerMajorTick
import com.liyifan.oneframe.ui.components.AppRulerOptions
import com.liyifan.oneframe.ui.player.PlayerSpeedSheetContent
import com.liyifan.oneframe.ui.player.SleepTimerSheetContent
import com.liyifan.oneframe.ui.player.SleepTimerSheetState
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppRadii
import com.liyifan.oneframe.ui.theme.AppSheetShape
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.controlTrack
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
class Q15RedesignScreenshotTest {
    private val composeRule = createComposeRule()

    private val roborazziTaskGate = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val enabled = ROBORAZZI_TASK_PROPERTIES.any { property ->
                    System.getProperty(property) == "true"
                }
                assumeTrue("Q15 刻度尺截图仅在 Roborazzi record/verify/compare 任务下执行", enabled)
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
    fun capture_g38_timer_panel_off_on_and_countdown() {
        var appearance by mutableStateOf(lightAppearance)
        var activeOption by mutableStateOf<SleepTimerOption?>(null)
        var customMinutes by mutableStateOf<Int?>(null)
        var remaining by mutableStateOf<String?>(null)
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                SheetStage {
                    SleepTimerSheetContent(
                        state = SleepTimerSheetState(
                            activeOption = activeOption,
                            activeCustomMinutes = customMinutes,
                            remainingText = remaining,
                        ),
                        onSelectMinutes = {},
                        onEndOfCurrentChange = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        listOf(lightAppearance to "light", darkAppearance to "dark").forEach { (target, theme) ->
            composeRule.runOnUiThread {
                appearance = target
                activeOption = null
                customMinutes = null
                remaining = null
            }
            composeRule.waitForIdle()
            capture("q15_g38_timer_off_${theme}_w400dp.png")
            composeRule.runOnUiThread {
                activeOption = SleepTimerOption.CUSTOM
                customMinutes = 30
                remaining = "30:00"
            }
            composeRule.waitForIdle()
            capture("q15_g38_timer_on_${theme}_w400dp.png")
            composeRule.runOnUiThread {
                activeOption = SleepTimerOption.CUSTOM
                customMinutes = 25
                remaining = "24:39"
            }
            composeRule.waitForIdle()
            capture("q15_g38_timer_countdown_${theme}_w400dp.png")
            composeRule.runOnUiThread {
                activeOption = SleepTimerOption.END_OF_CURRENT
                customMinutes = null
                remaining = null
            }
            composeRule.waitForIdle()
            capture("q15_g38_timer_end_of_current_${theme}_w400dp.png")
        }
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
    fun capture_g39_speed_panel_three_states() {
        var appearance by mutableStateOf(lightAppearance)
        var speed by mutableFloatStateOf(1f)
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                SheetStage {
                    key(speed) {
                        PlayerSpeedSheetContent(
                            currentSpeed = speed,
                            onSpeedPreview = {},
                            onSpeedCommit = {},
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        listOf(lightAppearance to "light", darkAppearance to "dark").forEach { (target, theme) ->
            composeRule.runOnUiThread {
                appearance = target
                speed = 1f
            }
            composeRule.waitForIdle()
            capture("q15_g39_speed_default_${theme}_w400dp.png")
            composeRule.runOnUiThread { speed = 1.5f }
            composeRule.waitForIdle()
            capture("q15_g39_speed_mid_${theme}_w400dp.png")
            composeRule.runOnUiThread { speed = 4f }
            composeRule.waitForIdle()
            capture("q15_g39_speed_max_${theme}_w400dp.png")
        }
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
    fun capture_g40_ruler_component_timer_zero() {
        captureRulerState(
            filePattern = "q15_g40_ruler_timer_zero_{theme}_w400dp.png",
            value = 0f,
            options = timerRulerOptions(),
        )
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
    fun capture_g40_ruler_component_timer_mid() {
        captureRulerState(
            filePattern = "q15_g40_ruler_timer_mid_{theme}_w400dp.png",
            value = 45f,
            options = timerRulerOptions(),
        )
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
    fun capture_g40_ruler_component_speed_mid() {
        captureRulerState(
            filePattern = "q15_g40_ruler_speed_mid_{theme}_w400dp.png",
            value = 1.5f,
            options = speedRulerOptions(),
        )
    }

    private fun captureRulerState(
        filePattern: String,
        value: Float,
        options: AppRulerOptions,
    ) {
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(appDesignPalette.bg),
                ) {
                    Column(
                        modifier = Modifier
                            .padding(horizontal = 20.dp, vertical = 24.dp)
                            .testTag("q15_ruler_stage")
                            .background(appDesignPalette.surface)
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                    ) {
                        AppRuler(
                            value = value,
                            onValueChange = {},
                            modifier = Modifier.fillMaxWidth(),
                            options = options,
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        listOf(lightAppearance to "light", darkAppearance to "dark").forEach { (target, theme) ->
            composeRule.runOnUiThread { appearance = target }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("q15_ruler_stage").captureRoboImage(
                filePath = filePattern.replace("{theme}", theme),
                roborazziOptions = roborazziOptions,
            )
        }
    }

    private fun timerRulerOptions(): AppRulerOptions = AppRulerOptions(
        valueRange = 0f..SleepTimerPolicy.RULER_MAX_MINUTES.toFloat(),
        step = 1f,
        minorTickStep = SleepTimerPolicy.RULER_STRONG_STEP_MINUTES.toFloat(),
        majorTicks = SleepTimerPolicy.RULER_MAJOR_MINUTES.map { minutes ->
            AppRulerMajorTick(
                value = minutes.toFloat(),
                label = minutes.toString(),
                contentDescription = if (minutes == 0) "关闭定时" else "$minutes 分钟",
            )
        },
        strongHapticValues = SleepTimerPolicy.RULER_STRONG_MINUTES.map { it.toFloat() },
        circularLabels = true,
        contentDescription = "定时时长刻度尺",
        valueDescription = { value -> if (value == 0f) "关闭定时" else "${value.toInt()} 分钟" },
    )

    private fun speedRulerOptions(): AppRulerOptions = AppRulerOptions(
        valueRange = PlaybackSpeedPolicy.MIN_SPEED..PlaybackSpeedPolicy.MAX_SPEED,
        step = PlaybackSpeedPolicy.FINE_STEP,
        minorTickStep = PlaybackSpeedPolicy.RULER_MINOR_TICK_STEP,
        majorTicks = PlaybackSpeedPolicy.RULER_MAJOR_SPEEDS.map { speed ->
            val label = PlaybackSpeedPolicy.formatDisplay(speed)
            AppRulerMajorTick(value = speed, label = label, contentDescription = label)
        },
        strongHapticValues = PlaybackSpeedPolicy.RULER_MAJOR_SPEEDS,
        circularLabels = true,
        contentDescription = "播放速度刻度尺",
        valueDescription = { value -> PlaybackSpeedPolicy.formatDisplay(value) },
    )

    private fun capture(fileName: String) {
        composeRule.onRoot().captureRoboImage(filePath = fileName, roborazziOptions = roborazziOptions)
    }

    @Composable
    private fun SheetStage(content: @Composable () -> Unit) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(appDesignPalette.bg),
        ) {
            val maxSheetHeight = maxHeight * 0.9f
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .heightIn(max = maxSheetHeight)
                    .clip(AppSheetShape)
                    .background(appDesignPalette.surface),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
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
                            .background(appDesignPalette.controlTrack),
                    )
                }
                Box(modifier = Modifier.fillMaxWidth()) {
                    content()
                }
            }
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
