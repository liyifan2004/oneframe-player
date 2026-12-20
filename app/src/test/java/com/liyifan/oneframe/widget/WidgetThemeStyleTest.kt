/*
[INPUT]: 依赖 JUnit 4、Compose Color/toArgb、R.drawable 挂件背景资源、domain（AppAccentId、AppAppearance、AppThemeMode）、ui.theme（appDesignPalette、widgetProgressTrack）与主源码 widget.widgetThemeStyle/WidgetThemeStyle
[OUTPUT]: 导出 WidgetThemeStyleTest（widgetThemeStyle(AppAppearance, systemDark) 遍历三已解析模式 × 三强调色：背景 drawable 按解析模式映射 light/dark/black、style.appearance 为已解析外观、文字与进度轨取新语义 token、图标与进度填充高对比回退、SYSTEM 按系统明暗解析且永不进入 BLACK，3 个用例）
[POS]: test/widget 的挂件主题解析纯映射单测。锁定挂件随 AppAppearance 解析并取新色板语义 token，保证挂件图标/进度填充/底轨对比度达标且三档背景 drawable 与模式一一对应。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.widget

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppAppearance
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.ui.theme.AppDesignPalette
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.widgetProgressTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class WidgetThemeStyleTest {
    private val resolvedModes = listOf(AppThemeMode.LIGHT, AppThemeMode.DARK, AppThemeMode.BLACK)

    private fun expectedBackgroundDrawable(mode: AppThemeMode): Int = when (mode) {
        AppThemeMode.LIGHT, AppThemeMode.SYSTEM -> R.drawable.widget_background_light
        AppThemeMode.DARK -> R.drawable.widget_background_dark
        AppThemeMode.BLACK -> R.drawable.widget_background_black
    }

    private fun widgetBackground(palette: AppDesignPalette, mode: AppThemeMode): Color =
        if (mode == AppThemeMode.BLACK) palette.bg else palette.surface

    private fun relativeLuminance(color: Color): Double {
        fun channel(value: Float): Double {
            val linear = value.toDouble()
            return if (linear <= 0.04045) linear / 12.92 else ((linear + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
    }

    private fun contrast(first: Color, second: Color): Double {
        val firstLuminance = relativeLuminance(first)
        val secondLuminance = relativeLuminance(second)
        return (maxOf(firstLuminance, secondLuminance) + 0.05) /
            (minOf(firstLuminance, secondLuminance) + 0.05)
    }

    @Test
    fun maps_three_modes_and_three_accents_to_palette_and_background_drawables() {
        resolvedModes.forEach { mode ->
            AppAccentId.entries.forEach { accent ->
                val appearance = AppAppearance(mode = mode, accent = accent)
                val palette = appDesignPalette(mode, accent)
                val style = widgetThemeStyle(appearance)
                val label = "$mode/$accent"
                assertEquals("$label appearance 保持已解析外观", appearance, style.appearance)
                assertEquals(label, expectedBackgroundDrawable(mode), style.backgroundDrawableRes)
                assertEquals("$label titleColor", palette.textPrimary.toArgb(), style.titleColor)
                assertEquals("$label subtitleColor", palette.textSecondary.toArgb(), style.subtitleColor)
                assertEquals("$label updatedColor", palette.textTertiary.toArgb(), style.updatedColor)
                assertEquals(
                    "$label progressTrackColor",
                    palette.widgetProgressTrack.toArgb(),
                    style.progressTrackColor,
                )
            }
        }
        assertEquals(
            "三档背景 drawable 必须互异",
            3,
            resolvedModes.map { expectedBackgroundDrawable(it) }.toSet().size,
        )
    }

    @Test
    fun system_mode_resolves_by_system_darkness_and_never_black() {
        AppAccentId.entries.forEach { accent ->
            val systemAppearance = AppAppearance(mode = AppThemeMode.SYSTEM, accent = accent)
            val lightStyle = widgetThemeStyle(systemAppearance, systemDark = false)
            val darkStyle = widgetThemeStyle(systemAppearance, systemDark = true)
            assertEquals(
                "SYSTEM 浅色环境解析为 LIGHT",
                widgetThemeStyle(AppAppearance(mode = AppThemeMode.LIGHT, accent = accent)),
                lightStyle,
            )
            assertEquals(
                "SYSTEM 深色环境解析为 DARK",
                widgetThemeStyle(AppAppearance(mode = AppThemeMode.DARK, accent = accent)),
                darkStyle,
            )
            assertEquals(AppThemeMode.LIGHT, lightStyle.appearance.mode)
            assertEquals(AppThemeMode.DARK, darkStyle.appearance.mode)
            assertEquals("SYSTEM 解析保留强调色", accent, lightStyle.appearance.accent)
            assertEquals("SYSTEM 解析保留强调色", accent, darkStyle.appearance.accent)
            assertEquals(R.drawable.widget_background_light, lightStyle.backgroundDrawableRes)
            assertEquals(R.drawable.widget_background_dark, darkStyle.backgroundDrawableRes)
        }
        assertEquals(
            "默认外观为 LIGHT + AMBER",
            widgetThemeStyle(AppAppearance(mode = AppThemeMode.LIGHT, accent = AppAccentId.AMBER)),
            widgetThemeStyle(AppAppearance()),
        )
    }

    @Test
    fun icon_and_progress_colors_use_accent_or_fall_back_for_contrast() {
        resolvedModes.forEach { mode ->
            AppAccentId.entries.forEach { accent ->
                val appearance = AppAppearance(mode = mode, accent = accent)
                val palette = appDesignPalette(mode, accent)
                val style = widgetThemeStyle(appearance)
                val label = "$mode/$accent"
                val background = widgetBackground(palette, mode)
                val icon = Color(style.iconColor)
                val expectedIcon = highContrastIcon(palette, background)
                assertEquals(label, expectedIcon.toArgb(), style.iconColor)

                val fill = Color(style.progressColor)
                val track = Color(style.progressTrackColor)
                assertEquals(label, palette.widgetProgressTrack.toArgb(), style.progressTrackColor)
                assertTrue(
                    "$label 进度填充对底轨对比度不足：${contrast(fill, track)}",
                    contrast(fill, track) >= 3.0,
                )
                assertTrue(
                    "$label 进度填充对挂件背景对比度不足：${contrast(fill, background)}",
                    contrast(fill, background) >= 3.0,
                )
                assertTrue(
                    "$label 挂件进度底轨对挂件背景对比度不足：${contrast(track, background)}",
                    contrast(track, background) >= 3.0,
                )
                if (contrast(palette.accent, track) >= 3.1 &&
                    contrast(palette.accent, background) >= 3.1
                ) {
                    assertEquals(label, palette.accent.toArgb(), style.progressColor)
                }
                assertTrue("$label 图标色对挂件背景必须 ≥3:1", contrast(icon, background) >= 3.0)
            }
        }
    }

    private fun highContrastIcon(palette: AppDesignPalette, background: Color): Color =
        if (contrast(palette.accent, background) >= 3.0) {
            palette.accent
        } else {
            palette.textPrimary
        }
}
