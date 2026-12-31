/*
[INPUT]: 依赖 JUnit 4；依赖主源码 domain.ContinueWatchingPolicy、ResumeHistoryEntry
[OUTPUT]: 导出 ContinueWatchingShortcutPolicyTest（静态快捷方式继续观看目标选取规则测试）
[POS]: domain 层继续观看快捷方式纯规则的单元测试。覆盖空列表、无效时间戳、最近条目选择不受已播完标签与当前进度影响、乱序输入、去重保留最新与时间戳并列兜底。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ContinueWatchingShortcutPolicyTest {
    private fun entry(
        id: Long,
        lastPlayedAtMs: Long?,
    ): ResumeHistoryEntry = ResumeHistoryEntry(
        id = id,
        lastPlayedAtMs = lastPlayedAtMs,
    )

    @Test
    fun latest_resumable_returns_null_for_empty_history() {
        assertNull(ContinueWatchingPolicy.latestResumable(emptyList()))
    }

    @Test
    fun latest_resumable_ignores_null_zero_and_negative_timestamps() {
        val result = ContinueWatchingPolicy.latestResumable(
            listOf(
                entry(1, null),
                entry(2, 0L),
                entry(3, -5L),
            ),
        )
        assertNull(result)
    }

    @Test
    fun latest_resumable_picks_most_recent_item_regardless_of_input_order() {
        val result = ContinueWatchingPolicy.latestResumable(
            listOf(
                entry(1, 100L),
                entry(3, 300L),
                entry(2, 200L),
            ),
        )
        assertEquals(3L, result)
    }

    @Test
    fun latest_resumable_keeps_newest_item_even_after_it_was_finished() {
        val result = ContinueWatchingPolicy.latestResumable(
            listOf(
                entry(1, 100L),
                entry(2, 200L),
                entry(3, 300L),
            ),
        )
        assertEquals(3L, result)
    }

    @Test
    fun latest_resumable_deduplicates_same_id_keeping_latest_timestamp() {
        val newestWins = ContinueWatchingPolicy.latestResumable(
            listOf(
                entry(1, 100L),
                entry(1, 300L),
                entry(2, 200L),
            ),
        )
        assertEquals(1L, newestWins)
    }

    @Test
    fun latest_resumable_breaks_timestamp_ties_by_larger_id() {
        val result = ContinueWatchingPolicy.latestResumable(
            listOf(
                entry(4, 500L),
                entry(9, 500L),
                entry(2, 500L),
            ),
        )
        assertEquals(9L, result)
    }

    @Test
    fun latest_resumable_returns_latest_when_all_entries_were_finished() {
        val result = ContinueWatchingPolicy.latestResumable(
            listOf(
                entry(1, 100L),
                entry(2, 200L),
            ),
        )
        assertEquals(2L, result)
    }
}
