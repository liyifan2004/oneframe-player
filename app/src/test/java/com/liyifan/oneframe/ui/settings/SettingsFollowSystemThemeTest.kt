/*
[INPUT]: 依赖 JUnit 4、test/testing.KotlinSourceScanner；依赖主源码 ui.settings.themeToPersistOnFollowSystemChange、domain.AppThemeId 与页面源码
[OUTPUT]: 导出 SettingsFollowSystemThemeTest（关闭跟随系统前保存当前生效主题纯规则、概览行复用 SettingsEntryRow 且入口行 ChevronRight 统一 AppIconSize.s20 RTL 镜像、统计文件夹名允许两行、LongPressInfoRow 标题与芯片左缘对齐无前置图标缩进、图标卡禁用外观统一 borderSubtle/textTertiary 无手写透明度、恢复默认/失效媒体对话框标题 heading、备份导入改 AppConfirmSheet 及组件标题 heading 且主题选择器 3/2 列自适应源码门禁，4 个用例）
[POS]: test/ui/settings 的交互与外观回归门禁。锁定关闭跟随系统不跳回旧主题、图标尺寸使用既有 token、大字号文件夹名不截断、禁用外观统一 token、设置对话框标题具备 heading 语义且主题选择器窄屏与大字号降为 2 列。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import com.liyifan.oneframe.domain.AppThemeId
import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SettingsFollowSystemThemeTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun source(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .readText(Charsets.UTF_8)

    @Test
    fun disabling_follow_system_freezes_current_effective_theme() {
        assertEquals(
            AppThemeId.INK_GILT,
            themeToPersistOnFollowSystemChange(
                currentTheme = AppThemeId.PAPER_CINNABAR,
                currentlyFollowing = true,
                nextFollowing = false,
                systemDark = true,
            ),
        )
        assertEquals(
            AppThemeId.PAPER_CINNABAR,
            themeToPersistOnFollowSystemChange(
                currentTheme = AppThemeId.PAPER_CINNABAR,
                currentlyFollowing = true,
                nextFollowing = false,
                systemDark = false,
            ),
        )
        assertEquals(
            AppThemeId.ZINC_DARK,
            themeToPersistOnFollowSystemChange(
                currentTheme = AppThemeId.ZINC_LIGHT,
                currentlyFollowing = false,
                nextFollowing = true,
                systemDark = true,
            ),
        )
        assertNull(
            themeToPersistOnFollowSystemChange(
                currentTheme = AppThemeId.ZINC_LIGHT,
                currentlyFollowing = false,
                nextFollowing = false,
                systemDark = false,
            ),
        )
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
            "图标样式卡禁用时统一使用 textTertiary 标签色与 borderSubtle 描边，不再叠加手写透明度",
            components.contains("if (enabled) appColors.textPrimary else appColors.textTertiary") &&
                components.contains("BorderStroke(AppComponentTokens.CardBorderWidth, appColors.borderSubtle)") &&
                !components.contains(".alpha(if (enabled)"),
        )
        val longPressStart = components.indexOf("internal fun LongPressInfoRow(")
        val longPressEnd = components.indexOf("internal fun Modifier.selectableCardBorder(", longPressStart)
        assertTrue("找不到 LongPressInfoRow 实现块", longPressStart >= 0 && longPressEnd > longPressStart)
        val longPressBlock = components.substring(longPressStart, longPressEnd)
        assertTrue(
            "LongPressInfoRow 标题与下方 ChoiceChip 芯片同左缘对齐，不再由前置图标缩进",
            longPressBlock.indexOf("text = sectionTitle") in 0 until longPressBlock.indexOf("FlowRow(") &&
                !longPressBlock.contains("AppIcons.FastForward") &&
                !longPressBlock.contains("Icon("),
        )
        listOf(
            "ui/settings/SettingsResetSection.kt",
            "ui/settings/SettingsMissingMediaSection.kt",
        ).forEach { path ->
            val code = source(path)
            assertTrue(
                "$path 确认对话框标题必须具备 heading 语义",
                code.contains("Modifier.semantics { heading() }") &&
                    code.contains("import androidx.compose.ui.semantics.heading"),
            )
        }
    }

    @Test
    fun backup_import_confirm_sheet_uses_destructive_component_heading() {
        val backup = source("ui/settings/SettingsBackupSection.kt")
        assertTrue(
            "备份导入确认改底部确认弹层并回到组件默认标题 heading",
            backup.contains("AppConfirmSheet(") &&
                backup.contains("AppConfirmSheetTexts(") &&
                backup.contains("AppConfirmSheetOptions(destructive = true, confirming = importInProgress)") &&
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
    fun theme_grid_switches_between_three_and_two_columns() {
        val themeSection = source("ui/settings/SettingsThemeSection.kt")
        assertTrue(
            "外观主题网格必须经 BoxWithConstraints 与 themePickerColumns 按可用宽度与字体倍率排布",
            themeSection.contains("BoxWithConstraints(") &&
                themeSection.contains("themePickerColumns(maxWidth.value, fontScale)"),
        )
        assertTrue(
            "窄宽与大字号降为 2 列，常规 3 列，复用现有宽度阈值与字体阈值",
            themeSection.contains("AppThreshold.FolderDualPaneListMinWidth") &&
                themeSection.contains("FontScaleOption.XLARGE.scale") &&
                themeSection.contains("THEME_PICKER_WIDE_COLUMNS: Int = 3") &&
                themeSection.contains("THEME_PICKER_NARROW_COLUMNS: Int = 2"),
        )
        assertTrue(
            "主题网格按 chunked 行排布并保持同行卡片等高",
            themeSection.contains("themes.chunked(columns)") &&
                themeSection.contains("height(IntrinsicSize.Max)") &&
                themeSection.contains("fillMaxHeight()"),
        )
    }
}
