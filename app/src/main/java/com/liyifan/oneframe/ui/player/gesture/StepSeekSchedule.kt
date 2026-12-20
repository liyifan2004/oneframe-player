/*
[INPUT]: 依赖同包 PlayerGestureTuning.STEP_SEEK_INTERVALS_MS
[OUTPUT]: 导出 StepSeekSchedule（firstDueDelayMs、intervalAfterTick）
[POS]: ui/player/gesture 的逐秒位移节奏表读取器。首段 0.5s 后按 0.3/0.2/0.15/0.12/0.10s 加速并封顶，供定时器在每次移动后取下一间隔。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player.gesture

internal object StepSeekSchedule {
    /** 第二次按下到第一次移动的延迟毫秒数。 */
    fun firstDueDelayMs(): Long = PlayerGestureTuning.STEP_SEEK_INTERVALS_MS[0]

    /** 已完成 tickCount 次移动后到下一次移动的间隔毫秒数，超出序列后固定为封顶值。 */
    fun intervalAfterTick(tickCount: Int): Long {
        val intervals = PlayerGestureTuning.STEP_SEEK_INTERVALS_MS
        val index = tickCount.coerceIn(0, intervals.lastIndex)
        return intervals[index]
    }
}
