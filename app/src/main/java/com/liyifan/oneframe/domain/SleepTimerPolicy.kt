/*
[INPUT]: 不依赖任何模块，仅使用 Kotlin 标准库与 kotlin.math.ceil
[OUTPUT]: 导出 SleepTimerOption（含 CUSTOM）、SleepTimerState（含 customMinutes）、SleepTimerPolicy（自定义分钟夹取、startCustom、定时截止时间、剩余时间、到期判断与倒计时格式化、刻度尺范围 0–120 分钟、主刻度分钟 0/15/30/45/60/90/120、强震整档 5 的倍数与状态到刻度分钟映射 rulerMinutesFor）
[POS]: domain 层的定时停止规则。PlayerScreen 用 elapsedRealtime 截止时间驱动倒计时与到期自动暂停，END_OF_CURRENT 在播完时触发，CUSTOM 由自定义分钟数计算截止时间。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

import kotlin.math.ceil

enum class SleepTimerOption(val durationMinutes: Int?) {
    FIFTEEN(15),
    THIRTY(30),
    FORTY_FIVE(45),
    SIXTY(60),
    END_OF_CURRENT(null),
    CUSTOM(null),
}

data class SleepTimerState(
    val option: SleepTimerOption? = null,
    val deadlineElapsedRealtimeMs: Long? = null,
    val customMinutes: Int? = null,
) {
    val isActive: Boolean get() = option != null
}

private const val RULER_MAJOR_MINUTE_0: Int = 0
private const val RULER_MAJOR_MINUTE_15: Int = 15
private const val RULER_MAJOR_MINUTE_30: Int = 30
private const val RULER_MAJOR_MINUTE_45: Int = 45
private const val RULER_MAJOR_MINUTE_60: Int = 60
private const val RULER_MAJOR_MINUTE_90: Int = 90

object SleepTimerPolicy {
    const val FADE_DURATION_MS: Long = 3_000L
    const val FADE_STEPS: Int = 15
    const val FADE_STEP_INTERVAL_MS: Long = FADE_DURATION_MS / FADE_STEPS
    const val CUSTOM_MIN_MINUTES: Int = 1
    const val CUSTOM_MAX_MINUTES: Int = 180
    const val CUSTOM_DEFAULT_MINUTES: Int = 30
    const val RULER_MAX_MINUTES: Int = 120
    const val RULER_STRONG_STEP_MINUTES: Int = 5
    val RULER_MAJOR_MINUTES: List<Int> = listOf(
        RULER_MAJOR_MINUTE_0,
        RULER_MAJOR_MINUTE_15,
        RULER_MAJOR_MINUTE_30,
        RULER_MAJOR_MINUTE_45,
        RULER_MAJOR_MINUTE_60,
        RULER_MAJOR_MINUTE_90,
        RULER_MAX_MINUTES,
    )
    val RULER_STRONG_MINUTES: List<Int> = (0..RULER_MAX_MINUTES step RULER_STRONG_STEP_MINUTES).toList()

    fun clampCustomMinutes(minutes: Int): Int = minutes.coerceIn(CUSTOM_MIN_MINUTES, CUSTOM_MAX_MINUTES)

    /** 将定时状态映射为刻度尺分钟值：定时状态按已设分钟数，播完当前与未开启返回 0。 */
    fun rulerMinutesFor(option: SleepTimerOption?, customMinutes: Int?): Int {
        val minutes = when (option) {
            SleepTimerOption.CUSTOM -> customMinutes ?: 0
            SleepTimerOption.FIFTEEN,
            SleepTimerOption.THIRTY,
            SleepTimerOption.FORTY_FIVE,
            SleepTimerOption.SIXTY,
            -> option.durationMinutes ?: 0
            SleepTimerOption.END_OF_CURRENT,
            null,
            -> 0
        }
        return minutes.coerceIn(0, RULER_MAX_MINUTES)
    }

    /** 渐弱进度因子：0ms 为 1f，随耗时线性降到 0f，超出与负值分别夹取到 0f 与 1f。 */
    fun fadeVolumeFactor(elapsedInFadeMs: Long): Float {
        if (elapsedInFadeMs <= 0L) return 1f
        if (elapsedInFadeMs >= FADE_DURATION_MS) return 0f
        return 1f - elapsedInFadeMs.toFloat() / FADE_DURATION_MS.toFloat()
    }

    fun shouldPauseAfterFade(elapsedInFadeMs: Long): Boolean = elapsedInFadeMs >= FADE_DURATION_MS

    fun start(option: SleepTimerOption, nowElapsedRealtimeMs: Long): SleepTimerState {
        val durationMinutes = option.durationMinutes
        return SleepTimerState(
            option = option,
            deadlineElapsedRealtimeMs = durationMinutes?.let { nowElapsedRealtimeMs + it * 60_000L },
        )
    }

    fun startCustom(minutes: Int, nowElapsedRealtimeMs: Long): SleepTimerState {
        val clamped = clampCustomMinutes(minutes)
        return SleepTimerState(
            option = SleepTimerOption.CUSTOM,
            deadlineElapsedRealtimeMs = nowElapsedRealtimeMs + clamped * 60_000L,
            customMinutes = clamped,
        )
    }

    fun remainingMs(state: SleepTimerState, nowElapsedRealtimeMs: Long): Long? {
        val deadline = state.deadlineElapsedRealtimeMs ?: return null
        return (deadline - nowElapsedRealtimeMs).coerceAtLeast(0L)
    }

    fun isExpired(state: SleepTimerState, nowElapsedRealtimeMs: Long): Boolean {
        val deadline = state.deadlineElapsedRealtimeMs ?: return false
        return nowElapsedRealtimeMs >= deadline
    }

    fun isEndOfCurrent(state: SleepTimerState): Boolean = state.option == SleepTimerOption.END_OF_CURRENT

    fun formatRemaining(remainingMs: Long): String {
        val totalSeconds = ceil(remainingMs.coerceAtLeast(0L) / 1_000.0).toLong()
        val hours = totalSeconds / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%02d:%02d".format(minutes, seconds)
        }
    }
}
