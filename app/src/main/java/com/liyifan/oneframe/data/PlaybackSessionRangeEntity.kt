/*
[INPUT]: 依赖 androidx.room Entity/ForeignKey 与同包 PlaybackSessionEntity
[OUTPUT]: 导出 PlaybackSessionRangeEntity（playback_session_ranges 表实体）
[POS]: data 层的播放会话观看区间实体。以 (sessionId, startMs) 为联合主键，sessionId 外键级联删除；记录实际连续播放覆盖的半开区间 [startMs, endMs)。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import androidx.room.Entity
import androidx.room.ForeignKey

@Entity(
    tableName = "playback_session_ranges",
    primaryKeys = ["sessionId", "startMs"],
    foreignKeys = [
        ForeignKey(
            entity = PlaybackSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class PlaybackSessionRangeEntity(
    val sessionId: Long,
    val startMs: Long,
    val endMs: Long,
)
