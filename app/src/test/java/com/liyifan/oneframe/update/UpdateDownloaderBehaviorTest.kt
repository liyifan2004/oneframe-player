/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config）、androidx.test.core.app.ApplicationProvider、kotlinx.coroutines（runBlocking、launch、cancelAndJoin、Dispatchers）、java.io.File、java.util.concurrent.TimeUnit 与主源码 update（UpdateDownloader、UpdateTransferRequest、UpdateDownloadFiles、UpdateDownloadException、UpdateErrorKind）及测试替身
[OUTPUT]: 导出 UpdateDownloaderBehaviorTest（假 HTTP 传输层驱动的续传 Range/If-Range 请求、206 追加、200 截断重写、206 不一致与 416/412 从头重下且只重启一次、416 已下完直接完成、期望总长校验失败删除临时文件、取消保留断点临时文件）
[POS]: test/update 的下载器行为测试。用可注入假连接与假响应验证断点续传协议与临时文件生命周期，不起真实网络。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.update

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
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
import java.nio.file.Files
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
class UpdateDownloaderBehaviorTest {
    private lateinit var context: Context
    private val release = ReleaseInfo(
        versionName = "1.2.0",
        tagName = "v1.2.0",
        apkUrl = "https://github.com/liyifan2004/oneframe-player/releases/download/v1.2.0/app-release.apk",
        releaseNotes = "",
        releaseUrl = "https://github.com/liyifan2004/oneframe-player/releases/tag/v1.2.0",
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        File(context.filesDir, UpdateDownloader.UPDATES_DIRECTORY).deleteRecursively()
    }

    @After
    fun tearDown() {
        File(context.filesDir, UpdateDownloader.UPDATES_DIRECTORY).deleteRecursively()
    }

    private fun tempDirectory(): File = Files.createTempDirectory("update-downloader-test").toFile()

    private fun transferRequest(
        destination: File,
        resumeValidator: String = "",
        expectedTotalBytes: Long = 0L,
        onProgress: (Long, Long) -> Unit = { _, _ -> },
        onMetadata: (Long, String) -> Unit = { _, _ -> },
    ): UpdateTransferRequest = UpdateTransferRequest(
        apkUrl = release.apkUrl,
        destination = destination,
        resumeValidator = resumeValidator,
        expectedTotalBytes = expectedTotalBytes,
        onProgress = onProgress,
        onResponseMetadata = onMetadata,
    )

    @Test
    fun resume_request_sends_range_and_if_range_and_appends_partial_body() {
        val directory = tempDirectory()
        try {
            val destination = File(directory, "download-1.2.0.tmp")
            val prefix = ByteArray(40) { 1 }
            destination.writeBytes(prefix)
            val appended = ByteArray(60) { (it + 100).toByte() }
            val transport = FakeHttpTransport(
                listOf(
                    FakeHttpResponse(
                        url = release.apkUrl,
                        statusCode = 206,
                        headers = mapOf(
                            "Content-Range" to "bytes 40-99/100",
                            "ETag" to "\"etag-1\"",
                        ),
                        body = appended,
                    ),
                ),
            )
            val metadata = mutableListOf<Pair<Long, String>>()
            val progress = mutableListOf<Pair<Long, Long>>()
            val downloader = UpdateDownloader(context, transport)
            val result = runBlocking {
                downloader.transferToFile(
                    transferRequest(
                        destination = destination,
                        resumeValidator = "\"etag-1\"",
                        expectedTotalBytes = 100L,
                        onProgress = { downloaded, total -> progress += downloaded to total },
                        onMetadata = { total, validator -> metadata += total to validator },
                    ),
                )
            }
            assertEquals(100L, result.expectedTotalBytes)
            assertEquals("\"etag-1\"", result.resumeValidator)
            val request = transport.requests.single()
            assertEquals("bytes=40-", request.headers["Range"])
            assertEquals("\"etag-1\"", request.headers["If-Range"])
            assertArrayEquals(prefix + appended, destination.readBytes())
            assertTrue(metadata.contains(100L to "\"etag-1\""))
            assertEquals(100L to 100L, progress.last())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun full_body_response_truncates_and_rewrites_existing_temp_file() {
        val directory = tempDirectory()
        try {
            val destination = File(directory, "download-1.2.0.tmp")
            destination.writeBytes(ByteArray(40) { 9 })
            val body = ByteArray(100) { (it + 3).toByte() }
            val transport = FakeHttpTransport(
                listOf(
                    FakeHttpResponse(
                        url = release.apkUrl,
                        statusCode = 200,
                        headers = mapOf("ETag" to "\"fresh\""),
                        body = body,
                    ),
                ),
            )
            val metadata = mutableListOf<Pair<Long, String>>()
            val result = runBlocking {
                UpdateDownloader(context, transport).transferToFile(
                    transferRequest(
                        destination = destination,
                        resumeValidator = "\"stale\"",
                        expectedTotalBytes = 100L,
                        onMetadata = { total, validator -> metadata += total to validator },
                    ),
                )
            }
            assertEquals(100L, result.expectedTotalBytes)
            assertEquals("\"fresh\"", result.resumeValidator)
            assertEquals("bytes=40-", transport.requests.single().headers["Range"])
            assertArrayEquals(body, destination.readBytes())
            assertTrue(metadata.contains(100L to "\"fresh\""))
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun mismatched_206_restarts_from_scratch_once_then_succeeds() {
        val directory = tempDirectory()
        try {
            val destination = File(directory, "download-1.2.0.tmp")
            destination.writeBytes(ByteArray(40) { 9 })
            val freshBody = ByteArray(100) { (it + 7).toByte() }
            val transport = FakeHttpTransport(
                listOf(
                    FakeHttpResponse(
                        url = release.apkUrl,
                        statusCode = 206,
                        headers = mapOf("Content-Range" to "bytes 0-99/100"),
                        body = ByteArray(100),
                    ),
                    FakeHttpResponse(url = release.apkUrl, statusCode = 200, body = freshBody),
                ),
            )
            val metadata = mutableListOf<Pair<Long, String>>()
            val result = runBlocking {
                UpdateDownloader(context, transport).transferToFile(
                    transferRequest(
                        destination = destination,
                        resumeValidator = "\"old\"",
                        expectedTotalBytes = 100L,
                        onMetadata = { total, validator -> metadata += total to validator },
                    ),
                )
            }
            assertEquals(100L, result.expectedTotalBytes)
            assertEquals(2, transport.requests.size)
            assertEquals("bytes=40-", transport.requests[0].headers["Range"])
            assertTrue("从头重下的请求不得携带 Range 或 If-Range", transport.requests[1].headers.isEmpty())
            assertTrue(metadata.first() == (0L to ""))
            assertArrayEquals(freshBody, destination.readBytes())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun repeated_inconsistent_206_fails_after_single_restart() {
        val directory = tempDirectory()
        try {
            val destination = File(directory, "download-1.2.0.tmp")
            destination.writeBytes(ByteArray(40) { 9 })
            val transport = FakeHttpTransport(
                listOf(
                    FakeHttpResponse(
                        url = release.apkUrl,
                        statusCode = 206,
                        headers = mapOf("Content-Range" to "bytes 0-99/100"),
                        body = ByteArray(100),
                    ),
                    FakeHttpResponse(
                        url = release.apkUrl,
                        statusCode = 206,
                        headers = mapOf("Content-Range" to "bytes 50-99/100"),
                        body = ByteArray(50),
                    ),
                ),
            )
            try {
                runBlocking {
                    UpdateDownloader(context, transport).transferToFile(
                        transferRequest(destination = destination),
                    )
                }
                fail("连续不一致的 206 必须失败而不是无限重下")
            } catch (error: UpdateDownloadException) {
                assertEquals(UpdateErrorKind.DOWNLOAD_HTTP_STATUS, error.kind)
                assertEquals("206", error.detail)
            }
            assertEquals("只允许从头重启一次", 2, transport.requests.size)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun range_not_satisfiable_with_complete_local_file_skips_body_and_completes() {
        val directory = tempDirectory()
        try {
            val destination = File(directory, "download-1.2.0.tmp")
            val complete = ByteArray(100) { (it + 5).toByte() }
            destination.writeBytes(complete)
            val transport = FakeHttpTransport(
                listOf(
                    FakeHttpResponse(
                        url = release.apkUrl,
                        statusCode = 416,
                        headers = mapOf("Content-Range" to "bytes */100"),
                    ),
                ),
            )
            val metadata = mutableListOf<Pair<Long, String>>()
            val progress = mutableListOf<Pair<Long, Long>>()
            val result = runBlocking {
                UpdateDownloader(context, transport).transferToFile(
                    transferRequest(
                        destination = destination,
                        resumeValidator = "\"etag-1\"",
                        expectedTotalBytes = 100L,
                        onProgress = { downloaded, total -> progress += downloaded to total },
                        onMetadata = { total, validator -> metadata += total to validator },
                    ),
                )
            }
            assertEquals(100L, result.expectedTotalBytes)
            assertEquals("\"etag-1\"", result.resumeValidator)
            assertEquals(1, transport.requests.size)
            assertEquals("bytes=100-", transport.requests.single().headers["Range"])
            assertEquals(listOf(100L to 100L), progress)
            assertTrue(metadata.contains(100L to "\"etag-1\""))
            assertArrayEquals(complete, destination.readBytes())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun range_not_satisfiable_and_precondition_failed_restart_from_scratch() {
        for (statusCode in listOf(416, 412)) {
            val directory = tempDirectory()
            try {
                val destination = File(directory, "download-1.2.0.tmp")
                destination.writeBytes(ByteArray(40) { 9 })
                val freshBody = ByteArray(100) { (it + 11).toByte() }
                val firstHeaders = if (statusCode == 416) {
                    mapOf("Content-Range" to "bytes */100")
                } else {
                    emptyMap()
                }
                val transport = FakeHttpTransport(
                    listOf(
                        FakeHttpResponse(url = release.apkUrl, statusCode = statusCode, headers = firstHeaders),
                        FakeHttpResponse(url = release.apkUrl, statusCode = 200, body = freshBody),
                    ),
                )
                val result = runBlocking {
                    UpdateDownloader(context, transport).transferToFile(
                        transferRequest(
                            destination = destination,
                            resumeValidator = "\"old\"",
                        ),
                    )
                }
                assertEquals(100L, result.expectedTotalBytes)
                assertEquals(2, transport.requests.size)
                assertTrue(
                    "状态码 $statusCode 后重下请求不得携带 Range/If-Range",
                    transport.requests[1].headers.isEmpty(),
                )
                assertArrayEquals(freshBody, destination.readBytes())
            } finally {
                directory.deleteRecursively()
            }
        }
    }

    @Test
    fun expected_total_mismatch_fails_validation_and_deletes_temp_file() {
        val transport = FakeHttpTransport(
            listOf(
                FakeHttpResponse(
                    url = release.apkUrl,
                    statusCode = 200,
                    headers = mapOf("Content-Length" to "100"),
                    body = ByteArray(50),
                    declaredContentLength = 100L,
                ),
            ),
        )
        val downloader = UpdateDownloader(context, transport)
        val updatesDirectory = File(context.filesDir, UpdateDownloader.UPDATES_DIRECTORY)
        val tempFile = UpdateDownloadFiles.tempFile(updatesDirectory, release.versionName)
        try {
            try {
                runBlocking { downloader.download(release) }
                fail("长度与期望总长不一致必须按校验失败处理")
            } catch (error: UpdateDownloadException) {
                assertEquals(UpdateErrorKind.DOWNLOAD_APK_EMPTY, error.kind)
            }
            assertFalse("校验失败必须删除损坏临时文件", tempFile.exists())
            assertFalse(UpdateDownloadFiles.targetFile(updatesDirectory, release.versionName).exists())
            assertEquals(1, transport.requests.size)
        } finally {
            updatesDirectory.deleteRecursively()
        }
    }

    @Test
    fun cancellation_keeps_partial_temp_file_for_resume() {
        val partialPrefix = ByteArray(16) { 4 }
        val input = ChunkedBlockingInputStream(partialPrefix)
        val transport = FakeHttpTransport(
            listOf(
                FakeHttpResponse(
                    url = release.apkUrl,
                    statusCode = 200,
                    headers = mapOf("Content-Length" to "100"),
                    declaredContentLength = 100L,
                    inputStreamFactory = { input },
                ),
            ),
        )
        val downloader = UpdateDownloader(context, transport)
        val updatesDirectory = File(context.filesDir, UpdateDownloader.UPDATES_DIRECTORY)
        val tempFile = UpdateDownloadFiles.tempFile(updatesDirectory, release.versionName)
        try {
            runBlocking {
                val job = launch(Dispatchers.Default) {
                    runCatching { downloader.download(release) }
                }
                assertTrue("下载应写入部分内容后阻塞", input.reachedBlock.await(5, TimeUnit.SECONDS))
                job.cancelAndJoin()
            }
            assertTrue("取消或系统停止必须保留断点临时文件", tempFile.exists())
            assertTrue("临时文件必须保留已写入的部分字节", tempFile.length() > 0L)
            assertTrue(tempFile.length() < 100L)
        } finally {
            updatesDirectory.deleteRecursively()
        }
    }
}
