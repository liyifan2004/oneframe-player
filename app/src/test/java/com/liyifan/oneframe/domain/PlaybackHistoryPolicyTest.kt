/*
[INPUT]: 依赖 JUnit 4 与主源码 domain（PlaybackHistoryPolicy、PlaybackSessionRecord、PlaybackSessionSource、WatchedRange）
[OUTPUT]: 导出 PlaybackHistoryPolicyTest（区间并集精确覆盖、90% 覆盖率与播完会话已看完判定、持久保持、50 次/1 年保留裁剪与入口正 mediaId 准入）
[POS]: test/domain 的播放记录详情纯规则单测。锁定按区间并集精确计算覆盖率（不合并空隙）、媒体级已看完成立条件与持久保持、保留策略双阈值先到先删以及非正 mediaId 不显示入口。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackHistoryPolicyTest {
    private fun session(
        id: Long,
        startedAt: Long = id * 1_000L,
        endedAt: Long = id * 1_000L + 500L,
        completed: Boolean = false,
        ranges: List<WatchedRange> = listOf(WatchedRange(0L, 2_000L)),
    ) = PlaybackSessionRecord(
        id = id,
        mediaId = 1L,
        startedAt = startedAt,
        endedAt = endedAt,
        lastPositionMs = ranges.lastOrNull()?.endMs ?: 0L,
        completed = completed,
        source = PlaybackSessionSource.MANUAL,
        ranges = ranges,
    )

    @Test
    fun union_ranges_merges_overlap_and_touching_without_bridging_gaps() {
        val union = PlaybackHistoryPolicy.unionRanges(
            listOf(
                WatchedRange(0L, 2_000L),
                WatchedRange(2_000L, 4_000L),
                WatchedRange(6_000L, 7_000L),
                WatchedRange(6_500L, 9_000L),
                WatchedRange(10_000L, 10_000L),
            ),
        )
        assertEquals(
            listOf(WatchedRange(0L, 4_000L), WatchedRange(6_000L, 9_000L)),
            union,
        )
        assertEquals(7_000L, union.sumOf { it.durationMs })
    }

    @Test
    fun coverage_uses_exact_union_across_sessions_and_clamps_to_duration() {
        val sessions = listOf(
            session(1L, ranges = listOf(WatchedRange(0L, 30_000L), WatchedRange(20_000L, 50_000L))),
            session(2L, ranges = listOf(WatchedRange(40_000L, 70_000L), WatchedRange(90_000L, 120_000L))),
        )
        // union: 0-70 (70s) + 90-100 clamped to duration 100s (10s) = 80s
        assertEquals(80_000L, PlaybackHistoryPolicy.unionCoverageMs(sessions, 100_000L))
        assertEquals(80, PlaybackHistoryPolicy.coveragePercent(sessions, 100_000L))
        assertEquals(0L, PlaybackHistoryPolicy.unionCoverageMs(sessions, 0L))
        assertEquals(0, PlaybackHistoryPolicy.coveragePercent(sessions, -1L))
        // negative starts are clamped to 0
        assertEquals(
            50_000L,
            PlaybackHistoryPolicy.rangeUnionCoverageMs(
                listOf(WatchedRange(-5_000L, 50_000L)),
                100_000L,
            ),
        )
    }

    @Test
    fun coverage_percent_floors_and_completion_threshold_is_ninety_percent() {
        val at89 = listOf(session(1L, ranges = listOf(WatchedRange(0L, 89_000L))))
        val at90 = listOf(session(1L, ranges = listOf(WatchedRange(0L, 90_000L))))
        assertEquals(89, PlaybackHistoryPolicy.coveragePercent(at89, 100_000L))
        assertFalse(PlaybackHistoryPolicy.qualifiesForCompletion(at89, 100_000L))
        assertEquals(90, PlaybackHistoryPolicy.coveragePercent(at90, 100_000L))
        assertTrue(PlaybackHistoryPolicy.qualifiesForCompletion(at90, 100_000L))
        // just below threshold with rounding edge: 89999/100000
        assertFalse(
            PlaybackHistoryPolicy.qualifiesForCompletion(
                listOf(session(1L, ranges = listOf(WatchedRange(0L, 89_999L)))),
                100_000L,
            ),
        )
        // two sessions whose union crosses threshold counts once
        val combined = listOf(
            session(1L, ranges = listOf(WatchedRange(0L, 50_000L))),
            session(2L, ranges = listOf(WatchedRange(45_000L, 90_000L))),
        )
        assertTrue(PlaybackHistoryPolicy.qualifiesForCompletion(combined, 100_000L))
    }

    @Test
    fun completed_session_or_persisted_flag_establishes_media_completed() {
        val partial = listOf(session(1L, completed = false, ranges = listOf(WatchedRange(0L, 10_000L))))
        val tailCompleted = listOf(session(1L, completed = true, ranges = listOf(WatchedRange(0L, 10_000L))))
        assertFalse(PlaybackHistoryPolicy.qualifiesForCompletion(partial, 100_000L))
        assertTrue(PlaybackHistoryPolicy.qualifiesForCompletion(tailCompleted, 100_000L))
        assertTrue(PlaybackHistoryPolicy.isCompleted(true, partial, 100_000L))
        assertTrue(PlaybackHistoryPolicy.isCompleted(false, tailCompleted, 100_000L))
        assertFalse(PlaybackHistoryPolicy.isCompleted(false, partial, 100_000L))
        // duration unknown but completed session still counts
        assertTrue(PlaybackHistoryPolicy.isCompleted(false, tailCompleted, 0L))
        assertFalse(PlaybackHistoryPolicy.isCompleted(false, partial, 0L))
    }

    @Test
    fun retention_keeps_latest_fifty_sessions() {
        val now = 100_000_000L
        val sessions = (1L..55L).map { id ->
            session(id = id, startedAt = id * 1_000L, endedAt = id * 1_000L + 500L)
        }
        val trim = PlaybackHistoryPolicy.sessionsToTrim(sessions, nowMs = now)
        assertEquals(
            (1L..5L).sorted(),
            trim.sorted(),
        )
        assertEquals(50, sessions.size - trim.size)
    }

    @Test
    fun retention_deletes_sessions_older_than_one_year_or_beyond_fifty() {
        val now = 1_000_000_000_000L
        val fresh = session(1L, startedAt = now - 1_000L, endedAt = now - 500L)
        val edgeKeep = session(2L, startedAt = now - PlaybackHistoryPolicy.SESSION_RETENTION_MS, endedAt = now - PlaybackHistoryPolicy.SESSION_RETENTION_MS)
        val expired = session(999L, startedAt = now - PlaybackHistoryPolicy.SESSION_RETENTION_MS - 1_000L, endedAt = now - PlaybackHistoryPolicy.SESSION_RETENTION_MS - 500L)
        val trim = PlaybackHistoryPolicy.sessionsToTrim(listOf(fresh, edgeKeep, expired), nowMs = now)
        assertEquals(listOf(999L), trim)
        // 50 count limit and expiry both apply: older expired kept if within 50? No, expiry deletes regardless
        val many = (1L..60L).map { id ->
            session(
                id = id,
                startedAt = now - id * 1_000L,
                endedAt = now - id * 1_000L + 500L,
            )
        } + expired
        val trimMany = PlaybackHistoryPolicy.sessionsToTrim(many, nowMs = now)
        assertTrue(999L in trimMany)
        assertEquals(11, trimMany.size)
        assertTrue(PlaybackHistoryPolicy.sessionsToTrim(emptyList(), now).isEmpty())
    }

    @Test
    fun entry_is_available_only_for_positive_internal_media_id() {
        assertTrue(PlaybackHistoryPolicy.isEntryAvailableForMedia(1L))
        assertTrue(PlaybackHistoryPolicy.isEntryAvailableForMedia(9_999L))
        assertFalse(PlaybackHistoryPolicy.isEntryAvailableForMedia(0L))
        assertFalse(PlaybackHistoryPolicy.isEntryAvailableForMedia(-1L))
        assertFalse(PlaybackHistoryPolicy.isEntryAvailableForMedia(Long.MIN_VALUE))
    }
}
