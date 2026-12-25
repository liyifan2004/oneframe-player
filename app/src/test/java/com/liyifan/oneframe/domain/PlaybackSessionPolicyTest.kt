/*
[INPUT]: 依赖 JUnit 4 与主源码 domain.PlaybackSessionPolicy、WatchedRange
[OUTPUT]: 导出 PlaybackSessionPolicyTest（区间合并阈值、会话并入与重看/超时新开判定、播完阈值与拖到结尾仅播 1 秒不算播完）
[POS]: test/domain 的播放会话纯规则单测。锁定 2 秒区间合并、10 秒位置容差、30 分钟时间窗与距结尾 3%/10 秒且实际播放 ≥5 秒的播完判据。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackSessionPolicyTest {
    @Test
    fun mergeRanges_merges_adjacent_within_two_seconds_and_keeps_larger_gaps() {
        val merged = PlaybackSessionPolicy.mergeRanges(
            listOf(
                WatchedRange(10_000L, 12_000L),
                WatchedRange(0L, 2_000L),
                WatchedRange(4_000L, 6_000L),
            ),
        )
        assertEquals(
            listOf(WatchedRange(0L, 6_000L), WatchedRange(10_000L, 12_000L)),
            merged,
        )
    }

    @Test
    fun mergeRanges_merges_overlap_drops_empty_and_tolerates_exact_two_second_gap() {
        assertEquals(
            listOf(WatchedRange(0L, 5_000L)),
            PlaybackSessionPolicy.mergeRanges(
                listOf(
                    WatchedRange(0L, 3_000L),
                    WatchedRange(2_000L, 5_000L),
                    WatchedRange(5_000L, 5_000L),
                ),
            ),
        )
        assertEquals(
            listOf(WatchedRange(0L, 5_000L)),
            PlaybackSessionPolicy.mergeRanges(
                listOf(WatchedRange(0L, 2_000L), WatchedRange(4_000L, 5_000L)),
            ),
        )
        assertEquals(
            listOf(WatchedRange(0L, 2_000L), WatchedRange(4_001L, 5_000L)),
            PlaybackSessionPolicy.mergeRanges(
                listOf(WatchedRange(0L, 2_000L), WatchedRange(4_001L, 5_000L)),
            ),
        )
    }

    @Test
    fun shouldMergeSession_merges_contiguous_within_ten_seconds_and_thirty_minutes() {
        val startedAt = 1_000_000L
        assertTrue(
            PlaybackSessionPolicy.shouldMergeSession(
                newFirstRangeStartMs = 610_000L,
                newPlaybackStartedAtMs = startedAt + 10 * 60_000L,
                previousLastPositionMs = 600_000L,
                previousEndedAtMs = startedAt,
            ),
        )
        assertTrue(
            "位置差恰好 10 秒仍并入",
            PlaybackSessionPolicy.shouldMergeSession(
                newFirstRangeStartMs = 610_000L,
                newPlaybackStartedAtMs = startedAt + PlaybackSessionPolicy.SESSION_MERGE_TIME_WINDOW_MS,
                previousLastPositionMs = 600_000L,
                previousEndedAtMs = startedAt,
            ),
        )
    }

    @Test
    fun shouldMergeSession_starts_new_session_on_rewind_or_timeout() {
        val startedAt = 1_000_000L
        assertFalse(
            "回头重看：起点明显早于上一会话末尾",
            PlaybackSessionPolicy.shouldMergeSession(
                newFirstRangeStartMs = 0L,
                newPlaybackStartedAtMs = startedAt + 60_000L,
                previousLastPositionMs = 600_000L,
                previousEndedAtMs = startedAt,
            ),
        )
        assertFalse(
            "位置差超过 10 秒",
            PlaybackSessionPolicy.shouldMergeSession(
                newFirstRangeStartMs = 610_001L,
                newPlaybackStartedAtMs = startedAt + 60_000L,
                previousLastPositionMs = 600_000L,
                previousEndedAtMs = startedAt,
            ),
        )
        assertFalse(
            "距上一会话结束超过 30 分钟",
            PlaybackSessionPolicy.shouldMergeSession(
                newFirstRangeStartMs = 600_000L,
                newPlaybackStartedAtMs = startedAt + PlaybackSessionPolicy.SESSION_MERGE_TIME_WINDOW_MS + 1L,
                previousLastPositionMs = 600_000L,
                previousEndedAtMs = startedAt,
            ),
        )
    }

    @Test
    fun isSessionCompleted_requires_at_least_five_seconds_played_within_tail_zone() {
        val duration = 600_000L
        assertTrue(
            PlaybackSessionPolicy.isSessionCompleted(
                duration,
                listOf(WatchedRange(594_000L, 600_000L)),
            ),
        )
        assertTrue(
            "距结尾 3% 内且区间实际播放 ≥5 秒",
            PlaybackSessionPolicy.isSessionCompleted(
                duration,
                listOf(WatchedRange(580_000L, 586_000L)),
            ),
        )
        assertFalse(
            "拖到结尾只播 1 秒不算播完",
            PlaybackSessionPolicy.isSessionCompleted(
                duration,
                listOf(WatchedRange(0L, 2_000L), WatchedRange(599_000L, 600_000L)),
            ),
        )
        assertFalse(
            "尾段实际播放不足 5 秒不算播完",
            PlaybackSessionPolicy.isSessionCompleted(
                duration,
                listOf(WatchedRange(595_000L, 599_999L)),
            ),
        )
        assertFalse(
            "未知时长不算播完",
            PlaybackSessionPolicy.isSessionCompleted(0L, listOf(WatchedRange(0L, 10_000L))),
        )
    }

    @Test
    fun completionTailThreshold_uses_larger_of_three_percent_or_ten_seconds() {
        assertEquals(10_000L, PlaybackSessionPolicy.completionTailThresholdMs(100_000L))
        assertEquals(18_000L, PlaybackSessionPolicy.completionTailThresholdMs(600_000L))
        assertEquals(0L, PlaybackSessionPolicy.completionTailThresholdMs(-1L))
    }
}
