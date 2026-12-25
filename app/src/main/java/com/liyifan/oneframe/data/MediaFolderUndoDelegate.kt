/*
[INPUT]: 依赖 data.undo（UndoOperation、UndoPayload、UndoRepository、UndoSnapshotKind、UndoTable、UndoValue）、同包 ImportedFolderDao、MediaItemDao、MediaResumeLedger、MediaAssociationDelegate、PlaybackSessionArchive、MediaItemEntity、UndoCaptureSupport.captureDeletedByIds、util.AppLog 与 kotlinx.coroutines.CancellationException
[OUTPUT]: 导出 internal 类 MediaFolderUndoDelegate（deleteFolderReversible）与 internal suspend verifyImportedFolderDeleteUndo(folderDao, payload)
[POS]: data 层可撤销移除导入文件夹的撤销委托。deleteFolderReversible 在单次撤销事务内捕获目录行、条目、标签关联、恢复账本前像、IMPORTED_FOLDER_ASSOCIATIONS 外挂关联快照与 PLAYBACK_SESSIONS 快照，写账本并删除目录、条目与播放会话，提交后清理外部状态；verifyImportedFolderDeleteUndo 作为撤销前校验拒绝目标 sourcePath 已被其他文件夹占用的恢复；关联写回部分失败由 MediaAssociationDelegate.restoreImportedFolderAssociationsSnapshot 返回原因码，撤销按部分恢复提交行并保留记录供只重试关联。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import com.liyifan.oneframe.data.undo.UndoOperation
import com.liyifan.oneframe.data.undo.UndoPayload
import com.liyifan.oneframe.data.undo.UndoRepository
import com.liyifan.oneframe.data.undo.UndoSnapshotKind
import com.liyifan.oneframe.data.undo.UndoTable
import com.liyifan.oneframe.data.undo.UndoValue
import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.CancellationException

internal class MediaFolderUndoDelegate(
    private val folderDao: ImportedFolderDao,
    private val mediaItemDao: MediaItemDao,
    private val resumeLedger: MediaResumeLedger,
    private val associationDelegate: MediaAssociationDelegate,
    private val playbackArchive: PlaybackSessionArchive? = null,
    private val cleanupExternalState: suspend (List<MediaItemEntity>) -> Unit,
) {
    /**
     * 在单次撤销事务内捕获目录行、条目、标签关联、恢复账本前像/新增主键与外挂关联快照，写恢复账本并删行；
     * 提交后清理缩略图与外挂关联。调用方保证目录行存在，返回 true 表示已写入撤销日志。
     */
    suspend fun deleteFolderReversible(
        undoRepository: UndoRepository,
        folderId: Long,
        summary: String,
        action: String = MediaRepository.ACTION_DELETE_FOLDER,
    ): Boolean {
        val items = mediaItemDao.getByFolder(folderId)
        val itemIds = items.map { it.id }
        val nowMs = System.currentTimeMillis()
        undoRepository.perform(summary = summary, action = action) {
            captureDeleted(UndoTable.IMPORTED_FOLDERS, "id = ?", listOf(folderId))
            if (itemIds.isNotEmpty()) {
                captureDeletedByIds(UndoTable.MEDIA_ITEMS, "id", itemIds)
                captureDeletedByIds(UndoTable.MEDIA_TAGS, "mediaId", itemIds)
                resumeLedger.captureResumeLedgerChanges(scope = this, items = items)
                captureSnapshot(
                    UndoSnapshotKind.IMPORTED_FOLDER_ASSOCIATIONS,
                    associationDelegate.captureAssociationSnapshotPayload(items),
                )
                playbackArchive?.snapshotPayload(itemIds)?.let { payload ->
                    captureSnapshot(UndoSnapshotKind.PLAYBACK_SESSIONS, payload)
                }
            }
            resumeLedger.persistResumeStates(items, nowMs, propagateFailure = true)
            folderDao.deleteFolderItems(folderId)
            playbackArchive?.deleteForMedia(itemIds)
            folderDao.deleteFolderRow(folderId)
        }
        if (items.isNotEmpty()) {
            runCatching { cleanupExternalState(items) }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    AppLog.w(TAG, "清理已移除文件夹的外部状态失败 folderId=$folderId", error)
                }
        }
        return true
    }

    private companion object {
        const val TAG = "MediaFolderUndoDelegate"
    }
}

/** 撤销移除文件夹前校验：目标 sourcePath 已被其他导入文件夹占用时拒绝整体撤销。 */
internal suspend fun verifyImportedFolderDeleteUndo(
    folderDao: ImportedFolderDao,
    payload: UndoPayload,
): String? {
    payload.operations.forEach { operation ->
        if (operation.table != UndoTable.IMPORTED_FOLDERS || operation.operation != UndoOperation.DELETE) {
            return@forEach
        }
        val folderId = (operation.values["id"] as? UndoValue.LongValue)?.value ?: return@forEach
        val sourcePath = (operation.values["sourcePath"] as? UndoValue.TextValue)?.value ?: return@forEach
        val existing = folderDao.getBySourcePath(sourcePath) ?: return@forEach
        if (existing.id != folderId) return MediaRepository.FAILURE_REASON_IMPORTED_FOLDER_PATH_TAKEN
    }
    return null
}
