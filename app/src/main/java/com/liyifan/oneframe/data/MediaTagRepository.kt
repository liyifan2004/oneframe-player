/*
[INPUT]: 依赖同包的 TagDao、TagEntity、MediaTagCrossRef、UndoSummaryStrings、MediaUndoSupport（abortBool）与 R.plurals.tag_undo_delete_success_format、R.string.tag_undo_merge_success_format；依赖 data.undo（UndoRepository、UndoScope、UndoPrecondition、UndoOperation、UndoRowKey、UndoTable、UndoValue、UndoPayload）；依赖 domain 的 MediaTagPair、TagSummary、TagPolicy、TagNameError、TagMergeError；依赖 android.database.sqlite.SQLiteConstraintException；依赖 kotlinx.coroutines.flow.Flow、flowOf、map 与 java.util.Locale
[OUTPUT]: 导出 TagWriteResult（成功返回标签实体，其余区分空名/超长/非法字符/重名/未找到）、TagMergeResult（成功含来源媒体数与新增归入数，其余区分同标签/来源缺失/目标缺失/失败）、MediaTagRepository（标签摘要观察、全部媒体标签关联对观察、按媒体查询标签 id、标签新建/重命名/删除/合并、可逆删除 deleteTagReversible 与可逆合并 mergeTagsReversible、媒体标签批量关联/取消关联/覆盖设置；伴生常量 ACTION_DELETE_TAG、ACTION_MERGE_TAG 与失败原因码 FAILURE_REASON_TAG_NAME_TAKEN）与包内分块常量 TAG_QUERY_CHUNK_SIZE、TAG_INSERT_CHUNK_SIZE
[POS]: data 层的标签读写边界。由 MediaRepository 持有并暴露为 tags，并注入同一撤销仓库与撤销文案提供者；委托 TagDao 完成持久化，经 TagPolicy 规范化与校验标签名并判定合并前置；注入撤销仓库时注册 delete_tag 与 merge_tag 的撤销前校验，载荷中任一 tags 删除前像存在同名但不同 id 的标签即返回 FAILURE_REASON_TAG_NAME_TAKEN 拒绝撤销（恢复使用 INSERT OR REPLACE 会覆盖同名新标签并级联删除其关联）；可逆删除与可逆合并未注入撤销仓库时回落直写方法，注入时在单次 perform 事务内捕获前像、登记合并真正新增的目标关联并写撤销日志；未注入 TagDao 时观察流返回空列表、按媒体查询返回空集合、写操作抛出缺失错误。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import android.database.sqlite.SQLiteConstraintException
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.undo.UndoOperation
import com.liyifan.oneframe.data.undo.UndoPayload
import com.liyifan.oneframe.data.undo.UndoPrecondition
import com.liyifan.oneframe.data.undo.UndoRepository
import com.liyifan.oneframe.data.undo.UndoRowKey
import com.liyifan.oneframe.data.undo.UndoTable
import com.liyifan.oneframe.data.undo.UndoValue
import com.liyifan.oneframe.domain.MediaTagPair
import com.liyifan.oneframe.domain.TagMergeError
import com.liyifan.oneframe.domain.TagNameError
import com.liyifan.oneframe.domain.TagPolicy
import com.liyifan.oneframe.domain.TagSummary
import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.util.Locale

/** 单条 SQL 的 IN 绑定参数上限留出余量（SQLite 默认 999）。 */
internal const val TAG_QUERY_CHUNK_SIZE = 900

/** 单次批量关联插入的分块大小，控制内存峰值。 */
internal const val TAG_INSERT_CHUNK_SIZE = 500

sealed interface TagWriteResult {
    data class Success(val tag: TagEntity) : TagWriteResult
    data object EmptyName : TagWriteResult
    data object TooLong : TagWriteResult
    data object InvalidCharacter : TagWriteResult
    data object DuplicateName : TagWriteResult
    data object NotFound : TagWriteResult
}

sealed interface TagMergeResult {
    /** 合并成功：sourceMediaCount 为来源原有媒体数，addedMediaCount 为新归入目标的媒体数。 */
    data class Success(
        val sourceMediaCount: Int,
        val addedMediaCount: Int,
    ) : TagMergeResult

    data object SameTag : TagMergeResult
    data object SourceNotFound : TagMergeResult
    data object TargetNotFound : TagMergeResult
    data object Failure : TagMergeResult
}

class MediaTagRepository(
    private val tagDao: TagDao? = null,
    private val undoRepository: UndoRepository? = null,
    private val undoSummaryStrings: UndoSummaryStrings? = null,
) {
    init {
        undoRepository?.let { undo ->
            val precondition = UndoPrecondition { payload -> verifyTagUndoPrecondition(payload) }
            undo.registerUndoPrecondition(ACTION_DELETE_TAG, precondition)
            undo.registerUndoPrecondition(ACTION_MERGE_TAG, precondition)
        }
    }

    /** 观察全部标签摘要并按名称自然序排序；未注入标签 DAO 时返回空列表流。 */
    fun observeSummaries(): Flow<List<TagSummary>> = tagDao?.observeSummaries()?.map(TagPolicy::sortSummaries) ?: flowOf(emptyList<TagSummary>())

    /** 观察全部媒体-标签关联对，供目录页按标签响应式过滤；未注入标签 DAO 时返回空列表流。 */
    fun observeMediaTagPairs(): Flow<List<MediaTagPair>> = tagDao?.observeAllMediaTagPairs() ?: flowOf(emptyList<MediaTagPair>())

    /** 查询每个媒体已关联的标签 id 集合；空集合早返回，不访问数据库。 */
    suspend fun getTagIdsForMedia(mediaIds: Collection<Long>): Map<Long, Set<Long>> {
        val uniqueIds = mediaIds.distinct()
        if (uniqueIds.isEmpty()) return emptyMap()
        val dao = tagDao ?: return uniqueIds.associateWith { emptySet<Long>() }
        val result: MutableMap<Long, Set<Long>> =
            uniqueIds.associateWithTo(LinkedHashMap()) { emptySet<Long>() }
        for (chunk in uniqueIds.chunked(TAG_QUERY_CHUNK_SIZE)) {
            for (ref in dao.getCrossRefsForMedia(chunk)) {
                result[ref.mediaId] = result[ref.mediaId].orEmpty() + ref.tagId
            }
        }
        return result
    }

    /** 新建标签：规范化并校验名称，重名返回 DuplicateName，成功后返回带 id 的实体。 */
    suspend fun createTag(rawName: String): TagWriteResult {
        val validation = TagPolicy.validateName(rawName)
        if (validation != null) return validation.toTagWriteResult()
        val dao = requireTagDao()
        val name = TagPolicy.normalizeName(rawName)
        if (dao.getByName(name) != null) return TagWriteResult.DuplicateName
        val entity = TagEntity(name = name, createdAt = System.currentTimeMillis())
        val id = dao.insertTag(entity)
        if (id == -1L) return TagWriteResult.DuplicateName
        return TagWriteResult.Success(entity.copy(id = id))
    }

    /** 重命名标签：规范化并校验名称，重名返回 DuplicateName，标签不存在返回 NotFound。 */
    suspend fun renameTag(tagId: Long, rawName: String): TagWriteResult {
        val validation = TagPolicy.validateName(rawName)
        if (validation != null) return validation.toTagWriteResult()
        val dao = requireTagDao()
        val existing = dao.getById(tagId) ?: return TagWriteResult.NotFound
        val name = TagPolicy.normalizeName(rawName)
        if (name == existing.name) return TagWriteResult.Success(existing)
        val duplicate = dao.getByName(name)
        if (duplicate != null && duplicate.id != tagId) return TagWriteResult.DuplicateName
        return try {
            dao.updateName(tagId, name)
            TagWriteResult.Success(existing.copy(name = name))
        } catch (_: SQLiteConstraintException) {
            TagWriteResult.DuplicateName
        }
    }

    /** 删除标签并级联清理媒体关联；标签不存在返回 false。 */
    suspend fun deleteTag(tagId: Long): Boolean = requireTagDao().deleteTag(tagId) > 0

    /**
     * 可逆删除标签：标签不存在返回 false 且不写撤销日志；未注入撤销仓库时回落 deleteTag；
     * 注入时在单次 perform 事务内先捕获标签行与全部媒体关联前像再删除，删除行数为 0 时回滚且不写日志；
     * 写库异常向上抛出。
     */
    suspend fun deleteTagReversible(tagId: Long): Boolean {
        val undo = undoRepository ?: return deleteTag(tagId)
        val dao = requireTagDao()
        val tag = dao.getById(tagId) ?: return false
        val mediaCount = dao.countCrossRefsForTag(tagId)
        val summary = deleteSummaryText(requireUndoSummaryStrings(undoSummaryStrings), tag, mediaCount)
        return try {
            undo.perform(summary = summary, action = ACTION_DELETE_TAG) {
                captureDeleted(UndoTable.TAGS, "id = ?", listOf(tagId))
                captureDeleted(UndoTable.MEDIA_TAGS, "tagId = ?", listOf(tagId))
                val deleted = dao.deleteTag(tagId)
                if (deleted <= 0) abortBool(false)
                true
            }
        } catch (aborted: BoolUndoAbort) {
            aborted.result
        }
    }

    /**
     * 将来源标签合并到目标标签：来源的全部媒体关联去重后归入目标，随后删除来源标签。
     * 校验同 id 与来源/目标存在性；事务内来源或目标消失时返回 Failure。
     */
    suspend fun mergeTags(sourceId: Long, targetId: Long): TagMergeResult {
        val dao = requireTagDao()
        when (TagPolicy.validateMerge(sourceId, targetId, dao.getSummaries())) {
            TagMergeError.SAME_TAG -> return TagMergeResult.SameTag
            TagMergeError.SOURCE_NOT_FOUND -> return TagMergeResult.SourceNotFound
            TagMergeError.TARGET_NOT_FOUND -> return TagMergeResult.TargetNotFound
            null -> Unit
        }
        val stats = dao.mergeTag(sourceId, targetId) ?: return TagMergeResult.Failure
        return TagMergeResult.Success(
            sourceMediaCount = stats.sourceMediaCount,
            addedMediaCount = stats.addedMediaCount,
        )
    }

    /**
     * 可逆合并标签：校验与返回类型同 mergeTags；未注入撤销仓库时回落 mergeTags；
     * 注入时在单次 perform 事务内捕获来源标签行与来源媒体关联前像，只对合并新增的目标关联登记新增主键，
     * 再执行合并；事务内合并返回 null 时抛内部中断异常回滚并返回 Failure，写库异常向上抛出。
     */
    suspend fun mergeTagsReversible(sourceId: Long, targetId: Long): TagMergeResult {
        val undo = undoRepository ?: return mergeTags(sourceId, targetId)
        val dao = requireTagDao()
        return when (val plan = prepareMergePlan(dao, sourceId, targetId)) {
            is MergePlan.Rejected -> plan.result
            is MergePlan.Ready -> mergeWithUndo(undo, dao, plan, requireUndoSummaryStrings(undoSummaryStrings))
        }
    }

    private suspend fun prepareMergePlan(dao: TagDao, sourceId: Long, targetId: Long): MergePlan {
        val validation = TagPolicy.validateMerge(sourceId, targetId, dao.getSummaries())
        if (validation != null) return MergePlan.Rejected(validation.toMergeResult())
        val source = dao.getById(sourceId)
        val target = dao.getById(targetId)
        return when {
            source == null -> MergePlan.Rejected(TagMergeResult.SourceNotFound)
            target == null -> MergePlan.Rejected(TagMergeResult.TargetNotFound)
            else -> MergePlan.Ready(source, target)
        }
    }

    private suspend fun mergeWithUndo(
        undo: UndoRepository,
        dao: TagDao,
        plan: MergePlan.Ready,
        strings: UndoSummaryStrings,
    ): TagMergeResult {
        val summary = mergeSummaryText(strings, plan.source.name, plan.target.name)
        return try {
            undo.perform(summary = summary, action = ACTION_MERGE_TAG) {
                captureDeleted(UndoTable.TAGS, "id = ?", listOf(plan.source.id))
                captureDeleted(UndoTable.MEDIA_TAGS, "tagId = ?", listOf(plan.source.id))
                val addedMediaIds = dao.getMediaIdsOnlyInSourceTag(plan.source.id, plan.target.id)
                addedMediaIds.forEach { mediaId ->
                    noteInsertedByKey(
                        UndoTable.MEDIA_TAGS,
                        UndoRowKey.of("mediaId" to mediaId, "tagId" to plan.target.id),
                    )
                }
                val stats = dao.mergeTag(plan.source.id, plan.target.id)
                    ?: throw TagMergeUndoAbort("mergeTag returned null")
                TagMergeResult.Success(
                    sourceMediaCount = stats.sourceMediaCount,
                    addedMediaCount = stats.addedMediaCount,
                )
            }
        } catch (aborted: TagMergeUndoAbort) {
            AppLog.w("MediaTagRepository", "reversible tag merge aborted: ${aborted.message}")
            TagMergeResult.Failure
        }
    }

    /** 为多个媒体添加同一标签：媒体 id 去重、空集合早返回、重复关联由 IGNORE 忽略，返回新增关联数。 */
    suspend fun addTagToMedia(tagId: Long, mediaIds: Collection<Long>): Int {
        val uniqueIds = mediaIds.distinct()
        if (uniqueIds.isEmpty()) return 0
        val dao = requireTagDao()
        val refs = uniqueIds.map { mediaId -> MediaTagCrossRef(mediaId = mediaId, tagId = tagId) }
        return dao.insertCrossRefs(refs).count { rowId -> rowId != -1L }
    }

    /** 从多个媒体移除同一标签：媒体 id 去重、空集合早返回，返回移除的关联数。 */
    suspend fun removeTagFromMedia(tagId: Long, mediaIds: Collection<Long>): Int {
        val uniqueIds = mediaIds.distinct()
        if (uniqueIds.isEmpty()) return 0
        val dao = requireTagDao()
        return uniqueIds.chunked(TAG_QUERY_CHUNK_SIZE).sumOf { chunk ->
            dao.deleteCrossRefs(chunk, listOf(tagId))
        }
    }

    /** 覆盖设置多个媒体的标签集合：先清空这些媒体的关联，再批量写入新关联；空媒体集合早返回。 */
    suspend fun setTagsForMedia(mediaIds: Collection<Long>, tagIds: Collection<Long>) {
        val uniqueMediaIds = mediaIds.distinct()
        if (uniqueMediaIds.isEmpty()) return
        val uniqueTagIds = tagIds.distinct()
        val dao = requireTagDao()
        for (chunk in uniqueMediaIds.chunked(TAG_QUERY_CHUNK_SIZE)) {
            dao.deleteCrossRefsByMedia(chunk)
            if (uniqueTagIds.isEmpty()) continue
            val refs = chunk.flatMap { mediaId ->
                uniqueTagIds.map { tagId -> MediaTagCrossRef(mediaId = mediaId, tagId = tagId) }
            }
            for (refChunk in refs.chunked(TAG_INSERT_CHUNK_SIZE)) {
                dao.insertCrossRefs(refChunk)
            }
        }
    }

    private suspend fun verifyTagUndoPrecondition(payload: UndoPayload): String? {
        val dao = tagDao ?: return null
        payload.operations.forEach { operation ->
            if (operation.table != UndoTable.TAGS || operation.operation != UndoOperation.DELETE) return@forEach
            val deletedId = (operation.values[TAG_ID_COLUMN] as? UndoValue.LongValue)?.value ?: return@forEach
            val deletedName = (operation.values[TAG_NAME_COLUMN] as? UndoValue.TextValue)?.value ?: return@forEach
            val existing = dao.getByName(deletedName) ?: return@forEach
            if (existing.id != deletedId) return FAILURE_REASON_TAG_NAME_TAKEN
        }
        return null
    }

    private fun deleteSummaryText(strings: UndoSummaryStrings, tag: TagEntity, mediaCount: Int): String = strings.plural(
        R.plurals.tag_undo_delete_success_format,
        mediaCount,
        tag.name,
        mediaCount,
    )

    private fun mergeSummaryText(strings: UndoSummaryStrings, sourceName: String, targetName: String): String = String.format(
        Locale.getDefault(),
        strings.string(R.string.tag_undo_merge_success_format),
        sourceName,
        targetName,
    )

    private fun requireTagDao(): TagDao = tagDao ?: error("MediaRepository 未注入 TagDao")

    private fun TagNameError.toTagWriteResult(): TagWriteResult = when (this) {
        TagNameError.EMPTY -> TagWriteResult.EmptyName
        TagNameError.TOO_LONG -> TagWriteResult.TooLong
        TagNameError.INVALID_CHARACTER -> TagWriteResult.InvalidCharacter
    }

    companion object {
        /** 撤销日志 action：可逆删除标签。 */
        const val ACTION_DELETE_TAG: String = "delete_tag"

        /** 撤销日志 action：可逆合并标签。 */
        const val ACTION_MERGE_TAG: String = "merge_tag"

        /** 撤销失败原因码：恢复前已存在同名但不同 id 的标签，恢复会覆盖并级联删除它的关联。 */
        const val FAILURE_REASON_TAG_NAME_TAKEN: String = "tag_name_taken"

        private const val TAG_ID_COLUMN = "id"
        private const val TAG_NAME_COLUMN = "name"
    }
}

private sealed interface MergePlan {
    data class Ready(val source: TagEntity, val target: TagEntity) : MergePlan

    data class Rejected(val result: TagMergeResult) : MergePlan
}

private fun TagMergeError.toMergeResult(): TagMergeResult = when (this) {
    TagMergeError.SAME_TAG -> TagMergeResult.SameTag
    TagMergeError.SOURCE_NOT_FOUND -> TagMergeResult.SourceNotFound
    TagMergeError.TARGET_NOT_FOUND -> TagMergeResult.TargetNotFound
}

private class TagMergeUndoAbort(message: String) : RuntimeException(message)
