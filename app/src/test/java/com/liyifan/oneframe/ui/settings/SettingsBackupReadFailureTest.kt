/*
[INPUT]: 依赖 JUnit 4、java.io.File、test/testing.KotlinSourceScanner、domain.BackupDecodeError 与主源码 ui/settings/SettingsBackupSection.kt、SettingsBackupViewModel.kt，读取 strings_settings 中英资源
[OUTPUT]: 导出 SettingsBackupReadFailureTest（读取超限异常归类为 TOO_LARGE 并映射专门文案、普通读取异常归类为 READ_FAILED、backupDecodeErrorResourceId 纯规则归并内部细节、源码门禁确认读取/导入/确认重读均使用超限专用异常与文案且解码细节只写 AppLog、SettingsBackupViewModel 全部失败路径携带 isFailure 标记、资源不含 JSON/uri/版本等内部术语，5 个用例）
[POS]: ui/settings 的备份失败映射单元测试，锁定超限不再被映射为通用读取失败，且解码错误统一归并为用户可懂的无效/损坏提示。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.BackupDecodeError
import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException

class SettingsBackupReadFailureTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    @Test
    fun too_large_exception_maps_to_too_large_kind_and_others_to_read_failed() {
        assertEquals(
            BackupReadFailureKind.TOO_LARGE,
            classifyBackupReadFailure(BackupFileTooLargeException("64KB")),
        )
        assertEquals(
            BackupReadFailureKind.TOO_LARGE,
            classifyBackupReadFailure(BackupFileTooLargeException("2MB")),
        )
        assertEquals(
            BackupReadFailureKind.READ_FAILED,
            classifyBackupReadFailure(IOException("stream closed")),
        )
        assertEquals(
            BackupReadFailureKind.READ_FAILED,
            classifyBackupReadFailure(IllegalStateException("cannot open")),
        )
    }

    @Test
    fun backup_section_throws_dedicated_limit_exception_and_maps_read_failures_through_helper() {
        val sources = KotlinSourceScanner.kotlinSources(mainJavaDir)
        val source = listOf(
            "ui/settings/SettingsBackupSection.kt",
            "ui/settings/SettingsBackupViewModel.kt",
        ).joinToString("\n") { path ->
            sources.first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
                .readText(Charsets.UTF_8)
        }
        val code = KotlinSourceScanner.maskNonCode(source)
        assertTrue(
            "读取超限必须抛出 BackupFileTooLargeException",
            code.contains("throw BackupFileTooLargeException(limitLabel)"),
        )
        assertTrue(
            "读取阶段失败必须经 backupReadFailureMessage 映射专门超限文案",
            Regex("""backupReadFailureMessage\s*\(""").findAll(code).count() >= 4,
        )
        assertTrue(
            "备份导入 onFailure 不得再无条件使用通用读取失败文案",
            Regex("""onFailure\s*=\s*\{\s*report(?:Library)?BackupResult\(\s*context\.getString\(\s*R\.string\.settings_backup_import_failed_format,\s*context\.getString\(\s*R\.string\.settings_backup_error_read_file""").find(code) == null,
        )
    }

    @Test
    fun backup_viewmodel_failure_events_carry_is_failure_mark() {
        val raw = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/settings/SettingsBackupViewModel.kt" }
            .readText(Charsets.UTF_8)
        val blocks = KotlinSourceScanner.callBlocks(raw, "emitResult")
        assertTrue("应找到备份 ViewModel 的 emitResult 调用", blocks.size >= 12)
        val failureMarkers = listOf(
            "settings_backup_export_failed_format",
            "settings_backup_import_failed_format",
            "settings_library_backup_export_too_large",
            "backupReadFailureMessage(",
            "settingsBackupErrorMessage(",
            "libraryBackupErrorMessage(",
            "settings_library_backup_error_write_library",
            "failureMessage",
            "error_build_export",
        )
        val failureBlocks = blocks.filter { block -> failureMarkers.any { marker -> block.text.contains(marker) } }
        assertTrue("应覆盖导出/导入/媒体库全部失败路径", failureBlocks.size >= 9)
        val missingTone = failureBlocks.filterNot { block ->
            block.text.contains("isFailure = true") ||
                block.text.contains("isFailure = !success") ||
                block.text.contains("isFailure = failureMessage != null") ||
                block.text.contains("isFailure = outcome !is LibraryBackupExportOutcome.Exported")
        }
        assertTrue(
            "备份 ViewModel 所有失败路径必须标记 isFailure：${missingTone.joinToString { it.text.take(100) }}",
            missingTone.isEmpty(),
        )
        assertTrue(
            "设置导出结果按成功与否设置 isFailure，设置导入确认按 failureMessage 是否为空设置 isFailure",
            blocks.any { it.text.contains("settings_backup_export_success") && it.text.contains("isFailure = !success") } &&
                blocks.any { it.text.contains("settings_backup_import_success") && it.text.contains("isFailure = failureMessage != null") },
        )
    }

    @Test
    fun decode_errors_collapse_internal_details_to_invalid_or_damaged_copy() {
        BackupDecodeError.entries.forEach { kind ->
            val settingsId = backupDecodeErrorResourceId(kind, settingsBackup = true)
            val libraryId = backupDecodeErrorResourceId(kind, settingsBackup = false)
            when (kind) {
                BackupDecodeError.EMPTY -> {
                    assertEquals(R.string.settings_backup_error_empty, settingsId)
                    assertEquals(R.string.settings_backup_error_empty, libraryId)
                }
                BackupDecodeError.FILE_TOO_LARGE -> {
                    assertEquals(R.string.settings_backup_error_file_too_large_format, settingsId)
                    assertEquals(R.string.settings_backup_error_file_too_large_format, libraryId)
                }
                BackupDecodeError.NOT_SETTINGS_BACKUP -> {
                    assertEquals(R.string.settings_backup_error_not_settings, settingsId)
                    assertEquals(R.string.settings_backup_error_invalid_content, libraryId)
                }
                else -> {
                    assertEquals(R.string.settings_backup_error_invalid_content, settingsId)
                    assertEquals(R.string.settings_backup_error_invalid_content, libraryId)
                }
            }
        }
        assertTrue(
            "解码失败映射必须记录内部细节到 AppLog 且不再向界面转发 fieldName/message",
            KotlinSourceScanner.kotlinSources(mainJavaDir)
                .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/settings/SettingsBackupSection.kt" }
                .readText(Charsets.UTF_8)
                .let { raw ->
                    val code = KotlinSourceScanner.maskNonCode(raw)
                    code.contains("backupDecodeErrorResourceId(") &&
                        Regex("""AppLog\.w\(\s*"SettingsBackupSection"""").findAll(raw).count() >= 2 &&
                        !code.contains("settings_backup_error_field_type_format") &&
                        !code.contains("settings_backup_error_settings_version_format") &&
                        !code.contains("settings_backup_error_entry_missing_uri_format")
                },
        )
    }

    @Test
    fun backup_error_copy_is_user_friendly_without_internal_terms() {
        val resources = listOf(
            "values/strings_settings.xml",
            "values-en/strings_settings.xml",
        ).associateWith { relativePath ->
            listOf(
                File(workingDir, "src/main/res/$relativePath"),
                File(workingDir, "app/src/main/res/$relativePath"),
            ).first { it.isFile }.readText(Charsets.UTF_8)
        }
        resources.forEach { (path, xml) ->
            listOf(
                "settings_backup_error_invalid_json",
                "settings_backup_error_invalid_json_root",
                "settings_backup_error_field_type_format",
                "settings_backup_error_field_value_format",
                "settings_backup_error_settings_version_format",
                "settings_backup_error_library_version_format",
                "settings_backup_error_missing_items",
                "settings_backup_error_entry_not_object_format",
                "settings_backup_error_entry_missing_uri_format",
                "settings_backup_error_entry_empty_uri_format",
                "settings_backup_error_entry_structure",
            ).forEach { key ->
                assertTrue("$path 不得保留内部细节错误资源 $key", !xml.contains("""name="$key""""))
            }
            val invalid = Regex("""<string name="settings_backup_error_invalid_content">([^<]*)</string>""")
                .find(xml)?.groupValues?.get(1).orEmpty()
            assertTrue("$path 必须提供无效或已损坏提示", invalid.isNotBlank())
            listOf("JSON", "uri", "URI", "字段", "v1", "版本", "field", "version").forEach { term ->
                assertTrue("$path invalid_content 不得出现内部术语 $term：$invalid", !invalid.contains(term))
            }
        }
        assertTrue(resources.getValue("values/strings_settings.xml").contains("无效或已损坏"))
        assertTrue(resources.getValue("values-en/strings_settings.xml").contains("invalid or damaged"))
    }
}
