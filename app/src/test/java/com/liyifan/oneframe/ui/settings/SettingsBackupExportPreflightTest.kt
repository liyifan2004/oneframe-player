/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/settings/SettingsBackupSection.kt、SettingsBackupViewModel.kt 与 strings_settings 中英资源
[OUTPUT]: 导出 SettingsBackupExportPreflightTest（媒体库备份导出先校验载荷再打开文件选择器、结果回调再次校验并删除超限空文件、超限文案给出重试或少量精简提示且不引导删除数据，2 个用例）
[POS]: test/ui/settings 的媒体库备份导出回归门禁。锁定额度超限时不留 0 字节文件且提示重试或少量精简后导出。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SettingsBackupExportPreflightTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun source(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .readText(Charsets.UTF_8)

    private fun backupSources(): String = listOf(
        "ui/settings/SettingsBackupSection.kt",
        "ui/settings/SettingsBackupViewModel.kt",
    ).joinToString("\n") { source(it) }

    private fun resource(relativePath: String): String {
        val candidates = listOf(
            File(workingDir, "src/main/res/$relativePath"),
            File(workingDir, "app/src/main/res/$relativePath"),
        )
        return candidates.first { it.isFile }.readText(Charsets.UTF_8)
    }

    @Test
    fun library_export_validates_payload_before_launching_create_document() {
        val section = backupSources()
        val sectionSource = source("ui/settings/SettingsBackupSection.kt")
        val viewModelSource = source("ui/settings/SettingsBackupViewModel.kt")
        assertTrue(
            "找不到 onExportLibrary 导出入口",
            sectionSource.contains("onExportLibrary = { startLibraryBackupExport(backupViewModel, mediaRepository) }"),
        )
        val preflightStart = sectionSource.indexOf("private fun startLibraryBackupExport(")
        assertTrue("找不到媒体库导出预检函数", preflightStart >= 0)
        val preflightBlock = sectionSource.substring(preflightStart)
        assertTrue(
            "导出入口在预检阶段于 IO 生成载荷并校验大小，超限时直接提示不请求选择器",
            preflightBlock.contains("backupViewModel.beginLibraryExport()") &&
                preflightBlock.contains("backupViewModel.prepareLibraryExport") &&
                preflightBlock.contains("isLibraryBackupWithinLimit(payload)") &&
                preflightBlock.contains("LibraryBackupExportPreflight.TooLarge"),
        )
        assertTrue(
            "ViewModel 仅在预检 Ready 时发出文件选择器请求",
            Regex("""LibraryBackupExportPreflight\.Ready\s*->\s*\{[\s\S]*?libraryExportPickerRequestId = requestId""")
                .containsMatchIn(viewModelSource),
        )
        val pickerEffectStart = sectionSource.indexOf("LaunchedEffect(libraryExportPickerRequestId)")
        assertTrue("找不到媒体库导出选择器请求 effect", pickerEffectStart >= 0)
        val pickerEffectBlock = sectionSource.substring(pickerEffectStart, sectionSource.indexOf("return remember(backupViewModel", pickerEffectStart))
        assertTrue(
            "选择器请求 effect 先消费请求再经守卫启动 CreateDocument",
            pickerEffectBlock.contains("consumeLibraryExportPickerRequest(requestId)") &&
                pickerEffectBlock.contains("libraryExportLauncher.launch(LIBRARY_BACKUP_FILE_NAME)") &&
                pickerEffectBlock.indexOf("consumeLibraryExportPickerRequest") <
                pickerEffectBlock.indexOf("libraryExportLauncher.launch"),
        )
        assertTrue(
            "超限时经提示文案告知用户且结果回调再次校验删除空文件",
            section.contains("settings_library_backup_export_too_large") &&
                section.contains("LibraryBackupExportPreflight.TooLarge"),
        )
        assertTrue(
            "结果回调再次校验超限并尽力删除已创建的空文件",
            section.contains("appContext.contentResolver.delete(uri, null, null)"),
        )
    }

    @Test
    fun too_large_copy_explains_no_file_created_and_retry_or_trim_steps() {
        val section = backupSources()
        assertTrue(
            "媒体库上限标签必须与 LibraryBackup.MAX_SIZE_LABEL 同源",
            section.contains("LIBRARY_BACKUP_LIMIT_LABEL = LibraryBackup.MAX_SIZE_LABEL"),
        )
        val zh = resource("values/strings_settings.xml")
        val en = resource("values-en/strings_settings.xml")
        assertTrue("中文超限文案需说明 2MB 上限", zh.contains("2MB"))
        assertTrue("中文超限文案需说明未创建文件", zh.contains("未创建备份文件"))
        assertTrue("中文超限文案需建议重试", zh.contains("请重试"))
        assertTrue("中文超限文案需建议少量精简后导出", zh.contains("精简少量备份内容"))
        val zhTooLarge = Regex("""name="settings_library_backup_export_too_large">([^<]+)<""").find(zh)?.groupValues?.get(1).orEmpty()
        assertTrue("中文超限文案不得再引导删除收藏或标签数据", zhTooLarge.isNotEmpty() && !zhTooLarge.contains("取消部分收藏") && !zhTooLarge.contains("移除不用的标签") && !zhTooLarge.contains("重置不需要的进度"))
        assertTrue("英文超限文案需说明 2 MB 上限", en.contains("2 MB"))
        assertTrue("英文超限文案需说明未创建文件", en.contains("no backup file was created"))
        assertTrue("英文超限文案需建议重试", en.contains("Try again"))
        assertTrue("英文超限文案需建议少量精简后导出", en.contains("trim a small amount of backup content"))
        val enTooLarge = Regex("""name="settings_library_backup_export_too_large">([^<]+)<""").find(en)?.groupValues?.get(1).orEmpty()
        assertTrue("英文超限文案不得再引导删除收藏或标签数据", enTooLarge.isNotEmpty() && !enTooLarge.contains("Remove some favorites") && !enTooLarge.contains("delete unused tags") && !enTooLarge.contains("Playback history"))
        assertTrue("中英均需补充生成失败文案", zh.contains("\"settings_backup_error_build_export\"") && en.contains("\"settings_backup_error_build_export\""))
    }
}
