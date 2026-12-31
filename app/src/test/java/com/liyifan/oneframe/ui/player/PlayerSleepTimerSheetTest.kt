/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Application、androidx.test.core.app.ApplicationProvider、Compose runtime（CompositionLocalProvider、getValue、mutableIntStateOf、mutableStateOf、remember、setValue）、Compose UI Test（createComposeRule、onNodeWithContentDescription、onNodeWithText、onAllNodesWithText、hasClickAction、assertExists、assertDoesNotExist、assertCountEquals、assertHasClickAction、performClick、performTouchInput、down/moveTo/up/center、performSemanticsAction、assert）、Compose semantics（SemanticsActions、SemanticsProperties）、OneFrameTheme、AppAppearance、domain（SleepTimerOption、SleepTimerPolicy）、ui.components（AppHapticsController、HapticTier、LocalAppHaptics）、testing.DebugVariantComposeUiRule、同包 SleepTimerSheetContent 与 R.string.player_* 资源
[OUTPUT]: 导出 PlayerSleepTimerSheetTest（G-38 睡眠定时面板：关闭态显示「关」与 0 分钟、开启态显示与呼出控件同源的实时倒计时并逐秒刷新、0/15/30/45/60/90/120 主刻度标签可点跳值、拖到 0 取消与拖到大于 0 启动仅由刻度尺一个控制、5 的倍数强震其余轻震与松手确认、定时到本集结束独立开关行与剩余时间解析，8 个用例）
[POS]: test/ui/player 的睡眠定时面板 Robolectric + Compose 交互测试。经真实触摸事件与语义动作驱动 AppRuler 与 AppSwitch，锁定 G-38 的五条判据。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.SleepTimerOption
import com.liyifan.oneframe.domain.SleepTimerPolicy
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.components.AppHapticsController
import com.liyifan.oneframe.ui.components.HapticTier
import com.liyifan.oneframe.ui.components.LocalAppHaptics
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp")
class PlayerSleepTimerSheetTest {
    private val composeRule = createComposeRule()

    private val context
        get() = ApplicationProvider.getApplicationContext<Application>()

    private val recordedHaptics = mutableListOf<HapticTier>()
    private val recordingController = AppHapticsController { tier -> recordedHaptics.add(tier) }

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private val rulerDescription
        get() = context.getString(R.string.player_timer_ruler_description)

    private fun minutesDescription(minutes: Int): String = context.getString(R.string.player_timer_ruler_value_minutes, minutes)

    private fun xForMinutes(minutes: Float, widthPx: Float, density: Density): Float {
        val insetPx = with(density) { AppComponentTokens.RulerHorizontalInset.toPx() }
        val fraction = minutes / SleepTimerPolicy.RULER_MAX_MINUTES.toFloat()
        return insetPx + fraction * (widthPx - insetPx * 2f)
    }

    @Test
    fun off_state_shows_off_status_and_ruler_at_zero() {
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                SleepTimerSheetContent(
                    state = SleepTimerSheetState(),
                    onSelectMinutes = {},
                    onEndOfCurrentChange = {},
                )
            }
        }
        composeRule.onNodeWithText(context.getString(R.string.player_sleep_timer_title)).assertExists()
        composeRule.onNodeWithText(context.getString(R.string.player_timer_status_off)).assertExists()
        composeRule.onNodeWithContentDescription(rulerDescription)
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.StateDescription,
                    context.getString(R.string.player_timer_ruler_value_off),
                ),
            )
        composeRule.onNodeWithText(context.getString(R.string.player_timer_end_of_current_row_title))
            .assertExists()
        // 旧的分散控制与纯文字选项已移除：没有开始按钮、没有单选列表项、没有加/减步进。
        composeRule.onAllNodesWithText("开始").assertCountEquals(0)
        composeRule.onAllNodesWithText("−").assertCountEquals(0)
        composeRule.onAllNodesWithText("+").assertCountEquals(0)
        composeRule.onAllNodesWithText("1–180 分钟，步进 5 分钟").assertCountEquals(0)
    }

    @Test
    fun active_timer_shows_live_countdown_from_shared_source() {
        var remaining by mutableStateOf("25:39")
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                SleepTimerSheetContent(
                    state = SleepTimerSheetState(
                        activeOption = SleepTimerOption.CUSTOM,
                        activeCustomMinutes = 25,
                        remainingText = remaining,
                    ),
                    onSelectMinutes = {},
                    onEndOfCurrentChange = {},
                )
            }
        }
        composeRule.onNodeWithText("25:39").assertExists()
        composeRule.onNodeWithContentDescription(rulerDescription)
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.StateDescription,
                    context.getString(R.string.player_timer_ruler_remaining, "25:39"),
                ),
            )
        composeRule.runOnUiThread { remaining = "25:38" }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("25:39").assertDoesNotExist()
        composeRule.onNodeWithText("25:38").assertExists()
    }

    @Test
    fun major_tick_labels_are_clickable_buttons_and_jump_value() {
        val commits = mutableListOf<Int>()
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                var minutes by remember { mutableIntStateOf(0) }
                SleepTimerSheetContent(
                    state = SleepTimerSheetState(
                        activeOption = if (minutes > 0) SleepTimerOption.CUSTOM else null,
                        activeCustomMinutes = minutes,
                        remainingText = if (minutes > 0) {
                            SleepTimerPolicy.formatRemaining(minutes * 60_000L)
                        } else {
                            null
                        },
                    ),
                    onSelectMinutes = {
                        commits += it
                        minutes = it
                    },
                    onEndOfCurrentChange = {},
                )
            }
        }
        SleepTimerPolicy.RULER_MAJOR_MINUTES.forEach { minutes ->
            val description = if (minutes == 0) {
                context.getString(R.string.player_timer_ruler_value_off)
            } else {
                minutesDescription(minutes)
            }
            val label = composeRule.onNodeWithContentDescription(description)
            label.assertExists()
            label.assertHasClickAction()
        }
        composeRule.onNodeWithContentDescription(minutesDescription(30)).performClick()
        composeRule.onNodeWithContentDescription(minutesDescription(120)).performClick()
        composeRule.onNodeWithContentDescription(context.getString(R.string.player_timer_ruler_value_off))
            .performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(30, 120, 0), commits)
    }

    @Test
    fun drag_to_zero_cancels_and_drag_above_zero_starts_with_single_control() {
        var activeOption by mutableStateOf<SleepTimerOption?>(SleepTimerOption.CUSTOM)
        var customMinutes by mutableIntStateOf(30)
        val commits = mutableListOf<Int>()
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                SleepTimerSheetContent(
                    state = SleepTimerSheetState(
                        activeOption = activeOption,
                        activeCustomMinutes = customMinutes,
                        remainingText = if (customMinutes > 0) {
                            SleepTimerPolicy.formatRemaining(customMinutes * 60_000L)
                        } else {
                            null
                        },
                    ),
                    onSelectMinutes = {
                        commits += it
                        if (it == 0) {
                            activeOption = null
                            customMinutes = 0
                        } else {
                            activeOption = SleepTimerOption.CUSTOM
                            customMinutes = it
                        }
                    },
                    onEndOfCurrentChange = {},
                )
            }
        }
        val ruler = composeRule.onNodeWithContentDescription(rulerDescription)
        val widthPx = ruler.fetchSemanticsNode().size.width.toFloat()
        val density = composeRule.density
        // 拖到 0 即取消定时。
        ruler.performTouchInput {
            down(Offset(xForMinutes(30f, widthPx, density), center.y))
            moveTo(Offset(0f, center.y))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(listOf(0), commits)
        composeRule.onNodeWithText(context.getString(R.string.player_timer_status_off)).assertExists()
        // 拖到大于 0 即开始定时。
        ruler.performTouchInput {
            down(Offset(xForMinutes(0f, widthPx, density), center.y))
            moveTo(Offset(xForMinutes(45f, widthPx, density), center.y))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(listOf(0, 45), commits)
        composeRule.onNodeWithText("45:00").assertExists()
        // 只有一个控制：没有独立的开始/关闭按钮。
        composeRule.onAllNodesWithText("开始").assertCountEquals(0)
        composeRule.onNode(hasText("关闭定时") and hasClickAction()).assertDoesNotExist()
    }

    @Test
    fun timer_ruler_uses_strong_haptic_on_multiples_of_five_and_light_otherwise() {
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                CompositionLocalProvider(LocalAppHaptics provides recordingController) {
                    SleepTimerSheetContent(
                        state = SleepTimerSheetState(
                            activeOption = SleepTimerOption.CUSTOM,
                            activeCustomMinutes = 3,
                            remainingText = "03:00",
                        ),
                        onSelectMinutes = {},
                        onEndOfCurrentChange = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val ruler = composeRule.onNodeWithContentDescription(rulerDescription)
        val widthPx = ruler.fetchSemanticsNode().size.width.toFloat()
        val density = composeRule.density
        composeRule.mainClock.autoAdvance = false
        try {
            ruler.performTouchInput { down(Offset(xForMinutes(3f, widthPx, density), center.y)) }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
            ruler.performTouchInput { moveTo(Offset(xForMinutes(4f, widthPx, density), center.y)) }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
            ruler.performTouchInput { moveTo(Offset(xForMinutes(5f, widthPx, density), center.y)) }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
            ruler.performTouchInput { moveTo(Offset(xForMinutes(6f, widthPx, density), center.y)) }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
            ruler.performTouchInput { up() }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()
        assertEquals(
            listOf(HapticTier.TAP, HapticTier.SELECT, HapticTier.TAP, HapticTier.SELECT),
            recordedHaptics,
        )
    }

    @Test
    fun accessibility_set_progress_selects_exact_minutes() {
        val commits = mutableListOf<Int>()
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                SleepTimerSheetContent(
                    state = SleepTimerSheetState(),
                    onSelectMinutes = { commits += it },
                    onEndOfCurrentChange = {},
                )
            }
        }
        val ruler = composeRule.onNodeWithContentDescription(rulerDescription)
        listOf(1, 59, 120).forEach { minutes ->
            ruler.performSemanticsAction(SemanticsActions.SetProgress) { action ->
                action(minutes / SleepTimerPolicy.RULER_MAX_MINUTES.toFloat())
            }
            composeRule.waitForIdle()
        }
        assertEquals(listOf(1, 59, 120), commits)
        assertTrue(SleepTimerPolicy.RULER_MAJOR_MINUTES.containsAll(listOf(0, 15, 30, 45, 60, 90, 120)))
    }

    @Test
    fun end_of_current_switch_row_toggles_and_shows_end_status() {
        val toggles = mutableListOf<Boolean>()
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                var endOfCurrent by remember { mutableStateOf(false) }
                SleepTimerSheetContent(
                    state = SleepTimerSheetState(
                        activeOption = if (endOfCurrent) SleepTimerOption.END_OF_CURRENT else null,
                    ),
                    onSelectMinutes = {},
                    onEndOfCurrentChange = {
                        endOfCurrent = it
                        toggles += it
                    },
                )
            }
        }
        val switch = composeRule.onNodeWithContentDescription(
            context.getString(R.string.player_timer_end_of_current_row_title),
        )
        switch.assertExists()
        switch.performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(true), toggles)
        composeRule.onNodeWithText(context.getString(R.string.player_timer_end_of_current_short)).assertExists()
        switch.performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(true, false), toggles)
        composeRule.onNodeWithText(context.getString(R.string.player_timer_status_off)).assertExists()
        // 主刻度标签与开关行互不混淆：标签是按钮，开关是独立行。
        composeRule.onNodeWithContentDescription(minutesDescription(15)).assertHasClickAction()
    }

    @Test
    fun remaining_text_parses_to_remaining_minutes_without_snapping() {
        assertEquals(24.65f, parseSleepTimerRemainingMinutes("24:39")!!, 0.0001f)
        assertEquals(65.15f, parseSleepTimerRemainingMinutes("1:05:09")!!, 0.0001f)
        assertEquals(0f, parseSleepTimerRemainingMinutes("00:00")!!, 0.0001f)
        assertEquals(120f, parseSleepTimerRemainingMinutes("2:00:00")!!, 0.0001f)
        assertEquals(null, parseSleepTimerRemainingMinutes(null))
        assertEquals(null, parseSleepTimerRemainingMinutes(""))
        assertEquals(null, parseSleepTimerRemainingMinutes("abc"))
        assertEquals(null, parseSleepTimerRemainingMinutes("1:99"))
    }
}
