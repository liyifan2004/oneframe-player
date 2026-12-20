/*
[INPUT]: 依赖 JUnit 4、Robolectric（RobolectricTestRunner、@Config、@GraphicsMode）、android.app.Application、Compose foundation.layout.Box、Compose UI Test（createComposeRule）、domain（AppAccentId、AppThemeMode）、ui.theme（AppColors、AppDesignPalette、LocalAppColors、LocalAppDesignPalette、appColors、appDesignPalette、toLegacyAppColors）与 testing.DebugVariantComposeUiRule
[OUTPUT]: 导出 ThemeDefaultsTest（未提供主题时两个 CompositionLocal 的默认值等于 LIGHT + AMBER 工厂输出，1 个用例）
[POS]: test/ui/theme 的主题默认值契约测试。默认值必须来自色板工厂而不是手写色值。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.test.junit4.createComposeRule
import com.liyifan.oneframe.domain.AppAccentId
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
class ThemeDefaultsTest {
    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    @Test
    fun composition_local_defaults_equal_the_light_amber_factory_palette() {
        var colors: AppColors? = null
        var palette: AppDesignPalette? = null
        composeRule.setContent {
            colors = appColors
            palette = appDesignPalette
            Box(modifier = androidx.compose.ui.Modifier)
        }
        composeRule.waitForIdle()
        val expected = appDesignPalette(AppThemeMode.LIGHT, AppAccentId.AMBER)
        assertEquals(expected, palette)
        assertEquals(expected.toLegacyAppColors(isLight = true), colors)
        assertEquals(AppThemeMode.LIGHT, palette?.resolvedMode)
        assertEquals(AppAccentId.AMBER, palette?.accentId)
    }
}
