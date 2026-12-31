/*
[INPUT]: 依赖 JUnit 4、data.MediaItemEntity 与 data.progressFraction；依赖 domain.MediaType
[OUTPUT]: 导出 MediaItemProgressTest（MediaItemEntity.progressFraction 正常比例、越界夹取与非法时长回退 3 个用例）
[POS]: test/data 的续播进度扩展单测。锁定 MediaItemEntity.progressFraction() 与 HistoryPolicy.progressFraction 语义一致，防止页面再内联除法公式。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import com.liyifan.oneframe.domain.MediaType
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaItemProgressTest {
    private fun item(
        positionMs: Long,
        durationMs: Long,
        lastPlayedAt: Long? = null,
    ): MediaItemEntity = MediaItemEntity(
        id = 1L,
        folderId = 1L,
        uri = "content://test/media",
        title = "示例媒体",
        fileName = "sample.mp4",
        mediaType = MediaType.VIDEO,
        durationMs = durationMs,
        sizeBytes = 1024L,
        relativePath = "sample.mp4",
        parentPath = "",
        addedAt = 1L,
        positionMs = positionMs,
        lastPlayedAt = lastPlayedAt,
    )

    @Test
    fun progressFraction_returns_clamped_ratio() {
        assertEquals(0.5f, item(30_000L, 60_000L).progressFraction(), 0.0001f)
        assertEquals(1f, item(90_000L, 60_000L).progressFraction(), 0.0001f)
    }

    @Test
    fun progressFraction_returns_zero_for_unplayed_or_unknown_duration() {
        assertEquals(0f, item(0L, 60_000L).progressFraction(), 0.0001f)
        assertEquals(0f, item(-10L, 60_000L).progressFraction(), 0.0001f)
        assertEquals(0f, item(10_000L, 0L).progressFraction(), 0.0001f)
    }

    @Test
    fun progressFraction_uses_current_playback_position_ignoring_watched_flag() {
        assertEquals(
            "零进度但存在播放时间且时长已知视为自然播完到结尾",
            1f,
            item(0L, 60_000L, lastPlayedAt = 1_700_000_000_000L).progressFraction(),
            0.0001f,
        )
        assertEquals(
            "第二轮开头进度不受已播完标签影响",
            0.25f,
            item(15_000L, 60_000L, lastPlayedAt = 1_700_000_000_000L).copy(isWatchedCompleted = true)
                .progressFraction(),
            0.0001f,
        )
    }
}
