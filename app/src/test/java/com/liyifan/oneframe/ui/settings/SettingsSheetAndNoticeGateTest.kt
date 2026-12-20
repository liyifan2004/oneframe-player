/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/settings 下全部 Kotlin 源文件与 values/values-en 的 strings_settings.xml
[OUTPUT]: 导出 SettingsSheetAndNoticeGateTest（设置页禁止自建 Snackbar 宿主与 Toast、操作结果经 AppNoticeBus 投递且失败带 DANGER 语气、备份导入确认与清理缓存确认走 AppConfirmSheet 破坏性确认且不提供假撤销、备份导入确认按钮 stateDescription 与中英恢复文案齐备、确认弹层组件统一挂载 paneTitle、新增确认文案中英齐备，5 个用例）
[POS]: test/ui/settings 的提示通道与底部弹层接入门禁。锁定设置页提示全部进入全局唯一 AppNoticeHost、清理缓存不可逆必须先确认、备份导入确认使用可下滑关闭的 AppConfirmSheet。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SettingsSheetAndNoticeGateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun settingsSources(): List<Pair<String, String>> = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .filter { KotlinSourceScanner.relativePath(it, mainJavaDir).startsWith("ui/settings/") }
        .map { file -> KotlinSourceScanner.relativePath(file, mainJavaDir) to file.readText(Charsets.UTF_8) }

    private fun rawSource(path: String): String = settingsSources().first { it.first == path }.second

    private fun codeOf(path: String): String = KotlinSourceScanner.maskNonCode(rawSource(path))

    private fun mainSource(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .readText(Charsets.UTF_8)

    private fun resource(relativePath: String): String {
        val candidates = listOf(
            File(workingDir, "src/main/res/$relativePath"),
            File(workingDir, "app/src/main/res/$relativePath"),
        )
        return candidates.first { it.isFile }.readText(Charsets.UTF_8)
    }

    @Test
    fun settings_pages_do_not_build_private_snackbar_hosts_or_toasts() {
        val violations = settingsSources().flatMap { (path, source) ->
            val code = KotlinSourceScanner.maskNonCode(source)
            listOf("SnackbarHostState", "AppSnackbarHost", "showSnackbar(", "Toast.makeText").filter { code.contains(it) }.map { "$path: $it" }
        }
        assertTrue("设置页不得自建 Snackbar 宿主或使用 Toast：\n${violations.joinToString("\n")}", violations.isEmpty())
    }

    @Test
    fun settings_events_post_through_global_notice_bus_with_danger_failures() {
        listOf(
            "ui/settings/SettingsScreen.kt" to "settings-app-icon-apply-failed",
            "ui/settings/SettingsResetSection.kt" to "settings-reset",
            "ui/settings/SettingsCacheSection.kt" to "settings-cache",
            "ui/settings/SettingsMissingMediaSection.kt" to "settings-missing-remove",
            "ui/settings/SettingsBackupSection.kt" to "settings-backup",
        ).forEach { (path, prefix) ->
            val code = codeOf(path)
            assertTrue("$path 必须经 AppNoticeBus.post 投递提示", code.contains("AppNoticeBus.post("))
            if (path != "ui/settings/SettingsScreen.kt") {
                assertTrue("$path 必须经 settingsOperationNotice 映射失败语气", code.contains("settingsOperationNotice("))
                assertTrue("$path 必须携带提示前缀 $prefix", rawSource(path).contains(prefix))
            }
        }
        val mentionsDanger = listOf(
            "ui/settings/SettingsScreen.kt",
            "ui/settings/SettingsMissingMediaSection.kt",
        ).all { codeOf(it).contains("AppNoticeTone.DANGER") }
        assertTrue("设置页应用图标失败与失效媒体扫描失败必须使用 DANGER 提示语气", mentionsDanger)
    }

    @Test
    fun backup_import_and_cache_clear_use_destructive_confirm_sheets() {
        val backup = codeOf("ui/settings/SettingsBackupSection.kt")
        assertTrue(
            "备份导入确认走 AppConfirmSheet 破坏性确认并防重复提交",
            backup.contains("AppConfirmSheet(") &&
                backup.contains("AppConfirmSheetTexts(") &&
                backup.contains("AppConfirmSheetOptions(") &&
                backup.contains("destructive = true") &&
                backup.contains("confirming = importInProgress") &&
                backup.contains("confirmStateDescription ="),
        )
        assertFalse("备份导入确认不得继续使用 AppAlertDialog", backup.contains("AppAlertDialog("))
        val cache = rawSource("ui/settings/SettingsCacheSection.kt")
        val cacheCode = codeOf("ui/settings/SettingsCacheSection.kt")
        assertTrue(
            "清理缓存必须先经破坏性 AppConfirmSheet 确认后才执行 onClear",
            cache.contains("AppConfirmSheet(") &&
                cache.contains("AppConfirmSheetOptions(destructive = true") &&
                cache.contains("R.string.settings_cache_clear_confirm_title") &&
                cache.indexOf("AppConfirmSheet(") < cache.lastIndexOf("onClear()") &&
                cache.contains("showClearConfirm = false\n                    onClear()"),
        )
        assertFalse("清理缓存确认不得提供假撤销", cacheCode.contains("AppNoticeAction"))
    }

    @Test
    fun backup_import_confirm_exposes_state_description_pane_title_and_copy() {
        val backupRaw = rawSource("ui/settings/SettingsBackupSection.kt")
        val backup = codeOf("ui/settings/SettingsBackupSection.kt")
        assertTrue(
            "设置备份导入按类型计算确认按钮 stateDescription 并传入 AppConfirmSheetOptions",
            backupRaw.contains("R.string.settings_backup_confirm_action_state_description") &&
                backupRaw.contains("R.plurals.settings_library_backup_confirm_action_state_description") &&
                backupRaw.contains("pending.matchedCount") &&
                backup.contains("confirmStateDescription = if (importInProgress) progressStateDescription else copy.confirmStateDescription"),
        )
        assertTrue(
            "导入进行中使用已有的正在导入描述",
            backupRaw.contains("val progressStateDescription = stringResource(R.string.settings_backup_import_in_progress_description)") &&
                backupRaw.contains("options = AppConfirmSheetOptions("),
        )
        val confirmSheet = mainSource("ui/components/AppConfirmSheet.kt")
        assertTrue(
            "确认弹层组件统一按 texts.title 声明 paneTitle，备份导入调用点不再重复挂载",
            confirmSheet.contains("modifier = modifier.semantics { paneTitle = texts.title }") &&
                !backup.contains("paneTitle"),
        )
        val zh = resource("values/strings_settings.xml")
        val en = resource("values-en/strings_settings.xml")
        assertTrue(
            "中英恢复设置备份确认按钮状态描述原文",
            zh.contains("<string name=\"settings_backup_confirm_action_state_description\">覆盖当前全部设置，不可撤销</string>") &&
                en.contains("<string name=\"settings_backup_confirm_action_state_description\">Overwrite all current settings; cannot be undone</string>"),
        )
        listOf(zh, en).forEach { xml ->
            assertTrue(xml.contains("<plurals name=\"settings_library_backup_confirm_action_state_description\">"))
            assertTrue(xml.contains("quantity=\"one\""))
            assertTrue(xml.contains("quantity=\"other\""))
        }
        assertTrue(
            "媒体库备份确认按钮状态描述保留现有记录数的复数文本",
            zh.contains("覆盖 %1\$d 条现有媒体记录，不可撤销") &&
                en.contains("Overwrite %1\$d existing media record; cannot be undone") &&
                en.contains("Overwrite %1\$d existing media records; cannot be undone"),
        )
    }

    @Test
    fun cache_clear_confirm_copy_exists_in_both_locales() {
        val zh = resource("values/strings_settings.xml")
        val en = resource("values-en/strings_settings.xml")
        listOf(
            "settings_cache_clear_confirm_title",
            "settings_cache_clear_confirm_message",
            "settings_cache_clear_confirm_scope",
            "settings_cache_clear_confirm_consequence",
            "settings_cache_clear_confirm_duration",
            "settings_cache_clear_confirm_not_affected",
            "settings_cache_clear_confirm_action",
        ).forEach { key ->
            assertTrue("中文缺少 $key", Regex("""<string name="$key">[^<]+</string>""").containsMatchIn(zh))
            assertTrue("英文缺少 $key", Regex("""<string name="$key">[^<]+</string>""").containsMatchIn(en))
        }
        val cacheSection = rawSource("ui/settings/SettingsCacheSection.kt")
        listOf(
            "settings_cache_clear_confirm_scope",
            "settings_cache_clear_confirm_consequence",
            "settings_cache_clear_confirm_duration",
            "settings_cache_clear_confirm_not_affected",
        ).forEach { key ->
            assertTrue("确认弹层正文必须包含 $key", cacheSection.contains("R.string.$key"))
        }
    }
}
