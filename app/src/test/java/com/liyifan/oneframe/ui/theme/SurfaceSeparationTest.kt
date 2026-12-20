/*
[INPUT]: 依赖 JUnit 4、Compose ui.graphics.Color、domain（AppThemeMode、AppAccentId）与 ui.theme（appDesignPalette）
[OUTPUT]: 导出 SurfaceSeparationTest（遍历 3 已解析模式 × 3 强调色断言 bg / surface / surfaceSunken 三层表面互不相同且明度有序：浅色 surface > bg > surfaceSunken，深色与纯黑 surfaceSunken > surface > bg；模式两两 bg 与 surface 对比 ≥1.15，DARK 与 BLACK 另比 surfaceSunken ≥1.15）
[POS]: ui/theme 新色板表面层级门禁。替代旧九套主题 surface 与 background 明度差门禁，锁定三层表面在全部 9 组合下有清晰层级且不塌缩为同色。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import androidx.compose.ui.graphics.Color
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppThemeMode
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class SurfaceSeparationTest {
    private fun lightness(color: Color): Double {
        fun channel(value: Float): Double = if (value <= 0.03928) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)
        val y = 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
        val f = if (y > 0.008856) y.pow(1.0 / 3.0) else 7.787 * y + 16.0 / 116.0
        return 116.0 * f - 16.0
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
    fun theme_modes_are_separated_by_background_and_surface_contrast() {
        val modes = listOf(AppThemeMode.LIGHT, AppThemeMode.DARK, AppThemeMode.BLACK)
        AppAccentId.entries.forEach { accent ->
            modes.forEachIndexed { index, firstMode ->
                modes.drop(index + 1).forEach { secondMode ->
                    val first = appDesignPalette(firstMode, accent)
                    val second = appDesignPalette(secondMode, accent)
                    val label = "$firstMode/$accent vs $secondMode/$accent"
                    val bgRatio = contrast(first.bg, second.bg)
                    val surfaceRatio = contrast(first.surface, second.surface)
                    assertTrue("$label bg 对比 ${"%.3f".format(bgRatio)} < 1.15", bgRatio >= 1.15)
                    assertTrue("$label surface 对比 ${"%.3f".format(surfaceRatio)} < 1.15", surfaceRatio >= 1.15)
                    if (setOf(firstMode, secondMode) == setOf(AppThemeMode.DARK, AppThemeMode.BLACK)) {
                        val sunkenRatio = contrast(first.surfaceSunken, second.surfaceSunken)
                        assertTrue(
                            "$label surfaceSunken 对比 ${"%.3f".format(sunkenRatio)} < 1.15",
                            sunkenRatio >= 1.15,
                        )
                    }
                }
            }
        }
    }

    @Test
    fun three_surface_layers_are_distinct_and_ordered_in_every_palette() {
        listOf(AppThemeMode.LIGHT, AppThemeMode.DARK, AppThemeMode.BLACK).forEach { mode ->
            AppAccentId.entries.forEach { accent ->
                val palette = appDesignPalette(mode, accent)
                val label = "$mode/$accent"
                assertNotEquals("$label bg 与 surface 不得同色", palette.bg, palette.surface)
                assertNotEquals("$label surface 与 surfaceSunken 不得同色", palette.surface, palette.surfaceSunken)
                val bg = lightness(palette.bg)
                val surface = lightness(palette.surface)
                val sunken = lightness(palette.surfaceSunken)
                if (mode == AppThemeMode.LIGHT) {
                    assertTrue("$label 浅色 surface 应亮于 bg：$surface vs $bg", surface > bg)
                    assertTrue("$label 浅色 bg 应亮于 surfaceSunken：$bg vs $sunken", bg > sunken)
                } else {
                    assertTrue("$label 深色 surface 应亮于 bg：$surface vs $bg", surface > bg)
                    assertTrue("$label 深色 surfaceSunken 应亮于 surface：$sunken vs $surface", sunken > surface)
                }
            }
        }
    }
}
