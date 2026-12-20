/*
[INPUT]: 依赖 JUnit 4、Robolectric（RobolectricTestRunner、Config、GraphicsMode）、Compose UI Test（createComposeRule、hasSetTextAction、assertIsFocused、performClick、performTextInput、SemanticsMatcher、SemanticsProperties）、OneFrameTheme、AppThemeMode、AppAccentId、appDesignPalette、AppComponentTokens 与主源码 AppTextField 系列、testing.DebugVariantComposeUiRule 与 JUnit RuleChain
[OUTPUT]: 导出 AppTextFieldTest（聚焦态、错误态与错误语义、输入回调、禁用态，以及视觉状态/描边/底色/文字色纯规则 token 断言）
[POS]: ui/components 的新 AppTextField Robolectric + Compose UI 测试。使用语义节点与 token 值断言聚焦与错误态，不依赖截图。经 RuleChain 以 DebugVariantComposeUiRule 在 release 变体跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.appDesignPalette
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
class AppTextFieldTest {
    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private fun setThemedContent(content: @Composable () -> Unit) {
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)) {
                content()
            }
        }
    }

    @Test
    fun visual_state_priority_is_disabled_then_error_then_focused_then_default() {
        assertEquals(AppTextFieldState.Disabled, resolveAppTextFieldVisualState(focused = true, hasError = true, enabled = false))
        assertEquals(AppTextFieldState.Error, resolveAppTextFieldVisualState(focused = true, hasError = true, enabled = true))
        assertEquals(AppTextFieldState.Focused, resolveAppTextFieldVisualState(focused = true, hasError = false, enabled = true))
        assertEquals(AppTextFieldState.Default, resolveAppTextFieldVisualState(focused = false, hasError = false, enabled = true))
    }

    @Test
    fun visual_token_resolvers_match_contract_colors_and_widths() {
        val palette = appDesignPalette(AppThemeMode.LIGHT, AppAccentId.AMBER)
        assertEquals(palette.focusRing, resolveAppTextFieldBorderColor(palette, AppTextFieldState.Focused))
        assertEquals(palette.danger, resolveAppTextFieldBorderColor(palette, AppTextFieldState.Error))
        assertEquals(palette.borderControl, resolveAppTextFieldBorderColor(palette, AppTextFieldState.Default))
        assertEquals(palette.borderHairline, resolveAppTextFieldBorderColor(palette, AppTextFieldState.Disabled))
        assertEquals(AppComponentTokens.SelectionBorderWidth, resolveAppTextFieldBorderWidth(AppTextFieldState.Focused))
        assertEquals(AppComponentTokens.HairlineWidth, resolveAppTextFieldBorderWidth(AppTextFieldState.Error))
        assertEquals(palette.surfaceSunken, resolveAppTextFieldContainerColor(palette, AppTextFieldState.Disabled))
        assertEquals(palette.surface, resolveAppTextFieldContainerColor(palette, AppTextFieldState.Default))
        assertEquals(palette.textTertiary, resolveAppTextFieldTextColor(palette, AppTextFieldState.Disabled))
        assertEquals(palette.textPrimary, resolveAppTextFieldTextColor(palette, AppTextFieldState.Focused))
    }

    @Test
    fun field_can_focus_on_click_and_accepts_text_input() {
        setThemedContent {
            var value by remember { mutableStateOf("") }
            AppTextField(
                value = value,
                onValueChange = { value = it },
                options = AppTextFieldOptions(label = "标题", placeholder = "请输入标题"),
            )
        }
        composeRule.onNodeWithText("请输入标题").assertIsDisplayed()
        val field = composeRule.onNode(hasSetTextAction())
        field.performClick()
        field.assertIsFocused()
        field.performTextInput("我的文件夹")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("我的文件夹").assertIsDisplayed()
    }

    @Test
    fun error_state_shows_error_caption_and_exposes_error_semantics() {
        setThemedContent {
            AppTextField(
                value = "未命名",
                onValueChange = {},
                options = AppTextFieldOptions(label = "标题", errorMessage = "名称不能为空"),
            )
        }
        composeRule.onNodeWithText("名称不能为空").assertIsDisplayed()
        composeRule.onNode(SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.Error))
            .assertExists()
    }

    @Test
    fun disabled_field_exposes_disabled_state() {
        setThemedContent {
            AppTextField(
                value = "禁用状态",
                onValueChange = {},
                options = AppTextFieldOptions(label = "标题", enabled = false),
            )
        }
        composeRule.onNode(SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.Disabled))
            .assertExists()
    }
}
