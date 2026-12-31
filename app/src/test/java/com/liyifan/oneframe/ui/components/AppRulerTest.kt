/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Application、androidx.test.ext.junit.runners.AndroidJUnit4、Compose runtime（CompositionLocalProvider、getValue、mutableFloatStateOf、mutableStateOf、setValue）、Compose foundation（Box、width、testTag）、Compose UI Test（createComposeRule、onNodeWithContentDescription、onNodeWithTag、assertExists、assertHasClickAction、performClick、performTouchInput、click/down/moveTo/up、performSemanticsAction、assert）、Compose semantics（SemanticsActions、SemanticsProperties）、OneFrameTheme、AppAppearance、testing.DebugVariantComposeUiRule、同包 AppRuler/AppRulerMajorTick/AppRulerOptions/AppHapticsController/HapticTier/LocalAppHaptics 与 ui.theme（AppComponentTokens、OneFrameTheme）
[OUTPUT]: 导出 AppRulerTest（刻度尺组件：拖动吸附到步长并连续更新、点击主刻度标签跳值并提交、震动轻/强两档与松手确认、slider progressBarRangeInfo/stateDescription/setProgress 无障碍语义、0–120 每分钟精确吸附纯规则、最近标签中心命中与重叠热区点击归属、非吸附原始值游标与语义、非零值已选区间左缘等于刻度原点（±0.5dp），12 个用例）
[POS]: test/ui/components 的刻度尺组件行为与纯规则测试。经真实触摸事件与语义动作驱动 AppRuler，通过 CompositionLocalProvider 替换 LocalAppHaptics 记录触觉档位，验证 G-40 判据。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.OneFrameTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
class AppRulerTest {
    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule).around(composeRule)

    private val recordedHaptics = mutableListOf<HapticTier>()
    private val recordingController = AppHapticsController { tier -> recordedHaptics.add(tier) }

    private val timerRange = 0f..120f
    private val timerStrongValues = (0..120 step 5).map { it.toFloat() }
    private val timerMajorValues = listOf(0, 15, 30, 45, 60, 90, 120).map { it.toFloat() }

    private fun timerOptions(
        onFinished: () -> Unit = {},
    ): AppRulerOptions = AppRulerOptions(
        valueRange = timerRange,
        step = 1f,
        minorTickStep = 5f,
        majorTicks = timerMajorValues.map { value ->
            val minutes = value.toInt()
            AppRulerMajorTick(
                value = value,
                label = minutes.toString(),
                contentDescription = if (minutes == 0) "关闭定时" else "$minutes 分钟",
            )
        },
        strongHapticValues = timerStrongValues,
        circularLabels = true,
        contentDescription = "定时时长刻度尺",
        valueDescription = { value -> if (value == 0f) "关闭定时" else "${value.toInt()} 分钟" },
        onValueChangeFinished = onFinished,
    )

    private fun xForValue(value: Float, widthPx: Float, density: Density): Float {
        val insetPx = with(density) { AppComponentTokens.RulerHorizontalInset.toPx() }
        val usable = widthPx - insetPx * 2f
        return insetPx + (value / 120f) * usable
    }

    @Test
    fun drag_snaps_to_integer_minute_and_commits_on_release() {
        val previews = mutableListOf<Float>()
        var commits = 0
        var value by mutableFloatStateOf(0f)
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                CompositionLocalProvider(LocalAppHaptics provides recordingController) {
                    AppRuler(
                        value = value,
                        onValueChange = {
                            value = it
                            previews += it
                        },
                        options = timerOptions(onFinished = { commits++ }),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val node = composeRule.onNodeWithContentDescription("定时时长刻度尺")
        val widthPx = node.fetchSemanticsNode().size.width.toFloat()
        val density = composeRule.density
        composeRule.mainClock.autoAdvance = false
        try {
            node.performTouchInput {
                down(Offset(xForValue(12.4f, widthPx, density), center.y))
            }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
            node.performTouchInput {
                moveTo(Offset(xForValue(47.6f, widthPx, density), center.y))
            }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
            node.performTouchInput {
                moveTo(Offset(xForValue(119.2f, widthPx, density), center.y))
            }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
            node.performTouchInput { up() }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()

        assertTrue("拖动应连续产生多次吸附更新，实际 $previews", previews.size >= 2)
        previews.forEach { preview ->
            assertTrue("吸附值必须是整数分钟：$preview", preview == preview.toInt().toFloat())
        }
        assertEquals(119f, previews.last(), 0.0001f)
        assertEquals(1, commits)
    }

    @Test
    fun tapping_major_tick_label_jumps_value_and_commits() {
        val previews = mutableListOf<Float>()
        var commits = 0
        var value by mutableFloatStateOf(0f)
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                CompositionLocalProvider(LocalAppHaptics provides recordingController) {
                    AppRuler(
                        value = value,
                        onValueChange = {
                            value = it
                            previews += it
                        },
                        options = timerOptions(onFinished = { commits++ }),
                    )
                }
            }
        }
        val label = composeRule.onNodeWithContentDescription("30 分钟")
        label.assertHasClickAction()
        label.performClick()
        composeRule.waitForIdle()
        assertEquals(30f, value, 0.0001f)
        assertEquals(listOf(30f), previews)
        assertEquals(1, commits)
        // 主刻度 30 为 5 的倍数，点击强震一次。
        assertEquals(listOf(HapticTier.SELECT), recordedHaptics)
    }

    @Test
    fun haptic_strength_is_strong_on_multiples_of_five_and_light_otherwise() {
        var value by mutableFloatStateOf(3f)
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                CompositionLocalProvider(LocalAppHaptics provides recordingController) {
                    AppRuler(
                        value = value,
                        onValueChange = { value = it },
                        options = timerOptions(),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val node = composeRule.onNodeWithContentDescription("定时时长刻度尺")
        val widthPx = node.fetchSemanticsNode().size.width.toFloat()
        val density = composeRule.density
        composeRule.mainClock.autoAdvance = false
        try {
            node.performTouchInput { down(Offset(xForValue(3f, widthPx, density), center.y)) }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
            // 3 → 4：未跨 5 的倍数，轻震。
            node.performTouchInput { moveTo(Offset(xForValue(4f, widthPx, density), center.y)) }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
            // 4 → 5：跨到 5 的倍数，强震。
            node.performTouchInput { moveTo(Offset(xForValue(5f, widthPx, density), center.y)) }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
            // 5 → 6：离开强档到普通分钟，轻震。
            node.performTouchInput { moveTo(Offset(xForValue(6f, widthPx, density), center.y)) }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
            node.performTouchInput { up() }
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
    fun semantics_expose_current_value_step_and_set_progress_action() {
        val changes = mutableListOf<Float>()
        var commits = 0
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                AppRuler(
                    value = 30f,
                    onValueChange = { changes += it },
                    options = timerOptions(onFinished = { commits++ }),
                )
            }
        }
        val node = composeRule.onNodeWithContentDescription("定时时长刻度尺")
        node.assert(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "30 分钟"),
        )
        node.assert(
            SemanticsMatcher.expectValue(
                SemanticsProperties.ProgressBarRangeInfo,
                androidx.compose.ui.semantics.ProgressBarRangeInfo(
                    current = 0.25f,
                    range = 0f..1f,
                    steps = 119,
                ),
            ),
        )
        node.performSemanticsAction(SemanticsActions.SetProgress) { action ->
            action(0.75f)
        }
        composeRule.waitForIdle()
        assertEquals(listOf(90f), changes)
        assertEquals(1, commits)
    }

    @Test
    fun haptic_tier_pure_rules_cover_light_strong_and_release() {
        assertNull(appRulerHapticTier(3f, 3f, timerRange, 1f, timerStrongValues))
        assertEquals(HapticTier.TAP, appRulerHapticTier(3f, 4f, timerRange, 1f, timerStrongValues))
        assertEquals(HapticTier.SELECT, appRulerHapticTier(4f, 5f, timerRange, 1f, timerStrongValues))
        // 起点为强档不触发，离开强档按落点轻震。
        assertEquals(HapticTier.TAP, appRulerHapticTier(5f, 6f, timerRange, 1f, timerStrongValues))
        // 一步跨过多档且途中经过 5 的倍数按强震处理。
        assertEquals(HapticTier.SELECT, appRulerHapticTier(0f, 7f, timerRange, 1f, timerStrongValues))
        assertEquals(HapticTier.SELECT, appRulerHapticTier(7f, 4f, timerRange, 1f, timerStrongValues))

        val speedRange = 0.25f..4f
        val speedStrong = listOf(0.5f, 1f, 1.5f, 2f, 2.5f, 3f, 3.5f, 4f)
        assertEquals(HapticTier.TAP, appRulerHapticTier(null, 3f, timerRange, 1f, timerStrongValues))
        assertEquals(HapticTier.SELECT, appRulerHapticTier(null, 5f, timerRange, 1f, timerStrongValues))
        assertEquals(HapticTier.TAP, appRulerHapticTier(null, 0.45f, speedRange, 0.05f, speedStrong))
        assertEquals(HapticTier.SELECT, appRulerHapticTier(null, 1.5f, speedRange, 0.05f, speedStrong))
        assertEquals(HapticTier.SELECT, appRulerHapticTier(0.45f, 0.5f, speedRange, 0.05f, speedStrong))
        assertEquals(HapticTier.TAP, appRulerHapticTier(0.5f, 0.55f, speedRange, 0.05f, speedStrong))
        assertEquals(HapticTier.SELECT, appRulerHapticTier(0.85f, 1f, speedRange, 0.05f, speedStrong))
    }

    @Test
    fun every_minute_from_one_to_one_hundred_twenty_is_reachable_exactly() {
        for (minute in 1..120) {
            val target = minute.toFloat()
            val fraction = appRulerFractionForValue(target, timerRange)
            val snapped = appRulerValueForFraction(fraction, timerRange, 1f)
            assertEquals("第 $minute 分钟应精确吸附", target, snapped, 0.0001f)
        }
        assertEquals(120f, appRulerSnapValue(120f, timerRange, 1f), 0.0001f)
        assertEquals(0f, appRulerSnapValue(-5f, timerRange, 1f), 0.0001f)
        assertEquals(120f, appRulerSnapValue(999f, timerRange, 1f), 0.0001f)
    }

    @Test
    fun speed_range_keeps_existing_bounds_and_five_hundredths_step() {
        val range = 0.25f..4f
        val step = 0.05f
        assertEquals(75, appRulerStepCount(range, step))
        assertEquals(0.25f, appRulerSnapValue(0.01f, range, step), 0.0001f)
        assertEquals(4f, appRulerSnapValue(4.4f, range, step), 0.0001f)
        assertEquals(1.5f, appRulerSnapValue(1.52f, range, step), 0.0001f)
        assertEquals(1.5f, appRulerSnapValue(1.48f, range, step), 0.0001f)
        assertEquals(1.25f, appRulerSnapValue(1.25f, range, step), 0.0001f)
    }

    @Test
    fun nearest_major_tick_uses_pointer_x_not_draw_order() {
        // 360px 宽度、左右内缩 24px：0 标签中心 24px、15 标签中心 63px，中点 43.5px。
        assertEquals(0, appRulerNearestMajorTickIndex(40f, 360f, 24f, timerMajorValues, timerRange))
        assertEquals(0, appRulerNearestMajorTickIndex(43.5f, 360f, 24f, timerMajorValues, timerRange))
        assertEquals(1, appRulerNearestMajorTickIndex(44f, 360f, 24f, timerMajorValues, timerRange))
        assertEquals(1, appRulerNearestMajorTickIndex(48f, 360f, 24f, timerMajorValues, timerRange))
        // 倍速：0.5× 中心 44.8px、1.0× 中心 86.4px（按 0.25–4.0 范围换算）。
        val speedTicks = listOf(0.5f, 1f)
        assertEquals(0, appRulerNearestMajorTickIndex(65f, 360f, 24f, speedTicks, 0.25f..4f))
        assertEquals(1, appRulerNearestMajorTickIndex(67f, 360f, 24f, speedTicks, 0.25f..4f))
        assertEquals(-1, appRulerNearestMajorTickIndex(100f, 360f, 24f, emptyList(), timerRange))
    }

    @Test
    fun tapping_overlapping_label_hot_zones_selects_nearest_center_not_draw_order() {
        val previews = mutableListOf<Float>()
        var commits = 0
        var value by mutableFloatStateOf(60f)
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                CompositionLocalProvider(LocalAppHaptics provides recordingController) {
                    Box(modifier = Modifier.width(360.dp).testTag("ruler_overlap")) {
                        AppRuler(
                            value = value,
                            onValueChange = {
                                value = it
                                previews += it
                            },
                            modifier = Modifier.fillMaxWidth(),
                            options = timerOptions(onFinished = { commits++ }),
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        val density = composeRule.density
        val rowY = with(density) { 24.dp.toPx() }
        // x=40dp 同时落在标签 0（0–48dp 热区）与标签 15（39–87dp 热区）重叠区，
        // 距离中心 24dp 为 16dp、距离 63dp 为 23dp，应命中标签 0 而非后绘制的标签 15。
        composeRule.onNodeWithTag("ruler_overlap").performTouchInput {
            click(Offset(with(density) { 40.dp.toPx() }, rowY))
        }
        composeRule.waitForIdle()
        assertEquals(0f, previews.last(), 0.0001f)
        // x=44dp 距中心 24dp 为 20dp、距 63dp 为 19dp，应命中标签 15。
        composeRule.onNodeWithTag("ruler_overlap").performTouchInput {
            click(Offset(with(density) { 44.dp.toPx() }, rowY))
        }
        composeRule.waitForIdle()
        assertEquals(15f, previews.last(), 0.0001f)
        assertEquals(2, commits)
    }

    @Test
    fun raw_display_value_is_not_snapped_for_cursor_or_semantics() {
        composeRule.setContent {
            OneFrameTheme(appearance = AppAppearance()) {
                AppRuler(
                    value = 24.65f,
                    onValueChange = {},
                    options = timerOptions().copy(
                        valueDescription = { value -> value.toString() },
                    ),
                )
            }
        }
        composeRule.onNodeWithContentDescription("定时时长刻度尺")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "24.65"))
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.ProgressBarRangeInfo,
                    androidx.compose.ui.semantics.ProgressBarRangeInfo(
                        current = 24.65f / 120f,
                        range = 0f..1f,
                        steps = 119,
                    ),
                ),
            )
    }

    @Test
    fun selected_range_starts_at_tick_origin_for_non_zero_values() {
        val widthPx = 360f
        val insetPx = 24f
        val originPx = insetPx + (widthPx - insetPx * 2f) * appRulerFractionForValue(timerRange.start, timerRange)
        listOf(1f, 45f, 120f).forEach { value ->
            val startPx = appRulerSelectionStartPx(insetPx, timerRange, value)
            assertTrue("非零值 $value 必须绘制已选区间", startPx != null)
            assertEquals("非零值 $value 已选区间左缘应等于刻度原点", originPx, startPx ?: 0f, 0.5f)
        }
        assertNull("值为范围起点时不绘制已选区间", appRulerSelectionStartPx(insetPx, timerRange, 0f))
        val speedRange = 0.25f..4f
        assertEquals(24f, appRulerSelectionStartPx(24f, speedRange, 1.5f) ?: 0f, 0.5f)
        assertNull(appRulerSelectionStartPx(24f, speedRange, 0.25f))
    }

    @Test
    fun position_mapping_matches_inset_and_clamps_edges() {
        val widthPx = 1000f
        val insetPx = 50f
        assertEquals(0f, appRulerValueForPosition(0f, widthPx, insetPx, timerRange, 1f), 0.0001f)
        assertEquals(0f, appRulerValueForPosition(insetPx, widthPx, insetPx, timerRange, 1f), 0.0001f)
        assertEquals(120f, appRulerValueForPosition(widthPx, widthPx, insetPx, timerRange, 1f), 0.0001f)
        assertEquals(60f, appRulerValueForPosition(widthPx / 2f, widthPx, insetPx, timerRange, 1f), 0.0001f)
    }
}
