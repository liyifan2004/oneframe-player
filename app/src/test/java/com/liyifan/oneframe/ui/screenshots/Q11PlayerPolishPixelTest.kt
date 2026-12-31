/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、android.graphics.BitmapFactory、ui.theme.MediaOverlayTokens（TopBarScrimStops、BottomBarScrimStops）；读取 app/src/test/screenshots 下 Q11RedesignScreenshotTest 产出的 q11_* PNG
[OUTPUT]: 导出 Q11PlayerPolishPixelTest（G-30 撤销入口出现/消失差异区域与常驻进度条/展开底栏相对边界门禁、G-31 收起逐帧顶部上移与底部下移反向对称及隐藏帧纯底色门禁、G-32 顶部/底部遮罩近线性渐变逐像素对照与标题/按钮周围无阴影像素门禁、G-33 横屏顶部单行亮像素带与返回/标题路径/按钮区不重叠门禁，5 个用例）
[POS]: test/ui/screenshots 的 Q11 播放器打磨像素门禁。q11_* 截图由 verifyRoborazziDebug 保证与代码一致，本测试在普通 testDebugUnitTest 里直接量取渐变曲线、差异边界、亮像素带与位移量，防止撤销入口遮挡常驻控件、顶部收起原地消失、控制元素重新叠加阴影或横屏顶部回退两行。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.screenshots

import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class Q11PlayerPolishPixelTest {
    @Test
    fun g30_seek_undo_stays_above_persistent_progress_and_bottom_chrome() {
        listOf("light", "dark").forEach { theme ->
            val collapsedVisible = image("q11_g30_undo_collapsed_visible_${theme}_w400dp.png")
            val collapsedDismissed = image("q11_g30_undo_collapsed_dismissed_${theme}_w400dp.png")
            val collapsedBounds = diffBounds(collapsedVisible, collapsedDismissed)
            assertTrue("$theme 收起态撤销入口必须有可见像素：$collapsedBounds", collapsedBounds.count > 6000)
            assertEquals(
                "$theme 收起态撤销入口右缘对齐 16dp 内容盒右缘（768px）",
                768.0,
                (collapsedBounds.right + 1).toDouble(),
                4.0,
            )
            assertTrue(
                "$theme 收起态撤销入口底边 ${collapsedBounds.bottom} 必须高于常驻细进度条 y=1596",
                collapsedBounds.bottom <= COLLAPSED_PROGRESS_TOP_PX - 16,
            )
            assertTrue(
                "$theme 收起态撤销入口位于底栏右上方：$collapsedBounds",
                collapsedBounds.left >= 500 && collapsedBounds.top >= 1400,
            )
            assertChannelDiff(
                collapsedDismissed.rgb(collapsedBounds.centerX, collapsedBounds.centerY),
                BACKGROUND,
                1,
                "$theme 撤销入口消失后原位置恢复画面底色",
            )

            val expandedVisible = image("q11_g30_undo_expanded_visible_${theme}_w400dp.png")
            val expandedDismissed = image("q11_g30_undo_expanded_dismissed_${theme}_w400dp.png")
            val expandedBounds = diffBounds(expandedVisible, expandedDismissed)
            assertTrue("$theme 展开态撤销入口必须有可见像素：$expandedBounds", expandedBounds.count > 6000)
            assertEquals(
                "$theme 展开态撤销入口右缘对齐内容盒右缘（768px）",
                768.0,
                (expandedBounds.right + 1).toDouble(),
                4.0,
            )
            assertTrue(
                "$theme 展开态撤销入口底边 ${expandedBounds.bottom} 必须高于竖屏传输组上沿 $EXPANDED_TRANSPORT_TOP_PX 并保留间隙",
                expandedBounds.bottom <= EXPANDED_TRANSPORT_TOP_PX - 16,
            )
            assertTrue(
                "$theme 展开态撤销入口不得覆盖进度条槽位（y=1392 起）：$expandedBounds",
                expandedBounds.bottom <= EXPANDED_PROGRESS_TOP_PX,
            )
            val collapsedTopOffset = collapsedBounds.bottom - EXPANDED_TRANSPORT_TOP_PX
            val expandedTopOffset = expandedBounds.bottom - EXPANDED_TRANSPORT_TOP_PX
            assertTrue(
                "$theme 展开底栏时撤销入口随底栏上抬：collapsedBottom=${collapsedBounds.bottom} expandedBottom=${expandedBounds.bottom}",
                expandedTopOffset < collapsedTopOffset && expandedBounds.bottom < collapsedBounds.bottom - 300,
            )
        }
    }

    @Test
    fun g31_collapse_top_slides_up_and_bottom_slides_down() {
        listOf("light", "dark").forEach { theme ->
            val rest = image("q11_g31_collapse_frame0_rest_${theme}_w400dp.png")
            val start = image("q11_g31_collapse_frame1_start_${theme}_w400dp.png")
            val t032 = image("q11_g31_collapse_frame2_t032_${theme}_w400dp.png")
            val t064 = image("q11_g31_collapse_frame3_t064_${theme}_w400dp.png")
            val hidden = image("q11_g31_collapse_frame5_hidden_${theme}_w400dp.png")
            val restText = requireNotNull(brightBounds(rest, TITLE_REGION_X_RANGE, TOP_REGION_Y_RANGE, BRIGHT_MIN_CHANNEL)) {
                "$theme 静止帧顶部标题路径必须可见"
            }
            val startText = requireNotNull(brightBounds(start, TITLE_REGION_X_RANGE, TOP_REGION_Y_RANGE, BRIGHT_MIN_CHANNEL)) {
                "$theme 起始帧顶部标题路径仍可见"
            }
            val t032Text = requireNotNull(brightBounds(t032, TITLE_REGION_X_RANGE, TOP_REGION_Y_RANGE, BRIGHT_MIN_CHANNEL)) {
                "$theme t=32ms 顶部标题路径仍可见"
            }
            val t064Text = requireNotNull(brightBounds(t064, TITLE_REGION_X_RANGE, TOP_REGION_Y_RANGE, BRIGHT_MIN_CHANNEL)) {
                "$theme t=64ms 顶部标题路径仍可见"
            }
            assertEquals(
                "$theme 起始帧顶部尚未位移",
                restText.top.toDouble(),
                startText.top.toDouble(),
                1.0,
            )
            assertTrue(
                "$theme t=32ms 顶部标题路径必须向上位移 ≥20px：rest=${restText.top} t032=${t032Text.top}",
                restText.top - t032Text.top >= 20,
            )
            assertTrue(
                "$theme t=64ms 顶部继续上移出屏：restTop=${restText.top} t064Bottom=${t064Text.bottom}",
                t064Text.bottom <= restText.top - 20,
            )

            val restLock = requireNotNull(brightBounds(rest, LOCK_REGION_X_RANGE, LOCK_REGION_Y_RANGE, BRIGHT_MIN_CHANNEL)) {
                "$theme 静止帧底栏锁定图标必须可见"
            }
            val t032Lock = requireNotNull(brightBounds(t032, LOCK_REGION_X_RANGE, LOCK_REGION_Y_RANGE, BRIGHT_MIN_CHANNEL)) {
                "$theme t=32ms 底栏锁定图标仍可见"
            }
            val t064Lock = requireNotNull(brightBounds(t064, LOCK_REGION_X_RANGE, LOCK_REGION_Y_RANGE, BRIGHT_MIN_CHANNEL)) {
                "$theme t=64ms 底栏锁定图标仍可见"
            }
            assertTrue(
                "$theme t=32ms 底部元素必须向下位移：rest=${restLock.centerY} t032=${t032Lock.centerY}",
                t032Lock.centerY > restLock.centerY + 2,
            )
            assertTrue(
                "$theme t=64ms 底部元素继续向下位移 ≥20px：rest=${restLock.centerY} t064=${t064Lock.centerY}",
                t064Lock.centerY - restLock.centerY >= 20,
            )

            assertTrue(
                "$theme 同一 t=32ms 帧顶部上移与底部下移同时发生（restTitle=${restText.top}, t032Title=${t032Text.top}, restLock=${restLock.centerY}, t032Lock=${t032Lock.centerY}）",
                t032Text.top < restText.top && t032Lock.centerY > restLock.centerY,
            )
            assertSolidBackground(hidden, "$theme 收起完成后的隐藏帧必须只剩画面底色")
        }
    }

    @Test
    fun g32_top_mask_is_near_linear_gradient_and_title_has_no_shadow_halo() {
        val stops = MediaOverlayTokens.TopBarScrimStops
        listOf("light", "dark").forEach { theme ->
            val mask = image("q11_g32_top_mask_${theme}_w400dp.png")
            val noTitle = image("q11_g32_top_no_title_${theme}_w400dp.png")
            assertSolidRows(mask, TOP_MASK_PX until TOP_MASK_PX + 24, "$theme 顶部遮罩下方不得有额外压暗")
            assertTopMaskGradient(mask, stops, theme)
            assertTopMaskMargins(mask, stops, theme)
            assertNoTitleHalo(mask, noTitle, theme)
        }
    }

    private fun assertTopMaskGradient(mask: ImageData, stops: List<Pair<Float, Float>>, theme: String) {
        var previousRed = -1
        for (y in 0 until TOP_MASK_PX) {
            val expected = scrimComposite(BACKGROUND, alphaAt(stops, (y + 0.5f) / TOP_MASK_PX.toFloat()))
            listOf(6, mask.width - 7).forEach { x ->
                assertChannelDiff(mask.rgb(x, y), expected, 3, "$theme 顶部渐变 x=$x y=$y 偏离线性渐变色标")
            }
            val red = mask.rgb(6, y)[0]
            assertTrue("$theme 顶部渐变向下必须单调变亮：y=$y red=$red prev=$previousRed", red >= previousRed - 1)
            if (previousRed >= 0) {
                assertTrue(
                    "$theme 顶部渐变不得出现生硬阴影边：y=$y delta=${red - previousRed}",
                    abs(red - previousRed) <= 2,
                )
            }
            previousRed = red
            assertChannelDiff(
                mask.rgb(6, y),
                mask.rgb(mask.width - 7, y),
                2,
                "$theme 顶部渐变 $y 行左右必须一致（无横向阴影形状）",
            )
        }
    }

    private fun assertTopMaskMargins(mask: ImageData, stops: List<Pair<Float, Float>>, theme: String) {
        listOf(
            16 to 48,
            136 to 48,
            540 to 48,
            775 to 48,
            400 to 10,
            400 to 250,
        ).forEach { (x, y) ->
            val expected = scrimComposite(
                BACKGROUND,
                if (y < TOP_MASK_PX) alphaAt(stops, (y + 0.5f) / TOP_MASK_PX.toFloat()) else 0f,
            )
            assertChannelDiff(mask.rgb(x, y), expected, 4, "$theme 顶部按钮/标题周围 ($x,$y) 不得叠加多余阴影")
        }
    }

    private fun assertNoTitleHalo(mask: ImageData, noTitle: ImageData, theme: String) {
        val diff = diffMask(mask, noTitle, HALO_DIFF_THRESHOLD)
        assertTrue("$theme 顶部标题路径文字必须产生差异像素：${diff.size}", diff.size > 3000)
        val bounds = boundsOf(diff)
        assertTrue(
            "$theme 顶部标题路径差异区域必须限定在标题块预算内：$bounds",
            bounds.left >= 24 && bounds.right <= 600 && bounds.top >= 96 && bounds.bottom <= 250,
        )
        val ring = ringPixels(diff, minDistance = 2, maxDistance = 4)
        assertTrue("$theme 标题路径外围检测环像素数量不足：${ring.size}", ring.size > 1000)
        ring.forEach { (x, y) ->
            assertChannelDiff(mask.rgb(x, y), noTitle.rgb(x, y), 2, "$theme 标题/路径周围 ($x,$y) 出现阴影像素")
        }
    }

    @Test
    fun g32_bottom_mask_is_near_linear_gradient_and_buttons_have_no_shadow_halo() {
        val stops = MediaOverlayTokens.BottomBarScrimStops
        listOf("light", "dark").forEach { theme ->
            val mask = image("q11_g32_bottom_mask_${theme}_w400dp.png")
            assertSolidRows(mask, BOTTOM_MASK_TOP_PX - 40 until BOTTOM_MASK_TOP_PX, "$theme 底部遮罩上方不得有额外压暗")
            assertBottomMaskGradient(mask, stops, theme)
            assertBottomMaskMargins(mask, stops, theme)
        }
    }

    private fun assertBottomMaskGradient(mask: ImageData, stops: List<Pair<Float, Float>>, theme: String) {
        var previousRed = 256
        for (y in BOTTOM_MASK_TOP_PX until mask.height) {
            val fraction = (y + 0.5f - BOTTOM_MASK_TOP_PX) / (mask.height - BOTTOM_MASK_TOP_PX).toFloat()
            val expected = scrimComposite(BACKGROUND, alphaAt(stops, fraction))
            listOf(6, mask.width - 7).forEach { x ->
                assertChannelDiff(mask.rgb(x, y), expected, 3, "$theme 底部渐变 x=$x y=$y 偏离线性渐变色标")
            }
            val red = mask.rgb(6, y)[0]
            assertTrue("$theme 底部渐变向下必须单调变暗：y=$y red=$red prev=$previousRed", red <= previousRed + 1)
            if (previousRed <= 255) {
                assertTrue(
                    "$theme 底部渐变不得出现生硬阴影边：y=$y delta=${previousRed - red}",
                    abs(previousRed - red) <= 2,
                )
            }
            previousRed = red
            assertChannelDiff(
                mask.rgb(6, y),
                mask.rgb(mask.width - 7, y),
                2,
                "$theme 底部渐变 $y 行左右必须一致（无横向阴影形状）",
            )
        }
    }

    private fun assertBottomMaskMargins(mask: ImageData, stops: List<Pair<Float, Float>>, theme: String) {
        bottomButtonMarginPoints().forEach { (x, y) ->
            val fraction = (y + 0.5f - BOTTOM_MASK_TOP_PX) / (mask.height - BOTTOM_MASK_TOP_PX).toFloat()
            val expected = scrimComposite(BACKGROUND, alphaAt(stops, fraction))
            assertChannelDiff(mask.rgb(x, y), expected, 4, "$theme 底部按钮周围 ($x,$y) 出现阴影像素")
        }
    }

    @Test
    fun g33_landscape_top_renders_single_row_for_regular_and_long_titles() {
        listOf("light", "dark").forEach { theme ->
            listOf("row", "long").forEach { variant ->
                assertLandscapeTopShot(theme, variant)
            }
        }
    }

    private fun assertLandscapeTopShot(theme: String, variant: String) {
        val shot = image("q11_g33_landscape_top_${variant}_${theme}_w800dp.png")
        assertEquals(1600, shot.width)
        assertEquals(800, shot.height)
        val brightRows = brightRowSet(shot)
        assertTrue("$theme/$variant 横屏顶部必须有亮色文字与图标", brightRows.isNotEmpty())
        val minY = brightRows.min()
        val maxY = brightRows.max()
        assertTrue(
            "$theme/$variant 横屏呼出态顶部只能有一行：亮像素带 $minY..$maxY 高度 ${maxY - minY + 1}px",
            maxY - minY + 1 <= 96,
        )
        assertTrue(
            "$theme/$variant 横屏顶部第二行区域（100..287px）不得出现文字或按钮：maxY=$maxY",
            maxY <= 96 && brightRows.none { it in 100..287 },
        )
        val back = requireNotNull(brightBounds(shot, 40 until 130, 0 until TOP_MASK_PX, BRIGHT_MIN_CHANNEL)) {
            "$theme/$variant 返回按钮必须可见"
        }
        val middle = requireNotNull(brightBounds(shot, 140 until 1360, 0 until TOP_MASK_PX, BRIGHT_MIN_CHANNEL)) {
            "$theme/$variant 标题路径必须可见"
        }
        val actions = requireNotNull(brightBounds(shot, 1390 until shot.width, 0 until TOP_MASK_PX, BRIGHT_MIN_CHANNEL)) {
            "$theme/$variant 右侧按钮组必须可见"
        }
        assertTrue("$theme/$variant 返回在左、标题路径紧跟且不重叠：back=$back middle=$middle", middle.left >= back.right + 8)
        assertTrue("$theme/$variant 标题路径与右侧按钮组不重叠：middle=$middle actions=$actions", middle.right <= actions.left - 8)
        assertTrue("$theme/$variant 返回按钮位于内容盒左缘：back=$back", back.left in 50..70)
        assertTrue("$theme/$variant 右侧按钮组靠右并落在内容盒右缘：actions=$actions", actions.right in 1520..1550)
    }

    private fun brightRowSet(shot: ImageData): Set<Int> = buildSet {
        for (y in 0 until TOP_MASK_PX) {
            if ((0 until shot.width).any { x -> minChannel(shot.rgb(x, y)) >= BRIGHT_MIN_CHANNEL }) add(y)
        }
    }

    private fun bottomButtonMarginPoints(): List<Pair<Int, Int>> = buildList {
        val rowTop = 1504
        val slotPitch = 104
        repeat(5) { index ->
            val slotLeft = 256 + index * slotPitch
            val centerX = slotLeft + 48
            val centerY = rowTop + 48
            listOf(
                -34 to 0,
                34 to 0,
                0 to -34,
                0 to 34,
                -30 to -30,
                30 to 30,
                -38 to 0,
                38 to 0,
            ).forEach { (dx, dy) -> add(centerX + dx to centerY + dy) }
        }
        repeat(4) { index ->
            add(256 + index * slotPitch + 96 + 4 to rowTop + 48)
        }
        listOf(100, 300, 400, 500, 700, 775).forEach { x -> add(x to 1496) }
        listOf(1510, 1550, 1590).forEach { y ->
            add(246 to y)
            add(100 to y)
        }
    }

    private fun image(fileName: String): ImageData {
        val file = File(SCREENSHOT_DIR, fileName)
        assertTrue("缺少 Q11 验收截图 $fileName，请先运行 recordRoborazziDebug", file.isFile)
        val bitmap = requireNotNull(BitmapFactory.decodeFile(file.path)) { "无法解码 $fileName" }
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val width = bitmap.width
        bitmap.recycle()
        return ImageData(width, pixels)
    }

    private fun diffBounds(first: ImageData, second: ImageData): Bounds {
        var left = Int.MAX_VALUE
        var top = Int.MAX_VALUE
        var right = -1
        var bottom = -1
        var count = 0
        for (y in 0 until first.height) {
            for (x in 0 until first.width) {
                if (channelDiff(first.rgb(x, y), second.rgb(x, y)) > DIFF_CHANNEL_THRESHOLD) {
                    count++
                    left = min(left, x)
                    top = min(top, y)
                    right = max(right, x)
                    bottom = max(bottom, y)
                }
            }
        }
        assertTrue("两帧之间没有差异像素", count > 0)
        return Bounds(left, top, right, bottom, count)
    }

    private fun diffMask(first: ImageData, second: ImageData, threshold: Int): Set<Pair<Int, Int>> = buildSet {
        for (y in 0 until first.height) {
            for (x in 0 until first.width) {
                if (channelDiff(first.rgb(x, y), second.rgb(x, y)) > threshold) add(x to y)
            }
        }
    }

    private fun ringPixels(
        mask: Set<Pair<Int, Int>>,
        minDistance: Int,
        maxDistance: Int,
    ): List<Pair<Int, Int>> {
        val bounds = boundsOf(mask)
        val ring = mutableListOf<Pair<Int, Int>>()
        val yStart = max(0, bounds.top - maxDistance)
        val yEnd = min(IMAGE_HEIGHT - 1, bounds.bottom + maxDistance)
        for (y in yStart..yEnd) {
            ring += ringRow(mask, y, bounds, minDistance, maxDistance)
        }
        return ring
    }

    private fun ringRow(
        mask: Set<Pair<Int, Int>>,
        y: Int,
        bounds: Bounds,
        minDistance: Int,
        maxDistance: Int,
    ): List<Pair<Int, Int>> = buildList {
        val xStart = max(0, bounds.left - maxDistance)
        val xEnd = min(IMAGE_WIDTH - 1, bounds.right + maxDistance)
        for (x in xStart..xEnd) {
            if ((x to y) in mask) continue
            val nearest = nearestMaskDistance(x, y, mask, maxDistance)
            if (nearest in minDistance..maxDistance) add(x to y)
        }
    }

    private fun nearestMaskDistance(
        x: Int,
        y: Int,
        mask: Set<Pair<Int, Int>>,
        maxDistance: Int,
    ): Int {
        var nearest = Int.MAX_VALUE
        for (dy in -maxDistance..maxDistance) {
            for (dx in -maxDistance..maxDistance) {
                if ((x + dx to y + dy) in mask) nearest = min(nearest, max(abs(dx), abs(dy)))
            }
        }
        return nearest
    }

    private fun boundsOf(pixels: Set<Pair<Int, Int>>): Bounds {
        var left = Int.MAX_VALUE
        var top = Int.MAX_VALUE
        var right = -1
        var bottom = -1
        pixels.forEach { (x, y) ->
            left = min(left, x)
            top = min(top, y)
            right = max(right, x)
            bottom = max(bottom, y)
        }
        return Bounds(left, top, right, bottom, pixels.size)
    }

    private fun brightBounds(
        image: ImageData,
        xRange: IntRange,
        yRange: IntRange,
        threshold: Int,
    ): Bounds? {
        var left = Int.MAX_VALUE
        var top = Int.MAX_VALUE
        var right = -1
        var bottom = -1
        var count = 0
        yRange.forEach { y ->
            if (y !in 0 until image.height) return@forEach
            xRange.forEach { x ->
                if (x !in 0 until image.width) return@forEach
                if (minChannel(image.rgb(x, y)) >= threshold) {
                    count++
                    left = min(left, x)
                    top = min(top, y)
                    right = max(right, x)
                    bottom = max(bottom, y)
                }
            }
        }
        if (count == 0) return null
        return Bounds(left, top, right, bottom, count)
    }

    private fun assertSolidRows(image: ImageData, rows: IntRange, message: String) {
        rows.forEach { y ->
            if (y !in 0 until image.height) return@forEach
            listOf(6, 400, image.width - 7).forEach { x ->
                assertChannelDiff(image.rgb(x, y), BACKGROUND, 1, "$message（$x,$y）")
            }
        }
    }

    private fun assertSolidBackground(image: ImageData, message: String) {
        for (y in 0 until image.height) {
            for (x in 0 until image.width) {
                if (channelDiff(image.rgb(x, y), BACKGROUND) > 0) {
                    throw AssertionError("$message：($x,$y) 像素 ${image.rgb(x, y).contentToString()} 偏离底色")
                }
            }
        }
    }

    private fun assertChannelDiff(actual: IntArray, expected: IntArray, tolerance: Int, message: String) {
        val difference = channelDiff(actual, expected)
        assertTrue("$message：actual=${actual.contentToString()} expected=${expected.contentToString()} diff=$difference", difference <= tolerance)
    }

    private fun channelDiff(first: IntArray, second: IntArray): Int = maxOf(
        abs(first[0] - second[0]),
        abs(first[1] - second[1]),
        abs(first[2] - second[2]),
    )

    private fun minChannel(rgb: IntArray): Int = min(rgb[0], min(rgb[1], rgb[2]))

    private fun alphaAt(stops: List<Pair<Float, Float>>, fraction: Float): Float {
        if (fraction <= stops.first().first) return stops.first().second
        for (index in 1 until stops.size) {
            val (start, startAlpha) = stops[index - 1]
            val (end, endAlpha) = stops[index]
            if (fraction <= end) {
                val progress = if (end == start) 1f else (fraction - start) / (end - start)
                return startAlpha + (endAlpha - startAlpha) * progress
            }
        }
        return stops.last().second
    }

    private fun scrimComposite(background: IntArray, alpha: Float): IntArray = IntArray(3) { channel ->
        (background[channel] * (1f - alpha)).roundToInt()
    }

    private data class Bounds(
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int,
        val count: Int,
    ) {
        val centerX: Int get() = (left + right) / 2
        val centerY: Int get() = (top + bottom) / 2
    }

    private class ImageData(val width: Int, private val pixels: IntArray) {
        val height: Int = pixels.size / width

        fun rgb(x: Int, y: Int): IntArray {
            val pixel = pixels[y * width + x]
            return intArrayOf((pixel shr 16) and 0xFF, (pixel shr 8) and 0xFF, pixel and 0xFF)
        }
    }

    private companion object {
        const val SCREENSHOT_DIR = "src/test/screenshots"
        const val DIFF_CHANNEL_THRESHOLD = 3
        const val HALO_DIFF_THRESHOLD = 6
        const val BRIGHT_MIN_CHANNEL = 110
        const val IMAGE_WIDTH = 800
        const val IMAGE_HEIGHT = 1600
        val BACKGROUND = intArrayOf(94, 89, 83)
        const val TOP_MASK_PX = 288
        const val BOTTOM_MASK_TOP_PX = 1376
        const val COLLAPSED_PROGRESS_TOP_PX = 1596
        const val EXPANDED_TRANSPORT_TOP_PX = 1232
        const val EXPANDED_PROGRESS_TOP_PX = 1392
        val TITLE_REGION_X_RANGE = 150 until 430
        val TOP_REGION_Y_RANGE = 0 until 320
        val LOCK_REGION_X_RANGE = 660 until 780
        val LOCK_REGION_Y_RANGE = 1400 until 1600
    }
}
