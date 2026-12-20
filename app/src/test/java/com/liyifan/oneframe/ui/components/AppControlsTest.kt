/*
[INPUT]: 依赖 JUnit 4、Robolectric（RobolectricTestRunner、Config、GraphicsMode）、Compose UI Test（createComposeRule、onNodeWithContentDescription、assert、performClick、SemanticsMatcher、SemanticsProperties）、runtime（mutableStateOf、remember、getValue、setValue）、ThemeMode/AppAccentId/OneFrameTheme/appDesignPalette、ToggleableState、Role 与主源码 AppSwitch/AppCheckbox 系列、testing.DebugVariantComposeUiRule 与 JUnit RuleChain
[OUTPUT]: 导出 AppControlsTest（AppSwitch 与 AppCheckbox 的开关切换、三态语义、Role、SELECT 触觉、禁用不触发与颜色解析纯规则 token 断言）
[POS]: ui/components 的新 AppSwitch 与 AppCheckbox Robolectric + Compose UI 测试。使用语义节点与 token 值断言状态与配色，不依赖截图。经 RuleChain 以 DebugVariantComposeUiRule 在 release 变体跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.appDesignPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
class AppControlsTest {
    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private val tiers = mutableListOf<HapticTier>()
    private val recorder = AppHapticsController { tiers += it }

    private fun setThemedContent(content: @Composable () -> Unit) {
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)) {
                CompositionLocalProvider(LocalAppHaptics provides recorder) {
                    content()
                }
            }
        }
    }

    @Test
    fun switch_toggles_state_and_triggers_select_haptic() {
        setThemedContent {
            var checked by remember { mutableStateOf(false) }
            AppSwitch(
                checked = checked,
                onCheckedChange = { checked = it },
                contentDescription = "后台播放",
            )
        }
        val node = composeRule.onNodeWithContentDescription("后台播放")
        node.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
        node.assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.Off))
        node.performClick()
        composeRule.waitForIdle()
        node.assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.On))
        assertEquals(listOf(HapticTier.SELECT), tiers)
    }

    @Test
    fun disabled_switch_ignores_click_and_haptic() {
        setThemedContent {
            AppSwitch(
                checked = false,
                onCheckedChange = {},
                enabled = false,
                contentDescription = "后台播放",
            )
        }
        val node = composeRule.onNodeWithContentDescription("后台播放")
        node.performClick()
        composeRule.waitForIdle()
        node.assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.Off))
        assertTrue(tiers.isEmpty())
    }

    @Test
    fun switch_color_resolvers_use_contract_tokens() {
        val palette = appDesignPalette(AppThemeMode.LIGHT, AppAccentId.AMBER)
        assertEquals(palette.accent, resolveAppSwitchTrackColor(palette, checked = true, enabled = true))
        assertEquals(palette.surfaceSunken, resolveAppSwitchTrackColor(palette, checked = false, enabled = true))
        assertEquals(palette.surface, resolveAppSwitchThumbColor(palette, enabled = true))
        assertEquals(palette.textTertiary, resolveAppSwitchThumbColor(palette, enabled = false))
        assertNull(resolveAppSwitchTrackBorderColor(palette, checked = true, enabled = true))
        assertEquals(palette.borderControl, resolveAppSwitchTrackBorderColor(palette, checked = false, enabled = true))
    }

    @Test
    fun checkbox_toggles_state_and_triggers_select_haptic() {
        setThemedContent {
            var checked by remember { mutableStateOf(false) }
            AppCheckbox(
                checked = checked,
                onCheckedChange = { checked = it },
                options = AppCheckboxOptions(contentDescription = "全选"),
            )
        }
        val node = composeRule.onNodeWithContentDescription("全选")
        node.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))
        node.assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.Off))
        node.performClick()
        composeRule.waitForIdle()
        node.assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.On))
        assertEquals(listOf(HapticTier.SELECT), tiers)
    }

    @Test
    fun checkbox_indeterminate_state_is_exposed_and_click_selects() {
        setThemedContent {
            var checked by remember { mutableStateOf(false) }
            AppCheckbox(
                checked = checked,
                onCheckedChange = { checked = it },
                options = AppCheckboxOptions(indeterminate = !checked, contentDescription = "部分选中"),
            )
        }
        val node = composeRule.onNodeWithContentDescription("部分选中")
        node.assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.Indeterminate))
        node.performClick()
        composeRule.waitForIdle()
        node.assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.On))
        assertEquals(listOf(HapticTier.SELECT), tiers)
    }

    @Test
    fun checkbox_color_resolvers_use_contract_tokens() {
        val palette = appDesignPalette(AppThemeMode.LIGHT, AppAccentId.AMBER)
        assertEquals(palette.accent, resolveAppCheckboxFillColor(palette, checked = true, indeterminate = false, enabled = true))
        assertNull(resolveAppCheckboxFillColor(palette, checked = false, indeterminate = false, enabled = true))
        assertEquals(palette.borderControl, resolveAppCheckboxBorderColor(palette, checked = false, indeterminate = false, enabled = true))
        assertNull(resolveAppCheckboxBorderColor(palette, checked = true, indeterminate = false, enabled = true))
        assertEquals(palette.onAccent, resolveAppCheckboxMarkColor(palette, enabled = true))
        assertEquals(palette.textTertiary, resolveAppCheckboxMarkColor(palette, enabled = false))
    }
}
