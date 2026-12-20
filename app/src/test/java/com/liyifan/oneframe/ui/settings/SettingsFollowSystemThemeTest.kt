/*
[INPUT]: 依赖 JUnit 4、test/testing.KotlinSourceScanner；依赖 domain（AppAppearance、AppThemeMode、AppAccentId）与 ui/settings 主源码
[OUTPUT]: 导出 SettingsFollowSystemThemeTest（外观四档模式与三强调色替代旧跟随系统开关并经 setAppearance 写回、概览行复用 SettingsEntryRow 且入口行 ChevronRight 统一 AppIconSize.s20 RTL 镜像、统计文件夹名允许两行、图标卡禁用外观统一 appDesignPalette borderHairline/textTertiary 无手写透明度、恢复默认/失效媒体确认对话框移除与可逆文案中英资源、备份导入改 AppConfirmSheet 及组件标题 heading、外观模式与强调色区块布局 token 源码门禁，5 个用例）
[POS]: test/ui/settings 的交互与外观回归门禁。锁定模式与强调色独立选择走 setAppearance 落库、图标尺寸使用既有 token、大字号文件夹名不截断、禁用外观统一 appDesignPalette token、恢复默认设置与清理失效媒体不再使用 AppAlertDialog 确认对话框且确认文案中英同步删除、备份导入用 AppConfirmSheet 且外观区块使用稳定布局 token。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SettingsFollowSystemThemeTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun source(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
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
    fun appearance_mode_and_accent_replace_follow_system_and_flow_through_repository() {
        val screen = source("ui/settings/SettingsScreen.kt")
        assertTrue(
            "外观写入统一走 repository::setAppearance",
            screen.contains("onAppearanceChange = repository::setAppearance"),
        )
        assertTrue(
            "旧跟随系统开关与主题卡回调必须移除",
            !screen.contains("onFollowSystemThemeChange") &&
                !screen.contains("themeToPersistOnFollowSystemChange") &&
                !screen.contains("onThemeSelect"),
        )
        val page = source("ui/settings/SettingsAppearancePage.kt")
        assertTrue(
            "模式与强调色各自只复制单个字段，互不联动",
            page.contains("appearance.copy(mode = mode)") &&
                page.contains("appearance.copy(accent = accent)") &&
                page.contains("if (mode != appearance.mode)") &&
                page.contains("if (accent != appearance.accent)"),
        )
        val base = AppAppearance(mode = AppThemeMode.SYSTEM, accent = AppAccentId.AMBER)
        assertEquals("切换模式保留强调色", AppAccentId.AMBER, base.copy(mode = AppThemeMode.DARK).accent)
        assertEquals("切换强调色保留模式", AppThemeMode.SYSTEM, base.copy(accent = AppAccentId.MOSS).mode)
    }

    @Test
    fun settings_design_tokens_heading_and_disabled_appearance_are_unified() {
        val screen = source("ui/settings/SettingsOverviewPage.kt")
        val components = source("ui/settings/SettingsComponents.kt")
        assertTrue(
            "概览行复用 SettingsEntryRow 且入口行 ChevronRight 统一使用 AppIconSize.s20 并 RTL 镜像",
            screen.contains("SettingsEntryRow(") &&
                !screen.contains("SettingsCategoryRow(") &&
                Regex("""imageVector = AppIcons\.ChevronRight,[\s\S]*?size\(AppIconSize\.s20\)[\s\S]*?scale\(scaleX = if \(isRtl\) -1f else 1f, scaleY = 1f\)""")
                    .containsMatchIn(components),
        )
        val stats = source("ui/settings/SettingsLibraryStatsSection.kt")
        assertTrue(
            "统计文件夹名允许两行避免 200% 字体截断",
            stats.contains("text = folderName") && stats.contains("maxLines = 2"),
        )
        assertTrue(
            "图标样式卡禁用时统一使用 appDesignPalette.textTertiary 标签色与 borderHairline 描边，不再叠加手写透明度或 legacy appColors",
            components.contains("if (enabled) appDesignPalette.textPrimary else appDesignPalette.textTertiary") &&
                components.contains("BorderStroke(AppComponentTokens.CardBorderWidth, appDesignPalette.borderHairline)") &&
                !components.contains("appColors.") &&
                !components.contains(".alpha(if (enabled)"),
        )
    }

    @Test
    fun reset_and_missing_media_dialogs_are_removed_with_reversible_copy() {
        listOf(
            "ui/settings/SettingsScreen.kt",
            "ui/settings/SettingsResetSection.kt",
            "ui/settings/SettingsMissingMediaSection.kt",
        ).forEach { path ->
            val code = source(path)
            assertTrue(
                "$path 不得再挂载恢复默认设置或清理失效媒体的确认对话框（可逆操作直接执行 + 撤销）",
                !code.contains("AppAlertDialog(") &&
                    !code.contains("SettingsResetConfirmDialog") &&
                    !code.contains("MissingMediaConfirmDialog"),
            )
        }
        val zh = resource("values/strings_settings.xml")
        val en = resource("values-en/strings_settings.xml")
        listOf(zh, en).forEach { xml ->
            listOf(
                "settings_reset_dialog_title",
                "settings_reset_dialog_message",
                "settings_reset_confirm",
                "settings_missing_media_dialog_message",
                "settings_missing_media_dialog_message_with_unknown_format",
                "settings_missing_media_remove_confirm",
            ).forEach { removed ->
                assertTrue("已删除的直接执行可逆操作不得保留确认对话框文案 $removed", !xml.contains("name=\"$removed\""))
            }
        }
        listOf("settings_reset_success", "settings_missing_media_removed_format", "settings_missing_media_remove_action").forEach { key ->
            assertTrue("中文缺失 $key", zh.contains("name=\"$key\""))
            assertTrue("英文缺失 $key", en.contains("name=\"$key\""))
        }
        val missingSection = source("ui/settings/SettingsMissingMediaSection.kt")
        assertTrue(
            "清理失效媒体卡片直接显示破坏性清理按钮，点击即执行可撤销清理",
            missingSection.contains("onRemoveMissing") &&
                missingSection.contains("R.string.settings_missing_media_remove_action") &&
                missingSection.contains("variant = AppButtonVariant.Destructive"),
        )
        val resetSection = source("ui/settings/SettingsResetSection.kt")
        assertTrue(
            "恢复默认设置点击按钮直接执行并可撤销，不再保留确认回调",
            resetSection.contains("onReset") &&
                resetSection.contains("variant = AppButtonVariant.Destructive") &&
                !resetSection.contains("onConfirm"),
        )
    }

    @Test
    fun backup_import_confirm_sheet_uses_destructive_component_heading() {
        val backup = source("ui/settings/SettingsBackupSection.kt")
        assertTrue(
            "备份导入确认改底部确认弹层并回到组件默认标题 heading",
            backup.contains("AppConfirmSheet(") &&
                backup.contains("AppConfirmSheetTexts(") &&
                backup.contains("AppConfirmSheetOptions(") &&
                backup.contains("destructive = true") &&
                backup.contains("confirming = importInProgress") &&
                backup.contains("confirmStateDescription =") &&
                !backup.contains("AppAlertDialog("),
        )
        val confirmSheet = source("ui/components/AppConfirmSheet.kt")
        assertTrue(
            "AppConfirmSheet 默认标题使用 AppTextStyles.heading 并声明 heading 语义",
            confirmSheet.contains("text = texts.title") &&
                confirmSheet.contains("style = AppTextStyles.heading") &&
                confirmSheet.contains("modifier = Modifier.semantics { heading() }"),
        )
    }

    @Test
    fun appearance_mode_and_accent_sections_use_stable_layout_tokens() {
        val themeSection = source("ui/settings/SettingsThemeSection.kt")
        assertTrue(
            "模式区块使用设置页统一行高与单选组语义",
            themeSection.contains("AppSettingsLayout.entryRowMinHeight") &&
                themeSection.contains("selectableGroup()") &&
                themeSection.contains("Role.RadioButton"),
        )
        assertTrue(
            "强调色区块三卡等高单行排布",
            themeSection.contains("height(IntrinsicSize.Max)") &&
                themeSection.contains(".weight(1f)") &&
                themeSection.contains(".fillMaxHeight()"),
        )
        assertTrue(
            "顶部预览卡高度引用主题预览 token",
            themeSection.contains("AppThemePreviewTokens.previewHeight"),
        )
    }
}
