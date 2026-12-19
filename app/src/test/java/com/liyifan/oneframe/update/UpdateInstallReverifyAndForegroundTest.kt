/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、Shadows）、androidx.test.core.app.ApplicationProvider、android.app（Application、Notification、NotificationManager、NotificationChannel）、android.content.Context、android.content.pm.ServiceInfo、kotlinx.coroutines（CoroutineScope、Dispatchers）、java.io.File、java.util.concurrent.CountDownLatch 与主源码 update（UpdateInstallCoordinator、UpdateInstallPolicy、UpdateDownloadSessionStore、UpdateDownloadSession、UpdateDownloadSessionState、createDownloadForegroundInfo、downloadingNotificationSpec、shouldReportForegroundProgress、updateNotificationProgressPercent、UPDATE_NOTIFICATION_CHANNEL_ID、UPDATE_NOTIFICATION_ID）
[OUTPUT]: 导出 UpdateInstallReverifyAndForegroundTest（安装前复验标记缺失/不匹配/包损坏时清理文件并回调失败且不拉起安装器、已校验标记纯规则矩阵、前台通知含 dataSync 类型与进度/渠道/动作、前台进度节流规则）
[POS]: test/update 的安装前复验与前台下载通知行为测试。锁定损坏或过期更新包不会进入安装器，以及前台下载 ForegroundInfo 使用 dataSync 类型与既有 updates 渠道。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.update

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class UpdateInstallReverifyAndForegroundTest {
    private lateinit var context: Context
    private lateinit var preferences: SharedPreferences
    private lateinit var updatesDirectory: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        preferences = context.getSharedPreferences(
            UpdateDownloadSessionKeys.PREFERENCES_NAME,
            Context.MODE_PRIVATE,
        )
        preferences.edit().clear().commit()
        updatesDirectory = File(context.filesDir, UpdateDownloader.UPDATES_DIRECTORY)
        updatesDirectory.deleteRecursively()
        updatesDirectory.mkdirs()
    }

    @After
    fun tearDown() {
        preferences.edit().clear().commit()
        updatesDirectory.deleteRecursively()
    }

    private data class ClearCallback(
        val kind: UpdateErrorKind,
        val message: String?,
    )

    private fun runStartInstall(
        apkFile: File,
        expectedVersionName: String = "99.0.0",
    ): Pair<ClearCallback?, Boolean> {
        val latch = CountDownLatch(1)
        var cleared: ClearCallback? = null
        var needsPermission = false
        val coordinator = UpdateInstallCoordinator(
            appContext = context,
            updatesDirectoryProvider = { updatesDirectory },
            scope = CoroutineScope(Dispatchers.IO),
            onNeedsPermission = { needsPermission = true },
            onClearReady = { kind, message, _, _ ->
                cleared = ClearCallback(kind, message)
                latch.countDown()
            },
            onError = { _, _, _, _ -> latch.countDown() },
        )
        coordinator.startInstall(apkFile.absolutePath, expectedVersionName)
        assertTrue("安装流程应快速结束", latch.await(5, TimeUnit.SECONDS))
        return cleared to needsPermission
    }

    private fun saveVerifiedMarker(apkFile: File, versionName: String = "99.0.0") {
        UpdateDownloadSessionStore(preferences).save(
            UpdateDownloadSession(
                versionName = versionName,
                apkUrl = "https://github.com/liyifan2004/oneframe-player/releases/download/v1.2.0/app-release.apk",
                expectedTotalBytes = apkFile.length(),
                resumeValidator = "",
                requireUnmetered = true,
                state = UpdateDownloadSessionState.VERIFIED,
                verifiedLength = apkFile.length(),
                verifiedLastModifiedMs = apkFile.lastModified(),
            ),
        )
    }

    @Test
    fun install_preverify_missing_marker_migrates_by_package_validation_before_installing() {
        val application = context as Application
        val apkFile = File(updatesDirectory, "update-1.2.0.apk").apply { writeBytes(ByteArray(12)) }
        val (cleared, needsPermission) = runStartInstall(apkFile)
        assertEquals("无标记旧包经包校验失败时按解析失败拒绝", UpdateErrorKind.DOWNLOAD_APK_UNPARSEABLE, cleared?.kind)
        assertFalse("复验失败必须删除损坏文件", apkFile.exists())
        assertFalse(needsPermission)
        assertNull("复验失败不得拉起安装器或权限设置", shadowOf(application).nextStartedActivity)
    }

    @Test
    fun install_preverify_marker_mismatch_deletes_file_and_reports_failure() {
        val application = context as Application
        val apkFile = File(updatesDirectory, "update-1.2.0.apk").apply { writeBytes(ByteArray(12)) }
        saveVerifiedMarker(apkFile)
        apkFile.appendBytes(ByteArray(1))
        val (cleared, needsPermission) = runStartInstall(apkFile)
        assertEquals(UpdateErrorKind.DOWNLOAD_APK_EMPTY, cleared?.kind)
        assertFalse("长度与标记不一致的文件必须删除", apkFile.exists())
        assertFalse(needsPermission)
        assertNull(shadowOf(application).nextStartedActivity)
    }

    @Test
    fun install_preverify_package_validation_failure_deletes_file_and_reports_failure() {
        val application = context as Application
        val apkFile = File(updatesDirectory, "update-1.2.0.apk").apply { writeBytes(ByteArray(12) { 7 }) }
        saveVerifiedMarker(apkFile)
        val (cleared, needsPermission) = runStartInstall(apkFile)
        assertEquals(UpdateErrorKind.DOWNLOAD_APK_UNPARSEABLE, cleared?.kind)
        assertFalse("校验失败的更新包必须删除", apkFile.exists())
        assertFalse(needsPermission)
        assertNull(shadowOf(application).nextStartedActivity)
    }

    @Test
    fun ready_marker_rule_requires_verified_state_matching_length_and_timestamp() {
        val apkFile = File(updatesDirectory, "update-1.2.0.apk").apply { writeBytes(ByteArray(20)) }
        val valid = UpdateDownloadSession(
            versionName = "1.2.0",
            apkUrl = "https://github.com/a/b.apk",
            expectedTotalBytes = 20L,
            resumeValidator = "",
            requireUnmetered = true,
            state = UpdateDownloadSessionState.VERIFIED,
            verifiedLength = apkFile.length(),
            verifiedLastModifiedMs = apkFile.lastModified(),
        )
        assertTrue(UpdateInstallPolicy.isReadyMarkerValid(valid, apkFile))
        assertFalse(UpdateInstallPolicy.isReadyMarkerValid(valid.copy(verifiedLength = 19L), apkFile))
        assertFalse(UpdateInstallPolicy.isReadyMarkerValid(valid.copy(verifiedLastModifiedMs = apkFile.lastModified() + 1L), apkFile))
        assertFalse(UpdateInstallPolicy.isReadyMarkerValid(valid.copy(state = UpdateDownloadSessionState.IN_PROGRESS), apkFile))
        assertFalse(UpdateInstallPolicy.isReadyMarkerValid(valid.copy(versionName = " "), apkFile))
        assertFalse(UpdateInstallPolicy.isReadyMarkerValid(null, apkFile))
    }

    @Test
    fun foreground_info_uses_data_sync_type_on_api29_and_progress_notification_on_updates_channel() {
        val spec = downloadingNotificationSpec("1.2.0", 0.42f)
        val info = createDownloadForegroundInfo(context, spec, sdkInt = 34)
        assertEquals(UPDATE_FOREGROUND_NOTIFICATION_ID, info.notificationId)
        assertNotEquals("前台下载通知 ID 必须与状态通知 ID 独立", UPDATE_NOTIFICATION_ID, info.notificationId)
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC, info.foregroundServiceType)
        val notification = info.notification
        assertEquals(UPDATE_NOTIFICATION_CHANNEL_ID, notification.channelId)
        assertEquals(42, notification.extras.getInt(Notification.EXTRA_PROGRESS))
        assertTrue(notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertFalse(notification.actions.isNullOrEmpty())
        val title = notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        assertTrue("通知标题应包含版本号 title=$title", title.contains("1.2.0"))

        val legacy = createDownloadForegroundInfo(context, spec, sdkInt = 28)
        assertEquals(0, legacy.foregroundServiceType)
        assertEquals(UPDATE_FOREGROUND_NOTIFICATION_ID, legacy.notificationId)
    }

    @Test
    fun notification_id_routing_uses_foreground_id_for_downloading_and_rotates_ids_on_state_change() {
        val downloading = downloadingNotificationSpec("1.2.0", 0.5f)
        assertEquals(UPDATE_FOREGROUND_NOTIFICATION_ID, updateNotificationIdFor(downloading))
        assertNotEquals(UPDATE_NOTIFICATION_ID, UPDATE_FOREGROUND_NOTIFICATION_ID)
        assertEquals(
            UPDATE_NOTIFICATION_ID,
            updateNotificationIdFor(downloading.copy(kind = UpdateNotificationKind.WAITING_FOR_WIFI)),
        )
        assertEquals(
            UPDATE_NOTIFICATION_ID,
            updateNotificationIdFor(downloading.copy(kind = UpdateNotificationKind.READY)),
        )
        assertEquals(
            UPDATE_NOTIFICATION_ID,
            updateNotificationIdFor(downloading.copy(kind = UpdateNotificationKind.FAILED)),
        )
        assertEquals(UPDATE_NOTIFICATION_ID, updateNotificationIdFor(null))
        assertEquals(UPDATE_NOTIFICATION_ID, otherUpdateNotificationId(downloading))
        assertEquals(
            UPDATE_FOREGROUND_NOTIFICATION_ID,
            otherUpdateNotificationId(downloading.copy(kind = UpdateNotificationKind.READY)),
        )

        val application = context as Application
        shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val notificationManager = context.getSystemService(NotificationManager::class.java)
        ensureUpdateNotificationChannel(context)
        notificationManager.notify(
            UPDATE_NOTIFICATION_ID,
            buildUpdateNotification(context, downloadingNotificationSpec("0.9.0", 0.1f)),
        )
        val controller = UpdateNotificationController(context)
        controller.sync(downloading)
        assertTrue(notificationManager.activeNotifications.any { it.id == UPDATE_FOREGROUND_NOTIFICATION_ID })
        assertTrue(notificationManager.activeNotifications.none { it.id == UPDATE_NOTIFICATION_ID })

        controller.sync(downloading.copy(kind = UpdateNotificationKind.READY, ongoing = false))
        assertTrue(notificationManager.activeNotifications.any { it.id == UPDATE_NOTIFICATION_ID })
        assertTrue(notificationManager.activeNotifications.none { it.id == UPDATE_FOREGROUND_NOTIFICATION_ID })

        controller.sync(null)
        assertTrue(notificationManager.activeNotifications.none { it.id == UPDATE_NOTIFICATION_ID })
        assertTrue(notificationManager.activeNotifications.none { it.id == UPDATE_FOREGROUND_NOTIFICATION_ID })
    }

    @Test
    fun cancel_update_notification_clears_both_foreground_and_status_ids() {
        val application = context as Application
        shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val notificationManager = context.getSystemService(NotificationManager::class.java)
        ensureUpdateNotificationChannel(context)
        notificationManager.notify(
            UPDATE_NOTIFICATION_ID,
            buildUpdateNotification(
                context,
                downloadingNotificationSpec("1.2.0", 0.5f).copy(
                    kind = UpdateNotificationKind.READY,
                    ongoing = false,
                ),
            ),
        )
        notificationManager.notify(
            UPDATE_FOREGROUND_NOTIFICATION_ID,
            buildUpdateNotification(context, downloadingNotificationSpec("1.2.0", 0.5f)),
        )
        assertTrue(notificationManager.activeNotifications.any { it.id == UPDATE_NOTIFICATION_ID })
        assertTrue(notificationManager.activeNotifications.any { it.id == UPDATE_FOREGROUND_NOTIFICATION_ID })
        cancelUpdateNotification(context)
        assertTrue(notificationManager.activeNotifications.none { it.id == UPDATE_NOTIFICATION_ID })
        assertTrue(notificationManager.activeNotifications.none { it.id == UPDATE_FOREGROUND_NOTIFICATION_ID })
    }

    @Test
    fun foreground_notification_spec_helpers_map_progress_and_indeterminate() {
        assertEquals(42, updateNotificationProgressPercent(0.42f))
        assertTrue(downloadingNotificationSpec("1.2.0", null).indeterminate)
        assertFalse(downloadingNotificationSpec("1.2.0", 0.42f).indeterminate)
    }

    @Test
    fun foreground_progress_throttle_updates_on_one_percent_or_one_second() {
        assertTrue(
            shouldReportForegroundProgress(
                percent = 10,
                lastPercent = null,
                elapsedSinceLastReportMs = 0L,
                hasReported = false,
            ),
        )
        assertFalse(
            shouldReportForegroundProgress(
                percent = 10,
                lastPercent = 10,
                elapsedSinceLastReportMs = 999L,
                hasReported = true,
            ),
        )
        assertTrue(
            shouldReportForegroundProgress(
                percent = 11,
                lastPercent = 10,
                elapsedSinceLastReportMs = 0L,
                hasReported = true,
            ),
        )
        assertTrue(
            shouldReportForegroundProgress(
                percent = 10,
                lastPercent = 10,
                elapsedSinceLastReportMs = 1_000L,
                hasReported = true,
            ),
        )
        assertFalse(
            shouldReportForegroundProgress(
                percent = null,
                lastPercent = null,
                elapsedSinceLastReportMs = 10L,
                hasReported = true,
            ),
        )
        assertFalse(
            shouldReportForegroundProgress(
                percent = null,
                lastPercent = 10,
                elapsedSinceLastReportMs = 500L,
                hasReported = true,
            ),
        )
        assertTrue(
            shouldReportForegroundProgress(
                percent = null,
                lastPercent = 10,
                elapsedSinceLastReportMs = 1_000L,
                hasReported = true,
            ),
        )
    }
}
