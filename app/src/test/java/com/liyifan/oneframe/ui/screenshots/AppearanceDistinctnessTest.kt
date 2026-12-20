/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@GraphicsMode、@Config）、android.graphics（Bitmap、BitmapFactory）；依赖 domain（AppAccentId、AppThemeMode）与 ui.theme（appDesignPalette）；读取 app/src/test/screenshots 下 GoldenScreenshotTest 产出的 400dp 外观矩阵 PNG
[OUTPUT]: 导出 AppearanceDistinctnessTest（首屏强调色面积、三强调色两两像素差、三模式两两像素差三道门禁，3 个用例）
[POS]: test/ui/screenshots 的外观区分度门禁。golden 由 verifyRoborazziDebug 保证与代码一致，本测试在普通 testDebugUnitTest 里对已提交的 golden 做像素统计，防止「色板变了但首屏看不出差别」回潮
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.screenshots

import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.ui.theme.appDesignPalette
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs
import kotlin.math.min

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AppearanceDistinctnessTest {
    @Test
    fun first_screens_carry_enough_accent_family_pixels() {
        forEachCapture { screen, mode, accent, pixels ->
            val share = accentFamilyShare(pixels, accentHue(mode, accent))
            assertTrue(
                "$screen ${mode.name} ${accent.name} 强调色系像素占比 ${format(share)} 低于 $MIN_ACCENT_FAMILY_SHARE",
                share >= MIN_ACCENT_FAMILY_SHARE,
            )
        }
    }

    @Test
    fun accents_are_visually_distinct_within_each_mode() {
        screens.forEach { screen ->
            resolvedModes.forEach { mode ->
                accentPairs.forEach { (first, second) ->
                    val share = differingShare(image(screen, mode, first), image(screen, mode, second))
                    assertTrue(
                        "$screen ${mode.name} $first 与 $second 的像素差占比 ${format(share)} 低于 $MIN_ACCENT_DIFF_SHARE",
                        share >= MIN_ACCENT_DIFF_SHARE,
                    )
                }
            }
        }
    }

    @Test
    fun modes_are_visually_distinct_within_each_accent() {
        screens.forEach { screen ->
            AppAccentId.entries.forEach { accent ->
                modePairs.forEach { (first, second) ->
                    val share = differingShare(image(screen, first, accent), image(screen, second, accent))
                    assertTrue(
                        "$screen $accent ${first.name} 与 ${second.name} 的像素差占比 ${format(share)} 低于 $MIN_MODE_DIFF_SHARE",
                        share >= MIN_MODE_DIFF_SHARE,
                    )
                }
            }
        }
    }

    private fun forEachCapture(block: (String, AppThemeMode, AppAccentId, IntArray) -> Unit) {
        screens.forEach { screen ->
            resolvedModes.forEach { mode ->
                AppAccentId.entries.forEach { accent ->
                    block(screen, mode, accent, image(screen, mode, accent))
                }
            }
        }
    }

    /** 整幅截图的 ARGB 像素，按行主序排列。 */
    private fun image(screen: String, mode: AppThemeMode, accent: AppAccentId): IntArray {
        val name = "${screen}_${mode.name.lowercase()}_${accent.name.lowercase()}_w400dp.png"
        val file = File(SCREENSHOT_DIR, name)
        assertTrue("缺少外观矩阵截图 $name，请先运行 recordRoborazziDebug", file.isFile)
        val bitmap = requireNotNull(BitmapFactory.decodeFile(file.path)) { "无法解码 $name" }
        return IntArray(bitmap.width * bitmap.height).also { pixels ->
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            bitmap.recycle()
        }
    }

    /** 强调色系像素：色相落在强调色 ±30° 内且饱和度不低于 0.35 的像素占比。 */
    private fun accentFamilyShare(pixels: IntArray, accentHue: Float): Double {
        var family = 0L
        var total = 0L
        forEachSampledPixel(pixels) { red, green, blue ->
            total++
            val max = maxOf(red, green, blue)
            val delta = max - minOf(red, green, blue)
            if (max == 0 || delta.toFloat() / max < MIN_ACCENT_SATURATION) return@forEachSampledPixel
            val hue = when (max) {
                red -> ((green - blue).toFloat() / delta).mod(6f)
                green -> (blue - red).toFloat() / delta + 2f
                else -> (red - green).toFloat() / delta + 4f
            } * 60f
            val distance = abs(hue - accentHue).let { min(it, 360f - it) }
            if (distance <= ACCENT_HUE_TOLERANCE_DEGREES) family++
        }
        return family.toDouble() / total
    }

    /** 两张图里任一通道差超过阈值的像素占比。 */
    private fun differingShare(first: IntArray, second: IntArray): Double {
        require(first.size == second.size) { "两张截图尺寸不一致" }
        var differing = 0L
        var total = 0L
        var index = 0
        forEachSampledPixel(first) { red, green, blue ->
            val other = second[index]
            index += PIXEL_STRIDE
            total++
            val delta = maxOf(
                abs(red - ((other shr 16) and 0xFF)),
                abs(green - ((other shr 8) and 0xFF)),
                abs(blue - (other and 0xFF)),
            )
            if (delta > CHANNEL_DELTA_THRESHOLD) differing++
        }
        return differing.toDouble() / total
    }

    /** 按固定步长取样，统计口径对三道门禁一致。 */
    private inline fun forEachSampledPixel(pixels: IntArray, block: (Int, Int, Int) -> Unit) {
        var index = 0
        while (index < pixels.size) {
            val pixel = pixels[index]
            block((pixel shr 16) and 0xFF, (pixel shr 8) and 0xFF, pixel and 0xFF)
            index += PIXEL_STRIDE
        }
    }

    private fun accentHue(mode: AppThemeMode, accent: AppAccentId): Float {
        val color = appDesignPalette(mode, accent).accent
        val red = (color.red * 255f).toInt()
        val green = (color.green * 255f).toInt()
        val blue = (color.blue * 255f).toInt()
        val max = maxOf(red, green, blue)
        val delta = max - minOf(red, green, blue)
        if (delta == 0) return 0f
        val hue = when (max) {
            red -> ((green - blue).toFloat() / delta).mod(6f)
            green -> (blue - red).toFloat() / delta + 2f
            else -> (red - green).toFloat() / delta + 4f
        } * 60f
        return if (hue < 0f) hue + 360f else hue
    }

    private fun format(share: Double): String = "%.1f%%".format(share * 100)

    private companion object {
        const val SCREENSHOT_DIR = "src/test/screenshots"
        const val PIXEL_STRIDE = 7
        const val CHANNEL_DELTA_THRESHOLD = 20
        const val MIN_ACCENT_SATURATION = 0.35f
        const val ACCENT_HUE_TOLERANCE_DEGREES = 30f
        const val MIN_ACCENT_FAMILY_SHARE = 0.15
        const val MIN_ACCENT_DIFF_SHARE = 0.10
        const val MIN_MODE_DIFF_SHARE = 0.30

        val screens = listOf("home", "folder_grid")
        val resolvedModes = listOf(AppThemeMode.LIGHT, AppThemeMode.DARK, AppThemeMode.BLACK)
        val accentPairs = listOf(
            AppAccentId.AMBER to AppAccentId.MOSS,
            AppAccentId.AMBER to AppAccentId.BERRY,
            AppAccentId.MOSS to AppAccentId.BERRY,
        )
        val modePairs = listOf(
            AppThemeMode.LIGHT to AppThemeMode.DARK,
            AppThemeMode.DARK to AppThemeMode.BLACK,
        )
    }
}
