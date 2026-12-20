/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；依赖主源码 update（resolveCancelledDownloadReset、DownloadCancellationReset）与 update/UpdateManager.kt、update/UpdateWorkers.kt、update/UpdateNotification.kt 源码
[OUTPUT]: 导出 UpdateDownloadCancellationTest（下载取消复位纯规则矩阵：离线空闲、约束丢失按需不计费网络回到等待 Wi-Fi、移动下载取消与用户已取消状态回到空闲且清除进度；UpdateManager 取消分支复位后非用户取消补入队续传并刷新通知、Worker 透传 requireUnmetered 源码门禁、取消记录版本与断点会话清理、取消版本持久化 app_update（commit 写盘并返回可等待 Job）与重启后跳过自动重下、冷进程通知取消携带目标版本等待初始化并 join 写盘后再 finish、仅手动/重新下载/新版本/下载完成清除源码门禁，6 个用例）
[POS]: test/update 的 WorkManager 下载取消状态复位门禁。锁定任务因 Wi-Fi 约束丢失或取消时 downloading/downloadProgress/waitingForWifi 不残留、非用户取消补入队续传与通知同步刷新，用户取消清理断点会话，并锁定被取消版本跨进程持久化后不会被自动检查与网络恢复静默重下。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.update

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UpdateDownloadCancellationTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun codeOf(relativePath: String): String {
        val file = File(mainJavaDir, "com/liyifan/oneframe/$relativePath")
        assertTrue("找不到源码文件 $relativePath", file.isFile)
        return KotlinSourceScanner.stripComments(file.readText(Charsets.UTF_8))
    }

    @Test
    fun cancellation_reset_matrix_clears_progress_and_chooses_waiting_wifi_or_idle() {
        val offline = resolveCancelledDownloadReset(
            wasDownloading = true,
            isOffline = true,
            requireUnmetered = true,
            onUnmeteredNetwork = false,
        )
        assertEquals(DownloadCancellationReset(false, null, false), offline)

        val constraintLost = resolveCancelledDownloadReset(
            wasDownloading = true,
            isOffline = false,
            requireUnmetered = true,
            onUnmeteredNetwork = false,
        )
        assertEquals(DownloadCancellationReset(false, null, true), constraintLost)

        val resumedOnWifi = resolveCancelledDownloadReset(
            wasDownloading = true,
            isOffline = false,
            requireUnmetered = true,
            onUnmeteredNetwork = true,
        )
        assertEquals(DownloadCancellationReset(false, null, false), resumedOnWifi)

        val mobileDownloadCancelled = resolveCancelledDownloadReset(
            wasDownloading = true,
            isOffline = false,
            requireUnmetered = false,
            onUnmeteredNetwork = false,
        )
        assertEquals(DownloadCancellationReset(false, null, false), mobileDownloadCancelled)

        val alreadyResetByUser = resolveCancelledDownloadReset(
            wasDownloading = false,
            isOffline = false,
            requireUnmetered = true,
            onUnmeteredNetwork = false,
        )
        assertEquals(
            "用户取消已清空状态后不得被取消回调复活为等待 Wi-Fi",
            DownloadCancellationReset(false, null, false),
            alreadyResetByUser,
        )
        for (reset in listOf(offline, constraintLost, resumedOnWifi, mobileDownloadCancelled, alreadyResetByUser)) {
            assertFalse("取消后不得保留 downloading", reset.downloading)
            assertNull("取消后不得保留旧下载进度", reset.downloadProgress)
        }
    }

    @Test
    fun manager_resets_download_state_and_refreshes_notification_on_cancellation() {
        val manager = codeOf("update/UpdateManager.kt")
        assertTrue(
            "UpdateManager 必须用纯规则计算取消复位",
            manager.contains("resolveCancelledDownloadReset(") &&
                manager.contains("wasDownloading = current.downloading") &&
                manager.contains("requireUnmetered = activeDownloadRequiresUnmetered") &&
                manager.contains("onUnmeteredNetwork = isOnUnmeteredNetwork()"),
        )
        assertTrue(
            "取消复位必须写回下载态三个字段",
            manager.contains("downloading = reset.downloading") &&
                manager.contains("downloadProgress = reset.downloadProgress") &&
                manager.contains("waitingForWifi = reset.waitingForWifi"),
        )
        assertTrue(
            "取消复位后必须刷新更新通知",
            manager.contains("private fun resetDownloadStateAfterCancellation()") &&
                manager.contains("refreshNotification()"),
        )
        assertTrue(
            "Worker 下载协程取消必须在重抛前重置状态，并在非用户取消时补入队续传",
            Regex(
                """if \(latestDownloadGeneration == generation\) \{\s*resetDownloadStateAfterCancellation\(\)\s*if \(!userCancelledDownload\) \{\s*runCatching \{ enqueueResumeIfSessionActive\(\) \}""",
            ).containsMatchIn(manager),
        )
        assertTrue(
            "backgroundDownload 必须记录任务是否要求不计费网络",
            manager.contains("suspend fun backgroundDownload(requireUnmetered: Boolean = true)") &&
                manager.contains("activeDownloadRequiresUnmetered = requireUnmetered") &&
                manager.contains("activeDownloadRequiresUnmetered = false"),
        )
        assertTrue(
            "状态流收集必须复用同步通知函数",
            manager.contains("runCatching { notificationController.sync(resolveUpdateNotification(state)) }"),
        )
    }

    @Test
    fun workers_persist_require_unmetered_input_data_across_process_restart() {
        val workers = codeOf("update/UpdateWorkers.kt")
        assertTrue(
            "Work 请求必须写入 requireUnmetered 输入数据",
            workers.contains("setInputData(workDataOf(KEY_REQUIRE_UNMETERED to requireUnmetered))") &&
                workers.contains("internal const val KEY_REQUIRE_UNMETERED = \"require_unmetered\""),
        )
        assertTrue(
            "DownloadWorker 必须读取输入数据并透传给 backgroundDownload",
            workers.contains(
                "val requireUnmetered = inputData.getBoolean(UpdateScheduler.KEY_REQUIRE_UNMETERED, true)",
            ) &&
                workers.contains("manager.backgroundDownload(requireUnmetered = requireUnmetered)"),
        )
    }

    @Test
    fun cancelled_version_is_recorded_and_skipped_by_auto_checks_until_user_rearms() {
        val manager = codeOf("update/UpdateManager.kt")
        assertTrue(
            "取消自动下载必须记录并持久化被取消的目标版本",
            manager.contains("private var cancelledVersionName: String? = null") &&
                manager.contains("internal fun cancelWaitingDownload(versionName: String?)") &&
                manager.contains("?: versionName") &&
                manager.contains("if (targetVersion != null) updateCancelledVersion(targetVersion)") &&
                manager.contains("KEY_CANCELLED_VERSION = \"cancelled_version\""),
        )
        assertTrue(
            "自动检查、Worker 下载与网络恢复都必须按纯规则跳过已取消版本",
            manager.contains("shouldSkipDownloadForCancelledVersion(") &&
                manager.contains("latestVersion = latest.versionName") &&
                manager.contains("latestVersion = state.availableVersionName") &&
                Regex("""shouldSkipDownloadForCancelledVersion\(""").findAll(manager).count() >= 3,
        )
        assertTrue(
            "手动检查必须清除取消记录",
            Regex("""if \(manual\) \{\s*suppressedIncompatibleVersion = null\s*updateCancelledVersion\(null\)""")
                .containsMatchIn(manager),
        )
        assertTrue(
            "用户点击重新下载/当前网络下载必须解除取消记录",
            Regex("""updateCancelledVersion\(null\)\s*if \(!hasNetworkConnection\(\)\)""")
                .findAll(manager).count() >= 2,
        )
        assertTrue(
            "自动检查跳过下载时仍保留可用版本用于展示已取消状态",
            manager.contains("availableVersionName = latest.versionName") &&
                manager.contains("return ReleaseProbe.Downloadable(latest = latest, skippedForLatest = skippedForLatest)"),
        )
    }

    @Test
    fun cancelled_version_is_persisted_to_app_update_and_restored_after_restart() {
        val manager = codeOf("update/UpdateManager.kt")
        assertTrue(
            "取消记录必须与忽略版本同存 app_update 且经 IO 协程 commit 写盘并返回可等待 Job",
            manager.contains("private const val KEY_CANCELLED_VERSION = \"cancelled_version\"") &&
                Regex(
                    """private fun updateCancelledVersion\(version: String\?\): Job\? \{[\s\S]*?if \(cancelledVersionName == version\) return null[\s\S]*?cancelledVersionName = version[\s\S]*?return scope\.launch \{[\s\S]*?runCatching \{[\s\S]*?preferences\.edit\(\)[\s\S]*?remove\(KEY_CANCELLED_VERSION\)[\s\S]*?putString\(KEY_CANCELLED_VERSION, version\)[\s\S]*?editor\.commit\(\)""",
                ).containsMatchIn(manager) &&
                !manager.contains("editor.apply()"),
        )
        assertTrue(
            "IO 初始化必须加载持久化取消版本且不覆盖进程内新写入",
            manager.contains("if (cancelledVersionName == null) {") &&
                manager.contains("cancelledVersionName = preferences.getString(KEY_CANCELLED_VERSION, null)"),
        )
        assertTrue(
            "新版本发现、无更新、下载完成与手动/主动重试均须清除持久化取消记录",
            Regex("""updateCancelledVersion\(null\)""").findAll(manager).count() >= 6 &&
                manager.contains("if (cancelledVersionName != null && cancelledVersionName != latest.versionName)") &&
                Regex("""cachedDismissedAtMs = 0L\s+updateCancelledVersion\(null\)""").containsMatchIn(manager),
        )
    }

    @Test
    fun cold_process_notification_cancel_records_target_version_before_state_is_loaded() {
        val manager = codeOf("update/UpdateManager.kt")
        val notification = codeOf("update/UpdateNotification.kt")
        val notificationContent = codeOf("update/UpdateNotificationContent.kt")
        assertTrue(
            "通知取消动作必须携带通知中的目标版本",
            notificationContent.contains(
                "actionIntent(localizedContext, REQUEST_CANCEL, UPDATE_ACTION_CANCEL_DOWNLOAD, spec.versionName)",
            ) &&
                notificationContent.contains("putExtra(UPDATE_ACTION_EXTRA_VERSION, versionName)"),
        )
        assertTrue(
            "接收器必须在 IO 协程读取版本并等待初始化完成与 commit 写盘完成后取消",
            notification.contains("val cancelledVersion = intent?.getStringExtra(UPDATE_ACTION_EXTRA_VERSION)") &&
                notification.contains("cancelWaitingDownloadFromNotification(cancelledVersion)") &&
                manager.contains("internal suspend fun cancelWaitingDownloadFromNotification(versionName: String?)") &&
                manager.contains("initialization.await()\n        cancelWaitingDownload(versionName)?.join()") &&
                manager.contains("internal fun cancelWaitingDownload(versionName: String?): Job?"),
        )
        assertTrue(
            "接收器保持 goAsync + IO + finally finish，取消路径在 finish 前等待写盘完成",
            notification.contains("val pendingResult = goAsync()") &&
                notification.indexOf("cancelWaitingDownloadFromNotification(cancelledVersion)") <
                notification.indexOf("pendingResult.finish()") &&
                notification.indexOf("pendingResult.finish()") > notification.indexOf("finally"),
        )
        assertTrue(
            "冷进程空状态收到版本时仍须写入取消记录而不是提前返回",
            manager.contains("val activeDownload = state.waitingForWifi || state.downloading") &&
                manager.contains("if (!activeDownload && versionName == null) return") &&
                manager.contains("?: versionName"),
        )
    }
}
