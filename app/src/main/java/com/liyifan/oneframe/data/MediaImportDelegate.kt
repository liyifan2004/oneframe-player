/*
[INPUT]: 依赖同包 ImportedFolderDao、MediaItemDao、ImportedFolderEntity、MediaItemEntity、ImportTaskState、ImportCancellationSignal、ImportProgressCallback、ImportTaskTracker、ImportTaskRunner、MediaResumeLedger；依赖 domain（PlannedImportFolder、ImportSummary）、kotlinx.coroutines（CoroutineScope、StateFlow）
[OUTPUT]: 导出 internal 类 MediaImportDelegate（state、start、cancel、consume、importFolders）
[POS]: data 层批量导入委托。importFolders 在单次 folderDao.runImportTransaction 事务内落库文件夹与条目并统计 ImportSummary，按 pathKey 经 MediaResumeLedger 恢复进度/收藏/隐藏/标签；每个文件夹与条目边界检查取消令牌，取消时抛出 CancellationException 使事务整体回滚；通过 onProgress 上报已完成文件夹数与总数；后台导入经 ImportTaskRunner 在应用级作用域执行并暴露终态供页面消费。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import com.liyifan.oneframe.domain.ImportSummary
import com.liyifan.oneframe.domain.PlannedImportFolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

internal class MediaImportDelegate(
    private val folderDao: ImportedFolderDao,
    private val mediaItemDao: MediaItemDao,
    private val resumeLedger: MediaResumeLedger,
    externalScope: CoroutineScope,
) {
    private val importTaskTracker = ImportTaskTracker()

    private val importTaskRunner = ImportTaskRunner(
        scope = externalScope,
        tracker = importTaskTracker,
        execute = { plans, cancellation, onProgress ->
            importFolders(
                plans = plans,
                cancellation = cancellation,
                onProgress = onProgress,
            )
        },
    )

    /** 后台导入任务状态：进行中进度、成功汇总与来源路径、失败详情或已取消；终态保留到页面消费。 */
    val state: StateFlow<ImportTaskState> = importTaskRunner.state

    fun start(plans: List<PlannedImportFolder>): Boolean = importTaskRunner.start(plans)

    /** 请求取消当前运行中的导入任务，事务整体回滚并写入 Cancelled 终态。 */
    fun cancel(): Boolean = importTaskRunner.cancel()

    fun consume(expected: ImportTaskState): Boolean = importTaskRunner.consume(expected)

    suspend fun importFolders(
        plans: List<PlannedImportFolder>,
        nowMs: Long = System.currentTimeMillis(),
        cancellation: ImportCancellationSignal? = null,
        onProgress: ImportProgressCallback? = null,
    ): ImportSummary = folderDao.runImportTransaction {
        cancellation?.throwIfCancelled()
        val totalFolders = plans.count { it.items.isNotEmpty() }
        onProgress?.invoke(0, totalFolders)
        var foldersImported = 0
        var foldersReused = 0
        var filesImported = 0
        var filesSkipped = 0
        var completedFolders = 0
        for (plan in plans) {
            cancellation?.throwIfCancelled()
            if (plan.items.isEmpty()) continue
            val folderCounts = importFolderPlan(plan, nowMs, cancellation) ?: continue
            if (folderCounts.folderInserted) {
                foldersImported++
            } else {
                foldersReused++
            }
            filesImported += folderCounts.filesImported
            filesSkipped += folderCounts.filesSkipped
            completedFolders++
            onProgress?.invoke(completedFolders, totalFolders)
        }
        cancellation?.throwIfCancelled()
        ImportSummary(
            foldersImported = foldersImported,
            foldersReused = foldersReused,
            filesImported = filesImported,
            filesSkipped = filesSkipped,
        )
    }

    private suspend fun importFolderPlan(
        plan: PlannedImportFolder,
        nowMs: Long,
        cancellation: ImportCancellationSignal?,
    ): ImportFolderCounts? {
        val insertedFolderId = folderDao.insert(
            ImportedFolderEntity(
                name = plan.name,
                sourcePath = plan.sourcePath,
                importedAt = nowMs,
            ),
        )
        val folderInserted = insertedFolderId != -1L
        val folderId = if (folderInserted) {
            insertedFolderId
        } else {
            folderDao.getBySourcePath(plan.sourcePath)?.id ?: return null
        }
        val entities = plan.items.map { item ->
            cancellation?.throwIfCancelled()
            MediaItemEntity(
                folderId = folderId,
                uri = item.candidate.uri,
                title = item.candidate.title,
                fileName = item.fileName,
                mediaType = item.candidate.mediaType,
                durationMs = item.candidate.durationMs,
                sizeBytes = item.candidate.sizeBytes,
                relativePath = item.relativePath,
                parentPath = item.parentPath,
                addedAt = nowMs,
            )
        }
        cancellation?.throwIfCancelled()
        val rowIds = mediaItemDao.insertAll(entities)
        cancellation?.throwIfCancelled()
        val importedCount = rowIds.count { it != -1L }
        resumeLedger.restoreImportedItemStates(
            sourcePath = plan.sourcePath,
            entities = entities,
            rowIds = rowIds,
            nowMs = nowMs,
        )
        cancellation?.throwIfCancelled()
        return ImportFolderCounts(
            folderInserted = folderInserted,
            filesImported = importedCount,
            filesSkipped = entities.size - importedCount,
        )
    }

    private data class ImportFolderCounts(
        val folderInserted: Boolean,
        val filesImported: Int,
        val filesSkipped: Int,
    )
}
