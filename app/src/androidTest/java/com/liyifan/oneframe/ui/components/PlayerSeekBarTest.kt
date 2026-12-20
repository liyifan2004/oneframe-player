/*
[INPUT]: 依赖 Compose UI Test（createComposeRule、onNodeWithContentDescription、performTouchInput、onNodeWithText、getUnclippedBoundsInRoot）、CompositionLocalProvider、LocalLayoutDirection/LayoutDirection、LocalDensity/Density、OneFrameTheme 与同包 PlayerSeekBar；依赖 JUnit4 断言
[OUTPUT]: 导出 PlayerSeekBarTest（拖动时间气泡与松手消失、点击跳转分数、RTL 点击左侧四分位映射 75% 进度与大字号时间气泡随内容加宽 4 个仪器测试）
[POS]: androidTest 的进度条交互测试。直接挂载 PlayerSeekBar，通过回调同步位置与拖动状态，验证 48dp 热区拖动、时间气泡、提交回调与 RTL 布局方向下的触点镜像。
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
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

class PlayerSeekBarTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun launchSeekBar(
        events: MutableList<String>,
        positions: MutableList<Long>,
        layoutDirection: LayoutDirection = LayoutDirection.Ltr,
    ) {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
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

    @Test
    fun dragging_shows_time_bubble_and_hides_it_after_release() {
        val events = mutableListOf<String>()
        val positions = mutableListOf<Long>()
        launchSeekBar(events, positions)
        val seekBar = composeRule.onNodeWithContentDescription(
            InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.components_seek_bar_description),
        )
        seekBar.assertIsDisplayed()

        seekBar.performTouchInput { down(Offset(width * 0.1f, center.y)) }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("00:06").assertIsDisplayed()

        seekBar.performTouchInput { moveTo(Offset(width * 0.5f, center.y)) }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("00:30").assertIsDisplayed()

        seekBar.performTouchInput { up() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("00:30").assertDoesNotExist()
        assertEquals("start", events.first())
        assertEquals("end", events.last())
        assertTrue(events.contains("scrub"))
        assertEquals(30_000L, positions.last())
    }

    @Test
    fun single_tap_commits_tapped_fraction() {
        val events = mutableListOf<String>()
        val positions = mutableListOf<Long>()
        launchSeekBar(events, positions)
        val seekBar = composeRule.onNodeWithContentDescription(
            InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.components_seek_bar_description),
        )

        seekBar.performTouchInput { click(Offset(width * 0.25f, center.y)) }
        composeRule.waitForIdle()

        assertEquals(listOf("start", "scrub", "end"), events)
        assertEquals(15_000L, positions.last())
        composeRule.onNodeWithText("00:15").assertDoesNotExist()
    }

    @Test
    fun rtl_left_quarter_tap_commits_mirrored_three_quarter_fraction() {
        val events = mutableListOf<String>()
        val positions = mutableListOf<Long>()
        launchSeekBar(events, positions, layoutDirection = LayoutDirection.Rtl)
        val seekBar = composeRule.onNodeWithContentDescription(
            InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.components_seek_bar_description),
        )

        seekBar.performTouchInput { click(Offset(width * 0.25f, center.y)) }
        composeRule.waitForIdle()

        assertEquals(listOf("start", "scrub", "end"), events)
        assertEquals(45_000L, positions.last())
        composeRule.onNodeWithText("00:45").assertDoesNotExist()
    }

    @Test
    fun large_font_expands_time_bubble_without_truncating_long_time() {
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 2.0f),
            ) {
                OneFrameTheme(appearance = AppAppearance()) {
                    var isScrubbing by remember { mutableStateOf(false) }
                    var positionMs by remember { mutableLongStateOf(0L) }
                    Box(
                        modifier = Modifier
                            .requiredSize(360.dp, 100.dp)
                            .background(appColors.surface),
                    ) {
                        PlayerSeekBar(
                            positionMs = positionMs,
                            bufferedPositionMs = 0L,
                            durationMs = 7_200_000L,
                            isScrubbing = isScrubbing,
                            onScrubStart = { fraction ->
                                isScrubbing = true
                                positionMs = (fraction * 7_200_000L).toLong()
                            },
                            onScrub = { fraction ->
                                positionMs = (fraction * 7_200_000L).toLong()
                            },
                            onScrubEnd = { isScrubbing = false },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
        val seekBar = composeRule.onNodeWithContentDescription(
            InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.components_seek_bar_description),
        )
        seekBar.performTouchInput { down(Offset(width * 0.5f, center.y)) }
        composeRule.waitForIdle()
        val timeBounds = composeRule.onNodeWithText("1:00:00").assertIsDisplayed().getUnclippedBoundsInRoot()
        val timeWidth = timeBounds.right.value - timeBounds.left.value
        assertTrue(
            "大字号下时间气泡应随内容加宽而非截断：timeWidth=$timeWidth",
            timeWidth > 70f,
        )
        seekBar.performTouchInput { up() }
        composeRule.waitForIdle()
    }
}
