/*
[INPUT]: 依赖同包 ImportedFolderDao、MediaItemDao、TagDao、MediaResumeStateDao、MediaResumeStateEntity、MediaItemEntity、TagEntity、MediaTagCrossRef、MediaTagName；依赖 data.undo（UndoScope、UndoRowKey、UndoTable）、domain.ImportedFolderOrganizationPolicy/TagPolicy、util.AppLog 与 kotlinx.coroutines.CancellationException
[OUTPUT]: 导出 internal 类 MediaResumeLedger（restoreImportedItemStates、loadResumeStates、restoreTagNames、persistResumeStates、resolvePersistPathKeys、existingPathKeys、captureResumeLedgerChanges(scope, items)）
[POS]: data 层移除恢复账本委托。导入时按 pathKey 恢复进度/收藏/隐藏/已看完标记/标签；删除文件夹与移除媒体前持久化账本快照；buildResumeStateEntries 以单一的「条目 → (pathKey, MediaResumeStateEntity)」推导供 resolvePersistPathKeys 与 persistResumeStates 共用，existingPathKeys 查询已存在键供撤销事务在写入前捕获前像与新增主键；标签读取失败记录 AppLog 并降级为空快照，账本写入异常默认记录 AppLog 不向调用方抛出，propagateFailure 为 true 时向上抛出使撤销事务回滚。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import com.liyifan.oneframe.data.undo.UndoRowKey
import com.liyifan.oneframe.data.undo.UndoScope
import com.liyifan.oneframe.data.undo.UndoTable
import com.liyifan.oneframe.domain.ImportedFolderOrganizationPolicy
import com.liyifan.oneframe.domain.TagPolicy
import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.CancellationException

internal class MediaResumeLedger(
    private val folderDao: ImportedFolderDao,
    private val mediaItemDao: MediaItemDao,
    private val tagDao: TagDao?,
    private val resumeStateDao: MediaResumeStateDao?,
) {
    /** 在导入事务内按 sourcePath 与 relativePath 组成的 pathKey 恢复条目进度、收藏、隐藏与标签。 */
    suspend fun restoreImportedItemStates(
        sourcePath: String,
        entities: List<MediaItemEntity>,
        rowIds: List<Long>,
        nowMs: Long,
    ) {
        if (resumeStateDao == null) return
        val keys = entities.map { entity ->
            ImportedFolderOrganizationPolicy.pathKey(sourcePath, entity.relativePath)
        }
        val restoredStates = loadResumeStates(keys)
        entities.forEachIndexed { index, entity ->
            val rowId = rowIds.getOrNull(index) ?: -1L
            if (rowId == -1L) return@forEachIndexed
            val state = restoredStates[
                ImportedFolderOrganizationPolicy.pathKey(sourcePath, entity.relativePath),
            ] ?: return@forEachIndexed
            try {
                mediaItemDao.applyResumeState(
                    id = rowId,
                    state = MediaResumeStateFields(
                        positionMs = state.positionMs,
                        lastPlayedAt = state.lastPlayedAt,
                        isFavorite = state.isFavorite,
                        isHidden = state.isHidden,
                        isWatchedCompleted = state.isWatchedCompleted,
                    ),
                )
                restoreTagNames(rowId, state.tagNames, nowMs)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AppLog.w(
                    TAG,
                    "导入恢复进度失败 mediaId=$rowId relativePath=${entity.relativePath}",
                    error,
                )
            }
        }
    }

    private suspend fun loadResumeStates(keys: List<String>): Map<String, MediaResumeStateEntity> {
        val dao = resumeStateDao ?: return emptyMap()
        val distinct = keys.distinct().filter { it.isNotBlank() }
        if (distinct.isEmpty()) return emptyMap()
        val result = HashMap<String, MediaResumeStateEntity>()
        distinct.chunked(400).forEach { chunk ->
            dao.getByPathKeys(chunk).forEach { result[it.pathKey] = it }
        }
        return result
    }

    private suspend fun restoreTagNames(mediaId: Long, rawTagNames: String, nowMs: Long) {
        val dao = tagDao ?: return
        val names = rawTagNames.split('\n')
            .map { TagPolicy.normalizeName(it) }
            .filter { it.isNotEmpty() && TagPolicy.isValidName(it) }
            .distinct()
        if (names.isEmpty()) return
        names.forEach { name ->
            val existing = dao.getByName(name)
            val tagId = existing?.id ?: dao.insertTag(
                TagEntity(name = name, createdAt = nowMs),
            ).takeIf { it != -1L } ?: dao.getByName(name)?.id
            if (tagId != null && tagId > 0L) {
                dao.insertCrossRefs(listOf(MediaTagCrossRef(mediaId = mediaId, tagId = tagId)))
            }
        }
    }

    /** 返回 persistResumeStates 将为这些条目写入的恢复账本 pathKey（与写入共用同一推导、去重并保序）。 */
    suspend fun resolvePersistPathKeys(items: List<MediaItemEntity>): List<String> = buildResumeStateEntries(items = items, nowMs = 0L, includeTagNames = false)
        .map { (pathKey, _) -> pathKey }
        .distinct()

    /** 按 400 分块返回已存在的恢复账本 pathKey 集合。 */
    suspend fun existingPathKeys(pathKeys: Collection<String>): Set<String> {
        val dao = resumeStateDao ?: return emptySet()
        val distinct = pathKeys.distinct().filter { it.isNotBlank() }
        if (distinct.isEmpty()) return emptySet()
        val existing = HashSet<String>()
        distinct.chunked(PATH_KEY_QUERY_CHUNK_SIZE).forEach { chunk ->
            dao.getByPathKeys(chunk).forEach { state -> existing += state.pathKey }
        }
        return existing
    }

    /**
     * 在删除文件夹与移除媒体前，将条目进度、收藏、隐藏、已看完标记与标签名称写入账本供重新导入恢复。
     * propagateFailure 为 true 时账本写入异常向上抛出，使调用方的撤销事务整体回滚且不产生撤销记录。
     */
    suspend fun persistResumeStates(
        items: List<MediaItemEntity>,
        nowMs: Long,
        propagateFailure: Boolean = false,
    ) {
        val dao = resumeStateDao ?: return
        val states = buildResumeStateEntries(items = items, nowMs = nowMs, includeTagNames = true)
            .map { (_, state) -> state }
        if (states.isEmpty()) return
        writeResumeStates(dao, states, propagateFailure)
    }

    private suspend fun writeResumeStates(
        dao: MediaResumeStateDao,
        states: List<MediaResumeStateEntity>,
        propagateFailure: Boolean,
    ) {
        try {
            dao.upsertAll(states)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (propagateFailure) throw error
            AppLog.e(TAG, "持久化恢复账本失败 count=${states.size}", error)
        }
    }

    /** 在撤销事务内捕获恢复账本前像并登记将新增的账本主键；供批量移除与可撤销删除文件夹复用。 */
    suspend fun captureResumeLedgerChanges(scope: UndoScope, items: List<MediaItemEntity>) {
        val pathKeys = resolvePersistPathKeys(items)
        if (pathKeys.isEmpty()) return
        val existingKeys = existingPathKeys(pathKeys)
        if (existingKeys.isNotEmpty()) {
            scope.captureUpdatedByKeys(
                UndoTable.MEDIA_RESUME_STATES,
                existingKeys.map { key -> UndoRowKey.ofText("pathKey", key) },
            )
        }
        pathKeys.filterNot { key -> key in existingKeys }.forEach { key ->
            scope.noteInsertedByKey(UndoTable.MEDIA_RESUME_STATES, UndoRowKey.ofText("pathKey", key))
        }
    }

    /** 共享的账本条目推导：条目 → (pathKey, MediaResumeStateEntity)，捕获与写入共用同一路径键与快照规则。 */
    private suspend fun buildResumeStateEntries(
        items: List<MediaItemEntity>,
        nowMs: Long,
        includeTagNames: Boolean,
    ): List<Pair<String, MediaResumeStateEntity>> {
        if (resumeStateDao == null || items.isEmpty()) return emptyList()
        val foldersById = items.map { it.folderId }.distinct().associateWith { folderId ->
            folderDao.getById(folderId)?.sourcePath.orEmpty()
        }
        val tagNamesByMedia = if (includeTagNames) loadTagNamesByMedia(items.size) else emptyMap()
        return items.mapNotNull { item ->
            val sourcePath = foldersById[item.folderId].orEmpty()
            val key = ImportedFolderOrganizationPolicy.pathKey(sourcePath, item.relativePath)
            if (key.isBlank()) return@mapNotNull null
            val state = MediaResumeStateEntity(
                pathKey = key,
                positionMs = item.positionMs,
                lastPlayedAt = item.lastPlayedAt,
                isFavorite = item.isFavorite,
                isHidden = item.isHidden,
                tagNames = tagNamesByMedia[item.id].orEmpty().joinToString("\n"),
                isWatchedCompleted = item.isWatchedCompleted,
                updatedAt = nowMs,
            )
            key to state
        }
    }

    private suspend fun loadTagNamesByMedia(itemCount: Int): Map<Long, List<String>> {
        val dao = tagDao ?: return emptyMap()
        val tagRows = try {
            dao.getAllMediaTagNames()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AppLog.w(TAG, "读取媒体标签快照失败 count=$itemCount", error)
            emptyList()
        }
        return tagRows.groupBy({ it.mediaId }, { it.name })
    }

    private companion object {
        const val TAG = "MediaRepository"
        const val PATH_KEY_QUERY_CHUNK_SIZE = 400
    }
}
