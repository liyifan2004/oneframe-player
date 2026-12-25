/*
[INPUT]: 依赖 androidx.room 注解
[OUTPUT]: 导出 MediaResumeStateEntity（按稳定文件路径保存的播放进度、历史时间、收藏、隐藏、已看完标记与标签快照）
[POS]: data 层的移除后进度继承账本实体，对应 media_resume_states 表。pathKey 由导入文件夹 sourcePath 与条目 relativePath 拼接，合并/拆分/重新导入后保持不变。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "media_resume_states")
data class MediaResumeStateEntity(
    @PrimaryKey
    val pathKey: String,
    val positionMs: Long = 0L,
    val lastPlayedAt: Long? = null,
    val isFavorite: Boolean = false,
    val isHidden: Boolean = false,
    val tagNames: String = "",
    @ColumnInfo(defaultValue = "0")
    val isWatchedCompleted: Boolean = false,
    val updatedAt: Long = 0L,
)
