/*
[INPUT]: 依赖 JUnit 4 与 Compose ui.graphics.Color；依赖 ui.theme.MediaOverlayTokens（TopBarScrimStops、BottomBarScrimStops、PersistentTitleScrimStops）
[OUTPUT]: 导出 PlayerOverlayContrastTest（视频顶栏/底栏/常驻标题遮罩色标在纯白、中灰、纯黑画面合成后白字对比度 ≥4.5:1，顶栏/常驻标题/底栏色标必须取自四档黑遮罩且不低于 scrim、底部工具区 ≥0.75 的 alpha 下限断言，视频中心次级控制按钮 scrim 圆底白图标 ≥3:1 与 overlayText 步长文字 ≥4.5:1 断言，中心主播放键 scrimStrong 深色圆盘白图标 ≥4.5:1 断言）
[POS]: test/ui/player 的媒体遮罩对比度门禁。锁定 DS-02 顶栏/底部/常驻标题遮罩在亮画面上的可读性，防止后续调整 alpha 时无声跌破 WCAG AA。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.ui.graphics.Color
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class PlayerOverlayContrastTest {
    private val bases = listOf(
        "white" to Color.White,
        "gray" to Color(0xFF808080),
        "black" to Color.Black,
    )

    @Test
    fun top_bar_and_persistent_title_scrims_keep_white_text_readable_over_bright_frames() {
        val scrimTierAlphas = setOf(
            MediaOverlayTokens.scrim.alpha,
            MediaOverlayTokens.scrimStrong.alpha,
            MediaOverlayTokens.scrimDense.alpha,
        )
        listOf(
            "TopBarScrimStops" to MediaOverlayTokens.TopBarScrimStops,
            "PersistentTitleScrimStops" to MediaOverlayTokens.PersistentTitleScrimStops,
        ).forEach { (name, stops) ->
            assertTrue("$name 至少需要三段色标", stops.size >= 3)
            assertTrue("$name 首段位置必须为 0", stops.first().first == 0f)
            assertTrue("$name 末段位置必须为 1", stops.last().first == 1f)
            assertTrue(
                "$name alpha 必须在 0..1 且自顶向下单调不升：$stops",
                stops.all { it.second in 0f..1f } &&
                    stops.zipWithNext().all { (upper, lower) -> upper.second >= lower.second },
            )
            stops.forEach { (position, alpha) ->
                assertTrue(
                    "$name @$position alpha $alpha 必须取自黑遮罩四档且不低于 scrim",
                    alpha >= MediaOverlayTokens.scrim.alpha && alpha in scrimTierAlphas,
                )
                bases.forEach { (baseName, base) ->
                    val backdrop = blackScrimOver(base, alpha)
                    val ratio = contrast(Color.White, backdrop)
                    assertTrue(
                        "$name @$position over $baseName 白字对比 $ratio < 4.5",
                        ratio >= 4.5,
                    )
                }
            }
        }
    }

    @Test
    fun bottom_controls_scrim_keeps_tool_area_readable_over_bright_frames() {
        val stops = MediaOverlayTokens.BottomBarScrimStops
        val scrimTierAlphas = setOf(
            MediaOverlayTokens.scrim.alpha,
            MediaOverlayTokens.scrimStrong.alpha,
            MediaOverlayTokens.scrimDense.alpha,
        )
        assertTrue("BottomBarScrimStops 至少需要三段色标", stops.size >= 3)
        assertTrue(
            "BottomBarScrimStops 非零 alpha 必须取自黑遮罩四档：$stops",
            stops.filter { it.second > 0f }.all { it.second in scrimTierAlphas },
        )
        assertTrue("BottomBarScrimStops 首段位置必须为 0", stops.first().first == 0f)
        assertTrue("BottomBarScrimStops 末段位置必须为 1", stops.last().first == 1f)
        assertTrue(
            "BottomBarScrimStops alpha 必须在 0..1 且自顶向下单调不降：$stops",
            stops.all { it.second in 0f..1f } &&
                stops.zipWithNext().all { (upper, lower) -> upper.second <= lower.second },
        )
        listOf(0.12f, 0.25f, 0.50f, 0.75f, 1.0f).forEach { fraction ->
            val alpha = alphaAt(stops, fraction)
            assertTrue(
                "BottomBarScrimStops @$fraction alpha $alpha < 0.75",
                alpha >= 0.75f,
            )
            bases.forEach { (baseName, base) ->
                val backdrop = blackScrimOver(base, alpha)
                val ratio = contrast(Color.White, backdrop)
                assertTrue(
                    "BottomBarScrimStops @$fraction over $baseName 白字对比 $ratio < 4.5",
                    ratio >= 4.5,
                )
            }
        }
    }

    @Test
    fun center_control_secondary_buttons_keep_icon_and_step_text_contrast() {
        val scrimAlpha = MediaOverlayTokens.scrim.alpha
        assertTrue("scrim alpha 应足以压暗亮画面", scrimAlpha >= 0.60f)
        bases.forEach { (baseName, base) ->
            val backdrop = blackScrimOver(base, scrimAlpha)
            val iconRatio = contrast(Color.White, backdrop)
            assertTrue(
                "中心次级控制按钮白图标 over $baseName 对比 $iconRatio < 3",
                iconRatio >= 3.0,
            )
            val stepText = overlayColor(Color.White, MediaOverlayTokens.overlayText.alpha, backdrop)
            val stepRatio = contrast(stepText, backdrop)
            assertTrue(
                "中心次级控制按钮步长文字 over $baseName 对比 $stepRatio < 4.5",
                stepRatio >= 4.5,
            )
        }
    }

    @Test
    fun center_control_primary_button_scrim_keeps_white_icon_readable() {
        val scrimAlpha = MediaOverlayTokens.scrimStrong.alpha
        assertTrue("主播放键深色圆盘取 scrimStrong 档而非更浅档", scrimAlpha >= MediaOverlayTokens.scrim.alpha)
        bases.forEach { (baseName, base) ->
            val backdrop = blackScrimOver(base, scrimAlpha)
            val iconRatio = contrast(MediaOverlayTokens.OverlayTextPrimary, backdrop)
            assertTrue(
                "中心主播放键纯白图标 over $baseName 对比 $iconRatio < 4.5",
                iconRatio >= 4.5,
            )
        }
    }

    private fun overlayColor(foreground: Color, alpha: Float, background: Color): Color {
        val remaining = 1f - alpha
        return Color(
            red = foreground.red * alpha + background.red * remaining,
            green = foreground.green * alpha + background.green * remaining,
            blue = foreground.blue * alpha + background.blue * remaining,
            alpha = 1f,
        )
    }

    private fun alphaAt(stops: List<Pair<Float, Float>>, fraction: Float): Float {
        if (fraction <= stops.first().first) return stops.first().second
        if (fraction >= stops.last().first) return stops.last().second
        for (index in 0 until stops.lastIndex) {
            val (startPosition, startAlpha) = stops[index]
            val (endPosition, endAlpha) = stops[index + 1]
            if (fraction in startPosition..endPosition) {
                val span = (endPosition - startPosition).takeIf { it > 0f } ?: return endAlpha
                val progress = (fraction - startPosition) / span
                return startAlpha + (endAlpha - startAlpha) * progress
            }
        }
        return stops.last().second
    }

    private fun blackScrimOver(base: Color, alpha: Float): Color {
        val remaining = 1f - alpha
        return Color(
            red = base.red * remaining,
            green = base.green * remaining,
            blue = base.blue * remaining,
            alpha = 1f,
        )
    }

    private fun contrast(first: Color, second: Color): Double {
        val firstLuminance = relativeLuminance(first)
        val secondLuminance = relativeLuminance(second)
        return (maxOf(firstLuminance, secondLuminance) + 0.05) /
            (minOf(firstLuminance, secondLuminance) + 0.05)
    }

    private fun relativeLuminance(color: Color): Double {
        fun channel(value: Float): Double {
            val linear = value.toDouble()
            return if (linear <= 0.04045) linear / 12.92 else ((linear + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
    }
}
