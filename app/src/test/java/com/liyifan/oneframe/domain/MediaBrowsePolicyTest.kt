/*
[INPUT]: 依赖 JUnit 4；依赖主源码 domain.MediaBrowsePolicy、data.MediaTagPair 与同包类型
[OUTPUT]: 导出 MediaBrowsePolicyTest（目录浏览排序与筛选规则测试）
[POS]: domain 层排序与筛选规则的单元测试。锁定观看状态边界、媒体类型过滤、收藏筛选、标签筛选媒体 id 集合、六种排序字段与升降序及兜底顺序。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaBrowsePolicyTest {
    private fun key(
        id: Long = 0L,
        fileName: String = "a.mp4",
        addedAt: Long = 0L,
        durationMs: Long = 0L,
        sizeBytes: Long = 0L,
        positionMs: Long = 0L,
    ) = MediaSortKey(
        id = id,
        fileName = fileName,
        addedAt = addedAt,
        durationMs = durationMs,
        sizeBytes = sizeBytes,
        positionMs = positionMs,
    )

    @Test
    fun playback_filter_all_matches_everything() {
        assertTrue(MediaBrowsePolicy.matchesPlaybackFilter(0L, 0L, PlaybackFilter.ALL))
        assertTrue(MediaBrowsePolicy.matchesPlaybackFilter(500L, 1000L, PlaybackFilter.ALL))
    }

    @Test
    fun playback_filter_unwatched_matches_zero_and_negative_position() {
        assertTrue(MediaBrowsePolicy.matchesPlaybackFilter(0L, 10_000L, PlaybackFilter.UNWATCHED))
        assertTrue(MediaBrowsePolicy.matchesPlaybackFilter(-5L, 10_000L, PlaybackFilter.UNWATCHED))
        assertFalse(MediaBrowsePolicy.matchesPlaybackFilter(1L, 10_000L, PlaybackFilter.UNWATCHED))
    }

    @Test
    fun playback_filter_in_progress_matches_started_but_not_near_end() {
        assertTrue(MediaBrowsePolicy.matchesPlaybackFilter(1L, 10_000L, PlaybackFilter.IN_PROGRESS))
        assertFalse(MediaBrowsePolicy.matchesPlaybackFilter(0L, 10_000L, PlaybackFilter.IN_PROGRESS))
        assertFalse(MediaBrowsePolicy.matchesPlaybackFilter(7_000L, 10_000L, PlaybackFilter.IN_PROGRESS))
    }

    @Test
    fun playback_filter_watched_threshold_is_exact_at_end_minus_three_seconds() {
        assertTrue(MediaBrowsePolicy.matchesPlaybackFilter(7_000L, 10_000L, PlaybackFilter.WATCHED))
        assertFalse(MediaBrowsePolicy.matchesPlaybackFilter(6_999L, 10_000L, PlaybackFilter.WATCHED))
        assertTrue(MediaBrowsePolicy.matchesPlaybackFilter(10_000L, 10_000L, PlaybackFilter.WATCHED))
    }

    @Test
    fun playback_filter_short_media_requires_positive_position_to_be_watched() {
        assertFalse(MediaBrowsePolicy.matchesPlaybackFilter(0L, 1_000L, PlaybackFilter.WATCHED))
        assertTrue(MediaBrowsePolicy.matchesPlaybackFilter(0L, 1_000L, PlaybackFilter.UNWATCHED))
        assertTrue(MediaBrowsePolicy.matchesPlaybackFilter(100L, 1_000L, PlaybackFilter.WATCHED))
    }

    @Test
    fun playback_filter_zero_duration_never_watched() {
        assertFalse(MediaBrowsePolicy.matchesPlaybackFilter(500L, 0L, PlaybackFilter.WATCHED))
        assertTrue(MediaBrowsePolicy.matchesPlaybackFilter(500L, 0L, PlaybackFilter.IN_PROGRESS))
    }

    @Test
    fun media_type_filter_handles_all_video_and_audio() {
        assertTrue(MediaBrowsePolicy.matchesMediaTypeFilter(MediaType.VIDEO, MediaTypeFilter.ALL))
        assertTrue(MediaBrowsePolicy.matchesMediaTypeFilter(MediaType.AUDIO, MediaTypeFilter.ALL))
        assertTrue(MediaBrowsePolicy.matchesMediaTypeFilter(MediaType.VIDEO, MediaTypeFilter.VIDEO))
        assertFalse(MediaBrowsePolicy.matchesMediaTypeFilter(MediaType.AUDIO, MediaTypeFilter.VIDEO))
        assertTrue(MediaBrowsePolicy.matchesMediaTypeFilter(MediaType.AUDIO, MediaTypeFilter.AUDIO))
        assertFalse(MediaBrowsePolicy.matchesMediaTypeFilter(MediaType.VIDEO, MediaTypeFilter.AUDIO))
    }

    @Test
    fun favorite_filter_matches_all_when_disabled() {
        assertTrue(MediaBrowsePolicy.matchesFavorite(isFavorite = true, onlyFavorites = false))
        assertTrue(MediaBrowsePolicy.matchesFavorite(isFavorite = false, onlyFavorites = false))
    }

    @Test
    fun favorite_filter_keeps_only_favorites_when_enabled() {
        assertTrue(MediaBrowsePolicy.matchesFavorite(isFavorite = true, onlyFavorites = true))
        assertFalse(MediaBrowsePolicy.matchesFavorite(isFavorite = false, onlyFavorites = true))
    }

    @Test
    fun playback_progress_normalizes_and_clamps() {
        assertEquals(0.0, MediaBrowsePolicy.playbackProgress(0L, 10_000L), 0.0)
        assertEquals(0.25, MediaBrowsePolicy.playbackProgress(2_500L, 10_000L), 0.0)
        assertEquals(1.0, MediaBrowsePolicy.playbackProgress(20_000L, 10_000L), 0.0)
        assertEquals(0.0, MediaBrowsePolicy.playbackProgress(500L, 0L), 0.0)
    }

    @Test
    fun compare_media_by_name_uses_natural_order_and_direction() {
        val first = key(id = 1L, fileName = "ep2.mp4")
        val second = key(id = 2L, fileName = "ep10.mp4")
        assertTrue(MediaBrowsePolicy.compareMedia(first, second, MediaSortField.NAME, SortDirection.ASC) < 0)
        assertTrue(MediaBrowsePolicy.compareMedia(first, second, MediaSortField.NAME, SortDirection.DESC) > 0)
    }

    @Test
    fun compare_media_by_natural_digits_orders_chinese_and_arabic_together() {
        val chinese = key(id = 1L, fileName = "第十集.mp4")
        val arabic = key(id = 2L, fileName = "第2集.mp4")
        val hundred = key(id = 3L, fileName = "第100集.mp4")
        assertTrue(MediaBrowsePolicy.compareMedia(arabic, chinese, MediaSortField.NATURAL_DIGITS, SortDirection.ASC) < 0)
        assertTrue(MediaBrowsePolicy.compareMedia(hundred, arabic, MediaSortField.NATURAL_DIGITS, SortDirection.DESC) < 0)
        // 主键相等时仍按名称数字自然序与 id 稳定兜底，不随方向反转。
        val sameNameFirst = key(id = 1L, fileName = "第十集.mp4")
        val sameNameSecond = key(id = 2L, fileName = "第十集.mp4")
        assertTrue(
            MediaBrowsePolicy.compareMedia(
                sameNameFirst,
                sameNameSecond,
                MediaSortField.NATURAL_DIGITS,
                SortDirection.DESC,
            ) < 0,
        )
    }

    @Test
    fun compare_media_by_added_at() {
        val older = key(id = 1L, fileName = "b.mp4", addedAt = 100L)
        val newer = key(id = 2L, fileName = "a.mp4", addedAt = 200L)
        assertTrue(MediaBrowsePolicy.compareMedia(older, newer, MediaSortField.ADDED_AT, SortDirection.ASC) < 0)
        assertTrue(MediaBrowsePolicy.compareMedia(older, newer, MediaSortField.ADDED_AT, SortDirection.DESC) > 0)
    }

    @Test
    fun compare_media_by_duration() {
        val short = key(id = 1L, fileName = "a.mp4", durationMs = 1_000L)
        val long = key(id = 2L, fileName = "b.mp4", durationMs = 5_000L)
        assertTrue(MediaBrowsePolicy.compareMedia(short, long, MediaSortField.DURATION, SortDirection.ASC) < 0)
        assertTrue(MediaBrowsePolicy.compareMedia(short, long, MediaSortField.DURATION, SortDirection.DESC) > 0)
    }

    @Test
    fun compare_media_by_size() {
        val small = key(id = 1L, fileName = "a.mp4", sizeBytes = 10L)
        val large = key(id = 2L, fileName = "b.mp4", sizeBytes = 20L)
        assertTrue(MediaBrowsePolicy.compareMedia(small, large, MediaSortField.SIZE, SortDirection.ASC) < 0)
        assertTrue(MediaBrowsePolicy.compareMedia(small, large, MediaSortField.SIZE, SortDirection.DESC) > 0)
    }

    @Test
    fun compare_media_by_progress_ratio() {
        val earlier = key(id = 1L, fileName = "a.mp4", durationMs = 100_000L, positionMs = 10_000L)
        val later = key(id = 2L, fileName = "b.mp4", durationMs = 10_000L, positionMs = 5_000L)
        assertTrue(MediaBrowsePolicy.compareMedia(earlier, later, MediaSortField.PROGRESS, SortDirection.ASC) < 0)
        assertTrue(MediaBrowsePolicy.compareMedia(earlier, later, MediaSortField.PROGRESS, SortDirection.DESC) > 0)
    }

    @Test
    fun compare_media_tie_breaks_by_name_ascending_even_when_descending() {
        val first = key(id = 2L, fileName = "b.mp4", sizeBytes = 10L)
        val second = key(id = 1L, fileName = "a.mp4", sizeBytes = 10L)
        val result = MediaBrowsePolicy.compareMedia(first, second, MediaSortField.SIZE, SortDirection.DESC)
        assertTrue(result > 0)
    }

    @Test
    fun compare_media_tie_breaks_by_id_when_name_equals() {
        val lowerId = key(id = 1L, fileName = "same.mp4", durationMs = 10L)
        val higherId = key(id = 2L, fileName = "same.mp4", durationMs = 10L)
        assertTrue(MediaBrowsePolicy.compareMedia(lowerId, higherId, MediaSortField.DURATION, SortDirection.DESC) < 0)
    }

    @Test
    fun tag_filter_null_tag_returns_null_and_matches_everything() {
        val pairs = listOf(MediaTagPair(mediaId = 1L, tagId = 10L))
        assertNull(MediaBrowsePolicy.mediaIdsForTag(null, pairs))
        assertNull(MediaBrowsePolicy.mediaIdsForTag(null, emptyList()))
        assertTrue(MediaBrowsePolicy.matchesTag(mediaId = 99L, allowedMediaIds = null))
    }

    @Test
    fun tag_filter_existing_tag_returns_matching_media_ids() {
        val pairs = listOf(
            MediaTagPair(mediaId = 1L, tagId = 10L),
            MediaTagPair(mediaId = 2L, tagId = 20L),
            MediaTagPair(mediaId = 3L, tagId = 10L),
        )
        assertEquals(setOf(1L, 3L), MediaBrowsePolicy.mediaIdsForTag(10L, pairs))
        assertEquals(setOf(2L), MediaBrowsePolicy.mediaIdsForTag(20L, pairs))
    }

    @Test
    fun tag_filter_absent_tag_returns_empty_set() {
        val pairs = listOf(MediaTagPair(mediaId = 1L, tagId = 10L))
        assertEquals(emptySet<Long>(), MediaBrowsePolicy.mediaIdsForTag(99L, pairs))
        assertEquals(emptySet<Long>(), MediaBrowsePolicy.mediaIdsForTag(10L, emptyList()))
    }

    @Test
    fun tag_filter_deduplicates_duplicate_pairs() {
        val pairs = listOf(
            MediaTagPair(mediaId = 1L, tagId = 10L),
            MediaTagPair(mediaId = 1L, tagId = 10L),
            MediaTagPair(mediaId = 2L, tagId = 10L),
        )
        assertEquals(setOf(1L, 2L), MediaBrowsePolicy.mediaIdsForTag(10L, pairs))
    }

    @Test
    fun matches_tag_checks_allowed_set_when_present() {
        assertFalse(MediaBrowsePolicy.matchesTag(mediaId = 4L, allowedMediaIds = setOf(1L, 3L)))
        assertTrue(MediaBrowsePolicy.matchesTag(mediaId = 3L, allowedMediaIds = setOf(1L, 3L)))
        assertFalse(MediaBrowsePolicy.matchesTag(mediaId = 3L, allowedMediaIds = emptySet()))
    }
}
