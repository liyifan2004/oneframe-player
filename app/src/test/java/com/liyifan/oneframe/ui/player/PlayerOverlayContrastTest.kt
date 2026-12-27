/*
[INPUT]: 依赖 JUnit 4 与 Compose ui.graphics.Color；依赖 ui.theme.MediaOverlayTokens（scrim、scrimDense、TopBarScrimStops、BottomBarScrimStops）与 AppPlayerLayout.chromeScrimHeight
[OUTPUT]: 导出 PlayerOverlayContrastTest（底栏呼出态分段线性渐变 0→scrim 60%→scrimDense 88% 与高度 96–120dp、亮画面底栏工具区 overlayText 88% 白图标 ≥3:1；顶栏渐变 scrimStrong 起点、高度 132–144dp 且在亮画面上退出全屏图标 ≥3:1；视频表面不得整屏压暗遮罩；中心次级控制按钮 scrim 圆底白图标 ≥3:1 与 overlayText 步长文字 ≥4.5:1；中心主播放键 scrimStrong 深色圆盘白图标 ≥4.5:1）
[POS]: test/ui/player 的媒体遮罩对比度门禁。锁定 DS-02 顶栏/底部/常驻标题遮罩在亮画面上的可读性，防止后续调整 alpha 时无声跌破 WCAG AA。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.ui.graphics.Color
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.theme.AppPlayerLayout
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.pow

class PlayerOverlayContrastTest {
    private val bases = listOf(
        "white" to Color.White,
        "gray" to Color(0xFF808080),
        "black" to Color.Black,
    )

    @Test
    fun player_chrome_gradients_are_expanded_edge_scrims_and_never_dim_the_whole_screen() {
        listOf(
            "TopBarScrimStops" to MediaOverlayTokens.TopBarScrimStops,
            "BottomBarScrimStops" to MediaOverlayTokens.BottomBarScrimStops,
        ).forEach { (name, stops) ->
            assertTrue("$name 必须包含透明端点", stops.any { it.second == 0f })
            val upperBound = if (name == "TopBarScrimStops") {
                MediaOverlayTokens.scrimStrong.alpha
            } else {
                MediaOverlayTokens.scrimDense.alpha
            }
            assertTrue(
                "$name 所有色标 alpha 必须在 0..$upperBound 内：$stops",
                stops.all { it.second in 0f..upperBound + 0.002f },
            )
            assertTrue(
                "$name 必须包含呼出态 60% 黑边缘档 scrim：$stops",
                stops.any { kotlin.math.abs(it.second - MediaOverlayTokens.scrim.alpha) < 0.002f },
            )
            assertTrue(
                "$name 色标位置必须单调且覆盖 0..1：$stops",
                stops.first().first == 0f &&
                    stops.last().first == 1f &&
                    stops.zipWithNext().all { (upper, lower) -> upper.first <= lower.first },
            )
        }
        assertTrue(
            "顶栏渐变自顶部边缘 scrimStrong 向下归零",
            MediaOverlayTokens.TopBarScrimStops.first().second == MediaOverlayTokens.scrimStrong.alpha &&
                MediaOverlayTokens.TopBarScrimStops.last().second == 0f,
        )
        assertTrue(
            "底栏渐变自上沿归零，中段通过 scrim 档、贴底达到 scrimDense 档",
            MediaOverlayTokens.BottomBarScrimStops.first().second == 0f &&
                MediaOverlayTokens.BottomBarScrimStops.last().second == MediaOverlayTokens.scrimDense.alpha &&
                MediaOverlayTokens.BottomBarScrimStops.any {
                    kotlin.math.abs(it.second - MediaOverlayTokens.scrim.alpha) < 0.002f
                },
        )
        assertTrue(
            "底部呼出态遮罩高度必须落在 96–120dp 区间：${AppPlayerLayout.chromeScrimHeight}",
            AppPlayerLayout.chromeScrimHeight.value in 96f..120f,
        )
        assertTrue(
            "顶部呼出态遮罩高度必须落在 132–144dp 区间：${AppPlayerLayout.topBarScrimHeight}",
            AppPlayerLayout.topBarScrimHeight.value in 132f..144f,
        )
        val workingDir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        val mainJavaDir = KotlinSourceScanner.resolveMainJavaDir(workingDir)
        val surfaceSource = File(mainJavaDir, "com/liyifan/oneframe/ui/player/PlayerVideoSurfaceLayer.kt")
        val surfaceText = if (surfaceSource.isFile) surfaceSource.readText(Charsets.UTF_8) else ""
        assertTrue(
            "视频表面不得叠加整屏压暗遮罩（不得出现 VideoControlsScrim/scrimSoft 全屏层）",
            surfaceText.isNotEmpty() &&
                !surfaceText.contains("VideoControlsScrim") &&
                !surfaceText.contains("MediaOverlayTokens.scrimSoft"),
        )
    }

    @Test
    fun top_bar_scrim_keeps_exit_fullscreen_icon_readable_on_pure_white_frame() {
        val stops = MediaOverlayTokens.TopBarScrimStops
        val heightDp = AppPlayerLayout.topBarScrimHeight.value
        fun scrimAlphaAt(heightFraction: Float): Float {
            val clamped = heightFraction.coerceIn(0f, 1f)
            val lower = stops.lastOrNull { it.first <= clamped } ?: stops.first()
            val upper = stops.firstOrNull { it.first >= clamped } ?: stops.last()
            if (upper.first == lower.first) return upper.second
            val progress = (clamped - lower.first) / (upper.first - lower.first)
            return lower.second + (upper.second - lower.second) * progress
        }
        // 纯白帧 #FFFFFF 上，状态栏 24dp + A1 按钮行 48dp：图标区域覆盖 24–72dp，逐 dp 断言最坏点。
        val whiteFrame = Color.White
        (24..72).forEach { yDp ->
            val alpha = scrimAlphaAt(yDp.toFloat() / heightDp)
            val backdrop = blackScrimOver(whiteFrame, alpha)
            val icon = overlayColor(
                MediaOverlayTokens.OverlayTextPrimary,
                MediaOverlayTokens.overlayText.alpha,
                backdrop,
            )
            val ratio = contrast(icon, backdrop)
            assertTrue(
                "纯白帧退出全屏图标 y=${yDp}dp 对比 ${"%.2f".format(ratio)} < 3",
                ratio >= 3.0,
            )
        }
    }

    @Test
    fun bottom_bar_scrim_keeps_white_tool_icons_readable_on_pure_white_frame() {
        val stops = MediaOverlayTokens.BottomBarScrimStops
        val heightDp = AppPlayerLayout.chromeScrimHeight.value
        fun scrimAlphaAt(heightFraction: Float): Float {
            val clamped = heightFraction.coerceIn(0f, 1f)
            val lower = stops.lastOrNull { it.first <= clamped } ?: stops.first()
            val upper = stops.firstOrNull { it.first >= clamped } ?: stops.last()
            if (upper.first == lower.first) return upper.second
            val progress = (clamped - lower.first) / (upper.first - lower.first)
            return lower.second + (upper.second - lower.second) * progress
        }
        // 横屏底栏工具行位于距底 24–72dp（导航栏 24dp + 48dp 槽位）；纯白帧上逐 dp 断言最坏点。
        val whiteFrame = Color.White
        (24..72).forEach { distanceFromBottomDp ->
            val heightFraction = (heightDp - distanceFromBottomDp) / heightDp
            val backdrop = blackScrimOver(whiteFrame, scrimAlphaAt(heightFraction))
            val icon = overlayColor(
                MediaOverlayTokens.OverlayTextPrimary,
                MediaOverlayTokens.overlayText.alpha,
                backdrop,
            )
            val ratio = contrast(icon, backdrop)
            assertTrue(
                "纯白帧底栏工具图标距底 ${distanceFromBottomDp}dp 对比 ${"%.2f".format(ratio)} < 3",
                ratio >= 3.0,
            )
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
