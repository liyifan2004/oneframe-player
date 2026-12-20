/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、ApplicationProvider）、Room.inMemoryDatabaseBuilder、kotlinx.coroutines（runBlocking、withTimeout、withTimeoutOrNull、flow.first、flow.take、flow.toList）、主源码 data（MediaLibraryDatabase、ImportedFolderEntity、MediaItemEntity、MediaResumeStateEntity、MediaTagCrossRef、TagEntity、MediaType）与 data.undo（UndoRepository、UndoScope、UndoRowKey、UndoSnapshotKind、UndoTable、UndoLogEntity、UndoOffer、UndoResult）
[OUTPUT]: 导出 UndoRepositoryTest（删除前像逐行恢复、更新前像恢复且不触发外键级联、新增行删除与删除行恢复按外键序、perform 中途失败整体回滚、幂等与 NotFound、24 小时过期与 cleanupExpired、pendingRecovery 最近一条与 offers 发射、损坏载荷返回 Failed、文本主键与复合主键恢复、键列校验、空捕获不写日志不发提示、非 Room 快照恢复与失败回滚、offers 积压不丢、pendingRecoveries 多条倒序、旧格式 DELETE/UPDATE/INSERT 载荷兼容、复合键跨分块去重与进程重启恢复，共 25 个用例）
[POS]: test/data/undo 的撤销仓库 Robolectric 内存 Room 单测。用真实 Room 事务与 DAO 验证跨表快照捕获、单事务原子性、多列键恢复、非 Room 快照通道、外键顺序恢复、提示不丢与过期语义。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data.undo

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.MediaLibraryDatabase
import com.liyifan.oneframe.data.MediaResumeStateEntity
import com.liyifan.oneframe.data.MediaTagCrossRef
import com.liyifan.oneframe.data.TagEntity
import com.liyifan.oneframe.domain.MediaTagPair
import com.liyifan.oneframe.domain.MediaType
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class UndoRepositoryTest {
    private var currentTime: Long = START_TIME
    private lateinit var database: MediaLibraryDatabase
    private lateinit var repository: UndoRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MediaLibraryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = UndoRepository(database, now = { currentTime })
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun perform_captures_deleted_rows_and_undo_restores_them_identically() = runBlocking {
        val folderId = database.insertFolder("测试文件夹", "Movies/Test")
        val first = database.insertItem(folderId, "content://test/1", "第一项", positionMs = 1_200L, lastPlayedAt = 200L)
        val second = database.insertItem(folderId, "content://test/2", "第二项")
        val tagId = database.tagDao().insertTag(TagEntity(name = "收藏标签", createdAt = 10L))
        database.tagDao().insertCrossRefs(
            listOf(MediaTagCrossRef(first.id, tagId), MediaTagCrossRef(second.id, tagId)),
        )
        val beforeItems = database.mediaItemDao().getAll().sortedBy { it.id }
        val beforeRefs = database.tagDao().getCrossRefsForMedia(listOf(first.id, second.id)).toSet()

        repository.perform(summary = "已移除 2 项", action = "remove_media") {
            captureDeleted(UndoTable.MEDIA_TAGS, "mediaId IN (?, ?)", listOf(first.id, second.id))
            captureDeleted(UndoTable.MEDIA_ITEMS, "id IN (?, ?)", listOf(first.id, second.id))
            assertEquals(2, database.mediaItemDao().deleteByIds(listOf(first.id, second.id)))
        }

        assertTrue(database.mediaItemDao().getAll().isEmpty())
        val offer = requireNotNull(repository.pendingRecovery())
        assertEquals("已移除 2 项", offer.summary)

        assertEquals(UndoResult.Restored, repository.undo(offer.id))
        assertEquals(beforeItems, database.mediaItemDao().getAll().sortedBy { it.id })
        assertEquals(
            beforeRefs,
            database.tagDao().getCrossRefsForMedia(listOf(first.id, second.id)).toSet(),
        )
        assertEquals(true, database.undoLogDao().getById(offer.id)?.restored)
    }

    @Test
    fun undo_restores_updated_rows_without_cascading_child_rows() = runBlocking {
        val folderId = database.insertFolder("测试文件夹", "Movies/Test")
        val item = database.insertItem(folderId, "content://test/1", "第一项", positionMs = 1_200L, lastPlayedAt = 200L)
        val tagId = database.tagDao().insertTag(TagEntity(name = "标签", createdAt = 10L))
        database.tagDao().insertCrossRefs(listOf(MediaTagCrossRef(item.id, tagId)))
        val beforeFolder = database.importedFolderDao().getById(folderId)
        val beforeItem = database.mediaItemDao().getById(item.id)
        val beforeRefs = database.tagDao().getCrossRefsForMedia(listOf(item.id))

        repository.perform(summary = "已重置进度", action = "reset_progress") {
            captureUpdated(UndoTable.MEDIA_ITEMS, listOf(item.id))
            captureUpdated(UndoTable.IMPORTED_FOLDERS, listOf(folderId))
            assertEquals(1, database.mediaItemDao().resetPlaybackProgress(item.id))
            database.importedFolderDao().updateName(folderId, "改名后的文件夹")
        }
        assertEquals(0L, database.mediaItemDao().getById(item.id)?.positionMs)
        assertNull(database.mediaItemDao().getById(item.id)?.lastPlayedAt)
        assertEquals("改名后的文件夹", database.importedFolderDao().getById(folderId)?.name)

        val offer = requireNotNull(repository.pendingRecovery())
        assertEquals(UndoResult.Restored, repository.undo(offer.id))

        assertEquals(beforeItem, database.mediaItemDao().getById(item.id))
        assertEquals(beforeFolder, database.importedFolderDao().getById(folderId))
        assertEquals(beforeRefs, database.tagDao().getCrossRefsForMedia(listOf(item.id)))
        assertEquals(1, database.mediaItemDao().getAll().size)
    }

    @Test
    fun undo_deletes_inserted_rows_and_restores_deleted_rows_in_foreign_key_order() = runBlocking {
        val oldFolderId = database.insertFolder("旧文件夹", "Movies/Old")
        database.insertItem(oldFolderId, "content://test/old", "旧条目", positionMs = 500L, lastPlayedAt = 50L)
        val beforeItems = database.mediaItemDao().getAll()

        repository.perform(summary = "合并文件夹", action = "merge_folder") {
            captureDeleted(UndoTable.IMPORTED_FOLDERS, "id = ?", listOf(oldFolderId))
            captureDeleted(UndoTable.MEDIA_ITEMS, "folderId = ?", listOf(oldFolderId))
            database.importedFolderDao().deleteFolderWithItems(oldFolderId)
            val newFolderId = database.importedFolderDao().insert(
                ImportedFolderEntity(name = "新文件夹", sourcePath = "Movies/New", importedAt = 20L),
            )
            val newItemId = database.mediaItemDao().insertAll(
                listOf(sampleItem(newFolderId, "content://test/new", "新条目")),
            ).single()
            noteInserted(UndoTable.IMPORTED_FOLDERS, newFolderId)
            noteInserted(UndoTable.MEDIA_ITEMS, newItemId)
        }
        assertEquals(listOf("新文件夹"), database.importedFolderDao().getAll().map { it.name })
        assertEquals(listOf("新条目"), database.mediaItemDao().getAll().map { it.title })

        val offer = requireNotNull(repository.pendingRecovery())
        assertEquals(UndoResult.Restored, repository.undo(offer.id))

        assertEquals(listOf("旧文件夹"), database.importedFolderDao().getAll().map { it.name })
        assertEquals(beforeItems, database.mediaItemDao().getAll())
    }

    @Test
    fun perform_rolls_back_business_changes_and_log_when_block_throws() = runBlocking {
        val folderId = database.insertFolder("测试文件夹", "Movies/Test")
        val item = database.insertItem(folderId, "content://test/1", "第一项")
        val offers = mutableListOf<UndoOffer>()
        val collector = launch(start = CoroutineStart.UNDISPATCHED) {
            repository.offers.collect { offer -> offers += offer }
        }
        val failure = runCatching {
            repository.perform(summary = "失败清理", action = "clear_history") {
                captureDeleted(UndoTable.MEDIA_ITEMS, "id = ?", listOf(item.id))
                database.mediaItemDao().deleteByIds(listOf(item.id))
                database.importedFolderDao().insert(
                    ImportedFolderEntity(name = "半迁移", sourcePath = "Movies/Half", importedAt = 30L),
                )
                error("业务失败")
            }
        }
        collector.cancel()

        assertTrue(failure.isFailure)
        assertEquals("业务失败", failure.exceptionOrNull()?.message)
        assertEquals(listOf(item), database.mediaItemDao().getAll())
        assertEquals(listOf("测试文件夹"), database.importedFolderDao().getAll().map { it.name })
        assertNull(repository.pendingRecovery())
        assertTrue(offers.isEmpty())
    }

    @Test
    fun undo_is_idempotent_and_reports_not_found_and_already_restored() = runBlocking {
        val folderId = database.insertFolder("测试文件夹", "Movies/Test")
        val item = database.insertItem(folderId, "content://test/1", "第一项")
        repository.perform(summary = "已移除", action = "remove_media") {
            captureDeleted(UndoTable.MEDIA_ITEMS, "id = ?", listOf(item.id))
            database.mediaItemDao().deleteByIds(listOf(item.id))
        }
        val logId = requireNotNull(database.undoLogDao().getLatestPending(currentTime)).id

        assertEquals(UndoResult.Restored, repository.undo(logId))
        assertEquals(UndoResult.AlreadyRestored, repository.undo(logId))
        assertEquals(UndoResult.NotFound, repository.undo(logId + 100L))
        assertEquals(listOf(item), database.mediaItemDao().getAll())
    }

    @Test
    fun undo_reports_expired_after_24_hours_and_cleanup_removes_only_expired_logs() = runBlocking {
        val folderId = database.insertFolder("测试文件夹", "Movies/Test")
        val item = database.insertItem(folderId, "content://test/1", "第一项")
        repository.perform(summary = "已移除", action = "remove_media") {
            captureDeleted(UndoTable.MEDIA_ITEMS, "id = ?", listOf(item.id))
            database.mediaItemDao().deleteByIds(listOf(item.id))
        }
        val firstLog = requireNotNull(database.undoLogDao().getLatestPending(currentTime))
        assertEquals(START_TIME + UndoRepository.UNDO_TTL_MILLIS, firstLog.expiresAt)

        currentTime += UndoRepository.UNDO_TTL_MILLIS
        assertNull(repository.pendingRecovery())
        assertEquals(UndoResult.Expired, repository.undo(firstLog.id))

        repository.perform(summary = "第二次", action = "second") {
            noteInserted(UndoTable.TAGS, 1L)
        }
        val secondOffer = requireNotNull(repository.pendingRecovery())
        repository.cleanupExpired()

        assertEquals(UndoResult.NotFound, repository.undo(firstLog.id))
        assertEquals(secondOffer, repository.pendingRecovery())
    }

    @Test
    fun pending_recovery_returns_latest_and_offers_emit_after_successful_perform() = runBlocking {
        val offers = mutableListOf<UndoOffer>()
        val collector = launch(start = CoroutineStart.UNDISPATCHED) {
            repository.offers.collect { offer -> offers += offer }
        }
        repository.perform(summary = "第一次", action = "first") {
            noteInserted(UndoTable.TAGS, 1L)
        }
        yield()
        val firstOffer = requireNotNull(offers.lastOrNull())
        assertEquals("第一次", firstOffer.summary)

        currentTime += SECOND_OFFSET_MILLIS
        repository.perform(summary = "第二次", action = "second") {
            noteInserted(UndoTable.TAGS, 2L)
        }
        yield()

        assertEquals(2, offers.size)
        val secondOffer = requireNotNull(repository.pendingRecovery())
        assertEquals("第二次", secondOffer.summary)
        assertEquals(offers[1].id, secondOffer.id)
        assertEquals(UndoResult.Restored, repository.undo(secondOffer.id))
        val firstPending = requireNotNull(repository.pendingRecovery())
        assertEquals(firstOffer.id, firstPending.id)
        assertEquals(UndoResult.Restored, repository.undo(firstPending.id))
        assertNull(repository.pendingRecovery())
        collector.cancel()
    }

    @Test
    fun undo_returns_failed_for_corrupt_payload_and_keeps_row_unrestored() = runBlocking {
        val logId = database.undoLogDao().insert(
            UndoLogEntity(
                createdAt = currentTime,
                expiresAt = currentTime + UndoRepository.UNDO_TTL_MILLIS,
                action = "broken",
                summary = "损坏的撤销",
                payloadJson = "{not-valid",
            ),
        )

        val result = repository.undo(logId)

        assertTrue(result is UndoResult.Failed)
        assertNotNull((result as UndoResult.Failed).reason)
        assertEquals(false, database.undoLogDao().getById(logId)?.restored)
    }

    @Test
    fun capture_updated_restores_text_primary_key_resume_state() = runBlocking {
        val state = MediaResumeStateEntity(
            pathKey = "Movies/Test/视频.mp4",
            positionMs = 5_000L,
            lastPlayedAt = 100L,
            isFavorite = true,
            tagNames = "标签",
            updatedAt = 10L,
        )
        database.mediaResumeStateDao().upsert(state)
        val updated = state.copy(positionMs = 0L, lastPlayedAt = null, updatedAt = 20L)

        repository.perform(summary = "已重置观看进度", action = "reset_progress") {
            captureUpdatedByKeys(UndoTable.MEDIA_RESUME_STATES, listOf(UndoRowKey.ofText("pathKey", state.pathKey)))
            database.mediaResumeStateDao().upsert(updated)
        }
        assertEquals(updated, database.mediaResumeStateDao().getByPathKey(state.pathKey))

        val offer = requireNotNull(repository.pendingRecovery())
        assertEquals(UndoResult.Restored, repository.undo(offer.id))
        assertEquals(state, database.mediaResumeStateDao().getByPathKey(state.pathKey))
    }

    @Test
    fun multi_column_keys_restore_composite_media_tags_rows() = runBlocking {
        val folderId = database.insertFolder("测试文件夹", "Movies/Test")
        val item = database.insertItem(folderId, "content://test/1", "第一项")
        val firstTag = database.tagDao().insertTag(TagEntity(name = "标签一", createdAt = 1L))
        val secondTag = database.tagDao().insertTag(TagEntity(name = "标签二", createdAt = 2L))
        database.tagDao().insertCrossRefs(
            listOf(MediaTagCrossRef(item.id, firstTag), MediaTagCrossRef(item.id, secondTag)),
        )

        repository.perform(summary = "已删除标签关联", action = "remove_tags") {
            captureUpdatedByKeys(
                UndoTable.MEDIA_TAGS,
                listOf(
                    UndoRowKey.of("mediaId" to item.id, "tagId" to firstTag),
                    UndoRowKey.of("tagId" to secondTag, "mediaId" to item.id),
                ),
            )
            assertEquals(2, database.tagDao().deleteCrossRefsByMedia(listOf(item.id)))
        }
        assertTrue(database.tagDao().getCrossRefsForMedia(listOf(item.id)).isEmpty())

        val offer = requireNotNull(repository.pendingRecovery())
        assertEquals(UndoResult.Restored, repository.undo(offer.id))
        assertEquals(
            setOf(MediaTagPair(item.id, firstTag), MediaTagPair(item.id, secondTag)),
            database.tagDao().getCrossRefsForMedia(listOf(item.id)).toSet(),
        )
    }

    @Test
    fun note_inserted_with_composite_key_deletes_only_that_row() = runBlocking {
        val folderId = database.insertFolder("测试文件夹", "Movies/Test")
        val item = database.insertItem(folderId, "content://test/1", "第一项")
        val existingTag = database.tagDao().insertTag(TagEntity(name = "已有", createdAt = 1L))
        val addedTag = database.tagDao().insertTag(TagEntity(name = "新增", createdAt = 2L))
        val untouchedTag = database.tagDao().insertTag(TagEntity(name = "未记录", createdAt = 3L))
        database.tagDao().insertCrossRefs(listOf(MediaTagCrossRef(item.id, existingTag)))

        repository.perform(summary = "已添加标签", action = "add_tag") {
            database.tagDao().insertCrossRefs(
                listOf(MediaTagCrossRef(item.id, addedTag), MediaTagCrossRef(item.id, untouchedTag)),
            )
            noteInsertedByKey(
                UndoTable.MEDIA_TAGS,
                UndoRowKey.of("tagId" to addedTag, "mediaId" to item.id),
            )
        }

        val offer = requireNotNull(repository.pendingRecovery())
        assertEquals(UndoResult.Restored, repository.undo(offer.id))
        assertEquals(
            setOf(MediaTagPair(item.id, existingTag), MediaTagPair(item.id, untouchedTag)),
            database.tagDao().getCrossRefsForMedia(listOf(item.id)).toSet(),
        )
    }

    @Test
    fun key_validation_rejects_wrong_columns_and_invalid_keys() = runBlocking {
        val scope = UndoScope(database)
        assertTrue(
            runCatching { scope.captureUpdated(UndoTable.MEDIA_TAGS, listOf(10L)) }
                .exceptionOrNull() is IllegalArgumentException,
        )
        assertTrue(
            runCatching { scope.captureUpdatedByKeys(UndoTable.MEDIA_TAGS, listOf(UndoRowKey.ofLong("mediaId", 10L))) }
                .exceptionOrNull() is IllegalArgumentException,
        )
        assertTrue(
            runCatching {
                scope.captureUpdatedByKeys(UndoTable.MEDIA_TAGS, listOf(UndoRowKey.of("mediaId" to 10L, "mediaId" to 11L)))
            }.exceptionOrNull() is IllegalArgumentException,
        )
        assertTrue(
            runCatching { scope.noteInserted(UndoTable.MEDIA_TAGS, 10L) }
                .exceptionOrNull() is IllegalArgumentException,
        )
        assertTrue(
            runCatching { scope.noteInsertedByKey(UndoTable.MEDIA_TAGS, UndoRowKey.ofLong("mediaId", 10L)) }
                .exceptionOrNull() is IllegalArgumentException,
        )
        assertTrue(
            runCatching { scope.captureUpdated(UndoTable.TAGS, listOf(10L), primaryKeyColumn = "mediaId") }
                .exceptionOrNull() is IllegalArgumentException,
        )
        assertTrue(
            runCatching { scope.captureUpdated(UndoTable.MEDIA_RESUME_STATES, listOf(10L)) }
                .exceptionOrNull() is IllegalArgumentException,
        )
        assertTrue(
            runCatching { UndoRowKey(listOf("mediaId", "tagId"), listOf(10L, null)) }
                .exceptionOrNull() is IllegalArgumentException,
        )
        scope.captureUpdated(UndoTable.MEDIA_TAGS, emptyList())
        scope.captureUpdatedByKeys(UndoTable.MEDIA_TAGS, emptyList<UndoRowKey>())
        assertTrue(
            runCatching { repository.perform<Unit>(summary = "空", action = "noop") { } }
                .exceptionOrNull() == null,
        )
    }

    @Test
    fun empty_perform_returns_value_without_log_or_offer() = runBlocking {
        val folderId = database.insertFolder("测试文件夹", "Movies/Test")
        val result = repository.perform(summary = "空操作", action = "noop") {
            captureDeleted(UndoTable.MEDIA_ITEMS, "id = ?", listOf(999_999L))
            42
        }

        assertEquals(42, result)
        assertNull(repository.pendingRecovery())
        assertTrue(repository.pendingRecoveries().isEmpty())
        val leakedOffer: UndoOffer? = withTimeoutOrNull(100) { repository.offers.first() }
        assertNull(leakedOffer)
        assertNotNull(database.importedFolderDao().getById(folderId))
    }

    @Test
    fun snapshot_only_perform_restores_through_registered_restorer() = runBlocking {
        val restoredPayloads = mutableListOf<String>()
        repository.registerSnapshotRestorer(UndoSnapshotKind.APP_SETTINGS) { payload ->
            restoredPayloads += payload
        }

        repository.perform(summary = "已恢复默认设置", action = "reset_settings") {
            captureSnapshot(UndoSnapshotKind.APP_SETTINGS, """{"settings":{"theme":"zinc"}}""")
        }

        val offer = requireNotNull(repository.pendingRecovery())
        assertEquals(UndoResult.Restored, repository.undo(offer.id))
        assertEquals(listOf("""{"settings":{"theme":"zinc"}}"""), restoredPayloads)
        assertEquals(true, database.undoLogDao().getById(offer.id)?.restored)
    }

    @Test
    fun unregistered_snapshot_rolls_back_perform() = runBlocking {
        val folderId = database.insertFolder("测试文件夹", "Movies/Test")

        val failure = runCatching {
            repository.perform(summary = "未注册快照", action = "reset_settings") {
                captureSnapshot(UndoSnapshotKind.APP_SETTINGS, "{}")
                database.importedFolderDao().deleteFolderWithItems(folderId)
            }
        }

        assertTrue(failure.isFailure)
        assertTrue(failure.exceptionOrNull() is IllegalArgumentException)
        assertNotNull(database.importedFolderDao().getById(folderId))
        assertNull(repository.pendingRecovery())
    }

    @Test
    fun snapshot_failure_rolls_back_rows_and_keeps_record_unrestored_then_retry_succeeds() = runBlocking {
        val folderId = database.insertFolder("测试文件夹", "Movies/Test")
        val item = database.insertItem(folderId, "content://test/1", "第一项")
        repository.registerSnapshotRestorer(UndoSnapshotKind.APP_SETTINGS) { error("快照恢复失败") }
        repository.perform(summary = "已重置", action = "reset_settings") {
            captureDeleted(UndoTable.MEDIA_ITEMS, "id = ?", listOf(item.id))
            captureSnapshot(UndoSnapshotKind.APP_SETTINGS, "payload")
            database.mediaItemDao().deleteByIds(listOf(item.id))
        }
        val logId = requireNotNull(repository.pendingRecovery()).id

        val failed = repository.undo(logId)
        assertTrue(failed is UndoResult.Failed)
        assertTrue(database.mediaItemDao().getById(item.id) == null)
        assertEquals(false, database.undoLogDao().getById(logId)?.restored)

        val restoredPayloads = mutableListOf<String>()
        repository.registerSnapshotRestorer(UndoSnapshotKind.APP_SETTINGS) { payload ->
            restoredPayloads += payload
        }
        assertEquals(UndoResult.Restored, repository.undo(logId))
        assertEquals(item, database.mediaItemDao().getById(item.id))
        assertEquals(listOf("payload"), restoredPayloads)
    }

    @Test
    fun missing_snapshot_restorer_fails_undo_and_keeps_record_unrestored() = runBlocking {
        repository.registerSnapshotRestorer(UndoSnapshotKind.APP_SETTINGS) { }
        repository.perform(summary = "已重置", action = "reset_settings") {
            captureSnapshot(UndoSnapshotKind.APP_SETTINGS, "payload")
        }
        val logId = requireNotNull(repository.pendingRecovery()).id

        val restarted = UndoRepository(database, now = { currentTime })
        val failed = restarted.undo(logId)

        assertTrue(failed is UndoResult.Failed)
        assertEquals(false, database.undoLogDao().getById(logId)?.restored)
        restarted.registerSnapshotRestorer(UndoSnapshotKind.APP_SETTINGS) { }
        assertEquals(UndoResult.Restored, restarted.undo(logId))
    }

    @Test
    fun offers_buffer_all_emissions_without_collector_in_order() = runBlocking {
        val summaries = listOf("第一次", "第二次", "第三次")
        summaries.forEachIndexed { index, summary ->
            currentTime += SECOND_OFFSET_MILLIS
            repository.perform(summary = summary, action = "op_$index") {
                noteInserted(UndoTable.TAGS, (index + 1).toLong())
            }
        }

        val received = withTimeout(5_000) { repository.offers.take(3).toList() }

        assertEquals(summaries, received.map { it.summary })
        assertEquals(3, received.map { it.id }.toSet().size)
        assertEquals(received.last(), repository.pendingRecovery())
    }

    @Test
    fun pending_recoveries_returns_newest_limited_and_excludes_expired() = runBlocking {
        val summaries = listOf("一", "二", "三", "四")
        summaries.forEach { summary ->
            currentTime += SECOND_OFFSET_MILLIS
            repository.perform(summary = summary, action = "op") {
                noteInserted(UndoTable.TAGS, 1L)
            }
        }

        assertEquals(listOf("四", "三", "二"), repository.pendingRecoveries().map { it.summary })
        assertEquals(listOf("四"), repository.pendingRecoveries(limit = 1).map { it.summary })
        assertTrue(repository.pendingRecoveries(limit = 0).isEmpty())

        currentTime += UndoRepository.UNDO_TTL_MILLIS
        assertTrue(repository.pendingRecoveries().isEmpty())
        assertNull(repository.pendingRecovery())
    }

    @Test
    fun old_payload_without_primary_key_columns_still_decodes_and_restores() = runBlocking {
        val folderId = database.insertFolder("测试文件夹", "Movies/Test")
        val item = database.insertItem(folderId, "content://test/1", "第一项")
        repository.perform(summary = "已移除", action = "remove_media") {
            captureDeleted(UndoTable.MEDIA_ITEMS, "id = ?", listOf(item.id))
            database.mediaItemDao().deleteByIds(listOf(item.id))
        }
        val original = requireNotNull(database.undoLogDao().getLatestPending(currentTime))
        val oldFormat = original.payloadJson.replace(",\"primaryKeyColumns\":[\"id\"]", "")
        assertTrue(oldFormat != original.payloadJson)
        val oldLogId = database.undoLogDao().insert(
            original.copy(
                id = 0L,
                createdAt = currentTime + SECOND_OFFSET_MILLIS,
                expiresAt = currentTime + SECOND_OFFSET_MILLIS + UndoRepository.UNDO_TTL_MILLIS,
                payloadJson = oldFormat,
            ),
        )

        assertEquals(UndoResult.Restored, repository.undo(oldLogId))
        assertEquals(item, database.mediaItemDao().getById(item.id))
    }

    @Test
    fun new_repository_instance_can_undo_existing_record() = runBlocking {
        val folderId = database.insertFolder("测试文件夹", "Movies/Test")
        val item = database.insertItem(folderId, "content://test/1", "第一项")
        repository.perform(summary = "已移除", action = "remove_media") {
            captureDeleted(UndoTable.MEDIA_ITEMS, "id = ?", listOf(item.id))
            database.mediaItemDao().deleteByIds(listOf(item.id))
        }
        val offer = requireNotNull(repository.pendingRecovery())

        val restarted = UndoRepository(database, now = { currentTime })
        assertEquals(listOf(offer), restarted.pendingRecoveries())
        assertEquals(UndoResult.Restored, restarted.undo(offer.id))
        assertFalse(database.mediaItemDao().getAll().isEmpty())
        assertEquals(item, database.mediaItemDao().getById(item.id))
    }

    @Test
    fun old_payload_media_tags_delete_restores_tag_associations() = runBlocking {
        val folderId = database.insertFolder("测试文件夹", "Movies/Test")
        val item = database.insertItem(folderId, "content://test/1", "第一项")
        val tagId = database.tagDao().insertTag(TagEntity(name = "标签", createdAt = 1L))
        database.tagDao().insertCrossRefs(listOf(MediaTagCrossRef(item.id, tagId)))
        repository.perform(summary = "已移除标签关联", action = "remove_tags") {
            captureDeleted(UndoTable.MEDIA_TAGS, "mediaId = ?", listOf(item.id))
            database.tagDao().deleteCrossRefsByMedia(listOf(item.id))
        }
        val original = requireNotNull(database.undoLogDao().getLatestPending(currentTime))
        val oldFormat = original.payloadJson.replace(",\"primaryKeyColumns\":[\"mediaId\",\"tagId\"]", "")
        assertTrue(oldFormat != original.payloadJson)
        val oldLogId = database.undoLogDao().insert(original.copy(id = 0L, payloadJson = oldFormat))

        assertEquals(UndoResult.Restored, repository.undo(oldLogId))
        assertEquals(listOf(MediaTagPair(item.id, tagId)), database.tagDao().getCrossRefsForMedia(listOf(item.id)))
    }

    @Test
    fun old_payload_update_restores_full_row_snapshot() = runBlocking {
        val folderId = database.insertFolder("测试文件夹", "Movies/Test")
        val item = database.insertItem(folderId, "content://test/1", "第一项")
        val tagId = database.tagDao().insertTag(TagEntity(name = "标签", createdAt = 1L))
        database.tagDao().insertCrossRefs(listOf(MediaTagCrossRef(item.id, tagId)))
        repository.perform(summary = "已删除标签关联", action = "remove_tags") {
            captureUpdatedByKeys(UndoTable.MEDIA_TAGS, listOf(UndoRowKey.of("mediaId" to item.id, "tagId" to tagId)))
            database.tagDao().deleteCrossRefsByMedia(listOf(item.id))
        }
        val original = requireNotNull(database.undoLogDao().getLatestPending(currentTime))
        val oldFormat = original.payloadJson.replace(",\"primaryKeyColumns\":[\"mediaId\",\"tagId\"]", "")
        assertTrue(oldFormat != original.payloadJson)
        val oldLogId = database.undoLogDao().insert(original.copy(id = 0L, payloadJson = oldFormat))

        assertEquals(UndoResult.Restored, repository.undo(oldLogId))
        assertEquals(listOf(MediaTagPair(item.id, tagId)), database.tagDao().getCrossRefsForMedia(listOf(item.id)))
    }

    @Test
    fun old_payload_insert_deletes_single_column_row_and_rejects_composite_insert() = runBlocking {
        val tagId = database.tagDao().insertTag(TagEntity(name = "待删除", createdAt = 1L))
        val singleColumnLog = database.undoLogDao().insert(
            UndoLogEntity(
                createdAt = currentTime,
                expiresAt = currentTime + UndoRepository.UNDO_TTL_MILLIS,
                action = "add_tag",
                summary = "添加标签",
                payloadJson = """{"operations":[{"table":"tags","operation":"INSERT","primaryKeyColumn":"id","values":{"id":{"type":"long","value":"$tagId"}}}]}""",
            ),
        )
        assertEquals(UndoResult.Restored, repository.undo(singleColumnLog))
        assertNull(database.tagDao().getById(tagId))

        val folderId = database.insertFolder("测试文件夹", "Movies/Test")
        val item = database.insertItem(folderId, "content://test/1", "第一项")
        val existingTag = database.tagDao().insertTag(TagEntity(name = "标签", createdAt = 2L))
        database.tagDao().insertCrossRefs(listOf(MediaTagCrossRef(item.id, existingTag)))
        val compositeLog = database.undoLogDao().insert(
            UndoLogEntity(
                createdAt = currentTime + SECOND_OFFSET_MILLIS,
                expiresAt = currentTime + UndoRepository.UNDO_TTL_MILLIS + SECOND_OFFSET_MILLIS,
                action = "add_tag",
                summary = "添加标签关联",
                payloadJson = """{"operations":[{"table":"media_tags","operation":"INSERT","primaryKeyColumn":"mediaId","values":{"mediaId":{"type":"long","value":"${item.id}"}}}]}""",
            ),
        )
        val failed = repository.undo(compositeLog)
        assertTrue(failed is UndoResult.Failed)
        assertEquals(false, database.undoLogDao().getById(compositeLog)?.restored)
        assertEquals(listOf(MediaTagPair(item.id, existingTag)), database.tagDao().getCrossRefsForMedia(listOf(item.id)))
    }

    @Test
    fun capture_updated_by_keys_chunks_more_than_250_composite_keys_and_dedups() = runBlocking {
        val folderId = database.insertFolder("测试文件夹", "Movies/Test")
        val item = database.insertItem(folderId, "content://test/1", "第一项")
        val tags = (0 until 260).map { index -> TagEntity(name = "标签$index", createdAt = index.toLong()) }
        val tagIds = database.tagDao().insertTags(tags)
        database.tagDao().insertCrossRefs(tagIds.map { tagId -> MediaTagCrossRef(item.id, tagId) })
        val keys = tagIds.map { tagId -> UndoRowKey.of("mediaId" to item.id, "tagId" to tagId) }

        repository.perform(summary = "已移除标签关联", action = "remove_tags") {
            captureUpdatedByKeys(UndoTable.MEDIA_TAGS, keys + keys.first())
            assertEquals(260, database.tagDao().deleteCrossRefsByMedia(listOf(item.id)))
        }
        val log = requireNotNull(database.undoLogDao().getLatestPending(currentTime))
        assertEquals(260, UndoPayloadCodec.decode(log.payloadJson).operations.size)

        assertEquals(UndoResult.Restored, repository.undo(log.id))
        assertEquals(260, database.tagDao().getCrossRefsForMedia(listOf(item.id)).size)
    }

    private companion object {
        const val START_TIME = 1_000_000L
        const val SECOND_OFFSET_MILLIS = 1_000L
    }
}

private suspend fun MediaLibraryDatabase.insertFolder(name: String, sourcePath: String): Long = importedFolderDao().insert(ImportedFolderEntity(name = name, sourcePath = sourcePath, importedAt = 10L))

private suspend fun MediaLibraryDatabase.insertItem(
    folderId: Long,
    uri: String,
    title: String,
    positionMs: Long = 0L,
    lastPlayedAt: Long? = null,
): MediaItemEntity {
    val entity = sampleItem(folderId, uri, title).copy(
        positionMs = positionMs,
        lastPlayedAt = lastPlayedAt,
    )
    val id = mediaItemDao().insertAll(listOf(entity)).single()
    return entity.copy(id = id)
}

private fun sampleItem(folderId: Long, uri: String, title: String): MediaItemEntity = MediaItemEntity(
    folderId = folderId,
    uri = uri,
    title = title,
    fileName = "$title.mp4",
    mediaType = MediaType.VIDEO,
    durationMs = 60_000L,
    sizeBytes = 1_024L,
    relativePath = "$title.mp4",
    parentPath = "",
    addedAt = 100L,
)
