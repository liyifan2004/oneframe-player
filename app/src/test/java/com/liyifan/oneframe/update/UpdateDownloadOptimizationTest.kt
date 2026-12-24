/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config）、ApplicationProvider、kotlinx.coroutines.runBlocking、java.io.File、主源码 update（UpdateDownloader、UpdateTransferRequest 不直接使用、UpdateDownloadSession、UpdateDownloadSessionStore、UpdateDownloadSessionState、UpdateDownloadFiles、UpdateDownloadException、UpdateErrorKind、UpdateVerification）与测试替身 FakeHttpTransport/FakeHttpResponse
[OUTPUT]: 导出 UpdateDownloadOptimizationTest（指数退避带上限、CDN 直链失效判定、失败后自动重试并从断点续传、优先复用 302 后的 release-assets 直链、直链失效回退 github.com 原始地址、CDN 直链下载仍执行 APK 校验、release-assets 域名在白名单内，7 个用例）
[POS]: test/update 的国内网络下载优化测试。锁定 C4 重试退避与续传真实生效、CDN 直链优先与失效回退，以及安全校验与白名单不降低。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.update

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.testing.KotlinSourceScanner
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
class UpdateDownloadOptimizationTest {
    private lateinit var context: Context
    private val release = ReleaseInfo(
        versionName = "1.2.0",
        tagName = "v1.2.0",
        apkUrl = "https://github.com/liyifan2004/oneframe-player/releases/download/v1.2.0/app-release.apk",
        releaseNotes = "",
        releaseUrl = "https://github.com/liyifan2004/oneframe-player/releases/tag/v1.2.0",
    )
    private val cdnUrl = "https://release-assets.githubusercontent.com/github-production-release-asset/app-release.apk?sig=1"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        File(context.filesDir, UpdateDownloader.UPDATES_DIRECTORY).deleteRecursively()
    }

    private fun updatesDirectory(): File = File(context.filesDir, UpdateDownloader.UPDATES_DIRECTORY)

    private fun testDownloader(
        transport: UpdateHttpTransport,
        onValidate: (File, String) -> Unit = { _, _ -> },
        onSleep: (Long) -> Unit = {},
    ): UpdateDownloader = UpdateDownloader(
        context = context,
        transport = transport,
        apkValidator = { file, version -> onValidate(file, version) },
        sleep = { millis -> onSleep(millis) },
    )

    @Test
    fun retry_backoff_is_exponential_and_capped() {
        assertEquals(1_000L, UpdateDownloader.retryDelayMs(attempt = 1))
        assertEquals(2_000L, UpdateDownloader.retryDelayMs(attempt = 2))
        assertEquals(4_000L, UpdateDownloader.retryDelayMs(attempt = 3))
        assertEquals(8_000L, UpdateDownloader.retryDelayMs(attempt = 4))
        assertEquals("达到上限后不再增长", 8_000L, UpdateDownloader.retryDelayMs(attempt = 5))
        assertEquals("非法次数按首次处理", 1_000L, UpdateDownloader.retryDelayMs(attempt = 0))
        assertEquals("负次数按首次处理", 1_000L, UpdateDownloader.retryDelayMs(attempt = -3))
        assertEquals(3_000L, UpdateDownloader.retryDelayMs(attempt = 3, baseMs = 1_500L, maxMs = 3_000L))
    }

    @Test
    fun resolved_cdn_link_expiry_is_detected_for_auth_and_missing_statuses() {
        listOf("400", "401", "403", "404", "410").forEach { code ->
            assertTrue(
                "HTTP $code 应判定为 CDN 直链失效",
                UpdateDownloader.isResolvedAssetLinkExpired(
                    UpdateDownloadException(UpdateErrorKind.DOWNLOAD_HTTP_STATUS, "HTTP $code", detail = code),
                ),
            )
        }
        listOf("408", "429", "500", "503").forEach { code ->
            assertFalse(
                "HTTP $code 属于可重试状态，不得当作直链失效",
                UpdateDownloader.isResolvedAssetLinkExpired(
                    UpdateDownloadException(UpdateErrorKind.DOWNLOAD_HTTP_STATUS, "HTTP $code", detail = code),
                ),
            )
        }
        assertFalse(UpdateDownloader.isResolvedAssetLinkExpired(java.io.IOException("timeout")))
        assertFalse(
            UpdateDownloader.isResolvedAssetLinkExpired(
                UpdateDownloadException(UpdateErrorKind.SIGNATURE_MISMATCH, "签名不一致"),
            ),
        )
    }

    @Test
    fun download_retries_after_interruption_with_range_and_backoff() {
        // 第一次响应声明 100 字节但只给出 40 字节即 EOF：抛可重试 IOException 并保留 40 字节断点。
        val firstBody = ByteArray(40) { 1 }
        val secondBody = ByteArray(60) { 2 }
        val transport = FakeHttpTransport(
            listOf(
                FakeHttpResponse(
                    url = release.apkUrl,
                    statusCode = 200,
                    headers = mapOf("ETag" to "\"etag-1\""),
                    body = firstBody,
                    declaredContentLength = 100L,
                ),
                FakeHttpResponse(
                    url = release.apkUrl,
                    statusCode = 206,
                    headers = mapOf(
                        "Content-Range" to "bytes 40-99/100",
                        "ETag" to "\"etag-1\"",
                    ),
                    body = secondBody,
                ),
            ),
        )
        val sleeps = mutableListOf<Long>()
        val validated = mutableListOf<Pair<ByteArray, String>>()
        val downloader = testDownloader(
            transport = transport,
            onValidate = { file, version -> validated += file.readBytes() to version },
            onSleep = { sleeps += it },
        )
        val target = runBlocking { downloader.download(release) }
        assertEquals("首次失败后按指数退避等待 1 秒", listOf(1_000L), sleeps)
        assertEquals(2, transport.requests.size)
        assertTrue("第一次请求从头开始不带 Range", transport.requests[0].headers.isEmpty())
        assertEquals("第二次从断点续传", "bytes=40-", transport.requests[1].headers["Range"])
        assertEquals("断点续传携带 If-Range 校验子", "\"etag-1\"", transport.requests[1].headers["If-Range"])
        assertArrayEquals(firstBody + secondBody, target.readBytes())
        assertEquals("下载完成仍调用 APK 校验", listOf(release.versionName), validated.map { it.second })
        assertArrayEquals("校验读取到完整 100 字节更新包", firstBody + secondBody, validated.single().first)
    }

    @Test
    fun cdn_direct_link_after_redirect_is_reused_for_next_download() {
        val body = ByteArray(100) { (it + 3).toByte() }
        val transport = FakeHttpTransport(
            listOf(
                FakeHttpResponse(
                    url = release.apkUrl,
                    statusCode = 302,
                    headers = mapOf("Location" to cdnUrl),
                ),
                FakeHttpResponse(url = cdnUrl, statusCode = 200, body = body),
                FakeHttpResponse(url = cdnUrl, statusCode = 200, body = body),
            ),
        )
        val downloader = testDownloader(transport = transport, onSleep = {})
        runBlocking { downloader.download(release) }
        assertEquals(
            "首次下载先走 github.com 再跳转 CDN",
            listOf(release.apkUrl, cdnUrl),
            transport.requests.take(2).map { it.url },
        )
        runBlocking { downloader.download(release) }
        assertEquals(
            "同进程后续下载直接命中 302 后的 CDN 直链，省去 github.com 往返",
            cdnUrl,
            transport.requests[2].url,
        )
    }

    @Test
    fun expired_cdn_direct_link_falls_back_to_canonical_github_url() {
        val body = ByteArray(100) { (it + 5).toByte() }
        val transport = FakeHttpTransport(
            listOf(
                FakeHttpResponse(url = release.apkUrl, statusCode = 302, headers = mapOf("Location" to cdnUrl)),
                FakeHttpResponse(url = cdnUrl, statusCode = 200, body = body),
                FakeHttpResponse(url = cdnUrl, statusCode = 403),
                FakeHttpResponse(url = release.apkUrl, statusCode = 200, body = body),
            ),
        )
        val sleeps = mutableListOf<Long>()
        val downloader = testDownloader(transport = transport, onSleep = { sleeps += it })
        runBlocking { downloader.download(release) }
        val result = runBlocking { downloader.download(release) }
        assertEquals("签名直链 403 后立即回退 github.com 原始地址重试", 4, transport.requests.size)
        assertEquals(cdnUrl, transport.requests[2].url)
        assertEquals(release.apkUrl, transport.requests[3].url)
        assertEquals("直链失效回退不额外等待退避", emptyList<Long>(), sleeps)
        assertArrayEquals(body, result.readBytes())
    }

    @Test
    fun cdn_direct_link_download_still_runs_apk_signature_validation() {
        val body = ByteArray(100) { 7 }
        val transport = FakeHttpTransport(
            listOf(
                FakeHttpResponse(url = release.apkUrl, statusCode = 302, headers = mapOf("Location" to cdnUrl)),
                FakeHttpResponse(url = cdnUrl, statusCode = 200, body = body),
            ),
        )
        var validationCalls = 0
        val downloader = testDownloader(
            transport = transport,
            onValidate = { _, _ ->
                validationCalls++
                throw UpdateDownloadException(UpdateErrorKind.SIGNATURE_MISMATCH, "更新包签名与应用不一致")
            },
            onSleep = {},
        )
        try {
            runBlocking { downloader.download(release) }
            fail("签名校验失败必须中止下载")
        } catch (error: UpdateDownloadException) {
            assertEquals(UpdateErrorKind.SIGNATURE_MISMATCH, error.kind)
        }
        assertEquals("CDN 直链下载后仍执行完整 APK 校验", 1, validationCalls)
        assertFalse(
            "校验失败不得生成可安装目标包",
            UpdateDownloadFiles.targetFile(updatesDirectory(), release.versionName).exists(),
        )
        assertFalse(
            "校验失败必须删除损坏临时文件",
            UpdateDownloadFiles.tempFile(updatesDirectory(), release.versionName).exists(),
        )
    }

    @Test
    fun release_assets_host_is_allowed_and_production_uses_apk_verifier() {
        assertTrue(
            "release-assets.githubusercontent.com 属于既有 githubusercontent 白名单",
            UpdateVerification.isAllowedDownloadUrl(cdnUrl),
        )
        val source = File(
            KotlinSourceScanner.resolveMainJavaDir(File(System.getProperty("user.dir") ?: ".")),
            "com/liyifan/oneframe/update/UpdateDownloader.kt",
        ).readText(Charsets.UTF_8)
        assertTrue(
            "生产校验器仍为 UpdateApkVerifier.validate（包名/versionCode/versionName/签名 SHA-256 不降级）",
            source.contains("UpdateApkVerifier(context.applicationContext).validate(file, versionName)"),
        )
    }
}
