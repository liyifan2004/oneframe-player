/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、android.graphics.BitmapFactory；读取 app/src/test/screenshots 下 Q17RedesignScreenshotTest 产出的 q17_g45_scrim_* PNG；依赖 ui.theme.MediaOverlayTokens
[OUTPUT]: 导出 Q17RedesignPixelTest（G-45 Hero 卡片整卡遮罩逐像素门禁：顶部与底部浓度匹配 HeroScrimStops、四角内侧与底部无亮条，2 个浅深用例）
[POS]: test/ui/screenshots 的 Q17 继续播放逻辑修复与卡片遮罩像素门禁。q17_* 截图由 verifyRoborazziDebug 保证与代码一致，本测试在普通 testDebugUnitTest 中直接量取白底缩略图上的遮罩合成亮度，防止底部遮罩未覆盖整卡露出亮条或遮罩过黑回流。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.screenshots

import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class Q17RedesignPixelTest {
    @Test
    fun g45_hero_scrim_covers_full_card_without_bottom_bright_strip() {
        listOf("light", "dark").forEach { theme ->
            assertScrimCoverage(theme, image("q17_g45_scrim_${theme}_w400dp.png"))
        }
    }

    @Test
    fun g45_hero_scrim_tokens_stay_between_scrim_and_scrim_strong() {
        val starts = MediaOverlayTokens.HeroScrimStops.first().second
        val ends = MediaOverlayTokens.HeroScrimStops.last().second
        assertTrue(
            "Hero 顶部遮罩起始浓度必须为 scrim 60%：$starts",
            abs(starts - MediaOverlayTokens.scrim.alpha) < 0.001f,
        )
        assertTrue(
            "Hero 底部遮罩收束必须为 scrimStrong 78%：$ends",
            abs(ends - MediaOverlayTokens.scrimStrong.alpha) < 0.001f,
        )
    }

    private fun assertScrimCoverage(theme: String, image: ImageData) {
        val bounds = cardBounds(image, image.rgb(4, 4))
        val height = bounds.bottom - bounds.top + 1
        assertTrue("$theme Hero 卡片高度至少 184dp（368px）：$height", height >= 368)
        val context = CoverageContext(theme, image, bounds)
        context.assertTopAndBottom()
        context.assertInteriorRows()
        context.assertCorners()
        context.assertBottomMonotonic()
    }

    private inner class CoverageContext(
        val theme: String,
        val image: ImageData,
        val bounds: CardBounds,
    ) {
        val left = CARD_LEFT_PX
        val right = image.width - CARD_RIGHT_MARGIN_PX
        val expectedTop = (255.0 * (1.0 - MediaOverlayTokens.scrim.alpha)).roundToInt()
        val expectedBottom = (255.0 * (1.0 - MediaOverlayTokens.scrimStrong.alpha)).roundToInt()
        val maxAllowed = expectedTop + 8

        fun assertTopAndBottom() {
            assertPixelNear("$theme 顶部遮罩与 scrim 60% 一致", image.rgb(left + 16, bounds.top + 40), expectedTop)
            assertPixelNear("$theme 底部遮罩与 scrimStrong 78% 一致", image.rgb(left + 16, bounds.bottom - 12), expectedBottom)
        }

        fun assertInteriorRows() {
            val height = bounds.bottom - bounds.top + 1
            listOf(40, height / 2, height - 40).forEach { offset ->
                listOf(left + 16, right - 16).forEach { x ->
                    val value = image.rgb(x, bounds.top + offset)[0]
                    assertTrue(
                        "$theme 卡片内部 (x=$x,y=${bounds.top + offset}) 亮度 $value 高于上限 $maxAllowed，疑似出现亮条",
                        value <= maxAllowed && value >= expectedBottom - 6,
                    )
                }
            }
        }

        fun assertCorners() {
            listOf(
                left + 16 to bounds.top + 40,
                right - 16 to bounds.top + 40,
                left + 16 to bounds.bottom - 12,
                right - 16 to bounds.bottom - 12,
            ).forEach { (x, y) ->
                val value = image.rgb(x, y)[0]
                assertTrue(
                    "$theme 四角内侧 (x=$x,y=$y) 遮罩不连续，亮度 $value 不在 ${expectedBottom - 6}..$maxAllowed",
                    value in (expectedBottom - 6)..maxAllowed,
                )
            }
        }

        fun assertBottomMonotonic() {
            var previous = expectedTop
            for (y in bounds.top + 40..bounds.bottom - 12) {
                val value = image.rgb(left + 16, y)[0]
                assertTrue(
                    "$theme 底部区域 y=$y 出现亮条：亮度 $value 高于上一行 $previous",
                    value <= previous + 3,
                )
                previous = value
            }
        }
    }

    private fun assertPixelNear(label: String, pixel: IntArray, expected: Int) {
        assertTrue(
            "$label（期望 $expected）：${pixel.joinToString()}",
            abs(pixel[0] - expected) <= 4 &&
                pixel[0] == pixel[1] &&
                pixel[1] == pixel[2],
        )
    }

    private fun cardBounds(image: ImageData, background: IntArray): CardBounds {
        val centerX = image.width / 2
        var top = -1
        var bottom = -1
        for (y in 0 until image.height) {
            if (isCardPixel(image.rgb(centerX, y), background)) {
                if (top < 0) top = y
                bottom = y
            }
        }
        assertTrue("截图必须找到 Hero 卡片区域", top >= 0 && bottom > top)
        return CardBounds(top, bottom)
    }

    private fun isCardPixel(pixel: IntArray, background: IntArray): Boolean {
        val delta = maxOf(
            abs(pixel[0] - background[0]),
            abs(pixel[1] - background[1]),
            abs(pixel[2] - background[2]),
        )
        return delta > 12
    }

    private fun image(fileName: String): ImageData {
        val file = File(SCREENSHOT_DIR, fileName)
        assertTrue("缺少 Q17 验收截图 $fileName，请先运行 recordRoborazziDebug", file.isFile)
        val bitmap = requireNotNull(BitmapFactory.decodeFile(file.path)) { "无法解码 $fileName" }
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val width = bitmap.width
        bitmap.recycle()
        return ImageData(width, pixels)
    }

    private data class CardBounds(val top: Int, val bottom: Int)

    private class ImageData(width: Int, private val pixels: IntArray) {
        val width: Int = width
        val height: Int = pixels.size / width

        fun rgb(x: Int, y: Int): IntArray {
            val pixel = pixels[y * width + x]
            return intArrayOf((pixel shr 16) and 0xFF, (pixel shr 8) and 0xFF, pixel and 0xFF)
        }
    }

    private companion object {
        const val SCREENSHOT_DIR = "src/test/screenshots"
        const val CARD_LEFT_PX = 32
        const val CARD_RIGHT_MARGIN_PX = 32
    }
}
