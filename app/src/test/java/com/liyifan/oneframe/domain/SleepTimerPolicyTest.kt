/*
[INPUT]: 依赖 JUnit 4；依赖主源码 domain.SleepTimerPolicy、SleepTimerOption、SleepTimerState
[OUTPUT]: 导出 SleepTimerPolicyTest（定时停止截止时间、到期判断、倒计时格式化、播完当前停止、自定义分钟规则与刻度尺 0–120 分钟/主刻度/强震整档/状态映射测试）
[POS]: domain 层定时停止规则的单元测试。锁定定时选项、自定义分钟夹取与截止时间、剩余时间不为负与显示格式。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepTimerPolicyTest {
    @Test
    fun start_timed_option_sets_deadline() {
        val state = SleepTimerPolicy.start(SleepTimerOption.THIRTY, nowElapsedRealtimeMs = 1_000L)
        assertEquals(SleepTimerOption.THIRTY, state.option)
        assertEquals(1_000L + 30 * 60_000L, state.deadlineElapsedRealtimeMs)
    }

    @Test
    fun start_end_of_current_has_no_deadline() {
        val state = SleepTimerPolicy.start(SleepTimerOption.END_OF_CURRENT, nowElapsedRealtimeMs = 1_000L)
        assertNull(state.deadlineElapsedRealtimeMs)
        assertTrue(SleepTimerPolicy.isEndOfCurrent(state))
        assertFalse(SleepTimerPolicy.isExpired(state, nowElapsedRealtimeMs = 999_999_999L))
    }

    @Test
    fun remaining_never_negative_and_expires_at_deadline() {
        val state = SleepTimerPolicy.start(SleepTimerOption.FIFTEEN, nowElapsedRealtimeMs = 0L)
        assertEquals(15 * 60_000L, SleepTimerPolicy.remainingMs(state, 0L))
        assertEquals(0L, SleepTimerPolicy.remainingMs(state, 15 * 60_000L + 5_000L))
        assertFalse(SleepTimerPolicy.isExpired(state, 15 * 60_000L - 1L))
        assertTrue(SleepTimerPolicy.isExpired(state, 15 * 60_000L))
        assertNull(SleepTimerPolicy.remainingMs(SleepTimerState(), 0L))
    }

    @Test
    fun format_remaining_uses_minutes_and_hours_with_ceiling_seconds() {
        assertEquals("15:00", SleepTimerPolicy.formatRemaining(15 * 60_000L))
        assertEquals("14:59", SleepTimerPolicy.formatRemaining(14 * 60_000L + 59_000L))
        assertEquals("00:01", SleepTimerPolicy.formatRemaining(200L))
        assertEquals("00:00", SleepTimerPolicy.formatRemaining(0L))
        assertEquals("1:00:00", SleepTimerPolicy.formatRemaining(60 * 60_000L))
        assertEquals("1:05:09", SleepTimerPolicy.formatRemaining(65 * 60_000L + 8_500L))
    }

    @Test
    fun fade_volume_factor_linear_from_one_to_zero() {
        assertEquals(1f, SleepTimerPolicy.fadeVolumeFactor(0L), 0f)
        assertEquals(0.5f, SleepTimerPolicy.fadeVolumeFactor(SleepTimerPolicy.FADE_DURATION_MS / 2L), 0f)
        assertEquals(0.25f, SleepTimerPolicy.fadeVolumeFactor(SleepTimerPolicy.FADE_DURATION_MS * 3L / 4L), 0f)
        assertEquals(0f, SleepTimerPolicy.fadeVolumeFactor(SleepTimerPolicy.FADE_DURATION_MS), 0f)
    }

    @Test
    fun fade_volume_factor_clamps_negative_and_overflow() {
        assertEquals(1f, SleepTimerPolicy.fadeVolumeFactor(-500L), 0f)
        assertEquals(0f, SleepTimerPolicy.fadeVolumeFactor(SleepTimerPolicy.FADE_DURATION_MS + 1L), 0f)
        assertEquals(0f, SleepTimerPolicy.fadeVolumeFactor(SleepTimerPolicy.FADE_DURATION_MS * 10L), 0f)
    }

    @Test
    fun fade_volume_factor_is_monotonic_and_bounded() {
        var previous = 2f
        for (step in 0..SleepTimerPolicy.FADE_STEPS) {
            val elapsed = step * SleepTimerPolicy.FADE_STEP_INTERVAL_MS
            val factor = SleepTimerPolicy.fadeVolumeFactor(elapsed)
            assertTrue(factor in 0f..1f)
            assertTrue(factor <= previous)
            previous = factor
        }
    }

    @Test
    fun should_pause_after_fade_only_at_or_after_duration() {
        assertFalse(SleepTimerPolicy.shouldPauseAfterFade(-1L))
        assertFalse(SleepTimerPolicy.shouldPauseAfterFade(0L))
        assertFalse(SleepTimerPolicy.shouldPauseAfterFade(SleepTimerPolicy.FADE_DURATION_MS - 1L))
        assertTrue(SleepTimerPolicy.shouldPauseAfterFade(SleepTimerPolicy.FADE_DURATION_MS))
        assertTrue(SleepTimerPolicy.shouldPauseAfterFade(SleepTimerPolicy.FADE_DURATION_MS + 500L))
    }

    @Test
    fun clamp_custom_minutes_enforces_range() {
        assertEquals(1, SleepTimerPolicy.clampCustomMinutes(1))
        assertEquals(180, SleepTimerPolicy.clampCustomMinutes(180))
        assertEquals(45, SleepTimerPolicy.clampCustomMinutes(45))
        assertEquals(1, SleepTimerPolicy.clampCustomMinutes(0))
        assertEquals(1, SleepTimerPolicy.clampCustomMinutes(-10))
        assertEquals(1, SleepTimerPolicy.clampCustomMinutes(Int.MIN_VALUE))
        assertEquals(180, SleepTimerPolicy.clampCustomMinutes(181))
        assertEquals(180, SleepTimerPolicy.clampCustomMinutes(Int.MAX_VALUE))
        assertEquals(1, SleepTimerPolicy.CUSTOM_MIN_MINUTES)
        assertEquals(180, SleepTimerPolicy.CUSTOM_MAX_MINUTES)
        assertEquals(30, SleepTimerPolicy.CUSTOM_DEFAULT_MINUTES)
    }

    @Test
    fun start_custom_sets_option_deadline_and_clamped_minutes() {
        val state = SleepTimerPolicy.startCustom(45, nowElapsedRealtimeMs = 1_000L)
        assertEquals(SleepTimerOption.CUSTOM, state.option)
        assertEquals(45, state.customMinutes)
        assertEquals(1_000L + 45 * 60_000L, state.deadlineElapsedRealtimeMs)
        assertTrue(state.isActive)

        val low = SleepTimerPolicy.startCustom(0, nowElapsedRealtimeMs = 2_000L)
        assertEquals(1, low.customMinutes)
        assertEquals(2_000L + 60_000L, low.deadlineElapsedRealtimeMs)

        val high = SleepTimerPolicy.startCustom(999, nowElapsedRealtimeMs = 0L)
        assertEquals(180, high.customMinutes)
        assertEquals(180 * 60_000L, high.deadlineElapsedRealtimeMs)
    }

    @Test
    fun custom_is_not_end_of_current_and_uses_deadline_like_timed_options() {
        assertNull(SleepTimerOption.CUSTOM.durationMinutes)
        val state = SleepTimerPolicy.startCustom(12, nowElapsedRealtimeMs = 0L)
        assertFalse(SleepTimerPolicy.isEndOfCurrent(state))
        assertFalse(SleepTimerPolicy.isEndOfCurrent(SleepTimerState(option = SleepTimerOption.CUSTOM)))
        assertEquals(12 * 60_000L, SleepTimerPolicy.remainingMs(state, 0L))
        assertEquals(0L, SleepTimerPolicy.remainingMs(state, 12 * 60_000L + 1L))
        assertFalse(SleepTimerPolicy.isExpired(state, 12 * 60_000L - 1L))
        assertTrue(SleepTimerPolicy.isExpired(state, 12 * 60_000L))
        assertEquals("12:00", SleepTimerPolicy.formatRemaining(12 * 60_000L))
    }

    @Test
    fun ruler_range_major_ticks_and_strong_steps_match_spec() {
        assertEquals(120, SleepTimerPolicy.RULER_MAX_MINUTES)
        assertEquals(5, SleepTimerPolicy.RULER_STRONG_STEP_MINUTES)
        assertEquals(listOf(0, 15, 30, 45, 60, 90, 120), SleepTimerPolicy.RULER_MAJOR_MINUTES)
        assertEquals((0..120 step 5).toList(), SleepTimerPolicy.RULER_STRONG_MINUTES)
        assertEquals(0, SleepTimerPolicy.rulerMinutesFor(SleepTimerOption.CUSTOM, -3))
        assertEquals(120, SleepTimerPolicy.rulerMinutesFor(SleepTimerOption.CUSTOM, 121))
        assertEquals(1, SleepTimerPolicy.rulerMinutesFor(SleepTimerOption.CUSTOM, 1))
        assertEquals(119, SleepTimerPolicy.rulerMinutesFor(SleepTimerOption.CUSTOM, 119))
    }

    @Test
    fun ruler_minutes_mapping_covers_every_timer_option() {
        assertEquals(0, SleepTimerPolicy.rulerMinutesFor(null, null))
        assertEquals(0, SleepTimerPolicy.rulerMinutesFor(SleepTimerOption.END_OF_CURRENT, 30))
        assertEquals(15, SleepTimerPolicy.rulerMinutesFor(SleepTimerOption.FIFTEEN, null))
        assertEquals(30, SleepTimerPolicy.rulerMinutesFor(SleepTimerOption.THIRTY, null))
        assertEquals(45, SleepTimerPolicy.rulerMinutesFor(SleepTimerOption.FORTY_FIVE, null))
        assertEquals(60, SleepTimerPolicy.rulerMinutesFor(SleepTimerOption.SIXTY, null))
        assertEquals(73, SleepTimerPolicy.rulerMinutesFor(SleepTimerOption.CUSTOM, 73))
        assertEquals(0, SleepTimerPolicy.rulerMinutesFor(SleepTimerOption.CUSTOM, null))
        assertEquals(120, SleepTimerPolicy.rulerMinutesFor(SleepTimerOption.CUSTOM, 180))
    }

    @Test
    fun fade_timing_constants_are_consistent() {
        assertEquals(3_000L, SleepTimerPolicy.FADE_DURATION_MS)
        assertTrue(SleepTimerPolicy.FADE_STEPS > 0)
        assertEquals(0L, SleepTimerPolicy.FADE_DURATION_MS % SleepTimerPolicy.FADE_STEPS)
        assertEquals(
            SleepTimerPolicy.FADE_DURATION_MS / SleepTimerPolicy.FADE_STEPS,
            SleepTimerPolicy.FADE_STEP_INTERVAL_MS,
        )
        assertEquals(
            1f,
            SleepTimerPolicy.fadeVolumeFactor(SleepTimerPolicy.FADE_DURATION_MS / 2L) +
                SleepTimerPolicy.fadeVolumeFactor(SleepTimerPolicy.FADE_DURATION_MS / 2L),
            0.0001f,
        )
    }
}
