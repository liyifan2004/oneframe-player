/*
[INPUT]: 依赖 JUnit 4；依赖主源码 domain（MediaWatchStatus、MediaWatchStatusPolicy、MediaBrowsePolicy、PlaybackFilter、HistoryPolicy、HistoryProgressKind、MediaSearchPolicy、FolderListMetaPolicy）
[OUTPUT]: 导出 MediaWatchStatusConsistencyTest（自然播完归零后目录筛选、搜索未看完、历史分组与列表进度跨策略一致性测试）
[POS]: domain 层观看状态权威规则的跨策略一致性测试。锁定零进度但存在播放时间与有效时长时，徽标策略、目录筛选、搜索未看完、历史分组与目录列表进度统一判定为已看完。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

import com.liyifan.oneframe.testing.DomainStringsTestRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class MediaWatchStatusConsistencyTest {
    @get:Rule
    val domainStringsRule = DomainStringsTestRule()

    @Test
    fun zero_progress_with_play_time_and_duration_is_watched_everywhere() {
        val position = 0L
        val duration = 60_000L
        val playedAt = 1_700_000_000_000L

        assertEquals(
            MediaWatchStatus.WATCHED,
            MediaWatchStatusPolicy.status(position, duration, playedAt),
        )
        assertTrue(MediaWatchStatusPolicy.isWatched(position, duration, playedAt))
        assertFalse(MediaWatchStatusPolicy.isUnfinished(position, duration, playedAt))

        assertTrue(
            MediaBrowsePolicy.matchesPlaybackFilter(
                position,
                duration,
                PlaybackFilter.WATCHED,
                playedAt,
            ),
        )
        assertFalse(
            MediaBrowsePolicy.matchesPlaybackFilter(
                position,
                duration,
                PlaybackFilter.UNWATCHED,
                playedAt,
            ),
        )
        assertFalse(
            MediaBrowsePolicy.matchesPlaybackFilter(
                position,
                duration,
                PlaybackFilter.IN_PROGRESS,
                playedAt,
            ),
        )

        assertFalse(MediaSearchPolicy.isUnfinished(position, duration, playedAt))
        assertEquals(
            HistoryProgressKind.FINISHED,
            HistoryPolicy.progressKind(position, duration, playedAt),
        )
        assertEquals(100, FolderListMetaPolicy.progressPercent(position, duration, playedAt))
        assertEquals(
            "已播完",
            FolderListMetaPolicy.listMetaText(
                sortField = MediaSortField.PROGRESS,
                sizeBytes = 0L,
                addedAtMs = 0L,
                positionMs = position,
                durationMs = duration,
                relativePath = "a.mp4",
                fileName = "a.mp4",
                lastPlayedAt = playedAt,
            ),
        )
    }

    @Test
    fun zero_progress_without_play_time_stays_unwatched_everywhere() {
        val position = 0L
        val duration = 60_000L

        assertEquals(MediaWatchStatus.UNWATCHED, MediaWatchStatusPolicy.status(position, duration))
        assertTrue(
            MediaBrowsePolicy.matchesPlaybackFilter(position, duration, PlaybackFilter.UNWATCHED),
        )
        assertFalse(MediaSearchPolicy.isUnfinished(position, duration))
        assertEquals(
            HistoryProgressKind.PLAYED,
            HistoryPolicy.progressKind(position, duration, lastPlayedAt = 0L),
        )
        assertEquals(
            "未播放",
            FolderListMetaPolicy.listMetaText(
                sortField = MediaSortField.PROGRESS,
                sizeBytes = 0L,
                addedAtMs = 0L,
                positionMs = position,
                durationMs = duration,
                relativePath = "a.mp4",
                fileName = "a.mp4",
                lastPlayedAt = 0L,
            ),
        )
    }

    @Test
    fun in_progress_and_unknown_duration_semantics_stay_consistent() {
        assertEquals(MediaWatchStatus.IN_PROGRESS, MediaWatchStatusPolicy.status(10_000L, 60_000L))
        assertTrue(MediaSearchPolicy.isUnfinished(10_000L, 60_000L))
        assertEquals(HistoryProgressKind.IN_PROGRESS, HistoryPolicy.progressKind(10_000L, 60_000L))
        assertEquals(MediaWatchStatus.IN_PROGRESS, MediaWatchStatusPolicy.status(5_000L, 0L))
        assertTrue(MediaSearchPolicy.isUnfinished(5_000L, 0L))
        assertEquals(HistoryProgressKind.IN_PROGRESS, HistoryPolicy.progressKind(5_000L, 0L))
    }

    @Test
    fun current_playback_position_uses_positive_progress_even_when_watched_completed_flag_is_set() {
        val playedAt = 1_700_000_000_000L
        assertEquals(
            MediaWatchStatus.WATCHED,
            MediaWatchStatusPolicy.status(
                positionMs = 10_000L,
                durationMs = 60_000L,
                lastPlayedAt = playedAt,
                isWatchedCompleted = true,
            ),
        )
        assertEquals(
            "第二轮开头进度必须原样作为当前播放进度展示，不受已播完标签影响",
            10_000L,
            MediaWatchStatusPolicy.currentPlaybackPositionMs(10_000L, 60_000L, playedAt),
        )
        assertEquals(
            "正进度超过全长时夹取到全长",
            60_000L,
            MediaWatchStatusPolicy.currentPlaybackPositionMs(75_000L, 60_000L, playedAt),
        )
    }

    @Test
    fun current_playback_position_handles_natural_completion_and_unknown_duration() {
        val playedAt = 1_700_000_000_000L
        assertEquals(
            "零进度但存在播放时间且时长已知视为自然播完到结尾",
            60_000L,
            MediaWatchStatusPolicy.currentPlaybackPositionMs(0L, 60_000L, playedAt),
        )
        assertEquals(
            "未知时长正进度原样返回",
            12_000L,
            MediaWatchStatusPolicy.currentPlaybackPositionMs(12_000L, 0L, playedAt),
        )
        assertEquals(
            "未播放返回 0",
            0L,
            MediaWatchStatusPolicy.currentPlaybackPositionMs(0L, 60_000L, lastPlayedAt = null),
        )
        assertEquals(
            "负进度返回 0",
            0L,
            MediaWatchStatusPolicy.currentPlaybackPositionMs(-1L, 60_000L, playedAt),
        )
    }
}
