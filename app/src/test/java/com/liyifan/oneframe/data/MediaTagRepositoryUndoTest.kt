/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、ApplicationProvider）、Room.inMemoryDatabaseBuilder、kotlinx.coroutines.runBlocking、主源码 data（MediaLibraryDatabase、MediaTagRepository、TagDao、TagEntity、MediaTagCrossRef、TagMergeResult、ImportedFolderEntity、MediaItemEntity、MediaType、UndoSummaryStrings）、data.undo（UndoRepository、UndoResult）与 domain.TagMergeStats
[OUTPUT]: 导出 MediaTagRepositoryUndoTest（删除后撤销恢复同一标签行与全部关联、合并后撤销恢复来源标签与关联并只移除新增目标关联、删除与合并中途失败或返回 null 整体回滚且无撤销记录、标签不存在与合并校验失败不写撤销记录、标签在校验后消失返回来源或目标缺失、删除 0 行回滚不写记录、旧直写方法不写撤销记录、删除或合并后新建同名标签再撤销返回 Failed(tag_name_taken) 且数据不变、未注入撤销仓库时回落直写，10 个用例）
[POS]: test/data 的标签可逆删除/合并 Robolectric 内存 Room + 真实 UndoRepository 单测。用真实事务与 DAO 验证前像捕获、新增目标关联登记、撤销前同名冲突校验与失败回滚语义。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.undo.UndoRepository
import com.liyifan.oneframe.data.undo.UndoResult
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.TagMergeStats
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class MediaTagRepositoryUndoTest {
    private lateinit var database: MediaLibraryDatabase
    private lateinit var undoRepository: UndoRepository
    private lateinit var summaryStrings: RecordingSummaryStrings
    private lateinit var repository: MediaTagRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MediaLibraryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        undoRepository = UndoRepository(database)
        summaryStrings = RecordingSummaryStrings()
        repository = MediaTagRepository(
            tagDao = database.tagDao(),
            undoRepository = undoRepository,
            undoSummaryStrings = summaryStrings,
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun delete_tag_reversible_undo_restores_same_tag_row_and_all_refs() = runBlocking {
        val items = insertMediaItems(3)
        val tag = insertTag("动作")
        val keeper = insertTag("保留")
        database.tagDao().insertCrossRefs(
            listOf(
                MediaTagCrossRef(items[0].id, tag.id),
                MediaTagCrossRef(items[1].id, tag.id),
                MediaTagCrossRef(items[2].id, tag.id),
                MediaTagCrossRef(items[0].id, keeper.id),
            ),
        )
        val tagBefore = database.tagDao().getById(tag.id)
        val refsBefore = database.tagDao().getCrossRefsForMedia(items.map { item -> item.id }).toSet()

        assertTrue(repository.deleteTagReversible(tag.id))

        assertNull("删除后标签行消失", database.tagDao().getById(tag.id))
        assertEquals(setOf(keeper.id), repository.getTagIdsForMedia(listOf(items[0].id))[items[0].id])
        val offer = requireNotNull(undoRepository.pendingRecovery())
        assertEquals("p:${R.plurals.tag_undo_delete_success_format}:3:动作,3", offer.summary)
        assertEquals(
            Triple(R.plurals.tag_undo_delete_success_format, 3, listOf<Any>("动作", 3)),
            summaryStrings.pluralCalls.last(),
        )
        val log = requireNotNull(database.undoLogDao().getById(offer.id))
        assertEquals(MediaTagRepository.ACTION_DELETE_TAG, log.action)

        assertEquals(UndoResult.Restored, undoRepository.undo(offer.id))

        assertEquals("撤销恢复同一 id 的标签行", tagBefore, database.tagDao().getById(tag.id))
        assertEquals(refsBefore, database.tagDao().getCrossRefsForMedia(items.map { item -> item.id }).toSet())
        assertEquals(true, database.undoLogDao().getById(offer.id)?.restored)
    }

    @Test
    fun merge_tags_reversible_undo_restores_source_and_removes_only_added_target_refs() = runBlocking {
        val items = insertMediaItems(4)
        val source = insertTag("来源")
        val target = insertTag("目标")
        val other = insertTag("其他")
        database.tagDao().insertCrossRefs(
            listOf(
                MediaTagCrossRef(items[0].id, source.id),
                MediaTagCrossRef(items[0].id, target.id),
                MediaTagCrossRef(items[1].id, source.id),
                MediaTagCrossRef(items[2].id, target.id),
                MediaTagCrossRef(items[3].id, source.id),
                MediaTagCrossRef(items[0].id, other.id),
            ),
        )
        val summariesBefore = database.tagDao().getSummaries().sortedBy { tag -> tag.id }
        val refsBefore = database.tagDao().getCrossRefsForMedia(items.map { item -> item.id }).toSet()

        val merged = repository.mergeTagsReversible(source.id, target.id)

        assertEquals(TagMergeResult.Success(sourceMediaCount = 3, addedMediaCount = 2), merged)
        assertNull(database.tagDao().getById(source.id))
        assertEquals(setOf(target.id), repository.getTagIdsForMedia(listOf(items[1].id))[items[1].id])
        val offer = requireNotNull(undoRepository.pendingRecovery())
        assertEquals("s:${R.string.tag_undo_merge_success_format}:来源>目标", offer.summary)
        assertEquals(listOf(R.string.tag_undo_merge_success_format), summaryStrings.stringCalls)
        val log = requireNotNull(database.undoLogDao().getById(offer.id))
        assertEquals(MediaTagRepository.ACTION_MERGE_TAG, log.action)

        assertEquals(UndoResult.Restored, undoRepository.undo(offer.id))

        assertEquals(source, database.tagDao().getById(source.id))
        assertEquals(target, database.tagDao().getById(target.id))
        assertEquals("来源标签全部关联恢复且新增目标关联消失、原有目标关联保留", refsBefore, database.tagDao().getCrossRefsForMedia(items.map { item -> item.id }).toSet())
        assertEquals(summariesBefore, database.tagDao().getSummaries().sortedBy { tag -> tag.id })
    }

    @Test
    fun delete_tag_failure_rolls_back_and_writes_no_undo_log() = runBlocking {
        val items = insertMediaItems(1)
        val tag = insertTag("动作")
        database.tagDao().insertCrossRefs(listOf(MediaTagCrossRef(items[0].id, tag.id)))
        val failing = MediaTagRepository(FailingDeleteTagDao(database.tagDao()), undoRepository, summaryStrings)

        val failure = runCatching { failing.deleteTagReversible(tag.id) }

        assertTrue(failure.isFailure)
        assertEquals(tag, database.tagDao().getById(tag.id))
        assertEquals(1, database.tagDao().getCrossRefsForMedia(listOf(items[0].id)).size)
        assertNull(undoRepository.pendingRecovery())
        assertEquals(0, undoLogCount())
    }

    @Test
    fun merge_tag_failure_throws_or_returns_failure_rolls_back_with_no_undo_log() = runBlocking {
        val items = insertMediaItems(2)
        val source = insertTag("来源")
        val target = insertTag("目标")
        database.tagDao().insertCrossRefs(
            listOf(
                MediaTagCrossRef(items[0].id, source.id),
                MediaTagCrossRef(items[0].id, target.id),
                MediaTagCrossRef(items[1].id, source.id),
            ),
        )
        val summariesBefore = database.tagDao().getSummaries().sortedBy { tag -> tag.id }
        val refsBefore = database.tagDao().getCrossRefsForMedia(items.map { item -> item.id }).toSet()
        val failing = MediaTagRepository(FailingMergeTagDao(database.tagDao()), undoRepository, summaryStrings)

        val failure = runCatching { failing.mergeTagsReversible(source.id, target.id) }

        assertTrue(failure.isFailure)
        assertEquals(source, database.tagDao().getById(source.id))
        assertEquals(target, database.tagDao().getById(target.id))
        assertEquals(summariesBefore, database.tagDao().getSummaries().sortedBy { tag -> tag.id })
        assertEquals(refsBefore, database.tagDao().getCrossRefsForMedia(items.map { item -> item.id }).toSet())
        assertNull(undoRepository.pendingRecovery())
        assertEquals(0, undoLogCount())

        val nullMerge = MediaTagRepository(NullMergeTagDao(database.tagDao()), undoRepository, summaryStrings)

        assertEquals(TagMergeResult.Failure, nullMerge.mergeTagsReversible(source.id, target.id))
        assertEquals(source, database.tagDao().getById(source.id))
        assertEquals(target, database.tagDao().getById(target.id))
        assertEquals(summariesBefore, database.tagDao().getSummaries().sortedBy { tag -> tag.id })
        assertEquals(refsBefore, database.tagDao().getCrossRefsForMedia(items.map { item -> item.id }).toSet())
        assertNull(undoRepository.pendingRecovery())
        assertEquals(0, undoLogCount())
    }

    @Test
    fun missing_tags_and_merge_validation_rejections_write_no_undo_logs() = runBlocking {
        assertFalse(repository.deleteTagReversible(999L))
        assertNull(undoRepository.pendingRecovery())

        val source = insertTag("来源")
        val target = insertTag("目标")

        assertEquals(TagMergeResult.SameTag, repository.mergeTagsReversible(source.id, source.id))
        assertEquals(TagMergeResult.SourceNotFound, repository.mergeTagsReversible(999L, target.id))
        assertEquals(TagMergeResult.TargetNotFound, repository.mergeTagsReversible(source.id, 999L))
        assertNull(undoRepository.pendingRecovery())
        assertEquals(0, undoLogCount())
    }

    @Test
    fun merge_tags_reversible_reports_missing_when_tag_disappears_after_validation() = runBlocking {
        val source = insertTag("来源")
        val target = insertTag("目标")
        val sourceGone = MediaTagRepository(HidingTagDao(database.tagDao(), source.id), undoRepository, summaryStrings)
        val targetGone = MediaTagRepository(HidingTagDao(database.tagDao(), target.id), undoRepository, summaryStrings)

        assertEquals(TagMergeResult.SourceNotFound, sourceGone.mergeTagsReversible(source.id, target.id))
        assertEquals(TagMergeResult.TargetNotFound, targetGone.mergeTagsReversible(source.id, target.id))
        assertNull(undoRepository.pendingRecovery())
        assertEquals(0, undoLogCount())
    }

    @Test
    fun delete_tag_affected_zero_rows_rolls_back_returns_false_and_writes_no_log() = runBlocking {
        val tag = insertTag("动作")
        val zeroDelete = MediaTagRepository(ZeroDeleteTagDao(database.tagDao()), undoRepository, summaryStrings)

        assertFalse(zeroDelete.deleteTagReversible(tag.id))

        assertEquals(tag, database.tagDao().getById(tag.id))
        assertNull(undoRepository.pendingRecovery())
        assertEquals(0, undoLogCount())
    }

    @Test
    fun legacy_direct_methods_write_no_undo_logs() = runBlocking {
        val items = insertMediaItems(1)
        val deleted = insertTag("待删")
        val source = insertTag("来源")
        val target = insertTag("目标")
        database.tagDao().insertCrossRefs(
            listOf(
                MediaTagCrossRef(items[0].id, deleted.id),
                MediaTagCrossRef(items[0].id, source.id),
            ),
        )

        assertTrue(repository.deleteTag(deleted.id))
        assertNull(database.tagDao().getById(deleted.id))
        assertEquals(TagMergeResult.Success(sourceMediaCount = 1, addedMediaCount = 1), repository.mergeTags(source.id, target.id))
        assertNull(database.tagDao().getById(source.id))
        assertEquals(setOf(target.id), repository.getTagIdsForMedia(listOf(items[0].id))[items[0].id])
        assertNull(undoRepository.pendingRecovery())
        assertEquals(0, undoLogCount())
    }

    @Test
    fun undo_after_new_tag_with_same_name_exists_fails_and_keeps_data() = runBlocking {
        val items = insertMediaItems(2)
        val oldTag = insertTag("动作")
        database.tagDao().insertCrossRefs(listOf(MediaTagCrossRef(items[0].id, oldTag.id)))
        assertTrue(repository.deleteTagReversible(oldTag.id))
        val deleteOffer = requireNotNull(undoRepository.pendingRecovery())
        val newTag = insertTag("动作", createdAt = 5L)
        database.tagDao().insertCrossRefs(listOf(MediaTagCrossRef(items[1].id, newTag.id)))
        val deleteRefsBefore = database.tagDao().getCrossRefsForMedia(items.map { item -> item.id }).toSet()

        assertEquals(
            UndoResult.Failed(MediaTagRepository.FAILURE_REASON_TAG_NAME_TAKEN),
            undoRepository.undo(deleteOffer.id),
        )

        assertNull(database.tagDao().getById(oldTag.id))
        assertEquals(newTag, database.tagDao().getById(newTag.id))
        assertEquals(deleteRefsBefore, database.tagDao().getCrossRefsForMedia(items.map { item -> item.id }).toSet())
        assertEquals(false, database.undoLogDao().getById(deleteOffer.id)?.restored)

        val mergeItems = insertMediaItems(2)
        val source = insertTag("来源")
        val target = insertTag("目标")
        database.tagDao().insertCrossRefs(listOf(MediaTagCrossRef(mergeItems[0].id, source.id)))
        assertEquals(TagMergeResult.Success(sourceMediaCount = 1, addedMediaCount = 1), repository.mergeTagsReversible(source.id, target.id))
        val mergeOffer = requireNotNull(undoRepository.pendingRecovery())
        val newSource = insertTag("来源", createdAt = 9L)
        database.tagDao().insertCrossRefs(listOf(MediaTagCrossRef(mergeItems[1].id, newSource.id)))
        val summariesBefore = database.tagDao().getSummaries().sortedBy { tag -> tag.id }
        val mergeRefsBefore = database.tagDao().getCrossRefsForMedia(mergeItems.map { item -> item.id }).toSet()

        assertEquals(
            UndoResult.Failed(MediaTagRepository.FAILURE_REASON_TAG_NAME_TAKEN),
            undoRepository.undo(mergeOffer.id),
        )

        assertNull(database.tagDao().getById(source.id))
        assertEquals(newSource, database.tagDao().getById(newSource.id))
        assertEquals(summariesBefore, database.tagDao().getSummaries().sortedBy { tag -> tag.id })
        assertEquals(mergeRefsBefore, database.tagDao().getCrossRefsForMedia(mergeItems.map { item -> item.id }).toSet())
        assertEquals(false, database.undoLogDao().getById(mergeOffer.id)?.restored)
    }

    @Test
    fun without_undo_repository_reversible_methods_fall_back_to_direct_writes() = runBlocking {
        val items = insertMediaItems(2)
        val plain = MediaTagRepository(database.tagDao())
        val deleted = insertTag("待删")
        val deletedItems = insertMediaItems(1)
        database.tagDao().insertCrossRefs(listOf(MediaTagCrossRef(deletedItems[0].id, deleted.id)))

        assertTrue(plain.deleteTagReversible(deleted.id))
        assertNull(database.tagDao().getById(deleted.id))
        assertFalse(plain.deleteTagReversible(deleted.id))

        val source = insertTag("来源")
        val target = insertTag("目标")
        database.tagDao().insertCrossRefs(listOf(MediaTagCrossRef(items[0].id, source.id)))

        assertEquals(TagMergeResult.Success(sourceMediaCount = 1, addedMediaCount = 1), plain.mergeTagsReversible(source.id, target.id))
        assertNull(database.tagDao().getById(source.id))
        assertEquals(setOf(target.id), plain.getTagIdsForMedia(listOf(items[0].id))[items[0].id])
        assertNull(undoRepository.pendingRecovery())
        assertEquals(0, undoLogCount())
    }

    private suspend fun insertMediaItems(count: Int): List<MediaItemEntity> {
        val folderId = database.importedFolderDao().getBySourcePath("Movies")?.id ?: database.importedFolderDao().insert(
            ImportedFolderEntity(name = "Movies", sourcePath = "Movies", importedAt = 1L),
        )
        return (1..count).map {
            mediaCounter += 1
            val index = mediaCounter
            val entity = MediaItemEntity(
                folderId = folderId,
                uri = "content://test/$index",
                title = "item$index.mp4",
                fileName = "item$index.mp4",
                mediaType = MediaType.VIDEO,
                durationMs = 60_000L,
                sizeBytes = 1_024L,
                relativePath = "item$index.mp4",
                parentPath = "",
                addedAt = 100L,
            )
            val id = database.mediaItemDao().insertAll(listOf(entity)).single()
            entity.copy(id = id)
        }
    }

    private suspend fun insertTag(name: String, createdAt: Long = 1L): TagEntity {
        val id = database.tagDao().insertTag(TagEntity(name = name, createdAt = createdAt))
        return TagEntity(id = id, name = name, createdAt = createdAt)
    }

    private fun undoLogCount(): Int = database.openHelper.readableDatabase
        .query(SimpleSQLiteQuery("SELECT COUNT(*) FROM undo_log"))
        .use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }

    private var mediaCounter = 0

    private class RecordingSummaryStrings : UndoSummaryStrings {
        val stringCalls: MutableList<Int> = mutableListOf()
        val pluralCalls: MutableList<Triple<Int, Int, List<Any>>> = mutableListOf()

        override fun string(resId: Int): String {
            stringCalls += resId
            return "s:$resId:%1\$s>%2\$s"
        }

        override fun plural(resId: Int, quantity: Int, vararg args: Any): String {
            pluralCalls += Triple(resId, quantity, args.toList())
            return "p:$resId:$quantity:${args.joinToString(",")}"
        }
    }

    private class FailingDeleteTagDao(private val delegate: TagDao) : TagDao by delegate {
        override suspend fun deleteTag(tagId: Long): Int = error("delete tag boom")
    }

    private class ZeroDeleteTagDao(private val delegate: TagDao) : TagDao by delegate {
        override suspend fun deleteTag(tagId: Long): Int = 0
    }

    private class HidingTagDao(
        private val delegate: TagDao,
        private val hiddenId: Long,
    ) : TagDao by delegate {
        override suspend fun getById(tagId: Long): TagEntity? = if (tagId == hiddenId) null else delegate.getById(tagId)
    }

    private class FailingMergeTagDao(private val delegate: TagDao) : TagDao by delegate {
        override suspend fun mergeTag(sourceId: Long, targetId: Long): TagMergeStats? = error("merge tag boom")
    }

    private class NullMergeTagDao(private val delegate: TagDao) : TagDao by delegate {
        override suspend fun mergeTag(sourceId: Long, targetId: Long): TagMergeStats? = null
    }
}
