/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、Config）、Application/Context/SharedPreferences、UpdateManager 测试注入、UpdateTestFakes CountingReleaseSource/FakeHttpTransport、GitHubReleaseSource.resolveLatestReleaseResponse、UpdateErrorPolicy.isCheckErrorKind/classifyCheckFailure、kotlinx.coroutines（CompletableDeferred、runBlocking、withTimeout、flow.first）与 java.io.File/java.io.IOException/java.net（SocketTimeoutException、UnknownHostException）
[OUTPUT]: 导出 UpdateCheckFailureTest（G-28 检查更新失败行为测试：网络不可达/超时/解析失败与 HTTP/跳转异常统一归类为检查失败；manualCheck 立即进入检查中；失败后写入结构化错误且保留旧 lastCheckedAtMs，不落回已是最新版本；GitHubReleaseSource 响应解析对非 3xx、缺 Location、无 tag 地址抛 IOException；检查失败类错误判定矩阵，5 个用例）
[POS]: test/update 的 Q9 G-28 断网与弱网检查更新行为测试。锁定手动检查失败必须进入明确错误态而不是显示已是最新版本。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.update

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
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
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class UpdateCheckFailureTest {
    private lateinit var context: Context
    private lateinit var preferences: SharedPreferences
    private lateinit var updatesDirectory: File
    private var manager: UpdateManager? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        preferences = context.getSharedPreferences(UpdateDownloadSessionKeys.PREFERENCES_NAME, Context.MODE_PRIVATE)
        preferences.edit().clear().commit()
        updatesDirectory = File(context.filesDir, UpdateDownloader.UPDATES_DIRECTORY)
        updatesDirectory.deleteRecursively()
        updatesDirectory.mkdirs()
    }

    @After
    fun tearDown() {
        manager?.release()
        manager = null
        preferences.edit().clear().commit()
        updatesDirectory.deleteRecursively()
    }

    private fun failingManager(error: Exception): UpdateManager {
        val created = UpdateManager(
            context = context,
            releaseSource = object : UpdateReleaseSource {
                override suspend fun fetchLatest(): ReleaseInfo? = throw error
            },
            downloader = UpdateDownloader(context, FakeHttpTransport(emptyList())),
        )
        manager = created
        return created
    }

    private fun awaitState(manager: UpdateManager, predicate: (UpdateUiState) -> Boolean) = runBlocking {
        withTimeout(5_000L) {
            manager.state.first(predicate)
        }
    }

    @Test
    fun network_unreachable_maps_to_check_failure_error_state() {
        val created = failingManager(UnknownHostException("no dns"))
        awaitState(created) { it.currentVersionName.isNotEmpty() }
        created.manualCheck()
        val state = awaitState(created) { it.hasError && !it.checking }
        assertEquals(UpdateErrorKind.NETWORK_UNAVAILABLE, state.errorKind)
        assertTrue(isCheckErrorKind(state.errorKind))
        assertFalse(state.checking)
        assertTrue(state.hasError)
    }

    @Test
    fun timeout_and_generic_io_failures_map_to_check_failure_error_state() {
        listOf(
            SocketTimeoutException("timeout") to UpdateErrorKind.CHECK_TIMEOUT,
            ConnectException("refused") to UpdateErrorKind.CONNECT_SERVER_FAILED,
            IOException("GitHub 跳转地址无法解析") to UpdateErrorKind.CHECK_FAILED,
        ).forEach { (error, expectedKind) ->
            manager?.release()
            manager = null
            val created = failingManager(error)
            awaitState(created) { it.currentVersionName.isNotEmpty() }
            created.manualCheck()
            val state = awaitState(created) { it.hasError && !it.checking }
            assertEquals("$error 应归类为检查失败", expectedKind, state.errorKind)
            assertTrue(isCheckErrorKind(state.errorKind))
        }
    }

    @Test
    fun manual_check_enters_checking_immediately_and_preserves_error_after_previous_success() = runBlocking {
        val gate = CompletableDeferred<ReleaseInfo?>()
        var calls = 0
        val created = UpdateManager(
            context = context,
            releaseSource = object : UpdateReleaseSource {
                override suspend fun fetchLatest(): ReleaseInfo? {
                    calls++
                    if (calls == 1) return null
                    return gate.await()
                }
            },
            downloader = UpdateDownloader(context, FakeHttpTransport(emptyList())),
        )
        manager = created
        awaitState(created) { it.currentVersionName.isNotEmpty() }
        created.manualCheck()
        val afterSuccess = awaitState(created) { !it.checking && it.lastCheckedAtMs != null && !it.hasError }
        val firstCheckedAt = afterSuccess.lastCheckedAtMs
        assertNotNull("首次成功检查后记录最近检查时间", firstCheckedAt)

        created.manualCheck()
        assertTrue("点击检查更新必须同步进入检查中状态", created.state.value.checking)
        awaitState(created) { it.checking }
        gate.completeExceptionally(SocketTimeoutException("timeout"))
        val failed = awaitState(created) { it.hasError && !it.checking }
        assertEquals(UpdateErrorKind.CHECK_TIMEOUT, failed.errorKind)
        assertEquals("失败不得覆盖上次成功检查时间", firstCheckedAt, failed.lastCheckedAtMs)
        assertTrue("失败态优先于已是最新版本", failed.hasError)
        assertFalse(isCheckErrorKind(UpdateErrorKind.DOWNLOAD_FAILED))
        assertFalse(isCheckErrorKind(UpdateErrorKind.SIGNATURE_MISMATCH))
        assertNull(UpdateErrorPolicy.classifyCheckFailure(UnknownHostException()).detail)
    }

    @Test
    fun release_response_parse_failures_throw_instead_of_claiming_up_to_date() {
        val ok = GitHubReleaseSource.resolveLatestReleaseResponse(
            statusCode = 302,
            location = "https://github.com/liyifan2004/oneframe-player/releases/tag/v0.11.47",
        )
        assertEquals("0.11.47", ok.versionName)

        listOf(
            200 to "https://github.com/liyifan2004/oneframe-player/releases/tag/v0.11.47",
            404 to "https://github.com/liyifan2004/oneframe-player/releases/tag/v0.11.47",
            500 to null,
            302 to null,
            302 to "",
            302 to "https://github.com/liyifan2004/oneframe-player/releases",
            302 to "https://github.com/liyifan2004/oneframe-player/releases/tag/",
        ).forEach { (status, location) ->
            val failed = runCatching {
                GitHubReleaseSource.resolveLatestReleaseResponse(statusCode = status, location = location)
            }
            assertTrue(
                "HTTP $status / Location=$location 必须作为检查失败抛 IOException 而不是返回已是最新",
                failed.exceptionOrNull() is IOException,
            )
        }
    }

    @Test
    fun check_error_kind_matrix_is_limited_to_check_failures() {
        listOf(
            UpdateErrorKind.NETWORK_UNAVAILABLE,
            UpdateErrorKind.CHECK_TIMEOUT,
            UpdateErrorKind.CONNECT_SERVER_FAILED,
            UpdateErrorKind.CHECK_FAILED,
        ).forEach { kind ->
            assertTrue("$kind 必须归为检查失败类错误", isCheckErrorKind(kind))
        }
        listOf(
            null,
            UpdateErrorKind.DOWNLOAD_FAILED,
            UpdateErrorKind.DOWNLOAD_TIMEOUT,
            UpdateErrorKind.DOWNLOAD_HTTP_STATUS,
            UpdateErrorKind.SIGNATURE_MISMATCH,
            UpdateErrorKind.OPEN_PERMISSION_SETTINGS_FAILED,
        ).forEach { kind ->
            assertFalse("$kind 不得归为检查失败类错误", isCheckErrorKind(kind))
        }
    }
}
