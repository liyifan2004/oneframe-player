/*
[INPUT]: 不依赖 Android 或 Compose，仅 Kotlin 标准库
[OUTPUT]: 导出 PlaybackSessionSource、WatchedRange、PlaybackSessionRecord、PlaybackSessionStore 与 PlaybackSessionPolicy（mergeRanges、shouldMergeSession、completionTailThresholdMs、isSessionCompleted）
[POS]: domain 层的播放会话纯规则与存储边界。PlaybackSessionRecorder 经本规则合并观看区间、判定会话并入与播完；RoomPlaybackSessionStore 实现 PlaybackSessionStore。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

import kotlin.math.abs

/** 播放会话来源：手动播放、自动续播、队列连播。 */
enum class PlaybackSessionSource {
    MANUAL,
    AUTO_RESUME,
    QUEUE_NEXT,
}

/** 实际连续播放覆盖的时间段，半开区间 [startMs, endMs)。 */
data class WatchedRange(
    val startMs: Long,
    val endMs: Long,
) {
    val durationMs: Long
        get() = endMs - startMs
}

/** 一次播放会话的完整记录，ranges 按起点升序且相邻间隔超过合并阈值。 */
data class PlaybackSessionRecord(
    val id: Long,
    val mediaId: Long,
    val startedAt: Long,
    val endedAt: Long,
    val lastPositionMs: Long,
    val completed: Boolean,
    val source: PlaybackSessionSource,
    val ranges: List<WatchedRange>,
)

/** 播放会话持久化边界，供 PlaybackSessionRecorder 与测试替身使用。 */
interface PlaybackSessionStore {
    suspend fun latestSession(mediaId: Long): PlaybackSessionRecord?

    suspend fun sessionsForMedia(mediaId: Long): List<PlaybackSessionRecord>

    suspend fun createSession(session: PlaybackSessionRecord): Long

    suspend fun saveSession(session: PlaybackSessionRecord)

    suspend fun deleteSessionsForMedia(mediaId: Long)
}

object PlaybackSessionPolicy {
    /** 播放期间记录观看区间的节流间隔。 */
    const val RANGE_RECORD_INTERVAL_MS = 2_000L

    /** 相邻区间间隔不超过此值即视为连续并自动合并。 */
    const val ADJACENT_RANGE_MERGE_GAP_MS = 2_000L

    /** 新会话首个区间起点与上一会话末尾位置相差不超过此值视为内容连续。 */
    const val SESSION_MERGE_POSITION_TOLERANCE_MS = 10_000L

    /** 距上一会话结束不超过此值才允许并入。 */
    const val SESSION_MERGE_TIME_WINDOW_MS = 30 * 60 * 1000L

    /** 距结尾 3% 以内视为到达结尾。 */
    const val COMPLETION_TAIL_PERCENT = 3L

    /** 距结尾 10 秒以内视为到达结尾。 */
    const val COMPLETION_TAIL_MIN_MS = 10_000L

    /** 到达结尾的那段区间至少实际播放 5 秒才算播完。 */
    const val COMPLETION_MIN_WATCHED_MS = 5_000L

    private const val PERCENT_DENOMINATOR = 100L

    /** 合并区间：丢弃空区间，按起点排序并合并重叠或间隔 ≤2 秒的相邻区间。 */
    fun mergeRanges(ranges: List<WatchedRange>): List<WatchedRange> {
        val valid = ranges.filter { it.endMs > it.startMs }.sortedBy { it.startMs }
        if (valid.isEmpty()) return emptyList()
        val merged = mutableListOf<WatchedRange>()
        var current = valid.first()
        for (index in 1 until valid.size) {
            val next = valid[index]
            if (next.startMs <= current.endMs + ADJACENT_RANGE_MERGE_GAP_MS) {
                current = WatchedRange(
                    startMs = current.startMs,
                    endMs = maxOf(current.endMs, next.endMs),
                )
            } else {
                merged += current
                current = next
            }
        }
        merged += current
        return merged
    }

    /** 判定新播放是否并入上一会话：首个区间起点与末尾位置相差 ≤10 秒且距上一会话结束 ≤30 分钟。 */
    fun shouldMergeSession(
        newFirstRangeStartMs: Long,
        newPlaybackStartedAtMs: Long,
        previousLastPositionMs: Long,
        previousEndedAtMs: Long,
    ): Boolean {
        val positionGap = abs(newFirstRangeStartMs - previousLastPositionMs)
        val timeGap = abs(newPlaybackStartedAtMs - previousEndedAtMs)
        return positionGap <= SESSION_MERGE_POSITION_TOLERANCE_MS &&
            timeGap <= SESSION_MERGE_TIME_WINDOW_MS
    }

    /** 距结尾阈值：3% 与 10 秒取较大者（满足任一即视为到达结尾区域）。 */
    fun completionTailThresholdMs(durationMs: Long): Long {
        if (durationMs <= 0L) return 0L
        return maxOf(
            COMPLETION_TAIL_MIN_MS,
            durationMs * COMPLETION_TAIL_PERCENT / PERCENT_DENOMINATOR,
        )
    }

    /**
     * 会话级播完判定：存在一段实际播放 ≥5 秒的区间落在距结尾阈值内。
     * 拖到结尾只播 1 秒时该段不足 5 秒，不算播完。
     */
    fun isSessionCompleted(durationMs: Long, ranges: List<WatchedRange>): Boolean {
        if (durationMs <= 0L) return false
        val tailStartMs = durationMs - completionTailThresholdMs(durationMs)
        return ranges.any { range ->
            range.durationMs >= COMPLETION_MIN_WATCHED_MS && range.endMs >= tailStartMs
        }
    }
}
