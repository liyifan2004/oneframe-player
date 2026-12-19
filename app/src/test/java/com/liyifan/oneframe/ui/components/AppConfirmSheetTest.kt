/*
[INPUT]: 依赖 JUnit 4、Robolectric（RobolectricTestRunner、Config、GraphicsMode）、Compose UI Test（createComposeRule、onNodeWithText、onNodeWithTag、assert、isHeading、assertIsFocused、assertIsNotEnabled、performClick、performTouchInput、click）、Compose semantics（SemanticsActions、SemanticsProperties、getOrNull）、Compose text（TextLayoutResult、TextStyle）、Compose geometry.Offset、OneFrameTheme、AppDesignSelection、AppThemeMode、AppAccentId、AppTextStyles、LocalAppHaptics、AppHapticsController、HapticTier 与主源码 AppConfirmSheet/AppConfirmSheetTexts/AppConfirmSheetOptions/APP_BOTTOM_SHEET_SCRIM_TEST_TAG、testing.DebugVariantComposeUiRule 与 JUnit RuleChain
[OUTPUT]: 导出 AppConfirmSheetTest（默认焦点在取消按钮、取消点击触发 onDismiss 与 TAP 触觉、破坏确认按钮触发 onConfirm 与 DESTRUCTIVE 触觉、确认中禁用确认并保留加载态、标题 heading 与正文 body 且正文 polite liveRegion、弹层根按 texts.title 声明 paneTitle、确认按钮可选 stateDescription、确认中取消按钮禁用且遮罩与取消不触发关闭，8 个用例）
[POS]: ui/components 的新 AppConfirmSheet Robolectric + Compose UI 测试。验证弹层默认安全焦点、确认/取消回调、触觉档、字阶与语义播报、组件统一 paneTitle、动态状态描述与进行中不可取消规则，不依赖截图。经 RuleChain 以 DebugVariantComposeUiRule 在 release 变体跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.theme.AppAccentId
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppDesignSelection
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.AppThemeMode
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
class AppConfirmSheetTest {
    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private val tiers = mutableListOf<HapticTier>()
    private val recorder = AppHapticsController { tiers += it }

    private val texts = AppConfirmSheetTexts(
        title = "移除文件夹",
        message = "仅从媒体库移除，原文件不会被删除。",
        confirmText = "移除",
        dismissText = "取消",
    )

    private fun setThemedContent(content: @Composable () -> Unit) {
        composeRule.setContent {
            OneFrameTheme(selection = AppDesignSelection(AppThemeMode.LIGHT, AppAccentId.AMBER)) {
                CompositionLocalProvider(LocalAppHaptics provides recorder) {
                    content()
                }
            }
        }
    }

    @Test
    fun default_focus_is_on_cancel_button() {
        setThemedContent {
            AppConfirmSheet(
                texts = texts,
                onConfirm = {},
                onDismiss = {},
                options = AppConfirmSheetOptions(destructive = true),
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("取消").assertIsFocused()
    }

    @Test
    fun destructive_confirm_triggers_callback_and_destructive_haptic() {
        var confirmed = false
        setThemedContent {
            AppConfirmSheet(
                texts = texts,
                onConfirm = { confirmed = true },
                onDismiss = {},
                options = AppConfirmSheetOptions(destructive = true),
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("移除").performClick()
        composeRule.waitForIdle()
        assertTrue(confirmed)
        assertEquals(listOf(HapticTier.DESTRUCTIVE), tiers)
    }

    @Test
    fun cancel_click_closes_sheet_and_triggers_tap_haptic() {
        var dismissed = false
        setThemedContent {
            AppConfirmSheet(
                texts = texts,
                onConfirm = {},
                onDismiss = { dismissed = true },
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("取消").performClick()
        composeRule.waitForIdle()
        assertTrue(dismissed)
        assertEquals(listOf(HapticTier.TAP), tiers)
    }

    @Test
    fun confirming_disables_confirm_button_and_blocks_duplicate_confirm() {
        var confirmed = false
        setThemedContent {
            AppConfirmSheet(
                texts = texts,
                onConfirm = { confirmed = true },
                onDismiss = {},
                options = AppConfirmSheetOptions(confirming = true),
            )
        }
        composeRule.waitForIdle()
        val confirm = composeRule.onNodeWithText("移除")
        confirm.assertIsNotEnabled()
        confirm.performClick()
        composeRule.waitForIdle()
        assertFalse(confirmed)
        assertTrue(tiers.isEmpty())
    }

    @Test
    fun title_is_heading_and_message_is_body_with_polite_live_region() {
        setThemedContent {
            AppConfirmSheet(
                texts = texts,
                onConfirm = {},
                onDismiss = {},
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(texts.title, useUnmergedTree = true).assert(isHeading())
        assertStyleEquals(AppTextStyles.heading, textStyleOf(texts.title))
        assertStyleEquals(AppTextStyles.body, textStyleOf(texts.message))
        composeRule.onNodeWithText(texts.message, useUnmergedTree = true).assert(
            SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite),
        )
    }

    @Test
    fun sheet_root_exposes_pane_title_from_texts_title() {
        setThemedContent {
            AppConfirmSheet(
                texts = texts,
                onConfirm = {},
                onDismiss = {},
            )
        }
        composeRule.waitForIdle()
        composeRule.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, texts.title),
        ).assertExists()
    }

    @Test
    fun confirm_state_description_is_exposed_when_provided() {
        setThemedContent {
            AppConfirmSheet(
                texts = texts,
                onConfirm = {},
                onDismiss = {},
                options = AppConfirmSheetOptions(confirmStateDescription = "将导入 5 条"),
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("移除").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "将导入 5 条"),
        )
    }

    @Test
    fun confirming_disables_cancel_and_ignores_scrim_and_cancel_dismiss() {
        var dismissed = false
        setThemedContent {
            AppConfirmSheet(
                texts = texts,
                onConfirm = {},
                onDismiss = { dismissed = true },
                options = AppConfirmSheetOptions(confirming = true),
            )
        }
        composeRule.waitForIdle()
        val cancel = composeRule.onNodeWithText("取消")
        cancel.assertIsNotEnabled()
        cancel.performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(APP_BOTTOM_SHEET_SCRIM_TEST_TAG).performTouchInput {
            click(Offset(x = width / 2f, y = height * 0.05f))
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(APP_BOTTOM_SHEET_SURFACE_TEST_TAG).performTouchInput {
            swipe(
                start = center,
                end = center + Offset(x = 0f, y = AppComponentTokens.TouchTarget.toPx() * 4f),
                durationMillis = 200,
            )
        }
        composeRule.waitForIdle()
        assertFalse("confirming 期间取消点击、遮罩与下滑关闭均不得回调 onDismiss", dismissed)
        composeRule.onNodeWithText(texts.title).assertExists()
    }

    private fun textStyleOf(text: String): TextStyle {
        val node = composeRule.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        val action = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
        assertNotNull("文本节点缺少 GetTextLayoutResult 语义：$text", action)
        action!!.invoke(results)
        return results.first().layoutInput.style
    }

    private fun assertStyleEquals(expected: TextStyle, actual: TextStyle) {
        assertEquals("字号", expected.fontSize, actual.fontSize)
        assertEquals("行高", expected.lineHeight, actual.lineHeight)
        assertEquals("字重", expected.fontWeight, actual.fontWeight)
        assertEquals("字距", expected.letterSpacing, actual.letterSpacing)
    }
}
