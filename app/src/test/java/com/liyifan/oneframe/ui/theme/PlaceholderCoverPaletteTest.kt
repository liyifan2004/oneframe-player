/*
[INPUT]: 依赖 JUnit 4、Compose ui.graphics.Color、domain.AppAccentId、domain.AppThemeMode 与 ui.theme（PlaceholderCoverTokens.forSeed、appDesignPalette）
[OUTPUT]: 导出 PlaceholderCoverPaletteTest（三模式 forSeed 四档中性灰阶 R=G=B、四档两两不同且每对第二色比底色更暗、textTertiary 图标对每档底色 ≥3:1、同 seed 结果确定、三强调色 deepColor 色相差 ≥30° 且 hex 互异，2 个用例）
[POS]: ui/theme 的无缩略图生成封面色板门禁。锁定封面为与强调色无关的中性灰阶四档，保证图标对比度达标且不引入强调色与高饱和色。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class PlaceholderCoverPaletteTest {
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

    private fun hueDegrees(color: Color): Float {
        val red = color.red
        val green = color.green
        val blue = color.blue
        val max = max(red, max(green, blue))
        val min = min(red, min(green, blue))
        val delta = max - min
        if (delta == 0f) return 0f
        val hue = when (max) {
            red -> ((green - blue) / delta) % 6f
            green -> (blue - red) / delta + 2f
            else -> (red - green) / delta + 4f
        }
        return (hue * 60f + 360f) % 360f
    }

    private fun hueDistance(first: Float, second: Float): Float {
        val raw = abs(first - second)
        return min(raw, 360f - raw)
    }

    private fun hexOf(color: Color): String = "%06X".format(color.toArgb() and 0xFFFFFF)

    private fun assertNeutral(label: String, color: Color) {
        assertEquals("$label 红绿通道必须相等（中性灰）", color.red, color.green, 0f)
        assertEquals("$label 红蓝通道必须相等（中性灰）", color.red, color.blue, 0f)
        assertEquals("$label 色相必须为中性", 0f, hueDegrees(color), 0f)
    }

    @Test
    fun forSeed_covers_four_neutral_grayscale_tiers_with_icon_contrast() {
        val seeds = (0 until 256).map { "seed-$it" }
        val modes = listOf(AppThemeMode.LIGHT, AppThemeMode.DARK, AppThemeMode.BLACK)
        modes.forEach { mode ->
            val palette = appDesignPalette(mode, AppAccentId.AMBER)
            val pairs = seeds.map { seed -> seed to PlaceholderCoverTokens.forSeed(mode, seed) }
            val bases = pairs.map { (_, pair) -> pair.first }.toSet()
            assertEquals("$mode 应恰好覆盖 4 档底色", 4, bases.size)
            pairs.forEach { (seed, pair) ->
                val (base, second) = pair
                assertEquals(
                    "$mode/$seed 同 seed 必须得到同一组颜色",
                    pair,
                    PlaceholderCoverTokens.forSeed(mode, seed),
                )
                assertNotEquals("$mode/$seed 底色与第二色不得相同", base, second)
                listOf("底色" to base, "第二色" to second).forEach { (label, color) ->
                    assertNeutral("$mode/$seed $label", color)
                }
                assertTrue(
                    "$mode/$seed 第二色必须比底色更暗",
                    relativeLuminance(second) < relativeLuminance(base),
                )
                val iconContrast = contrast(palette.textTertiary, base)
                assertTrue(
                    "$mode/$seed 图标对底色对比 ${"%.2f".format(iconContrast)} < 3.0",
                    iconContrast >= 3.0,
                )
            }
            assertTrue("$mode 四档底色 hex 必须互异", bases.map { hexOf(it) }.toSet().size == 4)
        }
    }

    @Test
    fun placeholder_colors_ignore_accent_and_three_accents_stay_hue_separated() {
        val seed = "seed-0"
        val modes = listOf(AppThemeMode.LIGHT, AppThemeMode.DARK, AppThemeMode.BLACK)
        modes.forEach { mode ->
            val pairs = AppAccentId.entries.map { accent ->
                appDesignPalette(mode, accent).resolvedMode to PlaceholderCoverTokens.forSeed(mode, seed)
            }
            assertEquals("$mode 封面配色不得随强调色变化", 1, pairs.toSet().size)
        }
        val accents = AppAccentId.entries
        assertEquals(3, accents.size)
        accents.forEachIndexed { index, first ->
            accents.drop(index + 1).forEach { second ->
                val distance = hueDistance(hueDegrees(first.deepColor), hueDegrees(second.deepColor))
                assertTrue(
                    "${first.name}/${second.name} 强调色色相差 ${"%.1f".format(distance)}° < 30°",
                    distance >= 30f,
                )
                assertNotEquals(
                    "${first.name}/${second.name} deepColor hex 必须不同",
                    hexOf(first.deepColor),
                    hexOf(second.deepColor),
                )
                assertNotEquals(
                    "${first.name}/${second.name} 浅色 accent 必须不同",
                    appDesignPalette(AppThemeMode.LIGHT, first).accent,
                    appDesignPalette(AppThemeMode.LIGHT, second).accent,
                )
            }
        }
    }
}
