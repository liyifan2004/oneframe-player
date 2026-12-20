/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；依赖主源码 ui.settings（appearanceThemeGridThemes、themePickerColumns）与 domain.AppThemeId；读取 SettingsThemeSection.kt 与 strings_settings 中英资源
[OUTPUT]: 导出 SettingsThemeGridPolicyTest（九套主题全开放且顺序固定、主题选择器 3 列常规/2 列窄宽与大字号纯规则、主题卡源码门禁与九套主题名中英资源齐备，4 个用例）
[POS]: test/ui/settings 的外观主题选择器纯规则与源码门禁。锁定九套主题全部可预览可选、每卡为色板界面缩略预览并显示主题名、当前主题带选中描边与勾选、3 列网格在窄屏或大字号降 2 列，以及旧主题提示与两行说明文案已移除。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import com.liyifan.oneframe.domain.AppThemeId
import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SettingsThemeGridPolicyTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun resource(relativePath: String): String {
        val candidates = listOf(
            File(workingDir, "src/main/res/$relativePath"),
            File(workingDir, "app/src/main/res/$relativePath"),
        )
        return candidates.first { it.isFile }.readText(Charsets.UTF_8)
    }

    @Test
    fun appearance_grid_lists_only_themes_matching_current_lightness() {
        assertEquals(
            listOf(
                AppThemeId.ZINC_LIGHT,
                AppThemeId.PAPER_CINNABAR,
                AppThemeId.MOON_BAMBOO,
                AppThemeId.ROSE_PLUM,
            ),
            appearanceThemeGridThemes(dark = false),
        )
        assertEquals(
            listOf(
                AppThemeId.ZINC_DARK,
                AppThemeId.INK_GILT,
                AppThemeId.PINE_PERSIMMON,
                AppThemeId.NIGHT_BERRY,
                AppThemeId.AMOLED_BLACK,
            ),
            appearanceThemeGridThemes(dark = true),
        )
        assertEquals(
            "九套主题必须全部开放，浅色四套、深色五套",
            AppThemeId.entries.toSet(),
            (appearanceThemeGridThemes(dark = false) + appearanceThemeGridThemes(dark = true)).toSet(),
        )
    }

    @Test
    fun theme_picker_uses_three_columns_and_drops_to_two_on_narrow_width_or_large_font() {
        assertEquals(3, themePickerColumns(availableWidthDp = 296f, fontScale = 1f))
        assertEquals(3, themePickerColumns(availableWidthDp = 280f, fontScale = 1f))
        assertEquals(2, themePickerColumns(availableWidthDp = 279f, fontScale = 1f))
        assertEquals(2, themePickerColumns(availableWidthDp = 256f, fontScale = 1f))
        assertEquals(3, themePickerColumns(availableWidthDp = 411f, fontScale = 1.29f))
        assertEquals(2, themePickerColumns(availableWidthDp = 411f, fontScale = 1.3f))
        assertEquals(2, themePickerColumns(availableWidthDp = 411f, fontScale = 2f))
        assertEquals(3, themePickerColumns(availableWidthDp = 411f, fontScale = Float.NaN))
        assertEquals(3, themePickerColumns(availableWidthDp = Float.NaN, fontScale = 1f))
    }
    private fun themeSectionSource(): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/settings/SettingsThemeSection.kt" }
        .readText(Charsets.UTF_8)

    @Test
    fun theme_grid_lists_all_nine_themes_without_legacy_hint() {
        val source = themeSectionSource()
        assertTrue(
            "ThemeGrid 使用九套主题列表与 SettingLabel 标题层级",
            source.contains("appearanceThemeGridThemes(effectiveTheme.isDark)") &&
                source.contains("SettingLabel(") &&
                source.contains("R.string.settings_theme_section_title") &&
                source.contains("R.string.settings_theme_section_subtitle"),
        )
        assertFalse(
            "外观页不得再渲染旧主题提示或两行主题说明",
            source.contains("settings_theme_legacy_hint") ||
                source.contains("themeDescriptionRes") ||
                source.contains("isLegacyAppearanceTheme"),
        )
        val code = KotlinSourceScanner.maskNonCode(source)
        assertTrue(
            "ThemeGrid 经 BoxWithConstraints 与 themePickerColumns 决定列数并分块成行等高排布",
            code.contains("BoxWithConstraints(") &&
                code.contains("themePickerColumns(maxWidth.value, fontScale)") &&
                code.contains("themes.chunked(columns)") &&
                code.contains("height(IntrinsicSize.Max)") &&
                code.contains("weight(1f)") &&
                code.contains("fillMaxHeight()"),
        )
    }

    @Test
    fun theme_card_is_selectable_with_shared_border_and_check_badge() {
        val source = themeSectionSource()
        val code = KotlinSourceScanner.maskNonCode(source)
        val cardStart = code.indexOf("private fun ThemeCard(")
        val badgeStart = code.indexOf("private fun ThemeSelectedBadge(")
        val miniStart = code.indexOf("private fun ThemeMiniPreview(")
        assertTrue(
            "应找到 ThemeCard、ThemeSelectedBadge 与 ThemeMiniPreview 实现",
            cardStart >= 0 && badgeStart > cardStart && miniStart > badgeStart,
        )
        val cardBlock = code.substring(cardStart, badgeStart)
        val badgeBlock = code.substring(badgeStart, miniStart)
        assertTrue(
            "主题卡是可选单选卡片，当前主题使用共享选中描边并带勾选徽标",
            cardBlock.contains("role = Role.RadioButton") &&
                cardBlock.contains("selected = selected") &&
                cardBlock.contains("selectableCardBorder(selected = selected, shape = shape)") &&
                cardBlock.contains("rememberAppFocusIndicationForShape(shape)") &&
                cardBlock.contains("if (selected)") &&
                cardBlock.contains("ThemeSelectedBadge()"),
        )
        assertTrue(
            "选中徽标使用强调色底与勾选图标",
            badgeBlock.contains("AppIcons.Check") &&
                badgeBlock.contains("appDesignPalette.accent") &&
                badgeBlock.contains("appDesignPalette.onAccent"),
        )
        assertTrue(
            "主题卡下方只显示主题名并使用 item 字阶与字符串资源",
            cardBlock.contains("text = title") &&
                cardBlock.contains("AppTextStyles.item") &&
                cardBlock.contains("maxLines = 2") &&
                source.contains("stringResource(themeTitleRes(theme))"),
        )
    }

    @Test
    fun theme_mini_preview_draws_palette_swatches() {
        val code = KotlinSourceScanner.maskNonCode(themeSectionSource())
        val miniBlock = code.substring(code.indexOf("private fun ThemeMiniPreview("))
        assertTrue(
            "缩略预览以该主题色板绘制背景、表面、文字与强调色",
            miniBlock.contains("palette.background") &&
                miniBlock.contains("palette.surface") &&
                miniBlock.contains("palette.textPrimary") &&
                miniBlock.contains("palette.accent") &&
                miniBlock.contains("AppThemePreviewTokens.previewHeight"),
        )
    }

    @Test
    fun all_nine_theme_names_exist_in_both_locales_and_legacy_hint_is_removed() {
        val zh = resource("values/strings_settings.xml")
        val en = resource("values-en/strings_settings.xml")
        listOf(
            "settings_theme_zinc_light_title",
            "settings_theme_zinc_dark_title",
            "settings_theme_paper_cinnabar_title",
            "settings_theme_ink_gilt_title",
            "settings_theme_pine_persimmon_title",
            "settings_theme_moon_bamboo_title",
            "settings_theme_rose_plum_title",
            "settings_theme_night_berry_title",
            "settings_theme_amoled_black_title",
        ).forEach { name ->
            assertTrue("中文字符串缺少 $name", zh.contains("<string name=\"$name\">"))
            assertTrue("英文字符串缺少 $name", en.contains("<string name=\"$name\">"))
        }
        assertFalse("中文旧主题提示已删除", zh.contains("settings_theme_legacy_hint"))
        assertFalse("英文旧主题提示已删除", en.contains("settings_theme_legacy_hint"))
        assertTrue("中文主题说明区分浅色与深色", zh.contains("浅色主题") && zh.contains("深色主题"))
        assertTrue("英文主题说明区分浅色与深色", en.contains("Light themes") && en.contains("Dark themes"))
    }
}
