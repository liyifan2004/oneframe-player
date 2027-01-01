/*
[INPUT]: 依赖 Compose UI Test（createComposeRule、onRoot、onNodeWithTag、onNodeWithText、performScrollTo）、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Roborazzi（captureRoboImage、RoborazziOptions）、Compose foundation（background、layout（Box/BoxWithConstraints/Column/fillMaxSize/fillMaxWidth/heightIn/padding/size）、shape）、runtime（getValue、key、mutableFloatStateOf、mutableStateOf、setValue）、ui（Alignment、Modifier、draw.clip、platform.testTag、unit.dp）、OneFrameTheme、domain（AppAccentId、AppAppearance、AppThemeMode、AudioEqualizerPolicy、EqualizerPreset、VolumeGainPolicy）、testing.DebugVariantComposeUiRule、ui.components（AppRuler、AppRulerMajorTick、AppRulerOptions、AppSlider、AppSliderOptions）、ui.player.VolumeSheetContent、ui.theme（AppComponentTokens、AppIconSize、AppRadii、AppSheetShape、appDesignPalette、controlTrack）、R.string.player_action_done 与 ApplicationProvider
[OUTPUT]: 导出 Q20RedesignScreenshotTest（G-46 音量面板 0%/100%/300% 均衡器关与 100% 均衡器开 × 浅深 8 张、均衡器开启滚动到底 × 浅深 2 张、300% 软件增益 font 1.5 × 浅深 2 张、G-47 音量刻度尺组件 150%（含 100% 边界标记）与均衡器频段 AppSlider 组件 +5 dB / 0 dB × 浅深 4 张，共 16 张 q20_* PNG 到 app/src/test/screenshots）
[POS]: test/ui/screenshots 的 Q20 音量面板与均衡器频段滑杆批次 Roborazzi 验收证据测试。使用真实 VolumeSheetContent、AppRuler 与 AppSlider 渲染，仅在 Roborazzi record/verify/compare 任务下执行，普通单测经 RuleChain 前置假设跳过。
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
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.AudioEqualizerPolicy
import com.liyifan.oneframe.domain.EqualizerPreset
import com.liyifan.oneframe.domain.VolumeGainPolicy
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.components.AppRuler
import com.liyifan.oneframe.ui.components.AppRulerMajorTick
import com.liyifan.oneframe.ui.components.AppRulerOptions
import com.liyifan.oneframe.ui.components.AppSlider
import com.liyifan.oneframe.ui.components.AppSliderOptions
import com.liyifan.oneframe.ui.player.VolumeSheetContent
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
class Q20RedesignScreenshotTest {
    private val composeRule = createComposeRule()

    private val roborazziTaskGate = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val enabled = ROBORAZZI_TASK_PROPERTIES.any { property ->
                    System.getProperty(property) == "true"
                }
                assumeTrue("Q20 音量面板截图仅在 Roborazzi record/verify/compare 任务下执行", enabled)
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
    private val equalizerBands = listOf(-6, 0, 5, 0, 8)

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
    fun capture_q20_volume_panel_volume_states_and_equalizer_off_on() {
        var appearance by mutableStateOf(lightAppearance)
        var level by mutableFloatStateOf(0f)
        var equalizerEnabled by mutableStateOf(false)
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                SheetStage {
                    VolumeSheetContent(
                        level = level,
                        onLevelChange = {},
                        onCommit = {},
                        onDismiss = {},
                        equalizerSupported = true,
                        equalizerEnabled = equalizerEnabled,
                        selectedPreset = EqualizerPreset.CUSTOM,
                        bandValues = if (equalizerEnabled) equalizerBands else null,
                    )
                }
            }
        }
        composeRule.waitForIdle()
        listOf(lightAppearance to "light", darkAppearance to "dark").forEach { (target, theme) ->
            composeRule.runOnUiThread {
                appearance = target
                level = 0f
                equalizerEnabled = false
            }
            composeRule.waitForIdle()
            capture("q20_g46_volume_0_off_${theme}_w400dp.png")
            composeRule.runOnUiThread {
                level = 1f
                equalizerEnabled = false
            }
            composeRule.waitForIdle()
            capture("q20_g46_volume_100_off_${theme}_w400dp.png")
            composeRule.runOnUiThread {
                level = 3f
                equalizerEnabled = false
            }
            composeRule.waitForIdle()
            capture("q20_g46_volume_300_off_${theme}_w400dp.png")
            composeRule.runOnUiThread {
                level = 1f
                equalizerEnabled = true
            }
            composeRule.waitForIdle()
            capture("q20_g46_volume_100_on_${theme}_w400dp.png")
        }
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
    fun capture_q20_volume_ruler_component() {
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                ComponentStage(tag = "q20_ruler_stage") {
                    AppRuler(
                        value = 1.5f,
                        onValueChange = {},
                        modifier = Modifier.fillMaxWidth(),
                        options = volumeRulerOptions(),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        listOf(lightAppearance to "light", darkAppearance to "dark").forEach { (target, theme) ->
            composeRule.runOnUiThread { appearance = target }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("q20_ruler_stage").captureRoboImage(
                filePath = "q20_g47_ruler_volume_150_${theme}_w400dp.png",
                roborazziOptions = roborazziOptions,
            )
        }
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
    fun capture_q20_equalizer_slider_component() {
        captureSliderComponent(
            filePattern = "q20_g47_slider_eq_band_{theme}_w400dp.png",
            value = 5f,
        )
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
    fun capture_q20_equalizer_slider_component_zero_db() {
        captureSliderComponent(
            filePattern = "q20_g47_slider_eq_band_zero_{theme}_w400dp.png",
            value = 0f,
        )
    }

    private fun captureSliderComponent(filePattern: String, value: Float) {
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                ComponentStage(tag = "q20_slider_stage") {
                    AppSlider(
                        value = value,
                        onValueChange = {},
                        modifier = Modifier.fillMaxWidth(),
                        options = equalizerSliderOptions(),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        listOf(lightAppearance to "light", darkAppearance to "dark").forEach { (target, theme) ->
            composeRule.runOnUiThread { appearance = target }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("q20_slider_stage").captureRoboImage(
                filePath = filePattern.replace("{theme}", theme),
                roborazziOptions = roborazziOptions,
            )
        }
    }

    private fun equalizerSliderOptions(): AppSliderOptions = AppSliderOptions(
        valueRange = AudioEqualizerPolicy.MIN_GAIN_DB.toFloat()..AudioEqualizerPolicy.MAX_GAIN_DB.toFloat(),
        steps = AudioEqualizerPolicy.BAND_SLIDER_STEPS,
        contentDescription = "均衡器 60 Hz 频段",
        centerTickValue = AudioEqualizerPolicy.BAND_CENTER_GAIN_DB,
        magneticAnchors = listOf(AudioEqualizerPolicy.BAND_CENTER_GAIN_DB),
        magneticRange = AudioEqualizerPolicy.BAND_MAGNETIC_RANGE_DB,
        strongHapticValues = listOf(AudioEqualizerPolicy.BAND_CENTER_GAIN_DB),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
    fun capture_q20_volume_panel_font_scale_15() {
        var appearance by mutableStateOf(lightAppearance)
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1.5f) {
                SheetStage {
                    VolumeSheetContent(
                        level = 3f,
                        onLevelChange = {},
                        onCommit = {},
                        onDismiss = {},
                        equalizerSupported = true,
                        equalizerEnabled = false,
                    )
                }
            }
        }
        composeRule.waitForIdle()
        listOf(lightAppearance to "light", darkAppearance to "dark").forEach { (target, theme) ->
            composeRule.runOnUiThread { appearance = target }
            composeRule.waitForIdle()
            capture("q20_g46_volume_300_font15_${theme}_w400dp.png")
        }
    }

    @Test
    @Config(qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
    fun capture_q20_volume_panel_equalizer_scrolled_bottom() {
        var appearance by mutableStateOf(lightAppearance)
        val doneText = ApplicationProvider.getApplicationContext<Application>()
            .getString(R.string.player_action_done)
        composeRule.setContent {
            OneFrameTheme(appearance = appearance, fontScale = 1f) {
                SheetStage {
                    key(appearance) {
                        VolumeSheetContent(
                            level = 1f,
                            onLevelChange = {},
                            onCommit = {},
                            onDismiss = {},
                            equalizerSupported = true,
                            equalizerEnabled = true,
                            selectedPreset = EqualizerPreset.CUSTOM,
                            bandValues = equalizerBands,
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        listOf(lightAppearance to "light", darkAppearance to "dark").forEach { (target, theme) ->
            composeRule.runOnUiThread { appearance = target }
            composeRule.waitForIdle()
            composeRule.onNodeWithText(doneText).performScrollTo()
            composeRule.waitForIdle()
            capture("q20_g46_volume_100_on_bottom_${theme}_w400dp.png")
        }
    }

    private fun volumeRulerOptions(): AppRulerOptions = AppRulerOptions(
        valueRange = VolumeGainPolicy.MIN_LEVEL..VolumeGainPolicy.MAX_LEVEL,
        step = VolumeGainPolicy.RULER_STEP,
        minorTickStep = VolumeGainPolicy.RULER_MINOR_TICK_STEP,
        majorTicks = VolumeGainPolicy.RULER_MAJOR_LEVELS.map { level ->
            AppRulerMajorTick(
                value = level,
                label = VolumeGainPolicy.percentLabel(level).removeSuffix("%"),
                contentDescription = VolumeGainPolicy.percentLabel(level),
            )
        },
        strongHapticValues = VolumeGainPolicy.RULER_STRONG_LEVELS,
        circularLabels = true,
        contentDescription = "播放音量刻度尺",
        valueDescription = { value -> "音量 ${VolumeGainPolicy.percentLabel(value)}" },
        boundaryValue = VolumeGainPolicy.DEFAULT_LEVEL,
    )

    private fun capture(fileName: String) {
        composeRule.onRoot().captureRoboImage(filePath = fileName, roborazziOptions = roborazziOptions)
    }

    @Composable
    private fun ComponentStage(
        tag: String,
        content: @Composable () -> Unit,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(appDesignPalette.bg),
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 24.dp)
                    .testTag(tag)
                    .background(appDesignPalette.surface)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
            ) {
                content()
            }
        }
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
