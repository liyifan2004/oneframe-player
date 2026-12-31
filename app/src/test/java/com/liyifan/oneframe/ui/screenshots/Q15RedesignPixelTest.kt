/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、android.graphics.BitmapFactory；读取 app/src/test/screenshots 下 Q15RedesignScreenshotTest 产出的 q15_g38、q15_g39 与 q15_g40 系列 PNG；依赖 domain（AppAccentId、AppThemeMode）与 ui.theme（appDesignPalette）
[OUTPUT]: 导出 Q15RedesignPixelTest（Q15 像素实测门禁：浅深两套已选区间填充左缘等于刻度原点 44dp（88px ±1px）、圆形标签 1dp textTertiary 圆环像素对比度 ≥3:1、睡眠定时与倍速面板头部无 1dp 分隔线，6 个用例）
[POS]: test/ui/screenshots 的 Q15 返工像素门禁。q15_* 截图由 recordRoborazziDebug 产出并由 verifyRoborazziDebug 防回归；本测试在普通单测中直接量取修改后截图的关键像素，锁定已选区间几何、圆环对比度与分隔线移除。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.screenshots

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.toArgb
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
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class Q15RedesignPixelTest {
    @Test
    fun selected_range_left_edge_starts_at_tick_origin_light() {
        assertSelectionStartsAtTickOrigin("light", "q15_g40_ruler_timer_mid_light_w400dp.png")
    }

    @Test
    fun selected_range_left_edge_starts_at_tick_origin_dark() {
        assertSelectionStartsAtTickOrigin("dark", "q15_g40_ruler_timer_mid_dark_w400dp.png")
    }

    @Test
    fun label_ring_contrast_meets_three_to_one_light() {
        assertRingContrast("q15_g40_ruler_timer_zero_light_w400dp.png")
    }

    @Test
    fun label_ring_contrast_meets_three_to_one_dark() {
        assertRingContrast("q15_g40_ruler_timer_zero_dark_w400dp.png")
    }

    @Test
    fun timer_header_has_no_one_pixel_divider_light_and_dark() {
        listOf("light", "dark").forEach { theme ->
            assertNoHeaderDivider(theme, "q15_g38_timer_on_${theme}_w400dp.png")
        }
    }

    @Test
    fun speed_header_has_no_one_pixel_divider_light_and_dark() {
        listOf("light", "dark").forEach { theme ->
            assertNoHeaderDivider(theme, "q15_g39_speed_mid_${theme}_w400dp.png")
        }
    }

    private fun assertSelectionStartsAtTickOrigin(theme: String, fileName: String) {
        val image = image(fileName)
        val palette = appDesignPalette(
            mode = if (theme == "light") AppThemeMode.LIGHT else AppThemeMode.DARK,
            accent = AppAccentId.AMBER,
        )
        val selection = palette.accentSoft.toRgb()
        // 组件舞台：图片宽 360dp、内边距 20dp、刻度尺左右内缩 24dp → 刻度原点 44dp = 88px（xhdpi 2x）。
        // 原点处的主刻度线 2dp 宽居中覆盖 86..89px，因此已选区间从原点绘制时首个可见填充像素为 90px。
        val expectedOriginPx = 88
        val tickHalfWidthPx = 2
        val sampleX = 200
        val bandRows = (0 until image.height).filter { y ->
            image.near(image.rgb(sampleX, y), selection, tolerance = 4)
        }
        assertTrue("$fileName 未找到 accentSoft 已选区间", bandRows.isNotEmpty())
        // 取选区带垂直中点行，避开上下圆角对左右缘的收窄。
        val bandRow = (bandRows.first() + bandRows.last()) / 2
        var firstSelectionX = -1
        for (x in 0 until image.width) {
            if (image.near(image.rgb(x, bandRow), selection, tolerance = 4)) {
                firstSelectionX = x
                break
            }
        }
        assertTrue("$fileName 未找到已选区间左缘", firstSelectionX >= 0)
        assertTrue(
            "$fileName 已选区间首个可见填充应在刻度原点 + 主刻度半宽 ${expectedOriginPx + tickHalfWidthPx}px ±1px，实测 ${firstSelectionX}px",
            abs(firstSelectionX - (expectedOriginPx + tickHalfWidthPx)) <= 1,
        )
        for (x in 0 until expectedOriginPx - 2) {
            assertTrue(
                "$fileName 刻度原点左侧不应出现已选区间填充（x=$x）",
                !image.near(image.rgb(x, bandRow), selection, tolerance = 4),
            )
        }
    }

    private fun assertRingContrast(fileName: String) {
        val image = image(fileName)
        // 组件舞台：标签 0 圆心 (88px, 80px)，32dp 圆半径 32px，圆环 1dp 位于圆周内侧。
        val background = image.rgb(88, 44)
        val points = listOf(
            80..96 to 47..53,
            80..96 to 107..113,
            54..60 to 72..88,
            116..122 to 72..88,
        ).flatMap { (xs, ys) -> xs.flatMap { x -> ys.map { y -> x to y } } }
        val bestContrast = points.maxOf { (x, y) -> contrast(image.rgb(x, y), background) }
        assertTrue(
            "$fileName 圆形标签圆环对背景最大对比度 ${"%.2f".format(bestContrast)} < 3.0",
            bestContrast >= 3.0,
        )
    }

    private fun assertNoHeaderDivider(theme: String, fileName: String) {
        val image = image(fileName)
        val palette = appDesignPalette(
            mode = if (theme == "light") AppThemeMode.LIGHT else AppThemeMode.DARK,
            accent = AppAccentId.AMBER,
        )
        val surface = palette.surface.toRgb()
        val sheetTop = findSheetTop(image, surface)
        assertTrue("$fileName 未找到底部弹层面板顶部", sheetTop >= 0)
        // 弹层内容顶边 = 面板顶边 + 48dp 拖柄（96px）；原 1dp 分隔线位于内容顶边下约 63.5dp（127px）。
        val contentTop = sheetTop + 96
        val scanStart = contentTop + 112
        val scanEnd = contentTop + 168
        val probeX = 560
        for (y in scanStart..scanEnd) {
            val pixel = image.rgb(probeX, y)
            assertTrue(
                "$fileName 头部不应有分隔线：($probeX,$y) 像素 ${pixel.joinToString()} 与 surface ${surface.joinToString()} 不一致",
                image.near(pixel, surface, tolerance = 2),
            )
        }
    }

    private fun findSheetTop(image: ImageData, surface: IntArray): Int {
        val centerX = image.width / 2
        var run = 0
        var start = -1
        for (y in 0 until image.height) {
            if (image.near(image.rgb(centerX, y), surface, tolerance = 2)) {
                if (run == 0) start = y
                run++
                if (run >= 8) return start
            } else {
                run = 0
            }
        }
        return -1
    }

    private fun contrast(first: IntArray, second: IntArray): Double {
        val l1 = relativeLuminance(first)
        val l2 = relativeLuminance(second)
        val high = max(l1, l2)
        val low = min(l1, l2)
        return (high + 0.05) / (low + 0.05)
    }

    private fun relativeLuminance(rgb: IntArray): Double {
        fun channel(value: Int): Double {
            val normalized = value / 255.0
            return if (normalized <= 0.04045) normalized / 12.92 else ((normalized + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(rgb[0]) + 0.7152 * channel(rgb[1]) + 0.0722 * channel(rgb[2])
    }

    private fun androidx.compose.ui.graphics.Color.toRgb(): IntArray {
        val argb = toArgb()
        return intArrayOf((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF)
    }

    private fun image(fileName: String): ImageData {
        val file = File(SCREENSHOT_DIR, fileName)
        assertTrue("缺少 Q15 验收截图 $fileName，请先运行 recordRoborazziDebug", file.isFile)
        val bitmap = requireNotNull(BitmapFactory.decodeFile(file.path)) { "无法解码 $fileName" }
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val width = bitmap.width
        bitmap.recycle()
        return ImageData(width, pixels)
    }

    private class ImageData(width: Int, private val pixels: IntArray) {
        val width: Int = width
        val height: Int = pixels.size / width

        fun rgb(x: Int, y: Int): IntArray {
            val pixel = pixels[y * width + x]
            return intArrayOf((pixel shr 16) and 0xFF, (pixel shr 8) and 0xFF, pixel and 0xFF)
        }

        fun near(first: IntArray, second: IntArray, tolerance: Int): Boolean = abs(first[0] - second[0]) <= tolerance &&
            abs(first[1] - second[1]) <= tolerance &&
            abs(first[2] - second[2]) <= tolerance
    }

    private companion object {
        const val SCREENSHOT_DIR = "src/test/screenshots"
    }
}
