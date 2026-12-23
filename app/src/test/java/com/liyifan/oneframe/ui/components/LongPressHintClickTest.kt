/*
[INPUT]: 依赖 Android Application、JUnit 4、Robolectric（RobolectricTestRunner、Config、GraphicsMode）、Compose UI Test（createComposeRule、onNodeWithContentDescription、onNodeWithText、performClick、performTouchInput、down/up/moveBy/center、assertExists、assertDoesNotExist）、OneFrameTheme、AppAppearance、LocalAppHaptics、AppHapticsController、HapticTier、AppIcons、Icon、testing.DebugVariantComposeUiRule 与 JUnit RuleChain
[OUTPUT]: 导出 LongPressHintClickTest（长按说明后松手不触发 onClick、短按触发 onClick、长按超时前移动超过触摸容差既不点击也不显示说明、长按显示后移动立即隐藏说明且不点击、长按仅给一次 TAP 轻触觉，覆盖 AppIconButton 与 AppFocusIconButton 两类按钮组件，8 个用例）
[POS]: test/ui/components 的长按说明与点击隔离 Robolectric + Compose UI 回归测试。验证 HintBubble 基础设施路径与 AppTooltip 路径行为一致：只有未达到长按阈值的短按触发点击，长按只展示说明并给一次轻触觉。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import android.app.Application
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.center
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.moveBy
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Assert.assertEquals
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
class LongPressHintClickTest {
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
    fun app_icon_button_long_press_release_does_not_click_and_haptics_once() {
        var clicks = 0
        setThemedContent {
            AppIconButton(
                icon = AppIcons.Close,
                hint = "关闭提示",
                onClick = { clicks += 1 },
            )
        }
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false
        try {
            val node = composeRule.onNodeWithContentDescription("关闭提示")
            node.performTouchInput { down(center) }
            composeRule.mainClock.advanceTimeBy(450)
            composeRule.onNodeWithText("关闭提示").assertExists()
            node.performTouchInput { up() }
            composeRule.mainClock.advanceTimeByFrame()
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()
        assertEquals(0, clicks)
        assertEquals(listOf(HapticTier.TAP), tiers)
    }

    @Test
    fun app_icon_button_short_tap_clicks_and_haptics_once() {
        var clicks = 0
        setThemedContent {
            AppIconButton(
                icon = AppIcons.Close,
                hint = "关闭提示",
                onClick = { clicks += 1 },
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("关闭提示").performTouchInput {
            down(center)
            up()
        }
        composeRule.waitForIdle()
        assertEquals(1, clicks)
        assertEquals(listOf(HapticTier.TAP), tiers)
    }

    @Test
    fun app_icon_button_move_beyond_slop_cancels_hint_and_click() {
        var clicks = 0
        setThemedContent {
            AppIconButton(
                icon = AppIcons.Close,
                hint = "关闭提示",
                onClick = { clicks += 1 },
            )
        }
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false
        try {
            val node = composeRule.onNodeWithContentDescription("关闭提示")
            node.performTouchInput { down(center) }
            composeRule.mainClock.advanceTimeBy(450)
            composeRule.onNodeWithText("关闭提示").assertExists()
            node.performTouchInput { moveBy(Offset(200f, 0f)) }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.onNodeWithText("关闭提示").assertDoesNotExist()
            node.performTouchInput { up() }
            composeRule.mainClock.advanceTimeByFrame()
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()
        assertEquals(0, clicks)
    }

    @Test
    fun app_focus_icon_button_long_press_release_does_not_click_and_haptics_once() {
        var clicks = 0
        setThemedContent {
            AppFocusIconButton(
                onClick = { clicks += 1 },
                tooltip = "测试说明",
                tooltipDescription = "长按查看说明",
            ) {
                Icon(imageVector = AppIcons.Close, contentDescription = "测试按钮")
            }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false
        try {
            val node = composeRule.onNodeWithContentDescription("测试按钮")
            node.performTouchInput { down(center) }
            composeRule.mainClock.advanceTimeBy(450)
            composeRule.onNodeWithText("测试说明").assertExists()
            composeRule.onNodeWithText("长按查看说明").assertExists()
            node.performTouchInput { up() }
            composeRule.mainClock.advanceTimeByFrame()
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()
        assertEquals(0, clicks)
        assertEquals(listOf(HapticTier.TAP), tiers)
    }

    @Test
    fun app_focus_icon_button_short_tap_clicks_and_haptics_once() {
        var clicks = 0
        setThemedContent {
            AppFocusIconButton(
                onClick = { clicks += 1 },
                tooltip = "测试说明",
            ) {
                Icon(imageVector = AppIcons.Close, contentDescription = "测试按钮")
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("测试按钮").performClick()
        composeRule.waitForIdle()
        assertEquals(1, clicks)
        assertEquals(listOf(HapticTier.TAP), tiers)
    }

    @Test
    fun app_focus_icon_button_move_beyond_slop_cancels_hint_and_click() {
        var clicks = 0
        setThemedContent {
            AppFocusIconButton(
                onClick = { clicks += 1 },
                tooltip = "测试说明",
            ) {
                Icon(imageVector = AppIcons.Close, contentDescription = "测试按钮")
            }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false
        try {
            val node = composeRule.onNodeWithContentDescription("测试按钮")
            node.performTouchInput { down(center) }
            composeRule.mainClock.advanceTimeBy(450)
            composeRule.onNodeWithText("测试说明").assertExists()
            node.performTouchInput { moveBy(Offset(200f, 0f)) }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.mainClock.advanceTimeBy(500)
            composeRule.onNodeWithText("测试说明").assertDoesNotExist()
            node.performTouchInput { up() }
            composeRule.mainClock.advanceTimeByFrame()
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()
        assertEquals(0, clicks)
    }

    @Test
    fun app_icon_button_move_before_long_press_timeout_never_shows_hint_or_clicks() {
        var clicks = 0
        setThemedContent {
            AppIconButton(
                icon = AppIcons.Close,
                hint = "关闭提示",
                onClick = { clicks += 1 },
            )
        }
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false
        try {
            val node = composeRule.onNodeWithContentDescription("关闭提示")
            node.performTouchInput { down(center) }
            composeRule.mainClock.advanceTimeBy(100)
            node.performTouchInput { moveBy(Offset(200f, 0f)) }
            composeRule.mainClock.advanceTimeBy(450)
            composeRule.onNodeWithText("关闭提示").assertDoesNotExist()
            node.performTouchInput { up() }
            composeRule.mainClock.advanceTimeByFrame()
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()
        assertEquals(0, clicks)
        assertTrue(tiers.isEmpty())
    }

    @Test
    fun app_focus_icon_button_move_before_long_press_timeout_never_shows_hint_or_clicks() {
        var clicks = 0
        setThemedContent {
            AppFocusIconButton(
                onClick = { clicks += 1 },
                tooltip = "测试说明",
            ) {
                Icon(imageVector = AppIcons.Close, contentDescription = "测试按钮")
            }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false
        try {
            val node = composeRule.onNodeWithContentDescription("测试按钮")
            node.performTouchInput { down(center) }
            composeRule.mainClock.advanceTimeBy(100)
            node.performTouchInput { moveBy(Offset(200f, 0f)) }
            composeRule.mainClock.advanceTimeBy(450)
            composeRule.onNodeWithText("测试说明").assertDoesNotExist()
            node.performTouchInput { up() }
            composeRule.mainClock.advanceTimeByFrame()
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()
        assertEquals(0, clicks)
        assertTrue(tiers.isEmpty())
    }
}
