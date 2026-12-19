/*
[INPUT]: 依赖 JUnit 4、kotlinx-coroutines-test、util.AppLog/AppLogLevel/AppLogWriter 与 data.ImportTaskRunner/ImportTaskTracker/ImportTaskState 及 domain.PlannedImportFolder
[OUTPUT]: 导出 AppLogTest（分级日志写入、DEBUG 开关抑制 d 而不抑制 w/e、failure 携带操作名与上下文、测试输出异常不反噬业务、导入任务失败写入 ERROR 日志并保留 Failed 状态）
[POS]: test/quality 的日志与失败传播单元测试。锁定统一日志门面的最小契约与后台导入失败可观测性；测试前开启 DEBUG 开关，使 d 级断言在 debug 与 release 变体一致。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.quality

import com.liyifan.oneframe.data.ImportTaskRunner
import com.liyifan.oneframe.data.ImportTaskState
import com.liyifan.oneframe.data.ImportTaskTracker
import com.liyifan.oneframe.domain.PlannedImportFolder
import com.liyifan.oneframe.util.AppLog
import com.liyifan.oneframe.util.AppLogLevel
import com.liyifan.oneframe.util.AppLogWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppLogTest {
    private data class LogEntry(
        val level: AppLogLevel,
        val tag: String,
        val message: String,
        val throwable: Throwable?,
    )

    private val entries = mutableListOf<LogEntry>()
    private var originalDebugEnabled = true

    @Before
    fun setUp() {
        originalDebugEnabled = AppLog.isDebugEnabled
        AppLog.isDebugEnabled = true
        entries.clear()
        AppLog.installWriterForTest(
            AppLogWriter { level, tag, message, throwable ->
                entries += LogEntry(level, tag, message, throwable)
            },
        )
    }

    @After
    fun tearDown() {
        AppLog.installWriterForTest(null)
        AppLog.isDebugEnabled = originalDebugEnabled
    }

    @Test
    fun levels_and_failure_helper_record_tag_message_and_throwable() {
        val error = IllegalStateException("disk full")
        AppLog.d("Demo", "debug message")
        AppLog.i("Demo", "info message")
        AppLog.w("Demo", "warn message", error)
        AppLog.e("Demo", "error message", error)
        AppLog.failure("Demo", "保存进度", error, "mediaId=42")

        assertEquals(5, entries.size)
        assertEquals(AppLogLevel.DEBUG, entries[0].level)
        assertEquals("Demo", entries[0].tag)
        assertEquals("debug message", entries[0].message)
        assertNull(entries[0].throwable)
        assertEquals(AppLogLevel.INFO, entries[1].level)
        assertEquals(AppLogLevel.WARN, entries[2].level)
        assertTrue(entries[2].throwable === error)
        assertEquals(AppLogLevel.ERROR, entries[3].level)
        assertTrue(entries[3].throwable === error)

        val failure = entries[4]
        assertEquals(AppLogLevel.WARN, failure.level)
        assertTrue(failure.message.contains("保存进度"))
        assertTrue(failure.message.contains("mediaId=42"))
        assertTrue(failure.throwable === error)
    }

    @Test
    fun debug_flag_suppresses_debug_but_keeps_warn_and_error() {
        AppLog.isDebugEnabled = false
        AppLog.d("Demo", "hidden")
        AppLog.w("Demo", "visible warn")
        AppLog.e("Demo", "visible error")
        AppLog.isDebugEnabled = true
        AppLog.d("Demo", "visible debug")

        assertEquals(3, entries.size)
        assertEquals("visible warn", entries[0].message)
        assertEquals("visible error", entries[1].message)
        assertEquals("visible debug", entries[2].message)
    }

    @Test
    fun throwing_writer_does_not_escape_to_caller() {
        AppLog.installWriterForTest(
            AppLogWriter { _, _, _, _ -> throw IllegalStateException("sink broken") },
        )
        AppLog.w("Demo", "still safe")
        AppLog.e("Demo", "also safe")
    }

    @Test
    fun import_task_failure_is_logged_and_state_keeps_detail() = runTest {
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val tracker = ImportTaskTracker()
        val runner = ImportTaskRunner(scope, tracker) {
            throw IllegalStateException("database closed")
        }
        val plan = PlannedImportFolder(
            sourcePath = "Movies",
            name = "Movies",
            items = emptyList(),
        )

        assertTrue(runner.start(listOf(plan)))
        advanceUntilIdle()

        val failed = tracker.state.value as ImportTaskState.Failed
        assertEquals("database closed", failed.detail)
        val entry = entries.single()
        assertEquals(AppLogLevel.ERROR, entry.level)
        assertEquals("ImportTaskRunner", entry.tag)
        assertTrue(entry.message.contains("Movies"))
        assertEquals("database closed", entry.throwable?.message)
    }
}
