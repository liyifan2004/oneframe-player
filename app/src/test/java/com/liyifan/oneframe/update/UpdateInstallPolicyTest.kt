/*
[INPUT]: 依赖 JUnit 4、java.io.File、java.net（ConnectException、SocketTimeoutException、UnknownHostException）、暂时目录；依赖主源码 update（UpdateInstallPolicy、ApkValidation、UpdateApkVerifier、UpdateErrorPolicy、UpdateErrorKind）
[OUTPUT]: 导出 UpdateInstallPolicyTest（APK 路径校验、APK versionName 空值/不一致拒绝判定、检查异常归类与可重试判定测试，锁定未映射异常主文案使用中文模板且原始 message 仅存详情）
[POS]: update 层安装校验与错误归类纯规则的单元测试。锁定缺失/越界/合法 APK 判定、网络类检查异常可重试与未知异常不重试，以及结构化错误文案与详情字段。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.nio.file.Files

class UpdateInstallPolicyTest {
    private fun tempDirectory(): File = Files.createTempDirectory("update-policy-test").toFile()

    @Test
    fun missing_apk_path_or_file_is_reported_as_missing_package() {
        val directory = tempDirectory()
        try {
            assertEquals(ApkValidation.MissingPackage, UpdateInstallPolicy.validateApk(directory, null))
            assertEquals(
                ApkValidation.MissingPackage,
                UpdateInstallPolicy.validateApk(directory, File(directory, "absent.apk").absolutePath),
            )
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun existing_apk_outside_updates_directory_is_invalid_path() {
        val directory = tempDirectory()
        val outside = Files.createTempFile("outside-update", ".apk").toFile()
        try {
            assertEquals(
                ApkValidation.InvalidPath,
                UpdateInstallPolicy.validateApk(directory, outside.absolutePath),
            )
        } finally {
            outside.delete()
            directory.deleteRecursively()
        }
    }

    @Test
    fun existing_apk_inside_updates_directory_is_ready() {
        val directory = tempDirectory()
        val apk = File(directory, "update-1.2.3.apk").apply { writeText("apk") }
        try {
            val validation = UpdateInstallPolicy.validateApk(directory, apk.absolutePath)
            assertTrue(validation is ApkValidation.Ready)
            assertEquals(apk.canonicalFile, (validation as ApkValidation.Ready).apkFile.canonicalFile)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun archive_version_name_null_or_mismatch_is_rejected_and_match_is_accepted() {
        assertEquals(
            "APK versionName 为 null 必须判定为版本名不匹配",
            UpdateErrorKind.VERSION_NAME_MISMATCH,
            UpdateApkVerifier.versionNameErrorKind(null, "1.2.0"),
        )
        assertEquals(
            "APK versionName 为空串必须判定为版本名不匹配",
            UpdateErrorKind.VERSION_NAME_MISMATCH,
            UpdateApkVerifier.versionNameErrorKind("", "1.2.0"),
        )
        assertEquals(
            UpdateErrorKind.VERSION_NAME_MISMATCH,
            UpdateApkVerifier.versionNameErrorKind("1.2.1", "1.2.0"),
        )
        assertNull(UpdateApkVerifier.versionNameErrorKind("1.2.0", "1.2.0"))
    }

    @Test
    fun network_check_failures_are_classified_and_retryable() {
        val unreachable = UpdateErrorPolicy.classifyCheckFailure(UnknownHostException("no dns"))
        assertEquals(UpdateErrorKind.NETWORK_UNAVAILABLE, unreachable.kind)
        assertTrue(unreachable.retryable)
        assertNull(unreachable.detail)

        val timeout = UpdateErrorPolicy.classifyCheckFailure(SocketTimeoutException("timeout"))
        assertEquals(UpdateErrorKind.CHECK_TIMEOUT, timeout.kind)
        assertTrue(timeout.retryable)

        val refused = UpdateErrorPolicy.classifyCheckFailure(ConnectException("refused"))
        assertEquals(UpdateErrorKind.CONNECT_SERVER_FAILED, refused.kind)
        assertTrue(refused.retryable)
    }

    @Test
    fun unknown_check_failure_keeps_detail_and_is_not_retried() {
        val failure = UpdateErrorPolicy.classifyCheckFailure(IOException("unexpected end of stream"))
        assertEquals(UpdateErrorKind.CHECK_FAILED, failure.kind)
        assertFalse(failure.retryable)
        assertEquals("unexpected end of stream", failure.detail)
        assertEquals(UpdateErrorKind.RETRY_LATER, failure.detailKind)
        assertEquals("检查更新失败，请检查网络后重试", failure.message)
        assertFalse(failure.message.contains("unexpected"))
    }

    @Test
    fun non_io_unknown_failure_uses_chinese_template_without_raw_message() {
        val failure = UpdateErrorPolicy.classifyCheckFailure(IllegalStateException("boom"))
        assertEquals(UpdateErrorKind.CHECK_FAILED, failure.kind)
        assertFalse(failure.retryable)
        assertEquals("boom", failure.detail)
        assertEquals(UpdateErrorKind.RETRY_LATER, failure.detailKind)
        assertEquals("检查更新失败，请稍后重试", failure.message)
    }

    @Test
    fun check_failure_without_message_maps_detail_kind_to_retry_later() {
        val failure = UpdateErrorPolicy.classifyCheckFailure(IOException())
        assertEquals(UpdateErrorKind.CHECK_FAILED, failure.kind)
        assertFalse(failure.retryable)
        assertNull(failure.detail)
        assertEquals(UpdateErrorKind.RETRY_LATER, failure.detailKind)
    }
}
