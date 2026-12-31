/*
[INPUT]: 依赖 JUnit 4；依赖 Compose ui.graphics.Color、domain（AppThemeMode、AppAccentId、SubtitleBackground、SubtitleStylePolicy、SubtitleTextColor）与 ui.theme（AppDesignPalette、appDesignPalette、withHighContrast、toLegacyAppColors、MediaOverlayTokens、controlTrack、controlBorder、inactiveTrackSeparator、themePreviewPrimaryLine、themePreviewSecondaryLine、hiddenLabelSlotColor、thumbnailPlaceholderIcon、errorContainerColor、scrim、overlayAccent、overlayWarning）
[OUTPUT]: 导出 PaletteContrastTest（遍历 3 已解析模式 × 3 强调色断言一级文字对三级表面 ≥7:1、controlTrack 对 surface 与 bg 对比度在 1.8–3.0 之间、次级与三级文字 ≥4.5:1、强调色色相差 ≥30° 且两两 hex 不同、onAccent/accent、onDanger/danger、onAccentSoft/accentSoft 与 surface、danger/dangerSoft、textPrimary/textSecondary 对 accentSoft/dangerSoft、borderControl 与 borderHairline 同值、focusRing ≥3:1、刻度尺圆形标签圆环 textTertiary 对三级表面 ≥3:1、accentSoft/dangerSoft 由 compositeOver(surface) 合成、scrim 按模式 40%/60%/70%、禁止蓝紫色相、新语义色板与 legacy AppColors 高对比模式增强；媒体遮罩 SubtitleTextColor、Hero/顶栏/底栏遮罩、视频进度中性灰轨道与缓冲段、HUD 进度、锁定遮罩与派生透明度门禁）
[POS]: ui/theme 新色板契约的对比度单元测试门禁。锁定四档模式 × 三强调色工厂产物的语义对比度与合成规则，旧九套字面色值断言已移除；MediaOverlayTokens 的媒体覆盖层对比度与固定透明度派生继续由本测试守护。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.domain.SubtitleBackground
import com.liyifan.oneframe.domain.SubtitleStylePolicy
import com.liyifan.oneframe.domain.SubtitleTextColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.pow

class PaletteContrastTest {
    private fun relativeLuminance(color: Color): Double {
        fun channel(value: Float): Double {
            val c = value.toDouble()
            return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
    }

    private fun contrast(foreground: Color, background: Color): Double {
        val first = relativeLuminance(foreground)
        val second = relativeLuminance(background)
        return (maxOf(first, second) + 0.05) / (minOf(first, second) + 0.05)
    }

    private fun assertContrast(
        label: String,
        foreground: Color,
        background: Color,
        minimum: Double,
    ) {
        val ratio = contrast(foreground, background)
        assertTrue("$label contrast ${"%.2f".format(ratio)} < $minimum", ratio >= minimum)
    }

    private data class Combo(
        val mode: AppThemeMode,
        val accent: AppAccentId,
        val palette: AppDesignPalette,
    ) {
        val label: String get() = "$mode/$accent"
    }

    private val resolvedModes = listOf(AppThemeMode.LIGHT, AppThemeMode.DARK, AppThemeMode.BLACK)
    private val accents = AppAccentId.entries

    private fun allCombos(): List<Combo> = resolvedModes.flatMap { mode ->
        accents.map { accent ->
            Combo(mode, accent, appDesignPalette(mode, accent))
        }
    }

    @Test
    fun ruler_label_ring_text_tertiary_meets_three_to_one_on_all_three_surfaces() {
        allCombos().forEach { combo ->
            val palette = combo.palette
            listOf(
                "bg" to palette.bg,
                "surface" to palette.surface,
                "surfaceSunken" to palette.surfaceSunken,
            ).forEach { (surfaceName, surface) ->
                assertContrast(
                    "${combo.label} ruler ring textTertiary/$surfaceName",
                    palette.textTertiary,
                    surface,
                    3.0,
                )
            }
        }
    }

    @Test
    fun content_text_tokens_meet_wcag_aa_on_all_three_surfaces() {
        allCombos().forEach { combo ->
            val palette = combo.palette
            val texts = mapOf(
                "textPrimary" to palette.textPrimary,
                "textSecondary" to palette.textSecondary,
                "textTertiary" to palette.textTertiary,
                "accent" to palette.accent,
                "danger" to palette.danger,
                "warning" to palette.warning,
            )
            val surfaces = mapOf(
                "bg" to palette.bg,
                "surface" to palette.surface,
                "surfaceSunken" to palette.surfaceSunken,
            )
            texts.forEach { (textName, text) ->
                surfaces.forEach { (surfaceName, surface) ->
                    assertContrast("${combo.label} $textName/$surfaceName", text, surface, 4.5)
                }
            }
        }
    }

    @Test
    fun primary_text_meets_enhanced_seven_to_one_on_all_three_surfaces() {
        allCombos().forEach { combo ->
            val palette = combo.palette
            mapOf(
                "bg" to palette.bg,
                "surface" to palette.surface,
                "surfaceSunken" to palette.surfaceSunken,
            ).forEach { (surfaceName, surface) ->
                assertContrast("${combo.label} textPrimary/$surfaceName", palette.textPrimary, surface, 7.0)
            }
        }
    }

    @Test
    fun secondary_and_tertiary_text_meet_four_point_five_on_all_three_surfaces() {
        allCombos().forEach { combo ->
            val palette = combo.palette
            mapOf(
                "bg" to palette.bg,
                "surface" to palette.surface,
                "surfaceSunken" to palette.surfaceSunken,
            ).forEach { (surfaceName, surface) ->
                assertContrast("${combo.label} textSecondary/$surfaceName", palette.textSecondary, surface, 4.5)
                assertContrast("${combo.label} textTertiary/$surfaceName", palette.textTertiary, surface, 4.5)
            }
        }
    }

    @Test
    fun desaturated_preview_accent_lowers_chroma_but_keeps_text_contrast() {
        allCombos().forEach { combo ->
            val palette = combo.palette
            val preview = palette.desaturatedPreview()
            val originalChroma = maxOf(palette.accent.red, palette.accent.green, palette.accent.blue) -
                minOf(palette.accent.red, palette.accent.green, palette.accent.blue)
            val previewChroma = maxOf(preview.accent.red, preview.accent.green, preview.accent.blue) -
                minOf(preview.accent.red, preview.accent.green, preview.accent.blue)
            assertTrue("${combo.label} desaturatedPreview 必须降低强调色彩度", previewChroma < originalChroma)
            assertContrast("${combo.label} onAccent/desaturated accent", preview.onAccent, preview.accent, 4.5)
            assertEquals("${combo.label} desaturatedPreview 其余 token 保持不变", palette.surface, preview.surface)
        }
    }

    @Test
    fun accent_foreground_and_non_text_controls_meet_contrast() {
        allCombos().forEach { combo ->
            val palette = combo.palette
            assertContrast("${combo.label} onAccent/accent", palette.onAccent, palette.accent, 4.5)
            assertContrast("${combo.label} accent/surface", palette.accent, palette.surface, 3.0)
            assertContrast("${combo.label} onAccentSoft/accentSoft", palette.onAccentSoft, palette.accentSoft, 4.5)
        }
    }

    @Test
    fun accents_are_hue_separated_and_have_distinct_hex_values() {
        fun hueDegrees(color: Color): Float {
            val max = maxOf(color.red, color.green, color.blue)
            val min = minOf(color.red, color.green, color.blue)
            val delta = max - min
            if (delta == 0f) return 0f
            val hue = when (max) {
                color.red -> 60f * (((color.green - color.blue) / delta) % 6f)
                color.green -> 60f * (((color.blue - color.red) / delta) + 2f)
                else -> 60f * (((color.red - color.green) / delta) + 4f)
            }
            return if (hue < 0f) hue + 360f else hue
        }
        fun hueDistance(first: Float, second: Float): Float {
            val raw = abs(first - second)
            return minOf(raw, 360f - raw)
        }
        fun hexOf(color: Color): String = "%06X".format(
            color.toArgb() and 0xFFFFFF,
        )
        resolvedModes.forEach { mode ->
            val byAccent = accents.associateWith { accent -> appDesignPalette(mode, accent).accent }
            val names = accents.map { it.name }
            names.forEachIndexed { index, firstName ->
                names.drop(index + 1).forEach { secondName ->
                    val first = byAccent.getValue(AppAccentId.valueOf(firstName))
                    val second = byAccent.getValue(AppAccentId.valueOf(secondName))
                    val distance = hueDistance(hueDegrees(first), hueDegrees(second))
                    assertTrue(
                        "$mode $firstName/$secondName 强调色色相差 ${"%.1f".format(distance)}° < 30°",
                        distance >= 30f,
                    )
                    assertTrue(
                        "$mode $firstName/$secondName 强调色 hex 必须不同",
                        hexOf(first) != hexOf(second),
                    )
                }
            }
        }
    }

    @Test
    fun inverse_and_soft_container_tokens_meet_wcag_aa() {
        allCombos().forEach { combo ->
            val palette = combo.palette
            assertContrast("${combo.label} onAccent/accent", palette.onAccent, palette.accent, 4.5)
            assertContrast("${combo.label} onDanger/danger", palette.onDanger, palette.danger, 4.5)
            assertContrast("${combo.label} onAccentSoft/accentSoft", palette.onAccentSoft, palette.accentSoft, 4.5)
            assertContrast("${combo.label} onAccentSoft/surface", palette.onAccentSoft, palette.surface, 4.5)
            assertContrast("${combo.label} danger/dangerSoft", palette.danger, palette.dangerSoft, 4.5)
            assertContrast("${combo.label} textPrimary/accentSoft", palette.textPrimary, palette.accentSoft, 4.5)
            assertContrast("${combo.label} textPrimary/dangerSoft", palette.textPrimary, palette.dangerSoft, 4.5)
            assertContrast("${combo.label} textSecondary/accentSoft", palette.textSecondary, palette.accentSoft, 4.5)
            assertContrast("${combo.label} textSecondary/dangerSoft", palette.textSecondary, palette.dangerSoft, 4.5)
            assertContrast("${combo.label} accent/surfaceSunken", palette.accent, palette.surfaceSunken, 4.5)
        }
    }

    @Test
    fun control_borders_and_focus_ring_meet_non_text_contrast() {
        allCombos().forEach { combo ->
            val palette = combo.palette
            assertEquals(
                "${combo.label} borderControl 必须与 borderHairline 同值",
                palette.borderHairline,
                palette.borderControl,
            )
            assertContrast("${combo.label} focusRing/surface", palette.focusRing, palette.surface, 3.0)
            assertTrue("${combo.label} focusRing 必须等于 accent", palette.focusRing == palette.accent)
        }
    }

    @Test
    fun soft_tints_are_composited_over_surface() {
        val tolerance = 1f / 255f
        allCombos().forEach { combo ->
            val palette = combo.palette
            val accentAlpha = if (combo.mode == AppThemeMode.LIGHT) 0.14f else 0.20f
            val dangerAlpha = 0.12f
            val expectedAccentSoft = palette.accent.copy(alpha = accentAlpha).compositeOver(palette.surface)
            val expectedDangerSoft = palette.danger.copy(alpha = dangerAlpha).compositeOver(palette.surface)
            assertTrue(
                "${combo.label} accentSoft 必须等于 accent 以 $accentAlpha 叠 surface",
                abs(palette.accentSoft.red - expectedAccentSoft.red) <= tolerance &&
                    abs(palette.accentSoft.green - expectedAccentSoft.green) <= tolerance &&
                    abs(palette.accentSoft.blue - expectedAccentSoft.blue) <= tolerance &&
                    abs(palette.accentSoft.alpha - 1f) <= tolerance,
            )
            assertTrue(
                "${combo.label} dangerSoft 必须等于 danger 以 $dangerAlpha 叠 surface",
                abs(palette.dangerSoft.red - expectedDangerSoft.red) <= tolerance &&
                    abs(palette.dangerSoft.green - expectedDangerSoft.green) <= tolerance &&
                    abs(palette.dangerSoft.blue - expectedDangerSoft.blue) <= tolerance &&
                    abs(palette.dangerSoft.alpha - 1f) <= tolerance,
            )
        }
    }

    @Test
    fun scrim_follows_mode_alpha_and_tint() {
        allCombos().forEach { combo ->
            val scrim = combo.palette.scrim
            when (combo.mode) {
                AppThemeMode.LIGHT -> {
                    assertEquals("$combo.label scrim alpha", 0.40f, scrim.alpha, 1f / 255f)
                    assertEquals(Color(0xFF1C1B19).red, scrim.red, 1f / 255f)
                    assertEquals(Color(0xFF1C1B19).green, scrim.green, 1f / 255f)
                    assertEquals(Color(0xFF1C1B19).blue, scrim.blue, 1f / 255f)
                }
                AppThemeMode.DARK -> {
                    assertEquals("$combo.label scrim alpha", 0.60f, scrim.alpha, 1f / 255f)
                    assertEquals(Color.Black.red, scrim.red, 1f / 255f)
                }
                AppThemeMode.BLACK -> {
                    assertEquals("$combo.label scrim alpha", 0.70f, scrim.alpha, 1f / 255f)
                    assertEquals(Color.Black.red, scrim.red, 1f / 255f)
                }
                AppThemeMode.SYSTEM -> error("组合应只包含已解析模式")
            }
        }
    }

    @Test
    fun palettes_avoid_blue_and_cool_hues() {
        fun maxChannel(color: Color): Float = maxOf(color.red, color.green, color.blue)
        fun minChannel(color: Color): Float = minOf(color.red, color.green, color.blue)
        fun hueDegrees(color: Color): Float {
            val max = maxChannel(color)
            val min = minChannel(color)
            val delta = max - min
            if (delta == 0f) return 0f
            val hue = when (max) {
                color.red -> 60f * (((color.green - color.blue) / delta) % 6f)
                color.green -> 60f * (((color.blue - color.red) / delta) + 2f)
                else -> 60f * (((color.red - color.green) / delta) + 4f)
            }
            return if (hue < 0f) hue + 360f else hue
        }
        allCombos().forEach { combo ->
            val palette = combo.palette
            val colors = listOf(
                "bg" to palette.bg,
                "surface" to palette.surface,
                "surfaceSunken" to palette.surfaceSunken,
                "borderHairline" to palette.borderHairline,
                "borderControl" to palette.borderControl,
                "textPrimary" to palette.textPrimary,
                "textSecondary" to palette.textSecondary,
                "textTertiary" to palette.textTertiary,
                "danger" to palette.danger,
                "warning" to palette.warning,
                "accent" to palette.accent,
                "onAccent" to palette.onAccent,
                "accentSoft" to palette.accentSoft,
                "onAccentSoft" to palette.onAccentSoft,
                "dangerSoft" to palette.dangerSoft,
            )
            colors.forEach { (name, color) ->
                val chroma = maxChannel(color) - minChannel(color)
                val hue = hueDegrees(color)
                assertTrue(
                    "${combo.label} $name 出现禁止的冷蓝紫色相 hue=$hue chroma=$chroma",
                    !(chroma > 0.2f && hue in 180f..300f),
                )
            }
        }
    }

    @Test
    fun high_contrast_mode_strengthens_new_palette_and_legacy_colors() {
        allCombos().forEach { combo ->
            val palette = combo.palette.withHighContrast(enabled = true)
            assertTrue("${combo.label} 高对比 textSecondary 未并入 textPrimary", palette.textSecondary == palette.textPrimary)
            assertTrue("${combo.label} 高对比 textTertiary 未并入 textPrimary", palette.textTertiary == palette.textPrimary)
            assertTrue("${combo.label} 高对比 borderHairline 未并入 textPrimary", palette.borderHairline == palette.textPrimary)
            assertTrue("${combo.label} 高对比 borderControl 未并入 textPrimary", palette.borderControl == palette.textPrimary)
            listOf(palette.bg, palette.surface, palette.surfaceSunken).forEach { surface ->
                assertContrast("${combo.label} 高对比 textPrimary", palette.textPrimary, surface, 4.5)
            }
        }
        allCombos().forEach { combo ->
            val legacy = combo.palette.toLegacyAppColors(isLight = combo.mode == AppThemeMode.LIGHT)
                .withHighContrast(enabled = true)
            assertTrue("${combo.label} 高对比 accentContainer 必须映射 surfaceHigh", legacy.accentContainer == legacy.surfaceHigh)
            assertTrue("${combo.label} 高对比 onAccentContainer 必须映射 textPrimary", legacy.onAccentContainer == legacy.textPrimary)
            assertTrue("${combo.label} 高对比 outline 必须并入 textPrimary", legacy.outline == legacy.textPrimary)
            assertTrue("${combo.label} 高对比 borderSubtle 必须并入 textPrimary", legacy.borderSubtle == legacy.textPrimary)
            assertContrast("${combo.label} 高对比 onAccentContainer", legacy.onAccentContainer, legacy.accentContainer, 4.5)
        }
    }

    @Test
    fun legacy_derived_color_aliases_point_to_new_tokens() {
        allCombos().forEach { combo ->
            val legacy = combo.palette.toLegacyAppColors(isLight = combo.mode == AppThemeMode.LIGHT)
            assertEquals("${combo.label} themePreviewPrimaryLine→accent", legacy.accent, legacy.themePreviewPrimaryLine)
            assertEquals("${combo.label} themePreviewSecondaryLine→borderControl", legacy.outline, legacy.themePreviewSecondaryLine)
            assertEquals("${combo.label} hiddenLabelSlotColor→textTertiary", legacy.textTertiary, legacy.hiddenLabelSlotColor)
            assertEquals("${combo.label} thumbnailPlaceholderIcon→textTertiary", legacy.textTertiary, legacy.thumbnailPlaceholderIcon)
            assertEquals("${combo.label} controlBorder→borderControl", legacy.outline, legacy.controlBorder)
            assertEquals("${combo.label} inactiveTrackSeparator→borderHairline", legacy.borderSubtle, legacy.inactiveTrackSeparator)
            assertTrue("${combo.label} inactiveTrack→controlTrack", legacy.inactiveTrack == combo.palette.controlTrack)
            assertTrue("${combo.label} surfaceHigh→surfaceSunken", legacy.surfaceHigh == combo.palette.surfaceSunken)
            assertTrue("${combo.label} errorContainerColor 与 ColorScheme.errorContainer 同源", legacy.toColorScheme().errorContainer == legacy.errorContainerColor)
            assertContrast("${combo.label} errorContainerColor 上 error 文本", legacy.error, legacy.errorContainerColor, 4.5)
            assertContrast("${combo.label} ColorScheme onError/error", legacy.toColorScheme().onError, legacy.toColorScheme().error, 4.5)
            assertContrast("${combo.label} ColorScheme onErrorContainer/errorContainer", legacy.toColorScheme().onErrorContainer, legacy.toColorScheme().errorContainer, 4.5)
        }
    }

    @Test
    fun control_track_contrast_is_visible_but_not_too_heavy() {
        resolvedModes.forEach { mode ->
            accents.forEach { accent ->
                val palette = appDesignPalette(mode, accent)
                val surfaceRatio = contrast(palette.controlTrack, palette.surface)
                val bgRatio = contrast(palette.controlTrack, palette.bg)
                val label = "$mode/$accent"
                assertTrue(
                    "$label controlTrack 对 surface 对比 ${"%.2f".format(surfaceRatio)} 不在 1.8–3.0",
                    surfaceRatio in 1.8..3.0,
                )
                assertTrue(
                    "$label controlTrack 对 bg 对比 ${"%.2f".format(bgRatio)} 不在 1.8–3.0",
                    bgRatio in 1.8..3.0,
                )
            }
        }
    }

    @Test
    fun subtitle_text_colors_meet_contrast_on_preview_background() {
        val backdrop = MediaOverlayTokens.SubtitlePreviewBackground
        SubtitleTextColor.entries.forEach { color ->
            assertContrast("${color.name} 字幕文字", Color(color.argb), backdrop, 4.5)
        }
        val outline = SubtitleStylePolicy.captionStyle(SubtitleBackground.OUTLINE)
        assertContrast("黑色描边", Color(outline.edgeColor), backdrop, 3.0)
    }

    @Test
    fun hero_scrim_stops_are_monotonic_and_meet_minimum_opacity() {
        val stops = MediaOverlayTokens.HeroScrimStops
        assertTrue("Hero 遮罩至少需要三段色标", stops.size >= 3)
        assertTrue("Hero 遮罩首段位置必须为 0", stops.first().first == 0f)
        assertTrue("Hero 遮罩末段位置必须为 1", stops.last().first == 1f)
        assertTrue(
            "Hero 顶部遮罩必须为 scrim 60% 且不过黑：${stops.first().second}",
            abs(stops.first().second - MediaOverlayTokens.scrim.alpha) < 0.001f,
        )
        assertTrue(
            "Hero 遮罩 alpha 不得低于 scrim 60%：$stops",
            stops.all { it.second >= MediaOverlayTokens.scrim.alpha - 0.001f },
        )
        assertTrue(
            "Hero 遮罩 alpha 不得高于 scrimStrong 78% 以免过黑：$stops",
            stops.all { it.second <= MediaOverlayTokens.scrimStrong.alpha + 0.001f },
        )
        assertTrue(
            "Hero 底部遮罩必须收束到 scrimStrong 78%：${stops.last().second}",
            abs(stops.last().second - MediaOverlayTokens.scrimStrong.alpha) < 0.001f,
        )
        assertTrue(
            "Hero 遮罩 alpha 必须在 0..1 且自顶向下单调不降：$stops",
            stops.all { it.second in 0f..1f } &&
                stops.zipWithNext().all { (upper, lower) -> upper.second <= lower.second },
        )
    }

    private fun blackScrimOver(base: Color, alpha: Float): Color = Color(
        red = base.red * (1f - alpha),
        green = base.green * (1f - alpha),
        blue = base.blue * (1f - alpha),
        alpha = 1f,
    )

    private fun alphaOver(foreground: Color, background: Color): Color = Color(
        red = background.red * (1f - foreground.alpha) + foreground.red * foreground.alpha,
        green = background.green * (1f - foreground.alpha) + foreground.green * foreground.alpha,
        blue = background.blue * (1f - foreground.alpha) + foreground.blue * foreground.alpha,
        alpha = 1f,
    )

    @Test
    fun media_overlay_scrim_composites_meet_text_and_graphic_contrast() {
        val bases = listOf(
            "white" to Color.White,
            "gray" to Color(0xFF808080),
            "black" to Color.Black,
        )
        allCombos().forEach { combo ->
            val palette = combo.palette.toLegacyAppColors(isLight = combo.mode == AppThemeMode.LIGHT)
            val accent = palette.overlayAccent(darkBackground = true)
            val warning = palette.overlayWarning(darkBackground = true)
            MediaOverlayTokens.HeroScrimStops.forEach { (position, alpha) ->
                bases.forEach { (baseName, base) ->
                    val backdrop = blackScrimOver(base, alpha)
                    val context = "${combo.label} @$position over $baseName (alpha=$alpha)"
                    assertContrast("$context 白字", Color.White, backdrop, 4.5)
                    assertContrast("$context overlayAccent", accent, backdrop, 4.5)
                    assertContrast("$context overlayWarning", warning, backdrop, 4.5)
                    assertContrast(
                        "$context Hero 主按钮边界",
                        MediaOverlayTokens.OverlayPrimaryBackground,
                        backdrop,
                        3.0,
                    )
                }
            }
            assertContrast(
                "${combo.label} Hero 主按钮文字",
                MediaOverlayTokens.OverlayPrimaryContent,
                MediaOverlayTokens.OverlayPrimaryBackground,
                4.5,
            )
        }
    }

    @Test
    fun video_progress_track_tokens_are_neutral_gray_with_distinct_buffer_layer() {
        val track = MediaOverlayTokens.ProgressTrack
        val buffered = MediaOverlayTokens.ProgressBufferedTrack
        assertTrue(
            "视频进度轨道必须为中性灰 #808080、60% 不透明度",
            track.red == track.green &&
                track.green == track.blue &&
                kotlin.math.abs(track.red - 0x80 / 255f) < 0.001f &&
                kotlin.math.abs(track.alpha - 0.60f) < 0.001f,
        )
        assertTrue(
            "缓冲段保持同一中性灰色相且不透明度高于轨道",
            buffered.red == track.red &&
                buffered.green == track.green &&
                buffered.blue == track.blue &&
                buffered.alpha > track.alpha,
        )
        listOf("纯黑帧" to Color.Black, "纯白帧" to Color.White).forEach { (name, backdrop) ->
            val trackPixel = alphaOver(track, backdrop)
            val bufferedPixel = alphaOver(buffered, trackPixel)
            val level = contrast(bufferedPixel, trackPixel)
            assertTrue("$name 缓冲段与轨道可辨层级 $level < 1.15", level >= 1.15)
        }
    }

    @Test
    fun hud_progress_tokens_meet_three_to_one_on_worst_overlay_backdrop() {
        val worstBackdrop = blackScrimOver(Color.White, 0.78f)
        val trackOverBackdrop = alphaOver(MediaOverlayTokens.HudTrack, worstBackdrop)
        assertContrast("HudTrack 对最坏合成底", trackOverBackdrop, worstBackdrop, 3.0)
        assertContrast("HudFill 对 HudTrack", MediaOverlayTokens.HudFill, trackOverBackdrop, 3.0)
        assertContrast("HudFill 对最坏合成底", MediaOverlayTokens.HudFill, worstBackdrop, 3.0)
    }

    @Test
    fun lock_overlay_scrims_keep_white_text_and_secondary_icon_readable() {
        listOf(
            "scrimStrong" to MediaOverlayTokens.scrimStrong,
            "scrim" to MediaOverlayTokens.scrim,
        ).forEach { (name, scrim) ->
            val backdrop = alphaOver(scrim, Color.White)
            assertContrast("$name 白字", MediaOverlayTokens.OverlayTextPrimary, backdrop, 4.5)
            val secondary = alphaOver(MediaOverlayTokens.overlayText, backdrop)
            assertContrast("$name 次级白字", secondary, backdrop, 4.5)
        }
    }

    @Test
    fun media_badge_scrim_keeps_white_text_readable_over_bright_thumbnail() {
        val worstBackdrop = blackScrimOver(Color.White, MediaOverlayTokens.scrim.alpha)
        assertContrast("时长角标白字 / 60% 黑遮罩白底", MediaOverlayTokens.OverlayTextPrimary, worstBackdrop, 4.5)
    }

    @Test
    fun media_overlay_helper_functions_keep_fixed_alpha_and_rgb() {
        val tint = Color(0xFF123456)
        assertTrue(
            "disabledOverlayTint 必须保留 RGB 并取 overlayTextSoft 64% 透明度",
            MediaOverlayTokens.disabledOverlayTint(tint) ==
                tint.copy(alpha = MediaOverlayTokens.overlayTextSoft.alpha),
        )
        assertTrue(
            "emphasizedOverlayText 必须保留 RGB 并取 overlayText 88% 透明度",
            MediaOverlayTokens.emphasizedOverlayText(tint) ==
                tint.copy(alpha = MediaOverlayTokens.overlayText.alpha),
        )
        assertTrue(
            "scrubThumbHalo 必须保留 RGB 并取 ScrubThumbHaloAlpha 24% 透明度",
            MediaOverlayTokens.ScrubThumbHaloAlpha in 0.20f..0.30f &&
                MediaOverlayTokens.scrubThumbHalo(tint) ==
                tint.copy(alpha = MediaOverlayTokens.ScrubThumbHaloAlpha),
        )
        assertTrue(
            "abLoopHighlight 必须保留 RGB 并取 AbLoopHighlight 35% 透明度",
            MediaOverlayTokens.abLoopHighlight(tint) ==
                tint.copy(alpha = MediaOverlayTokens.AbLoopHighlight.alpha),
        )
        val heroScrim = MediaOverlayTokens.scrimColors(MediaOverlayTokens.HeroScrimStops)
        assertTrue(
            "scrimColors 必须保持 Hero 遮罩色标数量与首段黑值",
            heroScrim.size == MediaOverlayTokens.HeroScrimStops.size &&
                heroScrim.first().first == MediaOverlayTokens.HeroScrimStops.first().first &&
                heroScrim.first().second == Color.Black.copy(
                    alpha = MediaOverlayTokens.HeroScrimStops.first().second,
                ),
        )
    }
}
