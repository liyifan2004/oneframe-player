/*
[INPUT]: 依赖 JUnit 4、kotlinx-coroutines-test 与 kotlinx.coroutines（CompletableDeferred/CancellationException/Job/SupervisorJob/launch）；依赖主源码 data.ImportTaskState/ImportCancellationSignal/ImportTaskTracker/ImportTaskRunner/MediaImportDelegate/MediaResumeLedger/MediaRepository 与 testing 的 FakeImportedFolderDao/FakeMediaItemDao
[OUTPUT]: 导出 ImportTaskTest（任务状态机防重复/进度更新/取消信号/终态消费、并发 tryStart 仅单一成功、空计划拒绝且不进入 Running、应用级作用域存活、取消与失败时事务整体回滚、后台导入进度/取消/状态流转）
[POS]: data 层导入任务与事务语义的 JVM 单元测试，锁定离开页面不取消、进度上报、取消令牌在事务内触发整体回滚与结果保留供消费的行为。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import com.liyifan.oneframe.domain.ImportSummary
import com.liyifan.oneframe.domain.MediaCandidate
import com.liyifan.oneframe.domain.MediaType
import com.liyifan.oneframe.domain.PlannedImportFolder
import com.liyifan.oneframe.domain.PlannedImportItem
import com.liyifan.oneframe.testing.FakeImportedFolderDao
import com.liyifan.oneframe.testing.FakeMediaItemDao
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class ImportTaskTest {
    private val summary = ImportSummary(
        foldersImported = 1,
        foldersReused = 0,
        filesImported = 2,
        filesSkipped = 0,
    )

    private fun plan(sourcePath: String, uri: String): PlannedImportFolder = PlannedImportFolder(
        sourcePath = sourcePath,
        name = sourcePath.substringAfterLast('/'),
        items = listOf(
            PlannedImportItem(
                candidate = MediaCandidate(
                    uri = uri,
                    fileName = "ep.mp4",
                    title = "ep",
                    directoryPath = sourcePath,
                    mediaType = MediaType.VIDEO,
                    durationMs = 1_000L,
                    sizeBytes = 1_000L,
                    dateModifiedMs = 0L,
                ),
                relativePath = "ep.mp4",
                parentPath = "",
                fileName = "ep.mp4",
            ),
        ),
    )

    @Test
    fun tracker_rejects_duplicate_start_and_consumes_terminal_only() {
        val tracker = ImportTaskTracker()
        assertEquals(ImportTaskState.Idle, tracker.state.value)
        assertTrue(tracker.tryStart())
        assertEquals(ImportTaskState.Running(), tracker.state.value)
        assertFalse(tracker.tryStart())

        tracker.succeed(summary = summary, sourcePaths = setOf("Movies"))
        val succeeded = tracker.state.value as ImportTaskState.Succeeded
        assertEquals(summary, succeeded.summary)
        assertEquals(setOf("Movies"), succeeded.sourcePaths)
        assertFalse(tracker.consume(ImportTaskState.Running()))
        assertTrue(tracker.consume(succeeded))
        assertEquals(ImportTaskState.Idle, tracker.state.value)
        assertFalse(tracker.consume(succeeded))

        assertTrue(tracker.tryStart())
        tracker.fail(detail = "boom")
        val failed = tracker.state.value as ImportTaskState.Failed
        assertEquals("boom", failed.detail)
        assertFalse(tracker.tryStart())
        assertTrue(tracker.consume(failed))
        assertTrue(tracker.tryStart())
    }

    @Test
    fun runner_completes_in_application_scope_after_caller_is_cancelled() = runTest {
        val gate = CompletableDeferred<Unit>()
        val appScope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val tracker = ImportTaskTracker()
        val runner = ImportTaskRunner(appScope, tracker) {
            gate.await()
            summary
        }
        val callerScope = CoroutineScope(StandardTestDispatcher(testScheduler) + Job())
        assertTrue(runner.start(listOf(plan("Movies", "content://media/1"))))
        assertFalse(runner.start(listOf(plan("Music", "content://media/2"))))
        callerScope.coroutineContext[Job]?.cancel()
        gate.complete(Unit)
        advanceUntilIdle()

        val state = tracker.state.value as ImportTaskState.Succeeded
        assertEquals(summary, state.summary)
        assertEquals(setOf("Movies"), state.sourcePaths)
    }

    @Test
    fun runner_reports_failure_detail_when_execution_throws() = runTest {
        val appScope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val tracker = ImportTaskTracker()
        val runner = ImportTaskRunner(appScope, tracker) { throw IllegalStateException("disk full") }

        assertTrue(runner.start(listOf(plan("Movies", "content://media/1"))))
        advanceUntilIdle()

        val failed = tracker.state.value as ImportTaskState.Failed
        assertEquals("disk full", failed.detail)
        assertFalse(runner.start(emptyList()))
    }

    @Test
    fun runner_marks_failed_when_application_scope_is_cancelled() = runTest {
        val gate = CompletableDeferred<Unit>()
        val appScope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val tracker = ImportTaskTracker()
        val runner = ImportTaskRunner(appScope, tracker) {
            gate.await()
            summary
        }

        assertTrue(runner.start(listOf(plan("Movies", "content://media/1"))))
        runCurrent()
        appScope.coroutineContext[Job]?.cancel()
        advanceUntilIdle()

        val failed = tracker.state.value as ImportTaskState.Failed
        assertNull(failed.detail)
    }

    @Test
    fun import_folders_rolls_back_all_writes_when_later_folder_fails() = runTest {
        val mediaDao = FakeMediaItemDao()
        val folderDao = FakeImportedFolderDao(mediaDao = mediaDao)
        val repository = MediaRepository(folderDao, mediaDao, backgroundScope)
        val plans = listOf(
            plan("Movies", "content://media/1"),
            plan("Music", "content://media/2"),
        )
        mediaDao.insertAllFailureUri = "content://media/2"

        val failure = runCatching { repository.importFolders(plans, nowMs = 1L) }.exceptionOrNull()

        assertTrue(failure is IllegalStateException)
        assertTrue(folderDao.currentFolders().isEmpty())
        assertTrue(mediaDao.currentItems().isEmpty())
    }

    @Test
    fun import_folders_rolls_back_and_rethrows_when_cancelled_mid_write() = runTest {
        val mediaDao = FakeMediaItemDao()
        val folderDao = FakeImportedFolderDao(mediaDao = mediaDao)
        val importScope = CoroutineScope(StandardTestDispatcher(testScheduler))
        val repository = MediaRepository(folderDao, mediaDao, importScope)
        val gate = CompletableDeferred<Unit>()
        mediaDao.beforeInsertAll = { gate.await() }

        var cancelled = false
        val job = launch {
            try {
                repository.importFolders(listOf(plan("Movies", "content://media/1")), nowMs = 1L)
            } catch (_: CancellationException) {
                cancelled = true
                throw CancellationException()
            }
        }
        runCurrent()
        job.cancelAndJoin()

        assertTrue(cancelled)
        assertTrue(folderDao.currentFolders().isEmpty())
        assertTrue(mediaDao.currentItems().isEmpty())
    }

    @Test
    fun background_import_exposes_running_then_terminal_state_and_blocks_duplicates() = runTest {
        val mediaDao = FakeMediaItemDao()
        val folderDao = FakeImportedFolderDao(mediaDao = mediaDao)
        val importScope = CoroutineScope(StandardTestDispatcher(testScheduler))
        val repository = MediaRepository(folderDao, mediaDao, importScope)
        val gate = CompletableDeferred<Unit>()
        mediaDao.beforeInsertAll = { gate.await() }
        val plans = listOf(plan("Movies", "content://media/1"))

        assertTrue(repository.startImportFolders(plans))
        assertEquals(ImportTaskState.Running(completedFolders = 0, totalFolders = 1), repository.importTaskState.value)
        assertFalse(repository.startImportFolders(plans))
        gate.complete(Unit)
        advanceUntilIdle()

        val state = repository.importTaskState.value as ImportTaskState.Succeeded
        assertEquals(setOf("Movies"), state.sourcePaths)
        assertEquals(1, state.summary.foldersImported)
        assertEquals(1, state.summary.filesImported)
        assertEquals(1, folderDao.currentFolders().size)
        assertEquals(1, mediaDao.currentItems().size)
        assertTrue(repository.consumeImportTaskState(state))
        assertEquals(ImportTaskState.Idle, repository.importTaskState.value)
        importScope.coroutineContext[Job]?.cancel()
    }

    @Test
    fun background_import_failure_keeps_state_and_rolls_back() = runTest {
        val mediaDao = FakeMediaItemDao()
        val folderDao = FakeImportedFolderDao(mediaDao = mediaDao)
        val importScope = CoroutineScope(StandardTestDispatcher(testScheduler))
        val repository = MediaRepository(folderDao, mediaDao, importScope)
        mediaDao.insertAllFailureUri = "content://media/1"

        assertTrue(repository.startImportFolders(listOf(plan("Movies", "content://media/1"))))
        advanceUntilIdle()

        val failed = repository.importTaskState.value as ImportTaskState.Failed
        assertEquals("insertAll failed", failed.detail)
        assertTrue(folderDao.currentFolders().isEmpty())
        assertTrue(mediaDao.currentItems().isEmpty())
        importScope.coroutineContext[Job]?.cancel()
    }

    @Test
    fun tracker_updates_progress_and_cancel_signal_only_while_running() {
        val tracker = ImportTaskTracker()
        assertFalse(tracker.requestCancel())
        assertTrue(tracker.tryStart())
        assertEquals(ImportTaskState.Running(0, 0), tracker.state.value)
        tracker.updateProgress(completedFolders = 1, totalFolders = 3)
        assertEquals(ImportTaskState.Running(1, 3), tracker.state.value)
        tracker.updateProgress(completedFolders = 9, totalFolders = 3)
        assertEquals(ImportTaskState.Running(3, 3), tracker.state.value)
        tracker.updateProgress(completedFolders = -1, totalFolders = 3)
        assertEquals(ImportTaskState.Running(0, 3), tracker.state.value)
        assertFalse(tracker.cancellationSignal.isCancelled)
        assertTrue(tracker.requestCancel())
        assertTrue(tracker.cancellationSignal.isCancelled)
        tracker.cancelled()
        assertEquals(ImportTaskState.Cancelled, tracker.state.value)
        assertFalse(tracker.requestCancel())
        tracker.updateProgress(completedFolders = 2, totalFolders = 3)
        assertEquals(ImportTaskState.Cancelled, tracker.state.value)
        assertTrue(tracker.consume(ImportTaskState.Cancelled))
        assertEquals(ImportTaskState.Idle, tracker.state.value)
    }

    @Test
    fun runner_reports_folder_progress_and_cancels_with_full_rollback() = runTest {
        val mediaDao = FakeMediaItemDao()
        val folderDao = FakeImportedFolderDao(mediaDao = mediaDao)
        val ledger = MediaResumeLedger(folderDao, mediaDao, null, null)
        val importScope = CoroutineScope(StandardTestDispatcher(testScheduler))
        val delegate = MediaImportDelegate(folderDao, mediaDao, ledger, importScope)
        val gate = CompletableDeferred<Unit>()
        mediaDao.beforeInsertAll = { gate.await() }
        val plans = listOf(
            plan("Movies", "content://media/1"),
            plan("Music", "content://media/2"),
        )

        assertTrue(delegate.start(plans))
        runCurrent()
        assertEquals(ImportTaskState.Running(completedFolders = 0, totalFolders = 2), delegate.state.value)
        assertTrue(delegate.cancel())
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(ImportTaskState.Cancelled, delegate.state.value)
        assertTrue(folderDao.currentFolders().isEmpty())
        assertTrue(mediaDao.currentItems().isEmpty())
        assertTrue(delegate.consume(ImportTaskState.Cancelled))
        assertEquals(ImportTaskState.Idle, delegate.state.value)
        importScope.coroutineContext[Job]?.cancel()
    }

    @Test
    fun delegate_import_folders_reports_progress_and_token_cancel_rolls_back() = runTest {
        val mediaDao = FakeMediaItemDao()
        val folderDao = FakeImportedFolderDao(mediaDao = mediaDao)
        val ledger = MediaResumeLedger(folderDao, mediaDao, null, null)
        val delegate = MediaImportDelegate(folderDao, mediaDao, ledger, backgroundScope)
        val plans = listOf(
            plan("Movies", "content://media/1"),
            plan("Music", "content://media/2"),
        )
        val progress = mutableListOf<Pair<Int, Int>>()

        val summary = delegate.importFolders(
            plans = plans,
            nowMs = 1L,
            onProgress = { completed, total -> progress += completed to total },
        )
        assertEquals(2, summary.foldersImported)
        assertEquals(listOf(0 to 2, 1 to 2, 2 to 2), progress)

        val signal = ImportCancellationSignal()
        val cancelProgress = mutableListOf<Pair<Int, Int>>()
        val failure = runCatching {
            delegate.importFolders(
                plans = listOf(plan("TV", "content://media/3"), plan("Docs", "content://media/4")),
                nowMs = 2L,
                cancellation = signal,
                onProgress = { completed, total ->
                    cancelProgress += completed to total
                    if (completed == 1) signal.cancel()
                },
            )
        }.exceptionOrNull()

        assertTrue(failure is CancellationException)
        assertEquals(listOf("Movies", "Music"), folderDao.currentFolders().map { it.sourcePath })
        assertEquals(2, mediaDao.currentItems().size)
        assertEquals(listOf(0 to 2, 1 to 2), cancelProgress)
    }

    @Test
    fun tracker_concurrent_try_start_allows_single_winner() {
        val tracker = ImportTaskTracker()
        val threads = 8
        val ready = CountDownLatch(threads)
        val start = CountDownLatch(1)
        val winners = AtomicInteger(0)
        val pool = Executors.newFixedThreadPool(threads)
        try {
            val futures = (0 until threads).map {
                pool.submit {
                    ready.countDown()
                    start.await()
                    if (tracker.tryStart()) winners.incrementAndGet()
                }
            }
            assertTrue(ready.await(5, TimeUnit.SECONDS))
            start.countDown()
            futures.forEach { future -> future.get(5, TimeUnit.SECONDS) }
        } finally {
            pool.shutdownNow()
        }
        assertEquals(1, winners.get())
        assertEquals(ImportTaskState.Running(), tracker.state.value)
    }

    @Test
    fun runner_rejects_empty_plans_without_entering_running() = runTest {
        val appScope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val tracker = ImportTaskTracker()
        var executed = 0
        val runner = ImportTaskRunner(appScope, tracker) {
            executed++
            summary
        }

        assertFalse(runner.start(emptyList()))
        assertEquals(ImportTaskState.Idle, tracker.state.value)
        advanceUntilIdle()
        assertEquals(0, executed)
    }
}
