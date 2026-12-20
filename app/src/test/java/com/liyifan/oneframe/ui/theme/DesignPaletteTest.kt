/*
[INPUT]: 依赖 JUnit 4；依赖 Compose ui.graphics（Color、compositeOver）、ui.unit.dp、domain（AppAppearance、AppAppearancePolicy、AppThemeMode、AppAccentId、LegacyThemeId）与 ui.theme（AppDesignPalette、appDesignPalette、withHighContrast、deepColor、controlTrack、toLegacyAppColors、LocalAppDesignPalette、LocalAppColors、AppColors 派生扩展、AppIconSize、Motion、MotionSpring、MotionDuration）
[OUTPUT]: 导出 DesignPaletteTest（色板工厂确定性与 compositeOver 合成、SYSTEM 解析永不进入 BLACK、AppDesignPalette.accentId/resolvedMode 与工厂一致、AppAppearancePolicy.migrateLegacy 九旧主题 9 × 2 迁移表与非法值回退、旧 AppColors 19 字段与派生扩展逐项指向新 token（含 inactiveTrack→controlTrack、surfaceHigh→surfaceSunken）、CompositionLocal 默认值源码门禁、强调色 deepColor、四档图标尺寸与旧 13 档保留、三档 spring 阻尼 1.0 与进出预设，9 个用例）
[POS]: test/ui/theme 的新色板工厂与兼容别名契约单测。锁定四档模式 × 三强调色纯函数确定性、旧九套存储键迁移表与 legacy 兼容字段重指向规则，防止色板工厂与兼容别名漂移。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppAppearancePolicy
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.LegacyThemeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

class DesignPaletteTest {
    private fun assertColorEquals(label: String, expected: Color, actual: Color) {
        val tolerance = 1f / 255f
        assertEquals("$label red", expected.red, actual.red, tolerance)
        assertEquals("$label green", expected.green, actual.green, tolerance)
        assertEquals("$label blue", expected.blue, actual.blue, tolerance)
        assertEquals("$label alpha", expected.alpha, actual.alpha, tolerance)
    }

    private val resolvedModes = listOf(AppThemeMode.LIGHT, AppThemeMode.DARK, AppThemeMode.BLACK)

    @Test
    fun theme_mode_resolve_maps_system_to_light_or_dark_and_never_black() {
        assertEquals(AppThemeMode.LIGHT, AppThemeMode.SYSTEM.resolve(systemDark = false))
        assertEquals(AppThemeMode.DARK, AppThemeMode.SYSTEM.resolve(systemDark = true))
        assertEquals(AppThemeMode.LIGHT, AppThemeMode.LIGHT.resolve(systemDark = true))
        assertEquals(AppThemeMode.DARK, AppThemeMode.DARK.resolve(systemDark = false))
        assertEquals(AppThemeMode.BLACK, AppThemeMode.BLACK.resolve(systemDark = false))
        assertEquals(AppThemeMode.BLACK, AppThemeMode.BLACK.resolve(systemDark = true))
        assertNotEquals(AppThemeMode.BLACK, AppThemeMode.SYSTEM.resolve(systemDark = true))
        assertNotEquals(AppThemeMode.BLACK, AppThemeMode.SYSTEM.resolve(systemDark = false))
    }

    @Test
    fun palette_factory_is_deterministic_and_composites_soft_tokens() {
        AppThemeMode.entries.forEach { mode ->
            AppAccentId.entries.forEach { accent ->
                val first = appDesignPalette(mode, accent)
                val second = appDesignPalette(mode, accent)
                assertEquals("同参数两次调用结果必须相同", first, second)
                assertEquals("accentId 必须等于工厂入参", accent, first.accentId)
                assertEquals("resolvedMode 必须等于 mode.resolve(false)", mode.resolve(systemDark = false), first.resolvedMode)
                val resolvedFalse = mode.resolve(systemDark = false)
                val resolvedTrue = mode.resolve(systemDark = true)
                val withSystemDark = appDesignPalette(mode, accent, systemDark = true)
                assertEquals("resolvedMode 必须等于 mode.resolve(true)", resolvedTrue, withSystemDark.resolvedMode)
                assertEquals("accentId 不随系统明暗变化", accent, withSystemDark.accentId)
                assertNotEquals("已解析模式永不等于 SYSTEM", AppThemeMode.SYSTEM, first.resolvedMode)
                assertEquals("resolve(false) 与默认参数一致", first, appDesignPalette(resolvedFalse, accent))
                assertEquals(
                    "resolve(true) 与 systemDark 参数一致",
                    appDesignPalette(resolvedTrue, accent),
                    withSystemDark,
                )
                assertEquals("focusRing 必须等于 accent", first.accent, first.focusRing)
                val accentAlpha = if (resolvedFalse == AppThemeMode.LIGHT) 0.14f else 0.20f
                assertColorEquals(
                    "accentSoft 必须为 accent 以 $accentAlpha 叠 surface",
                    first.accent.copy(alpha = accentAlpha).compositeOver(first.surface),
                    first.accentSoft,
                )
                assertColorEquals(
                    "dangerSoft 必须为 danger 以 0.12 叠 surface",
                    first.danger.copy(alpha = 0.12f).compositeOver(first.surface),
                    first.dangerSoft,
                )
            }
        }
        assertTrue(
            "SYSTEM 解析结果不得等于 BLACK 色板",
            appDesignPalette(AppThemeMode.SYSTEM, AppAccentId.AMBER) != appDesignPalette(AppThemeMode.BLACK, AppAccentId.AMBER),
        )
    }

    @Test
    fun on_accent_soft_follows_accent_spec() {
        val expected = mapOf(
            AppThemeMode.LIGHT to mapOf(
                AppAccentId.AMBER to 0xFF7C2D12,
                AppAccentId.MOSS to 0xFF3F6212,
                AppAccentId.BERRY to 0xFF9D174D,
            ),
            AppThemeMode.DARK to mapOf(
                AppAccentId.AMBER to 0xFFFDBA74,
                AppAccentId.MOSS to 0xFFB9DB86,
                AppAccentId.BERRY to 0xFFF9B4CC,
            ),
            AppThemeMode.BLACK to mapOf(
                AppAccentId.AMBER to 0xFFFDBA74,
                AppAccentId.MOSS to 0xFFB9DB86,
                AppAccentId.BERRY to 0xFFF9B4CC,
            ),
        )
        resolvedModes.forEach { mode ->
            AppAccentId.entries.forEach { accent ->
                assertColorEquals(
                    "$mode/$accent onAccentSoft",
                    Color(expected.getValue(mode).getValue(accent)),
                    appDesignPalette(mode, accent).onAccentSoft,
                )
            }
        }
    }

    @Test
    fun accent_deep_color_matches_light_palette_accent_and_control_track_mix() {
        AppAccentId.entries.forEach { accent ->
            assertEquals(
                "$accent deepColor 必须等于该强调色浅色模式 accent",
                appDesignPalette(AppThemeMode.LIGHT, accent).accent,
                accent.deepColor,
            )
            assertNotEquals("$accent LIGHT 与 DARK accent 必须不同", accent.deepColor, appDesignPalette(AppThemeMode.DARK, accent).accent)
        }
        resolvedModes.forEach { mode ->
            val palette = appDesignPalette(mode, AppAccentId.AMBER)
            val expectedTrack = Color(
                red = palette.borderHairline.red + (palette.textTertiary.red - palette.borderHairline.red) * 0.4f,
                green = palette.borderHairline.green + (palette.textTertiary.green - palette.borderHairline.green) * 0.4f,
                blue = palette.borderHairline.blue + (palette.textTertiary.blue - palette.borderHairline.blue) * 0.4f,
                alpha = 1f,
            )
            assertColorEquals("$mode controlTrack 必须为 borderHairline 6 : textTertiary 4 混色", expectedTrack, palette.controlTrack)
        }
    }

    @Test
    fun legacy_theme_ids_migrate_through_appearance_policy_for_all_nine_themes() {
        val expected: Map<LegacyThemeId, Pair<AppThemeMode, AppAccentId>> = mapOf(
            LegacyThemeId.ZINC_LIGHT to (AppThemeMode.LIGHT to AppAccentId.AMBER),
            LegacyThemeId.ZINC_DARK to (AppThemeMode.DARK to AppAccentId.AMBER),
            LegacyThemeId.PAPER_CINNABAR to (AppThemeMode.LIGHT to AppAccentId.BERRY),
            LegacyThemeId.INK_GILT to (AppThemeMode.DARK to AppAccentId.AMBER),
            LegacyThemeId.PINE_PERSIMMON to (AppThemeMode.DARK to AppAccentId.AMBER),
            LegacyThemeId.MOON_BAMBOO to (AppThemeMode.LIGHT to AppAccentId.MOSS),
            LegacyThemeId.ROSE_PLUM to (AppThemeMode.LIGHT to AppAccentId.BERRY),
            LegacyThemeId.NIGHT_BERRY to (AppThemeMode.DARK to AppAccentId.BERRY),
            LegacyThemeId.AMOLED_BLACK to (AppThemeMode.BLACK to AppAccentId.AMBER),
        )
        assertEquals(9, LegacyThemeId.entries.size)
        LegacyThemeId.entries.forEach { legacy ->
            val (mode, accent) = expected.getValue(legacy)
            assertEquals(
                "${legacy.storageKey} 固定模式迁移",
                AppAppearance(mode = mode, accent = accent),
                AppAppearancePolicy.migrateLegacy(legacy.storageKey, followSystemTheme = false),
            )
            assertEquals(
                "${legacy.storageKey} 跟随系统迁移保留强调色",
                AppAppearance(mode = AppThemeMode.SYSTEM, accent = accent),
                AppAppearancePolicy.migrateLegacy(legacy.storageKey, followSystemTheme = true),
            )
        }
        assertEquals(
            "非法旧主题键回退默认 LIGHT + AMBER",
            AppAppearance(AppThemeMode.LIGHT, AppAccentId.AMBER),
            AppAppearancePolicy.migrateLegacy("legacy_blue", followSystemTheme = false),
        )
        assertEquals(
            "缺失旧主题键且跟随系统只改模式",
            AppAppearance(AppThemeMode.SYSTEM, AppAccentId.AMBER),
            AppAppearancePolicy.migrateLegacy(null, followSystemTheme = true),
        )
        assertEquals(AppThemeMode.LIGHT, AppAppearancePolicy.parseMode("bogus"))
        assertEquals(AppAccentId.AMBER, AppAppearancePolicy.parseAccent("bogus"))
    }

    @Test
    fun legacy_app_colors_fields_point_to_new_design_tokens() {
        resolvedModes.forEach { mode ->
            AppAccentId.entries.forEach { accent ->
                val design = appDesignPalette(mode, accent)
                val legacy = design.toLegacyAppColors(isLight = mode == AppThemeMode.LIGHT)
                val label = "$mode/$accent"
                assertEquals("$label isLight", mode == AppThemeMode.LIGHT, legacy.isLight)
                assertColorEquals("$label background", design.bg, legacy.background)
                assertColorEquals("$label surface", design.surface, legacy.surface)
                assertColorEquals("$label surfaceElevated", design.surfaceSunken, legacy.surfaceElevated)
                assertColorEquals("$label surfaceHigh 重指向 surfaceSunken", design.surfaceSunken, legacy.surfaceHigh)
                assertColorEquals("$label outline", design.borderControl, legacy.outline)
                assertColorEquals("$label borderSubtle", design.borderHairline, legacy.borderSubtle)
                assertColorEquals("$label inactiveTrack 重指向 controlTrack", design.controlTrack, legacy.inactiveTrack)
                assertColorEquals("$label audioProgressTrack", design.surfaceSunken, legacy.audioProgressTrack)
                assertColorEquals("$label audioProgressBuffered", design.borderControl, legacy.audioProgressBuffered)
                assertColorEquals("$label audioProgressFill", design.accent, legacy.audioProgressFill)
                assertColorEquals("$label accent", design.accent, legacy.accent)
                assertColorEquals("$label onAccent", design.onAccent, legacy.onAccent)
                assertColorEquals("$label accentContainer", design.accentSoft, legacy.accentContainer)
                assertColorEquals("$label onAccentContainer", design.onAccentSoft, legacy.onAccentContainer)
                assertColorEquals("$label warning", design.warning, legacy.warning)
                assertColorEquals("$label error", design.danger, legacy.error)
                assertColorEquals("$label textPrimary", design.textPrimary, legacy.textPrimary)
                assertColorEquals("$label textSecondary", design.textSecondary, legacy.textSecondary)
                assertColorEquals("$label textTertiary", design.textTertiary, legacy.textTertiary)
                assertColorEquals("$label controlBorder", design.borderControl, legacy.controlBorder)
                assertColorEquals("$label inactiveTrackSeparator", design.borderHairline, legacy.inactiveTrackSeparator)
                assertColorEquals("$label errorContainerColor", design.dangerSoft, legacy.errorContainerColor)
                assertColorEquals("$label scrim", design.scrim, legacy.scrim)
                assertColorEquals("$label themePreviewPrimaryLine", design.accent, legacy.themePreviewPrimaryLine)
                assertColorEquals("$label themePreviewSecondaryLine", design.borderControl, legacy.themePreviewSecondaryLine)
                assertColorEquals("$label hiddenLabelSlotColor", design.textTertiary, legacy.hiddenLabelSlotColor)
                assertColorEquals("$label thumbnailPlaceholderIcon", design.textTertiary, legacy.thumbnailPlaceholderIcon)
                assertEquals("$label ColorScheme.outline", legacy.controlBorder, legacy.toColorScheme().outline)
                assertEquals("$label ColorScheme.outlineVariant", legacy.borderSubtle, legacy.toColorScheme().outlineVariant)
                assertEquals("$label ColorScheme.errorContainer", legacy.errorContainerColor, legacy.toColorScheme().errorContainer)
                assertEquals("$label ColorScheme.scrim", legacy.scrim, legacy.toColorScheme().scrim)
            }
        }
    }

    @Test
    fun composition_local_defaults_are_declared_from_the_light_amber_factory() {
        // CompositionLocal 的 defaultValue 在 Compose 运行时里是 internal，纯 JVM 测试读不到；
        // 改为源码门禁：两个 CompositionLocal 的默认值必须由色板工厂的 LIGHT + AMBER 生成，不许换成手写色值。
        val themeRoot = File("src/main/java/com/liyifan/oneframe/ui/theme")
        val designTokens = File(themeRoot, "DesignTokens.kt").readText()
        val color = File(themeRoot, "Color.kt").readText()
        assertTrue(
            "LocalAppDesignPalette 默认值必须来自 appDesignPalette(LIGHT, AMBER)",
            Regex(
                "val LocalAppDesignPalette = staticCompositionLocalOf \\{\\s*" +
                    "appDesignPalette\\(AppThemeMode.LIGHT, AppAccentId.AMBER\\)\\s*}",
            ).containsMatchIn(designTokens),
        )
        assertTrue(
            "LocalAppColors 默认值必须来自 appDesignPalette(LIGHT, AMBER).toLegacyAppColors(isLight = true)",
            Regex(
                "val LocalAppColors = staticCompositionLocalOf \\{\\s*" +
                    "appDesignPalette\\(AppThemeMode.LIGHT, AppAccentId.AMBER\\)" +
                    "\\.toLegacyAppColors\\(isLight = true\\)\\s*}",
            ).containsMatchIn(color),
        )
        val expected = appDesignPalette(AppThemeMode.LIGHT, AppAccentId.AMBER)
        assertEquals(AppThemeMode.LIGHT, expected.resolvedMode)
        assertEquals(AppAccentId.AMBER, expected.accentId)
        assertEquals(expected.controlTrack, expected.toLegacyAppColors(isLight = true).inactiveTrack)
        assertEquals(expected.surfaceSunken, expected.toLegacyAppColors(isLight = true).surfaceHigh)
    }

    @Test
    fun icon_size_tokens_expose_four_semantic_tiers_and_keep_legacy_thirteen() {
        assertEquals(16.dp, AppIconSize.inline)
        assertEquals(20.dp, AppIconSize.control)
        assertEquals(24.dp, AppIconSize.nav)
        assertEquals(32.dp, AppIconSize.empty)
        val legacySizes = listOf(
            AppIconSize.s12,
            AppIconSize.s14,
            AppIconSize.s16,
            AppIconSize.s18,
            AppIconSize.s20,
            AppIconSize.s22,
            AppIconSize.s24,
            AppIconSize.s28,
            AppIconSize.s32,
            AppIconSize.s36,
            AppIconSize.s40,
            AppIconSize.s44,
            AppIconSize.s48,
        )
        assertEquals("旧 13 档图标尺寸全部保留", 13, legacySizes.size)
        assertEquals(12.dp, AppIconSize.s12)
        assertEquals(48.dp, AppIconSize.s48)
        assertEquals(20.dp, AppIconSize.compact)
        assertEquals(24.dp, AppIconSize.standard)
        assertEquals(28.dp, AppIconSize.large)
        assertEquals(36.dp, AppIconSize.extraLarge)
    }

    @Test
    fun motion_tokens_expose_three_damped_springs_and_enter_exit_presets() {
        assertEquals(1f, Motion.micro.dampingRatio, 0.0001f)
        assertEquals(1200f, Motion.micro.stiffness, 0.0001f)
        assertEquals(1f, Motion.short.dampingRatio, 0.0001f)
        assertEquals(700f, Motion.short.stiffness, 0.0001f)
        assertEquals(1f, Motion.medium.dampingRatio, 0.0001f)
        assertEquals(420f, Motion.medium.stiffness, 0.0001f)
        assertEquals(8.dp, Motion.Enter.offsetY)
        assertEquals(0f, Motion.Enter.alphaFrom, 0.0001f)
        assertEquals(1f, Motion.Enter.alphaTo, 0.0001f)
        assertEquals(Motion.short, Motion.Enter.spec)
        assertEquals(4.dp, Motion.Exit.offsetY)
        assertEquals(1f, Motion.Exit.alphaFrom, 0.0001f)
        assertEquals(0f, Motion.Exit.alphaTo, 0.0001f)
        assertEquals(Motion.micro, Motion.Exit.spec)
        assertEquals("旧 MotionSpring.Smooth 保留", 0.9f, MotionSpring.Smooth.dampingRatio, 0.0001f)
        assertEquals(260f, MotionSpring.Smooth.stiffness, 0.0001f)
        assertEquals(180, MotionDuration.Comfortable)
        assertTrue("阻尼比不得小于 1.0", Motion.micro.dampingRatio >= 1f && Motion.short.dampingRatio >= 1f && Motion.medium.dampingRatio >= 1f)
        assertTrue("运动模块不得引入回弹", abs(Motion.micro.dampingRatio - 1f) < 0.0001f)
    }
}
