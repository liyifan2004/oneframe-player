/*
[INPUT]: 依赖 JUnit 4、java.io.File、test/testing.KotlinSourceScanner；依赖 domain（AppAppearance、AppThemeMode、AppAccentId）与主源码 ui.settings（appearanceModeTestTag、appearanceAccentTestTag、appearanceModeLabelRes、appearanceAccentLabelRes）；读取 SettingsThemeSection.kt、SettingsAppearancePage.kt、SettingsLabelMappings.kt、SettingsScreen.kt 与中英 strings_settings.xml
[OUTPUT]: 导出 AppearanceModePolicyTest（四档模式与三强调色 testTag 契约、模式与强调色区块源码门禁、旧主题网格移除、外观页声明顺序与互不联动写回、标签映射与中英资源齐备，9 个用例）
[POS]: test/ui/settings 的外观模式与强调色选择纯规则与源码门禁。锁定四选一模式与三选一强调色独立选择、不联动并走 repository::setAppearance 落库，替代旧九套主题网格。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AppearanceModePolicyTest {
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
    fun mode_and_accent_test_tags_and_enums_match_contract() {
        assertEquals(4, AppThemeMode.entries.size)
        assertEquals(3, AppAccentId.entries.size)
        assertEquals("appearance_mode_system", appearanceModeTestTag(AppThemeMode.SYSTEM))
        assertEquals("appearance_mode_light", appearanceModeTestTag(AppThemeMode.LIGHT))
        assertEquals("appearance_mode_dark", appearanceModeTestTag(AppThemeMode.DARK))
        assertEquals("appearance_mode_black", appearanceModeTestTag(AppThemeMode.BLACK))
        assertEquals("appearance_accent_amber", appearanceAccentTestTag(AppAccentId.AMBER))
        assertEquals("appearance_accent_moss", appearanceAccentTestTag(AppAccentId.MOSS))
        assertEquals("appearance_accent_berry", appearanceAccentTestTag(AppAccentId.BERRY))
        assertEquals("四档模式 testTag 必须互异", 4, AppThemeMode.entries.map { appearanceModeTestTag(it) }.toSet().size)
        assertEquals("三强调色 testTag 必须互异", 3, AppAccentId.entries.map { appearanceAccentTestTag(it) }.toSet().size)
        assertEquals(AppAppearance(AppThemeMode.LIGHT, AppAccentId.AMBER), AppAppearance())
    }

    @Test
    fun mode_and_accent_are_independent_value_selections() {
        val base = AppAppearance(AppThemeMode.SYSTEM, AppAccentId.AMBER)
        val modeChanged = base.copy(mode = AppThemeMode.BLACK)
        assertEquals("切换模式不改变强调色", AppAccentId.AMBER, modeChanged.accent)
        assertEquals(AppThemeMode.BLACK, modeChanged.mode)
        val accentChanged = base.copy(accent = AppAccentId.BERRY)
        assertEquals("切换强调色不改变模式", AppThemeMode.SYSTEM, accentChanged.mode)
        assertEquals(AppAccentId.BERRY, accentChanged.accent)
        assertNotEquals(modeChanged, accentChanged)
        assertEquals(base, base.copy(mode = base.mode))
        assertEquals(base, base.copy(accent = base.accent))
    }

    @Test
    fun appearance_mode_section_renders_four_modes_with_radio_semantics() {
        val themeSection = source("ui/settings/SettingsThemeSection.kt")
        assertTrue(
            "模式区块必须遍历 AppThemeMode.entries 并挂 testTag 与 RadioButton 语义",
            themeSection.contains("internal fun AppearanceModeSection(") &&
                themeSection.contains("AppThemeMode.entries.forEach") &&
                themeSection.contains(".testTag(appearanceModeTestTag(mode))") &&
                themeSection.contains("role = Role.RadioButton") &&
                themeSection.contains("selectableGroup()") &&
                themeSection.contains("R.string.appearance_mode_title"),
        )
    }

    @Test
    fun accent_color_section_renders_three_cards_with_radio_semantics() {
        val themeSection = source("ui/settings/SettingsThemeSection.kt")
        assertTrue(
            "强调色区块必须遍历 AppAccentId.entries 三张等宽色卡并挂 testTag 与 RadioButton 语义",
            themeSection.contains("internal fun AccentColorSection(") &&
                themeSection.contains("AppAccentId.entries.forEach") &&
                themeSection.contains(".testTag(appearanceAccentTestTag(content.accent))") &&
                themeSection.contains("R.string.appearance_accent_title") &&
                themeSection.contains("weight(1f)"),
        )
    }

    @Test
    fun appearance_theme_section_drops_legacy_theme_grid() {
        val themeSection = source("ui/settings/SettingsThemeSection.kt")
        assertFalse(
            "主题区块不得再引用旧九套主题枚举或主题网格",
            themeSection.contains("AppThemeId") ||
                themeSection.contains("appearanceThemeGridThemes") ||
                themeSection.contains("ThemeGrid(") ||
                themeSection.contains("themePickerColumns"),
        )
    }

    @Test
    fun appearance_page_declares_preview_mode_accent_and_font_scale_order() {
        val page = source("ui/settings/SettingsAppearancePage.kt")
        assertTrue(
            "外观页按预览、模式四选一、强调色三选一顺序声明",
            page.contains("settingsAppearanceItems(") &&
                page.contains("AppearanceModeSection(") &&
                page.contains("AccentColorSection(") &&
                page.indexOf("appearance-preview") < page.indexOf("appearance-mode") &&
                page.indexOf("appearance-mode") < page.indexOf("appearance-accent") &&
                page.indexOf("appearance-accent") < page.indexOf("font-scale"),
        )
        assertTrue(
            "模式与强调色各自 copy 单字段写入",
            page.contains("appearance.copy(mode = mode)") &&
                page.contains("appearance.copy(accent = accent)") &&
                page.contains("actions.onAppearanceChange("),
        )
    }

    @Test
    fun appearance_page_drops_legacy_follow_system_and_theme_callbacks() {
        val page = source("ui/settings/SettingsAppearancePage.kt")
        assertFalse(
            "外观页不得保留旧跟随系统开关与主题卡回调",
            page.contains("onFollowSystemThemeChange") ||
                page.contains("onThemeSelect") ||
                page.contains("AppThemeId"),
        )
    }

    @Test
    fun appearance_changes_persist_through_repository_set_appearance() {
        val screen = source("ui/settings/SettingsScreen.kt")
        assertTrue(
            "外观写入统一经 repository::setAppearance 落库",
            screen.contains("onAppearanceChange = repository::setAppearance"),
        )
    }

    @Test
    fun appearance_labels_and_resources_exist_in_both_locales() {
        val mappings = source("ui/settings/SettingsLabelMappings.kt")
        listOf(
            "AppThemeMode.SYSTEM -> R.string.appearance_mode_system",
            "AppThemeMode.LIGHT -> R.string.appearance_mode_light",
            "AppThemeMode.DARK -> R.string.appearance_mode_dark",
            "AppThemeMode.BLACK -> R.string.appearance_mode_black",
            "AppAccentId.AMBER -> R.string.appearance_accent_amber",
            "AppAccentId.MOSS -> R.string.appearance_accent_moss",
            "AppAccentId.BERRY -> R.string.appearance_accent_berry",
        ).forEach { mapping ->
            assertTrue("标签映射缺少 $mapping", mappings.contains(mapping))
        }
        val zh = resource("values/strings_settings.xml")
        val en = resource("values-en/strings_settings.xml")
        listOf(
            "appearance_mode_title",
            "appearance_mode_subtitle",
            "appearance_mode_system",
            "appearance_mode_light",
            "appearance_mode_dark",
            "appearance_mode_black",
            "appearance_accent_title",
            "appearance_accent_subtitle",
            "appearance_accent_amber",
            "appearance_accent_moss",
            "appearance_accent_berry",
        ).forEach { name ->
            assertTrue("中文字符串缺少 $name", zh.contains("<string name=\"$name\">"))
            assertTrue("英文字符串缺少 $name", en.contains("<string name=\"$name\">"))
        }
        assertTrue(zh.contains("<string name=\"appearance_mode_black\">纯黑</string>"))
        assertTrue(en.contains("<string name=\"appearance_mode_black\">Black</string>"))
    }
}
