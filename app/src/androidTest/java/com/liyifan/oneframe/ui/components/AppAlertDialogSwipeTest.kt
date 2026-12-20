/*
[INPUT]: 依赖 Compose UI Test（createComposeRule、onNodeWithTag、onNodeWithText、performTouchInput、down、advanceEventTime、moveBy、up、swipe）、Compose runtime（mutableStateOf、remember）、foundation（fillMaxWidth、text.selection.SelectionContainer）、Material3.Text、ui（Modifier、geometry.Offset、platform.testTag）、OneFrameTheme、AppThemeId、ui.theme.AppComponentTokens 与 ui.components（AppAlertDialog、AppOutlinedTextField、AppTextButton）与 JUnit4 断言
[OUTPUT]: 导出 AppAlertDialogSwipeTest（真实文本框内横向拖选/拖动光标不关闭对话框、SelectionContainer 长按拖选不关闭对话框、卡片空白处上滑超过阈值在退出动画结束后回调一次关闭，3 个仪器测试）
[POS]: androidTest 的 AppAlertDialog 真实手势回归套件。在真实框架（非 Robolectric）验证文本选择/光标拖动手势被子组件消费时不触发卡片滑动关闭、卡片空白处上滑按阈值关闭，断言只依赖 onDismissRequest 回调计数与虚拟主时钟推进，不使用真实计时等待。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.advanceEventTime
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.moveBy
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.up
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AppAlertDialogSwipeTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun setDialogContent(
        onDismissRequest: () -> Unit,
        text: @androidx.compose.runtime.Composable () -> Unit,
        waitForIdle: Boolean = true,
    ) {
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)) {
                AppAlertDialog(
                    onDismissRequest = onDismissRequest,
                    title = { Text(DIALOG_TITLE) },
                    text = text,
                    confirmButton = {
                        AppTextButton(onClick = {}) {
                            Text("确定")
                        }
                    },
                )
            }
        }
        if (waitForIdle) {
            composeRule.waitForIdle()
        }
    }

    @Test
    fun horizontal_drag_inside_real_text_field_does_not_dismiss_dialog() {
        var dismissed = 0
        setDialogContent(
            onDismissRequest = { dismissed += 1 },
            text = {
                val value = remember { mutableStateOf("可选中复制的许可证文本内容") }
                AppOutlinedTextField(
                    value = value.value,
                    onValueChange = { value.value = it },
                    label = "名称",
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(DIALOG_TEXT_FIELD_TAG),
                )
            },
        )
        composeRule.onNodeWithTag(DIALOG_TEXT_FIELD_TAG).performTouchInput {
            down(center)
            advanceEventTime(LONG_PRESS_EVENT_TIME_MS)
            moveBy(Offset(x = -120f, y = 0f))
            moveBy(Offset(x = -120f, y = 0f))
            up()
        }
        composeRule.waitForIdle()

        assertEquals("文本框内横向拖选/拖动光标不得触发对话框关闭", 0, dismissed)
    }

    @Test
    fun long_press_drag_selection_does_not_dismiss_dialog() {
        var dismissed = 0
        setDialogContent(
            onDismissRequest = { dismissed += 1 },
            text = {
                SelectionContainer {
                    Text(
                        text = "这是一段用于验证长按拖选文本时不会误触发对话框关闭的许可证正文内容。",
                        modifier = Modifier.testTag(DIALOG_SELECTABLE_TEXT_TAG),
                    )
                }
            },
        )
        composeRule.onNodeWithTag(DIALOG_SELECTABLE_TEXT_TAG).performTouchInput {
            down(center)
            advanceEventTime(LONG_PRESS_EVENT_TIME_MS)
            moveBy(Offset(x = -80f, y = 0f))
            moveBy(Offset(x = -80f, y = -80f))
            up()
        }
        composeRule.waitForIdle()

        assertEquals("SelectionContainer 长按拖选不得触发对话框关闭", 0, dismissed)
    }

    @Test
    fun swiping_up_on_dialog_card_dismisses() {
        composeRule.mainClock.autoAdvance = false
        var dismissed = 0
        setDialogContent(
            onDismissRequest = { dismissed += 1 },
            text = { Text("正文内容") },
            waitForIdle = false,
        )
        composeRule.mainClock.advanceTimeBy(1_000L)

        composeRule.onNodeWithText(DIALOG_TITLE).performTouchInput {
            val threshold = AppComponentTokens.TouchTarget.toPx()
            swipe(
                start = center,
                end = center - Offset(x = 0f, y = threshold * 3f),
                durationMillis = 200,
            )
        }
        composeRule.mainClock.advanceTimeBy(16L)
        assertEquals("退出动画进行中不得提前回调 onDismissRequest", 0, dismissed)
        composeRule.mainClock.advanceTimeBy(2_000L)
        assertEquals("卡片空白处上滑超过阈值退出动画结束后回调一次关闭", 1, dismissed)
    }

    private companion object {
        const val DIALOG_TITLE = "滑动关闭"
        const val DIALOG_TEXT_FIELD_TAG = "swipeDialogTextField"
        const val DIALOG_SELECTABLE_TEXT_TAG = "swipeDialogSelectableText"
        const val LONG_PRESS_EVENT_TIME_MS = 700L
    }
}
