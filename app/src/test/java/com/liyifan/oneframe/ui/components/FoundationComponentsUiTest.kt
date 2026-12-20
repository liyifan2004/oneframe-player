/*
[INPUT]: 依赖 Android Application、androidx.test.ext.junit.runners.AndroidJUnit4、Robolectric（@Config、@GraphicsMode）、Compose UI Test（createComposeRule、assert*、performClick、performTouchInput.longClick、performTouchInput.down/up/center、SemanticsMatcher）、Compose runtime（Composable、CompositionLocalProvider）、Compose foundation layout（Column、size）、semantics（contentDescription、semantics）、OneFrameTheme、AppComponentTokens、AppSpacing、LocalAppHaptics、AppHapticsController、HapticTier、AppTopBar、AppPrimaryButton、AppSecondaryButton、AppTextButton、ChoiceChip、AppAlertDialog、AppTooltip、testing.DebugVariantComposeUiRule 与 JUnit RuleChain
[OUTPUT]: 导出 FoundationComponentsUiTest（Robolectric + Compose UI 语义测试：AppTopBar 自绘标题与 56dp 高度、AppButtons 主/次/禁用 48dp 触控热区与 44dp 视觉高及 PRIMARY/TAP 触觉、ChoiceChip 选中态 48dp 触控热区与 36dp 视觉高及 SELECT 触觉、AppAlertDialog 自绘标题 heading 与确认动作、AppTooltip 长按 400ms 显示气泡、松手后 1.5 秒内仍可见且超过后淡出消失）
[POS]: test/ui/components 的设计基座交互测试。以语义节点与 token 值断言新组件行为，不依赖截图；通过 CompositionLocalProvider 在主题内替换 LocalAppHaptics 记录触觉档位，验证禁用与加载态不触发触觉。经 RuleChain 以 DebugVariantComposeUiRule 在 release 变体跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.center
import androidx.compose.ui.test.down
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class FoundationComponentsUiTest {
    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private val recordedHaptics = mutableListOf<HapticTier>()
    private val recordingController = AppHapticsController { tier -> recordedHaptics.add(tier) }

    private fun setThemedContent(content: @Composable () -> Unit) {
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                CompositionLocalProvider(LocalAppHaptics provides recordingController) {
                    content()
                }
            }
        }
    }

    @Test
    fun app_top_bar_renders_self_drawn_title_subtitle_and_min_height() {
        val expectedMinHeight = AppComponentTokens.TouchTarget + AppSpacing.controlGap
        setThemedContent {
            AppTopBar(
                title = "媒体库",
                subtitle = "3 个文件夹",
            )
        }
        val title = composeRule.onNodeWithText("媒体库")
        title.assertExists()
        title.assert(isHeading())
        composeRule.onNodeWithText("3 个文件夹").assertExists()
        val bar = composeRule.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "媒体库"),
        )
        bar.assertExists()
        bar.assertHeightIsEqualTo(expectedMinHeight)
        assertEquals(56.dp, expectedMinHeight)
    }

    @Test
    fun app_buttons_apply_height_tokens_haptics_and_disabled_state() {
        val expectedTouchHeight = AppComponentTokens.TouchTarget
        var primaryClicks = 0
        var secondaryClicks = 0
        var disabledClicks = 0
        setThemedContent {
            Column {
                AppPrimaryButton(
                    text = "主按钮",
                    onClick = { primaryClicks += 1 },
                )
                AppSecondaryButton(
                    text = "次按钮",
                    onClick = { secondaryClicks += 1 },
                )
                AppPrimaryButton(
                    text = "禁用按钮",
                    onClick = { disabledClicks += 1 },
                    enabled = false,
                )
            }
        }
        val primary = composeRule.onNodeWithText("主按钮")
        primary.assertHasClickAction()
        primary.assertHeightIsEqualTo(expectedTouchHeight)
        primary.performClick()
        composeRule.runOnIdle {
            assertEquals(1, primaryClicks)
            assertEquals(listOf(HapticTier.PRIMARY), recordedHaptics)
        }
        val secondary = composeRule.onNodeWithText("次按钮")
        secondary.assertHeightIsEqualTo(expectedTouchHeight)
        secondary.performClick()
        composeRule.runOnIdle {
            assertEquals(1, secondaryClicks)
            assertEquals(listOf(HapticTier.PRIMARY, HapticTier.TAP), recordedHaptics)
        }
        val disabled = composeRule.onNodeWithText("禁用按钮")
        disabled.assertIsNotEnabled()
        disabled.performClick()
        composeRule.runOnIdle {
            assertEquals(0, disabledClicks)
            assertEquals(2, recordedHaptics.size)
        }
        assertEquals(48.dp, expectedTouchHeight)
        assertEquals(44.dp, AppButtonHeight)
    }

    @Test
    fun choice_chip_selected_state_uses_48dp_touch_height_and_select_haptic() {
        val expectedTouchHeight = AppComponentTokens.TouchTarget
        var clicks = 0
        setThemedContent {
            ChoiceChip(
                text = "已选中",
                selected = true,
                onClick = { clicks += 1 },
            )
        }
        val chip = composeRule.onNodeWithText("已选中")
        chip.assertExists()
        chip.assertIsSelected()
        chip.assertHeightIsEqualTo(expectedTouchHeight)
        chip.performClick()
        composeRule.runOnIdle {
            assertEquals(1, clicks)
            assertEquals(listOf(HapticTier.SELECT), recordedHaptics)
        }
        assertEquals(48.dp, expectedTouchHeight)
        assertEquals(36.dp, AppChipHeight)
    }

    @Test
    fun app_alert_dialog_renders_heading_title_and_confirm_action() {
        var confirmed = 0
        setThemedContent {
            AppAlertDialog(
                onDismissRequest = {},
                title = { Text("删除确认") },
                text = { Text("确认删除这条记录？") },
                dismissButton = {
                    AppTextButton(onClick = {}) {
                        Text("取消")
                    }
                },
                confirmButton = {
                    AppTextButton(onClick = { confirmed += 1 }) {
                        Text("删除")
                    }
                },
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("删除确认").assertExists()
        composeRule.onNodeWithText("确认删除这条记录？").assertExists()
        composeRule.onNodeWithText("取消").assertExists()
        composeRule.onNodeWithText("删除").assertHasClickAction()
        composeRule.onNodeWithText("删除").performClick()
        composeRule.runOnIdle { assertEquals(1, confirmed) }
    }

    @Test
    fun app_tooltip_shows_bubble_after_long_press() {
        setThemedContent {
            AppTooltip(
                label = "排序",
                description = "按名称或时间排序",
            ) {
                Box(
                    modifier = Modifier
                        .testTag("tooltip-anchor")
                        .size(AppComponentTokens.TouchTarget)
                        .semantics { contentDescription = "排序按钮" },
                )
            }
        }
        composeRule.onNodeWithText("排序").assertDoesNotExist()
        composeRule.onNodeWithTag("tooltip-anchor").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("排序").assertExists()
        composeRule.onNodeWithText("按名称或时间排序").assertExists()
    }

    @Test
    fun app_tooltip_long_press_stays_visible_after_release_then_hides() {
        setThemedContent {
            AppTooltip(label = "排序") {
                Box(
                    modifier = Modifier
                        .testTag("tooltip-anchor")
                        .size(AppComponentTokens.TouchTarget)
                        .semantics { contentDescription = "排序按钮" },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false
        try {
            val anchor = composeRule.onNodeWithTag("tooltip-anchor")
            anchor.performTouchInput { down(center) }
            composeRule.mainClock.advanceTimeBy(500L)
            composeRule.onNodeWithText("排序").assertExists()

            anchor.performTouchInput { up() }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.mainClock.advanceTimeBy(1_000L)
            composeRule.onNodeWithText("排序").assertExists()

            composeRule.mainClock.advanceTimeBy(1_000L)
            composeRule.onNodeWithText("排序").assertDoesNotExist()
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
    }
}
