/*
[INPUT]: 依赖 JUnit 4、Compose ui.graphics.Color、domain.AppAccentId 与 ui.theme（PlaceholderCoverTokens.forSeed、deepColor）
[OUTPUT]: 导出 PlaceholderCoverPaletteTest（三强调色 forSeed 四档同色相 ≤12°、四档两两不同且每对底色与第二色不同、白图标对每档底色 ≥4.5:1、同 seed 结果确定、三强调色色相差 ≥30° 且 hex 互异，2 个用例）
[POS]: ui/theme 的无缩略图生成封面色板门禁。锁定封面以强调色 deepColor 与暖墨混出的同色系四档，保证不同强调色封面可区分且白图标对比度达标。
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

    @Test
    fun forSeed_covers_four_distinct_same_hue_tiers_with_white_icon_contrast() {
        val seeds = (0 until 256).map { "seed-$it" }
        AppAccentId.entries.forEach { accent ->
            val deepHue = hueDegrees(accent.deepColor)
            val pairs = seeds.map { seed -> seed to PlaceholderCoverTokens.forSeed(accent, seed) }
            val bases = pairs.map { (_, pair) -> pair.first }.toSet()
            assertEquals("$accent 应恰好覆盖 4 档底色", 4, bases.size)
            pairs.forEach { (seed, pair) ->
                val (base, second) = pair
                assertEquals(
                    "$accent/$seed 同 seed 必须得到同一组颜色",
                    pair,
                    PlaceholderCoverTokens.forSeed(accent, seed),
                )
                assertNotEquals("$accent/$seed 底色与第二色不得相同", base, second)
                listOf("底色" to base, "第二色" to second).forEach { (label, color) ->
                    val distance = hueDistance(hueDegrees(color), deepHue)
                    assertTrue(
                        "$accent/$seed $label 色相差 ${"%.1f".format(distance)}° > 12°",
                        distance <= 12f,
                    )
                }
                val whiteContrast = contrast(Color.White, base)
                assertTrue(
                    "$accent/$seed 白图标对底色对比 ${"%.2f".format(whiteContrast)} < 4.5",
                    whiteContrast >= 4.5,
                )
            }
            assertTrue("$accent 四档底色 hex 必须互异", bases.map { hexOf(it) }.toSet().size == 4)
        }
    }

    @Test
    fun three_accents_are_hue_separated_and_have_distinct_deep_colors() {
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
