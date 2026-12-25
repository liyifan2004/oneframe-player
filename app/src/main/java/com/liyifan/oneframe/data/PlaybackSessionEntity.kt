/*
[INPUT]: 依赖 androidx.room Entity/Index/PrimaryKey
[OUTPUT]: 导出 PlaybackSessionEntity（playback_sessions 表实体）
[POS]: data 层的播放会话记录实体。mediaId 建普通索引 index_playback_sessions_mediaId 供按媒体查询最近会话；source 保存 PlaybackSessionSource 名称。由 PlaybackSessionRangeEntity 外键级联引用。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "playback_sessions",
    indices = [Index(value = ["mediaId"], name = "index_playback_sessions_mediaId")],
)
data class PlaybackSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val mediaId: Long,
    val startedAt: Long,
    val endedAt: Long,
    val lastPositionMs: Long,
    val completed: Boolean,
    val source: String,
)
