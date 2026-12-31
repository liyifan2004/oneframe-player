/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Application、androidx.test.core.app.ApplicationProvider、Compose UI Test（createComposeRule、onNodeWithContentDescription、onNodeWithText、onAllNodesWithText、onFirst、fetchSemanticsNode）、OneFrameTheme、AppAppearance、domain（PlaybackSpeedPolicy、SleepTimerOption、SleepTimerPolicy）、testing.DebugVariantComposeUiRule、同包 SleepTimerSheetContent、SleepTimerSheetState、PlayerSpeedSheetContent 与 R.string.player_* 资源
[OUTPUT]: 导出 Q15RulerLayoutTest（G-38/G-39 相对边界实测：睡眠定时标题/状态/关闭按钮水平间隙与不重叠、0–120 主刻度标签 48dp 热区中心间距与 32dp 视觉圆间距、开关行文字与开关不重叠、倍速标题/当前值/关闭按钮与主刻度标签间距、倍速次刻度 0.25× 抽稀 pitch ≥8dp 与 16 根刻度门禁，6 个用例）
[POS]: test/ui/player 的 Q15 相对边界门禁测试。以 Compose 语义 boundsInRoot 实测 400dp 宽面板内元素左右边界、中心距与热区尺寸，锁定验收报告中的相对边界数字。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.PlaybackSpeedPolicy
import com.liyifan.oneframe.domain.SleepTimerOption
import com.liyifan.oneframe.domain.SleepTimerPolicy
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import com.liyifan.oneframe.ui.theme.appDesignPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "zh-rCN-w400dp-h800dp-port-xhdpi")
class Q15RulerLayoutTest {
    private val composeRule = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private fun pxToDp(px: Float, density: Density): Float = px / density.density

    private fun bounds(description: String): Rect = composeRule.onNodeWithContentDescription(description).fetchSemanticsNode().boundsInRoot

    private fun textBounds(text: String, first: Boolean = false): Rect {
        val nodes = composeRule.onAllNodesWithText(text)
        return if (first) {
            nodes.onFirst().fetchSemanticsNode().boundsInRoot
        } else {
            composeRule.onNodeWithText(text).fetchSemanticsNode().boundsInRoot
        }
    }

    @Composable
    private fun Stage(content: @Composable () -> Unit) {
        OneFrameTheme(appearance = AppAppearance(), fontScale = 1f) {
            Column(modifier = Modifier.fillMaxWidth().background(appDesignPalette.surface)) {
                content()
            }
        }
    }

    @Test
    fun ruler_tokens_and_source_lock_widths_ring_color_and_unified_circle_labels() {
        assertEquals(2f, AppComponentTokens.RulerMajorTickWidth.value, 0.01f)
        assertEquals(1f, AppComponentTokens.RulerMinorTickWidth.value, 0.01f)
        assertEquals(2f, AppComponentTokens.RulerCursorWidth.value, 0.01f)
        assertEquals(32f, AppComponentTokens.RulerLabelCircleSize.value, 0.01f)
        val mainJavaDir = KotlinSourceScanner.resolveMainJavaDir(
            java.io.File(System.getProperty("user.dir") ?: ".").absoluteFile,
        )
        val ruler = java.io.File(mainJavaDir, "com/liyifan/oneframe/ui/components/AppRuler.kt").readText(Charsets.UTF_8)
        assertTrue("圆环必须使用对三级表面 ≥3:1 的 textTertiary", ruler.contains("labelBorderColor = palette.textTertiary"))
        assertTrue("圆环不得回退 borderControl", !ruler.contains("labelBorderColor = palette.borderControl"))
        assertTrue("主刻度保持 2dp、次刻度降到 1dp", ruler.contains("RulerMajorTickWidth.toPx()") && ruler.contains("RulerMinorTickWidth.toPx()"))
        val speed = java.io.File(mainJavaDir, "com/liyifan/oneframe/ui/player/PlayerSpeedSheet.kt").readText(Charsets.UTF_8)
        assertTrue("倍速面板主刻度标签与定时面板统一圆形外观", speed.contains("circularLabels = true"))
        assertTrue("倍速面板头部不绘制 1dp 分隔线", speed.contains("showDivider = false"))
        assertTrue("倍速次刻度必须使用抽稀步长常量", speed.contains("minorTickStep = PlaybackSpeedPolicy.RULER_MINOR_TICK_STEP"))
        assertTrue("倍速吸附仍保持 0.05× FINE_STEP", speed.contains("step = PlaybackSpeedPolicy.FINE_STEP"))
        assertTrue("倍速面板不得再以 FINE_STEP 作为次刻度步长", !speed.contains("minorTickStep = PlaybackSpeedPolicy.FINE_STEP"))
        val timer = java.io.File(mainJavaDir, "com/liyifan/oneframe/ui/player/BrightnessTimerSheets.kt").readText(Charsets.UTF_8)
        assertTrue("定时面板主刻度标签圆形外观", timer.contains("circularLabels = true"))
        assertTrue("定时面板头部不绘制 1dp 分隔线", timer.contains("showDivider = false"))
    }

    @Test
    fun timer_header_title_status_and_close_do_not_overlap() {
        composeRule.setContent {
            Stage {
                SleepTimerSheetContent(
                    state = SleepTimerSheetState(
                        activeOption = SleepTimerOption.CUSTOM,
                        activeCustomMinutes = 25,
                        remainingText = "24:39",
                    ),
                    onSelectMinutes = {},
                    onEndOfCurrentChange = {},
                )
            }
        }
        composeRule.waitForIdle()
        val density = composeRule.density
        val title = textBounds(context.getString(R.string.player_sleep_timer_title))
        val status = textBounds("24:39")
        val close = bounds(context.getString(R.string.components_dismiss))
        val subtitle = textBounds(context.getString(R.string.player_sleep_timer_description))
        val titleRight = pxToDp(title.right, density)
        val statusLeft = pxToDp(status.left, density)
        val statusRight = pxToDp(status.right, density)
        val closeLeft = pxToDp(close.left, density)
        assertTrue("标题与状态间隙应 ≥8dp：$titleRight→$statusLeft", statusLeft - titleRight >= 8f)
        assertTrue("状态右缘不得压入关闭按钮热区：$statusRight→$closeLeft", statusRight <= closeLeft)
        assertTrue("状态底边应高于副标题顶边", status.bottom <= subtitle.top)
        assertEquals(48f, pxToDp(close.width, density), 0.5f)
        assertEquals(48f, pxToDp(close.height, density), 0.5f)
        assertEquals(20f, pxToDp(title.left, density), 0.5f)
    }

    @Test
    fun timer_major_tick_labels_keep_spacing_and_visual_gap() {
        composeRule.setContent {
            Stage {
                SleepTimerSheetContent(
                    state = SleepTimerSheetState(),
                    onSelectMinutes = {},
                    onEndOfCurrentChange = {},
                )
            }
        }
        composeRule.waitForIdle()
        val density = composeRule.density
        val centers = SleepTimerPolicy.RULER_MAJOR_MINUTES.map { minutes ->
            val description = if (minutes == 0) {
                context.getString(R.string.player_timer_ruler_value_off)
            } else {
                context.getString(R.string.player_timer_ruler_value_minutes, minutes)
            }
            val rect = bounds(description)
            assertEquals(48f, pxToDp(rect.width, density), 0.5f)
            assertEquals(48f, pxToDp(rect.height, density), 0.5f)
            pxToDp(rect.center.x, density)
        }
        // 0/15/30/45/60 中心距 39dp，60→90 与 90→120 中心距 78dp。
        listOf(0, 1, 2, 3).forEach { index ->
            assertEquals(39f, centers[index + 1] - centers[index], 0.5f)
        }
        assertEquals(78f, centers[5] - centers[4], 0.5f)
        assertEquals(78f, centers[6] - centers[5], 0.5f)
        // 圆形标签视觉直径 32dp，相邻 0–60 的圆间净距 = 39 - 32 = 7dp。
        assertTrue("相邻圆形标签间应保留 ≥7dp 视觉净距", centers[1] - centers[0] - 32f >= 6.9f)
        val ruler = bounds(context.getString(R.string.player_timer_ruler_description))
        val labelTop = SleepTimerPolicy.RULER_MAJOR_MINUTES.map { minutes ->
            val description = if (minutes == 0) {
                context.getString(R.string.player_timer_ruler_value_off)
            } else {
                context.getString(R.string.player_timer_ruler_value_minutes, minutes)
            }
            bounds(description)
        }
        labelTop.forEach { rect ->
            assertTrue("标签热区不得超出面板内容左右缘", rect.left >= ruler.left - 0.5f && rect.right <= ruler.right + 0.5f)
            assertTrue("标签行位于刻度区上方且相邻", rect.bottom <= ruler.top + 0.5f)
        }
    }

    @Test
    fun timer_end_of_current_row_text_does_not_overlap_switch() {
        composeRule.setContent {
            Stage {
                SleepTimerSheetContent(
                    state = SleepTimerSheetState(),
                    onSelectMinutes = {},
                    onEndOfCurrentChange = {},
                )
            }
        }
        composeRule.waitForIdle()
        val density = composeRule.density
        val title = context.getString(R.string.player_timer_end_of_current_row_title)
        val titleRect = textBounds(title)
        val descRect = textBounds(context.getString(R.string.player_timer_end_of_current_row_desc))
        val switchRect = bounds(title)
        val widestTextRight = maxOf(titleRect.right, descRect.right)
        val gap = pxToDp(switchRect.left, density) - pxToDp(widestTextRight, density)
        assertTrue("开关行文字与开关热区间隙应 ≥8dp：$gap", gap >= 8f)
        assertEquals(48f, pxToDp(switchRect.width, density), 0.5f)
        assertEquals(48f, pxToDp(switchRect.height, density), 0.5f)
        assertEquals(20f, pxToDp(titleRect.left, density), 0.5f)
    }

    @Test
    fun speed_ruler_minor_ticks_are_thinned_to_at_least_eight_dp_pitch() {
        assertEquals(0.25f, PlaybackSpeedPolicy.RULER_MINOR_TICK_STEP, 0.0001f)
        assertEquals(0.05f, PlaybackSpeedPolicy.FINE_STEP, 0.0001f)
        assertEquals(2f, AppComponentTokens.RulerMajorTickWidth.value, 0.01f)
        assertEquals(1f, AppComponentTokens.RulerMinorTickWidth.value, 0.01f)
        assertEquals(8f, (AppComponentTokens.RulerMajorTickHeight - AppComponentTokens.RulerMinorTickHeight).value, 0.01f)
        val span = PlaybackSpeedPolicy.MAX_SPEED - PlaybackSpeedPolicy.MIN_SPEED
        val usableWidthDp = 360f - 24f * 2f
        val minorPitchDp = PlaybackSpeedPolicy.RULER_MINOR_TICK_STEP / span * usableWidthDp
        assertTrue("倍速次刻度 pitch 应 ≥8dp：$minorPitchDp", minorPitchDp >= 8f)
        val totalTicks = (span / PlaybackSpeedPolicy.RULER_MINOR_TICK_STEP).toInt() + 1
        assertEquals(16, totalTicks)
        val majorTicks = PlaybackSpeedPolicy.RULER_MAJOR_SPEEDS.size
        assertEquals(8, totalTicks - majorTicks)
    }

    @Test
    fun speed_header_and_major_labels_do_not_overlap() {
        composeRule.setContent {
            Stage {
                PlayerSpeedSheetContent(currentSpeed = 1.5f, onSpeedPreview = {}, onSpeedCommit = {})
            }
        }
        composeRule.waitForIdle()
        val density = composeRule.density
        val title = textBounds(context.getString(R.string.player_playback_speed))
        val status = textBounds(PlaybackSpeedPolicy.formatDisplay(1.5f), first = true)
        val close = bounds(context.getString(R.string.components_dismiss))
        val statusLeft = pxToDp(status.left, density)
        val titleRight = pxToDp(title.right, density)
        val statusRight = pxToDp(status.right, density)
        val closeLeft = pxToDp(close.left, density)
        assertTrue("倍速标题与当前值间隙应 ≥8dp：$titleRight→$statusLeft", statusLeft - titleRight >= 8f)
        assertTrue("当前值右缘不得压入关闭按钮热区：$statusRight→$closeLeft", statusRight <= closeLeft)
        val ruler = bounds(context.getString(R.string.player_speed_slider_description))
        assertEquals(360f, pxToDp(ruler.width, density), 0.5f)
        val centers = PlaybackSpeedPolicy.RULER_MAJOR_SPEEDS.map { speed ->
            val label = PlaybackSpeedPolicy.formatDisplay(speed)
            val rect = bounds(label)
            assertEquals(48f, pxToDp(rect.width, density), 0.5f)
            assertTrue("倍速标签热区不得超出刻度尺左右缘", rect.left >= ruler.left - 0.5f && rect.right <= ruler.right + 0.5f)
            pxToDp(rect.center.x, density)
        }
        centers.zipWithNext().forEach { (left, right) ->
            assertTrue("相邻倍速主刻度标签中心距应 ≥41dp：${right - left}", abs(right - left) >= 41f)
            assertTrue("倍速主刻度标签中心距应 ≤43dp：${right - left}", abs(right - left) <= 43f)
        }
    }
}
