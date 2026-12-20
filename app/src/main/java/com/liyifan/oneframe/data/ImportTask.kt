/*
[INPUT]: 依赖 kotlinx.coroutines（CancellationException、CoroutineScope、launch 与 Flow/StateFlow）、util.AppLog；依赖 domain.PlannedImportFolder、ImportSummary
[OUTPUT]: 导出 ImportTaskState（Idle / Running(completedFolders, totalFolders) / Succeeded(summary, sourcePaths) / Failed(detail) / Cancelled）、ImportCancellationSignal（取消标记与 throwIfCancelled）、ImportProgressCallback 与 ImportTaskTracker（状态机：tryStart/succeed/fail/cancelled/requestCancel/updateProgress/consume，防重复启动并保留终态供消费）与 ImportTaskRunner（在应用级作用域执行导入并写入进度与终态，按取消信号区分用户取消与作用域取消，异常写入 Failed 的同时记录 AppLog）
[POS]: data 层的后台导入任务状态与执行边界。MediaRepository 持有唯一实例并向 ImportViewModel 暴露状态；导入在应用级 externalScope 运行，离开页面不会取消，终态留在内存供下次进入的导入页读取；进度为已完成文件夹数 / 总文件夹数，用户取消经取消信号在事务内抛出 CancellationException 触发整体回滚并写入 Cancelled 终态。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import com.liyifan.oneframe.domain.ImportSummary
import com.liyifan.oneframe.domain.PlannedImportFolder
import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

sealed interface ImportTaskState {
    data object Idle : ImportTaskState

    /** 导入进行中：已完成文件夹数与待处理文件夹总数（不含空文件夹）。 */
    data class Running(
        val completedFolders: Int = 0,
        val totalFolders: Int = 0,
    ) : ImportTaskState

    data class Succeeded(
        val summary: ImportSummary,
        val sourcePaths: Set<String>,
    ) : ImportTaskState

    data class Failed(val detail: String?) : ImportTaskState

    /** 用户主动取消导入，事务已整体回滚。 */
    data object Cancelled : ImportTaskState
}

/** 导入取消令牌：导入事务在文件夹与条目边界检查并在取消时抛出 CancellationException 实现整体回滚。 */
class ImportCancellationSignal {
    private val cancelled = AtomicBoolean(false)

    val isCancelled: Boolean
        get() = cancelled.get()

    fun cancel() {
        cancelled.set(true)
    }

    fun throwIfCancelled() {
        if (cancelled.get()) throw CancellationException("import cancelled by user")
    }
}

typealias ImportProgressCallback = (completedFolders: Int, totalFolders: Int) -> Unit

class ImportTaskTracker {
    private val lock = Any()
    private val _state = MutableStateFlow<ImportTaskState>(ImportTaskState.Idle)
    val state: StateFlow<ImportTaskState> = _state.asStateFlow()
    private var activeSignal: ImportCancellationSignal = ImportCancellationSignal()

    /** 当前任务的取消令牌；仅在 Running 期间有效。 */
    val cancellationSignal: ImportCancellationSignal
        get() = synchronized(lock) { activeSignal }

    /** 仅当当前为空闲且无待消费终态时把状态原子切到 Running 并返回 true。 */
    fun tryStart(): Boolean = synchronized(lock) {
        if (_state.value !is ImportTaskState.Idle) return false
        activeSignal = ImportCancellationSignal()
        _state.value = ImportTaskState.Running()
        true
    }

    /** 仅在 Running 期间写入已完成文件夹进度；已完成数量夹取在 [0, totalFolders]。 */
    fun updateProgress(completedFolders: Int, totalFolders: Int) = synchronized(lock) {
        if (_state.value !is ImportTaskState.Running) return
        val safeTotal = totalFolders.coerceAtLeast(0)
        _state.value = ImportTaskState.Running(
            completedFolders = completedFolders.coerceIn(0, safeTotal),
            totalFolders = safeTotal,
        )
    }

    /** 仅在 Running 期间标记取消信号并返回 true；空闲或终态返回 false。 */
    fun requestCancel(): Boolean = synchronized(lock) {
        if (_state.value !is ImportTaskState.Running) return false
        activeSignal.cancel()
        true
    }

    fun succeed(summary: ImportSummary, sourcePaths: Set<String>) = synchronized(lock) {
        _state.value = ImportTaskState.Succeeded(summary = summary, sourcePaths = sourcePaths)
    }

    fun fail(detail: String?) = synchronized(lock) {
        _state.value = ImportTaskState.Failed(detail = detail)
    }

    fun cancelled() = synchronized(lock) {
        _state.value = ImportTaskState.Cancelled
    }

    /** 仅当当前状态仍等于 expected 时清回 Idle，避免并发消费覆盖新任务。 */
    fun consume(expected: ImportTaskState): Boolean = synchronized(lock) {
        if (_state.value != expected) return false
        _state.value = ImportTaskState.Idle
        true
    }
}

class ImportTaskRunner(
    private val scope: CoroutineScope,
    private val tracker: ImportTaskTracker,
    private val execute: suspend (
        plans: List<PlannedImportFolder>,
        cancellation: ImportCancellationSignal,
        onProgress: ImportProgressCallback,
    ) -> ImportSummary,
) {
    /** 忽略取消信号与进度的单参执行入口，兼容只关心终态的执行器。 */
    constructor(
        scope: CoroutineScope,
        tracker: ImportTaskTracker,
        execute: suspend (List<PlannedImportFolder>) -> ImportSummary,
    ) : this(
        scope = scope,
        tracker = tracker,
        execute = { plans, _, _ -> execute(plans) },
    )

    val state: StateFlow<ImportTaskState> = tracker.state

    /**
     * 在注入的 scope（应用级）启动批量导入；空计划或已有导入进行中返回 false。
     * 导入异常写入 Failed；用户取消写入 Cancelled；协程取消继续向上抛出。
     */
    fun start(plans: List<PlannedImportFolder>): Boolean {
        if (plans.isEmpty() || !tracker.tryStart()) return false
        val sourcePaths = plans.map { it.sourcePath }.toSet()
        val cancellation = tracker.cancellationSignal
        val totalFolders = plans.count { it.items.isNotEmpty() }
        tracker.updateProgress(completedFolders = 0, totalFolders = totalFolders)
        scope.launch {
            try {
                val summary = execute(plans, cancellation) { completed, total ->
                    tracker.updateProgress(completed, total)
                }
                tracker.succeed(summary = summary, sourcePaths = sourcePaths)
            } catch (cancelled: CancellationException) {
                if (cancellation.isCancelled) {
                    tracker.cancelled()
                } else {
                    tracker.fail(detail = null)
                }
                throw cancelled
            } catch (error: Exception) {
                AppLog.e(
                    TAG,
                    "后台导入失败 sources=${sourcePaths.joinToString(",")}",
                    error,
                )
                tracker.fail(detail = error.message)
            }
        }
        return true
    }

    /** 请求取消当前运行中的导入任务。 */
    fun cancel(): Boolean = tracker.requestCancel()

    fun consume(expected: ImportTaskState): Boolean = tracker.consume(expected)

    private companion object {
        const val TAG = "ImportTaskRunner"
    }
}
