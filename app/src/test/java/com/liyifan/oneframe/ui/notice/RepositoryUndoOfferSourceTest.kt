/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config）、Room.inMemoryDatabaseBuilder、kotlinx.coroutines（runBlocking、first、flow、toList）；依赖主源码 data（ImportedFolderEntity、MediaItemEntity、MediaLibraryDatabase、MediaTagRepository、MediaType）与 data.undo（UndoRepository、UndoResult、UndoTable）与同包 AppNotice、AppNoticeBus、AppNoticeTone、RepositoryUndoOfferSource、UndoOfferUi、mapUndoOffers 与 util（AppLog、AppLogLevel、AppLogWriter）
[OUTPUT]: 导出 RepositoryUndoOfferSourceTest（记录与待恢复映射为 UndoOfferUi、多条待恢复按新到旧与上限映射、撤销成功后不投递提示、撤销失败时投递 danger 提示、合并后父文件夹新增内容导致的撤销失败投递专用提示、标签撤销同名冲突失败投递专用提示、部分恢复投递带重试关联动作的提示且只重试部分快照、仓库抛非 SQLite 异常时单条与多条待恢复记 warning 返回 null/空列表、offers 上游抛异常时记 warning 正常结束，11 个用例）
[POS]: test/ui/notice 的撤销接线测试。锁定提示宿主消费的撤销来源与真实撤销仓库字段一致，且失败与数据库异常均不静默、不崩溃。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.notice

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.ImportedFolderEntity
import com.liyifan.oneframe.data.MediaItemEntity
import com.liyifan.oneframe.data.MediaLibraryDatabase
import com.liyifan.oneframe.data.MediaRepository
import com.liyifan.oneframe.data.MediaTagRepository
import com.liyifan.oneframe.data.TagEntity
import com.liyifan.oneframe.data.undo.UndoRepository
import com.liyifan.oneframe.data.undo.UndoSnapshotKind
import com.liyifan.oneframe.data.undo.UndoTable
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.util.AppLog
import com.liyifan.oneframe.util.AppLogLevel
import com.liyifan.oneframe.util.AppLogWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import com.liyifan.oneframe.data.undo.UndoOffer as RepositoryUndoOffer

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class RepositoryUndoOfferSourceTest {
    private lateinit var database: MediaLibraryDatabase
    private lateinit var repository: UndoRepository
    private lateinit var scope: CoroutineScope
    private lateinit var source: RepositoryUndoOfferSource

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MediaLibraryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = UndoRepository(database)
        scope = CoroutineScope(SupervisorJob() + kotlinx.coroutines.Dispatchers.Unconfined)
        source = RepositoryUndoOfferSource(repository, RETRY_LABEL, scope)
    }

    @After
    fun tearDown() {
        scope.cancel()
        AppNoticeBus.controller.current.value?.let { AppNoticeBus.dismiss(it.id) }
        database.close()
    }

    @Test
    fun offers_and_pending_recovery_map_to_notice_model() = runBlocking {
        val offer = recordOfferAndAwait()

        assertEquals(UndoOfferUi(id = offer.id, summary = SUMMARY), offer)
        assertEquals(offer, source.pendingRecovery())
    }

    @Test
    fun successful_undo_posts_no_failure_notice() = runBlocking {
        val offer = recordOfferAndAwait()

        source.undo(offer.id)

        assertNull("撤销成功不应有提示", AppNoticeBus.controller.current.value)
    }

    @Test
    fun failed_undo_posts_danger_notice() = runBlocking {
        source.undo(missingId)

        val notice = AppNoticeBus.controller.current.value
        assertEquals(AppNoticeTone.DANGER, notice?.tone)
        assertEquals("undo-failed-$missingId", notice?.id)
        assertEquals(R.string.notice_undo_failed, (notice?.text as? AppNoticeText.Resource)?.resId)
    }

    @Test
    fun failed_undo_from_non_empty_merged_folder_posts_specific_notice() = runBlocking {
        var parentId = 0L
        repository.perform(summary = SUMMARY, action = "merge_folder") {
            parentId = database.importedFolderDao().insert(
                ImportedFolderEntity(name = "A", sourcePath = "A", importedAt = 1L),
            )
            noteInserted(UndoTable.IMPORTED_FOLDERS, parentId)
        }
        val logId = requireNotNull(repository.pendingRecovery()).id
        database.mediaItemDao().insertAll(
            listOf(
                MediaItemEntity(
                    folderId = parentId,
                    uri = "content://test/new",
                    title = "合并后新增",
                    fileName = "合并后新增.mp4",
                    mediaType = MediaType.VIDEO,
                    durationMs = 60_000L,
                    sizeBytes = 1_024L,
                    relativePath = "合并后新增.mp4",
                    parentPath = "",
                    addedAt = 100L,
                ),
            ),
        )

        source.undo(logId)

        val notice = AppNoticeBus.controller.current.value
        assertEquals(AppNoticeTone.DANGER, notice?.tone)
        assertEquals("undo-failed-$logId", notice?.id)
        assertEquals(
            R.string.notice_undo_failed_folder_not_empty,
            (notice?.text as? AppNoticeText.Resource)?.resId,
        )
    }

    @Test
    fun failed_undo_from_tag_name_conflict_posts_specific_notice() = runBlocking {
        val tagId = database.tagDao().insertTag(TagEntity(name = "动作", createdAt = 1L))
        repository.perform(summary = SUMMARY, action = MediaTagRepository.ACTION_DELETE_TAG) {
            captureDeleted(UndoTable.TAGS, "id = ?", listOf(tagId))
            database.tagDao().deleteTag(tagId)
        }
        repository.registerUndoPrecondition(MediaTagRepository.ACTION_DELETE_TAG) {
            MediaTagRepository.FAILURE_REASON_TAG_NAME_TAKEN
        }
        val logId = requireNotNull(repository.pendingRecovery()).id

        source.undo(logId)

        val notice = AppNoticeBus.controller.current.value
        assertEquals(AppNoticeTone.DANGER, notice?.tone)
        assertEquals("undo-failed-$logId", notice?.id)
        assertEquals(
            R.string.notice_undo_failed_tag_name_taken,
            (notice?.text as? AppNoticeText.Resource)?.resId,
        )
    }

    @Test
    fun partial_restore_posts_retry_notice_and_retry_only_reruns_partial_snapshot() = runBlocking {
        var restoreCalls = 0
        var failRestore = true
        repository.registerPartialSnapshotRestorer(UndoSnapshotKind.IMPORTED_FOLDER_ASSOCIATIONS) { _ ->
            restoreCalls += 1
            if (failRestore) UndoRepository.FAILURE_REASON_FOLDER_ASSOCIATIONS_INCOMPLETE else null
        }
        val awaited = async(start = CoroutineStart.UNDISPATCHED) {
            source.offers.first { it.summary == SUMMARY }
        }
        repository.perform(summary = SUMMARY, action = "delete_folder") {
            captureSnapshot(UndoSnapshotKind.IMPORTED_FOLDER_ASSOCIATIONS, "payload")
        }
        val offer = awaited.await()

        source.undo(offer.id)

        val notice = AppNoticeBus.controller.current.value
        assertEquals("undo-partial-${offer.id}", notice?.id)
        assertEquals(
            R.string.notice_folder_restore_partial,
            (notice?.text as? AppNoticeText.Resource)?.resId,
        )
        assertEquals(RETRY_LABEL, notice?.action?.label)
        assertEquals("部分恢复只执行一次部分快照恢复器", 1, restoreCalls)
        assertEquals("部分恢复不得标记 restored", false, database.undoLogDao().getById(offer.id)?.restored)

        failRestore = false
        notice?.action?.onAction?.invoke()
        withTimeout(5_000L) {
            while (database.undoLogDao().getById(offer.id)?.restored != true) {
                delay(10)
            }
        }
        assertEquals("重试只重跑部分快照，不重跑普通快照", 2, restoreCalls)
    }

    @Test
    fun failed_undo_from_folder_path_conflict_posts_specific_notice() = runBlocking {
        val tagId = database.tagDao().insertTag(TagEntity(name = "待撤销", createdAt = 1L))
        repository.registerUndoPrecondition(MediaRepository.ACTION_DELETE_FOLDER) {
            MediaRepository.FAILURE_REASON_IMPORTED_FOLDER_PATH_TAKEN
        }
        repository.perform(summary = SUMMARY, action = MediaRepository.ACTION_DELETE_FOLDER) {
            captureDeleted(UndoTable.TAGS, "id = ?", listOf(tagId))
        }
        val logId = requireNotNull(repository.pendingRecovery()).id

        source.undo(logId)

        val notice = AppNoticeBus.controller.current.value
        assertEquals(AppNoticeTone.DANGER, notice?.tone)
        assertEquals("undo-failed-$logId", notice?.id)
        assertEquals(
            R.string.notice_undo_failed_folder_path_taken,
            (notice?.text as? AppNoticeText.Resource)?.resId,
        )
    }

    @Test
    fun pending_recovery_returns_null_and_logs_warning_when_database_throws_non_sqlite_exception() = runBlocking {
        val warnings = mutableListOf<Pair<String, Throwable?>>()
        installWarningRecorder(warnings)
        try {
            database.close()

            val offer = source.pendingRecovery()

            assertNull(offer)
            assertEquals(1, warnings.size)
            val error = warnings.single().second
            assertTrue(error is IllegalStateException && error !is SQLiteException)
        } finally {
            AppLog.installWriterForTest(null)
        }
    }

    @Test
    fun pending_recoveries_map_multiple_records_newest_first_and_respect_limit() = runBlocking {
        val firstTagId = database.tagDao().insertTag(TagEntity(name = "标签甲", createdAt = 1L))
        val secondTagId = database.tagDao().insertTag(TagEntity(name = "标签乙", createdAt = 2L))
        repository.perform(summary = "已移除 甲", action = "test") {
            captureDeleted(UndoTable.TAGS, "id = ?", listOf(firstTagId))
        }
        repository.perform(summary = "已移除 乙", action = "test") {
            captureDeleted(UndoTable.TAGS, "id = ?", listOf(secondTagId))
        }

        val all = source.pendingRecoveries(limit = 3)
        val limited = source.pendingRecoveries(limit = 1)

        assertEquals(listOf("已移除 乙", "已移除 甲"), all.map { it.summary })
        assertEquals(listOf("已移除 乙"), limited.map { it.summary })
        assertEquals(all.first(), source.pendingRecovery())
    }

    @Test
    fun pending_recoveries_return_empty_and_log_warning_when_database_throws_non_sqlite_exception() = runBlocking {
        val warnings = mutableListOf<Pair<String, Throwable?>>()
        installWarningRecorder(warnings)
        try {
            database.close()

            val offers = source.pendingRecoveries(limit = 3)

            assertTrue(offers.isEmpty())
            assertEquals(1, warnings.size)
            val error = warnings.single().second
            assertTrue(error is IllegalStateException && error !is SQLiteException)
        } finally {
            AppLog.installWriterForTest(null)
        }
    }

    @Test
    fun offers_flow_logs_warning_and_completes_when_upstream_throws() = runBlocking {
        val warnings = mutableListOf<Pair<String, Throwable?>>()
        installWarningRecorder(warnings)
        try {
            val failingOffers = flow<RepositoryUndoOffer> {
                throw IllegalStateException("offers 上游异常")
            }

            val collected = mapUndoOffers(failingOffers).toList()

            assertTrue(collected.isEmpty())
            assertEquals(1, warnings.size)
            assertTrue(warnings.single().second is IllegalStateException)
        } finally {
            AppLog.installWriterForTest(null)
        }
    }

    private fun installWarningRecorder(warnings: MutableList<Pair<String, Throwable?>>) {
        AppLog.installWriterForTest(
            AppLogWriter { level, _, message, throwable ->
                if (level == AppLogLevel.WARN) warnings += message to throwable
            },
        )
    }

    /** 先订阅再记录：捕获一条真实存在的标签行，确保 perform 写入撤销日志并发出提示。 */
    private suspend fun recordOfferAndAwait(): UndoOfferUi = coroutineScope {
        val tagId = database.tagDao().insertTag(TagEntity(name = "待撤销标签", createdAt = 1L))
        val awaited = async(start = CoroutineStart.UNDISPATCHED) { source.offers.first { it.summary == SUMMARY } }
        repository.perform(summary = SUMMARY, action = "test") {
            captureDeleted(UndoTable.TAGS, "id = ?", listOf(tagId))
        }
        awaited.await()
    }

    private companion object {
        const val SUMMARY = "已移除 1 项"
        const val RETRY_LABEL = "重试关联"
        const val missingId = 9_999L
    }
}
