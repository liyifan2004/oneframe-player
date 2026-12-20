/*
[INPUT]: 依赖 JUnit 4、java.io（IOException）、java.net（ConnectException、SocketException、SocketTimeoutException）、java.io.File 与 test/testing.KotlinSourceScanner；依赖主源码 update（shouldRetryBackgroundDownload、UpdateDownloadException、UpdateErrorKind、BackgroundCheckOutcome）与 update/UpdateManager.kt、update/UpdateWorkers.kt 源码
[OUTPUT]: 导出 UpdateDownloadRetryPolicyTest（后台下载失败可重试判定纯规则矩阵：超时/临时网络/408/429/5xx 可重试，HTTP 403/404、URL/重定向校验与包校验永久失败不重试；UpdateManager 返回 BackgroundCheckOutcome 且 backgroundDownload 不全程持锁、Worker 仅对 RETRY 返回 Result.retry，FAILURE 直接 Result.failure，2 个用例）
[POS]: test/update 的 WorkManager 下载重试策略门禁。锁定 backgroundDownload 不全程持锁、永久性下载失败不再被 Worker 重复重试 3 次，同时保留临时网络错误的重试与上限保护。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.update

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException

class UpdateDownloadRetryPolicyTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun codeOf(relativePath: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == relativePath }
        .let { KotlinSourceScanner.maskNonCode(it.readText(Charsets.UTF_8)) }

    @Test
    fun retry_policy_retries_only_transient_network_and_http_failures() {
        listOf(
            UpdateDownloadException(UpdateErrorKind.DOWNLOAD_TIMEOUT, "下载更新超时"),
            UpdateDownloadException(UpdateErrorKind.DOWNLOAD_FAILED, "下载更新失败"),
            UpdateDownloadException(UpdateErrorKind.DOWNLOAD_HTTP_STATUS, "HTTP 408", detail = "408"),
            UpdateDownloadException(UpdateErrorKind.DOWNLOAD_HTTP_STATUS, "HTTP 429", detail = "429"),
            UpdateDownloadException(UpdateErrorKind.DOWNLOAD_HTTP_STATUS, "HTTP 500", detail = "500"),
            UpdateDownloadException(UpdateErrorKind.DOWNLOAD_HTTP_STATUS, "HTTP 503", detail = "503"),
            SocketTimeoutException("timeout"),
            ConnectException("connect failed"),
            SocketException("reset"),
            IOException("incomplete"),
        ).forEach { error ->
            assertTrue("${error.javaClass.simpleName} ${error.message} 应可重试", shouldRetryBackgroundDownload(error))
        }
        listOf(
            UpdateDownloadException(UpdateErrorKind.DOWNLOAD_HTTP_STATUS, "HTTP 403", detail = "403"),
            UpdateDownloadException(UpdateErrorKind.DOWNLOAD_HTTP_STATUS, "HTTP 404", detail = "404"),
            UpdateDownloadException(UpdateErrorKind.DOWNLOAD_HTTP_STATUS, "HTTP 400", detail = "400"),
            UpdateDownloadException(UpdateErrorKind.DOWNLOAD_URL_INSECURE, "不安全地址"),
            UpdateDownloadException(UpdateErrorKind.DOWNLOAD_REDIRECT_INSECURE, "不安全重定向"),
            UpdateDownloadException(UpdateErrorKind.DOWNLOAD_REDIRECT_MISSING, "缺少跳转地址"),
            UpdateDownloadException(UpdateErrorKind.DOWNLOAD_TOO_MANY_REDIRECTS, "重定向过多"),
            UpdateDownloadException(UpdateErrorKind.DOWNLOAD_REDIRECT_INVALID, "跳转地址无效"),
            UpdateDownloadException(UpdateErrorKind.DOWNLOAD_APK_EMPTY, "更新包为空"),
            UpdateDownloadException(UpdateErrorKind.DOWNLOAD_APK_UNPARSEABLE, "无法解析"),
            UpdateDownloadException(UpdateErrorKind.SIGNATURE_MISMATCH, "签名不一致"),
        ).forEach { error ->
            assertFalse("${error.kind} 为永久失败不得重试", shouldRetryBackgroundDownload(error))
        }
        assertFalse(shouldRetryBackgroundDownload(IllegalStateException("unexpected")))
    }

    @Test
    fun manager_returns_outcome_and_worker_retries_only_on_retry_result() {
        val manager = codeOf("update/UpdateManager.kt")
        assertTrue(
            "backgroundDownload 必须返回 BackgroundCheckOutcome 且不全程持有 mutex 阻塞检查",
            manager.contains("suspend fun backgroundDownload(requireUnmetered: Boolean = true): BackgroundCheckOutcome") &&
                manager.contains("downloadWriteMutex.withLock") &&
                manager.contains("backgroundDownloadLocked(manual = manual)") &&
                !manager.contains("        return mutex.withLock {\n            backgroundDownloadLocked(manual = manual)"),
        )
        assertTrue(
            "下载失败必须经 shouldRetryBackgroundDownload 决定 RETRY 或 FAILURE",
            manager.contains("val retryable = shouldRetryBackgroundDownload(error)") &&
                manager.contains("return if (retryable) {\n            BackgroundCheckOutcome.RETRY\n        } else {\n            BackgroundCheckOutcome.FAILURE\n        }"),
        )
        val workers = codeOf("update/UpdateWorkers.kt")
        assertTrue(
            "UpdateDownloadWorker 必须按 BackgroundCheckOutcome 分派结果",
            workers.contains("when (manager.backgroundDownload(requireUnmetered = requireUnmetered)) {") &&
                workers.contains("BackgroundCheckOutcome.SUCCESS -> Result.success()") &&
                workers.contains("BackgroundCheckOutcome.FAILURE -> {") &&
                workers.contains("BackgroundCheckOutcome.RETRY -> if (runAttemptCount < MAX_DOWNLOAD_RETRY_ATTEMPTS) {"),
        )
        val workerBlock = workers.substringAfter("class UpdateDownloadWorker").substringAfter("BackgroundCheckOutcome.FAILURE -> {").substringBefore("BackgroundCheckOutcome.RETRY ->")
        assertTrue(
            "永久失败分支必须直接返回 Result.failure() 且不调用 Result.retry()",
            workerBlock.contains("Result.failure()") && !workerBlock.contains("Result.retry()"),
        )
        assertEquals(
            "永久失败分支只记录一次且不安排重试",
            1,
            Regex("""Result\.failure\(\)""").findAll(workerBlock).count(),
        )
        val retryBlock = workers.substringAfter("class UpdateDownloadWorker").substringAfter("BackgroundCheckOutcome.RETRY ->")
        assertTrue(
            "可重试分支仅在重试次数未用尽时返回 Result.retry()",
            retryBlock.contains("if (runAttemptCount < MAX_DOWNLOAD_RETRY_ATTEMPTS) {") &&
                retryBlock.contains("Result.retry()") &&
                retryBlock.contains("} else {") &&
                retryBlock.substringAfter("} else {").contains("Result.failure()"),
        )
    }
}
