/*
[INPUT]: 依赖 JUnit 4；依赖 Compose ui.graphics（Color、compositeOver）、ui.unit.dp、domain.AppThemeId 与 ui.theme（AppThemeMode、AppAccentId、AppDesignSelection、AppDesignPalette、appDesignPalette、withHighContrast、toDesignSelection、toPalette、九套兼容调色板 val、AppColors 派生扩展、AppIconSize、Motion、MotionSpring、MotionDuration）
[OUTPUT]: 导出 DesignPaletteTest（色板工厂确定性与 compositeOver 合成、SYSTEM 解析永不进入 BLACK、AppThemeId 九条映射 × followSystem 真假、旧 AppColors 19 字段与派生扩展与九套兼容调色板 val 逐项指向新 token、四档图标尺寸与旧 13 档保留、三档 spring 阻尼 1.0 与进出预设）
[POS]: test/ui/theme 的新色板工厂与兼容别名契约单测。锁定四档模式 × 三强调色纯函数确定性、旧九套主题映射表与 legacy 兼容字段重指向规则，防止色板工厂与兼容别名漂移。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import com.liyifan.oneframe.domain.AppThemeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class DesignPaletteTest {
    private fun assertColorEquals(label: String, expected: Color, actual: Color) {
        val tolerance = 1f / 255f
        assertEquals("$label red", expected.red, actual.red, tolerance)
        assertEquals("$label green", expected.green, actual.green, tolerance)
        assertEquals("$label blue", expected.blue, actual.blue, tolerance)
        assertEquals("$label alpha", expected.alpha, actual.alpha, tolerance)
    }

    private fun mix(base: Color, overlay: Color, ratio: Float): Color = Color(
        red = base.red + (overlay.red - base.red) * ratio,
        green = base.green + (overlay.green - base.green) * ratio,
        blue = base.blue + (overlay.blue - base.blue) * ratio,
        alpha = 1f,
    )

    @Test
    fun theme_mode_resolve_maps_system_to_light_or_dark_and_never_black() {
        assertEquals(AppThemeMode.LIGHT, AppThemeMode.SYSTEM.resolve(systemDark = false))
        assertEquals(AppThemeMode.DARK, AppThemeMode.SYSTEM.resolve(systemDark = true))
        assertEquals(AppThemeMode.LIGHT, AppThemeMode.LIGHT.resolve(systemDark = true))
        assertEquals(AppThemeMode.DARK, AppThemeMode.DARK.resolve(systemDark = false))
        assertEquals(AppThemeMode.BLACK, AppThemeMode.BLACK.resolve(systemDark = false))
        assertEquals(AppThemeMode.BLACK, AppThemeMode.BLACK.resolve(systemDark = true))
        assertNotEquals(AppThemeMode.BLACK, AppThemeMode.SYSTEM.resolve(systemDark = true))
    }

    @Test
    fun palette_factory_is_deterministic_and_composites_soft_tokens() {
        AppThemeMode.entries.forEach { mode ->
            AppAccentId.entries.forEach { accent ->
                val first = appDesignPalette(mode, accent)
                val second = appDesignPalette(mode, accent)
                assertEquals("同参数两次调用结果必须相同", first, second)
                val resolvedFalse = mode.resolve(systemDark = false)
                val resolvedTrue = mode.resolve(systemDark = true)
                assertEquals("resolve(false) 与默认参数一致", first, appDesignPalette(resolvedFalse, accent))
                assertEquals(
                    "resolve(true) 与 systemDark 参数一致",
                    appDesignPalette(resolvedTrue, accent),
                    appDesignPalette(mode, accent, systemDark = true),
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
                AppAccentId.AMBER to 0xFF9A3412,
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
        AppThemeMode.entries.filter { it != AppThemeMode.SYSTEM }.forEach { mode ->
            AppAccentId.entries.forEach { accent ->
                assertColorEquals(
                    "$mode/$accent onAccentSoft",
                    Color(expected.getValue(mode).getValue(accent)),
                    appDesignPalette(mode, accent).onAccentSoft,
                )
            }
        }
    }

    private fun expectedBaseSelection(themeId: AppThemeId): Pair<AppThemeMode, AppAccentId> = when (themeId) {
        AppThemeId.ZINC_LIGHT -> AppThemeMode.LIGHT to AppAccentId.AMBER
        AppThemeId.ZINC_DARK -> AppThemeMode.DARK to AppAccentId.AMBER
        AppThemeId.PAPER_CINNABAR -> AppThemeMode.LIGHT to AppAccentId.BERRY
        AppThemeId.INK_GILT -> AppThemeMode.DARK to AppAccentId.AMBER
        AppThemeId.PINE_PERSIMMON -> AppThemeMode.DARK to AppAccentId.AMBER
        AppThemeId.MOON_BAMBOO -> AppThemeMode.LIGHT to AppAccentId.MOSS
        AppThemeId.ROSE_PLUM -> AppThemeMode.LIGHT to AppAccentId.BERRY
        AppThemeId.NIGHT_BERRY -> AppThemeMode.DARK to AppAccentId.BERRY
        AppThemeId.AMOLED_BLACK -> AppThemeMode.BLACK to AppAccentId.AMBER
    }

    @Test
    fun legacy_theme_ids_map_to_four_modes_and_three_accents() {
        AppThemeId.entries.forEach { themeId ->
            val (mode, accent) = expectedBaseSelection(themeId)
            assertEquals(
                "$themeId 固定映射",
                AppDesignSelection(mode = mode, accent = accent),
                themeId.toDesignSelection(followSystemTheme = false, systemDark = false),
            )
            assertEquals(
                "$themeId 固定映射忽略 systemDark",
                AppDesignSelection(mode = mode, accent = accent),
                themeId.toDesignSelection(followSystemTheme = false, systemDark = true),
            )
        }
    }

    @Test
    fun legacy_theme_ids_follow_system_via_legacy_pair_resolution() {
        AppThemeId.entries.forEach { themeId ->
            val lightEffective = themeId.resolveThemeId(systemDark = false)
            val darkEffective = themeId.resolveThemeId(systemDark = true)
            val expectedLight = if (themeId == AppThemeId.AMOLED_BLACK) {
                AppDesignSelection(AppThemeMode.BLACK, AppAccentId.AMBER)
            } else {
                expectedBaseSelection(lightEffective).let { (mode, accent) -> AppDesignSelection(mode, accent) }
            }
            val expectedDark = if (themeId == AppThemeId.AMOLED_BLACK) {
                AppDesignSelection(AppThemeMode.BLACK, AppAccentId.AMBER)
            } else {
                expectedBaseSelection(darkEffective).let { (mode, accent) -> AppDesignSelection(mode, accent) }
            }
            assertEquals(
                "$themeId 跟随系统（浅色）",
                expectedLight,
                themeId.toDesignSelection(followSystemTheme = true, systemDark = false),
            )
            assertEquals(
                "$themeId 跟随系统（深色）",
                expectedDark,
                themeId.toDesignSelection(followSystemTheme = true, systemDark = true),
            )
        }
        assertEquals(
            "AMOLED_BLACK 跟随系统时保持 BLACK + AMBER",
            AppDesignSelection(AppThemeMode.BLACK, AppAccentId.AMBER),
            AppThemeId.AMOLED_BLACK.toDesignSelection(followSystemTheme = true, systemDark = false),
        )
    }

    @Test
    fun legacy_app_colors_fields_point_to_new_design_tokens() {
        AppThemeId.entries.forEach { themeId ->
            val selection = themeId.toDesignSelection(followSystemTheme = false, systemDark = false)
            val design = appDesignPalette(selection.mode, selection.accent)
            val legacy = themeId.toPalette()
            assertEquals("$themeId isLight", selection.mode == AppThemeMode.LIGHT, legacy.isLight)
            assertColorEquals("$themeId background", design.bg, legacy.background)
            assertColorEquals("$themeId surface", design.surface, legacy.surface)
            assertColorEquals("$themeId surfaceElevated", design.surfaceSunken, legacy.surfaceElevated)
            assertColorEquals(
                "$themeId surfaceHigh",
                mix(design.surfaceSunken, design.borderControl, 0.5f),
                legacy.surfaceHigh,
            )
            assertColorEquals("$themeId outline", design.borderControl, legacy.outline)
            assertColorEquals("$themeId borderSubtle", design.borderHairline, legacy.borderSubtle)
            assertColorEquals("$themeId inactiveTrack", design.borderControl, legacy.inactiveTrack)
            assertColorEquals("$themeId audioProgressTrack", design.surfaceSunken, legacy.audioProgressTrack)
            assertColorEquals("$themeId audioProgressBuffered", design.borderControl, legacy.audioProgressBuffered)
            assertColorEquals("$themeId audioProgressFill", design.accent, legacy.audioProgressFill)
            assertColorEquals("$themeId accent", design.accent, legacy.accent)
            assertColorEquals("$themeId onAccent", design.onAccent, legacy.onAccent)
            assertColorEquals("$themeId accentContainer", design.accentSoft, legacy.accentContainer)
            assertColorEquals("$themeId onAccentContainer", design.onAccentSoft, legacy.onAccentContainer)
            assertColorEquals("$themeId warning", design.warning, legacy.warning)
            assertColorEquals("$themeId error", design.danger, legacy.error)
            assertColorEquals("$themeId textPrimary", design.textPrimary, legacy.textPrimary)
            assertColorEquals("$themeId textSecondary", design.textSecondary, legacy.textSecondary)
            assertColorEquals("$themeId textTertiary", design.textTertiary, legacy.textTertiary)
            assertColorEquals("$themeId controlBorder", design.borderControl, legacy.controlBorder)
            assertColorEquals("$themeId inactiveTrackSeparator", design.borderHairline, legacy.inactiveTrackSeparator)
            assertColorEquals("$themeId errorContainerColor", design.dangerSoft, legacy.errorContainerColor)
            assertColorEquals("$themeId scrim", design.scrim, legacy.scrim)
            assertColorEquals("$themeId themePreviewPrimaryLine", design.accent, legacy.themePreviewPrimaryLine)
            assertColorEquals("$themeId themePreviewSecondaryLine", design.borderControl, legacy.themePreviewSecondaryLine)
            assertColorEquals("$themeId hiddenLabelSlotColor", design.textTertiary, legacy.hiddenLabelSlotColor)
            assertColorEquals("$themeId thumbnailPlaceholderIcon", design.textTertiary, legacy.thumbnailPlaceholderIcon)
            assertEquals("$themeId ColorScheme.outline", legacy.controlBorder, legacy.toColorScheme().outline)
            assertEquals("$themeId ColorScheme.outlineVariant", legacy.borderSubtle, legacy.toColorScheme().outlineVariant)
            assertEquals("$themeId ColorScheme.errorContainer", legacy.errorContainerColor, legacy.toColorScheme().errorContainer)
            assertEquals("$themeId ColorScheme.scrim", legacy.scrim, legacy.toColorScheme().scrim)
        }
    }

    @Test
    fun legacy_palette_vals_delegate_to_factory() {
        assertEquals(AppThemeId.ZINC_LIGHT.toPalette(), ZincLightPalette)
        assertEquals(AppThemeId.ZINC_DARK.toPalette(), ZincDarkPalette)
        assertEquals(AppThemeId.PAPER_CINNABAR.toPalette(), PaperCinnabarPalette)
        assertEquals(AppThemeId.INK_GILT.toPalette(), InkGiltPalette)
        assertEquals(AppThemeId.PINE_PERSIMMON.toPalette(), PinePersimmonPalette)
        assertEquals(AppThemeId.MOON_BAMBOO.toPalette(), MoonBambooPalette)
        assertEquals(AppThemeId.ROSE_PLUM.toPalette(), RosePlumPalette)
        assertEquals(AppThemeId.NIGHT_BERRY.toPalette(), NightBerryPalette)
        assertEquals(AppThemeId.AMOLED_BLACK.toPalette(), AmoledBlackPalette)
        assertEquals(
            "旧九套主题中继承同一设计选择的调色板值相同",
            ZincDarkPalette,
            InkGiltPalette,
        )
        assertNotEquals(
            "不同强调色的浅色调色板 accent 必须不同",
            ZincLightPalette.accent,
            PaperCinnabarPalette.accent,
        )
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
