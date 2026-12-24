/*
[INPUT]: 依赖 JUnit 4、Robolectric（RobolectricTestRunner、Config、GraphicsMode）、Compose UI Test（createComposeRule、onNodeWithContentDescription、onNodeWithText、performClick、performTouchInput、down/up/center、assertExists、assertDoesNotExist）、OneFrameTheme、AppAppearance、AppThemeMode、AppAccentId、AppIcons、LocalAppHaptics、AppHapticsController、HapticTier、Role 与主源码 AppIconButton（含内部网格测试标签）、testing.DebugVariantComposeUiRule 与 JUnit RuleChain
[OUTPUT]: 导出 AppIconButtonTest（hint 必填源码断言、hint 同时作为 contentDescription 与 Role.Button、点击触发 TAP 触觉、长按 400ms 显示 AppHintBubble、48dp 触达 / 40dp 视觉 / 24dp 图标统一网格、禁用不点击不触觉）
[POS]: ui/components 的新 AppIconButton Robolectric + Compose UI 测试。验证必填说明、无障碍描述、长按气泡与触觉注入，不依赖截图。经 RuleChain 以 DebugVariantComposeUiRule 在 release 变体跳过。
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
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.center
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.dp
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.OneFrameTheme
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class AppIconButtonTest {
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
    fun hint_is_required_without_default_in_source_signature() {
        val workingDir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        val candidates = listOf(
            File(workingDir, "src/main/java/com/liyifan/oneframe/ui/components/AppIconButton.kt"),
            File(workingDir, "app/src/main/java/com/liyifan/oneframe/ui/components/AppIconButton.kt"),
        )
        val source = candidates.first { it.isFile }.readText(Charsets.UTF_8)
        assertTrue("AppIconButton 必须声明公开组合函数", source.contains("fun AppIconButton("))
        assertTrue("hint 必须是必填参数", Regex("""hint:\s*String,""").containsMatchIn(source))
        assertFalse("hint 不得提供默认值", Regex("""hint:\s*String\s*=""").containsMatchIn(source))
    }

    @Test
    fun hint_is_content_description_and_click_triggers_tap_haptic() {
        var clicked = false
        setThemedContent {
            AppIconButton(
                icon = AppIcons.Close,
                hint = "关闭",
                onClick = { clicked = true },
            )
        }
        val node = composeRule.onNodeWithContentDescription("关闭")
        node.assertHasClickAction()
        node.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        node.performClick()
        composeRule.waitForIdle()
        assertTrue(clicked)
        assertEquals(listOf(HapticTier.TAP), tiers)
    }

    @Test
    fun long_press_for_400ms_shows_hint_bubble() {
        setThemedContent {
            AppIconButton(
                icon = AppIcons.Close,
                hint = "关闭提示",
                onClick = {},
            )
        }
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false
        val node = composeRule.onNodeWithContentDescription("关闭提示")
        node.performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(450)
        composeRule.onNodeWithText("关闭提示").assertExists()
        node.performTouchInput { up() }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
    }

    @Test
    fun icon_button_uses_unified_24dp_grid_in_40dp_visual_with_48dp_touch_target() {
        setThemedContent {
            AppIconButton(
                icon = AppIcons.Search,
                hint = "搜索",
                onClick = {},
            )
        }
        composeRule.onNodeWithContentDescription("搜索")
            .assertWidthIsEqualTo(48.dp)
            .assertHeightIsEqualTo(48.dp)
        composeRule.onNodeWithTag(APP_ICON_BUTTON_GLYPH_TEST_TAG, useUnmergedTree = true)
            .assertWidthIsEqualTo(40.dp)
            .assertHeightIsEqualTo(40.dp)
        composeRule.onNodeWithTag(APP_ICON_BUTTON_ICON_TEST_TAG, useUnmergedTree = true)
            .assertWidthIsEqualTo(24.dp)
            .assertHeightIsEqualTo(24.dp)
    }

    @Test
    fun disabled_icon_button_does_not_click_or_haptic() {
        var clicked = false
        setThemedContent {
            AppIconButton(
                icon = AppIcons.Close,
                hint = "关闭",
                onClick = { clicked = true },
                options = AppIconButtonOptions(enabled = false),
            )
        }
        val node = composeRule.onNodeWithContentDescription("关闭")
        node.performClick()
        composeRule.waitForIdle()
        assertFalse(clicked)
        assertTrue(tiers.isEmpty())
    }

    @Test
    fun bubble_is_not_shown_before_long_press_timeout() {
        setThemedContent {
            AppIconButton(
                icon = AppIcons.Close,
                hint = "稍后显示",
                onClick = {},
            )
        }
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false
        val node = composeRule.onNodeWithContentDescription("稍后显示")
        node.performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(200)
        composeRule.onNodeWithText("稍后显示").assertDoesNotExist()
        node.performTouchInput { up() }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
    }
}
