/*
[INPUT]: 依赖 JUnit 4；依赖主源码 domain.PlaybackSpeedPolicy
[OUTPUT]: 导出 PlaybackSpeedPolicyTest（倍速范围、细调步进、0.05 吸附、快捷档位、预设磁吸、长按临时倍速、保持音高播放参数、格式化与刻度尺次刻度 0.25× 抽稀 pitch ≥8dp 测试）
[POS]: domain 层播放速度规则的单元测试。锁定 0.25x–4x 范围、0.05x 微调、预设磁吸、长按 2x 与恢复原速。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

class PlaybackSpeedPolicyTest {
    @Test
    fun clamp_limits_speed_to_supported_range_and_rounds_to_two_decimals() {
        assertEquals(0.25f, PlaybackSpeedPolicy.clamp(0.05f), 0.0001f)
        assertEquals(4f, PlaybackSpeedPolicy.clamp(8f), 0.0001f)
        assertEquals(1.23f, PlaybackSpeedPolicy.clamp(1.234f), 0.0001f)
    }

    @Test
    fun fine_step_moves_by_five_hundredths_and_clamps() {
        assertEquals(1.05f, PlaybackSpeedPolicy.stepUp(1f), 0.0001f)
        assertEquals(0.95f, PlaybackSpeedPolicy.stepDown(1f), 0.0001f)
        assertEquals(4f, PlaybackSpeedPolicy.stepUp(4f), 0.0001f)
        assertEquals(0.25f, PlaybackSpeedPolicy.stepDown(0.25f), 0.0001f)
    }

    @Test
    fun snapToFineStep_rounds_to_nearest_five_hundredths_within_range() {
        assertEquals(1.25f, PlaybackSpeedPolicy.snapToFineStep(1.23f), 0.0001f)
        assertEquals(1.25f, PlaybackSpeedPolicy.snapToFineStep(1.27f), 0.0001f)
        assertEquals(1.05f, PlaybackSpeedPolicy.snapToFineStep(1.049f), 0.0001f)
        assertEquals(0.25f, PlaybackSpeedPolicy.snapToFineStep(0.01f), 0.0001f)
        assertEquals(4f, PlaybackSpeedPolicy.snapToFineStep(4.4f), 0.0001f)
        assertEquals(1f, PlaybackSpeedPolicy.snapToFineStep(Float.NaN), 0.0001f)
    }

    @Test
    fun quickPresets_cover_requested_common_speeds() {
        assertEquals(listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 3f), PlaybackSpeedPolicy.QUICK_PRESETS)
    }

    @Test
    fun rulerMajorSpeeds_are_half_step_labels_from_half_to_four() {
        assertEquals(listOf(0.5f, 1f, 1.5f, 2f, 2.5f, 3f, 3.5f, 4f), PlaybackSpeedPolicy.RULER_MAJOR_SPEEDS)
        assertTrue(PlaybackSpeedPolicy.RULER_MAJOR_SPEEDS.all { it in PlaybackSpeedPolicy.MIN_SPEED..PlaybackSpeedPolicy.MAX_SPEED })
    }

    @Test
    fun rulerMinorTickStep_is_quarter_thinned_with_pitch_at_least_eight_dp() {
        assertEquals(0.25f, PlaybackSpeedPolicy.RULER_MINOR_TICK_STEP, 0.0001f)
        val span = PlaybackSpeedPolicy.MAX_SPEED - PlaybackSpeedPolicy.MIN_SPEED
        val usableWidthDp = 360f - 24f * 2f
        val pitchDp = PlaybackSpeedPolicy.RULER_MINOR_TICK_STEP / span * usableWidthDp
        assertEquals(20.8f, pitchDp, 0.05f)
        assertTrue("次刻度 pitch 必须 ≥8dp：$pitchDp", pitchDp >= 8f)
        val minorTickIntervals = (span / PlaybackSpeedPolicy.RULER_MINOR_TICK_STEP).roundToInt()
        assertEquals(15, minorTickIntervals)
        val tickValues = (0..minorTickIntervals).map { PlaybackSpeedPolicy.MIN_SPEED + it * PlaybackSpeedPolicy.RULER_MINOR_TICK_STEP }
        PlaybackSpeedPolicy.RULER_MAJOR_SPEEDS.forEach { major ->
            assertTrue(
                "主刻度 $major 必须落在 0.25× 刻度网格上",
                tickValues.any { kotlin.math.abs(it - major) < 0.0001f },
            )
        }
        tickValues.forEach { tick ->
            assertEquals("刻度 $tick 必须落在 0.05× 吸附档位", 0f, tick * 20f - (tick * 20f).roundToInt(), 0.001f)
        }
        assertEquals(
            "每 0.5× 主刻度区间仅 1 根次刻度",
            8,
            tickValues.count { tick ->
                PlaybackSpeedPolicy.RULER_MAJOR_SPEEDS.none { kotlin.math.abs(it - tick) < 0.0001f }
            },
        )
        // 吸附精度保持 0.05×：任意 0.05 档位仍可达。
        assertEquals(0.30f, PlaybackSpeedPolicy.snapToFineStep(0.30f), 0.0001f)
        assertEquals(0.95f, PlaybackSpeedPolicy.snapToFineStep(0.95f), 0.0001f)
        assertEquals(3.65f, PlaybackSpeedPolicy.snapToFineStep(3.65f), 0.0001f)
    }

    @Test
    fun formatDisplay_uses_multiplication_sign_with_one_or_two_decimals() {
        assertEquals("1.0×", PlaybackSpeedPolicy.formatDisplay(1f))
        assertEquals("2.0×", PlaybackSpeedPolicy.formatDisplay(2f))
        assertEquals("0.5×", PlaybackSpeedPolicy.formatDisplay(0.5f))
        assertEquals("0.75×", PlaybackSpeedPolicy.formatDisplay(0.75f))
        assertEquals("1.25×", PlaybackSpeedPolicy.formatDisplay(1.25f))
        assertEquals("1.05×", PlaybackSpeedPolicy.formatDisplay(1.05f))
        assertEquals("4.0×", PlaybackSpeedPolicy.formatDisplay(8f))
    }

    @Test
    fun presets_are_sorted_within_range_and_include_key_speeds() {
        val presets = PlaybackSpeedPolicy.PRESET_SPEEDS
        assertEquals(presets.sorted(), presets)
        assertTrue(1f in presets)
        assertTrue(2f in presets)
        assertTrue(4f in presets)
        assertTrue(presets.all { it in PlaybackSpeedPolicy.MIN_SPEED..PlaybackSpeedPolicy.MAX_SPEED })
    }

    @Test
    fun long_press_temporarily_uses_hold_speed_and_restores_base_speed() {
        assertEquals(2f, PlaybackSpeedPolicy.effectiveSpeed(1.5f, isLongPressHolding = true), 0.0001f)
        assertEquals(1.5f, PlaybackSpeedPolicy.effectiveSpeed(1.5f, isLongPressHolding = false), 0.0001f)
        assertEquals(2f, PlaybackSpeedPolicy.effectiveSpeed(2f, isLongPressHolding = true), 0.0001f)
    }

    @Test
    fun playbackParameters_keeps_pitch_or_follows_speed() {
        val kept = PlaybackSpeedPolicy.playbackParameters(1.5f, preservePitch = true)
        assertEquals(1.5f, kept.speed, 0.0001f)
        assertEquals(1f, kept.pitch, 0.0001f)
        val following = PlaybackSpeedPolicy.playbackParameters(1.5f, preservePitch = false)
        assertEquals(1.5f, following.speed, 0.0001f)
        assertEquals(1.5f, following.pitch, 0.0001f)
        val clamped = PlaybackSpeedPolicy.playbackParameters(8f, preservePitch = false)
        assertEquals(4f, clamped.speed, 0.0001f)
        assertEquals(4f, clamped.pitch, 0.0001f)
    }

    @Test
    fun format_trims_trailing_zeros() {
        assertEquals("1x", PlaybackSpeedPolicy.format(1f))
        assertEquals("0.75x", PlaybackSpeedPolicy.format(0.75f))
        assertEquals("2.5x", PlaybackSpeedPolicy.format(2.5f))
        assertEquals("1.05x", PlaybackSpeedPolicy.format(1.05f))
    }

    @Test
    fun snapToPreset_pulls_nearby_values_to_presets_and_rounds_others() {
        assertEquals(1f, PlaybackSpeedPolicy.snapToPreset(1.015f), 0.0001f)
        assertEquals(1.25f, PlaybackSpeedPolicy.snapToPreset(1.235f), 0.0001f)
        assertEquals(1.12f, PlaybackSpeedPolicy.snapToPreset(1.12f), 0.0001f)
        assertEquals(4f, PlaybackSpeedPolicy.snapToPreset(3.99f), 0.0001f)
        assertEquals(1f, PlaybackSpeedPolicy.snapToPreset(Float.NaN), 0.0001f)
    }
}
