/*
[INPUT]: 依赖 JUnit 4、Robolectric（RobolectricTestRunner、Config、GraphicsMode）、Compose UI Test（createComposeRule、onNodeWithTag、onNodeWithText、assertExists、getUnclippedBoundsInRoot、performScrollTo、performTouchInput、swipe、swipeWithVelocity、click、waitUntil）、Compose runtime、Compose ui.MotionDurationScale、foundation layout（Column、Spacer、height）、Material3.Text、unit（dp、Offset）、OneFrameTheme、AppDesignSelection、AppThemeMode、AppAccentId、AppComponentTokens、主源码 AppBottomSheet（AppBottomSheetState、bottomSheetTranslationY、测试标签常量）与 kotlinx.coroutines、testing.DebugVariantComposeUiRule 与 JUnit RuleChain
[OUTPUT]: 导出 AppBottomSheetTest（拖柄下滑超过阈值关闭、内容在顶部时下滑关闭、内容未到顶部时只滚动不关闭、内容滚动回顶后继续下滑关闭、未过阈值回弹不关闭、点遮罩关闭、退出动画结束后才回调 onDismissRequest、拖拽发起退出动画同样先播后回调、dismissEnabled=false 忽略拖拽与遮罩、系统动效缩放为 0 时同步复位并回调、退出位移从拖拽偏移开始且单调不减，11 个用例）
[POS]: ui/components 的 AppBottomSheet Robolectric + Compose UI 行为测试。锁定拖柄与内容顶部继续下滑关闭、可滚动内容先滚动到顶再交棒弹层拖拽、遮罩关闭与退出动画先播后回调的顺序、禁用关闭保护、无动画同步回调与退出位移纯规则，不依赖截图。经 RuleChain 以 DebugVariantComposeUiRule 在 release 变体跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeWithVelocity
import androidx.compose.ui.unit.dp
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.theme.AppAccentId
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppDesignSelection
import com.liyifan.oneframe.ui.theme.AppThemeMode
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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
class AppBottomSheetTest {
    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private fun setSheetContent(
        onDismiss: () -> Unit,
        scrollable: Boolean = false,
        dismissEnabled: Boolean = true,
        waitForIdle: Boolean = true,
    ) {
        composeRule.setContent {
            OneFrameTheme(selection = AppDesignSelection(AppThemeMode.LIGHT, AppAccentId.AMBER)) {
                AppBottomSheet(onDismissRequest = onDismiss, dismissEnabled = dismissEnabled) {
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
    fun scrollable_content_scrolled_back_to_top_then_extra_drag_dismisses_sheet() {
        var dismissed = 0
        setSheetContent(onDismiss = { dismissed += 1 }, scrollable = true)
        val surface = composeRule.onNodeWithTag(APP_BOTTOM_SHEET_SURFACE_TEST_TAG)
        val content = composeRule.onNodeWithText("弹层内容")
        val initialTop = content.getUnclippedBoundsInRoot().top

        surface.performTouchInput {
            swipeWithVelocity(
                start = center,
                end = center - Offset(x = 0f, y = AppComponentTokens.TouchTarget.toPx() * 2f),
                durationMillis = 200,
                endVelocity = 0f,
            )
        }
        composeRule.waitForIdle()
        val scrolledTop = content.getUnclippedBoundsInRoot().top
        assertTrue("上滑后内容应确实滚动离开顶部", scrolledTop < initialTop)
        assertEquals("内容未到顶部时不得关闭", 0, dismissed)

        content.performScrollTo()
        composeRule.waitForIdle()
        val restoredTop = content.getUnclippedBoundsInRoot().top
        assertTrue(
            "下滑关闭前必须确认内容已滚回顶部，实际偏移 " + (restoredTop - initialTop),
            (restoredTop - initialTop).value in -1f..1f,
        )
        assertEquals("仅滚回顶部不得触发关闭", 0, dismissed)

        surface.performTouchInput {
            swipeWithVelocity(
                start = center,
                end = center + Offset(x = 0f, y = AppComponentTokens.TouchTarget.toPx() * 4f),
                durationMillis = 200,
                endVelocity = 0f,
            )
        }
        composeRule.waitUntil(timeoutMillis = 5_000L) { dismissed == 1 }

        assertEquals("滚回顶部后继续下滑超过阈值应关闭弹层", 1, dismissed)
    }

    @Test
    fun disabled_dismiss_ignores_handle_drag_and_scrim_click() {
        var dismissed = 0
        setSheetContent(onDismiss = { dismissed += 1 }, dismissEnabled = false)

        composeRule.onNodeWithTag(APP_BOTTOM_SHEET_HANDLE_TEST_TAG).performTouchInput {
            swipe(
                start = center,
                end = center + Offset(x = 0f, y = AppComponentTokens.TouchTarget.toPx() * 4f),
                durationMillis = 200,
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(APP_BOTTOM_SHEET_SCRIM_TEST_TAG).performTouchInput {
            click(Offset(x = width / 2f, y = height * 0.05f))
        }
        composeRule.waitForIdle()

        assertEquals("dismissEnabled=false 时拖拽与遮罩均不得关闭", 0, dismissed)
        composeRule.onNodeWithText("弹层内容").assertExists()
    }

    @Test
    fun animations_disabled_snaps_and_calls_dismiss_synchronously() {
        var dismissed = 0
        val zeroScale = object : MotionDurationScale {
            override val scaleFactor: Float = 0f
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined + zeroScale)
        try {
            val state = AppBottomSheetState(
                scope = scope,
                canDismiss = { true },
                onDismissRequest = { dismissed += 1 },
            )
            state.onDrag(120f)
            state.requestDismiss()

            assertEquals("无动画时应同步回调一次", 1, dismissed)
            assertEquals(1f, state.exitProgress, 0.001f)
            assertEquals("关闭后拖拽偏移应复位", 0f, state.dragOffsetPx, 0.001f)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun exit_translation_starts_from_drag_offset_and_never_moves_up() {
        assertEquals(0f, bottomSheetTranslationY(1f, 0f, 0f, 900f, 4f), 0.001f)
        assertEquals(4f, bottomSheetTranslationY(1f, 0f, 1f, 900f, 4f), 0.001f)
        assertEquals(80f, bottomSheetTranslationY(1f, 80f, 0f, 900f, 4f), 0.001f)
        assertEquals(82f, bottomSheetTranslationY(1f, 80f, 0.5f, 900f, 4f), 0.001f)
        assertEquals(84f, bottomSheetTranslationY(1f, 80f, 1f, 900f, 4f), 0.001f)
        assertEquals(900f, bottomSheetTranslationY(0f, 0f, 0f, 900f, 4f), 0.001f)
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

    @Test
    fun drag_triggered_exit_animation_finishes_before_dismiss_callback() {
        composeRule.mainClock.autoAdvance = false
        var dismissed = 0
        setSheetContent(onDismiss = { dismissed += 1 }, waitForIdle = false)
        composeRule.mainClock.advanceTimeBy(1_000L)

        composeRule.onNodeWithTag(APP_BOTTOM_SHEET_HANDLE_TEST_TAG).performTouchInput {
            swipe(
                start = center,
                end = center + Offset(x = 0f, y = AppComponentTokens.TouchTarget.toPx() * 4f),
                durationMillis = 200,
            )
        }
        composeRule.mainClock.advanceTimeBy(16L)
        assertEquals("拖拽发起的退出动画进行中不得提前回调", 0, dismissed)
        composeRule.mainClock.advanceTimeBy(2_000L)
        assertEquals("拖拽发起的退出动画结束后应回调一次", 1, dismissed)
    }
}
