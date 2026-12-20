/*
[INPUT]: 依赖 JUnit 4 与主源码 update（UpdateResumeRules、UpdateResumeDecision、UpdateDownloadFiles）
[OUTPUT]: 导出 UpdateDownloadSessionRulesTest（续传请求头 Range/If-Range 构造、206/200/416/412 响应分类矩阵、期望总长与校验子解析、长度一致性判定与进度计算、版本 tag 白名单清洗与确定性回退名测试）
[POS]: test/update 的下载会话与断点续传纯规则单元测试。锁定续传安全决策与远程 tag 文件名清洗，不依赖 Android 运行时或真实网络。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class UpdateDownloadSessionRulesTest {
    @Test
    fun resume_headers_include_range_and_if_range_only_when_needed() {
        assertTrue(UpdateResumeRules.buildResumeHeaders(localBytes = 0L, validator = "\"etag\"").isEmpty())
        assertEquals(
            mapOf("Range" to "bytes=40-"),
            UpdateResumeRules.buildResumeHeaders(localBytes = 40L, validator = ""),
        )
        assertEquals(
            mapOf("Range" to "bytes=40-"),
            UpdateResumeRules.buildResumeHeaders(localBytes = 40L, validator = "   "),
        )
        assertEquals(
            mapOf("Range" to "bytes=40-", "If-Range" to "\"etag-1\""),
            UpdateResumeRules.buildResumeHeaders(localBytes = 40L, validator = " \"etag-1\" "),
        )
        assertEquals(
            mapOf("Range" to "bytes=1024-", "If-Range" to "Wed, 21 Oct 2015 07:28:00 GMT"),
            UpdateResumeRules.buildResumeHeaders(
                localBytes = 1024L,
                validator = "Wed, 21 Oct 2015 07:28:00 GMT",
            ),
        )
    }

    @Test
    fun response_classification_covers_206_200_416_412_and_inconsistency() {
        assertEquals(
            UpdateResumeDecision.Append,
            UpdateResumeRules.classifyResponse(206, "bytes 100-999/1000", localBytes = 100L),
        )
        assertEquals(
            UpdateResumeDecision.Append,
            UpdateResumeRules.classifyResponse(206, "bytes 0-99/100", localBytes = 0L),
        )
        assertEquals(
            "206 起点不一致必须从头重下",
            UpdateResumeDecision.RestartFromScratch,
            UpdateResumeRules.classifyResponse(206, "bytes 50-999/1000", localBytes = 100L),
        )
        assertEquals(
            "206 总长小于本地长度必须从头重下",
            UpdateResumeDecision.RestartFromScratch,
            UpdateResumeRules.classifyResponse(206, "bytes 100-149/50", localBytes = 100L),
        )
        assertEquals(
            "206 缺少 Content-Range 必须从头重下",
            UpdateResumeDecision.RestartFromScratch,
            UpdateResumeRules.classifyResponse(206, null, localBytes = 100L),
        )
        assertEquals(
            "200 必须截断重写",
            UpdateResumeDecision.FullBody,
            UpdateResumeRules.classifyResponse(200, null, localBytes = 100L),
        )
        assertEquals(
            "416 且本地长度等于总长时视为已下完",
            UpdateResumeDecision.AlreadyComplete,
            UpdateResumeRules.classifyResponse(416, "bytes */1000", localBytes = 1000L),
        )
        assertEquals(
            "416 但本地长度不等时从头重下",
            UpdateResumeDecision.RestartFromScratch,
            UpdateResumeRules.classifyResponse(416, "bytes */1000", localBytes = 500L),
        )
        assertEquals(
            "416 缺少总长时从头重下",
            UpdateResumeDecision.RestartFromScratch,
            UpdateResumeRules.classifyResponse(416, null, localBytes = 500L),
        )
        assertEquals(
            "412 校验子失效时从头重下",
            UpdateResumeDecision.RestartFromScratch,
            UpdateResumeRules.classifyResponse(412, null, localBytes = 500L),
        )
        for (statusCode in listOf(201, 302, 404, 500)) {
            assertEquals(
                "未知或未处理状态码 $statusCode 不得映射为 FullBody",
                UpdateResumeDecision.Unsupported,
                UpdateResumeRules.classifyResponse(statusCode, null, localBytes = 0L),
            )
        }
    }

    @Test
    fun expected_total_and_length_rules() {
        assertEquals(
            1000L,
            UpdateResumeRules.resolveExpectedTotalBytes(
                isPartial = true,
                contentLength = 900L,
                contentRangeHeader = "bytes 100-999/1000",
                localBytes = 100L,
            ),
        )
        assertEquals(
            1000L,
            UpdateResumeRules.resolveExpectedTotalBytes(
                isPartial = true,
                contentLength = 900L,
                contentRangeHeader = "bytes 100-999/*",
                localBytes = 100L,
            ),
        )
        assertEquals(
            0L,
            UpdateResumeRules.resolveExpectedTotalBytes(
                isPartial = true,
                contentLength = -1L,
                contentRangeHeader = null,
                localBytes = 100L,
            ),
        )
        assertEquals(
            512L,
            UpdateResumeRules.resolveExpectedTotalBytes(
                isPartial = false,
                contentLength = 512L,
                contentRangeHeader = null,
                localBytes = 100L,
            ),
        )
        assertEquals(
            0L,
            UpdateResumeRules.resolveExpectedTotalBytes(
                isPartial = false,
                contentLength = -1L,
                contentRangeHeader = null,
                localBytes = 0L,
            ),
        )

        assertTrue(UpdateResumeRules.isExpectedLengthSatisfied(actualLength = 1000L, expectedTotalBytes = 1000L))
        assertFalse(UpdateResumeRules.isExpectedLengthSatisfied(actualLength = 999L, expectedTotalBytes = 1000L))
        assertTrue("未知总长不限制长度", UpdateResumeRules.isExpectedLengthSatisfied(actualLength = 999L, expectedTotalBytes = 0L))
    }

    @Test
    fun validator_and_progress_rules() {
        assertEquals("\"etag-1\"", UpdateResumeRules.resolveResumeValidator("\"etag-1\"", "Wed, 21 Oct 2015 07:28:00 GMT"))
        assertEquals(
            "弱 ETag 不能用于 If-Range，回退 Last-Modified",
            "Wed, 21 Oct 2015 07:28:00 GMT",
            UpdateResumeRules.resolveResumeValidator("W/\"etag-1\"", "Wed, 21 Oct 2015 07:28:00 GMT"),
        )
        assertEquals("", UpdateResumeRules.resolveResumeValidator(null, null))
        assertEquals("", UpdateResumeRules.resolveResumeValidator("  ", "  "))

        assertEquals(0.5f, UpdateResumeRules.progressFraction(downloadedBytes = 50L, expectedTotalBytes = 100L))
        assertEquals(1f, UpdateResumeRules.progressFraction(downloadedBytes = 150L, expectedTotalBytes = 100L))
        assertEquals(0f, UpdateResumeRules.progressFraction(downloadedBytes = 0L, expectedTotalBytes = 100L))
        assertNull(UpdateResumeRules.progressFraction(downloadedBytes = 50L, expectedTotalBytes = 0L))
    }

    @Test
    fun verified_session_builder_prefers_latest_session_validator_and_sets_marker() {
        val directory = Files.createTempDirectory("update-verified-session-test").toFile()
        try {
            val apkFile = File(directory, "update-1.2.0.apk").apply { writeBytes(ByteArray(64)) }
            val release = ReleaseInfo(
                versionName = "1.2.0",
                tagName = "v1.2.0",
                apkUrl = "https://github.com/liyifan2004/oneframe-player/releases/download/v1.2.0/app-release.apk",
                releaseNotes = "",
                releaseUrl = "",
            )
            val started = UpdateDownloadSession(
                versionName = "1.2.0",
                apkUrl = release.apkUrl,
                expectedTotalBytes = 0L,
                resumeValidator = "",
                requireUnmetered = true,
                state = UpdateDownloadSessionState.IN_PROGRESS,
            )
            val latest = started.copy(expectedTotalBytes = 64L, resumeValidator = "\"etag-latest\"")
            val verified = buildVerifiedDownloadSession(latest, started, release, apkFile)
            assertEquals("\"etag-latest\"", verified.resumeValidator)
            assertEquals(64L, verified.expectedTotalBytes)
            assertEquals(UpdateDownloadSessionState.VERIFIED, verified.state)
            assertEquals(apkFile.length(), verified.verifiedLength)
            assertEquals(apkFile.lastModified(), verified.verifiedLastModifiedMs)
            val fallback = buildVerifiedDownloadSession(null, started, release, apkFile)
            assertEquals("", fallback.resumeValidator)
            assertEquals(UpdateDownloadSessionState.VERIFIED, fallback.state)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun safe_version_token_whitelists_and_uses_deterministic_fallback() {
        assertEquals("0.9.38", UpdateDownloadFiles.safeVersionToken("0.9.38"))
        assertEquals("v1.2.3-beta_1", UpdateDownloadFiles.safeVersionToken("v1.2.3-beta_1"))

        val invalidSamples = listOf(
            "../evil",
            "a/b",
            "a\\b",
            "..",
            ".",
            "a..b",
            "1.2.3 空格",
            "",
            "tag?x=1",
        )
        invalidSamples.forEach { sample ->
            val token = UpdateDownloadFiles.safeVersionToken(sample)
            assertTrue("非法 tag 必须回退到安全前缀 sample=$sample token=$token", token.startsWith("fallback-"))
            assertTrue(
                "回退名只允许白名单字符 token=$token",
                Regex("[A-Za-z0-9._-]+").matches(token),
            )
            assertEquals("同一非法 tag 必须得到确定性回退名", token, UpdateDownloadFiles.safeVersionToken(sample))
        }
        assertNotEquals(
            UpdateDownloadFiles.safeVersionToken("../a"),
            UpdateDownloadFiles.safeVersionToken("../b"),
        )
        val directory = File(System.getProperty("java.io.tmpdir"), "update-files-test-${System.nanoTime()}")
            .apply { mkdirs() }
        try {
            val temp = UpdateDownloadFiles.tempFile(directory, "../escape")
            val target = UpdateDownloadFiles.targetFile(directory, "v1.2.3")
            assertEquals(directory.canonicalFile, temp.canonicalFile.parentFile)
            assertEquals(directory.canonicalFile, target.canonicalFile.parentFile)
            assertTrue(temp.name.startsWith("download-fallback-") && temp.name.endsWith(".tmp"))
            assertEquals("update-v1.2.3.apk", target.name)
        } finally {
            directory.deleteRecursively()
        }
    }
}
