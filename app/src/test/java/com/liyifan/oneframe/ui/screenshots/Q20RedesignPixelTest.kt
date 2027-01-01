/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、android.graphics.BitmapFactory；读取 app/src/test/screenshots 下 Q20RedesignScreenshotTest 产出的 q20_g46 与 q20_g47 系列 PNG；依赖 domain（AppAccentId、AppThemeMode）与 ui.theme（appDesignPalette）
[OUTPUT]: 导出 Q20RedesignPixelTest（Q20 像素实测门禁：音量刻度尺组件浅深截图 13 根刻度（7 主 + 6 次）、25% 抽稀网格 pitch 45.33px ≥ 8dp、无 5% 残余刻度、次刻度 2–3px 宽 20–22px 高 / 主刻度 4–5px 宽 38–40px 高、游标 150% 位于 360px 与已选区间左缘等于刻度原点；均衡器频段 AppSlider 组件 0 dB 中心刻度线 1dp×10dp 位于滑动区中心且非中心列无刻度、刻度对底色对比度 ≥3:1；音量面板头部无 1dp 分隔线，3 个用例）
[POS]: test/ui/screenshots 的 Q20 像素门禁。q20_* 截图由 recordRoborazziDebug 产出并由 verifyRoborazziDebug 防回归；本测试在普通单测中读取截图实测量刻度尺抽稀几何、游标位置、滑杆中心刻度线与头部无分隔线。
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
class Q20RedesignPixelTest {
    @Test
    fun volume_ruler_uses_25_percent_thinned_ticks_and_half_scale_cursor_light_and_dark() {
        listOf("light", "dark").forEach { theme ->
            assertVolumeRuler(
                theme = theme,
                fileName = "q20_g47_ruler_volume_150_${theme}_w400dp.png",
                expectedOriginPx = 88f,
                expectedUsablePx = 544f,
            )
        }
    }

    @Test
    fun equalizer_slider_draws_center_zero_db_tick_line_light_and_dark() {
        listOf("light", "dark").forEach { theme ->
            assertSliderCenterTick(theme = theme, fileName = "q20_g47_slider_eq_band_${theme}_w400dp.png")
        }
    }

    @Test
    fun volume_panel_header_has_no_one_pixel_divider_light_and_dark() {
        listOf("light", "dark").forEach { theme ->
            assertNoHeaderDivider(theme, "q20_g46_volume_100_off_${theme}_w400dp.png")
        }
    }

    private data class RulerColors(
        val surface: IntArray,
        val selection: IntArray,
        val tick: IntArray,
        val accent: IntArray,
    )

    private inner class VolumeRulerProbe(
        val fileName: String,
        val image: ImageData,
        val colors: RulerColors,
        val centerY: Int,
        val selectionRange: IntRange,
    ) {
        val rowBothTicks: Int get() = centerY - 8
        val rowMajorOnly: Int get() = centerY + 12

        fun backgroundAt(x: Int): IntArray = if (x in selectionRange.first - 2..selectionRange.last + 2) colors.selection else colors.surface

        fun isInk(pixel: IntArray, x: Int): Boolean = colorDistance(pixel, colors.tick) < colorDistance(pixel, backgroundAt(x)) ||
            image.near(pixel, colors.accent, tolerance = 12)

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

    private fun volumeRulerProbe(theme: String, fileName: String): VolumeRulerProbe {
        val image = image(fileName)
        val palette = appDesignPalette(
            mode = if (theme == "light") AppThemeMode.LIGHT else AppThemeMode.DARK,
            accent = AppAccentId.AMBER,
        )
        val selection = palette.accentSoft.toRgb()
        val bandRows = (0 until image.height).filter { y ->
            (0 until image.width).count { x -> image.near(image.rgb(x, y), selection, tolerance = 6) } > 20
        }
        assertTrue("$fileName 未找到 accentSoft 已选区间带", bandRows.isNotEmpty())
        val centerY = (bandRows.first() + bandRows.last()) / 2
        val selectionXs = (0 until image.width).filter { x ->
            image.near(image.rgb(x, centerY), selection, tolerance = 6)
        }
        return VolumeRulerProbe(
            fileName = fileName,
            image = image,
            colors = RulerColors(
                surface = palette.surface.toRgb(),
                selection = selection,
                tick = palette.textTertiary.toRgb(),
                accent = palette.accent.toRgb(),
            ),
            centerY = centerY,
            selectionRange = selectionXs.first()..selectionXs.last(),
        )
    }

    private fun assertVolumeRuler(
        theme: String,
        fileName: String,
        expectedOriginPx: Float,
        expectedUsablePx: Float,
    ) {
        val probe = volumeRulerProbe(theme, fileName)
        val allRuns = probe.runsAt(probe.rowBothTicks)
        val majorRuns = probe.runsAt(probe.rowMajorOnly)
        val minorRuns = minorRunsOf(allRuns, majorRuns)
        assertRulerTickCounts(fileName, allRuns, minorRuns, majorRuns)
        assertRulerTickGrid(fileName, allRuns, expectedOriginPx, expectedUsablePx)
        val cursorColumns = probe.cursorColumns()
        assertTrue("$fileName 未找到强调色游标", cursorColumns.isNotEmpty())
        val cursorRange = cursorColumns.first()..cursorColumns.last()
        assertNoLegacyTicks(probe, cursorRange, expectedOriginPx, expectedUsablePx)
        assertRulerTickShapes(fileName, probe, minorRuns, majorRuns)
        assertRulerCursorPosition(fileName, probe, cursorRange, expectedOriginPx, expectedUsablePx)
        assertRulerSelectionLeftEdge(fileName, probe, expectedOriginPx)
    }

    private fun minorRunsOf(allRuns: List<IntRange>, majorRuns: List<IntRange>): List<IntRange> {
        val majorCenters = majorRuns.map { (it.first + it.last) / 2f }
        return allRuns.filter { run ->
            val center = (run.first + run.last) / 2f
            majorCenters.none { majorCenter -> abs(center - majorCenter) <= 4f }
        }
    }

    private fun assertRulerTickCounts(
        fileName: String,
        allRuns: List<IntRange>,
        minorRuns: List<IntRange>,
        majorRuns: List<IntRange>,
    ) {
        assertEquals("$fileName 总刻度应为 13 根（6 次 + 7 主）", 13, allRuns.size)
        assertEquals("$fileName 次刻度应为 6 根（25% 抽稀）", 6, minorRuns.size)
        assertEquals("$fileName 主刻度应为 7 根", 7, majorRuns.size)
    }

    private fun assertRulerTickGrid(
        fileName: String,
        allRuns: List<IntRange>,
        expectedOriginPx: Float,
        expectedUsablePx: Float,
    ) {
        val expectedPitchPx = expectedUsablePx / 12f
        assertTrue("$fileName 刻度 pitch 应 ≥8dp：${expectedPitchPx / 2f}", expectedPitchPx / 2f >= 8f)
        val centers = allRuns.map { (it.first + it.last) / 2f }.sorted()
        centers.zipWithNext().forEachIndexed { index, (left, right) ->
            assertTrue("$fileName 第 ${index + 1} 段刻度间距 ${(right - left) / 2f}dp 应 ≥8dp", (right - left) / 2f >= 8f)
            assertEquals("$fileName 第 ${index + 1} 段刻度间距", expectedPitchPx, right - left, 1.2f)
        }
        centers.forEachIndexed { index, center ->
            val expectedCenter = expectedOriginPx + expectedPitchPx * index
            assertTrue(
                "$fileName 第 ${index + 1} 根刻度中心应在 25% 网格 $expectedCenter px，实测 $center px",
                abs(center - expectedCenter) <= 1.5f,
            )
        }
    }

    private fun assertNoLegacyTicks(
        probe: VolumeRulerProbe,
        cursorRange: IntRange,
        expectedOriginPx: Float,
        expectedUsablePx: Float,
    ) {
        // 5% 旧细刻度必须全部消失（跳过 25% 网格位置与游标遮挡区域）。
        (1..59).filter { stepIndex -> stepIndex % 5 != 0 }.forEach { stepIndex ->
            val expectedX = expectedOriginPx + expectedUsablePx * (stepIndex * 0.05f / 3f)
            val probeX = expectedX.roundToInt()
            val isCursorOccluded = probeX in cursorRange.first - 3..cursorRange.last + 3
            if (!isCursorOccluded) {
                (probeX - 1..probeX + 1).filter { x -> x in 0 until probe.image.width }.forEach { x ->
                    assertFalse(
                        "${probe.fileName} 旧 5% 刻度（第 $stepIndex 档）不应绘制（x=$x）",
                        probe.isInk(probe.image.rgb(x, probe.rowBothTicks), x),
                    )
                }
            }
        }
    }

    private fun assertRulerTickShapes(
        fileName: String,
        probe: VolumeRulerProbe,
        minorRuns: List<IntRange>,
        majorRuns: List<IntRange>,
    ) {
        minorRuns.map(probe::coreWidth).forEach { width ->
            assertTrue("$fileName 次刻度核心线宽 $width px 应为 2–3px（1dp 含抗锯齿）", width in 2..3)
        }
        majorRuns.map(probe::coreWidth).forEach { width ->
            assertTrue("$fileName 主刻度核心线宽 $width px 应为 4–5px（2dp 含抗锯齿）", width in 4..5)
        }
        val minorExtents = minorRuns.map(probe::tickExtent)
        minorExtents.forEach { extent ->
            assertTrue("$fileName 次刻度高度应为 20–22px", extent != null && extent.second - extent.first + 1 in 20..22)
        }
        val measuredMinors = minorExtents.filterNotNull()
        val minorBottom = measuredMinors.map { it.second }.average()
        val minorTop = measuredMinors.map { it.first }.average()
        val measuredMajors = majorRuns.map(probe::tickExtent).filterNotNull()
        assertEquals("$fileName 主刻度中 6 根可见（150% 与游标重合）", 6, measuredMajors.size)
        measuredMajors.forEach { extent ->
            assertTrue("$fileName 主刻度高度应为 38–40px", extent.second - extent.first + 1 in 38..40)
            assertTrue(
                "$fileName 主刻度底端应比次刻度长 16–17px（≈8dp）：${extent.second - minorBottom} px",
                extent.second - minorBottom in 15f..18f,
            )
            assertTrue(
                "$fileName 主刻度顶端应与次刻度基本齐平：${extent.first - minorTop}",
                abs(extent.first - minorTop) <= 1.5f,
            )
        }
    }

    private fun assertRulerCursorPosition(
        fileName: String,
        probe: VolumeRulerProbe,
        cursorRange: IntRange,
        expectedOriginPx: Float,
        expectedUsablePx: Float,
    ) {
        val expectedCursorPx = expectedOriginPx + expectedUsablePx * 0.5f
        val cursorCenterPx = (cursorRange.first + cursorRange.last) / 2f
        assertTrue(
            "$fileName 游标中心应在 ${expectedCursorPx / 2f}dp，实测 ${cursorCenterPx / 2f}dp",
            abs(cursorCenterPx - expectedCursorPx) <= 1.5f,
        )
        assertTrue("$fileName 游标核心宽应为 3–5px（2dp 含抗锯齿）", cursorRange.last - cursorRange.first + 1 in 3..5)
        val cursorCenterX = cursorRange.first + (cursorRange.last - cursorRange.first) / 2
        val cursorExtent = (probe.centerY - 50..probe.centerY + 50).count { y ->
            probe.isAccent(probe.image.rgb(cursorCenterX, y))
        }
        assertTrue("$fileName 游标高度应约 36dp：$cursorExtent px", cursorExtent in 68..78)
    }

    private fun assertRulerSelectionLeftEdge(
        fileName: String,
        probe: VolumeRulerProbe,
        expectedOriginPx: Float,
    ) {
        // 已选区间左缘 = 刻度原点 + 主刻度半宽（2dp 游标/刻度覆盖原点中心 86..89px）。
        val bandRow = probe.centerY
        var firstSelectionX = -1
        for (x in 0 until probe.image.width) {
            if (probe.image.near(probe.image.rgb(x, bandRow), probe.colors.selection, tolerance = 4)) {
                firstSelectionX = x
                break
            }
        }
        assertTrue("$fileName 未找到已选区间左缘", firstSelectionX >= 0)
        assertTrue(
            "$fileName 已选区间首个可见填充应在刻度原点 + 主刻度半宽 ${expectedOriginPx + 2f}px ±1px，实测 ${firstSelectionX}px",
            abs(firstSelectionX - (expectedOriginPx + 2f)) <= 1,
        )
        for (x in 0 until expectedOriginPx.toInt() - 2) {
            assertTrue(
                "$fileName 刻度原点左侧不应出现已选区间填充（x=$x）",
                !probe.image.near(probe.image.rgb(x, bandRow), probe.colors.selection, tolerance = 4),
            )
        }
    }

    private fun assertSliderCenterTick(theme: String, fileName: String) {
        val image = image(fileName)
        val palette = appDesignPalette(
            mode = if (theme == "light") AppThemeMode.LIGHT else AppThemeMode.DARK,
            accent = AppAccentId.AMBER,
        )
        val surface = palette.surface.toRgb()
        val tick = palette.textTertiary.toRgb()
        val accent = palette.accent.toRgb()
        // 组件舞台：标签列内容宽 360dp（720px），内部左右 20dp（40px）+ 滑杆 320dp（640px），
        // 上内边距 16dp（32px）+ 滑杆高 48dp（96px）→ 中心 (360px, 80px)；轨道高 4dp=8px 占 76..84px。
        val centerX = 360
        val centerY = 80
        fun rowBackground(y: Int): IntArray = if (y in centerY - 4..centerY + 4) accent else surface
        val tickRows = (centerY - 20..centerY + 20).filter { y ->
            val pixel = image.rgb(centerX, y)
            colorDistance(pixel, tick) < colorDistance(pixel, rowBackground(y))
        }
        assertTrue("$fileName 中心刻度线不应为空", tickRows.isNotEmpty())
        val startRow = tickRows.first()
        val endRow = tickRows.last()
        tickRows.zipWithNext().forEach { (upper, lower) ->
            assertEquals("$fileName 中心刻度线应连续（$upper→$lower）", 1, lower - upper)
        }
        val tickHeightPx = endRow - startRow + 1
        assertTrue("$fileName 中心刻度线高度应为 20–24px（10dp 含端帽），实测 $tickHeightPx", tickHeightPx in 20..24)
        assertTrue("$fileName 中心刻度线应居中于 $centerY，实测 ${(startRow + endRow) / 2f}", abs((startRow + endRow) / 2f - centerY) <= 1.5f)
        val probeRow = centerY - 6
        val tickColumns = (centerX - 6..centerX + 6).filter { x ->
            colorDistance(image.rgb(x, probeRow), tick) < colorDistance(image.rgb(x, probeRow), surface)
        }
        assertTrue("$fileName 中心刻度线不应为空", tickColumns.isNotEmpty())
        val tickWidthPx = tickColumns.last() - tickColumns.first() + 1
        assertTrue("$fileName 中心刻度线核心宽应为 2–3px（1dp 含抗锯齿），实测 $tickWidthPx", tickWidthPx in 2..3)
        assertTrue(
            "$fileName 中心刻度线应位于 $centerX ±1.5px，实测 ${(tickColumns.first() + tickColumns.last()) / 2f}",
            abs((tickColumns.first() + tickColumns.last()) / 2f - centerX) <= 1.5f,
        )
        listOf(-40, 40).forEach { offset ->
            val probeX = centerX + offset
            assertTrue(
                "$fileName 非中心列 x=$probeX 不应出现刻度线",
                image.near(image.rgb(probeX, probeRow), surface, tolerance = 4),
            )
        }
        val tickSample = image.rgb(centerX, startRow + 3)
        assertTrue(
            "$fileName 中心刻度线对 surface 对比度应 ≥3:1，实测 ${"%.2f".format(contrast(tickSample, surface))}",
            contrast(tickSample, surface) >= 3.0,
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

    private fun colorDistance(first: IntArray, second: IntArray): Int = abs(first[0] - second[0]) + abs(first[1] - second[1]) + abs(first[2] - second[2])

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
        assertTrue("缺少 Q20 验收截图 $fileName，请先运行 recordRoborazziDebug", file.isFile)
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
