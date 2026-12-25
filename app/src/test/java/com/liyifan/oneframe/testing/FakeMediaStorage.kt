/*
[INPUT]: 依赖 kotlinx.coroutines.flow（MutableStateFlow、Flow、map、combine）、data.ImportedFolderDao/MediaItemDao/TagDao/MediaResumeStateDao 与实体及聚合投影（MediaLibraryTotals/FolderMediaSummary/MediaResumeStateEntity）、domain 的 MediaType/ImportSummary/TagSummary/MediaTagPair/TagMergeStats
[OUTPUT]: 导出 FakeImportedFolderDao、FakeMediaItemDao、FakeTagDao、FakeMediaResumeStateDao（内存实现的 Room DAO 测试替身，支持失败注入与 Flow 推送，FakeMediaItemDao 实现 observeRecentHistory 有界流、getRecentHistory 与含隐藏条目的 getHistoryIncludingHidden，searchByPatterns 按多模式 LIKE 子串交集过滤可见条目并记录 searchCalls 计数、searchIdsByPatterns 复用同一过滤并按排序投影 id，FakeImportedFolderDao.runImportTransaction 失败时回滚内存快照，FakeMediaResumeStateDao 按 pathKey 读写移除恢复账本并记录 getByPathKeys 分块）及辅助构造函数 makeMediaItem
[POS]: test/testing 的 JVM 数据层测试替身，让 MediaRepository 无需 Room/Android Context 即可用于 ViewModel 状态机单测与导入恢复账本、文件夹快照单测。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.testing

import com.liyifan.oneframe.data.FolderMediaSummary
import com.liyifan.oneframe.data.ImportedFolderDao
import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.MediaBackupUpdate
import com.liyifan.oneframe.data.MediaItemDao
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.MediaLibraryTotals
import com.liyifan.oneframe.data.MediaResumeStateDao
import com.liyifan.oneframe.data.MediaResumeStateEntity
import com.liyifan.oneframe.data.MediaResumeStateFields
import com.liyifan.oneframe.data.MediaTagCrossRef
import com.liyifan.oneframe.data.MediaTagName
import com.liyifan.oneframe.data.TagDao
import com.liyifan.oneframe.data.TagEntity
import com.liyifan.oneframe.domain.ImportSummary
import com.liyifan.oneframe.domain.MediaTagPair
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.TagSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

fun makeMediaItem(
    id: Long,
    folderId: Long = 1L,
    title: String = "Item $id",
    fileName: String = "item_$id.mp4",
    mediaType: MediaType = MediaType.VIDEO,
    relativePath: String = fileName,
    parentPath: String = "",
    addedAt: Long = 1_000L * id,
    durationMs: Long = 60_000L,
    sizeBytes: Long = 1_000L * id,
    positionMs: Long = 0L,
    lastPlayedAt: Long? = null,
    isFavorite: Boolean = false,
    isHidden: Boolean = false,
    isWatchedCompleted: Boolean = false,
    uri: String = "content://media/$id",
): MediaItemEntity = MediaItemEntity(
    id = id,
    folderId = folderId,
    uri = uri,
    title = title,
    fileName = fileName,
    mediaType = mediaType,
    durationMs = durationMs,
    sizeBytes = sizeBytes,
    relativePath = relativePath,
    parentPath = parentPath,
    addedAt = addedAt,
    positionMs = positionMs,
    lastPlayedAt = lastPlayedAt,
    isFavorite = isFavorite,
    isHidden = isHidden,
    isWatchedCompleted = isWatchedCompleted,
)

class FakeImportedFolderDao(
    initial: List<ImportedFolderEntity> = emptyList(),
    private val mediaDao: FakeMediaItemDao? = null,
) : ImportedFolderDao {
    private val folders = MutableStateFlow(initial)
    private var nextId: Long = (initial.maxOfOrNull { it.id } ?: 0L) + 1L

    fun currentFolders(): List<ImportedFolderEntity> = folders.value

    override fun observeAll(): Flow<List<ImportedFolderEntity>> = folders

    override fun observeById(id: Long): Flow<ImportedFolderEntity?> = folders.map { list -> list.firstOrNull { it.id == id } }

    override suspend fun getById(id: Long): ImportedFolderEntity? = folders.value.firstOrNull { it.id == id }

    override suspend fun getAll(): List<ImportedFolderEntity> = folders.value

    override suspend fun getBySourcePath(sourcePath: String): ImportedFolderEntity? = folders.value.firstOrNull { it.sourcePath == sourcePath }

    override suspend fun insert(folder: ImportedFolderEntity): Long {
        if (folders.value.any { it.sourcePath == folder.sourcePath || (folder.id != 0L && it.id == folder.id) }) {
            return -1L
        }
        val id = if (folder.id != 0L) folder.id else nextId++
        if (id >= nextId) nextId = id + 1L
        folders.value = folders.value + folder.copy(id = id)
        return id
    }

    override suspend fun updateName(id: Long, name: String): Int {
        var changed = 0
        folders.value = folders.value.map { folder ->
            if (folder.id == id) {
                changed = 1
                folder.copy(name = name)
            } else {
                folder
            }
        }
        return changed
    }

    override suspend fun deleteFolderItems(folderId: Long) {
        mediaDao?.deleteByFolder(folderId)
    }

    override suspend fun deleteFolderRow(folderId: Long) {
        folders.value = folders.value.filterNot { it.id == folderId }
    }

    override suspend fun deleteFolderWithItems(folderId: Long) {
        deleteFolderItems(folderId)
        deleteFolderRow(folderId)
    }

    /** 模拟事务：块抛错或取消时把文件夹与媒体条目回滚到进入前快照。 */
    override suspend fun runImportTransaction(block: suspend () -> ImportSummary): ImportSummary {
        val foldersBefore = folders.value
        val itemsBefore = mediaDao?.currentItems()
        try {
            return block()
        } catch (error: Throwable) {
            folders.value = foldersBefore
            if (itemsBefore != null) mediaDao?.setItems(itemsBefore)
            throw error
        }
    }
}

class FakeMediaItemDao(
    initial: List<MediaItemEntity> = emptyList(),
) : MediaItemDao {
    private val items = MutableStateFlow(initial)
    private var nextId: Long = (initial.maxOfOrNull { it.id } ?: 0L) + 1L

    var favoriteFailure: Exception? = null
    var hiddenFailure: Exception? = null
    var searchFailure: Exception? = null
    var searchCalls: Int = 0
    var updatePositionFailure: Exception? = null
    var deleteFailure: Exception? = null
    var insertAllFailureUri: String? = null
    var beforeInsertAll: (suspend (List<MediaItemEntity>) -> Unit)? = null

    fun currentItems(): List<MediaItemEntity> = items.value

    fun setItems(updated: List<MediaItemEntity>) {
        items.value = updated
    }

    private fun update(id: Long, transform: (MediaItemEntity) -> MediaItemEntity): Int {
        var changed = 0
        items.value = items.value.map { item ->
            if (item.id == id) {
                changed = 1
                transform(item)
            } else {
                item
            }
        }
        return changed
    }

    private fun updateMany(ids: Collection<Long>, transform: (MediaItemEntity) -> MediaItemEntity): Int {
        val idSet = ids.toSet()
        var changed = 0
        items.value = items.value.map { item ->
            if (item.id in idSet) {
                changed++
                transform(item)
            } else {
                item
            }
        }
        return changed
    }

    fun deleteByFolder(folderId: Long) {
        items.value = items.value.filterNot { it.folderId == folderId }
    }

    override fun observeAll(): Flow<List<MediaItemEntity>> = items.map { list -> list.filter { !it.isHidden } }

    override fun observeByFolder(folderId: Long): Flow<List<MediaItemEntity>> = items.map { list ->
        list.filter { it.folderId == folderId && !it.isHidden }.sortedBy { it.relativePath }
    }

    override fun observeHistory(): Flow<List<MediaItemEntity>> = items.map { list ->
        list.filter { (it.lastPlayedAt ?: 0L) > 0L && !it.isHidden }
            .sortedWith(compareByDescending<MediaItemEntity> { it.lastPlayedAt }.thenByDescending { it.id })
    }

    override suspend fun getHistoryIncludingHidden(): List<MediaItemEntity> = items.value
        .filter { (it.lastPlayedAt ?: 0L) > 0L }
        .sortedWith(compareByDescending<MediaItemEntity> { it.lastPlayedAt }.thenByDescending { it.id })

    override fun observeRecentHistory(limit: Int): Flow<List<MediaItemEntity>> = items.map { list ->
        list.filter { (it.lastPlayedAt ?: 0L) > 0L && !it.isHidden }
            .sortedWith(compareByDescending<MediaItemEntity> { it.lastPlayedAt }.thenByDescending { it.id })
            .take(limit.coerceAtLeast(0))
    }

    override suspend fun getRecentHistory(limit: Int): List<MediaItemEntity> = items.value
        .filter { (it.lastPlayedAt ?: 0L) > 0L && !it.isHidden }
        .sortedWith(compareByDescending<MediaItemEntity> { it.lastPlayedAt }.thenByDescending { it.id })
        .take(limit.coerceAtLeast(0))

    override fun observeFavorites(): Flow<List<MediaItemEntity>> = items.map { list ->
        list.filter { it.isFavorite && !it.isHidden }
            .sortedWith(compareByDescending<MediaItemEntity> { it.addedAt }.thenByDescending { it.id })
    }

    override fun observeHidden(): Flow<List<MediaItemEntity>> = items.map { list ->
        list.filter { it.isHidden }
            .sortedWith(compareByDescending<MediaItemEntity> { it.addedAt }.thenByDescending { it.id })
    }

    override fun observeHiddenCount(): Flow<Int> = items.map { list -> list.count { it.isHidden } }

    override fun observeVisibleTotals(): Flow<MediaLibraryTotals> = items.map { list ->
        val visible = list.filter { !it.isHidden }
        MediaLibraryTotals(
            totalCount = visible.size,
            videoCount = visible.count { it.mediaType == MediaType.VIDEO },
            audioCount = visible.count { it.mediaType == MediaType.AUDIO },
            totalSizeBytes = visible.sumOf { it.sizeBytes.coerceAtLeast(0L) },
        )
    }

    override fun observeVisibleFolderSummaries(): Flow<List<FolderMediaSummary>> = items.map { list ->
        list.filter { !it.isHidden }
            .groupBy { it.folderId }
            .map { (folderId, folderItems) ->
                FolderMediaSummary(
                    folderId = folderId,
                    itemCount = folderItems.size,
                    totalSizeBytes = folderItems.sumOf { it.sizeBytes.coerceAtLeast(0L) },
                )
            }
    }

    override suspend fun getById(id: Long): MediaItemEntity? = items.value.firstOrNull { it.id == id }

    override suspend fun getByFolder(folderId: Long): List<MediaItemEntity> = items.value.filter { it.folderId == folderId }.sortedBy { it.id }

    override suspend fun moveToFolder(id: Long, folderId: Long, relativePath: String, parentPath: String) {
        update(id) { it.copy(folderId = folderId, relativePath = relativePath, parentPath = parentPath) }
    }

    override suspend fun updateItem(item: MediaItemEntity) {
        update(item.id) { item }
    }

    override suspend fun getByUri(uri: String): MediaItemEntity? = items.value.firstOrNull { it.uri == uri }

    override suspend fun applyResumeState(id: Long, state: MediaResumeStateFields) {
        update(id) {
            it.copy(
                positionMs = state.positionMs,
                lastPlayedAt = state.lastPlayedAt,
                isFavorite = state.isFavorite,
                isHidden = state.isHidden,
                isWatchedCompleted = state.isWatchedCompleted,
            )
        }
    }

    override suspend fun getByIds(ids: List<Long>): List<MediaItemEntity> = items.value.filter { it.id in ids }

    override suspend fun deleteByIds(ids: List<Long>): Int {
        deleteFailure?.let { throw it }
        val before = items.value.size
        items.value = items.value.filterNot { it.id in ids }
        return before - items.value.size
    }

    override suspend fun getAll(): List<MediaItemEntity> = items.value

    override suspend fun searchByPatterns(
        pattern1: String,
        pattern2: String,
        pattern3: String,
        pattern4: String,
        pattern5: String,
        pattern6: String,
        pattern7: String,
        pattern8: String,
    ): List<MediaItemEntity> {
        searchCalls++
        searchFailure?.let { throw it }
        val needles = listOf(pattern1, pattern2, pattern3, pattern4, pattern5, pattern6, pattern7, pattern8)
            .map(::patternToNeedle)
        return items.value
            .filter { item ->
                !item.isHidden &&
                    needles.all { needle ->
                        item.title.contains(needle, ignoreCase = true) ||
                            item.fileName.contains(needle, ignoreCase = true)
                    }
            }
            .sortedWith(compareByDescending<MediaItemEntity> { it.addedAt }.thenByDescending { it.id })
    }

    override suspend fun searchIdsByPatterns(
        pattern1: String,
        pattern2: String,
        pattern3: String,
        pattern4: String,
        pattern5: String,
        pattern6: String,
        pattern7: String,
        pattern8: String,
    ): List<Long> = searchByPatterns(
        pattern1 = pattern1,
        pattern2 = pattern2,
        pattern3 = pattern3,
        pattern4 = pattern4,
        pattern5 = pattern5,
        pattern6 = pattern6,
        pattern7 = pattern7,
        pattern8 = pattern8,
    ).map { it.id }

    private fun patternToNeedle(pattern: String): String = pattern
        .removePrefix("%")
        .removeSuffix("%")
        .replace("\\%", "%")
        .replace("\\_", "_")
        .replace("\\\\", "\\")

    override suspend fun getSiblings(folderId: Long, parentPath: String, mediaType: MediaType): List<MediaItemEntity> = items.value.filter {
        it.folderId == folderId && it.parentPath == parentPath && it.mediaType == mediaType && !it.isHidden
    }.sortedBy { it.id }

    override suspend fun insertAll(items: List<MediaItemEntity>): List<Long> {
        beforeInsertAll?.invoke(items)
        insertAllFailureUri?.let { failingUri ->
            if (items.any { it.uri == failingUri }) throw IllegalStateException("insertAll failed")
        }
        val inserted = ArrayList<Long>()
        for (item in items) {
            if (this.items.value.any { it.uri == item.uri }) {
                inserted += -1L
                continue
            }
            val id = if (item.id != 0L) item.id else nextId++
            if (id >= nextId) nextId = id + 1L
            this.items.value = this.items.value + item.copy(id = id)
            inserted += id
        }
        return inserted
    }

    override suspend fun restoreAll(items: List<MediaItemEntity>): List<Long> {
        val restored = ArrayList<Long>()
        val current = this.items.value.toMutableList()
        for (item in items) {
            val index = current.indexOfFirst { it.id == item.id || it.uri == item.uri }
            if (index >= 0) {
                current[index] = item
            } else {
                current += item
            }
            restored += item.id
        }
        this.items.value = current
        return restored
    }

    override suspend fun updateProgress(id: Long, positionMs: Long, playedAt: Long) {
        update(id) { if (it.positionMs == positionMs) it else it.copy(positionMs = positionMs, lastPlayedAt = playedAt) }
    }

    override suspend fun resetWatchedBatch(ids: List<Long>): Int = updateMany(ids) {
        it.copy(positionMs = 0L, lastPlayedAt = null, isWatchedCompleted = false)
    }

    override suspend fun setWatchedBatch(ids: List<Long>): Int = updateMany(ids.filter { id -> items.value.firstOrNull { it.id == id }?.durationMs?.let { it > 0 } == true }) {
        it.copy(positionMs = it.durationMs, isWatchedCompleted = true)
    }

    override suspend fun updatePosition(id: Long, positionMs: Long): Int {
        updatePositionFailure?.let { throw it }
        return update(id) { it.copy(positionMs = positionMs) }
    }

    override suspend fun markWatchedCompleted(id: Long): Int = update(id) { it.copy(isWatchedCompleted = true) }

    override suspend fun resetPlaybackProgress(id: Long): Int = update(id) {
        it.copy(positionMs = 0L, lastPlayedAt = null, isWatchedCompleted = false)
    }

    override suspend fun updateTitle(id: Long, title: String): Int = update(id) { it.copy(title = title) }

    override suspend fun setFavorite(id: Long, favorite: Boolean) {
        favoriteFailure?.let { throw it }
        update(id) { it.copy(isFavorite = favorite) }
    }

    override suspend fun setHidden(id: Long, hidden: Boolean): Int {
        hiddenFailure?.let { throw it }
        return update(id) { it.copy(isHidden = hidden) }
    }

    override suspend fun setHiddenBatch(ids: List<Long>, hidden: Boolean): Int = updateMany(ids) { it.copy(isHidden = hidden) }

    override suspend fun setFavoriteBatch(ids: List<Long>, favorite: Boolean) {
        favoriteFailure?.let { throw it }
        updateMany(ids) { it.copy(isFavorite = favorite) }
    }

    override suspend fun clearRecentPlayed() {
        items.value = items.value.map { item ->
            if (item.lastPlayedAt != null) item.copy(lastPlayedAt = null, isWatchedCompleted = false) else item
        }
    }

    override suspend fun clearLastPlayedAt(id: Long): Int = update(id) {
        if (it.lastPlayedAt == null && !it.isWatchedCompleted) {
            it
        } else {
            it.copy(lastPlayedAt = null, isWatchedCompleted = false)
        }
    }

    override suspend fun restoreLastPlayedAt(id: Long, lastPlayedAt: Long): Int = update(id) { it.copy(lastPlayedAt = lastPlayedAt) }

    override suspend fun applyBackupEntry(update: MediaBackupUpdate) {
        items.value = items.value.map { item ->
            if (item.uri == update.uri) {
                item.copy(
                    positionMs = update.positionMs,
                    lastPlayedAt = update.lastPlayedAt,
                    isFavorite = update.isFavorite,
                    isHidden = update.isHidden,
                    isWatchedCompleted = item.isWatchedCompleted || update.isWatchedCompleted,
                )
            } else {
                item
            }
        }
    }
}

class FakeTagDao(
    initialTags: List<TagEntity> = emptyList(),
    initialRefs: List<MediaTagCrossRef> = emptyList(),
) : TagDao {
    private val tags = MutableStateFlow(initialTags)
    private val refs = MutableStateFlow(initialRefs)
    private var nextTagId: Long = (initialTags.maxOfOrNull { it.id } ?: 0L) + 1L

    var deleteFailure: Exception? = null
    var insertFailure: Exception? = null
    var updateFailure: Exception? = null

    fun currentTags(): List<TagEntity> = tags.value

    private fun summaries(): List<TagSummary> = tags.value.map { tag ->
        TagSummary(
            id = tag.id,
            name = tag.name,
            mediaCount = refs.value.count { it.tagId == tag.id },
        )
    }

    override fun observeSummaries(): Flow<List<TagSummary>> = combine(tags, refs) { _, _ -> summaries() }

    override suspend fun getSummaries(): List<TagSummary> = summaries()

    override fun observeAllMediaTagPairs(): Flow<List<MediaTagPair>> = refs.map { list -> list.map { MediaTagPair(mediaId = it.mediaId, tagId = it.tagId) } }

    override suspend fun getAllMediaTagNames(): List<MediaTagName> {
        val nameById = tags.value.associate { it.id to it.name }
        return refs.value.mapNotNull { ref ->
            nameById[ref.tagId]?.let { MediaTagName(mediaId = ref.mediaId, name = it) }
        }
    }

    override suspend fun getByName(name: String): TagEntity? = tags.value.firstOrNull { it.name == name }

    override suspend fun getByNames(names: List<String>): List<TagEntity> = tags.value.filter { it.name in names }

    override suspend fun getById(tagId: Long): TagEntity? = tags.value.firstOrNull { it.id == tagId }

    override suspend fun insertTag(tag: TagEntity): Long {
        insertFailure?.let { throw it }
        if (tags.value.any { it.name == tag.name }) return -1L
        val id = if (tag.id != 0L) tag.id else nextTagId++
        if (id >= nextTagId) nextTagId = id + 1L
        tags.value = tags.value + tag.copy(id = id)
        return id
    }

    override suspend fun insertTags(tags: List<TagEntity>): List<Long> = tags.map { insertTag(it) }

    override suspend fun updateName(tagId: Long, newName: String) {
        updateFailure?.let { throw it }
        tags.value = tags.value.map { if (it.id == tagId) it.copy(name = newName) else it }
    }

    override suspend fun deleteTag(tagId: Long): Int {
        deleteFailure?.let { throw it }
        val existed = tags.value.any { it.id == tagId }
        if (!existed) return 0
        tags.value = tags.value.filterNot { it.id == tagId }
        refs.value = refs.value.filterNot { it.tagId == tagId }
        return 1
    }

    override suspend fun getCrossRefsForMedia(mediaIds: List<Long>): List<MediaTagPair> = refs.value.filter { it.mediaId in mediaIds }.map { MediaTagPair(it.mediaId, it.tagId) }

    override suspend fun insertCrossRefs(refs: List<MediaTagCrossRef>): List<Long> {
        val result = ArrayList<Long>()
        val current = this.refs.value.toMutableList()
        for (ref in refs) {
            if (current.any { it.mediaId == ref.mediaId && it.tagId == ref.tagId }) {
                result += -1L
            } else {
                current += ref
                result += 1L
            }
        }
        this.refs.value = current
        return result
    }

    override suspend fun deleteCrossRefs(mediaIds: List<Long>, tagIds: List<Long>): Int {
        val before = refs.value.size
        refs.value = refs.value.filterNot { it.mediaId in mediaIds && it.tagId in tagIds }
        return before - refs.value.size
    }

    override suspend fun deleteCrossRefsByMedia(mediaIds: List<Long>): Int {
        val before = refs.value.size
        refs.value = refs.value.filterNot { it.mediaId in mediaIds }
        return before - refs.value.size
    }

    override suspend fun countCrossRefsForTag(tagId: Long): Int = refs.value.count { it.tagId == tagId }

    override suspend fun countSharedMedia(sourceId: Long, targetId: Long): Int {
        val sourceMedia = refs.value.filter { it.tagId == sourceId }.map { it.mediaId }.toSet()
        return refs.value.count { it.tagId == targetId && it.mediaId in sourceMedia }
    }

    override suspend fun getMediaIdsOnlyInSourceTag(sourceId: Long, targetId: Long): List<Long> {
        val sourceMedia = refs.value.filter { it.tagId == sourceId }.map { it.mediaId }.toSet()
        val targetMedia = refs.value.filter { it.tagId == targetId }.map { it.mediaId }.toSet()
        return sourceMedia.filter { mediaId -> mediaId !in targetMedia }
    }

    override suspend fun copyCrossRefsToTarget(sourceId: Long, targetId: Long) {
        val sourceMedia = refs.value.filter { it.tagId == sourceId }.map { it.mediaId }.toSet()
        val current = refs.value.toMutableList()
        for (mediaId in sourceMedia) {
            if (current.none { it.mediaId == mediaId && it.tagId == targetId }) {
                current += MediaTagCrossRef(mediaId = mediaId, tagId = targetId)
            }
        }
        refs.value = current
    }

    override suspend fun mergeTag(sourceId: Long, targetId: Long): com.liyifan.oneframe.domain.TagMergeStats? {
        if (sourceId == targetId) return null
        if (getById(sourceId) == null || getById(targetId) == null) return null
        val sourceMediaCount = countCrossRefsForTag(sourceId)
        val sharedMediaCount = countSharedMedia(sourceId, targetId)
        copyCrossRefsToTarget(sourceId, targetId)
        deleteTag(sourceId)
        return com.liyifan.oneframe.domain.TagMergeStats(
            sourceMediaCount = sourceMediaCount,
            addedMediaCount = sourceMediaCount - sharedMediaCount,
        )
    }
}

/** 内存版移除恢复账本 DAO：记录 getByPathKeys 分块并支持读写失败注入。 */
class FakeMediaResumeStateDao(
    initial: List<MediaResumeStateEntity> = emptyList(),
) : MediaResumeStateDao {
    private val states = LinkedHashMap<String, MediaResumeStateEntity>().apply {
        initial.forEach { state -> put(state.pathKey, state) }
    }

    val readChunks: MutableList<List<String>> = mutableListOf()
    var readFailure: Exception? = null
    var upsertFailure: Exception? = null

    fun currentStates(): List<MediaResumeStateEntity> = states.values.toList()

    fun stateFor(pathKey: String): MediaResumeStateEntity? = states[pathKey]

    override suspend fun getByPathKeys(pathKeys: List<String>): List<MediaResumeStateEntity> {
        readChunks += pathKeys.toList()
        readFailure?.let { throw it }
        return pathKeys.mapNotNull { key -> states[key] }
    }

    override suspend fun getByPathKey(pathKey: String): MediaResumeStateEntity? {
        readFailure?.let { throw it }
        return states[pathKey]
    }

    override suspend fun upsertAll(items: List<MediaResumeStateEntity>) {
        upsertFailure?.let { throw it }
        items.forEach { state -> states[state.pathKey] = state }
    }

    override suspend fun upsert(state: MediaResumeStateEntity) {
        upsertFailure?.let { throw it }
        states[state.pathKey] = state
    }
}
