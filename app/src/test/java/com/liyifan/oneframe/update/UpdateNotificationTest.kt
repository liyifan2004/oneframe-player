/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；依赖主源码 update（UpdateNotificationSpec、UpdateNotificationKind、UpdateNotificationAction、resolveUpdateNotification、updateNotificationProgressPercent、shouldPostUpdateNotification、UpdateErrorKind、UpdateUiState）与 update/UpdateManager.kt、update/UpdateNotification.kt、update/UpdateNotificationContent.kt、AndroidManifest.xml 与 strings_update 中英资源
[OUTPUT]: 导出 UpdateNotificationTest（下载中已知进度/未知总长、等待 Wi-Fi、就绪/缺安装权限、失败/超时保留非 ongoing 重试与关闭通知、离线/取消/已忽略清理、进度百分比边界、通知权限准入与 Android 13+ 权限引导矩阵、失败通知动作与安全权限源码门禁、安装动作 PendingIntent.getActivity 直开 MainActivity（位于 UpdateNotificationContent）与宿主消费 ACTION_INSTALL_READY_UPDATE 源码门禁、UpdateManager 状态流接线与广播接收器源码门禁、中英通知文案键完备、清单私有接收器声明断言）
[POS]: test/update 的更新下载通知纯规则与结构门禁测试，并锁定取消下载动作携带目标版本、接收器在 IO 协程等待初始化后调用 cancelWaitingDownloadFromNotification。锁定状态到通知展示映射、Android 13+ 通知权限与渠道开关准入、安装动作避开通知蹦床直开 Activity、取消/重试/关闭不可变广播、状态流同步接线与中英资源完备。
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

class UpdateNotificationTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun strippedSource(relativePath: String): String {
        val file = File(mainJavaDir, "com/liyifan/oneframe/$relativePath")
        assertTrue("找不到源码文件 $relativePath", file.isFile)
        return KotlinSourceScanner.stripComments(file.readText(Charsets.UTF_8))
    }

    private fun resource(relativePath: String): String {
        val candidates = listOf(
            File(workingDir, "src/main/res/$relativePath"),
            File(workingDir, "app/src/main/res/$relativePath"),
        )
        return candidates.first { it.isFile }.readText(Charsets.UTF_8)
    }

    private fun state(
        availableVersion: String? = null,
        readyVersion: String? = null,
        downloading: Boolean = false,
        waitingForWifi: Boolean = false,
        downloadProgress: Float? = null,
        needsInstallPermission: Boolean = false,
        offlineMode: Boolean = false,
        skippedVersion: String? = null,
        errorKind: UpdateErrorKind? = null,
    ): UpdateUiState = UpdateUiState(
        currentVersionName = "1.0.0",
        availableVersionName = availableVersion,
        readyVersionName = readyVersion,
        readyApkPath = readyVersion?.let { "/data/updates/update-$it.apk" },
        downloading = downloading,
        waitingForWifi = waitingForWifi,
        downloadProgress = downloadProgress,
        needsInstallPermission = needsInstallPermission,
        offlineMode = offlineMode,
        skippedVersion = skippedVersion,
        errorMessage = errorKind?.let { "下载失败" },
        errorKind = errorKind,
    )

    @Test
    fun notification_channel_and_id_constants_are_stable() {
        assertEquals("updates", UPDATE_NOTIFICATION_CHANNEL_ID)
        assertTrue(UPDATE_NOTIFICATION_ID > 0)
    }

    @Test
    fun downloading_with_known_progress_maps_to_ongoing_progress_notification() {
        val spec = resolveUpdateNotification(
            state(
                availableVersion = "1.2.0",
                downloading = true,
                downloadProgress = 0.42f,
            ),
        )
        val notification = spec ?: throw AssertionError("下载中必须展示通知")
        assertEquals(UpdateNotificationKind.DOWNLOADING, notification.kind)
        assertEquals("1.2.0", notification.versionName)
        assertEquals(42, notification.progressPercent)
        assertFalse(notification.indeterminate)
        assertTrue(notification.ongoing)
        assertEquals(UpdateNotificationAction.CANCEL_DOWNLOAD, notification.action)
        assertFalse(notification.needsInstallPermission)
    }

    @Test
    fun downloading_without_total_length_maps_to_indeterminate_progress() {
        val spec = resolveUpdateNotification(
            state(availableVersion = "1.2.0", downloading = true, downloadProgress = null),
        )
        val notification = spec ?: throw AssertionError("未知总长下载中必须展示通知")
        assertEquals(UpdateNotificationKind.DOWNLOADING, notification.kind)
        assertNull(notification.progressPercent)
        assertTrue(notification.indeterminate)
        assertTrue(notification.ongoing)
        assertEquals(UpdateNotificationAction.CANCEL_DOWNLOAD, notification.action)
    }

    @Test
    fun waiting_for_wifi_maps_to_cancellable_ongoing_notification() {
        val spec = resolveUpdateNotification(
            state(availableVersion = "1.2.0", waitingForWifi = true),
        )
        val notification = spec ?: throw AssertionError("等待 Wi-Fi 必须展示通知")
        assertEquals(UpdateNotificationKind.WAITING_FOR_WIFI, notification.kind)
        assertNull(notification.progressPercent)
        assertFalse(notification.indeterminate)
        assertTrue(notification.ongoing)
        assertEquals(UpdateNotificationAction.CANCEL_DOWNLOAD, notification.action)
    }

    @Test
    fun ready_update_maps_to_install_notification_with_permission_state() {
        val withoutPermission = resolveUpdateNotification(
            state(
                availableVersion = "1.2.0",
                readyVersion = "1.2.0",
                needsInstallPermission = false,
            ),
        )
        val ready = withoutPermission ?: throw AssertionError("就绪版本必须展示通知")
        assertEquals(UpdateNotificationKind.READY, ready.kind)
        assertEquals("1.2.0", ready.versionName)
        assertNull(ready.progressPercent)
        assertFalse(ready.indeterminate)
        assertFalse(ready.ongoing)
        assertEquals(UpdateNotificationAction.INSTALL, ready.action)
        assertFalse(ready.needsInstallPermission)

        val withPermission = resolveUpdateNotification(
            state(readyVersion = "1.2.0", needsInstallPermission = true),
        )
        val readyWithPermission = withPermission ?: throw AssertionError("缺安装权限就绪版本必须展示通知")
        assertEquals(UpdateNotificationKind.READY, readyWithPermission.kind)
        assertTrue(readyWithPermission.needsInstallPermission)
        assertEquals(UpdateNotificationAction.INSTALL, readyWithPermission.action)
    }

    @Test
    fun ready_update_stays_visible_in_offline_mode() {
        val spec = resolveUpdateNotification(
            state(readyVersion = "1.2.0", offlineMode = true),
        )
        val notification = spec ?: throw AssertionError("离线时就绪版本仍可安装并展示通知")
        assertEquals(UpdateNotificationKind.READY, notification.kind)
        assertEquals(UpdateNotificationAction.INSTALL, notification.action)
    }

    @Test
    fun failed_and_timed_out_downloads_keep_non_ongoing_retry_notification() {
        for (errorKind in listOf(
            UpdateErrorKind.DOWNLOAD_FAILED,
            UpdateErrorKind.DOWNLOAD_TIMEOUT,
            UpdateErrorKind.NETWORK_UNAVAILABLE,
            UpdateErrorKind.DOWNLOAD_HTTP_STATUS,
            UpdateErrorKind.DOWNLOAD_APK_EMPTY,
        )) {
            val spec = resolveUpdateNotification(
                state(availableVersion = "1.2.0", errorKind = errorKind),
            ) ?: throw AssertionError("下载失败或超时必须保留失败通知 kind=$errorKind")
            assertEquals("失败通知类型 kind=$errorKind", UpdateNotificationKind.FAILED, spec.kind)
            assertEquals("1.2.0", spec.versionName)
            assertNull("失败通知不展示进度百分比", spec.progressPercent)
            assertFalse("失败通知不使用不确定进度", spec.indeterminate)
            assertFalse("失败通知不得 ongoing", spec.ongoing)
            assertFalse(spec.needsInstallPermission)
            assertEquals(
                "失败通知必须提供重试下载动作",
                UpdateNotificationAction.RETRY_DOWNLOAD,
                spec.action,
            )
        }
        assertNull(
            "非下载类错误不展示下载失败通知",
            resolveUpdateNotification(
                state(availableVersion = "1.2.0", errorKind = UpdateErrorKind.CHECK_FAILED),
            ),
        )
        assertNull(
            "安装不兼容错误不展示可重试下载通知",
            resolveUpdateNotification(
                state(availableVersion = "1.2.0", errorKind = UpdateErrorKind.SIGNATURE_MISMATCH),
            ),
        )
    }

    @Test
    fun cancelled_offline_and_skipped_states_hide_notification() {
        assertNull(
            "用户取消等待或下载后清理通知",
            resolveUpdateNotification(state(availableVersion = "1.2.0")),
        )
        assertNull(
            "离线模式不展示下载通知",
            resolveUpdateNotification(
                state(
                    availableVersion = "1.2.0",
                    downloading = true,
                    downloadProgress = 0.3f,
                    offlineMode = true,
                ),
            ),
        )
        assertNull(
            "离线模式不展示等待 Wi-Fi 通知",
            resolveUpdateNotification(
                state(availableVersion = "1.2.0", waitingForWifi = true, offlineMode = true),
            ),
        )
        assertNull(
            "离线模式清理失败通知",
            resolveUpdateNotification(
                state(
                    availableVersion = "1.2.0",
                    errorKind = UpdateErrorKind.DOWNLOAD_FAILED,
                    offlineMode = true,
                ),
            ),
        )
        assertNull(
            "已忽略的就绪版本不展示安装通知",
            resolveUpdateNotification(
                state(readyVersion = "1.2.0", skippedVersion = "1.2.0"),
            ),
        )
        assertNull(
            "已忽略的可用版本下载失败不展示通知",
            resolveUpdateNotification(
                state(
                    availableVersion = "1.2.0",
                    skippedVersion = "1.2.0",
                    errorKind = UpdateErrorKind.DOWNLOAD_FAILED,
                ),
            ),
        )
        assertNull(
            "仅检查中且无版本不展示通知",
            resolveUpdateNotification(state()),
        )
        assertNull(
            "已有可用版本但未下载也不展示通知",
            resolveUpdateNotification(state(availableVersion = "1.2.0")),
        )
    }

    @Test
    fun progress_percent_rounds_and_clamps_and_handles_invalid_values() {
        assertEquals(0, updateNotificationProgressPercent(0f))
        assertEquals(33, updateNotificationProgressPercent(0.333f))
        assertEquals(100, updateNotificationProgressPercent(1f))
        assertEquals(0, updateNotificationProgressPercent(-0.5f))
        assertEquals(100, updateNotificationProgressPercent(1.5f))
        assertNull(updateNotificationProgressPercent(null))
        assertNull(updateNotificationProgressPercent(Float.NaN))
        assertNull(updateNotificationProgressPercent(Float.POSITIVE_INFINITY))
        assertNull(updateNotificationProgressPercent(Float.NEGATIVE_INFINITY))
    }

    @Test
    fun notification_permission_gate_respects_android13_permission_switch_and_channel() {
        assertTrue(shouldPostUpdateNotification(32, hasPermission = false, notificationsEnabled = true, channelBlocked = false))
        assertTrue(shouldPostUpdateNotification(33, hasPermission = true, notificationsEnabled = true, channelBlocked = false))
        assertTrue(shouldPostUpdateNotification(35, hasPermission = true, notificationsEnabled = true, channelBlocked = false))
        assertFalse(shouldPostUpdateNotification(33, hasPermission = false, notificationsEnabled = true, channelBlocked = false))
        assertFalse(shouldPostUpdateNotification(35, hasPermission = false, notificationsEnabled = true, channelBlocked = false))
        assertFalse(shouldPostUpdateNotification(33, hasPermission = true, notificationsEnabled = false, channelBlocked = false))
        assertFalse(shouldPostUpdateNotification(33, hasPermission = true, notificationsEnabled = true, channelBlocked = true))
        assertFalse(shouldPostUpdateNotification(32, hasPermission = false, notificationsEnabled = false, channelBlocked = false))
    }

    @Test
    fun notification_permission_guide_rule_requires_android13_and_missing_permission() {
        assertFalse(
            "Android 12 及以下无需 POST_NOTIFICATIONS 引导",
            shouldShowUpdateNotificationPermissionGuide(sdkInt = 32, hasPermission = false),
        )
        assertTrue(
            "Android 13 未授权时必须展示通知权限引导",
            shouldShowUpdateNotificationPermissionGuide(sdkInt = 33, hasPermission = false),
        )
        assertTrue(
            shouldShowUpdateNotificationPermissionGuide(sdkInt = 35, hasPermission = false),
        )
        assertFalse(
            "已授权后不再引导",
            shouldShowUpdateNotificationPermissionGuide(sdkInt = 33, hasPermission = true),
        )
    }

    @Test
    fun failure_notification_exposes_retry_and_dismiss_actions_and_friendly_copy() {
        val notification = strippedSource("update/UpdateNotification.kt")
        val content = strippedSource("update/UpdateNotificationContent.kt")
        assertTrue(content.contains("R.string.update_notification_failed_title"))
        assertTrue(content.contains("R.string.update_notification_failed_text"))
        assertTrue(content.contains("R.string.update_notification_retry_download"))
        assertTrue(content.contains("R.string.update_notification_dismiss"))
        assertTrue(content.contains("UPDATE_ACTION_RETRY_DOWNLOAD"))
        assertTrue(content.contains("UPDATE_ACTION_DISMISS"))
        assertTrue(notification.contains("setOngoing(spec.ongoing)"))
        assertTrue(
            "权限检查异常时必须安全跳过而非崩溃",
            notification.contains("runCatching { canPostUpdateNotification(appContext) }.getOrDefault(false)"),
        )
        val receiver = notification.substringAfter("class UpdateNotificationActionReceiver")
        assertTrue(
            "失败通知重试动作必须调用 UpdateManager.retryDownload",
            receiver.contains("UPDATE_ACTION_RETRY_DOWNLOAD -> UpdateManager.getInstance(appContext).retryDownload()"),
        )
        assertTrue(
            "失败通知关闭动作必须调用 dismissDownloadFailureNotification",
            receiver.contains(
                "UPDATE_ACTION_DISMISS -> UpdateManager.getInstance(appContext).dismissDownloadFailureNotification()",
            ),
        )
        val zh = resource("values/strings_update.xml")
        val en = resource("values-en/strings_update.xml")
        for (key in listOf(
            "update_notification_failed_title",
            "update_notification_failed_text",
            "update_notification_retry_download",
            "update_notification_dismiss",
            "update_notification_permission_title",
            "update_notification_permission_message",
            "update_notification_permission_action",
        )) {
            assertTrue("中文 strings_update 缺少 $key", zh.contains("name=\"$key\""))
            assertTrue("英文 strings_update 缺少 $key", en.contains("name=\"$key\""))
        }
    }

    @Test
    fun update_manager_and_receiver_wiring_source_gate() {
        val manager = strippedSource("update/UpdateManager.kt")
        assertTrue("UpdateManager 必须收集状态流同步更新通知", manager.contains("_state.collect { state ->"))
        assertTrue(
            "UpdateManager 必须以纯映射驱动通知控制器",
            manager.contains("notificationController.sync(resolveUpdateNotification(state))"),
        )
        assertTrue(
            "startInstall 必须等待异步初始化完成后再读取就绪路径",
            Regex(
                """fun startInstall\(\) \{\s*scope\.launch \{\s*initialization\.await\(\)\s*(?:invalidateVerifiedCacheForInstall\(\)\s*)?installCoordinator\.startInstall\(_state\.value\.readyApkPath, _state\.value\.readyVersionName\)""",
            ).containsMatchIn(manager),
        )
        assertTrue(
            "状态流收集必须由 IO 作用域协程启动",
            manager.contains("scope.launch {\n            _state.collect"),
        )

        val notification = strippedSource("update/UpdateNotification.kt")
        val content = strippedSource("update/UpdateNotificationContent.kt")
        assertTrue("取消与安装动作必须使用不可变 PendingIntent", content.contains("PendingIntent.FLAG_IMMUTABLE"))
        assertTrue(
            "取消、重试与关闭动作必须经广播接收器分发",
            content.contains("PendingIntent.getBroadcast(") &&
                content.contains("UpdateNotificationActionReceiver::class.java"),
        )
        val installBranch = content
            .substringAfter("UpdateNotificationAction.INSTALL ->")
            .substringBefore("UpdateNotificationAction.RETRY_DOWNLOAD ->")
        assertTrue(
            "就绪安装动作必须直开 MainActivity 的活动 PendingIntent 而非广播蹦床",
            installBranch.contains("installReadyIntent(localizedContext)") &&
                !installBranch.contains("actionIntent("),
        )
        val installIntentBlock = content
            .substringAfter("internal fun installReadyIntent(context: Context)")
            .substringBefore("internal fun actionIntent(")
        assertTrue(
            "安装动作 PendingIntent 必须是 getActivity 且直指 MainActivity",
            installIntentBlock.contains("PendingIntent.getActivity(") &&
                installIntentBlock.contains("MainActivity::class.java") &&
                installIntentBlock.contains("action = ACTION_INSTALL_READY_UPDATE") &&
                installIntentBlock.contains("PendingIntent.FLAG_IMMUTABLE"),
        )
        assertTrue(
            "安装通知动作仍需携带显式且可被宿主消费的 ACTION_INSTALL_READY_UPDATE",
            notification.contains(
                "const val ACTION_INSTALL_READY_UPDATE: String =\n    \"com.liyifan.oneframe.action.INSTALL_READY_UPDATE\"",
            ),
        )
        val main = strippedSource("MainActivity.kt")
        assertTrue(
            "MainActivity 必须在入口 Intent 消费一次性 ACTION_INSTALL_READY_UPDATE 并触发更新安装",
            main.contains("if (action == ACTION_INSTALL_READY_UPDATE)") &&
                main.contains("setIntent(Intent(Intent.ACTION_MAIN))") &&
                main.contains("container?.updateManager?.startInstall()"),
        )
        assertTrue(
            "取消下载广播动作必须保留并携带目标版本供冷进程写入取消记录",
            content.contains(
                "actionIntent(localizedContext, REQUEST_CANCEL, UPDATE_ACTION_CANCEL_DOWNLOAD, spec.versionName)",
            ) &&
                content.contains("putExtra(UPDATE_ACTION_EXTRA_VERSION, versionName)") &&
                content.contains("PendingIntent.getBroadcast("),
        )
        assertTrue("更新通知使用独立低重要性渠道", notification.contains("NotificationManager.IMPORTANCE_LOW"))
        assertTrue("通知渠道 id 常量必须存在", notification.contains("UPDATE_NOTIFICATION_CHANNEL_ID"))
        assertTrue("未知总长时必须展示不确定进度", content.contains("setProgress(0, 0, true)"))
        assertTrue("就绪安装通知必须可自动消失", notification.contains("setAutoCancel(!spec.ongoing)"))
        val receiver = notification.substringAfter("class UpdateNotificationActionReceiver")
        assertTrue(
            "通知取消动作必须读取目标版本并在 IO 协程等待初始化后取消，同时取消排队任务",
            receiver.contains("val cancelledVersion = intent?.getStringExtra(UPDATE_ACTION_EXTRA_VERSION)") &&
                receiver.contains("UpdateManager.getInstance(appContext)") &&
                receiver.contains("cancelWaitingDownloadFromNotification(cancelledVersion)") &&
                receiver.contains("UpdateScheduler.cancelDownload(appContext)") &&
                receiver.contains("cancelUpdateNotification(appContext)"),
        )
        assertFalse(
            "安装动作不得再经广播接收器异步拉起 Activity",
            receiver.contains("UPDATE_ACTION_INSTALL") ||
                receiver.contains("startInstall()"),
        )
    }

    @Test
    fun notification_strings_exist_in_both_locales() {
        val notification = strippedSource("update/UpdateNotification.kt") +
            strippedSource("update/UpdateNotificationContent.kt")
        val usedKeys = Regex("""R\.string\.(update_notification_[a-z0-9_]+)""")
            .findAll(notification)
            .map { it.groupValues[1] }
            .toSet()
        assertTrue("UpdateNotification 必须引用更新通知资源键", usedKeys.size >= 12)
        val zh = resource("values/strings_update.xml")
        val en = resource("values-en/strings_update.xml")
        for (key in usedKeys) {
            assertTrue("中文 strings_update 缺少 $key", zh.contains("name=\"$key\""))
            assertTrue("英文 strings_update 缺少 $key", en.contains("name=\"$key\""))
        }
    }

    @Test
    fun manifest_registers_private_update_notification_receiver() {
        val manifestFile = listOf(
            File(workingDir, "app/src/main/AndroidManifest.xml"),
            File(workingDir, "src/main/AndroidManifest.xml"),
        ).first { it.isFile }
        val manifest = manifestFile.readText(Charsets.UTF_8)
        val receiver = Regex(
            """<receiver\b[^>]*android:name="\.update\.UpdateNotificationActionReceiver"[^>]*>""",
        ).find(manifest)?.value ?: throw AssertionError("清单缺少 UpdateNotificationActionReceiver 声明")
        assertTrue("更新通知接收器必须导出关闭", receiver.contains("android:exported=\"false\""))
        assertFalse("更新通知接收器不得导出", receiver.contains("android:exported=\"true\""))
    }
}
