/*
[INPUT]: 依赖 JUnit 4、Robolectric（RobolectricTestRunner、Config、GraphicsMode）、Compose UI Test（createComposeRule、onNodeWithTag、onNodeWithText、assertExists、performTouchInput、swipe、click、waitUntil）、Compose runtime、foundation layout（Column、Spacer、height）、Material3.Text、unit（dp、Offset）、OneFrameTheme、AppDesignSelection、AppThemeMode、AppAccentId、AppComponentTokens、主源码 AppBottomSheet 与测试标签常量、testing.DebugVariantComposeUiRule 与 JUnit RuleChain
[OUTPUT]: 导出 AppBottomSheetTest（拖柄下滑超过阈值关闭、内容在顶部时下滑关闭、内容未到顶部时下滑只滚动不关闭、未过阈值回弹不关闭、点遮罩关闭、退出动画结束后才回调 onDismissRequest，6 个用例）
[POS]: ui/components 的 AppBottomSheet Robolectric + Compose UI 行为测试。锁定拖柄与内容顶部继续下滑两条关闭入口、内容滚动优先于弹层拖拽、遮罩关闭与退出动画先播后回调的顺序，不依赖截图。经 RuleChain 以 DebugVariantComposeUiRule 在 release 变体跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.theme.AppAccentId
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppDesignSelection
import com.liyifan.oneframe.ui.theme.AppThemeMode
import com.liyifan.oneframe.ui.theme.OneFrameTheme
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
class AppBottomSheetTest {
    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private fun setSheetContent(
        onDismiss: () -> Unit,
        scrollable: Boolean = false,
        waitForIdle: Boolean = true,
    ) {
        composeRule.setContent {
            OneFrameTheme(selection = AppDesignSelection(AppThemeMode.LIGHT, AppAccentId.AMBER)) {
                AppBottomSheet(onDismissRequest = onDismiss) {
                    if (scrollable) {
                        Column(modifier = Modifier.height(1_600.dp)) {
                            Text("弹层内容")
                            Spacer(modifier = Modifier.height(1_500.dp))
                        }
                    } else {
                        Text("弹层内容")
                    }
                }
            }
        }
        if (waitForIdle) {
            composeRule.waitForIdle()
        }
    }

    @Test
    fun dragging_handle_down_past_threshold_dismisses_sheet() {
        var dismissed = 0
        setSheetContent(onDismiss = { dismissed += 1 })

        composeRule.onNodeWithTag(APP_BOTTOM_SHEET_HANDLE_TEST_TAG).performTouchInput {
            swipe(
                start = center,
                end = center + Offset(x = 0f, y = AppComponentTokens.TouchTarget.toPx() * 4f),
                durationMillis = 200,
            )
        }
        composeRule.waitUntil(timeoutMillis = 5_000L) { dismissed == 1 }

        assertEquals("拖柄下滑超过阈值应回调一次关闭", 1, dismissed)
    }

    @Test
    fun dragging_down_on_content_at_top_dismisses_sheet() {
        var dismissed = 0
        setSheetContent(onDismiss = { dismissed += 1 })

        composeRule.onNodeWithTag(APP_BOTTOM_SHEET_SURFACE_TEST_TAG).performTouchInput {
            swipe(
                start = center,
                end = center + Offset(x = 0f, y = AppComponentTokens.TouchTarget.toPx() * 4f),
                durationMillis = 200,
            )
        }
        composeRule.waitUntil(timeoutMillis = 5_000L) { dismissed == 1 }

        assertEquals("内容在顶部时继续下滑应关闭弹层", 1, dismissed)
    }

    @Test
    fun dragging_down_on_scrolled_content_only_scrolls_without_dismissing() {
        var dismissed = 0
        setSheetContent(onDismiss = { dismissed += 1 }, scrollable = true)
        val surface = composeRule.onNodeWithTag(APP_BOTTOM_SHEET_SURFACE_TEST_TAG)

        surface.performTouchInput {
            swipe(
                start = center,
                end = center - Offset(x = 0f, y = AppComponentTokens.TouchTarget.toPx() * 6f),
                durationMillis = 200,
            )
        }
        composeRule.waitForIdle()
        surface.performTouchInput {
            swipe(
                start = center,
                end = center + Offset(x = 0f, y = AppComponentTokens.TouchTarget.toPx() * 2.5f),
                durationMillis = 200,
            )
        }
        composeRule.waitForIdle()

        assertEquals("内容未到顶部时下滑只滚动内容，不得关闭弹层", 0, dismissed)
        composeRule.onNodeWithTag(APP_BOTTOM_SHEET_SURFACE_TEST_TAG).assertExists()
    }

    @Test
    fun dragging_handle_down_below_threshold_rebounds_without_dismissing() {
        var dismissed = 0
        setSheetContent(onDismiss = { dismissed += 1 })

        composeRule.onNodeWithTag(APP_BOTTOM_SHEET_HANDLE_TEST_TAG).performTouchInput {
            swipe(
                start = center,
                end = center + Offset(x = 0f, y = AppComponentTokens.TouchTarget.toPx() * 0.5f),
                durationMillis = 200,
            )
        }
        composeRule.waitForIdle()

        assertEquals("未达阈值应回弹归位不关闭", 0, dismissed)
        composeRule.onNodeWithText("弹层内容").assertExists()
    }

    @Test
    fun clicking_scrim_dismisses_sheet() {
        var dismissed = 0
        setSheetContent(onDismiss = { dismissed += 1 })

        composeRule.onNodeWithTag(APP_BOTTOM_SHEET_SCRIM_TEST_TAG).performTouchInput {
            click(Offset(x = width / 2f, y = height * 0.05f))
        }
        composeRule.waitUntil(timeoutMillis = 5_000L) { dismissed == 1 }

        assertEquals("点击遮罩应关闭弹层", 1, dismissed)
    }

    @Test
    fun exit_animation_finishes_before_dismiss_callback_runs() {
        composeRule.mainClock.autoAdvance = false
        var dismissed = 0
        setSheetContent(onDismiss = { dismissed += 1 }, waitForIdle = false)
        composeRule.mainClock.advanceTimeBy(1_000L)

        composeRule.onNodeWithTag(APP_BOTTOM_SHEET_SCRIM_TEST_TAG).performTouchInput {
            click(Offset(x = width / 2f, y = height * 0.05f))
        }
        composeRule.mainClock.advanceTimeBy(16L)
        assertEquals("退出动画进行中不得提前回调 onDismissRequest", 0, dismissed)

        composeRule.mainClock.advanceTimeBy(2_000L)
        assertEquals("退出动画结束后应回调一次 onDismissRequest", 1, dismissed)
    }
}
