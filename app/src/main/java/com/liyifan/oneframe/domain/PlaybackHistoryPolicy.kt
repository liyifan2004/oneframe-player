/*
[INPUT]: 依赖同包 PlaybackSessionRecord 与 WatchedRange
[OUTPUT]: 导出 PlaybackHistoryPolicy（isEntryAvailableForMedia、unionRanges、unionCoverageMs、coveragePercent、isCompleted、qualifiesForCompletion、sessionsToTrim）
[POS]: domain 层的播放记录详情纯规则。按区间并集精确计算累计覆盖率，90% 覆盖率或任一播完会话成立媒体级已看完；每媒体保留最近 50 次会话且不早于 365 天；入口仅对正媒体 id 可用。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

object PlaybackHistoryPolicy {
    /** 累计覆盖率到达此百分比即视为媒体已看完。 */
    const val COVERAGE_COMPLETION_PERCENT: Int = 90

    /** 每媒体最多保留的最近会话数。 */
    const val MAX_SESSIONS_PER_MEDIA: Int = 50

    /** 会话保留时间窗：365 天。 */
    const val SESSION_RETENTION_MS: Long = 365L * 24L * 60L * 60L * 1000L

    private const val PERCENT_DENOMINATOR: Long = 100L

    /** 详情页入口仅对内部正 mediaId 展示；外部媒体与非法 id 不提供。 */
    fun isEntryAvailableForMedia(mediaId: Long): Boolean = mediaId > 0L

    /** 精确区间并集：只合并重叠或首尾相接的区间，不合并区间之间的空隙。 */
    fun unionRanges(ranges: List<WatchedRange>): List<WatchedRange> {
        val valid = ranges.filter { it.endMs > it.startMs }.sortedBy { it.startMs }
        if (valid.isEmpty()) return emptyList()
        val merged = mutableListOf<WatchedRange>()
        var current = valid.first()
        for (index in 1 until valid.size) {
            val next = valid[index]
            if (next.startMs <= current.endMs) {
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

    /** 单次会话的区间并集覆盖时长，夹取到 [0, durationMs]。 */
    fun rangeUnionCoverageMs(ranges: List<WatchedRange>, durationMs: Long): Long {
        if (durationMs <= 0L) return 0L
        val clamped = ranges.mapNotNull { range ->
            val start = range.startMs.coerceAtLeast(0L)
            val end = range.endMs.coerceAtMost(durationMs)
            if (end > start) WatchedRange(start, end) else null
        }
        return unionRanges(clamped).sumOf { range -> range.durationMs }.coerceAtMost(durationMs)
    }

    /** 多个会话跨区间并集的累计覆盖时长，夹取到 [0, durationMs]。 */
    fun unionCoverageMs(sessions: List<PlaybackSessionRecord>, durationMs: Long): Long {
        if (durationMs <= 0L) return 0L
        return rangeUnionCoverageMs(sessions.flatMap { session -> session.ranges }, durationMs)
    }

    /** 累计覆盖率百分比（向下取整 0..100），时长未知返回 0。 */
    fun coveragePercent(sessions: List<PlaybackSessionRecord>, durationMs: Long): Int {
        if (durationMs <= 0L) return 0
        val coveredMs = unionCoverageMs(sessions, durationMs)
        return (coveredMs * PERCENT_DENOMINATOR / durationMs).toInt().coerceIn(0, PERCENT_DENOMINATOR.toInt())
    }

    /** 会话记录是否达到已看完门槛：存在任一播完会话或累计覆盖率 ≥90%。 */
    fun qualifiesForCompletion(sessions: List<PlaybackSessionRecord>, durationMs: Long): Boolean {
        if (sessions.any { session -> session.completed }) return true
        if (durationMs <= 0L) return false
        val coveredMs = unionCoverageMs(sessions, durationMs)
        return coveredMs * PERCENT_DENOMINATOR >= durationMs * COVERAGE_COMPLETION_PERCENT
    }

    /** 媒体级已看完：持久标记成立或会话记录满足条件，成立后不因重播或覆盖降低而取消。 */
    fun isCompleted(
        persistedCompleted: Boolean,
        sessions: List<PlaybackSessionRecord>,
        durationMs: Long,
    ): Boolean = persistedCompleted || qualifiesForCompletion(sessions, durationMs)

    /**
     * 保留策略裁剪：按 endedAt 倒序保留最近 maxSessions 次会话，
     * 并删除 endedAt 早于 nowMs - retentionMs 的会话；任一条先触发即删除，返回待删除的会话 id。
     */
    fun sessionsToTrim(
        sessions: List<PlaybackSessionRecord>,
        nowMs: Long,
        maxSessions: Int = MAX_SESSIONS_PER_MEDIA,
        retentionMs: Long = SESSION_RETENTION_MS,
    ): List<Long> {
        if (sessions.isEmpty()) return emptyList()
        val ordered = sessions.sortedWith(
            compareByDescending<PlaybackSessionRecord> { session -> session.endedAt }
                .thenByDescending { session -> session.id },
        )
        val cutoffMs = nowMs - retentionMs
        return ordered.mapIndexedNotNull { index, session ->
            val beyondCount = index >= maxSessions.coerceAtLeast(0)
            val expired = session.endedAt < cutoffMs
            if (beyondCount || expired) session.id else null
        }
    }
}
