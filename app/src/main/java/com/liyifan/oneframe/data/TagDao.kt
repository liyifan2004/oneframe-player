/*
[INPUT]: 依赖 androidx.room Dao、Insert、OnConflictStrategy、Query、Transaction 注解与协程 Flow；依赖 domain.TagSummary、domain.MediaTagPair 与 domain.TagMergeStats
[OUTPUT]: 导出 MediaTagName（媒体 id 与标签名行）、TagDao 接口（标签摘要观察与快照查询、全部媒体标签对观察、全部媒体标签名查询、按名/按 id 查询、批量按名查询、单条与批量 IGNORE 插入标签、重命名、删除、关联查询、关联 IGNORE 批量插入、按媒体集合与标签集合删除关联、查询拥有来源标签但缺少目标标签的媒体 id getMediaIdsOnlyInSourceTag、事务合并标签 mergeTag）
[POS]: data 层的标签与媒体标签关联访问边界。仅被 MediaRepository 使用；摘要查询 LEFT JOIN media_tags 统计每个标签的媒体数；全部关联对 Flow 供目录页响应式标签筛选；全部媒体标签名查询 JOIN tags 供媒体库备份导出；getByNames/insertTags 支撑备份导入的批量按名复用与新建（IGNORE 处理唯一名冲突）；关联插入采用 IGNORE 去重；删除标签与删除媒体由外键级联清理关联；getMediaIdsOnlyInSourceTag 供可逆合并只登记合并真正新增的目标关联；mergeTag 在同一事务内校验来源与目标存在、统计来源媒体数、用 INSERT OR IGNORE 复制来源关联到目标后删除来源标签。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.liyifan.oneframe.domain.MediaTagPair
import com.liyifan.oneframe.domain.TagMergeStats
import com.liyifan.oneframe.domain.TagSummary
import kotlinx.coroutines.flow.Flow

/** 媒体与其已关联标签名的查询行，供媒体库备份导出组装 tags。 */
data class MediaTagName(
    val mediaId: Long,
    val name: String,
)

private const val TAG_SUMMARY_QUERY =
    "SELECT tags.id AS id, tags.name AS name, COUNT(media_tags.mediaId) AS mediaCount " +
        "FROM tags LEFT JOIN media_tags ON tags.id = media_tags.tagId " +
        "GROUP BY tags.id, tags.name"

@Dao
interface TagDao {
    @Query(TAG_SUMMARY_QUERY)
    fun observeSummaries(): Flow<List<TagSummary>>

    /** 一次性读取全部标签摘要，供仓库在事务前校验合并参数。 */
    @Query(TAG_SUMMARY_QUERY)
    suspend fun getSummaries(): List<TagSummary>

    /** 观察 media_tags 的全部媒体-标签关联对，供目录页按标签响应式过滤可见媒体。 */
    @Query("SELECT mediaId, tagId FROM media_tags")
    fun observeAllMediaTagPairs(): Flow<List<MediaTagPair>>

    /** 查询全部媒体与已关联标签名的扁平行，供媒体库备份导出；无关联时返回空列表。 */
    @Query(
        "SELECT media_tags.mediaId AS mediaId, tags.name AS name " +
            "FROM media_tags INNER JOIN tags ON tags.id = media_tags.tagId",
    )
    suspend fun getAllMediaTagNames(): List<MediaTagName>

    @Query("SELECT * FROM tags WHERE name = :name LIMIT 1")
    suspend fun getByName(name: String): TagEntity?

    /** 批量按名称查询标签；调用方保证 names 非空。 */
    @Query("SELECT * FROM tags WHERE name IN (:names)")
    suspend fun getByNames(names: List<String>): List<TagEntity>

    @Query("SELECT * FROM tags WHERE id = :tagId LIMIT 1")
    suspend fun getById(tagId: Long): TagEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTag(tag: TagEntity): Long

    /** 批量 IGNORE 插入标签，名称唯一冲突的项返回 -1；调用方保证 tags 非空。 */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTags(tags: List<TagEntity>): List<Long>

    @Query("UPDATE tags SET name = :newName WHERE id = :tagId")
    suspend fun updateName(tagId: Long, newName: String)

    @Query("DELETE FROM tags WHERE id = :tagId")
    suspend fun deleteTag(tagId: Long): Int

    /** 查询指定媒体集合的全部关联对；调用方保证 mediaIds 非空。 */
    @Query("SELECT mediaId, tagId FROM media_tags WHERE mediaId IN (:mediaIds)")
    suspend fun getCrossRefsForMedia(mediaIds: List<Long>): List<MediaTagPair>

    /** 批量插入媒体-标签关联并忽略主键冲突，返回各插入行 id（忽略项为 -1）；调用方保证 refs 非空。 */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCrossRefs(refs: List<MediaTagCrossRef>): List<Long>

    /** 删除指定媒体集合与指定标签集合之间的全部关联；调用方保证两个列表均非空。 */
    @Query("DELETE FROM media_tags WHERE mediaId IN (:mediaIds) AND tagId IN (:tagIds)")
    suspend fun deleteCrossRefs(mediaIds: List<Long>, tagIds: List<Long>): Int

    /** 删除指定媒体集合的全部标签关联；调用方保证 mediaIds 非空。 */
    @Query("DELETE FROM media_tags WHERE mediaId IN (:mediaIds)")
    suspend fun deleteCrossRefsByMedia(mediaIds: List<Long>): Int

    /** 统计指定标签已关联的媒体数。 */
    @Query("SELECT COUNT(*) FROM media_tags WHERE tagId = :tagId")
    suspend fun countCrossRefsForTag(tagId: Long): Int

    /** 统计同时关联来源与目标标签的媒体数，即合并时无需新增的关联数。 */
    @Query(
        "SELECT COUNT(*) FROM media_tags AS sourceRef " +
            "INNER JOIN media_tags AS targetRef ON sourceRef.mediaId = targetRef.mediaId " +
            "WHERE sourceRef.tagId = :sourceId AND targetRef.tagId = :targetId",
    )
    suspend fun countSharedMedia(sourceId: Long, targetId: Long): Int

    /** 查询拥有来源标签但尚未拥有目标标签的媒体 id，供可逆合并只登记真正新增的目标关联。 */
    @Query(
        "SELECT sourceRef.mediaId FROM media_tags AS sourceRef " +
            "WHERE sourceRef.tagId = :sourceId AND NOT EXISTS (" +
            "SELECT 1 FROM media_tags AS targetRef " +
            "WHERE targetRef.mediaId = sourceRef.mediaId AND targetRef.tagId = :targetId)",
    )
    suspend fun getMediaIdsOnlyInSourceTag(sourceId: Long, targetId: Long): List<Long>

    /** 将来源标签的全部媒体关联复制到目标标签，已存在的主键冲突由 IGNORE 跳过。 */
    @Query(
        "INSERT OR IGNORE INTO media_tags (mediaId, tagId) " +
            "SELECT mediaId, :targetId FROM media_tags WHERE tagId = :sourceId",
    )
    suspend fun copyCrossRefsToTarget(sourceId: Long, targetId: Long)

    /**
     * 在同一事务内合并标签：来源与目标相同、任一不存在时返回 null；
     * 否则把来源的全部媒体关联去重复制到目标，再删除来源标签（级联清理来源关联）。
     */
    @Transaction
    suspend fun mergeTag(sourceId: Long, targetId: Long): TagMergeStats? {
        if (sourceId == targetId) return null
        if (getById(sourceId) == null) return null
        if (getById(targetId) == null) return null
        val sourceMediaCount = countCrossRefsForTag(sourceId)
        val sharedMediaCount = countSharedMedia(sourceId, targetId)
        copyCrossRefsToTarget(sourceId, targetId)
        deleteTag(sourceId)
        return TagMergeStats(
            sourceMediaCount = sourceMediaCount,
            addedMediaCount = sourceMediaCount - sharedMediaCount,
        )
    }
}
