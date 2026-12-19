/*
[INPUT]: 依赖 android.content.Context、android.os.SystemClock、androidx.work（CoroutineWorker、Constraints、NetworkType、PeriodicWorkRequestBuilder、OneTimeWorkRequestBuilder、ExistingPeriodicWorkPolicy、ExistingWorkPolicy、BackoffPolicy、WorkManager、WorkerParameters、ForegroundInfo、workDataOf）、util.AppLog 与同包 UpdateManager/BackgroundCheckOutcome/UpdateDownloadSessionStore/UpdateDownloadSessionState/UpdateDownloadFiles/UpdateResumeRules/UpdateDownloader/UpdateNotification（resolveUpdateNotification、downloadingNotificationSpec、updateNotificationProgressPercent、shouldReportForegroundProgress、createDownloadForegroundInfo）
[OUTPUT]: 导出 UpdateScheduler（schedulePeriodic、enqueueDownload(requireUnmetered, replaceActiveSession)、resolveDownloadWorkPolicy、enqueueResumeIfActive、cancelDownload、KEY_REQUIRE_UNMETERED、KEY_DOWNLOAD_PROGRESS_PERCENT）、UpdateCheckWorker 与 UpdateDownloadWorker（前台 dataSync 服务、getForegroundInfo、setForeground、节流刷新通知与 setProgressAsync、停止清理兜底续跑）
[POS]: update 包的后台调度与 Worker。Periodic 检查每 6 小时执行一次（首次延迟 15 分钟、联网约束、ExistingPeriodicWorkPolicy.UPDATE 使周期变更生效），前台由 onHostResumed 节流即时检查；UpdateCheckWorker 按 UpdateManager.backgroundCheck 返回的 BackgroundCheckOutcome 决定成功、仅临时网络失败 Result.retry 或永久失败 Result.failure，避免失败重试风暴；检查路径只探测版本并统一经 UpdateScheduler.enqueueDownload 排队下载，不内联下载；发现新版本且不计费网络不可用时默认以 UNMETERED 约束排队（手动移动网络下载传 requireUnmetered=false 使用 CONNECTED 约束）；唯一任务 update_pending_download 经 resolveDownloadWorkPolicy 在存在进行中下载会话时默认 ExistingWorkPolicy.KEEP（不替换正在跑的下载），仅用户明确动作传 replaceActiveSession=true 允许 REPLACE 且临时文件保留供新 Worker 续传；enqueueResumeIfActive 在会话仍进行中时 KEEP 幂等补入队；UpdateDownloadWorker 读取 requireUnmetered 后设置前台 ForegroundInfo（getForegroundInfo 与 setForeground，经 createDownloadForegroundInfo 在 API 29+ 声明 FOREGROUND_SERVICE_TYPE_DATA_SYNC），在 doWork 协程内采集 UpdateManager.state 按 shouldReportForegroundProgress 节流刷新前台通知与 setProgressAsync 上报进度；调用 UpdateManager.backgroundDownload(requireUnmetered)；仅对 RETRY 返回 Result.retry()（重试上限 3 次），SUCCESS 返回 Result.success()，FAILURE/永久错误直接 Result.failure() 不重试；doWork finally 检测 isStopped 时调用 UpdateManager.handleDownloadWorkerStopped 在会话仍进行中且非用户取消时补入队续传，不把停止当失败（CoroutineWorker.onStopped 为 final 不可覆写）；离线模式开启时不排队下载、取消未完成下载并让 Worker 直接成功返回，离线判定读取 UpdateManager 初始化缓存避免主线程同步解析偏好；检查/下载失败与重试记录 AppLog。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.update

import android.content.Context
import android.os.SystemClock
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.liyifan.oneframe.util.AppLog
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

object UpdateScheduler {
    private const val PERIODIC_CHECK_NAME = "update_periodic_check"
    private const val DOWNLOAD_NAME = "update_pending_download"
    private const val PERIODIC_CHECK_INTERVAL_HOURS = 6L
    private const val PERIODIC_CHECK_INITIAL_DELAY_MINUTES = 15L
    internal const val KEY_REQUIRE_UNMETERED = "require_unmetered"
    internal const val KEY_DOWNLOAD_PROGRESS_PERCENT = "download_progress_percent"

    fun schedulePeriodic(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(
            PERIODIC_CHECK_INTERVAL_HOURS,
            TimeUnit.HOURS,
        )
            .setConstraints(constraints)
            .setInitialDelay(PERIODIC_CHECK_INITIAL_DELAY_MINUTES, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            PERIODIC_CHECK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    /**
     * 入队唯一下载任务：存在进行中下载会话时默认 KEEP，避免自动路径替换正在跑的下载；
     * 仅用户明确动作（如切换为当前网络下载）传 replaceActiveSession = true 才允许 REPLACE，临时文件始终保留供续传。
     */
    fun enqueueDownload(
        context: Context,
        requireUnmetered: Boolean = true,
        replaceActiveSession: Boolean = false,
    ) {
        if (isOfflineModeEnabled(context)) return
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (requireUnmetered) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<UpdateDownloadWorker>()
            .setConstraints(constraints)
            .setInputData(workDataOf(KEY_REQUIRE_UNMETERED to requireUnmetered))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES)
            .build()
        val hasActiveSession = UpdateDownloadSessionStore(context).hasInProgressSession()
        val policy = resolveDownloadWorkPolicy(hasActiveSession, replaceActiveSession)
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            DOWNLOAD_NAME,
            policy,
            request,
        )
    }

    /** 入队策略纯规则：会话进行中默认 KEEP 不替换正在跑的下载；仅用户明确动作允许 REPLACE。 */
    internal fun resolveDownloadWorkPolicy(
        hasActiveSession: Boolean,
        replaceActiveSession: Boolean,
    ): ExistingWorkPolicy = if (hasActiveSession && !replaceActiveSession) {
        ExistingWorkPolicy.KEEP
    } else {
        ExistingWorkPolicy.REPLACE
    }

    /** 会话仍为「进行中」时以 KEEP 幂等补入队一次，用于 Worker 被系统停止后的兜底续跑。 */
    fun enqueueResumeIfActive(context: Context): Boolean {
        if (isOfflineModeEnabled(context)) return false
        val session = UpdateDownloadSessionStore(context).load() ?: return false
        if (session.state != UpdateDownloadSessionState.IN_PROGRESS) return false
        enqueueDownload(context, requireUnmetered = session.requireUnmetered)
        return true
    }

    fun cancelDownload(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(DOWNLOAD_NAME)
    }

    private fun isOfflineModeEnabled(context: Context): Boolean = UpdateManager.getInstance(context.applicationContext).isOfflineModeEnabled()
}

class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val manager = UpdateManager.getInstance(applicationContext)
        if (manager.isOfflineModeEnabled()) return Result.success()
        return when (manager.backgroundCheck()) {
            BackgroundCheckOutcome.SUCCESS -> Result.success()
            BackgroundCheckOutcome.RETRY -> {
                AppLog.w(TAG, "后台检查更新临时失败，安排重试 attempt=$runAttemptCount")
                Result.retry()
            }
            BackgroundCheckOutcome.FAILURE -> {
                AppLog.w(TAG, "后台检查更新永久失败，不重试 attempt=$runAttemptCount")
                Result.failure()
            }
        }
    }
}

private const val MAX_DOWNLOAD_RETRY_ATTEMPTS = 3
private const val TAG = "UpdateWorkers"

class UpdateDownloadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun getForegroundInfo(): ForegroundInfo = createForegroundInfo(foregroundSpec(UpdateManager.getInstance(applicationContext)))

    override suspend fun doWork(): Result = coroutineScope {
        val manager = UpdateManager.getInstance(applicationContext)
        if (manager.isOfflineModeEnabled()) return@coroutineScope Result.success()
        val requireUnmetered = inputData.getBoolean(UpdateScheduler.KEY_REQUIRE_UNMETERED, true)
        runCatching { setForeground(createForegroundInfo(foregroundSpec(manager))) }
            .onFailure { AppLog.w(TAG, "设置前台下载失败", it) }
        val progressJob = launch { updateForegroundProgress(manager) }
        try {
            when (manager.backgroundDownload(requireUnmetered = requireUnmetered)) {
                BackgroundCheckOutcome.SUCCESS -> Result.success()
                BackgroundCheckOutcome.FAILURE -> {
                    AppLog.w(TAG, "后台下载永久失败，不重试 attempt=$runAttemptCount")
                    Result.failure()
                }
                BackgroundCheckOutcome.RETRY -> if (runAttemptCount < MAX_DOWNLOAD_RETRY_ATTEMPTS) {
                    AppLog.w(TAG, "后台下载临时失败，安排重试 attempt=$runAttemptCount")
                    Result.retry()
                } else {
                    AppLog.e(TAG, "后台下载重试次数已用尽 attempt=$runAttemptCount")
                    Result.failure()
                }
            }
        } finally {
            progressJob.cancel()
            if (isStopped) manager.handleDownloadWorkerStopped()
        }
    }

    private fun foregroundSpec(manager: UpdateManager): UpdateNotificationSpec {
        val state = manager.state.value
        val resolved = resolveUpdateNotification(state)
            ?.takeIf { it.kind == UpdateNotificationKind.DOWNLOADING }
        if (resolved != null) return resolved
        val session = UpdateDownloadSessionStore(applicationContext)
            .load()
            ?.takeIf { it.state == UpdateDownloadSessionState.IN_PROGRESS }
        val sessionProgress = session?.let { activeSession ->
            val tempFile = UpdateDownloadFiles.tempFile(
                java.io.File(applicationContext.filesDir, UpdateDownloader.UPDATES_DIRECTORY),
                activeSession.versionName,
            )
            val localBytes = if (tempFile.exists()) tempFile.length().coerceAtLeast(0L) else 0L
            UpdateResumeRules.progressFraction(localBytes, activeSession.expectedTotalBytes)
        }
        return downloadingNotificationSpec(
            versionName = session?.versionName ?: state.availableVersionName.orEmpty(),
            progress = sessionProgress ?: state.downloadProgress,
        )
    }

    private suspend fun updateForegroundProgress(manager: UpdateManager) {
        var lastPercent: Int? = null
        var lastReportedAtMs = 0L
        var hasReported = false
        manager.state.collect { state ->
            if (!state.downloading) return@collect
            val percent = updateNotificationProgressPercent(state.downloadProgress)
            val nowMs = SystemClock.elapsedRealtime()
            if (!shouldReportForegroundProgress(percent, lastPercent, nowMs - lastReportedAtMs, hasReported)) {
                return@collect
            }
            hasReported = true
            lastPercent = percent
            lastReportedAtMs = nowMs
            val spec = resolveUpdateNotification(state)
                ?.takeIf { it.kind == UpdateNotificationKind.DOWNLOADING }
                ?: downloadingNotificationSpec(state.availableVersionName.orEmpty(), state.downloadProgress)
            runCatching { setForeground(createForegroundInfo(spec)) }
                .onFailure { AppLog.w(TAG, "刷新前台下载通知失败", it) }
            setProgressAsync(
                workDataOf(UpdateScheduler.KEY_DOWNLOAD_PROGRESS_PERCENT to (percent ?: -1)),
            )
        }
    }

    private fun createForegroundInfo(spec: UpdateNotificationSpec): ForegroundInfo = createDownloadForegroundInfo(applicationContext, spec)
}
