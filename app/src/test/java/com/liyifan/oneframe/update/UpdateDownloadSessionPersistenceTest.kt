/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、Shadows）、androidx.test.core.app.ApplicationProvider、androidx.work（WorkManager、Configuration）、kotlinx.coroutines（runBlocking、withTimeout、first、delay、Dispatchers、launch、cancelAndJoin）、android.content（Context、SharedPreferences、pm.ServiceInfo）、java.io.File 与主源码 update（UpdateDownloadSessionStore、UpdateDownloadSession、UpdateDownloadSessionState、UpdateDownloadFiles、UpdateManager、UpdateDownloader、UpdateDownloadException）
[OUTPUT]: 导出 UpdateDownloadSessionPersistenceTest（真实 SharedPreferences 会话持久化/清空/坏数据、UpdateManager 冷启动从会话+临时文件恢复下载态与进度、过期会话清理、Worker 会话进行中直接续传不重新探测、用户取消删除断点而系统停止保留断点、冷启动不误清进行中通知）
[POS]: test/update 的下载会话持久化与后台续传行为测试。使用 Robolectric 真实 SharedPreferences、假 Release 源与假 HTTP 传输层验证进程重启续传与取消契约。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.update

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.WorkManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class UpdateDownloadSessionPersistenceTest {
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
    }

    @After
    fun tearDown() {
        UpdateManager.releaseInstance()
        preferences.edit().clear().commit()
        updatesDirectory.deleteRecursively()
    }

    private fun ensureWorkManager() {
        if (!WorkManager.isInitialized()) {
            val executor = Executors.newSingleThreadExecutor()
            WorkManager.initialize(
                context,
                Configuration.Builder()
                    .setExecutor(executor)
                    .setTaskExecutor(executor)
                    .build(),
            )
        }
    }

    private fun sampleSession(state: UpdateDownloadSessionState = UpdateDownloadSessionState.IN_PROGRESS) = UpdateDownloadSession(
        versionName = "1.2.0",
        apkUrl = "https://github.com/liyifan2004/oneframe-player/releases/download/v1.2.0/app-release.apk",
        expectedTotalBytes = 100L,
        resumeValidator = "\"etag-1\"",
        requireUnmetered = true,
        state = state,
    )

    @Test
    fun session_store_round_trips_and_clears_all_fields_via_commit() {
        val store = UpdateDownloadSessionStore(preferences)
        assertNull(store.load())

        val inProgress = sampleSession()
        assertTrue(store.save(inProgress))
        assertEquals(inProgress, UpdateDownloadSessionStore(context).load())
        assertTrue(store.hasInProgressSession())
        assertFalse(store.isVerifiedFor("1.2.0"))

        val verified = inProgress.copy(
            state = UpdateDownloadSessionState.VERIFIED,
            verifiedLength = 100L,
            verifiedLastModifiedMs = 1234L,
        )
        assertTrue(store.save(verified))
        assertEquals(verified, store.load())
        assertFalse(store.hasInProgressSession())
        assertTrue(store.isVerifiedFor("1.2.0"))

        assertTrue(store.clear())
        assertNull(store.load())
        UpdateDownloadSessionKeys.ALL_KEYS.forEach { key ->
            assertFalse("清空后不得残留 $key", preferences.contains(key))
        }
    }

    @Test
    fun session_store_returns_null_for_missing_or_malformed_state() {
        val store = UpdateDownloadSessionStore(preferences)
        preferences.edit()
            .putString(UpdateDownloadSessionKeys.KEY_STATE, "in_progress")
            .commit()
        assertNull("缺少版本号视为无效会话", store.load())
        preferences.edit()
            .putString(UpdateDownloadSessionKeys.KEY_STATE, "bogus")
            .putString(UpdateDownloadSessionKeys.KEY_VERSION, "1.2.0")
            .commit()
        assertNull("未知状态视为无效会话", store.load())
    }

    @Test
    fun manager_restores_downloading_state_and_progress_from_session_and_temp_file() = runBlocking {
        val tempFile = UpdateDownloadFiles.tempFile(updatesDirectory, "1.2.0")
        updatesDirectory.mkdirs()
        tempFile.writeBytes(ByteArray(40))
        UpdateDownloadSessionStore(preferences).save(sampleSession())
        val source = CountingReleaseSource()

        val manager = UpdateManager(context, releaseSource = source)
        try {
            val restored = withTimeout(5_000L) {
                manager.state.first { it.downloading }
            }
            assertEquals("1.2.0", restored.availableVersionName)
            assertEquals(0.4f, restored.downloadProgress)
            assertFalse(restored.waitingForWifi)
            assertEquals("冷启动恢复会话不得重新探测", 0, source.calls)
        } finally {
            manager.release()
        }
    }

    @Test
    fun manager_clears_stale_session_when_temp_file_is_missing() = runBlocking {
        UpdateDownloadSessionStore(preferences).save(sampleSession())
        val manager = UpdateManager(context, releaseSource = CountingReleaseSource())
        try {
            withTimeout(5_000L) {
                while (UpdateDownloadSessionStore(preferences).load() != null) {
                    delay(10L)
                }
            }
            assertFalse("无临时文件的会话不得恢复为下载中", manager.state.value.downloading)
            assertNull(manager.state.value.availableVersionName)
        } finally {
            manager.release()
        }
    }

    @Test
    fun worker_resumes_active_session_without_probing_and_sends_if_range() = runBlocking {
        val tempFile = UpdateDownloadFiles.tempFile(updatesDirectory, "1.2.0")
        updatesDirectory.mkdirs()
        tempFile.writeBytes(ByteArray(40) { 1 })
        val session = sampleSession()
        UpdateDownloadSessionStore(preferences).save(session)
        val source = CountingReleaseSource(
            result = ReleaseInfo("9.9.9", "v9.9.9", "https://github.com/other.apk", "", ""),
        )
        val transport = FakeHttpTransport(
            listOf(
                FakeHttpResponse(
                    url = session.apkUrl,
                    statusCode = 206,
                    headers = mapOf(
                        "Content-Range" to "bytes 40-99/100",
                        "ETag" to "\"etag-1\"",
                    ),
                    body = ByteArray(60),
                ),
            ),
        )
        val manager = UpdateManager(
            context,
            releaseSource = source,
            downloader = UpdateDownloader(context, transport),
        )
        try {
            manager.backgroundDownload(requireUnmetered = true)
            assertEquals("会话进行中 + 临时文件存在时不得重新探测", 0, source.calls)
            val request = transport.requests.single()
            assertEquals(session.apkUrl, request.url)
            assertEquals("bytes=40-", request.headers["Range"])
            assertEquals("\"etag-1\"", request.headers["If-Range"])
        } finally {
            manager.release()
        }
    }

    @Test
    fun user_cancel_deletes_temp_and_clears_session() = runBlocking {
        ensureWorkManager()
        val tempFile = UpdateDownloadFiles.tempFile(updatesDirectory, "1.2.0")
        updatesDirectory.mkdirs()
        tempFile.writeBytes(ByteArray(40))
        val store = UpdateDownloadSessionStore(preferences)
        store.save(sampleSession())
        val manager = UpdateManager(context, releaseSource = CountingReleaseSource())
        try {
            withTimeout(5_000L) { manager.state.first { it.downloading } }
            val cleanupJob = manager.cancelWaitingDownload("1.2.0")
            assertNotNull(cleanupJob)
            cleanupJob?.join()
            assertFalse("用户明确取消必须删除临时文件", tempFile.exists())
            assertNull("用户明确取消必须清除下载会话", store.load())
            assertFalse(manager.state.value.downloading)
            assertEquals("1.2.0", preferences.getString("cancelled_version", null))
        } finally {
            manager.release()
        }
    }

    @Test
    fun system_stop_cancellation_keeps_temp_and_session_for_resume() = runBlocking {
        ensureWorkManager()
        val tempFile = UpdateDownloadFiles.tempFile(updatesDirectory, "1.2.0")
        updatesDirectory.mkdirs()
        tempFile.writeBytes(ByteArray(16) { 1 })
        val session = sampleSession()
        UpdateDownloadSessionStore(preferences).save(session)
        val input = ChunkedBlockingInputStream(ByteArray(16) { 2 })
        val transport = FakeHttpTransport(
            listOf(
                FakeHttpResponse(
                    url = session.apkUrl,
                    statusCode = 206,
                    headers = mapOf(
                        "Content-Range" to "bytes 16-99/100",
                        "ETag" to "\"etag-1\"",
                    ),
                    declaredContentLength = 84L,
                    inputStreamFactory = { input },
                ),
            ),
        )
        val source = CountingReleaseSource()
        val manager = UpdateManager(
            context,
            releaseSource = source,
            downloader = UpdateDownloader(context, transport),
        )
        try {
            withTimeout(5_000L) { manager.state.first { it.downloading } }
            val job = launch(Dispatchers.Default) {
                runCatching { manager.backgroundDownload(requireUnmetered = true) }
            }
            assertTrue("下载应写入部分内容后阻塞", input.reachedBlock.await(5, TimeUnit.SECONDS))
            job.cancelAndJoin()
            assertEquals("系统停止不得重新探测", 0, source.calls)
            assertTrue("系统停止/协程取消必须保留断点临时文件", tempFile.exists())
            assertEquals(
                "系统停止后会话仍为进行中以便续传",
                UpdateDownloadSessionState.IN_PROGRESS,
                UpdateDownloadSessionStore(preferences).load()?.state,
            )
            assertFalse(manager.state.value.downloading)
        } finally {
            manager.release()
        }
    }

    @Test
    fun cold_start_does_not_cancel_active_download_notification() = runBlocking {
        val application = context as Application
        shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val notificationManager = context.getSystemService(NotificationManager::class.java)
        ensureUpdateNotificationChannel(context)
        notificationManager.notify(
            UPDATE_NOTIFICATION_ID,
            buildUpdateNotification(context, downloadingNotificationSpec("0.9.0", 0.1f)),
        )
        val tempFile = UpdateDownloadFiles.tempFile(updatesDirectory, "1.2.0")
        updatesDirectory.mkdirs()
        tempFile.writeBytes(ByteArray(40))
        UpdateDownloadSessionStore(preferences).save(sampleSession())

        val manager = UpdateManager(context, releaseSource = CountingReleaseSource())
        try {
            withTimeout(5_000L) {
                while (notificationManager.activeNotifications.none { it.id == UPDATE_NOTIFICATION_ID }) {
                    delay(10L)
                }
            }
            val active = notificationManager.activeNotifications.first { it.id == UPDATE_NOTIFICATION_ID }
            val title = active.notification.extras.getCharSequence("android.title")?.toString().orEmpty()
            assertTrue("进行中会话恢复后通知应展示目标版本 title=$title", title.contains("1.2.0"))
        } finally {
            manager.release()
        }
    }

    @Test
    fun cold_start_clears_residual_notification_when_no_active_session() = runBlocking {
        val application = context as Application
        shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val notificationManager = context.getSystemService(NotificationManager::class.java)
        ensureUpdateNotificationChannel(context)
        notificationManager.notify(
            UPDATE_NOTIFICATION_ID,
            buildUpdateNotification(context, downloadingNotificationSpec("0.9.0", 0.1f)),
        )
        val manager = UpdateManager(context, releaseSource = CountingReleaseSource())
        try {
            withTimeout(5_000L) {
                while (notificationManager.activeNotifications.any { it.id == UPDATE_NOTIFICATION_ID }) {
                    delay(10L)
                }
            }
            assertTrue(
                "无活动会话时冷启动应清理残留通知",
                notificationManager.activeNotifications.none { it.id == UPDATE_NOTIFICATION_ID },
            )
        } finally {
            manager.release()
        }
    }
}
