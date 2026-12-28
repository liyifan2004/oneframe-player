/*
[INPUT]: 依赖 JUnit 4、Compose ui.graphics.Color、domain（AppThemeMode、AppAccentId）、ui.theme（appDesignPalette、toLegacyAppColors、AppColors.playerAudioSeekBarColors、overlayAccent、MediaOverlayTokens）与 testing.KotlinSourceScanner
[OUTPUT]: 导出 PlayerProgressContrastTest（三已解析模式 × 三强调色音频页进度条底轨/缓冲/已播/滑块对比度门禁、视频进度条中性灰轨道与缓冲段 token 数值与层级门禁、展开与常驻两态同色源码门禁、HUD 24% 白底轨与白填充 ≥3:1、常驻进度条无衬底无描边无端帽门禁，5 个用例）
[POS]: test/ui/player 的播放器进度条配色门禁。锁定音频进度配色与视频进度中性灰轨道 + accent 填充（展开与常驻同色，不再使用白填充或深色衬底），并保留 HUD 进度对比度断言。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.ui.graphics.Color
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.overlayAccent
import com.liyifan.oneframe.ui.theme.playerAudioSeekBarColors
import com.liyifan.oneframe.ui.theme.toLegacyAppColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.pow

class PlayerProgressContrastTest {
    private fun relativeLuminance(color: Color): Double {
        fun channel(value: Float): Double {
            val linear = value.toDouble()
            return if (linear <= 0.04045) linear / 12.92 else ((linear + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
    }

    private fun contrast(first: Color, second: Color): Double {
        val firstLuminance = relativeLuminance(first)
        val secondLuminance = relativeLuminance(second)
        return (maxOf(firstLuminance, secondLuminance) + 0.05) /
            (minOf(firstLuminance, secondLuminance) + 0.05)
    }

    private fun alphaOver(foreground: Color, background: Color): Color = Color(
        red = background.red * (1f - foreground.alpha) + foreground.red * foreground.alpha,
        green = background.green * (1f - foreground.alpha) + foreground.green * foreground.alpha,
        blue = background.blue * (1f - foreground.alpha) + foreground.blue * foreground.alpha,
        alpha = 1f,
    )

    private fun blackScrimOver(base: Color, alpha: Float): Color = Color(
        red = base.red * (1f - alpha),
        green = base.green * (1f - alpha),
        blue = base.blue * (1f - alpha),
        alpha = 1f,
    )

    private fun source(relativePath: String): String {
        val mainJavaDir = KotlinSourceScanner.resolveMainJavaDir(
            File(System.getProperty("user.dir") ?: ".").absoluteFile,
        )
        val file = File(mainJavaDir, "com/liyifan/oneframe/$relativePath")
        assertTrue("找不到源码：$relativePath", file.isFile)
        return KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
    }

    @Test
    fun audio_player_seek_bar_colors_meet_three_to_one_hierarchy_for_all_appearances() {
        listOf(AppThemeMode.LIGHT, AppThemeMode.DARK, AppThemeMode.BLACK).forEach { mode ->
            AppAccentId.entries.forEach { accent ->
                val label = "$mode/$accent"
                val palette = appDesignPalette(mode, accent)
                    .toLegacyAppColors(isLight = mode == AppThemeMode.LIGHT)
                val seek = palette.playerAudioSeekBarColors
                val background = seek.background
                val track = seek.surfaceHigh
                val buffered = seek.textTertiary
                val played = seek.overlayAccent(darkBackground = false)
                val thumb = seek.accent
                assertTrue("$label 轨道/背景 ${contrast(track, background)} < 3", contrast(track, background) >= 3.0)
                assertTrue("$label 缓冲/轨道 ${contrast(buffered, track)} < 3", contrast(buffered, track) >= 3.0)
                assertTrue("$label 已播/轨道 ${contrast(played, track)} < 3", contrast(played, track) >= 3.0)
                assertTrue("$label 滑块/轨道 ${contrast(thumb, track)} < 3", contrast(thumb, track) >= 3.0)
                assertTrue("$label 缓冲/背景 ${contrast(buffered, background)} < 3", contrast(buffered, background) >= 3.0)
                assertTrue("$label 已播/背景 ${contrast(played, background)} < 3", contrast(played, background) >= 3.0)
                assertTrue("$label 缓冲/已播 ${contrast(buffered, played)} < 1.5", contrast(buffered, played) >= 1.5)
            }
        }
    }

    @Test
    fun video_progress_track_is_neutral_gray_sixty_percent_and_buffer_is_lighter() {
        val track = MediaOverlayTokens.ProgressTrack
        val buffered = MediaOverlayTokens.ProgressBufferedTrack
        assertEquals("轨道色相为中性灰 #808080", 0x80 / 255f, track.red, 0.0005f)
        assertEquals(track.red, track.green, 0.0005f)
        assertEquals(track.red, track.blue, 0.0005f)
        assertEquals("轨道不透明度 60%", 0.60f, track.alpha, 0.0005f)
        assertEquals(buffered.red, track.red, 0.0005f)
        assertEquals(buffered.green, track.green, 0.0005f)
        assertEquals(buffered.blue, track.blue, 0.0005f)
        assertTrue("缓冲段同色相、透明度高于未播轨道", buffered.alpha > track.alpha)
        listOf("纯黑帧" to Color.Black, "纯白帧" to Color.White).forEach { (name, backdrop) ->
            val trackPixel = alphaOver(track, backdrop)
            val bufferedPixel = alphaOver(buffered, backdrop)
            assertTrue(
                "$name 缓冲段与未播轨道可区分 ${contrast(bufferedPixel, trackPixel)} < 1.15",
                contrast(bufferedPixel, trackPixel) >= 1.15,
            )
        }
    }

    @Test
    fun video_progress_fill_and_track_are_identical_in_expanded_and_collapsed_states() {
        val seekBar = source("ui/components/PlayerSeekBar.kt")
        assertTrue(
            "视频轨道/缓冲/填充只有单套颜色，展开与常驻共用",
            seekBar.contains("val trackColor = if (darkBackground) MediaOverlayTokens.ProgressTrack else palette.surfaceSunken") &&
                seekBar.contains("val bufferedColor = if (darkBackground) MediaOverlayTokens.ProgressBufferedTrack else palette.borderControl") &&
                seekBar.contains("val activeColor = palette.accent") &&
                !seekBar.contains("collapsedTrackColor") &&
                !seekBar.contains("collapsedBufferedColor") &&
                !seekBar.contains("ScrubFill") &&
                !seekBar.contains("OverlayTextPrimary\n"),
        )
        listOf(AppThemeMode.LIGHT, AppThemeMode.DARK, AppThemeMode.BLACK).forEach { mode ->
            AppAccentId.entries.forEach { accent ->
                val fill = appDesignPalette(mode, accent).accent
                assertTrue("$mode/$accent 进度填充必须为不透明主题强调色", fill.alpha == 1f)
                assertFalse(
                    "$mode/$accent 进度填充不得回退为中性灰轨道色",
                    fill.red == MediaOverlayTokens.ProgressTrack.red &&
                        fill.green == MediaOverlayTokens.ProgressTrack.green &&
                        fill.blue == MediaOverlayTokens.ProgressTrack.blue,
                )
            }
        }
    }

    @Test
    fun collapsed_progress_bar_has_no_backing_outline_or_endpoint_markers() {
        val seekBar = source("ui/components/PlayerSeekBar.kt")
        assertFalse(
            "常驻进度条不得再绘制深色衬底、描边或端帽圆点",
            seekBar.contains("ProgressCollapsedBacking") ||
                seekBar.contains("ProgressCollapsedOutlineWidth") ||
                seekBar.contains("collapsedEndpointMarkers") ||
                seekBar.contains("SeekBarEndpointMarkerRadius") ||
                seekBar.contains("markerColor"),
        )
        assertTrue(
            "常驻细条与展开进度条共享同一 PlayerSeekBar 绘制且随展开插值高度",
            seekBar.contains("lerpDp(AppComponentTokens.ProgressThinHeight, expandedTrackHeight, expansion)") &&
                seekBar.contains("seekBarTrackCenterY(expansion)"),
        )
    }

    @Test
    fun hud_progress_fill_meets_three_to_one_against_twenty_four_percent_track() {
        val pillOverBrightFrame = blackScrimOver(Color.White, MediaOverlayTokens.scrimStrong.alpha)
        val track = alphaOver(MediaOverlayTokens.HudProgressTrack, pillOverBrightFrame)
        val fill = MediaOverlayTokens.HudProgressFill
        val ratio = contrast(fill, track)
        assertTrue("HUD 进度填充/轨道 $ratio < 3", ratio >= 3.0)
        assertTrue(
            "HUD 轨道应为 44% 白",
            kotlin.math.abs(MediaOverlayTokens.HudProgressTrack.alpha - 0.44f) < 0.001f,
        )
    }
}
