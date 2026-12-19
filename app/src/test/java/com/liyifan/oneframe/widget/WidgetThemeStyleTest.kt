/*
[INPUT]: 依赖 JUnit 4、Compose Color/toArgb、R.drawable 挂件背景资源、domain.AppThemeId、ui.theme（toDesignSelection、appDesignPalette、AppThemeMode、AppAccentId）与主源码 widget.widgetThemeStyle/WidgetThemeStyle
[OUTPUT]: 导出 WidgetThemeStyleTest（九套旧主题经 toDesignSelection + appDesignPalette 映射到新色板：背景 drawable 按设计选择映射最近旧资源、文字与进度轨取新语义 token、图标色与进度填充色高对比回退规则，不要求九套主题背景 drawable 唯一，2 个用例）
[POS]: test/widget 的挂件主题解析纯映射单测。锁定 widgetThemeStyle 经设计选择工厂取色后与 AppDesignPalette 语义 token 一致，以及挂件图标/进度填充对表面与底轨的 ≥3:1 对比保证。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.widget

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.liyifan.oneframe.R
import com.liyifan.oneframe.domain.AppThemeId
import com.liyifan.oneframe.ui.theme.AppAccentId
import com.liyifan.oneframe.ui.theme.AppDesignPalette
import com.liyifan.oneframe.ui.theme.AppDesignSelection
import com.liyifan.oneframe.ui.theme.AppThemeMode
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.toDesignSelection
import com.liyifan.oneframe.ui.theme.widgetProgressTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class WidgetThemeStyleTest {
    private fun expectedBackgroundDrawable(selection: AppDesignSelection): Int = when (selection.mode) {
        AppThemeMode.LIGHT -> when (selection.accent) {
            AppAccentId.AMBER -> R.drawable.widget_background_zinc_light
            AppAccentId.MOSS -> R.drawable.widget_background_moon_bamboo
            AppAccentId.BERRY -> R.drawable.widget_background_paper_cinnabar
        }
        AppThemeMode.DARK -> when (selection.accent) {
            AppAccentId.AMBER -> R.drawable.widget_background_zinc_dark
            AppAccentId.MOSS -> R.drawable.widget_background_pine_persimmon
            AppAccentId.BERRY -> R.drawable.widget_background_night_berry
        }
        AppThemeMode.BLACK, AppThemeMode.SYSTEM -> R.drawable.widget_background_amoled_black
    }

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
    fun maps_all_nine_themes_via_design_selection_and_new_palette() {
        assertEquals(9, AppThemeId.entries.size)
        AppThemeId.entries.forEach { themeId ->
            val selection = themeId.toDesignSelection(followSystemTheme = false, systemDark = false)
            val palette = appDesignPalette(selection.mode, selection.accent)
            val style = widgetThemeStyle(themeId)
            assertEquals(themeId, style.themeId)
            assertEquals(expectedBackgroundDrawable(selection), style.backgroundDrawableRes)
            assertEquals(palette.textPrimary.toArgb(), style.titleColor)
            assertEquals(palette.textSecondary.toArgb(), style.subtitleColor)
            assertEquals(palette.textTertiary.toArgb(), style.updatedColor)
            assertEquals(palette.widgetProgressTrack.toArgb(), style.progressTrackColor)
        }
        assertEquals(
            "共享同一设计选择的旧主题映射相同挂件配色",
            widgetThemeStyle(AppThemeId.ZINC_DARK).copy(themeId = AppThemeId.INK_GILT),
            widgetThemeStyle(AppThemeId.INK_GILT),
        )
    }

    @Test
    fun icon_and_progress_colors_use_accent_or_fall_back_for_contrast() {
        AppThemeId.entries.forEach { themeId ->
            val selection = themeId.toDesignSelection(followSystemTheme = false, systemDark = false)
            val palette = appDesignPalette(selection.mode, selection.accent)
            val style = widgetThemeStyle(themeId)
            val icon = Color(style.iconColor)
            val expectedIcon = highContrastIcon(palette)
            assertEquals(themeId.name, expectedIcon.toArgb(), style.iconColor)

            val fill = Color(style.progressColor)
            val track = Color(style.progressTrackColor)
            assertEquals(themeId.name, palette.widgetProgressTrack.toArgb(), style.progressTrackColor)
            assertTrue(
                "${themeId.name} 进度填充对底轨对比度不足：${contrast(fill, track)}",
                contrast(fill, track) >= 3.0,
            )
            assertTrue(
                "${themeId.name} 进度填充对表面背景对比度不足：${contrast(fill, palette.surface)}",
                contrast(fill, palette.surface) >= 3.0,
            )
            assertTrue(
                "${themeId.name} 挂件进度底轨对表面背景对比度不足：${contrast(track, palette.surface)}",
                contrast(track, palette.surface) >= 3.0,
            )
            if (contrast(palette.accent, track) >= 3.1 &&
                contrast(palette.accent, palette.surface) >= 3.1
            ) {
                assertEquals(themeId.name, palette.accent.toArgb(), style.progressColor)
            }
            assertTrue("图标色对表面必须 ≥3:1", contrast(icon, palette.surface) >= 3.0)
        }
    }

    private fun highContrastIcon(palette: AppDesignPalette): Color = if (contrast(palette.accent, palette.surface) >= 3.0) {
        palette.accent
    } else {
        palette.textPrimary
    }
}
