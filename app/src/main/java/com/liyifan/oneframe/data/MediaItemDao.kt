/*
[INPUT]: 依赖 androidx.room 注解、协程 Flow；依赖同包的 MediaItemEntity 与 domain.MediaType
[OUTPUT]: 导出 MediaLibraryTotals、FolderMediaSummary、MediaResumeStateFields、MediaBackupUpdate 与 MediaItemDao 接口（媒体条目观察与隐藏过滤（observeAll/observeByFolder/observeHistory 在 SQL 层排除 isHidden=1）、播放历史观察、含隐藏条目的 getHistoryIncludingHidden 完整历史快照、observeRecentHistory(limit) 有界 Flow 与 getRecentHistory(limit) 有界快照、收藏条目观察、隐藏条目观察、observeHiddenCount/observeVisibleTotals/observeVisibleFolderSummaries 轻量聚合、全库快照查询、按 id 列表查询与删除、按文件夹/兄弟查询、按多个 LIKE 模式（标题或文件名任一命中、模式间 AND）单次查询可见条目的 searchByPatterns 与仅投影 id 的 searchIdsByPatterns、去重插入、按快照替换恢复、进度条件更新、仅进度精确写入 updatePosition 与 resetPlaybackProgress 重置进度并清历史、仅标题写入 updateTitle、单条与批量收藏标记更新、清空最近播放时间戳、单条置空与恢复最近播放时间戳、按 uri 写回备份条目、updateItem 整行更新、getByUri 与 markWatchedCompleted 已看完标记）
[POS]: data 层的媒体条目访问边界。仅被 MediaRepository 使用；常规列表/目录/历史/收藏查询均在 SQL 层排除隐藏条目（isHidden=0），隐藏媒体仅由 observeHidden 返回；播放历史按 lastPlayedAt 大于 0 过滤并按 lastPlayedAt、id 倒序返回，getHistoryIncludingHidden 不过滤 isHidden 供清空最近播放快照包含隐藏条目；兄弟查询返回同目录同类型的原始条目，排序由上层用 NaturalOrder 完成；搜索与兄弟查询排除隐藏条目；searchByPatterns 与 searchIdsByPatterns 接收 8 个已转义带通配符的 LIKE 模式（对应 MediaSearchPolicy.MAX_QUERY_TOKENS），每个模式要求标题或文件名任一命中，模式间 AND，未使用槽位传匹配全部的模式 `%`，结果按 addedAt、id 倒序返回可见条目实体或仅返回 id 列表（复合索引 index_media_items_isHidden_addedAt_id 覆盖等值 isHidden 与排序顺序）；进度更新仅在 positionMs 变化时写库以减少无效写入；updatePosition 按 id 仅写入 positionMs 并返回受影响行数，保持 lastPlayedAt 与 isFavorite 不变；resetPlaybackProgress 将 positionMs 归零、lastPlayedAt 置空并清除已看完标记，供重置观看进度使用；updateTitle 按 id 仅写入媒体库显示标题并返回受影响行数，保持 fileName、uri、路径、进度与收藏不变；收藏更新按 id 写入 isFavorite，批量收藏按 id 列表 UPDATE（调用方按 ≤400 分块避免 SQLite 变量上限）；清空最近播放把 lastPlayedAt 置空并清除已看完标记，保留 positionMs 进度；clearLastPlayedAt 与 restoreLastPlayedAt 按 id 精确置空或写回 lastPlayedAt，不改 positionMs 与 isFavorite；markWatchedCompleted 记录媒体级已看完持久标记；applyBackupEntry 按唯一 uri 写回进度/收藏/隐藏，并以只增不减方式合并 isWatchedCompleted；getAll 提供导出与导入匹配的全库快照；getByIds 与 deleteByIds 供批量移除按 id 查询 uri 并删除媒体库记录（调用方分块 ≤400）且批量更新/删除均返回或汇总受影响行数；restoreAll 按快照原 id 以 REPLACE 批量恢复记录；applyBackupEntry 按唯一 uri 以 MediaBackupUpdate 写回 positionMs、lastPlayedAt、isFavorite 与 isHidden，并保留或写入 isWatchedCompleted；updateItem 整行更新、getByUri 按 uri 查询。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.liyifan.oneframe.domain.MediaType
import kotlinx.coroutines.flow.Flow

/** 可见媒体库轻量聚合结果（排除隐藏条目），供设置页统计避免加载整表实体。 */
data class MediaLibraryTotals(
    val totalCount: Int,
    val videoCount: Int,
    val audioCount: Int,
    val totalSizeBytes: Long,
)

/** 单个文件夹的可见媒体聚合计数与占用，供设置页文件夹排行。 */
data class FolderMediaSummary(
    val folderId: Long,
    val itemCount: Int,
    val totalSizeBytes: Long,
)

/** 导入恢复账本写回的条目状态字段。 */
data class MediaResumeStateFields(
    val positionMs: Long,
    val lastPlayedAt: Long?,
    val isFavorite: Boolean,
    val isHidden: Boolean,
    val isWatchedCompleted: Boolean,
)

/** 媒体库备份按 uri 写回的条目字段。 */
data class MediaBackupUpdate(
    val uri: String,
    val positionMs: Long,
    val lastPlayedAt: Long?,
    val isFavorite: Boolean,
    val isHidden: Boolean,
    val isWatchedCompleted: Boolean,
)

@Dao
interface MediaItemDao {
    @Query("SELECT * FROM media_items WHERE isHidden = 0 ORDER BY addedAt DESC, id DESC")
    fun observeAll(): Flow<List<MediaItemEntity>>

    @Query(
        "SELECT * FROM media_items WHERE folderId = :folderId AND isHidden = 0 " +
            "ORDER BY relativePath ASC",
    )
    fun observeByFolder(folderId: Long): Flow<List<MediaItemEntity>>

    @Query(
        "SELECT * FROM media_items WHERE lastPlayedAt > 0 AND isHidden = 0 " +
            "ORDER BY lastPlayedAt DESC, id DESC",
    )
    fun observeHistory(): Flow<List<MediaItemEntity>>

    /** 播放历史完整快照（含隐藏条目），按 lastPlayedAt、id 倒序，供清空最近播放前快照以完整撤销。 */
    @Query(
        "SELECT * FROM media_items WHERE lastPlayedAt > 0 " +
            "ORDER BY lastPlayedAt DESC, id DESC",
    )
    suspend fun getHistoryIncludingHidden(): List<MediaItemEntity>

    /** 最近历史的有界 Flow：播放历史按 lastPlayedAt、id 倒序在 SQL 层 LIMIT，供动态快捷方式增量刷新避免读取全表。 */
    @Query(
        "SELECT * FROM media_items WHERE lastPlayedAt > 0 AND isHidden = 0 " +
            "ORDER BY lastPlayedAt DESC, id DESC LIMIT :limit",
    )
    fun observeRecentHistory(limit: Int): Flow<List<MediaItemEntity>>

    /** 最近历史的有界快照：播放历史按 lastPlayedAt、id 倒序取前 limit 条，供快捷方式与挂件避免读取全表。 */
    @Query(
        "SELECT * FROM media_items WHERE lastPlayedAt > 0 AND isHidden = 0 " +
            "ORDER BY lastPlayedAt DESC, id DESC LIMIT :limit",
    )
    suspend fun getRecentHistory(limit: Int): List<MediaItemEntity>

    @Query("SELECT * FROM media_items WHERE isFavorite = 1 AND isHidden = 0 ORDER BY addedAt DESC, id DESC")
    fun observeFavorites(): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE isHidden = 1 ORDER BY addedAt DESC, id DESC")
    fun observeHidden(): Flow<List<MediaItemEntity>>

    @Query("SELECT COUNT(*) FROM media_items WHERE isHidden = 1")
    fun observeHiddenCount(): Flow<Int>

    /** 仅投影 COUNT/SUM 的可见媒体库总量，不读取整行实体。 */
    @Query(
        "SELECT COUNT(*) AS totalCount, " +
            "COALESCE(SUM(CASE WHEN mediaType = 'VIDEO' THEN 1 ELSE 0 END), 0) AS videoCount, " +
            "COALESCE(SUM(CASE WHEN mediaType = 'AUDIO' THEN 1 ELSE 0 END), 0) AS audioCount, " +
            "COALESCE(SUM(CASE WHEN sizeBytes > 0 THEN sizeBytes ELSE 0 END), 0) AS totalSizeBytes " +
            "FROM media_items WHERE isHidden = 0",
    )
    fun observeVisibleTotals(): Flow<MediaLibraryTotals>

    /** 按文件夹分组的可见媒体镜像计数与有效字节数。 */
    @Query(
        "SELECT folderId AS folderId, COUNT(*) AS itemCount, " +
            "COALESCE(SUM(CASE WHEN sizeBytes > 0 THEN sizeBytes ELSE 0 END), 0) AS totalSizeBytes " +
            "FROM media_items WHERE isHidden = 0 GROUP BY folderId",
    )
    fun observeVisibleFolderSummaries(): Flow<List<FolderMediaSummary>>

    @Query("SELECT * FROM media_items WHERE id = :id")
    suspend fun getById(id: Long): MediaItemEntity?

    @Query("SELECT * FROM media_items WHERE folderId = :folderId ORDER BY id ASC")
    suspend fun getByFolder(folderId: Long): List<MediaItemEntity>

    @Query(
        "UPDATE media_items SET folderId = :folderId, relativePath = :relativePath, " +
            "parentPath = :parentPath WHERE id = :id",
    )
    suspend fun moveToFolder(id: Long, folderId: Long, relativePath: String, parentPath: String)

    @Update
    suspend fun updateItem(item: MediaItemEntity)

    @Query("SELECT * FROM media_items WHERE uri = :uri LIMIT 1")
    suspend fun getByUri(uri: String): MediaItemEntity?

    @Transaction
    suspend fun applyResumeState(id: Long, state: MediaResumeStateFields) {
        val current = getById(id) ?: return
        updateItem(
            current.copy(
                positionMs = state.positionMs,
                lastPlayedAt = state.lastPlayedAt,
                isFavorite = state.isFavorite,
                isHidden = state.isHidden,
                isWatchedCompleted = state.isWatchedCompleted,
            ),
        )
    }

    /** 按 id 列表查询条目；调用方保证 ids 非空。 */
    @Query("SELECT * FROM media_items WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<Long>): List<MediaItemEntity>

    /** 按 id 列表删除媒体库记录；调用方保证 ids 非空，返回实际删除行数。 */
    @Query("DELETE FROM media_items WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>): Int

    @Query("SELECT * FROM media_items")
    suspend fun getAll(): List<MediaItemEntity>

    /**
     * 单次多词 AND 子串搜索：每个模式要求标题或文件名任一命中（不区分 ASCII 大小写），模式间 AND，排除隐藏条目。
     * 模式由 MediaSearchPolicy.buildLikePattern 生成；未使用的模式槽位传 `%`（匹配任意非空文本）。
     * 槽位数与 MediaSearchPolicy.MAX_QUERY_TOKENS 对齐为 8。
     */
    @Query(
        "SELECT * FROM media_items WHERE isHidden = 0 " +
            "AND (title LIKE :pattern1 ESCAPE '\\' OR fileName LIKE :pattern1 ESCAPE '\\') " +
            "AND (title LIKE :pattern2 ESCAPE '\\' OR fileName LIKE :pattern2 ESCAPE '\\') " +
            "AND (title LIKE :pattern3 ESCAPE '\\' OR fileName LIKE :pattern3 ESCAPE '\\') " +
            "AND (title LIKE :pattern4 ESCAPE '\\' OR fileName LIKE :pattern4 ESCAPE '\\') " +
            "AND (title LIKE :pattern5 ESCAPE '\\' OR fileName LIKE :pattern5 ESCAPE '\\') " +
            "AND (title LIKE :pattern6 ESCAPE '\\' OR fileName LIKE :pattern6 ESCAPE '\\') " +
            "AND (title LIKE :pattern7 ESCAPE '\\' OR fileName LIKE :pattern7 ESCAPE '\\') " +
            "AND (title LIKE :pattern8 ESCAPE '\\' OR fileName LIKE :pattern8 ESCAPE '\\') " +
            "ORDER BY addedAt DESC, id DESC",
    )
    suspend fun searchByPatterns(
        pattern1: String,
        pattern2: String,
        pattern3: String,
        pattern4: String,
        pattern5: String,
        pattern6: String,
        pattern7: String,
        pattern8: String,
    ): List<MediaItemEntity>

    /**
     * 与 [searchByPatterns] 相同的多词 AND 子串条件与排序，仅投影 id 以减少实体反序列化与内存占用；
     * 结果顺序由 addedAt DESC、id DESC 与复合索引 (isHidden, addedAt, id) 对齐，供上层按序批量取实体。
     */
    @Query(
        "SELECT id FROM media_items WHERE isHidden = 0 " +
            "AND (title LIKE :pattern1 ESCAPE '\\' OR fileName LIKE :pattern1 ESCAPE '\\') " +
            "AND (title LIKE :pattern2 ESCAPE '\\' OR fileName LIKE :pattern2 ESCAPE '\\') " +
            "AND (title LIKE :pattern3 ESCAPE '\\' OR fileName LIKE :pattern3 ESCAPE '\\') " +
            "AND (title LIKE :pattern4 ESCAPE '\\' OR fileName LIKE :pattern4 ESCAPE '\\') " +
            "AND (title LIKE :pattern5 ESCAPE '\\' OR fileName LIKE :pattern5 ESCAPE '\\') " +
            "AND (title LIKE :pattern6 ESCAPE '\\' OR fileName LIKE :pattern6 ESCAPE '\\') " +
            "AND (title LIKE :pattern7 ESCAPE '\\' OR fileName LIKE :pattern7 ESCAPE '\\') " +
            "AND (title LIKE :pattern8 ESCAPE '\\' OR fileName LIKE :pattern8 ESCAPE '\\') " +
            "ORDER BY addedAt DESC, id DESC",
    )
    suspend fun searchIdsByPatterns(
        pattern1: String,
        pattern2: String,
        pattern3: String,
        pattern4: String,
        pattern5: String,
        pattern6: String,
        pattern7: String,
        pattern8: String,
    ): List<Long>

    @Query(
        "SELECT * FROM media_items " +
            "WHERE folderId = :folderId AND parentPath = :parentPath AND mediaType = :mediaType " +
            "AND isHidden = 0 " +
            "ORDER BY id ASC",
    )
    suspend fun getSiblings(folderId: Long, parentPath: String, mediaType: MediaType): List<MediaItemEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(items: List<MediaItemEntity>): List<Long>

    /** 按快照原 id 恢复媒体条目；id 或 uri 冲突时替换旧记录，返回写入行 id。 */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun restoreAll(items: List<MediaItemEntity>): List<Long>

    @Query(
        "UPDATE media_items SET positionMs = :positionMs, lastPlayedAt = :playedAt " +
            "WHERE id = :id AND positionMs != :positionMs",
    )
    suspend fun updateProgress(id: Long, positionMs: Long, playedAt: Long)

    /** 批量标记为未观看：positionMs 归零、清空 lastPlayedAt 并清除已看完标记，保持 isFavorite 不变。 */
    @Query(
        "UPDATE media_items SET positionMs = 0, lastPlayedAt = NULL, isWatchedCompleted = 0 " +
            "WHERE id IN (:ids)",
    )
    suspend fun resetWatchedBatch(ids: List<Long>): Int

    /** 批量标记为已看完：positionMs 设为 durationMs 并写入持久已看完标记（仅对已知时长的条目），保持 lastPlayedAt/isFavorite 不变。 */
    @Query("UPDATE media_items SET positionMs = durationMs, isWatchedCompleted = 1 WHERE id IN (:ids) AND durationMs > 0")
    suspend fun setWatchedBatch(ids: List<Long>): Int

    /** 按 id 仅写入观看进度，保持 lastPlayedAt 与 isFavorite 不变，返回受影响行数。 */
    @Query("UPDATE media_items SET positionMs = :positionMs WHERE id = :id")
    suspend fun updatePosition(id: Long, positionMs: Long): Int

    /** 记录媒体级已看完持久标记，返回受影响行数。 */
    @Query("UPDATE media_items SET isWatchedCompleted = 1 WHERE id = :id")
    suspend fun markWatchedCompleted(id: Long): Int

    /** 按 id 重置观看进度并移出播放历史（positionMs 归零、lastPlayedAt 置空并清除已看完标记），返回受影响行数。 */
    @Query("UPDATE media_items SET positionMs = 0, lastPlayedAt = NULL, isWatchedCompleted = 0 WHERE id = :id")
    suspend fun resetPlaybackProgress(id: Long): Int

    /** 按 id 仅写入媒体库显示标题，保持 fileName、uri、路径、进度与收藏不变，返回受影响行数。 */
    @Query("UPDATE media_items SET title = :title WHERE id = :id")
    suspend fun updateTitle(id: Long, title: String): Int

    @Query("UPDATE media_items SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("UPDATE media_items SET isHidden = :hidden WHERE id = :id")
    suspend fun setHidden(id: Long, hidden: Boolean): Int

    /** 批量更新隐藏标记；调用方保证 ids 非空。 */
    @Query("UPDATE media_items SET isHidden = :hidden WHERE id IN (:ids)")
    suspend fun setHiddenBatch(ids: List<Long>, hidden: Boolean): Int

    /** 批量更新收藏标记；调用方保证 ids 非空。 */
    @Query("UPDATE media_items SET isFavorite = :favorite WHERE id IN (:ids)")
    suspend fun setFavoriteBatch(ids: List<Long>, favorite: Boolean)

    @Query("UPDATE media_items SET lastPlayedAt = NULL, isWatchedCompleted = 0 WHERE lastPlayedAt IS NOT NULL")
    suspend fun clearRecentPlayed()

    /** 按 id 清空最近播放时间戳并清除已看完标记（移出历史），保留观看进度与收藏标记，返回受影响行数。 */
    @Query("UPDATE media_items SET lastPlayedAt = NULL, isWatchedCompleted = 0 WHERE id = :id")
    suspend fun clearLastPlayedAt(id: Long): Int

    /** 按 id 写回最近播放时间戳，保留观看进度与收藏标记，返回受影响行数。 */
    @Query("UPDATE media_items SET lastPlayedAt = :lastPlayedAt WHERE id = :id")
    suspend fun restoreLastPlayedAt(id: Long, lastPlayedAt: Long): Int

    @Transaction
    suspend fun applyBackupEntry(update: MediaBackupUpdate) {
        val current = getByUri(update.uri) ?: return
        updateItem(
            current.copy(
                positionMs = update.positionMs,
                lastPlayedAt = update.lastPlayedAt,
                isFavorite = update.isFavorite,
                isHidden = update.isHidden,
                isWatchedCompleted = current.isWatchedCompleted || update.isWatchedCompleted,
            ),
        )
    }
}
