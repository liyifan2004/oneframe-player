/*
[INPUT]: 依赖 Compose UI Test（createComposeRule、onNodeWithContentDescription、onNodeWithText、performTouchInput、fetchSemanticsNode）、CompositionLocalProvider、LocalLayoutDirection、LayoutDirection.Rtl、OneFrameTheme、同包 PlayerSeekBar 与 SemanticsActions；依赖 InstrumentationRegistry 读取 targetContext 资源字符串；依赖 JUnit4 断言
[OUTPUT]: 导出 PlayerSeekBarRtlTest（RTL 点击分数换算、RTL 拖动事件顺序与气泡时间、RTL 无障碍描述与按步长动态格式化的自定义动作文案 3 个仪器测试）
[POS]: androidTest 的进度条 RTL 行为测试。与 PlayerSeekBarTest 的 LTR 用例互补，锁定 RTL 下触点 x 映射为 1 - x/width 及 components_seek_forward_format 按步长秒数生成的无障碍文案。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.appColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PlayerSeekBarRtlTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun launchRtlSeekBar(
        events: MutableList<String>,
        positions: MutableList<Long>,
    ) {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OneFrameTheme(appearance = AppAppearance()) {
                    var isScrubbing by remember { mutableStateOf(false) }
                    var positionMs by remember { mutableLongStateOf(0L) }
                    Box(
                        modifier = Modifier
                            .requiredSize(320.dp, 80.dp)
                            .background(appColors.surface),
                    ) {
                        PlayerSeekBar(
                            positionMs = positionMs,
                            bufferedPositionMs = 20_000L,
                            durationMs = 60_000L,
                            isScrubbing = isScrubbing,
                            onScrubStart = { fraction ->
                                isScrubbing = true
                                positionMs = (fraction * 60_000L).toLong()
                                positions += positionMs
                                events += "start"
                            },
                            onScrub = { fraction ->
                                positionMs = (fraction * 60_000L).toLong()
                                positions += positionMs
                                events += "scrub"
                            },
                            onScrubEnd = {
                                isScrubbing = false
                                events += "end"
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }

    private fun seekBarNode() = composeRule.onNodeWithContentDescription(
        context.getString(R.string.components_seek_bar_description),
    )

    @Test
    fun rtl_tap_maps_physical_x_to_mirrored_fraction() {
        val events = mutableListOf<String>()
        val positions = mutableListOf<Long>()
        launchRtlSeekBar(events, positions)
        val seekBar = seekBarNode()
        seekBar.assertIsDisplayed()

        seekBar.performTouchInput { click(Offset(width * 0.25f, center.y)) }
        composeRule.waitForIdle()

        assertEquals(listOf("start", "scrub", "end"), events)
        assertEquals(45_000L, positions.last())

        seekBar.performTouchInput { click(Offset(width * 0.75f, center.y)) }
        composeRule.waitForIdle()

        assertEquals(15_000L, positions.last())
        assertEquals(listOf("start", "scrub", "end", "start", "scrub", "end"), events)
    }

    @Test
    fun rtl_drag_updates_bubble_time_and_commits_in_order() {
        val events = mutableListOf<String>()
        val positions = mutableListOf<Long>()
        launchRtlSeekBar(events, positions)
        val seekBar = seekBarNode()
        seekBar.assertIsDisplayed()

        seekBar.performTouchInput { down(Offset(width * 0.25f, center.y)) }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("00:45").assertIsDisplayed()

        seekBar.performTouchInput { moveTo(Offset(width * 0.75f, center.y)) }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("00:15").assertIsDisplayed()

        seekBar.performTouchInput { up() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("00:15").assertDoesNotExist()

        assertEquals("start", events.first())
        assertEquals("end", events.last())
        assertTrue(events.count { it == "scrub" } >= 2)
        assertEquals(15_000L, positions.last())
    }

    @Test
    fun rtl_exposes_localized_accessibility_description_and_custom_actions() {
        val events = mutableListOf<String>()
        val positions = mutableListOf<Long>()
        launchRtlSeekBar(events, positions)
        val seekBar = seekBarNode()
        seekBar.assertIsDisplayed()

        val forwardLabel = context.getString(R.string.components_seek_forward_format, 10)
        val actions = seekBar.fetchSemanticsNode().config[SemanticsActions.CustomActions]
        val forward = actions.firstOrNull { it.label == forwardLabel }
        assertTrue("missing localized forward action: $forwardLabel", forward != null)
        forward!!.action()
        composeRule.waitForIdle()

        assertEquals(listOf("start", "scrub", "end"), events)
        assertEquals(10_000L, positions.last())
    }
}
