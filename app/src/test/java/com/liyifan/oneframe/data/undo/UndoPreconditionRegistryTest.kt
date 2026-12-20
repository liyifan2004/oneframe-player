/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、ApplicationProvider）、Room.inMemoryDatabaseBuilder、kotlinx.coroutines（CancellationException、runBlocking）、util（AppLog、AppLogLevel、AppLogWriter）、主源码 data（MediaLibraryDatabase、TagEntity）与 data.undo（UndoRepository、UndoPrecondition、UndoOperation、UndoPayload、UndoResult、UndoTable）
[OUTPUT]: 导出 UndoPreconditionRegistryTest（注册校验通过时正常恢复且收到解码载荷、返回原因码拒绝时整体回滚并返回 Failed 且可重复拒绝、同名 action 覆盖旧校验、校验抛异常按通用原因码拒绝并记录 AppLog、校验取消异常传播、未注册 action 不受影响、已恢复记录重复 undo 幂等且不重复校验，6 个用例）
[POS]: test/data/undo 的撤销前校验注册点 Robolectric 内存 Room 单测。锁定 registerUndoPrecondition 的通过/拒绝/异常/取消/未注册/幂等语义与整体回滚不标记 restored。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data.undo

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.data.MediaLibraryDatabase
import com.liyifan.oneframe.data.TagEntity
import com.liyifan.oneframe.util.AppLog
import com.liyifan.oneframe.util.AppLogLevel
import com.liyifan.oneframe.util.AppLogWriter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class UndoPreconditionRegistryTest {
    private lateinit var database: MediaLibraryDatabase
    private lateinit var repository: UndoRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MediaLibraryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = UndoRepository(database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun registered_precondition_passes_and_undo_restores_row() = runBlocking {
        var observedPayload: UndoPayload? = null
        repository.registerUndoPrecondition(ACTION) { payload ->
            observedPayload = payload
            null
        }
        val deleted = recordTagDeletion(ACTION)

        assertEquals(UndoResult.Restored, repository.undo(deleted.logId))

        val payload = requireNotNull(observedPayload)
        assertTrue(payload.operations.any { operation -> operation.table == UndoTable.TAGS && operation.operation == UndoOperation.DELETE })
        assertEquals(deleted.tag, database.tagDao().getById(deleted.tag.id))
        assertEquals(true, database.undoLogDao().getById(deleted.logId)?.restored)
    }

    @Test
    fun rejected_precondition_rolls_back_and_returns_failed_reason_until_overridden() = runBlocking {
        val deleted = recordTagDeletion(ACTION)
        repository.registerUndoPrecondition(ACTION) { REJECTION_REASON }

        val first = repository.undo(deleted.logId)

        assertEquals(UndoResult.Failed(REJECTION_REASON), first)
        assertNull(database.tagDao().getById(deleted.tag.id))
        assertEquals(false, database.undoLogDao().getById(deleted.logId)?.restored)
        assertEquals(deleted.logId, repository.pendingRecovery()?.id)

        val retried = repository.undo(deleted.logId)

        assertEquals("重复 undo 仍返回同一拒绝原因", UndoResult.Failed(REJECTION_REASON), retried)
        assertNull(database.tagDao().getById(deleted.tag.id))
        assertEquals(false, database.undoLogDao().getById(deleted.logId)?.restored)

        repository.registerUndoPrecondition(ACTION) { null }

        assertEquals("同名 action 覆盖旧校验后可恢复", UndoResult.Restored, repository.undo(deleted.logId))
        assertEquals(deleted.tag, database.tagDao().getById(deleted.tag.id))
        assertEquals(true, database.undoLogDao().getById(deleted.logId)?.restored)
    }

    @Test
    fun precondition_exception_is_rejected_with_generic_reason_and_logged() = runBlocking {
        val deleted = recordTagDeletion(ACTION)
        repository.registerUndoPrecondition(ACTION) { error("precondition boom") }
        val failures = mutableListOf<Throwable?>()
        AppLog.installWriterForTest(
            AppLogWriter { level, _, message, throwable ->
                if (level == AppLogLevel.WARN && message.contains("撤销前校验异常")) failures += throwable
            },
        )
        val result = try {
            repository.undo(deleted.logId)
        } finally {
            AppLog.installWriterForTest(null)
        }

        assertEquals(UndoResult.Failed(UndoRepository.FAILURE_REASON_PRECONDITION_ERROR), result)
        assertNull(database.tagDao().getById(deleted.tag.id))
        assertEquals(false, database.undoLogDao().getById(deleted.logId)?.restored)
        assertTrue(failures.any { throwable -> throwable is IllegalStateException })
    }

    @Test
    fun precondition_cancellation_propagates_without_marking_restored() = runBlocking {
        val deleted = recordTagDeletion(ACTION)
        repository.registerUndoPrecondition(ACTION) { throw CancellationException("cancelled") }

        val outcome = runCatching { repository.undo(deleted.logId) }

        assertTrue(outcome.exceptionOrNull() is CancellationException)
        assertNull(database.tagDao().getById(deleted.tag.id))
        assertEquals(false, database.undoLogDao().getById(deleted.logId)?.restored)
    }

    @Test
    fun unregistered_action_is_unaffected_by_other_registrations() = runBlocking {
        var calledWith = -1
        repository.registerUndoPrecondition("other_action") { payload ->
            calledWith = payload.operations.size
            REJECTION_REASON
        }
        val deleted = recordTagDeletion(ACTION)

        assertEquals(UndoResult.Restored, repository.undo(deleted.logId))

        assertEquals(-1, calledWith)
        assertEquals(deleted.tag, database.tagDao().getById(deleted.tag.id))
    }

    @Test
    fun restored_log_repeat_undo_is_idempotent_and_skips_precondition() = runBlocking {
        var verifyCount = 0
        repository.registerUndoPrecondition(ACTION) {
            verifyCount += 1
            null
        }
        val deleted = recordTagDeletion(ACTION)

        assertEquals(UndoResult.Restored, repository.undo(deleted.logId))
        assertEquals(UndoResult.AlreadyRestored, repository.undo(deleted.logId))

        assertNotNull(database.tagDao().getById(deleted.tag.id))
        assertEquals(1, verifyCount)
    }

    private suspend fun recordTagDeletion(action: String): DeletionFixture {
        val name = "待撤销标签"
        val tagId = database.tagDao().insertTag(TagEntity(name = name, createdAt = 1L))
        val tag = TagEntity(id = tagId, name = name, createdAt = 1L)
        repository.perform(summary = "已删除标签", action = action) {
            captureDeleted(UndoTable.TAGS, "id = ?", listOf(tagId))
            assertEquals(1, database.tagDao().deleteTag(tagId))
        }
        assertNull(database.tagDao().getById(tagId))
        val logId = requireNotNull(repository.pendingRecovery()).id
        return DeletionFixture(tag = tag, logId = logId)
    }

    private data class DeletionFixture(
        val tag: TagEntity,
        val logId: Long,
    )

    private companion object {
        const val ACTION = "delete_tag"
        const val REJECTION_REASON = "tag_name_taken"
    }
}
