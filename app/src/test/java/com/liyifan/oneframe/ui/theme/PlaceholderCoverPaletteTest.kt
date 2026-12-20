package com.liyifan.oneframe.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

/** 生成封面配色门禁：占位封面必须为中性灰阶（低饱和）且不得出现蓝色系，每组底色与第二色必须不同。 */
class PlaceholderCoverPaletteTest {
    @Test
    fun generatedCoverPalettesAvoidBlueHues() {
        PlaceholderCoverTokens.palettes.forEach { (base, second) ->
            listOf(base, second).forEach { color ->
                val hue = hueDegrees(color)
                assertFalse("生成封面不得使用蓝色系（色相 %.0f）".format(hue), hue in BLUE_HUE_RANGE)
            }
        }
    }

    @Test
    fun generatedCoverPalettesAreNeutralGray() {
        PlaceholderCoverTokens.palettes.forEach { (base, second) ->
            listOf(base, second).forEach { color ->
                val max = max(color.red, max(color.green, color.blue))
                val min = min(color.red, min(color.green, color.blue))
                val saturation = if (max == 0f) 0f else (max - min) / max
                assertTrue("占位封面必须是中性灰阶（饱和度 %.2f）".format(saturation), saturation <= 0.12f)
            }
        }
    }

    @Test
    fun generatedCoverPalettesAreDistinctPairs() {
        assertEquals(6, PlaceholderCoverTokens.palettes.size)
        PlaceholderCoverTokens.palettes.forEach { (base, second) ->
            assertNotEquals(base, second)
        }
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

    private companion object {
        val BLUE_HUE_RANGE = 180f..300f
    }
}
