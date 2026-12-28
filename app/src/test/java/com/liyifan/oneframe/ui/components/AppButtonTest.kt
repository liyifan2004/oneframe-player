/*
[INPUT]: 依赖 JUnit 4、Robolectric（RobolectricTestRunner、Config、GraphicsMode）、Compose UI Test（createComposeRule、assertIsNotEnabled、keyIsDefined 等）、ui.test.junit4、OneFrameTheme、AppDesignSelection、AppThemeMode、AppAccentId、appDesignPalette、LocalAppHaptics、AppHapticsController、HapticTier 与主源码 AppButton 系列、testing.DebugVariantComposeUiRule 与 JUnit RuleChain
[OUTPUT]: 导出 AppButtonTest（五变体点击与触觉档映射（破坏性变体为 danger 文字按钮，Neutral 为 page-body 中性文字按钮）、禁用/加载不触发点击与触觉、状态描述语义、internal 内容色纯规则 token 断言）
[POS]: ui/components 的新 AppButton Robolectric + Compose UI 测试。经 CompositionLocalProvider 注入记录用 AppHapticsController 断言触觉档，使用语义节点与 token 值断言而非截图。经 RuleChain 以 DebugVariantComposeUiRule 在 release 变体跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.appDesignPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class AppButtonTest {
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

    private fun verifyVariant(
        variant: AppButtonVariant,
        expectedTier: HapticTier,
    ) {
        var clicked = false
        setThemedContent {
            AppButton(
                text = "操作",
                onClick = { clicked = true },
                variant = variant,
            )
        }
        val node = composeRule.onNodeWithText("操作")
        node.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        node.performClick()
        composeRule.waitForIdle()
        assertTrue("$variant 应触发点击", clicked)
        assertEquals(listOf(expectedTier), tiers)
    }

    @Test
    fun primary_variant_triggers_primary_haptic_and_click() {
        verifyVariant(AppButtonVariant.Primary, HapticTier.PRIMARY)
    }

    @Test
    fun secondary_variant_triggers_tap_haptic_and_click() {
        verifyVariant(AppButtonVariant.Secondary, HapticTier.TAP)
    }

    @Test
    fun destructive_variant_triggers_destructive_haptic_and_click() {
        verifyVariant(AppButtonVariant.Destructive, HapticTier.DESTRUCTIVE)
    }

    @Test
    fun ghost_variant_triggers_tap_haptic_and_click() {
        verifyVariant(AppButtonVariant.Ghost, HapticTier.TAP)
    }

    @Test
    fun neutral_variant_triggers_tap_haptic_and_click() {
        verifyVariant(AppButtonVariant.Neutral, HapticTier.TAP)
    }

    @Test
    fun disabled_button_does_not_click_or_haptic() {
        var clicked = false
        setThemedContent {
            AppButton(
                text = "禁用",
                onClick = { clicked = true },
                options = AppButtonOptions(enabled = false),
            )
        }
        val node = composeRule.onNodeWithText("禁用")
        node.assertIsNotEnabled()
        node.performClick()
        composeRule.waitForIdle()
        assertFalse(clicked)
        assertTrue(tiers.isEmpty())
    }

    @Test
    fun loading_button_disables_click_and_exposes_state_description() {
        var clicked = false
        setThemedContent {
            AppButton(
                text = "加载",
                onClick = { clicked = true },
                options = AppButtonOptions(loading = true),
            )
        }
        val node = composeRule.onNodeWithText("加载")
        node.assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.StateDescription))
        node.performClick()
        composeRule.waitForIdle()
        assertFalse(clicked)
        assertTrue(tiers.isEmpty())
    }

    @Test
    fun content_color_resolver_uses_expected_palette_tokens() {
        val palette = appDesignPalette(AppThemeMode.LIGHT, AppAccentId.AMBER)
        assertEquals(
            palette.onAccent,
            resolveAppButtonContentColor(palette, AppButtonVariant.Primary, enabled = true, loading = false),
        )
        assertEquals(
            palette.textPrimary,
            resolveAppButtonContentColor(palette, AppButtonVariant.Secondary, enabled = true, loading = false),
        )
        assertEquals(
            palette.danger,
            resolveAppButtonContentColor(palette, AppButtonVariant.Destructive, enabled = true, loading = false),
        )
        assertEquals(
            palette.accent,
            resolveAppButtonContentColor(palette, AppButtonVariant.Ghost, enabled = true, loading = false),
        )
        assertEquals(
            palette.textSecondary,
            resolveAppButtonContentColor(palette, AppButtonVariant.Neutral, enabled = true, loading = false),
        )
        assertEquals(
            palette.textTertiary,
            resolveAppButtonContentColor(palette, AppButtonVariant.Primary, enabled = false, loading = false),
        )
    }
}
