/*
[INPUT]: 依赖 domain（MediaTitleError、SubtitleAssociation）与同包 ImportedFolderEntity、MediaItemEntity
[OUTPUT]: 导出 MediaRemovalResult、MediaAssociationSnapshot、RemovedHistoryEntry、RemovedFolderSnapshot、PlaybackProgressResult、MediaTitleRenameResult、FolderOrganizationFailure、FolderOrganizationResult 与 FolderRestoreResult
[POS]: data 层媒体库操作的结果与快照模型集合，被 MediaRepository 及其委托类与 UI 调用方共享；RemovedFolderSnapshot 携带播放会话快照用于撤销恢复；不持有状态或 DAO 依赖。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import com.liyifan.oneframe.domain.MediaTitleError
import com.liyifan.oneframe.domain.SubtitleAssociation

/** 批量移除结果：requestedCount 为去重后的请求数，removedCount 为实际删除数，removedItems 为被移除条目的完整快照。 */
data class MediaRemovalResult(
    val requestedCount: Int,
    val removedCount: Int,
    val removedItems: List<MediaItemEntity> = emptyList(),
) {
    val missingCount: Int
        get() = (requestedCount - removedCount).coerceAtLeast(0)
}

/** 移除前捕获的外挂字幕与歌词关联快照；按媒体 URI 索引，供撤销时写回。 */
data class MediaAssociationSnapshot(
    val subtitlesByUri: Map<String, SubtitleAssociation> = emptyMap(),
    val lyricsByUri: Map<String, String> = emptyMap(),
) {
    val isEmpty: Boolean
        get() = subtitlesByUri.isEmpty() && lyricsByUri.isEmpty()

    /** 仅保留属于给定媒体 URI 集合的关联，避免撤销时写回不属于被移除条目的记录。 */
    fun limitedTo(mediaUris: Collection<String>): MediaAssociationSnapshot {
        if (isEmpty || mediaUris.isEmpty()) return MediaAssociationSnapshot()
        val allowed = mediaUris.toSet()
        return MediaAssociationSnapshot(
            subtitlesByUri = subtitlesByUri.filterKeys { uri -> uri in allowed },
            lyricsByUri = lyricsByUri.filterKeys { uri -> uri in allowed },
        )
    }
}

/** 单条播放历史移除快照：记录被清空条目的 id、标题与原 lastPlayedAt，供撤销写回。 */
data class RemovedHistoryEntry(
    val mediaId: Long,
    val title: String,
    val previousLastPlayedAt: Long,
)

/** 移除文件夹前的完整撤销快照：目录实体、其下媒体条目（含进度/收藏/隐藏）、标签关联、外挂字幕/歌词关联与播放会话快照。 */
data class RemovedFolderSnapshot(
    val folder: ImportedFolderEntity,
    val items: List<MediaItemEntity>,
    val tagIdsByMedia: Map<Long, Set<Long>> = emptyMap(),
    val associations: MediaAssociationSnapshot = MediaAssociationSnapshot(),
    val playbackSessionsPayload: String? = null,
)

/** 播放进度快捷操作结果：成功、时长未知无法标记、条目不存在或写库失败。 */
sealed interface PlaybackProgressResult {
    data object Success : PlaybackProgressResult

    data object DurationUnknown : PlaybackProgressResult

    data object NotFound : PlaybackProgressResult

    data object Failure : PlaybackProgressResult
}

/** 媒体显示标题更新结果：成功、标题校验失败、条目不存在或写库失败。 */
sealed interface MediaTitleRenameResult {
    data object Success : MediaTitleRenameResult

    data class Invalid(val error: MediaTitleError) : MediaTitleRenameResult

    data object NotFound : MediaTitleRenameResult

    data object Failure : MediaTitleRenameResult
}

/** 文件夹整理失败的稳定原因，供调用方映射提示与日志而不只看到布尔失败。 */
enum class FolderOrganizationFailure {
    /** 目标文件夹不存在（例如拆分时文件夹已被移除）。 */
    NOT_FOUND,

    /** 创建/复用父级或子级文件夹记录失败。 */
    TARGET_UNAVAILABLE,

    /** 数据库事务或迁移过程抛出异常（原始异常已记录 AppLog）。 */
    DATABASE_ERROR,
}

/** 文件夹合并/拆分结果：变更的文件夹数、移动的媒体数、目标显示名与可选失败原因。 */
data class FolderOrganizationResult(
    val foldersChanged: Int = 0,
    val itemsMoved: Int = 0,
    val targetName: String? = null,
    val success: Boolean = true,
    val failureReason: FolderOrganizationFailure? = null,
)

/** 文件夹撤销恢复结果：完全恢复、数据库已恢复但外挂关联部分失败或数据库事务失败。 */
enum class FolderRestoreResult {
    /** 数据库事务与外挂字幕/歌词关联写回均成功。 */
    RESTORED,

    /** 数据库事务已提交，但部分外挂字幕/歌词关联写回失败（原始失败已记录 AppLog）。 */
    ASSOCIATIONS_INCOMPLETE,

    /** 数据库事务失败并整体回滚，或事务外写库异常（原始异常已记录 AppLog）。 */
    FAILED,
}
