/*
[INPUT]: 依赖同包 ImportedFolderDao、MediaItemDao、ImportedFolderEntity、FolderRenameResult、FolderOrganizationFailure/Result、UndoSummaryStrings、UndoCaptureSupport；依赖 data.undo（UndoRepository、UndoScope、UndoTable）、domain（MediaFolderTree、ImportedFolderOrganizationPolicy、FolderAliasPolicy）、R.plurals.folder_undo_merge_success_format、util.AppLog 与 kotlinx.coroutines.CancellationException
[OUTPUT]: 导出 internal 类 MediaFolderOrganizationDelegate（mergeGroupIntoParent、mergeGroupIntoParentReversible、expandFolderIntoChildren、renameFolder）
[POS]: data 层文件夹整理与重命名委托。直写合并只写库不写撤销日志、仅作为未注入撤销仓库时的回落；可逆合并在注入撤销仓库时以事务外预读的子文件夹条目数与目标名生成含数量的撤销摘要，于单次 perform 事务内完成并捕获子文件夹、迁移条目与新建父级下的标签关联前像，两条路径共用私有 mergeIntoParent 写核。按第一层子目录拆分父文件夹并迁移条目路径、仅更新文件夹显示名称；不触碰原始文件与媒体进度，数据库异常记录 AppLog 并映射为稳定失败原因。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.undo.UndoRepository
import com.liyifan.oneframe.data.undo.UndoScope
import com.liyifan.oneframe.data.undo.UndoTable
import com.liyifan.oneframe.domain.FolderAliasPolicy
import com.liyifan.oneframe.domain.ImportedFolderOrganizationPolicy
import com.liyifan.oneframe.domain.MediaFolderTree
import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.CancellationException

internal class MediaFolderOrganizationDelegate(
    private val folderDao: ImportedFolderDao,
    private val mediaItemDao: MediaItemDao,
    private val undoRepository: UndoRepository? = null,
    private val summaryStrings: UndoSummaryStrings? = null,
) {
    /**
     * 把同一父路径下的已导入文件夹合并到父级文件夹：创建/复用父级 folder，把子文件夹条目的
     * relativePath/parentPath 加上前缀后迁入父级，仅删除子文件夹记录，不触碰原始文件与进度。
     * 直接写库，不写撤销日志、不发撤销提示。
     */
    suspend fun mergeGroupIntoParent(
        parentSourcePath: String,
        nowMs: Long = System.currentTimeMillis(),
    ): FolderOrganizationResult = try {
        val parentPath = MediaFolderTree.normalizePath(parentSourcePath)
        mergeIntoParent(parentPath, nowMs, undoScope = null) ?: FolderOrganizationResult()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        AppLog.e(TAG, "合并文件夹失败 parentSourcePath=$parentSourcePath", error)
        FolderOrganizationResult(
            success = false,
            failureReason = FolderOrganizationFailure.DATABASE_ERROR,
        )
    }

    /**
     * 目录页可逆合并到父级：注入撤销仓库时整体在单次事务内执行并记录撤销日志，
     * 没有子文件夹或目标不可用时短路不写日志；未注入撤销仓库时走直写路径。
     */
    suspend fun mergeGroupIntoParentReversible(
        parentSourcePath: String,
        nowMs: Long = System.currentTimeMillis(),
    ): FolderOrganizationResult {
        val parentPath = MediaFolderTree.normalizePath(parentSourcePath)
        val undo = undoRepository
        val strings = summaryStrings
        return if (undo != null && strings != null) {
            mergeWithUndo(parentPath, nowMs, undo, strings)
        } else {
            mergeGroupIntoParent(parentSourcePath, nowMs)
        }
    }

    private suspend fun mergeWithUndo(
        parentPath: String,
        nowMs: Long,
        undoRepository: UndoRepository,
        summaryStrings: UndoSummaryStrings,
    ): FolderOrganizationResult {
        return try {
            val allFolders = folderDao.getAll()
            val initialChildren = findChildren(allFolders, parentPath)
            if (initialChildren.isEmpty()) return FolderOrganizationResult()
            val itemsMoved = initialChildren.sumOf { child -> mediaItemDao.getByFolder(child.id).size }
            val targetName = allFolders.firstOrNull { folder ->
                MediaFolderTree.normalizePath(folder.sourcePath) == parentPath
            }?.name ?: ImportedFolderOrganizationPolicy.mergeTargetName(parentPath)
            val summary = summaryStrings.plural(
                R.plurals.folder_undo_merge_success_format,
                initialChildren.size,
                initialChildren.size,
                itemsMoved,
                targetName,
            )
            undoRepository.perform(
                summary = summary,
                action = ACTION_MERGE_FOLDER_INTO_PARENT,
            ) {
                val result = mergeIntoParent(parentPath, nowMs, undoScope = this)
                    ?: abortMerge(FolderOrganizationResult())
                if (!result.success) abortMerge(result)
                result
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (aborted: MergeAborted) {
            aborted.result
        } catch (error: Exception) {
            AppLog.e(TAG, "合并文件夹失败 parentSourcePath=$parentPath", error)
            FolderOrganizationResult(
                success = false,
                failureReason = FolderOrganizationFailure.DATABASE_ERROR,
            )
        }
    }

    /**
     * 合并共用写核：有子文件夹时在可选撤销作用域内捕获子文件夹整行、迁移条目整行与新建父级下的
     * media_tags 前像并登记新增父文件夹主键，随后迁移条目并删除子文件夹记录；无子文件夹返回 null。
     */
    private suspend fun mergeIntoParent(
        parentPath: String,
        nowMs: Long,
        undoScope: UndoScope?,
    ): FolderOrganizationResult? {
        val allFolders = folderDao.getAll()
        val children = findChildren(allFolders, parentPath)
        if (children.isEmpty()) return null
        val childItems = children.associateWith { child -> mediaItemDao.getByFolder(child.id) }
        val movedItemIds = childItems.values.flatten().map { item -> item.id }
        if (undoScope != null) {
            undoScope.captureDeletedByIds(UndoTable.IMPORTED_FOLDERS, "id", children.map { child -> child.id })
            undoScope.captureUpdatedMediaItems(movedItemIds)
        }
        val existingParent = allFolders.firstOrNull { folder ->
            MediaFolderTree.normalizePath(folder.sourcePath) == parentPath
        }
        val parentOutcome = resolveParentFolder(existingParent, parentPath, nowMs) ?: return FolderOrganizationResult(
            success = false,
            failureReason = FolderOrganizationFailure.TARGET_UNAVAILABLE,
        )
        if (undoScope != null && parentOutcome.createdId != null) {
            undoScope.noteInserted(UndoTable.IMPORTED_FOLDERS, primaryKey = parentOutcome.createdId)
            undoScope.captureDeletedByIds(UndoTable.MEDIA_TAGS, "mediaId", movedItemIds)
        }
        val moved = moveChildrenIntoParent(children, childItems, parentOutcome.folder, parentPath)
        return FolderOrganizationResult(
            foldersChanged = children.size,
            itemsMoved = moved,
            targetName = parentOutcome.folder.name,
            success = true,
        )
    }

    private suspend fun resolveParentFolder(
        existingParent: ImportedFolderEntity?,
        parentPath: String,
        nowMs: Long,
    ): ParentOutcome? {
        if (existingParent != null) return ParentOutcome(folder = existingParent, createdId = null)
        val targetName = ImportedFolderOrganizationPolicy.mergeTargetName(parentPath)
        val insertedId = folderDao.insert(
            ImportedFolderEntity(name = targetName, sourcePath = parentPath, importedAt = nowMs),
        )
        if (insertedId != -1L) {
            return ParentOutcome(
                folder = ImportedFolderEntity(id = insertedId, name = targetName, sourcePath = parentPath, importedAt = nowMs),
                createdId = insertedId,
            )
        }
        val existing = folderDao.getBySourcePath(parentPath) ?: return null
        return ParentOutcome(folder = existing, createdId = null)
    }

    private fun findChildren(
        allFolders: List<ImportedFolderEntity>,
        parentPath: String,
    ): List<ImportedFolderEntity> = allFolders.filter { folder ->
        val source = MediaFolderTree.normalizePath(folder.sourcePath)
        source.isNotEmpty() && ImportedFolderOrganizationPolicy.parentGroupKey(source) == parentPath
    }

    private suspend fun moveChildrenIntoParent(
        children: List<ImportedFolderEntity>,
        childItems: Map<ImportedFolderEntity, List<MediaItemEntity>>,
        parentFolder: ImportedFolderEntity,
        parentPath: String,
    ): Int {
        var moved = 0
        children.forEach { child ->
            val items = childItems[child].orEmpty()
            items.forEach { item ->
                val (newRelative, newParent) = ImportedFolderOrganizationPolicy.mergedItemPaths(
                    parentSourcePath = parentPath,
                    childSourcePath = child.sourcePath,
                    relativePath = item.relativePath,
                    parentPath = item.parentPath,
                )
                mediaItemDao.moveToFolder(
                    id = item.id,
                    folderId = parentFolder.id,
                    relativePath = newRelative,
                    parentPath = newParent,
                )
                moved++
            }
            folderDao.deleteFolderRow(child.id)
        }
        return moved
    }

    /**
     * 把已导入父文件夹按第一层子目录拆分为多个独立导入文件夹：每个子目录复用/新建文件夹并迁入其条目，
     * 父文件夹根目录直属条目保持不动；父文件夹搬空后删除空记录。不触碰原始文件与进度。
     */
    suspend fun expandFolderIntoChildren(
        folderId: Long,
        nowMs: Long = System.currentTimeMillis(),
    ): FolderOrganizationResult {
        return try {
            val folder = folderDao.getById(folderId)
                ?: return FolderOrganizationResult(
                    success = false,
                    failureReason = FolderOrganizationFailure.NOT_FOUND,
                )
            val items = mediaItemDao.getByFolder(folderId)
            val childNames = ImportedFolderOrganizationPolicy.directChildSubfolderNames(
                items.map { it.relativePath },
            )
            if (childNames.isEmpty()) return FolderOrganizationResult()
            var createdOrReused = 0
            var moved = 0
            childNames.forEach { childName ->
                val childSourcePath = ImportedFolderOrganizationPolicy.pathKey(
                    folder.sourcePath,
                    childName,
                )
                val existing = folderDao.getBySourcePath(childSourcePath)
                val childFolderId = existing?.id ?: run {
                    val inserted = folderDao.insert(
                        ImportedFolderEntity(
                            name = childName,
                            sourcePath = childSourcePath,
                            importedAt = nowMs,
                        ),
                    )
                    if (inserted != -1L) inserted else folderDao.getBySourcePath(childSourcePath)?.id
                } ?: return@forEach
                createdOrReused++
                items.forEach { item ->
                    val split = ImportedFolderOrganizationPolicy.splitItemPaths(
                        childName = childName,
                        relativePath = item.relativePath,
                        parentPath = item.parentPath,
                    ) ?: return@forEach
                    mediaItemDao.moveToFolder(
                        id = item.id,
                        folderId = childFolderId,
                        relativePath = split.first,
                        parentPath = split.second,
                    )
                    moved++
                }
            }
            if (mediaItemDao.getByFolder(folderId).isEmpty()) {
                folderDao.deleteFolderRow(folderId)
            }
            FolderOrganizationResult(
                foldersChanged = createdOrReused,
                itemsMoved = moved,
                success = true,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AppLog.e(TAG, "拆分文件夹失败 folderId=$folderId", error)
            FolderOrganizationResult(
                success = false,
                failureReason = FolderOrganizationFailure.DATABASE_ERROR,
            )
        }
    }

    /**
     * 仅更新媒体库中的文件夹显示名称，不改 sourcePath、媒体条目、进度、收藏与标签。
     * 非法 id 返回 NotFound；名称经 FolderAliasPolicy 校验，非法返回 Invalid；更新行数非正或异常返回 Failure。
     */
    suspend fun renameFolder(folderId: Long, newName: String): FolderRenameResult {
        if (folderId <= 0L) return FolderRenameResult.NotFound
        val validation = FolderAliasPolicy.validateAlias(newName)
        if (validation != null) return FolderRenameResult.Invalid(validation)
        val normalized = FolderAliasPolicy.normalizeAlias(newName)
        return try {
            val existing = folderDao.getById(folderId) ?: return FolderRenameResult.NotFound
            if (existing.name == normalized) return FolderRenameResult.Success
            if (folderDao.updateName(folderId, normalized) > 0) {
                FolderRenameResult.Success
            } else {
                FolderRenameResult.Failure
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            AppLog.w(TAG, "重命名文件夹失败 folderId=$folderId", error)
            FolderRenameResult.Failure
        }
    }

    private fun abortMerge(result: FolderOrganizationResult): Nothing = throw MergeAborted(result)

    private class MergeAborted(val result: FolderOrganizationResult) : RuntimeException()

    private data class ParentOutcome(
        val folder: ImportedFolderEntity,
        val createdId: Long?,
    )

    private companion object {
        const val TAG = "MediaRepository"
        const val ACTION_MERGE_FOLDER_INTO_PARENT = "merge_folder_into_parent"
    }
}
