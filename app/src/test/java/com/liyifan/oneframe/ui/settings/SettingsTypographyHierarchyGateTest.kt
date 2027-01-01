/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/settings 下全部 Kotlin 源文件与主源码 libraryStatsColumns 纯规则
[OUTPUT]: 导出 SettingsTypographyHierarchyGateTest（设置页禁止 legacy 字体角色与内联 FontWeight/裸 Color、禁止 tween 与 legacy 动效 token 并校验转场经 MotionPolicy 解析、选中描边使用 Motion 泛型 spring、分组标题用 AppTextStyles.heading、条目标题与子项标题用 AppTextStyles.item、说明文字用 AppTextStyles.caption 且为 textSecondary、统计大数字用 display 等宽数字、统计卡大字号降单列纯规则与源码门禁，6 个用例）
[POS]: test/ui/settings 的设计字阶与语义色收敛门禁。把设置页三级字阶（分组标题 > 条目标题 > 说明文字）与 legacy token 清零沉降为可执行断言，防止字号层级倒挂与旧 MaterialTheme.typography 回潮。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SettingsTypographyHierarchyGateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun settingsSources(): List<Pair<String, String>> = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .filter { KotlinSourceScanner.relativePath(it, mainJavaDir).startsWith("ui/settings/") }
        .map { file -> KotlinSourceScanner.relativePath(file, mainJavaDir) to file.readText(Charsets.UTF_8) }

    private fun rawSource(path: String): String = settingsSources().first { it.first == path }.second

    private fun functionBlock(source: String, signature: String, nextMarker: String): String {
        val start = source.indexOf(signature)
        assertTrue("找不到函数声明 $signature", start >= 0)
        val next = source.indexOf(nextMarker, start + signature.length)
        val end = if (next > start) next else source.length
        return source.substring(start, end)
    }

    @Test
    fun settings_sources_drop_legacy_typography_weight_and_color_literals() {
        val violations = settingsSources().flatMap { (path, source) ->
            val code = KotlinSourceScanner.maskNonCode(source)
            val problems = mutableListOf<String>()
            if (code.contains("MaterialTheme.typography") || code.contains("AppTypography.")) {
                problems += "legacy typography"
            }
            if (code.contains("FontWeight.")) problems += "inline FontWeight"
            if (Regex("""\bColor\.""").containsMatchIn(code)) problems += "bare Color token"
            problems.map { "$path: $it" }
        }
        assertTrue("ui/settings 不得残留 legacy 字体角色、内联字重或裸 Color 引用：\n${violations.joinToString("\n")}", violations.isEmpty())
    }

    @Test
    fun legacy_motion_tokens_are_removed_from_settings_sources() {
        val violations = settingsSources().flatMap { (path, source) ->
            val code = KotlinSourceScanner.maskNonCode(source)
            listOf("MotionDuration", "MotionEasing", "tween(").filter { token -> code.contains(token) }
                .map { token -> "$path: $token" }
        }
        assertTrue("ui/settings 不得残留 tween 或 legacy 动效 token：\n${violations.joinToString("\n")}", violations.isEmpty())
        val screen = rawSource("ui/settings/SettingsScreen.kt")
        assertTrue(
            "设置页转场按 LocalMotionOptions 经 MotionPolicy.resolve 解析进出规格、位移与横向滑动弹簧（默认关闭等价 Motion.Enter/Exit 与 short/micro，增强与长动效由 MotionOptionsTest 锁定数值）",
            screen.contains("LocalMotionOptions.current") &&
                screen.contains("MotionPolicy.resolve(motionOptions)") &&
                screen.contains("transitionMotion.enterSpec") &&
                screen.contains("transitionMotion.exitSpec") &&
                screen.contains("transitionMotion.enterOffsetY") &&
                screen.contains("transitionMotion.exitOffsetY") &&
                screen.contains("transitionMotion.enterSlideSpec") &&
                screen.contains("transitionMotion.exitSlideSpec"),
        )
        val components = rawSource("ui/settings/SettingsComponents.kt")
        assertTrue(
            "选中描边颜色与宽度动画使用 Motion.microSpring 且保留绘制阶段读取 State",
            Regex("""val borderColor = animateColorAsState\([\s\S]*?animationSpec = Motion\.microSpring\(\),[\s\S]*?val borderWidth = animateDpAsState\([\s\S]*?animationSpec = Motion\.microSpring\(\),[\s\S]*?drawWithContent \{""").containsMatchIn(components),
        )
    }

    @Test
    fun group_headings_use_heading_role_and_primary_color() {
        listOf(
            "ui/settings/SettingsOverviewPage.kt",
            "ui/settings/SettingsOverviewContent.kt",
        ).forEach { path ->
            val block = functionBlock(rawSource(path), "overviewGroupTitleRes(groupSpec.group)", "Spacer(")
            assertTrue(
                "$path 分组标题必须使用 AppTextStyles.heading 与 textPrimary 且保留 heading 语义",
                block.contains("style = AppTextStyles.heading") &&
                    block.contains("color = appDesignPalette.textPrimary") &&
                    block.contains("heading()"),
            )
        }
        val components = rawSource("ui/settings/SettingsComponents.kt")
        val groupHeading = functionBlock(components, "internal fun SettingsGroupHeading(", "internal fun Modifier.selectableCardBorder(")
        assertTrue(
            "SettingsGroupHeading 必须使用 AppTextStyles.heading 与 textPrimary 且保留 heading 语义",
            groupHeading.contains("style = AppTextStyles.heading") &&
                groupHeading.contains("color = appDesignPalette.textPrimary") &&
                groupHeading.contains("heading()") &&
                !groupHeading.contains("AppTextStyles.item"),
        )
        val stats = rawSource("ui/settings/SettingsLibraryStatsSection.kt")
        assertTrue(
            "统计分区标题复用 SettingsGroupHeading（heading 层级）",
            stats.contains("SettingsGroupHeading(title = stringResource(R.string.settings_stats_title))"),
        )
    }

    @Test
    fun entry_titles_and_subitem_titles_use_item_role() {
        val components = rawSource("ui/settings/SettingsComponents.kt")
        val blocks = listOf(
            "SettingsEntryRow" to functionBlock(components, "internal fun SettingsEntryRow(", "@Composable"),
            "SettingLabel" to functionBlock(components, "internal fun SettingLabel(", "/**"),
            "SwitchRow" to functionBlock(components, "internal fun SwitchRow(", "@Composable"),
        )
        blocks.forEach { (name, block) ->
            assertTrue(
                "$name 标题必须使用 AppTextStyles.item 与 textPrimary",
                block.contains("style = AppTextStyles.item") &&
                    block.contains("appDesignPalette.textPrimary"),
            )
        }
        val help = rawSource("ui/settings/SettingsHelpSection.kt")
        val helpEntry = functionBlock(help, "private fun HelpEntry(", "private fun ")
        assertTrue(
            "帮助条目标题使用 AppTextStyles.item、正文使用 AppTextStyles.body",
            helpEntry.contains("style = AppTextStyles.item") &&
                helpEntry.contains("style = AppTextStyles.body"),
        )
        val preview = rawSource("ui/settings/SubtitlePreviewSection.kt")
        val previewTitle = functionBlock(preview, "settings_subtitle_preview_title", "Box(")
        assertTrue("字幕预览标题使用 AppTextStyles.item", previewTitle.contains("style = AppTextStyles.item"))
        val theme = rawSource("ui/settings/SettingsThemeSection.kt")
        val modeOption = functionBlock(theme, "private fun AppearanceModeOption(", "private fun ModeRadioIndicator(")
        assertTrue("模式选项标题使用 AppTextStyles.item", modeOption.contains("style = AppTextStyles.item"))
        val accentCard = functionBlock(theme, "private fun AccentCard(", "private fun AccentMiniPreview(")
        assertTrue("强调色卡标题使用 AppTextStyles.item", accentCard.contains("style = AppTextStyles.item"))
    }

    @Test
    fun captions_use_caption_role_and_secondary_color() {
        val components = rawSource("ui/settings/SettingsComponents.kt")
        val captionTargets = listOf(
            "SettingsEntryRow" to functionBlock(components, "internal fun SettingsEntryRow(", "@Composable"),
            "SettingLabel" to functionBlock(components, "internal fun SettingLabel(", "/**"),
            "SwitchRow" to functionBlock(components, "internal fun SwitchRow(", "@Composable"),
        )
        captionTargets.forEach { (name, block) ->
            assertTrue(
                "$name 说明文字必须使用 AppTextStyles.caption 与 textSecondary",
                block.contains("style = AppTextStyles.caption") &&
                    block.contains("appDesignPalette.textSecondary"),
            )
        }
        val stats = rawSource("ui/settings/SettingsLibraryStatsSection.kt")
        assertTrue(
            "统计卡标签与排行标题使用 caption textSecondary，统计大数字使用 display 等宽数字",
            stats.contains("R.string.settings_stats_top_folders_label") &&
                stats.contains("style = AppTextStyles.display.tabular()") &&
                Regex("""style = AppTextStyles\.caption,[\s\S]{0,80}?color = appDesignPalette\.textSecondary""")
                    .findAll(stats).count() >= 2,
        )
        val overview = rawSource("ui/settings/SettingsOverviewPage.kt")
        assertTrue(
            "搜索结果数使用 caption 等宽数字与 textSecondary",
            overview.contains("style = AppTextStyles.caption.tabular()") &&
                overview.contains("color = appDesignPalette.textSecondary"),
        )
    }

    @Test
    fun library_stats_columns_collapse_to_single_column_for_large_font() {
        assertEquals(LIBRARY_STATS_COLUMNS_DEFAULT, 2)
        assertEquals(LIBRARY_STATS_COLUMNS_LARGE_FONT, 1)
        assertEquals(2, libraryStatsColumns(1f))
        assertEquals(2, libraryStatsColumns(1.29f))
        assertEquals(1, libraryStatsColumns(1.3f))
        assertEquals(1, libraryStatsColumns(2f))
        val stats = rawSource("ui/settings/SettingsLibraryStatsSection.kt")
        assertTrue(
            "统计卡按字体倍率分列并逐行排布",
            stats.contains("libraryStatsColumns(LocalDensity.current.fontScale)") &&
                stats.contains("tiles.chunked(columns)"),
        )
    }
}
