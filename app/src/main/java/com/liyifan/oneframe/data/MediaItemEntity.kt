/*
[INPUT]: 依赖 androidx.room 注解；依赖 domain.MediaType、domain.MediaWatchStatusPolicy、domain.HistoryPolicy 与同包的 ImportedFolderEntity
[OUTPUT]: 导出 MediaItemEntity（媒体库条目 Room 实体）与 MediaItemEntity.progressFraction() 续播进度比例扩展
[POS]: data 层的持久化模型，对应 media_items 表；progressFraction() 先经 domain.MediaWatchStatusPolicy.currentPlaybackPositionMs 取当前播放进度位置（忽略 isWatchedCompleted 标签，零进度有播放时间与时长按自然播完取全长），再委托 domain.HistoryPolicy.progressFraction 统一全应用进度比例定义。relativePath 与 parentPath 是相对所属导入文件夹的路径；positionMs 与 lastPlayedAt 记录续播进度；isFavorite 记录收藏标记；isHidden 记录隐藏标记，隐藏条目从常规列表与搜索排除；isWatchedCompleted 持久记录媒体级已看完（任一播完会话或累计覆盖率 ≥90% 成立，仅重置观看进度与移出历史清除）；lastPlayedAt、isFavorite、isHidden 建独立索引（index_last_played_at、index_is_favorite、index_is_hidden）服务历史倒序、收藏与隐藏过滤查询；复合索引 (isHidden, addedAt, id) 默认名 index_media_items_isHidden_addedAt_id 服务可见条目按 addedAt、id 倒序索引顺序读取。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.liyifan.oneframe.domain.HistoryPolicy
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.MediaWatchStatusPolicy

@Entity(
    tableName = "media_items",
    foreignKeys = [
        ForeignKey(
            entity = ImportedFolderEntity::class,
            parentColumns = ["id"],
            childColumns = ["folderId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["uri"], unique = true),
        Index(value = ["folderId", "parentPath"]),
        Index(value = ["lastPlayedAt"], name = "index_last_played_at"),
        Index(value = ["isFavorite"], name = "index_is_favorite"),
        Index(value = ["isHidden"], name = "index_is_hidden"),
        Index(value = ["isHidden", "addedAt", "id"]),
    ],
)
data class MediaItemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val folderId: Long,
    val uri: String,
    val title: String,
    val fileName: String,
    val mediaType: MediaType,
    val durationMs: Long,
    val sizeBytes: Long,
    val relativePath: String,
    val parentPath: String,
    val addedAt: Long,
    val positionMs: Long = 0L,
    val lastPlayedAt: Long? = null,
    @ColumnInfo(defaultValue = "0")
    val isFavorite: Boolean = false,
    @ColumnInfo(defaultValue = "0")
    val isHidden: Boolean = false,
    @ColumnInfo(defaultValue = "0")
    val isWatchedCompleted: Boolean = false,
)

/** 当前播放进度比例（0..1）：按当前播放进度位置（忽略已播完标签）委托 [HistoryPolicy.progressFraction]，页面与组件不再内联进度公式。 */
fun MediaItemEntity.progressFraction(): Float = HistoryPolicy.progressFraction(
    positionMs = MediaWatchStatusPolicy.currentPlaybackPositionMs(
        positionMs = positionMs,
        durationMs = durationMs,
        lastPlayedAt = lastPlayedAt,
    ),
    durationMs = durationMs,
)
