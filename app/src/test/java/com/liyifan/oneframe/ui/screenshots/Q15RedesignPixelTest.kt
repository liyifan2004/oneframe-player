/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、android.graphics.BitmapFactory；读取 app/src/test/screenshots 下 Q15RedesignScreenshotTest 产出的 q15_g38、q15_g39 与 q15_g40 系列 PNG；依赖 domain（AppAccentId、AppThemeMode）与 ui.theme（appDesignPalette）
[OUTPUT]: 导出 Q15RedesignPixelTest（Q15 像素实测门禁：浅深两套已选区间填充左缘等于刻度原点 44dp（88px ±1px）、圆形标签 1dp textTertiary 圆环像素对比度 ≥3:1、睡眠定时与倍速面板头部无 1dp 分隔线、倍速面板与刻度尺组件截图次刻度 0.25× 抽稀（16 根刻度 / 8 根次刻度、pitch 20.8dp 或 18.1dp ≥8dp、无 0.05× 残余刻度、次刻度核心线宽 2–3px / 主刻度 4–5px、主刻度较次刻度底端长 16–17px ≈8dp、游标中心 148.0dp 不变），8 个用例）
[POS]: test/ui/screenshots 的 Q15 像素门禁。q15_* 截图由 recordRoborazziDebug 产出并由 verifyRoborazziDebug 防回归；本测试在普通单测中直接量取修改后截图的关键像素，锁定已选区间几何、圆环对比度、分隔线移除与倍速次刻度抽稀后的相对边界。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.screenshots

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.toArgb
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.ui.theme.appDesignPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import kotlin.math.roundToInt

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

    @Test
    fun speed_ruler_minor_ticks_are_thinned_to_quarter_step_light_and_dark() {
        listOf("light", "dark").forEach { theme ->
            assertSpeedRulerThinned(
                theme = theme,
                fileName = "q15_g39_speed_mid_${theme}_w400dp.png",
                expectedOriginPx = 88f,
                expectedUsablePx = 624f,
            )
        }
    }

    @Test
    fun ruler_component_speed_minor_ticks_are_thinned_to_quarter_step_light_and_dark() {
        listOf("light", "dark").forEach { theme ->
            assertSpeedRulerThinned(
                theme = theme,
                fileName = "q15_g40_ruler_speed_mid_${theme}_w400dp.png",
                expectedOriginPx = 88f,
                expectedUsablePx = 544f,
            )
        }
    }

    /**
     * 从真实截图量取倍速刻度尺：16 根刻度（8 次 + 8 主，1.5× 主刻度被游标覆盖）、
     * pitch ≥ 8dp 且等于 0.25× 网格、0.05× 残余刻度不存在、次/主刻度线宽与高度差、游标位置。
     */
    private fun assertSpeedRulerThinned(
        theme: String,
        fileName: String,
        expectedOriginPx: Float,
        expectedUsablePx: Float,
    ) {
        val geometry = SpeedRulerGeometry(expectedOriginPx, expectedUsablePx)
        val probe = speedRulerProbe(theme, fileName)
        val allRuns = probe.runsAt(probe.rowBothTicks)
        val majorRuns = probe.runsAt(probe.rowMajorOnly)
        val minorRuns = minorRuns(allRuns, majorRuns)
        assertTickCounts(fileName, allRuns, minorRuns, majorRuns)
        assertTickPitchAndGrid(fileName, allRuns, geometry)
        val cursorColumns = probe.cursorColumns()
        assertTrue("$fileName 未找到强调色游标", cursorColumns.isNotEmpty())
        val cursorRange = cursorColumns.first()..cursorColumns.last()
        assertNoLegacyFiveHundredthsTicks(probe, cursorRange, geometry)
        assertTickWidths(fileName, probe, minorRuns, majorRuns)
        assertTickHeights(fileName, probe, minorRuns, majorRuns)
        assertCursorPosition(fileName, probe, cursorRange, geometry)
    }

    private data class SpeedRulerColors(
        val surface: IntArray,
        val selection: IntArray,
        val tick: IntArray,
        val accent: IntArray,
    )

    private data class SpeedRulerGeometry(
        val originPx: Float,
        val usablePx: Float,
    )

    private inner class SpeedRulerProbe(
        val fileName: String,
        val image: ImageData,
        private val colors: SpeedRulerColors,
        val centerY: Int,
        private val selectionRange: IntRange,
    ) {
        val rowBothTicks: Int get() = centerY - 12
        val rowMajorOnly: Int get() = centerY + 12

        fun backgroundAt(x: Int): IntArray = if (x in selectionRange.first - 2..selectionRange.last + 2) colors.selection else colors.surface

        fun isInk(pixel: IntArray, x: Int): Boolean = colorDistance(pixel, colors.tick) < colorDistance(pixel, backgroundAt(x)) || image.near(pixel, colors.accent, tolerance = 12)

        fun isAccent(pixel: IntArray): Boolean = image.near(pixel, colors.accent, tolerance = 8)

        fun columnContainsCursor(x: Int): Boolean = (centerY - 40..centerY + 40).count { y -> isAccent(image.rgb(x, y)) } > 30

        fun runsAt(rowY: Int): List<IntRange> {
            val runs = mutableListOf<IntRange>()
            var x = 60
            val maxX = image.width - 20
            while (x < maxX) {
                if (isInk(image.rgb(x, rowY), x)) {
                    val start = x
                    while (x < maxX && isInk(image.rgb(x, rowY), x)) x++
                    runs.add(start..(x - 1))
                } else {
                    x++
                }
            }
            return runs
        }

        fun cursorColumns(): List<Int> = (0 until image.width).filter(::columnContainsCursor)

        fun coreWidth(run: IntRange): Int = run.count { x -> isInk(image.rgb(x, rowBothTicks), x) }

        fun tickExtent(run: IntRange): Pair<Int, Int>? {
            val x = run.maxByOrNull { candidate ->
                colorDistance(image.rgb(candidate, rowBothTicks), backgroundAt(candidate))
            } ?: return null
            if (columnContainsCursor(x)) return null
            val rows = (centerY - 60..centerY + 60).filter { y ->
                y in 0 until image.height &&
                    colorDistance(image.rgb(x, y), colors.tick) < colorDistance(image.rgb(x, y), backgroundAt(x))
            }
            return if (rows.isEmpty()) null else rows.first() to rows.last()
        }
    }

    private fun speedRulerProbe(theme: String, fileName: String): SpeedRulerProbe {
        val image = image(fileName)
        val palette = appDesignPalette(
            mode = if (theme == "light") AppThemeMode.LIGHT else AppThemeMode.DARK,
            accent = AppAccentId.AMBER,
        )
        val selection = palette.accentSoft.toRgb()
        // 已选区间带（accentSoft）定位刻度中心：带高 28dp，中心与刻度区中心重合。
        val bandRows = (0 until image.height).filter { y ->
            (0 until image.width).count { x -> image.near(image.rgb(x, y), selection, tolerance = 6) } > 20
        }
        assertTrue("$fileName 未找到 accentSoft 已选区间带", bandRows.isNotEmpty())
        val centerY = (bandRows.first() + bandRows.last()) / 2
        val selectionXs = (0 until image.width).filter { x ->
            image.near(image.rgb(x, centerY), selection, tolerance = 6)
        }
        return SpeedRulerProbe(
            fileName = fileName,
            image = image,
            colors = SpeedRulerColors(
                surface = palette.surface.toRgb(),
                selection = selection,
                tick = palette.textTertiary.toRgb(),
                accent = palette.accent.toRgb(),
            ),
            centerY = centerY,
            selectionRange = selectionXs.first()..selectionXs.last(),
        )
    }

    private fun minorRuns(allRuns: List<IntRange>, majorRuns: List<IntRange>): List<IntRange> {
        val majorCenters = majorRuns.map { (it.first + it.last) / 2f }
        return allRuns.filter { run ->
            val center = (run.first + run.last) / 2f
            majorCenters.none { majorCenter -> abs(center - majorCenter) <= 4f }
        }
    }

    private fun assertTickCounts(
        fileName: String,
        allRuns: List<IntRange>,
        minorRuns: List<IntRange>,
        majorRuns: List<IntRange>,
    ) {
        assertEquals("$fileName 总刻度应为 16 根（8 次 + 8 主）", 16, allRuns.size)
        assertEquals("$fileName 次刻度应为 8 根（每 0.5× 主刻度区间 1 根）", 8, minorRuns.size)
        assertEquals("$fileName 主刻度应为 8 根", 8, majorRuns.size)
    }

    private fun assertTickPitchAndGrid(
        fileName: String,
        allRuns: List<IntRange>,
        geometry: SpeedRulerGeometry,
    ) {
        val density = 2f
        // 相邻刻度中心距 = 0.25× / 3.75× × 可用宽；面板 312dp → 20.8dp，组件 272dp → 18.13dp。
        val expectedPitchPx = geometry.usablePx * 0.25f / 3.75f
        val expectedPitchDp = expectedPitchPx / density
        assertTrue("$fileName 期望次刻度 pitch 应 ≥8dp：$expectedPitchDp", expectedPitchDp >= 8f)
        val centers = allRuns.map { (it.first + it.last) / 2f }.sorted()
        centers.zipWithNext().forEachIndexed { index, (left, right) ->
            val gapDp = (right - left) / density
            assertTrue("$fileName 第 ${index + 1} 段刻度间距 $gapDp dp 应 ≥8dp", gapDp >= 8f)
            assertEquals("$fileName 第 ${index + 1} 段刻度间距", expectedPitchDp, gapDp, 0.6f)
            assertEquals(
                "$fileName 第 ${index + 1} 段刻度间距应保持 0.25× 等距",
                expectedPitchPx,
                right - left,
                1.2f,
            )
        }
        centers.forEachIndexed { index, center ->
            val expectedCenter = geometry.originPx + expectedPitchPx * index
            assertTrue(
                "$fileName 第 ${index + 1} 根刻度中心应在 0.25× 网格 $expectedCenter px，实测 $center px",
                abs(center - expectedCenter) <= 1.5f,
            )
        }
    }

    private fun assertNoLegacyFiveHundredthsTicks(
        probe: SpeedRulerProbe,
        cursorRange: IntRange,
        geometry: SpeedRulerGeometry,
    ) {
        // 0.05× 旧刻度必须全部消失（跳过已被 0.25× 网格覆盖的位置与游标遮挡区域）。
        val legacySteps = (1..74).filter { stepIndex -> stepIndex % 5 != 0 }
        legacySteps.forEach { stepIndex ->
            val speed = 0.25f + stepIndex * 0.05f
            val expectedX = geometry.originPx + geometry.usablePx * ((speed - 0.25f) / 3.75f)
            val probeX = expectedX.roundToInt()
            val isCursorOccluded = probeX in cursorRange.first - 3..cursorRange.last + 3
            if (!isCursorOccluded) {
                val sampleXs = (probeX - 1..probeX + 1).filter { x -> x in 0 until probe.image.width }
                sampleXs.forEach { x ->
                    assertFalse(
                        "${probe.fileName} 旧 0.05× 刻度 $speed 不应再绘制（x=$x）",
                        probe.isInk(probe.image.rgb(x, probe.rowBothTicks), x),
                    )
                }
            }
        }
    }

    private fun assertTickWidths(
        fileName: String,
        probe: SpeedRulerProbe,
        minorRuns: List<IntRange>,
        majorRuns: List<IntRange>,
    ) {
        // 线宽：次刻度核心 1dp≈2–3px，主刻度核心 2dp≈4–5px。
        minorRuns.map(probe::coreWidth).forEach { width ->
            assertTrue("$fileName 次刻度核心线宽 $width px 应为 2–3px（1dp 含抗锯齿）", width in 2..3)
        }
        majorRuns.map(probe::coreWidth).forEach { width ->
            assertTrue("$fileName 主刻度核心线宽 $width px 应为 4–5px（2dp 含抗锯齿）", width in 4..5)
        }
    }

    private fun assertTickHeights(
        fileName: String,
        probe: SpeedRulerProbe,
        minorRuns: List<IntRange>,
        majorRuns: List<IntRange>,
    ) {
        // 高度与高度差：次刻度 10dp（20–22px，含圆头），主刻度 18dp（38–40px）；底端主刻度长 16–17px ≈ 8dp。
        val minorExtents = minorRuns.map(probe::tickExtent)
        minorExtents.forEach { extent ->
            assertTrue("$fileName 次刻度高度应为 20–22px", extent != null && extent.second - extent.first + 1 in 20..22)
        }
        val measuredMinors = minorExtents.filterNotNull()
        val minorBottom = measuredMinors.map { it.second }.average()
        val minorTop = measuredMinors.map { it.first }.average()
        val measuredMajors = majorRuns.map(probe::tickExtent).filterNotNull()
        assertEquals("$fileName 主刻度中 7 根可见（1 根与游标重合）", 7, measuredMajors.size)
        measuredMajors.forEach { extent ->
            assertTrue("$fileName 主刻度高度应为 38–40px", extent.second - extent.first + 1 in 38..40)
            val bottomDiff = extent.second - minorBottom
            assertTrue("$fileName 主刻度底端应比次刻度长 16–17px（≈8dp）：$bottomDiff px", bottomDiff in 15f..18f)
            assertTrue(
                "$fileName 主刻度顶端应与次刻度基本齐平：${extent.first - minorTop}",
                abs(extent.first - minorTop) <= 1.5f,
            )
        }
    }

    private fun assertCursorPosition(
        fileName: String,
        probe: SpeedRulerProbe,
        cursorRange: IntRange,
        geometry: SpeedRulerGeometry,
    ) {
        val density = 2f
        // 游标位置不变：1.5× 处 cursor = 原点 + 可用宽 × (1.5−0.25)/3.75（面板 148.0dp）。
        val expectedCursorPx = geometry.originPx + geometry.usablePx * (1.25f / 3.75f)
        val cursorCenterPx = (cursorRange.first + cursorRange.last) / 2f
        assertTrue(
            "$fileName 游标中心应在 ${expectedCursorPx / density}dp，实测 ${cursorCenterPx / density}dp",
            abs(cursorCenterPx - expectedCursorPx) <= 1.5f,
        )
        assertTrue("$fileName 游标核心宽应为 3–5px（2dp 含抗锯齿）", cursorRange.last - cursorRange.first + 1 in 3..5)
        val cursorCenterX = cursorRange.first + (cursorRange.last - cursorRange.first) / 2
        val cursorExtent = (probe.centerY - 50..probe.centerY + 50).count { y ->
            probe.isAccent(probe.image.rgb(cursorCenterX, y))
        }
        assertTrue("$fileName 游标高度应约 36dp：$cursorExtent px", cursorExtent in 68..78)
    }

    private fun colorDistance(first: IntArray, second: IntArray): Int = abs(first[0] - second[0]) + abs(first[1] - second[1]) + abs(first[2] - second[2])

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
