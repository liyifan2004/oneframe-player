/*
[INPUT]: 依赖同包的 MediaItemDao、TagDao、TagEntity、MediaTagCrossRef、TAG_QUERY_CHUNK_SIZE、TAG_INSERT_CHUNK_SIZE；依赖 domain 的 LibraryBackup、LibraryBackupEntry、MergeStats；依赖 util.AppLog；依赖 kotlinx.coroutines.CancellationException
[OUTPUT]: 导出 MediaBackupRepository（exportLibraryBackupEntries 导出有进度/收藏/标签/隐藏或已看完的媒体库备份条目、importLibraryBackup 按 uri 匹配现有条目写回进度/时间/收藏/隐藏与只增不减合并已看完标记并批量恢复标签，返回 MergeStats）
[POS]: data 层的媒体库备份导入导出边界。由 MediaRepository 持有并暴露为 backup；导出读取全库条目（含隐藏）与标签名按 uri 排序，导入按 LibraryBackup.mergeIntoExisting 计划写回进度/收藏/隐藏/已看完标记并经 TagPolicy 规范化批量新建或复用标签后分块恢复关联；未注入标签 DAO 时标签关联全部计入 tagFailures；标签解析与写入异常记录 AppLog 并按块计入失败数。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import com.liyifan.oneframe.domain.LibraryBackup
import com.liyifan.oneframe.domain.LibraryBackupEntry
import com.liyifan.oneframe.domain.MergeStats
import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.CancellationException

/** 导入标签阶段的统计：tagsAdded 为新增媒体-标签关联数，tagFailures 为未恢复的标签关联数。 */
private data class BackupTagStats(
    val tagsAdded: Int,
    val tagFailures: Int,
)

class MediaBackupRepository(
    private val mediaItemDao: MediaItemDao,
    private val tagDao: TagDao? = null,
) {
    /** 导出有播放进度、收藏标记或标签的条目，按 uri 排序；不包含文件名与路径。 */
    suspend fun exportLibraryBackupEntries(): List<LibraryBackupEntry> {
        val entities = mediaItemDao.getAll()
        if (entities.isEmpty()) return emptyList()
        val tagNamesByMediaId = loadTagNamesByMediaId()
        return entities.asSequence()
            .map { entity ->
                LibraryBackup.sanitizeEntry(
                    LibraryBackupEntry(
                        uri = entity.uri,
                        positionMs = entity.positionMs,
                        lastPlayedAt = entity.lastPlayedAt,
                        isFavorite = entity.isFavorite,
                        tags = LibraryBackup.sanitizeTags(tagNamesByMediaId[entity.id].orEmpty()),
                        isHidden = entity.isHidden,
                        isWatchedCompleted = entity.isWatchedCompleted,
                    ),
                )
            }
            .filter(LibraryBackup::shouldExport)
            .sortedBy { entry -> entry.uri }
            .toList()
    }

    private suspend fun loadTagNamesByMediaId(): Map<Long, List<String>> {
        val dao = tagDao ?: return emptyMap()
        val result = HashMap<Long, MutableList<String>>()
        for (row in dao.getAllMediaTagNames()) {
            result.getOrPut(row.mediaId) { ArrayList() } += row.name
        }
        return result
    }

    /**
     * 按 uri 匹配现有媒体库条目并写回进度、最近播放时间与收藏，同时恢复/合并标签：
     * 仅新增备份中的标签关联，缺失标签经 TagPolicy 规范化后批量创建并复用同名标签，不删除现有标签。
     * 未知 uri 跳过并计入 skipped；标签阶段按块容错，失败数计入 MergeStats.tagFailures。
     */
    suspend fun importLibraryBackup(entries: List<LibraryBackupEntry>): MergeStats {
        if (entries.isEmpty()) return MergeStats(updated = 0, skipped = 0)
        val mediaIdByUri = mediaItemDao.getAll().associate { entity -> entity.uri to entity.id }
        val plan = LibraryBackup.mergeIntoExisting(entries, mediaIdByUri.keys)
        for (entry in plan.entries) {
            mediaItemDao.applyBackupEntry(
                MediaBackupUpdate(
                    uri = entry.uri,
                    positionMs = entry.positionMs,
                    lastPlayedAt = entry.lastPlayedAt,
                    isFavorite = entry.isFavorite,
                    isHidden = entry.isHidden,
                    isWatchedCompleted = entry.isWatchedCompleted,
                ),
            )
        }
        val tagStats = restoreBackupTags(plan.entries, mediaIdByUri)
        return plan.stats.copy(
            tagsAdded = tagStats.tagsAdded,
            tagFailures = tagStats.tagFailures,
        )
    }

    private suspend fun restoreBackupTags(
        entries: List<LibraryBackupEntry>,
        mediaIdByUri: Map<String, Long>,
    ): BackupTagStats {
        val tagsByMediaId = LinkedHashMap<Long, Set<String>>()
        for (entry in entries) {
            if (entry.tags.isEmpty()) continue
            val mediaId = mediaIdByUri[entry.uri] ?: continue
            tagsByMediaId[mediaId] = tagsByMediaId[mediaId].orEmpty() + entry.tags
        }
        if (tagsByMediaId.isEmpty()) return BackupTagStats(tagsAdded = 0, tagFailures = 0)
        val plannedAssociations = tagsByMediaId.values.sumOf { tags -> tags.size }
        val dao = tagDao ?: return BackupTagStats(tagsAdded = 0, tagFailures = plannedAssociations)
        val names = LinkedHashSet<String>().apply {
            tagsByMediaId.values.forEach { tags -> addAll(tags) }
        }.toList()
        val tagIdByName = try {
            resolveBackupTagIds(dao, names)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AppLog.w(
                TAG,
                "解析备份标签失败 names=${names.size} plannedAssociations=$plannedAssociations",
                error,
            )
            return BackupTagStats(tagsAdded = 0, tagFailures = plannedAssociations)
        }
        val refs = ArrayList<MediaTagCrossRef>(plannedAssociations)
        var failed = 0
        for ((mediaId, tags) in tagsByMediaId) {
            for (name in tags) {
                val tagId = tagIdByName[name]
                if (tagId == null) {
                    failed++
                } else {
                    refs += MediaTagCrossRef(mediaId = mediaId, tagId = tagId)
                }
            }
        }
        var added = 0
        for (chunk in refs.chunked(TAG_INSERT_CHUNK_SIZE)) {
            try {
                added += dao.insertCrossRefs(chunk).count { rowId -> rowId != -1L }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AppLog.w(TAG, "写入备份标签关联失败 count=${chunk.size}", error)
                failed += chunk.size
            }
        }
        return BackupTagStats(tagsAdded = added, tagFailures = failed)
    }

    /** 批量按名查询标签，缺失名称经 IGNORE 批量新建后回查 id；单块异常不中断其余块。 */
    private suspend fun resolveBackupTagIds(dao: TagDao, names: List<String>): Map<String, Long> {
        val resolved = HashMap<String, Long>()
        for (chunk in names.chunked(TAG_QUERY_CHUNK_SIZE)) {
            for (tag in dao.getByNames(chunk)) resolved[tag.name] = tag.id
        }
        val missing = names.filter { name -> name !in resolved }
        if (missing.isEmpty()) return resolved
        val createdAt = System.currentTimeMillis()
        for (chunk in missing.chunked(TAG_INSERT_CHUNK_SIZE)) {
            try {
                dao.insertTags(chunk.map { name -> TagEntity(name = name, createdAt = createdAt) })
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AppLog.w(TAG, "批量创建备份标签失败 count=${chunk.size}", error)
            }
            val unresolved = chunk.filter { name -> name !in resolved }
            if (unresolved.isEmpty()) continue
            try {
                for (tag in dao.getByNames(unresolved)) resolved[tag.name] = tag.id
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AppLog.w(TAG, "回查备份标签失败 count=${unresolved.size}", error)
            }
        }
        return resolved
    }

    private companion object {
        const val TAG = "MediaBackupRepository"
    }
}
