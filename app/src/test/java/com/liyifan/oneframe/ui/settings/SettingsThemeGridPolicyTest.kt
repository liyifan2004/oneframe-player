/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/settings/SettingsThemeSection.kt 与中英 strings_settings.xml 资源
[OUTPUT]: 导出 SettingsThemeGridPolicyTest（模式四档与强调色三档独立渲染、外观预览卡与强调色迷你样张使用当前模式 × 强调色真实色板、三张强调色色卡等高与共享选中描边及勾选徽标、模式与强调色中英资源齐备，4 个用例）
[POS]: test/ui/settings 的外观选择器源码门禁。锁定四档模式 + 三档强调色替代旧九套主题网格，预览卡与色卡由 appDesignPalette(mode, accent, systemDark) 取色，模式与强调色独立回调且不联动。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppThemeMode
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

    private fun themeSectionSource(): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/settings/SettingsThemeSection.kt" }
        .readText(Charsets.UTF_8)

    @Test
    fun mode_options_and_accent_cards_cover_all_entries_with_stable_tags() {
        assertEquals(4, AppThemeMode.entries.size)
        assertEquals(3, AppAccentId.entries.size)
        val code = KotlinSourceScanner.maskNonCode(themeSectionSource())
        assertTrue(
            "模式区块遍历四档模式并挂 appearance_mode_* testTag",
            code.contains("AppThemeMode.entries.forEach") &&
                code.contains(".testTag(appearanceModeTestTag(mode))") &&
                code.contains("appearanceModeTestTag"),
        )
        assertTrue(
            "强调色区块遍历三档强调色并挂 appearance_accent_* testTag",
            code.contains("AppAccentId.entries.forEach") &&
                code.contains(".testTag(appearanceAccentTestTag(accent))") &&
                code.contains("appearanceAccentTestTag"),
        )
        assertFalse(
            "不得继续引用旧九套主题网格与旧主题枚举",
            code.contains("AppThemeId") ||
                code.contains("ThemeGrid(") ||
                code.contains("appearanceThemeGridThemes") ||
                code.contains("themePickerColumns"),
        )
    }

    @Test
    fun preview_card_and_accent_cards_use_selected_appearance_palette() {
        val source = themeSectionSource()
        val code = KotlinSourceScanner.maskNonCode(source)
        val previewStart = code.indexOf("internal fun AppearancePreviewCard(")
        val modeStart = code.indexOf("internal fun AppearanceModeSection(")
        val accentStart = code.indexOf("internal fun AccentColorSection(")
        val cardStart = code.indexOf("private fun AccentCard(")
        assertTrue(
            "外观预览卡必须按当前模式与强调色经 appDesignPalette(mode, accent, systemDark) 取色",
            previewStart >= 0 &&
                modeStart > previewStart &&
                code.substring(previewStart, modeStart).contains("mode = appearance.mode") &&
                code.substring(previewStart, modeStart).contains("accent = appearance.accent") &&
                code.substring(previewStart, modeStart).contains("systemDark = systemDark") &&
                code.substring(previewStart, modeStart).contains("appDesignPalette(") &&
                code.substring(previewStart, modeStart).contains("AppThemePreviewTokens.previewHeight") &&
                !code.substring(previewStart, modeStart).contains("OneFrameTheme("),
        )
        assertTrue(
            "强调色色卡以当前模式与该强调色经色板工厂取色并绘制迷你样张与色卡标签",
            accentStart >= 0 &&
                cardStart > accentStart &&
                code.substring(cardStart).contains("mode = mode") &&
                code.substring(cardStart).contains("accent = accent") &&
                code.substring(cardStart).contains("systemDark = systemDark") &&
                code.substring(cardStart).contains("appDesignPalette(") &&
                code.substring(cardStart).contains("AccentMiniPreview(") &&
                code.substring(cardStart).contains("AppTextStyles.item") &&
                code.substring(cardStart).contains("maxLines = 2"),
        )
        assertTrue(
            "迷你样张用该强调色绘制主按钮、进度条与芯片",
            code.contains("private fun AccentMiniPreview(") &&
                code.contains("palette.accent") &&
                code.contains("palette.onAccent") &&
                code.contains("palette.accentSoft") &&
                code.contains("palette.onAccentSoft") &&
                code.contains("AppThemePreviewTokens.swatchHeight"),
        )
    }

    @Test
    fun accent_cards_are_equal_width_with_shared_selected_border_and_badge() {
        val code = KotlinSourceScanner.maskNonCode(themeSectionSource())
        val accentStart = code.indexOf("internal fun AccentColorSection(")
        val cardStart = code.indexOf("private fun AccentCard(")
        assertTrue("应找到 AccentColorSection 与 AccentCard 实现", accentStart >= 0 && cardStart > accentStart)
        val sectionBlock = code.substring(accentStart, cardStart)
        val cardBlock = code.substring(cardStart)
        assertTrue(
            "三张强调色色卡放在等高单行并以 weight(1f) 等宽排布",
            sectionBlock.contains("height(IntrinsicSize.Max)") &&
                sectionBlock.contains(".weight(1f)") &&
                sectionBlock.contains(".fillMaxHeight()") &&
                sectionBlock.contains("Arrangement.spacedBy("),
        )
        assertTrue(
            "色卡为 Role.RadioButton 可选卡片并复用共享选中描边与勾选徽标",
            cardBlock.contains("role = Role.RadioButton") &&
                cardBlock.contains("selectableCardBorder(selected = selected, shape = shape)") &&
                cardBlock.contains("AppearanceSelectedBadge()") &&
                cardBlock.contains("if (selected)") &&
                cardBlock.contains("rememberAppFocusIndicationForShape(shape)"),
        )
        val badgeStart = code.indexOf("private fun AppearanceSelectedBadge(")
        assertTrue("应找到 AppearanceSelectedBadge 实现", badgeStart >= 0)
        val badgeBlock = code.substring(badgeStart)
        assertTrue(
            "选中徽标使用强调色底与勾选图标",
            badgeBlock.contains("AppIcons.Check") &&
                badgeBlock.contains("appDesignPalette.accent") &&
                badgeBlock.contains("appDesignPalette.onAccent"),
        )
    }

    @Test
    fun appearance_mode_and_accent_resources_exist_in_both_locales() {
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
    }
}
