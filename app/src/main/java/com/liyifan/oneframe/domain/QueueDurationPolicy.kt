/*
[INPUT]: 不依赖任何外部模块，仅使用 Kotlin 标准库
[OUTPUT]: 导出 QueueDurationSummary（totalKnownMs、knownCount、unknownCount 及 itemCount/hasItems/totalSeconds/showsHours/hours/minutes/seconds 派生展示值）与 QueueDurationPolicy.summarize（按条目时长列表汇总已知总时长与未知数量，覆盖全部传入条目而非仅可见项）
[POS]: domain 层的播放队列总时长汇总纯规则。QueueSheetContent 对当前队列全部条目的 durationMs 调用 summarize，再经界面资源模板格式化「总时长 X 小时 Y 分 / 总时长 Y 分 Z 秒」与「另有 N 项时长未知」标注；空队列与无未知项由 hasItems/unknownCount 判定隐藏。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

/** 播放队列时长汇总：已知时长条目求和并记录未知时长条目数量。 */
data class QueueDurationSummary(
    val totalKnownMs: Long,
    val knownCount: Int,
    val unknownCount: Int,
) {
    val itemCount: Int get() = knownCount + unknownCount

    val hasItems: Boolean get() = itemCount > 0

    val totalSeconds: Long get() = totalKnownMs.coerceAtLeast(0L) / MILLIS_PER_SECOND

    val showsHours: Boolean get() = totalSeconds >= SECONDS_PER_HOUR

    val hours: Int get() = (totalSeconds / SECONDS_PER_HOUR).toInt()

    val minutes: Int
        get() = if (showsHours) {
            ((totalSeconds % SECONDS_PER_HOUR) / SECONDS_PER_MINUTE).toInt()
        } else {
            (totalSeconds / SECONDS_PER_MINUTE).toInt()
        }

    val seconds: Int get() = (totalSeconds % SECONDS_PER_MINUTE).toInt()

    companion object {
        private const val MILLIS_PER_SECOND = 1_000L
        private const val SECONDS_PER_MINUTE = 60L
        private const val SECONDS_PER_HOUR = 3_600L
    }
}

object QueueDurationPolicy {
    /** 汇总队列全部条目的时长：正时长计入总和，非正时长（0 或负值）视为未知并计数。 */
    fun summarize(durationsMs: Iterable<Long>): QueueDurationSummary {
        var totalKnownMs = 0L
        var knownCount = 0
        var unknownCount = 0
        for (durationMs in durationsMs) {
            if (durationMs > 0L) {
                totalKnownMs = saturatedAdd(totalKnownMs, durationMs)
                knownCount += 1
            } else {
                unknownCount += 1
            }
        }
        return QueueDurationSummary(
            totalKnownMs = totalKnownMs,
            knownCount = knownCount,
            unknownCount = unknownCount,
        )
    }

    private fun saturatedAdd(current: Long, addend: Long): Long = if (Long.MAX_VALUE - current < addend) Long.MAX_VALUE else current + addend
}
