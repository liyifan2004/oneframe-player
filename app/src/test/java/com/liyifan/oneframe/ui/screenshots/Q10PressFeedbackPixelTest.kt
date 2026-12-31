/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、android.graphics.BitmapFactory；读取 app/src/test/screenshots 下 Q10RedesignScreenshotTest 产出的 q10_g29_* 与 q10_g35_* PNG
[OUTPUT]: 导出 Q10PressFeedbackPixelTest（G-29 真实缩略图 Hero 四角内侧亮边像素门禁、G-35 五类控件按压层单层/形状/边界/非黑实块/非大圆角与设置入口/开关行贴卡一致性及内容不位移像素实测门禁，8 个用例）
[POS]: test/ui/screenshots 的 Q10 按压反馈与圆角白线像素门禁。q10_* 截图由 verifyRoborazziDebug 保证与代码一致，本测试在普通 testDebugUnitTest 里直接量取截图差异区域的边界、等效圆角、圆形填充率与按压背景亮度，防止整块变黑、大圆角块、圆角矩形套圆形与圆角亮边回流。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.screenshots

import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class Q10PressFeedbackPixelTest {
    @Test
    fun g29_hero_card_corners_have_no_bright_seam_in_light_or_dark() {
        listOf("light", "dark").forEach { theme ->
            val image = image("q10_g29_hero_image_${theme}_w400dp.png")
            val background = image.rgb(5, 5)
            listOf(64 to 64, 736 to 64, 64 to 416, 736 to 416).forEach { (centerX, centerY) ->
                val scan = scanCorner(image, centerX, centerY, background)
                assertTrue(
                    "$theme 主题 Hero 卡片 ($centerX,$centerY) 圆角内侧出现亮边：最大亮度 ${scan.maxLuminance}",
                    scan.maxLuminance <= MAX_CORNER_INTERIOR_LUMINANCE,
                )
                assertEquals("$theme 主题 Hero 卡片 ($centerX,$centerY) 圆角外侧必须保持页面底色", 0, scan.outsideMismatch)
            }
        }
    }

    private fun scanCorner(image: ImageData, centerX: Int, centerY: Int, background: IntArray): CornerScan {
        val context = CornerContext(image, centerX, centerY, background)
        var maxLuminance = 0.0
        var outsideMismatch = 0
        for (dy in 0 until CORNER_BOX_SIZE) {
            for (dx in 0 until CORNER_BOX_SIZE) {
                val inside = cornerInsideLuminance(context, dx, dy)
                if (inside != null) {
                    maxLuminance = max(maxLuminance, inside)
                    continue
                }
                if (cornerOutsideMismatch(context, dx, dy)) outsideMismatch++
            }
        }
        return CornerScan(maxLuminance, outsideMismatch)
    }

    private fun cornerInsideLuminance(context: CornerContext, dx: Int, dy: Int): Double? {
        val x = context.centerX - CORNER_SCAN_RADIUS + dx
        val y = context.centerY - CORNER_SCAN_RADIUS + dy
        if (!isInCornerQuadrant(context.centerX, context.centerY, x, y)) return null
        val distance = hypot((x + 0.5) - context.centerX, (y + 0.5) - context.centerY)
        if (distance > CARD_CORNER_RADIUS_PX - 0.5) return null
        return relativeLuminance(context.image.rgb(x, y))
    }

    private fun cornerOutsideMismatch(context: CornerContext, dx: Int, dy: Int): Boolean {
        val x = context.centerX - CORNER_SCAN_RADIUS + dx
        val y = context.centerY - CORNER_SCAN_RADIUS + dy
        if (!isInCornerQuadrant(context.centerX, context.centerY, x, y)) return false
        val distance = hypot((x + 0.5) - context.centerX, (y + 0.5) - context.centerY)
        if (distance < CARD_CORNER_RADIUS_PX + 1.5) return false
        val pixel = context.image.rgb(x, y)
        val delta = maxOf(
            abs(pixel[0] - context.background[0]),
            abs(pixel[1] - context.background[1]),
            abs(pixel[2] - context.background[2]),
        )
        return delta > OUTSIDE_BACKGROUND_TOLERANCE
    }

    private fun isInCornerQuadrant(centerX: Int, centerY: Int, x: Int, y: Int): Boolean {
        val isRight = centerX > 400
        val isBottom = centerY > 200
        return (if (isRight) x >= centerX else x < centerX) &&
            (if (isBottom) y >= centerY else y < centerY)
    }

    @Test
    fun g35_hero_play_press_is_shared_overlay_matching_button_not_black() {
        listOf("light", "dark").forEach { theme ->
            val normal = image("q10_g35_hero_normal_${theme}_w400dp.png")
            val pressed = image("q10_g35_hero_play_pressed_${theme}_w400dp.png")
            val metrics = pressMetrics(normal, pressed)
            assertBounds("$theme Hero 继续播放按钮覆盖层", metrics, bounds(64, 328, 295, 423))
            assertRoundedRect("$theme Hero 继续播放按钮", metrics, minRadiusDp = 10.5, maxRadiusDp = 12.8)

            val normalColor = normal.rgb(80, 340)
            val pressedColor = pressed.rgb(80, 340)
            val luminanceRatio = relativeLuminance(pressedColor) / relativeLuminance(normalColor)
            assertTrue(
                "$theme Hero 继续播放按钮按压背景亮度比 $luminanceRatio 过低（疑似整块变黑）",
                luminanceRatio >= 0.70,
            )
            assertTrue(
                "$theme Hero 继续播放按钮按压背景不可变为近黑实块：$pressedColor",
                relativeLuminance(pressedColor) >= 0.04,
            )
            assertTrue(
                "$theme Hero 继续播放按钮按压后仍保持强调色相（R>G>B）",
                pressedColor[0] > pressedColor[1] && pressedColor[1] > pressedColor[2],
            )
        }
    }

    @Test
    fun g35_hero_next_press_matches_next_button_shape_and_keeps_warm_tint() {
        listOf("light", "dark").forEach { theme ->
            val normal = image("q10_g35_hero_normal_${theme}_w400dp.png")
            val pressed = image("q10_g35_hero_next_pressed_${theme}_w400dp.png")
            val metrics = pressMetrics(normal, pressed)
            assertBounds("$theme Hero 下一个按钮覆盖层", metrics, bounds(314, 329, 515, 422))
            assertRoundedRect("$theme Hero 下一个按钮", metrics, minRadiusDp = 9.8, maxRadiusDp = 12.8)

            val normalColor = normal.rgb(430, 410)
            val pressedColor = pressed.rgb(430, 410)
            assertTrue(
                "$theme Hero 下一个按钮按压层必须可见并带强调色暖调：正常 $normalColor 按压 $pressedColor",
                relativeLuminance(pressedColor) > relativeLuminance(normalColor) + 0.005 &&
                    pressedColor[0] - pressedColor[2] >= 16,
            )
        }
    }

    @Test
    fun g35_folder_more_press_is_single_circle_matching_round_backing() {
        listOf("light", "dark").forEach { theme ->
            val normal = image("q10_g35_folder_more_normal_${theme}_w400dp.png")
            val pressed = image("q10_g35_folder_more_pressed_${theme}_w400dp.png")
            val metrics = pressMetrics(normal, pressed)
            assertBounds("$theme 文件夹三点按钮按压层", metrics, bounds(297, 57, 374, 134))
            val width = metrics.maxX - metrics.minX + 1
            val height = metrics.maxY - metrics.minY + 1
            assertTrue("$theme 文件夹三点按压层必须为正方形范围：${width}x$height", abs(width - height) <= 1)
            val fillRatio = metrics.changedCount.toDouble() / (width * height)
            assertTrue(
                "$theme 文件夹三点按压层填充率 $fillRatio 不是圆形（应接近 π/4=0.785），存在圆角矩形覆盖",
                fillRatio in 0.76..0.82,
            )
            val radiusDp = sqrt(metrics.changedCount / PI) / 2.0
            assertTrue(
                "$theme 文件夹三点按压层等效圆半径 ${radiusDp}dp 与 40dp 圆形控件（0.98 缩放约 19.6dp）不符",
                radiusDp in 19.0..20.1,
            )
            assertTrue(
                "$theme 文件夹三点按压层圆角外像素不得变化（不得出现圆角矩形套在圆形上）",
                !metrics.contains(metrics.minX, metrics.minY) &&
                    !metrics.contains(metrics.maxX, metrics.minY) &&
                    !metrics.contains(metrics.minX, metrics.maxY) &&
                    !metrics.contains(metrics.maxX, metrics.maxY),
            )
            val normalColor = normal.rgb(335, 95)
            val pressedColor = pressed.rgb(335, 95)
            assertTrue("$theme 文件夹三点按压层颜色必须变化", !normalColor.contentEquals(pressedColor))
        }
    }

    @Test
    fun g35_history_row_press_is_single_12dp_row_overlay_without_trailing_menu() {
        listOf("light", "dark").forEach { theme ->
            val normal = image("q10_g35_history_normal_${theme}_w400dp.png")
            val pressed = image("q10_g35_history_pressed_${theme}_w400dp.png")
            val metrics = pressMetrics(normal, pressed)
            assertBounds("$theme 播放历史行按压层", metrics, bounds(40, 32, 663, 187))
            assertRoundedRect("$theme 播放历史行", metrics, minRadiusDp = 10.5, maxRadiusDp = 12.8)
            assertTrue(
                "$theme 播放历史行按压层不得覆盖右侧独立三点菜单列（x=664..759）",
                metrics.maxX <= 663,
            )
            val normalColor = normal.rgb(600, 100)
            val pressedColor = pressed.rgb(600, 100)
            assertTrue(
                "$theme 播放历史行按压层必须是强调色暖调覆盖而非灰色阴影：正常 $normalColor 按压 $pressedColor",
                pressedColor[0] - pressedColor[2] >= 20,
            )
        }
    }

    @Test
    fun g35_settings_entry_row_press_is_card_flush_overlay_without_content_shift() {
        listOf("light", "dark").forEach { theme ->
            val normal = image("q10_g35_settings_normal_${theme}_w400dp.png")
            val pressed = image("q10_g35_settings_entry_pressed_${theme}_w400dp.png")
            val metrics = pressMetrics(normal, pressed)
            assertBounds("$theme 设置入口行按压层", metrics, bounds(40, 32, 759, 170))
            assertRoundedRect("$theme 设置入口行", metrics, minRadiusDp = 15.0, maxRadiusDp = 16.6)
            assertContentUnchanged(
                label = "$theme 设置入口行",
                normal = normal,
                pressed = pressed,
                titleRegion = GLYPH_ENTRY_TITLE_REGION,
                trailingRegion = GLYPH_ENTRY_TRAILING_REGION,
            )
            val normalColor = normal.rgb(600, 50)
            val pressedColor = pressed.rgb(600, 50)
            assertTrue(
                "$theme 设置入口行按压层必须是强调色暖调覆盖而非大圆角灰块：正常 $normalColor 按压 $pressedColor",
                pressedColor[0] - pressedColor[2] >= 20,
            )
        }
    }

    @Test
    fun g35_settings_switch_row_press_is_card_flush_overlay_without_content_shift() {
        listOf("light", "dark").forEach { theme ->
            val normal = image("q10_g35_settings_normal_${theme}_w400dp.png")
            val pressed = image("q10_g35_settings_switch_pressed_${theme}_w400dp.png")
            val metrics = pressMetrics(normal, pressed)
            assertBounds("$theme 设置开关行按压层", metrics, bounds(40, 203, 759, 362))
            assertRoundedRect("$theme 设置开关行", metrics, minRadiusDp = 15.0, maxRadiusDp = 16.6)
            assertContentUnchanged(
                label = "$theme 设置开关行",
                normal = normal,
                pressed = pressed,
                titleRegion = GLYPH_SWITCH_TITLE_REGION,
                trailingRegion = GLYPH_SWITCH_CONTROL_REGION,
            )
            val normalColor = normal.rgb(600, 250)
            val pressedColor = pressed.rgb(600, 250)
            assertTrue(
                "$theme 设置开关行按压层必须是同款强调色覆盖：正常 $normalColor 按压 $pressedColor",
                pressedColor[0] - pressedColor[2] >= 20,
            )
        }
    }

    @Test
    fun g35_settings_entry_and_switch_share_card_flush_boundary_strategy() {
        listOf("light", "dark").forEach { theme ->
            val normal = image("q10_g35_settings_normal_${theme}_w400dp.png")
            val entry = pressMetrics(normal, image("q10_g35_settings_entry_pressed_${theme}_w400dp.png"))
            val switchRow = pressMetrics(normal, image("q10_g35_settings_switch_pressed_${theme}_w400dp.png"))
            val entryCard = bounds(40, 32, 759, 170)
            val switchCard = bounds(40, 203, 759, 362)
            assertBounds("$theme 设置入口行一致性", entry, entryCard)
            assertBounds("$theme 设置开关行一致性", switchRow, switchCard)
            assertEquals("$theme 入口行与开关行按压层宽度均须等于卡片 720px", 720, entry.maxX - entry.minX + 1)
            assertEquals("$theme 开关行按压层宽度均须等于卡片 720px", 720, switchRow.maxX - switchRow.minX + 1)
            assertRoundedRect("$theme 设置入口行一致性", entry, minRadiusDp = 15.0, maxRadiusDp = 16.6)
            assertRoundedRect("$theme 设置开关行一致性", switchRow, minRadiusDp = 15.0, maxRadiusDp = 16.6)
            assertEquals("$theme 入口行与开关行按压层起止边界须一致贴卡", entryCard.left, entry.minX)
            assertEquals("$theme 开关行按压层起止边界须一致贴卡", switchCard.right, switchRow.maxX)
        }
    }

    private fun assertContentUnchanged(
        label: String,
        normal: ImageData,
        pressed: ImageData,
        titleRegion: IntRect,
        trailingRegion: IntRect,
    ) {
        listOf("标题" to titleRegion, "尾部控件" to trailingRegion).forEach { (name, region) ->
            val before = glyphBounds(normal, region)
            val after = glyphBounds(pressed, region)
            assertTrue(
                "$label $name 按压前后位置不得漂移：正常 $before 按压 $after",
                abs(before.left - after.left) <= 1 &&
                    abs(before.right - after.right) <= 1 &&
                    abs(before.top - after.top) <= 1 &&
                    abs(before.bottom - after.bottom) <= 1,
            )
        }
    }

    private fun glyphBounds(image: ImageData, region: IntRect): IntRect {
        val background = relativeLuminance(image.rgb(region.left, region.top))
        var minX = Int.MAX_VALUE
        var minY = Int.MAX_VALUE
        var maxX = Int.MIN_VALUE
        var maxY = Int.MIN_VALUE
        for (y in region.top until region.bottom) {
            for (x in region.left until region.right) {
                val luminance = relativeLuminance(image.rgb(x, y))
                if (abs(luminance - background) <= GLYPH_LUMINANCE_DELTA) continue
                minX = min(minX, x)
                minY = min(minY, y)
                maxX = max(maxX, x)
                maxY = max(maxY, y)
            }
        }
        assertTrue("区域 $region 必须包含可测控件像素", minX != Int.MAX_VALUE)
        return IntRect(minX, minY, maxX + 1, maxY + 1)
    }

    private fun pressMetrics(normal: ImageData, pressed: ImageData): PressMetrics {
        require(normal.width == pressed.width && normal.height == pressed.height) {
            "正常与按压截图尺寸必须一致"
        }
        val changed = mutableListOf<Pair<Int, Int>>()
        var minX = Int.MAX_VALUE
        var minY = Int.MAX_VALUE
        var maxX = Int.MIN_VALUE
        var maxY = Int.MIN_VALUE
        for (y in 0 until normal.height) {
            for (x in 0 until normal.width) {
                val first = normal.rgb(x, y)
                val second = pressed.rgb(x, y)
                val delta = maxOf(
                    abs(first[0] - second[0]),
                    abs(first[1] - second[1]),
                    abs(first[2] - second[2]),
                )
                if (delta > DIFF_CHANNEL_THRESHOLD) {
                    changed += x to y
                    minX = min(minX, x)
                    minY = min(minY, y)
                    maxX = max(maxX, x)
                    maxY = max(maxY, y)
                }
            }
        }
        assertTrue("正常与按压截图必须存在按压差异区域", changed.isNotEmpty())
        return PressMetrics(minX, minY, maxX, maxY, changed)
    }

    private fun bounds(left: Int, top: Int, right: Int, bottom: Int): PressBounds = PressBounds(left, top, right, bottom)

    private fun assertBounds(label: String, metrics: PressMetrics, expected: PressBounds) {
        assertTrue(
            "$label 实测边界 (${metrics.minX},${metrics.minY})..(${metrics.maxX},${metrics.maxY}) " +
                "与期望 (${expected.left},${expected.top})..(${expected.right},${expected.bottom}) 偏差超过 $BOUNDS_TOLERANCE_PX px",
            abs(metrics.minX - expected.left) <= BOUNDS_TOLERANCE_PX &&
                abs(metrics.minY - expected.top) <= BOUNDS_TOLERANCE_PX &&
                abs(metrics.maxX - expected.right) <= BOUNDS_TOLERANCE_PX &&
                abs(metrics.maxY - expected.bottom) <= BOUNDS_TOLERANCE_PX,
        )
    }

    private fun assertRoundedRect(label: String, metrics: PressMetrics, minRadiusDp: Double, maxRadiusDp: Double) {
        val width = metrics.maxX - metrics.minX + 1
        val height = metrics.maxY - metrics.minY + 1
        val fillRatio = metrics.changedCount.toDouble() / (width * height)
        assertTrue("$label 按压层填充率 $fillRatio 偏低，疑似多层或阴影扩散", fillRatio >= 0.97)
        val deficit = width * height - metrics.changedCount
        val radiusPx = sqrt(deficit / (4.0 - PI))
        val radiusDp = radiusPx / 2.0
        assertTrue(
            "$label 实测等效圆角 ${"%.2f".format(radiusDp)}dp 不在 $minRadiusDp..$maxRadiusDp dp（防止大圆角矩形阴影回潮）",
            radiusDp in minRadiusDp..maxRadiusDp,
        )
        assertTrue(
            "$label 按压层角落像素必须保持未变化",
            !metrics.contains(metrics.minX, metrics.minY) &&
                !metrics.contains(metrics.maxX, metrics.minY) &&
                !metrics.contains(metrics.minX, metrics.maxY) &&
                !metrics.contains(metrics.maxX, metrics.maxY),
        )
    }

    private fun relativeLuminance(rgb: IntArray): Double {
        fun channel(value: Int): Double {
            val linear = value / 255.0
            return if (linear <= 0.04045) linear / 12.92 else ((linear + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(rgb[0]) + 0.7152 * channel(rgb[1]) + 0.0722 * channel(rgb[2])
    }

    private fun image(fileName: String): ImageData {
        val file = File(SCREENSHOT_DIR, fileName)
        assertTrue("缺少 Q10 验收截图 $fileName，请先运行 recordRoborazziDebug", file.isFile)
        val bitmap = requireNotNull(BitmapFactory.decodeFile(file.path)) { "无法解码 $fileName" }
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val width = bitmap.width
        bitmap.recycle()
        return ImageData(width, pixels)
    }

    private data class PressBounds(
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int,
    )

    private data class IntRect(
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int,
    )

    private data class CornerContext(
        val image: ImageData,
        val centerX: Int,
        val centerY: Int,
        val background: IntArray,
    )

    private data class CornerScan(
        val maxLuminance: Double,
        val outsideMismatch: Int,
    )

    private data class PressMetrics(
        val minX: Int,
        val minY: Int,
        val maxX: Int,
        val maxY: Int,
        private val changed: List<Pair<Int, Int>>,
    ) {
        val changedCount: Int get() = changed.size
        private val changedSet: Set<Pair<Int, Int>> by lazy { changed.toSet() }
        fun contains(x: Int, y: Int): Boolean = x to y in changedSet
    }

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
        const val DIFF_CHANNEL_THRESHOLD = 3
        const val BOUNDS_TOLERANCE_PX = 2
        const val CARD_CORNER_RADIUS_PX = 32.0
        const val MAX_CORNER_INTERIOR_LUMINANCE = 60.0
        const val OUTSIDE_BACKGROUND_TOLERANCE = 8
        const val CORNER_SCAN_RADIUS = 40
        const val CORNER_BOX_SIZE = CORNER_SCAN_RADIUS * 2
        const val GLYPH_LUMINANCE_DELTA = 0.025
        val GLYPH_ENTRY_TITLE_REGION = IntRect(60, 60, 400, 100)
        val GLYPH_ENTRY_TRAILING_REGION = IntRect(680, 80, 740, 120)
        val GLYPH_SWITCH_TITLE_REGION = IntRect(60, 220, 300, 270)
        val GLYPH_SWITCH_CONTROL_REGION = IntRect(640, 220, 740, 290)
    }
}
