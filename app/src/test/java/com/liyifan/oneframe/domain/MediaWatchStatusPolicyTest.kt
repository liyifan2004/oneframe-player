/*
[INPUT]: 依赖 JUnit 4；依赖主源码 domain（MediaWatchStatus、MediaWatchStatusPolicy）
[OUTPUT]: 导出 MediaWatchStatusPolicyTest（未看/观看中/已看完状态边界、百分比与缩略图进度条比例测试）
[POS]: domain 层观看状态规则测试。锁定零进度、片尾 3 秒阈值、未知时长、百分比夹取与仅观看中条目显示缩略图进度条。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaWatchStatusPolicyTest {
    @Test
    fun resolves_unwatched_in_progress_and_watched_status() {
        assertEquals(MediaWatchStatus.UNWATCHED, MediaWatchStatusPolicy.status(0L, 60_000L))
        assertEquals(MediaWatchStatus.UNWATCHED, MediaWatchStatusPolicy.status(0L, 0L))
        assertEquals(MediaWatchStatus.IN_PROGRESS, MediaWatchStatusPolicy.status(30_000L, 60_000L))
        assertEquals(MediaWatchStatus.IN_PROGRESS, MediaWatchStatusPolicy.status(56_999L, 60_000L))
        assertEquals(MediaWatchStatus.WATCHED, MediaWatchStatusPolicy.status(57_000L, 60_000L))
        assertEquals(MediaWatchStatus.WATCHED, MediaWatchStatusPolicy.status(60_000L, 60_000L))
        assertEquals(MediaWatchStatus.IN_PROGRESS, MediaWatchStatusPolicy.status(10_000L, 0L))
    }

    @Test
    fun unfinished_progress_fraction_only_for_in_progress_media() {
        assertEquals(0f, MediaWatchStatusPolicy.unfinishedProgressFraction(0L, 60_000L), 0.0001f)
        assertEquals(0.5f, MediaWatchStatusPolicy.unfinishedProgressFraction(30_000L, 60_000L), 0.0001f)
        assertEquals(0f, MediaWatchStatusPolicy.unfinishedProgressFraction(57_000L, 60_000L), 0.0001f)
        assertEquals(0f, MediaWatchStatusPolicy.unfinishedProgressFraction(30_000L, 60_000L, isWatchedCompleted = true), 0.0001f)
        assertEquals(0f, MediaWatchStatusPolicy.unfinishedProgressFraction(10_000L, 0L), 0.0001f)
    }

    @Test
    fun progress_percent_requires_valid_duration_and_clamps() {
        assertNull(MediaWatchStatusPolicy.progressPercent(0L, 60_000L))
        assertNull(MediaWatchStatusPolicy.progressPercent(10_000L, 0L))
        assertEquals(50, MediaWatchStatusPolicy.progressPercent(30_000L, 60_000L))
        assertEquals(100, MediaWatchStatusPolicy.progressPercent(70_000L, 60_000L))
    }
}
