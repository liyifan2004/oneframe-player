/*
[INPUT]: 依赖 JUnit 4、Robolectric（RobolectricTestRunner、@Config、@GraphicsMode）、android.app.Application、Compose UI Test（createComposeRule）、Compose Material3（CheckboxColors、RadioButtonColors、SliderColors、SwitchColors）与 Compose ui.graphics.Color、domain（AppAccentId、AppAppearance、AppThemeMode）、ui.theme（OneFrameTheme、appDesignPalette、appSwitchColors、appCheckboxColors、appRadioButtonColors、appSliderColors、MediaOverlayTokens、mediaPrimaryButtonColors、toLegacyAppColors）与 testing.DebugVariantComposeUiRule
[OUTPUT]: 导出 ControlColorsTest（开关、单选、滑杆配色逐项等于语义 token，复选框配色函数可组合调用，播放器主按钮在媒体覆盖层与主题表面两种场景取色正确，2 个用例）
[POS]: test/ui/theme 的控件配色契约测试。ControlColors.kt 是所有表单控件的配色唯一入口，本测试锁住它与色板 token 的对应关系，防止控件颜色悄悄偏离语义 token
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import android.app.Application
import androidx.compose.material3.CheckboxColors
import androidx.compose.material3.RadioButtonColors
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SwitchColors
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class ControlColorsTest {
    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    /** 组合期读出的控件颜色；Material3 配色类的取值属性是 @Composable 读取，必须在组合里取。 */
    private class ControlColorSamples {
        var switch: SwitchColors? = null
        var checkbox: CheckboxColors? = null
        var radio: RadioButtonColors? = null
        var slider: SliderColors? = null
        var switchCheckedThumb: Color? = null
        var switchCheckedTrack: Color? = null
        var switchCheckedBorder: Color? = null
        var switchUncheckedThumb: Color? = null
        var switchUncheckedTrack: Color? = null
        var switchUncheckedBorder: Color? = null
        var radioSelected: Color? = null
        var radioUnselected: Color? = null
        var sliderThumb: Color? = null
        var sliderActiveTrack: Color? = null
        var sliderInactiveTrack: Color? = null
        var palette: AppDesignPalette? = null
    }

    @Test
    fun form_control_colors_follow_palette_tokens() {
        val samples = ControlColorSamples()
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.DARK, accent = AppAccentId.MOSS)) {
                val switch = appSwitchColors().also { samples.switch = it }
                val checkbox = appCheckboxColors().also { samples.checkbox = it }
                val radio = appRadioButtonColors().also { samples.radio = it }
                val slider = appSliderColors().also { samples.slider = it }
                samples.switchCheckedThumb = switch.checkedThumbColor
                samples.switchCheckedTrack = switch.checkedTrackColor
                samples.switchCheckedBorder = switch.checkedBorderColor
                samples.switchUncheckedThumb = switch.uncheckedThumbColor
                samples.switchUncheckedTrack = switch.uncheckedTrackColor
                samples.switchUncheckedBorder = switch.uncheckedBorderColor
                samples.radioSelected = radio.selectedColor
                samples.radioUnselected = radio.unselectedColor
                samples.sliderThumb = slider.thumbColor
                samples.sliderActiveTrack = slider.activeTrackColor
                samples.sliderInactiveTrack = slider.inactiveTrackColor
                samples.palette = appDesignPalette
            }
        }
        composeRule.waitForIdle()
        val tokens = requireNotNull(samples.palette)
        assertEquals(tokens.onAccent, samples.switchCheckedThumb)
        assertEquals(tokens.accent, samples.switchCheckedTrack)
        assertEquals(tokens.accent, samples.switchCheckedBorder)
        assertEquals(tokens.textTertiary, samples.switchUncheckedThumb)
        assertEquals(tokens.controlTrack, samples.switchUncheckedTrack)
        assertEquals(tokens.textTertiary, samples.switchUncheckedBorder)
        assertEquals(tokens.accent, samples.radioSelected)
        assertEquals(tokens.textSecondary, samples.radioUnselected)
        assertEquals(tokens.accent, samples.sliderThumb)
        assertEquals(tokens.accent, samples.sliderActiveTrack)
        assertEquals(tokens.controlTrack, samples.sliderInactiveTrack)
    }

    @Test
    fun media_primary_button_colors_switch_between_overlay_and_theme_surface() {
        val legacy = appDesignPalette(AppThemeMode.LIGHT, AppAccentId.BERRY).toLegacyAppColors(isLight = true)
        val overlay = legacy.mediaPrimaryButtonColors(onMediaOverlay = true)
        assertEquals(MediaOverlayTokens.overlayText, overlay.background)
        assertEquals(MediaOverlayTokens.PlayIconInk, overlay.foreground)
        assertEquals(Color.Transparent, overlay.border)
        val surface = legacy.mediaPrimaryButtonColors(onMediaOverlay = false)
        assertEquals(legacy.accent, surface.background)
        assertEquals(legacy.onAccent, surface.foreground)
        assertEquals(legacy.accent, surface.border)
    }
}
