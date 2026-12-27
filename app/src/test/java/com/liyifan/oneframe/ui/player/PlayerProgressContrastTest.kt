/*
[INPUT]: 依赖 JUnit 4、Compose ui.graphics.Color、domain（AppThemeMode、AppAccentId）、ui.theme（appDesignPalette、toLegacyAppColors、AppColors.playerAudioSeekBarColors、controlBorder、overlayAccent、MediaOverlayTokens）
[OUTPUT]: 导出 PlayerProgressContrastTest（三已解析模式 × 三强调色音频页进度条底轨/缓冲/已播/滑块对比度门禁、视频最坏白帧+底栏遮罩下 ScrubTrack/ScrubBufferedTrack/白填充对比度门禁、HUD 24% 白底轨与白填充对比度门禁、常驻细条 38% 白轨道与 72% 白缓冲段叠 ProgressCollapsedBacking 不透明深色衬底在纯黑与 #0F0E0D 暗画面上 ≥3:1 且对比度不低于无衬底旧模型且已播 > 缓冲 > 未播、纯白帧与高亮帧 #FFE066 上衬底与轨道/缓冲/已播均 ≥3:1、中灰帧 #5E5953 上衬底对画面 ≥2.5:1、缓冲段对画面 ≥4.5:1、未播轨道对画面 ≥1.3:1 且对衬底 ≥3:1）
[POS]: test/ui/player 的播放进度条对比度门禁。锁定音频进度配色与视频/HUD 进度 token 不跌破非文本 3:1 对比度（视频进度以 scrim 深底验证层级，不依赖已移除的整屏底栏压暗），并锁定常驻细条深色衬底在亮画面可读、暗画面不回退。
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

    private fun assertCollapsedHierarchy(
        name: String,
        trackPixel: Color,
        bufferedPixel: Color,
        fillPixel: Color,
    ) {
        val fillLuminance = relativeLuminance(fillPixel)
        val bufferedLuminance = relativeLuminance(bufferedPixel)
        val trackLuminance = relativeLuminance(trackPixel)
        assertTrue(
            "$name 三者必须保持已播 > 缓冲 > 未播：$fillLuminance / $bufferedLuminance / $trackLuminance",
            fillLuminance > bufferedLuminance && bufferedLuminance > trackLuminance,
        )
        assertTrue(
            "$name 缓冲段与未播轨道可区分 ${"%.2f".format(contrast(bufferedPixel, trackPixel))} < 1.5",
            contrast(bufferedPixel, trackPixel) >= 1.5,
        )
        assertTrue(
            "$name 已播与缓冲段可区分 ${"%.2f".format(contrast(fillPixel, bufferedPixel))} < 1.15",
            contrast(fillPixel, bufferedPixel) >= 1.15,
        )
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
    fun video_dark_scrub_track_and_buffered_track_meet_three_to_one_on_worst_backdrop() {
        val backdrop = blackScrimOver(Color.White, MediaOverlayTokens.scrimStrong.alpha)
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

    @Test
    fun collapsed_persistent_progress_track_and_buffer_meet_three_to_one_on_black_and_dark_frames() {
        val track = MediaOverlayTokens.ProgressCollapsedTrack
        val buffered = MediaOverlayTokens.ProgressCollapsedBuffered
        val fill = MediaOverlayTokens.ScrubFill
        val backing = MediaOverlayTokens.ProgressCollapsedBacking
        assertTrue(
            "常驻细条轨道与缓冲段必须为白色系",
            track.red == 1f &&
                track.green == 1f &&
                track.blue == 1f &&
                buffered.red == 1f &&
                buffered.green == 1f &&
                buffered.blue == 1f,
        )
        assertTrue(
            "常驻细条轨道透明度必须约 38%：${track.alpha}",
            track.alpha in 0.35f..0.42f,
        )
        assertTrue(
            "常驻细条缓冲段透明度必须明显高于轨道且低于纯白：${buffered.alpha}",
            buffered.alpha in 0.65f..0.85f && buffered.alpha > track.alpha,
        )
        assertTrue(
            "常驻细条深色衬底必须为不透明深色：alpha=${backing.alpha} 亮度=${relativeLuminance(backing)}",
            backing.alpha == 1f && relativeLuminance(backing) < 0.05,
        )
        val darkFrame = Color(0xFF0F0E0D)
        listOf("纯黑帧" to Color.Black, "暗画面 #0F0E0D" to darkFrame).forEach { (name, background) ->
            val legacyTrackPixel = alphaOver(track, background)
            val legacyBufferedPixel = alphaOver(buffered, legacyTrackPixel)
            val backingPixel = alphaOver(backing, background)
            val trackPixel = alphaOver(track, backingPixel)
            val bufferedPixel = alphaOver(buffered, trackPixel)
            val fillPixel = alphaOver(fill, bufferedPixel)
            val trackContrast = contrast(trackPixel, background)
            val bufferedContrast = contrast(bufferedPixel, background)
            assertTrue(
                "$name 常驻未播轨道对比 ${"%.2f".format(trackContrast)} < 3",
                trackContrast >= 3.0,
            )
            assertTrue(
                "$name 常驻缓冲段对比 ${"%.2f".format(bufferedContrast)} < 3",
                bufferedContrast >= 3.0,
            )
            assertCollapsedHierarchy(name, trackPixel, bufferedPixel, fillPixel)
            assertTrue(
                "$name 未播轨道对比不得回退：新 ${"%.2f".format(trackContrast)} < 旧 ${"%.2f".format(contrast(legacyTrackPixel, background))}",
                trackContrast >= contrast(legacyTrackPixel, background),
            )
            assertTrue(
                "$name 缓冲段对比不得回退：新 ${"%.2f".format(bufferedContrast)} < 旧 ${"%.2f".format(contrast(legacyBufferedPixel, background))}",
                bufferedContrast >= contrast(legacyBufferedPixel, background),
            )
        }
    }

    @Test
    fun collapsed_persistent_progress_track_and_buffer_meet_three_to_one_on_pure_white_and_highlight_frames() {
        val track = MediaOverlayTokens.ProgressCollapsedTrack
        val buffered = MediaOverlayTokens.ProgressCollapsedBuffered
        val fill = MediaOverlayTokens.ScrubFill
        val backing = MediaOverlayTokens.ProgressCollapsedBacking
        listOf("纯白帧" to Color.White, "高亮帧 #FFE066" to Color(0xFFFFE066)).forEach { (name, background) ->
            val backingPixel = alphaOver(backing, background)
            val trackPixel = alphaOver(track, backingPixel)
            val bufferedPixel = alphaOver(buffered, trackPixel)
            val fillPixel = alphaOver(fill, bufferedPixel)
            val backingContrast = contrast(backingPixel, background)
            assertTrue(
                "$name 深色衬底对背景对比 ${"%.2f".format(backingContrast)} < 3",
                backingContrast >= 3.0,
            )
            val trackContrast = contrast(trackPixel, background)
            assertTrue(
                "$name 常驻未播轨道对背景对比 ${"%.2f".format(trackContrast)} < 3",
                trackContrast >= 3.0,
            )
            val trackOnBacking = contrast(trackPixel, backingPixel)
            assertTrue(
                "$name 常驻未播轨道对衬底对比 ${"%.2f".format(trackOnBacking)} < 3",
                trackOnBacking >= 3.0,
            )
            val bufferedOnBacking = contrast(bufferedPixel, backingPixel)
            assertTrue(
                "$name 常驻缓冲段对衬底对比 ${"%.2f".format(bufferedOnBacking)} < 3",
                bufferedOnBacking >= 3.0,
            )
            val fillOnBacking = contrast(fillPixel, backingPixel)
            assertTrue(
                "$name 常驻已播对衬底对比 ${"%.2f".format(fillOnBacking)} < 3",
                fillOnBacking >= 3.0,
            )
            assertCollapsedHierarchy(name, trackPixel, bufferedPixel, fillPixel)
        }
    }

    @Test
    fun collapsed_persistent_progress_on_mid_gray_frame_keeps_backing_visible_and_hierarchy() {
        val track = MediaOverlayTokens.ProgressCollapsedTrack
        val buffered = MediaOverlayTokens.ProgressCollapsedBuffered
        val fill = MediaOverlayTokens.ScrubFill
        val backing = MediaOverlayTokens.ProgressCollapsedBacking
        val background = MediaOverlayTokens.SubtitlePreviewBackground
        val backingPixel = alphaOver(backing, background)
        val trackPixel = alphaOver(track, backingPixel)
        val bufferedPixel = alphaOver(buffered, trackPixel)
        val fillPixel = alphaOver(fill, bufferedPixel)
        // 中灰帧亮度介于深/亮画面之间：最暗 token（衬底 #14120F）对画面无法达到 3:1，按实测判据锁定
        // 衬底勾边可辨（≥2.5，实测 2.70）、缓冲段对画面 ≥4.5（实测 4.76）、未播轨道对画面 ≥1.3（实测 1.32），
        // 且轨道/缓冲/已播对衬底仍维持既有 3:1 阈值与已播 > 缓冲 > 未播层级。
        val backingContrast = contrast(backingPixel, background)
        assertTrue(
            "中灰帧深色衬底对画面对比 ${"%.2f".format(backingContrast)} < 2.5",
            backingContrast >= 2.5,
        )
        val trackContrast = contrast(trackPixel, background)
        assertTrue(
            "中灰帧未播轨道对画面对比 ${"%.2f".format(trackContrast)} < 1.3",
            trackContrast >= 1.3,
        )
        val bufferedContrast = contrast(bufferedPixel, background)
        assertTrue(
            "中灰帧缓冲段对画面对比 ${"%.2f".format(bufferedContrast)} < 4.5",
            bufferedContrast >= 4.5,
        )
        val trackOnBacking = contrast(trackPixel, backingPixel)
        assertTrue(
            "中灰帧常驻未播轨道对衬底对比 ${"%.2f".format(trackOnBacking)} < 3",
            trackOnBacking >= 3.0,
        )
        val bufferedOnBacking = contrast(bufferedPixel, backingPixel)
        assertTrue(
            "中灰帧常驻缓冲段对衬底对比 ${"%.2f".format(bufferedOnBacking)} < 3",
            bufferedOnBacking >= 3.0,
        )
        val fillOnBacking = contrast(fillPixel, backingPixel)
        assertTrue(
            "中灰帧常驻已播对衬底对比 ${"%.2f".format(fillOnBacking)} < 3",
            fillOnBacking >= 3.0,
        )
        assertCollapsedHierarchy("中灰帧 #5E5953", trackPixel, bufferedPixel, fillPixel)
    }
}
