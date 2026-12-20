/*
[INPUT]: 依赖 JUnit 4、Compose ui.graphics.Color、domain（AppThemeMode、AppAccentId）、ui.theme（appDesignPalette、toLegacyAppColors、AppColors.playerAudioSeekBarColors、controlBorder、overlayAccent、MediaOverlayTokens）
[OUTPUT]: 导出 PlayerProgressContrastTest（三已解析模式 × 三强调色音频页进度条底轨/缓冲/已播/滑块对比度门禁、视频最坏白帧+底栏遮罩下 ScrubTrack/ScrubBufferedTrack/白填充对比度门禁、HUD 24% 白底轨与白填充对比度门禁）
[POS]: test/ui/player 的播放进度条对比度门禁。锁定第三轮验收的音频进度配色与视频/HUD 遮罩进度 token 不跌破非文本 3:1 对比度。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.ui.graphics.Color
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.overlayAccent
import com.liyifan.oneframe.ui.theme.playerAudioSeekBarColors
import com.liyifan.oneframe.ui.theme.toLegacyAppColors
import org.junit.Assert.assertTrue
import org.junit.Test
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
    fun video_dark_scrub_track_and_buffered_track_meet_three_to_one_on_worst_backdrop() {
        val minBottomScrimAlpha = MediaOverlayTokens.BottomBarScrimStops
            .filter { it.second > 0f }
            .minOf { it.second }
        val backdrop = blackScrimOver(Color.White, minBottomScrimAlpha)
        val track = alphaOver(MediaOverlayTokens.ScrubTrack, backdrop)
        val buffered = alphaOver(MediaOverlayTokens.ScrubBufferedTrack, backdrop)
        val fill = MediaOverlayTokens.OverlayTextPrimary
        assertTrue("ScrubTrack/最坏底 ${contrast(track, backdrop)}", contrast(track, backdrop) >= 3.0)
        assertTrue("ScrubBufferedTrack/ScrubTrack ${contrast(buffered, track)} < 3", contrast(buffered, track) >= 3.0)
        assertTrue("填充/ScrubTrack ${contrast(fill, track)} < 3", contrast(fill, track) >= 3.0)
        assertTrue("缓冲/填充 ${contrast(buffered, fill)} < 1.2", contrast(buffered, fill) >= 1.2)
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
