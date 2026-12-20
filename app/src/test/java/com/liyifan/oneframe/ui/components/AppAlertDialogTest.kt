/*
[INPUT]: 依赖 JUnit 4、Robolectric（RobolectricTestRunner、Config、GraphicsMode）、Compose UI Test（createComposeRule、onNodeWithTag、onNodeWithText、assertExists、performClick、performTouchInput、click、swipe、down、moveBy、up、advanceEventTime、waitUntil）、Compose runtime（rememberScrollState、SideEffect）、foundation（Column、height、verticalScroll、text.selection.SelectionContainer）、Material3.Text、ui（Modifier、MotionDurationScale、geometry.Offset、platform.testTag、unit.dp、window.DialogProperties）、OneFrameTheme、AppDesignSelection、AppThemeMode、AppAccentId、AppComponentTokens、主源码 AppAlertDialog、AppTextButton、AppAlertDialogSwipeState、APP_ALERT_DIALOG_SURFACE_TEST_TAG、APP_ALERT_DIALOG_SCRIM_TEST_TAG、testing.DebugVariantComposeUiRule 与 JUnit RuleChain
[OUTPUT]: 导出 AppAlertDialogTest（上滑/左滑/右滑超过阈值在退出动画结束后回调、MotionDurationScale 为 0 时同步回调、未过阈值回弹不回调、下滑不关闭、可滚动正文拖动不关闭、SelectionContainer 内子组件消费的文本选择/光标拖拽不关闭、按钮点击与遮罩点击照旧、禁止关闭属性时滑动不关闭、退出动画进行中再次滑动只回调一次、手势取消回弹不回调、47dp 与 48dp 阈值两侧边界、忙碌守卫拒绝关闭后仍可再次滑动，14 个用例）
[POS]: ui/components 的 AppAlertDialog 滑动关闭 Robolectric + Compose UI 行为测试。锁定上滑/左滑/右滑跟手关闭阈值 48dp、退出动画先播后回调、无动画同步回调、下滑钳制与子组件手势不被抢走、遮罩与按钮行为不变、忙碌守卫不误关可恢复，不依赖截图。经 RuleChain 以 DebugVariantComposeUiRule 在 release 变体跳过。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import android.app.Application
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.theme.AppComponentTokens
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
class AppAlertDialogTest {
    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private fun setDialogContent(
        onDismissRequest: () -> Unit,
        properties: DialogProperties = DialogProperties(),
        waitForIdle: Boolean = true,
        onConfirm: () -> Unit = {},
        text: (@Composable () -> Unit)? = null,
    ) {
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)) {
                AppAlertDialog(
                    onDismissRequest = onDismissRequest,
                    title = { Text("删除确认") },
                    text = text ?: { Text("确认删除这条记录？") },
                    properties = properties,
                    dismissButton = {
                        AppTextButton(onClick = {}) {
                            Text("取消")
                        }
                    },
                    confirmButton = {
                        AppTextButton(onClick = onConfirm) {
                            Text("删除")
                        }
                    },
                )
            }
        }
        if (waitForIdle) {
            composeRule.waitForIdle()
        }
    }

    private fun assertSwipeDismissesAfterAnimation(endOffset: (Float) -> Offset) {
        composeRule.mainClock.autoAdvance = false
        var dismissed = 0
        setDialogContent(onDismissRequest = { dismissed += 1 }, waitForIdle = false)
        composeRule.mainClock.advanceTimeBy(1_000L)

        composeRule.onNodeWithTag(APP_ALERT_DIALOG_SURFACE_TEST_TAG).performTouchInput {
            val threshold = AppComponentTokens.TouchTarget.toPx()
            swipe(
                start = center,
                end = center + endOffset(threshold),
                durationMillis = 200,
            )
        }
        composeRule.mainClock.advanceTimeBy(16L)
        assertEquals("退出动画进行中不得提前回调 onDismissRequest", 0, dismissed)
        composeRule.mainClock.advanceTimeBy(2_000L)
        assertEquals("退出动画结束后应回调一次 onDismissRequest", 1, dismissed)
    }

    @Test
    fun swiping_up_past_threshold_dismisses_after_exit_animation() {
        assertSwipeDismissesAfterAnimation { threshold -> Offset(x = 0f, y = -threshold * 2.5f) }
    }

    @Test
    fun swiping_left_past_threshold_dismisses_after_exit_animation() {
        assertSwipeDismissesAfterAnimation { threshold -> Offset(x = -threshold * 2.5f, y = 0f) }
    }

    @Test
    fun swiping_right_past_threshold_dismisses_after_exit_animation() {
        assertSwipeDismissesAfterAnimation { threshold -> Offset(x = threshold * 2.5f, y = 0f) }
    }

    @Test
    fun motion_duration_scale_zero_dismisses_synchronously() {
        var dismissed = 0
        val zeroScale = object : MotionDurationScale {
            override val scaleFactor: Float = 0f
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined + zeroScale)
        try {
            val state = AppAlertDialogSwipeState(
                scope = scope,
                canDismiss = { true },
                onDismissRequest = { dismissed += 1 },
            )
            state.onDragStart()
            state.onDrag(Offset(x = 0f, y = -200f))
            state.settleAfterDrag(thresholdPx = 48f)

            assertEquals("无动画时应同步回调一次", 1, dismissed)
            assertEquals(1f, state.exitProgress, 0.001f)
            assertEquals("关闭后拖拽偏移应复位", Offset.Zero, state.dragOffset)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun swiping_below_threshold_rebounds_without_dismissing_and_can_swipe_again() {
        var dismissed = 0
        setDialogContent(onDismissRequest = { dismissed += 1 })
        val surface = composeRule.onNodeWithTag(APP_ALERT_DIALOG_SURFACE_TEST_TAG)

        surface.performTouchInput {
            swipe(
                start = center,
                end = center - Offset(x = 0f, y = AppComponentTokens.TouchTarget.toPx() * 0.5f),
                durationMillis = 200,
            )
        }
        composeRule.waitForIdle()

        assertEquals("未达阈值应回弹归位不关闭", 0, dismissed)
        composeRule.onNodeWithText("删除确认").assertExists()

        surface.performTouchInput {
            swipe(
                start = center,
                end = center - Offset(x = 0f, y = AppComponentTokens.TouchTarget.toPx() * 2.5f),
                durationMillis = 200,
            )
        }
        composeRule.waitUntil(timeoutMillis = 5_000L) { dismissed == 1 }
        assertEquals("回弹归位后再次上滑超过阈值仍可关闭", 1, dismissed)
    }

    @Test
    fun swiping_down_does_not_dismiss() {
        var dismissed = 0
        setDialogContent(onDismissRequest = { dismissed += 1 })
        composeRule.onNodeWithTag(APP_ALERT_DIALOG_SURFACE_TEST_TAG).performTouchInput {
            swipe(
                start = center,
                end = center + Offset(x = 0f, y = AppComponentTokens.TouchTarget.toPx() * 2.5f),
                durationMillis = 200,
            )
        }
        composeRule.waitForIdle()

        assertEquals("下滑不累计位移也不应关闭对话框", 0, dismissed)
        composeRule.onNodeWithText("删除确认").assertExists()
    }

    @Test
    fun dragging_scrollable_dialog_text_scrolls_without_dismissing() {
        var dismissed = 0
        var scrollState: ScrollState? = null
        setDialogContent(
            onDismissRequest = { dismissed += 1 },
            text = {
                val state = rememberScrollState()
                SideEffect { scrollState = state }
                Column(
                    modifier = Modifier
                        .testTag("dialogScrollableText")
                        .height(120.dp)
                        .verticalScroll(state),
                ) {
                    Column(modifier = Modifier.height(600.dp)) {
                        Text("可滚动正文")
                    }
                }
            },
        )
        composeRule.onNodeWithTag("dialogScrollableText").performTouchInput {
            swipe(
                start = center,
                end = center - Offset(x = 0f, y = AppComponentTokens.TouchTarget.toPx() * 3f),
                durationMillis = 200,
            )
        }
        composeRule.waitForIdle()

        assertEquals("可滚动正文内拖动只滚动内容，不得触发对话框关闭", 0, dismissed)
        assertTrue("可滚动正文应实际向上滚动", (scrollState?.value ?: 0) > 0)
        composeRule.onNodeWithText("删除确认").assertExists()
    }

    @Test
    fun dragging_child_consumed_selection_text_does_not_dismiss() {
        var dismissed = 0
        var consumedDragEvents = 0
        setDialogContent(
            onDismissRequest = { dismissed += 1 },
            text = {
                SelectionContainer {
                    Text(
                        text = "可选中复制的许可证正文文本内容，用于验证文本选择与光标拖拽消费的事件不被对话框滑动关闭抢走。",
                        modifier = Modifier
                            .testTag("dialogSelectableText")
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDrag = { change, _ ->
                                        consumedDragEvents += 1
                                        change.consume()
                                    },
                                )
                            },
                    )
                }
            },
        )
        composeRule.onNodeWithTag("dialogSelectableText").performTouchInput {
            swipe(
                start = center,
                end = center - Offset(x = 0f, y = AppComponentTokens.TouchTarget.toPx() * 2.5f),
                durationMillis = 200,
            )
        }
        composeRule.waitForIdle()

        assertTrue("文本选择/光标拖拽的子组件应收到并消费拖拽事件", consumedDragEvents > 0)
        assertEquals("子组件消费的文本选择/光标拖拽事件不得触发对话框关闭", 0, dismissed)
        composeRule.onNodeWithText("删除确认").assertExists()
    }

    @Test
    fun clicking_confirm_button_and_scrim_still_work() {
        var dismissed = 0
        var confirmed = 0
        setDialogContent(
            onDismissRequest = { dismissed += 1 },
            onConfirm = { confirmed += 1 },
        )
        composeRule.onNodeWithText("删除").performClick()
        composeRule.waitForIdle()
        assertEquals("确认按钮点击照旧触发回调", 1, confirmed)
        assertEquals("确认按钮点击不得触发关闭", 0, dismissed)

        composeRule.onNodeWithTag(APP_ALERT_DIALOG_SCRIM_TEST_TAG).performTouchInput {
            click(Offset(x = 10f, y = 10f))
        }
        composeRule.waitUntil(timeoutMillis = 5_000L) { dismissed == 1 }
        assertEquals("点击遮罩仍应关闭对话框", 1, dismissed)
    }

    @Test
    fun swipe_is_ignored_when_both_dismiss_properties_are_disabled() {
        var dismissed = 0
        setDialogContent(
            onDismissRequest = { dismissed += 1 },
            properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
            ),
        )
        composeRule.onNodeWithTag(APP_ALERT_DIALOG_SURFACE_TEST_TAG).performTouchInput {
            swipe(
                start = center,
                end = center - Offset(x = 0f, y = AppComponentTokens.TouchTarget.toPx() * 2.5f),
                durationMillis = 200,
            )
        }
        composeRule.waitForIdle()

        assertEquals("dismissOnBackPress 与 dismissOnClickOutside 都为 false 时滑动不得关闭", 0, dismissed)
        composeRule.onNodeWithText("删除确认").assertExists()
    }

    @Test
    fun swiping_again_during_exit_animation_invokes_dismiss_only_once() {
        composeRule.mainClock.autoAdvance = false
        var dismissed = 0
        setDialogContent(onDismissRequest = { dismissed += 1 }, waitForIdle = false)
        composeRule.mainClock.advanceTimeBy(1_000L)
        val surface = composeRule.onNodeWithTag(APP_ALERT_DIALOG_SURFACE_TEST_TAG)
        surface.performTouchInput {
            swipe(
                start = center,
                end = center - Offset(x = 0f, y = AppComponentTokens.TouchTarget.toPx() * 2.5f),
                durationMillis = 200,
            )
        }
        composeRule.mainClock.advanceTimeBy(16L)
        assertEquals("退出动画进行中不得提前回调", 0, dismissed)

        surface.performTouchInput {
            swipe(
                start = center,
                end = center - Offset(x = 0f, y = AppComponentTokens.TouchTarget.toPx() * 2.5f),
                durationMillis = 200,
            )
        }
        composeRule.mainClock.advanceTimeBy(2_000L)
        assertEquals("退出动画进行中再次滑动后仍只回调一次 onDismissRequest", 1, dismissed)
    }

    @Test
    fun cancel_drag_rebounds_without_dismissing() {
        var dismissed = 0
        val zeroScale = object : MotionDurationScale {
            override val scaleFactor: Float = 0f
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined + zeroScale)
        try {
            val state = AppAlertDialogSwipeState(
                scope = scope,
                canDismiss = { true },
                onDismissRequest = { dismissed += 1 },
            )
            state.onDragStart()
            state.onDrag(Offset(x = 0f, y = -200f))
            state.cancelDrag()

            assertEquals("手势取消不得回调 onDismissRequest", 0, dismissed)
            assertEquals("手势取消后拖拽位移回弹归零", Offset.Zero, state.dragOffset)
            assertEquals(0f, state.exitProgress, 0.001f)
            assertTrue("手势取消后不进入关闭态", !state.dismissing)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun dismiss_threshold_boundary_is_48dp() {
        var dismissed = 0
        val zeroScale = object : MotionDurationScale {
            override val scaleFactor: Float = 0f
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined + zeroScale)
        try {
            val state = AppAlertDialogSwipeState(
                scope = scope,
                canDismiss = { true },
                onDismissRequest = { dismissed += 1 },
            )
            state.onDragStart()
            state.onDrag(Offset(x = 0f, y = -47f))
            state.settleAfterDrag(thresholdPx = 48f)
            assertEquals("47dp 未达阈值不得关闭", 0, dismissed)
            assertEquals("47dp 回弹归位", Offset.Zero, state.dragOffset)

            state.onDragStart()
            state.onDrag(Offset(x = 0f, y = -48f))
            state.settleAfterDrag(thresholdPx = 48f)
            assertEquals("48dp 达到阈值应关闭", 1, dismissed)
            assertEquals(1f, state.exitProgress, 0.001f)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun busy_guard_rejecting_dismiss_only_invokes_callback_and_keeps_dialog_usable() {
        var allowDismiss = false
        var dismissCallbacks = 0
        var dismissed = 0
        setDialogContent(
            onDismissRequest = {
                dismissCallbacks += 1
                if (allowDismiss) dismissed += 1
            },
        )
        val surface = composeRule.onNodeWithTag(APP_ALERT_DIALOG_SURFACE_TEST_TAG)
        surface.performTouchInput {
            swipe(
                start = center,
                end = center - Offset(x = 0f, y = AppComponentTokens.TouchTarget.toPx() * 2.5f),
                durationMillis = 200,
            )
        }
        composeRule.waitUntil(timeoutMillis = 5_000L) { dismissCallbacks == 1 }
        assertEquals("忙碌守卫拒绝后不得误关", 0, dismissed)

        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("删除确认").assertExists()

        allowDismiss = true
        surface.performTouchInput {
            swipe(
                start = center,
                end = center - Offset(x = 0f, y = AppComponentTokens.TouchTarget.toPx() * 2.5f),
                durationMillis = 200,
            )
        }
        composeRule.waitUntil(timeoutMillis = 5_000L) { dismissed == 1 }
        assertEquals("守卫放开后再次滑动应正常关闭", 1, dismissed)
        assertEquals("每次滑动各回调一次 onDismissRequest", 2, dismissCallbacks)
    }
}
