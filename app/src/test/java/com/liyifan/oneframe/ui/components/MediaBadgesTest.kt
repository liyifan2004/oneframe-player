/*
[INPUT]: 依赖 JUnit 4、java.io.File、test/testing.KotlinSourceScanner、ui.graphics.Color 与 ui.theme.MediaOverlayTokens；依赖主源码 ui.components.shouldDrawTrackOverlay、resolveProgressBoundaryX、clampProgressSeparatorLeft
[OUTPUT]: 导出 MediaBadgesTest（透明叠加轨不绘制、同色叠加轨不绘制避免双重轨道、异色叠加轨绘制、分隔带边界 LTR/RTL 镜像、分隔带左侧居中夹取、AppLinearProgress RTL 接线源码门禁与卡片封面进度条浅深封面可读性/角标避让门禁，7 个用例）
[POS]: test/ui/components 的线性进度条纯逻辑单测。锁定 PlaybackProgressBar 传同色 scrim 时只绘制单层底轨防止半透明叠加变深，并锁定 AppLinearProgress 双色分隔带在 RTL 下与填充段同源镜像、居中且不溢出。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.ui.graphics.Color
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.pow

class MediaBadgesTest {
    @Test
    fun transparent_overlay_is_not_drawn() {
        assertFalse(shouldDrawTrackOverlay(MediaOverlayTokens.scrim, Color.Transparent))
    }

    @Test
    fun overlay_matching_track_color_is_not_drawn_to_avoid_double_track() {
        assertFalse(
            shouldDrawTrackOverlay(
                trackColor = MediaOverlayTokens.scrim,
                trackOverlayColor = MediaOverlayTokens.scrim,
            ),
        )
    }

    @Test
    fun distinct_overlay_color_is_drawn() {
        assertTrue(
            shouldDrawTrackOverlay(
                trackColor = Color.Black,
                trackOverlayColor = MediaOverlayTokens.scrim,
            ),
        )
    }

    @Test
    fun separator_boundary_follows_layout_direction() {
        assertEquals(80f, resolveProgressBoundaryX(widthPx = 320f, fraction = 0.25f, isRtl = false), 0.001f)
        assertEquals(240f, resolveProgressBoundaryX(widthPx = 320f, fraction = 0.25f, isRtl = true), 0.001f)
        assertEquals(160f, resolveProgressBoundaryX(widthPx = 320f, fraction = 0.5f, isRtl = true), 0.001f)
        assertEquals(0f, resolveProgressBoundaryX(widthPx = 320f, fraction = 1f, isRtl = true), 0.001f)
        assertEquals(320f, resolveProgressBoundaryX(widthPx = 320f, fraction = 0f, isRtl = true), 0.001f)
    }

    @Test
    fun separator_left_centers_on_boundary_and_clamps_to_track() {
        assertEquals(78.5f, clampProgressSeparatorLeft(boundaryX = 80f, widthPx = 320f, separatorWidthPx = 3f), 0.001f)
        assertEquals(0f, clampProgressSeparatorLeft(boundaryX = 0.5f, widthPx = 320f, separatorWidthPx = 3f), 0.001f)
        assertEquals(317f, clampProgressSeparatorLeft(boundaryX = 319.5f, widthPx = 320f, separatorWidthPx = 3f), 0.001f)
        assertEquals(0f, clampProgressSeparatorLeft(boundaryX = 10f, widthPx = 2f, separatorWidthPx = 3f), 0.001f)
    }

    @Test
    fun linear_progress_reads_layout_direction_and_uses_shared_separator_rules() {
        val workingDir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        val mainJavaDir = KotlinSourceScanner.resolveMainJavaDir(workingDir)
        val file = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/components/MediaBadges.kt" }
        val code = KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
        assertTrue(
            "AppLinearProgress 必须读取 LocalLayoutDirection 判断 RTL",
            code.contains("import androidx.compose.ui.platform.LocalLayoutDirection") &&
                code.contains("import androidx.compose.ui.unit.LayoutDirection") &&
                code.contains("LocalLayoutDirection.current == LayoutDirection.Rtl"),
        )
        assertTrue(
            "分隔带边界必须经 resolveProgressBoundaryX 与填充段同源计算并忽略旧固定左侧公式",
            code.contains("resolveProgressBoundaryX(") &&
                code.contains("clampProgressSeparatorLeft(") &&
                !code.contains("val boundary = size.width * clamped"),
        )
    }

    @Test
    fun card_progress_bar_uses_accent_neutral_track_and_dark_backing_with_badge_clearance() {
        val lightCover = Color(0xFFDFDFDF)
        val darkCover = Color(0xFF383838)
        val backingOverLight = alphaOver(MediaOverlayTokens.scrimStrong, lightCover)
        val backingOverDark = alphaOver(MediaOverlayTokens.scrimStrong, darkCover)
        val track = MediaOverlayTokens.CardProgressTrack
        assertTrue("卡片进度轨道必须是无彩度中性色", track.red == track.green && track.green == track.blue)
        assertTrue("轨道/浅色封面 78% 黑衬底对比 ${contrast(track, backingOverLight)} < 3", contrast(track, backingOverLight) >= 3.0)
        assertTrue("轨道/深色封面 78% 黑衬底对比 ${contrast(track, backingOverDark)} < 3", contrast(track, backingOverDark) >= 3.0)
        assertTrue("78% 黑衬底/浅色封面对比 ${contrast(backingOverLight, lightCover)} < 3", contrast(backingOverLight, lightCover) >= 3.0)
        assertTrue("轨道/深色封面直接对比 ${contrast(track, darkCover)} < 3", contrast(track, darkCover) >= 3.0)

        val workingDir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        val mainJavaDir = KotlinSourceScanner.resolveMainJavaDir(workingDir)
        val codeOf: (String) -> String = { relative ->
            KotlinSourceScanner.maskNonCode(
                KotlinSourceScanner.kotlinSources(mainJavaDir)
                    .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == relative }
                    .readText(Charsets.UTF_8),
            )
        }
        val badges = codeOf("ui/components/MediaBadges.kt")
        val progressBar = badges.substringAfter("fun PlaybackProgressBar(")
        assertTrue(
            "PlaybackProgressBar 必须以主题 accent 作已播段、CardProgressTrack 作轨道并叠加 scrimStrong 深色衬底",
            progressBar.contains("appDesignPalette.accent") &&
                progressBar.contains("MediaOverlayTokens.CardProgressTrack") &&
                progressBar.contains("MediaOverlayTokens.scrimStrong") &&
                progressBar.contains("PlaybackProgressBarTotalHeight"),
        )
        val badge = codeOf("ui/components/AppMediaCard.kt").substringAfter("private fun BoxScope.MediaCardOverlays(")
        assertTrue(
            "AppMediaCard 时长角标底部必须让出进度条总高与 4dp 间距避免重叠",
            badge.contains("PlaybackProgressBarTotalHeight + AppSpacing.tightGap") &&
                badge.contains("bottom = badgeBottomPadding"),
        )
        listOf("ui/components/MediaListRow.kt", "ui/components/tv/TvMediaListRow.kt").forEach { path ->
            val row = codeOf(path)
            assertTrue(
                "$path 时长角标贴在缩略图右下角，底部仅让出进度条总高与 2dp 间距避免重叠",
                row.contains("bottom = PlaybackProgressBarTotalHeight + AppComponentTokens.BadgeContentGap"),
            )
        }
    }

    private fun alphaOver(foreground: Color, background: Color): Color {
        val alpha = foreground.alpha
        return Color(
            red = foreground.red * alpha + background.red * (1f - alpha),
            green = foreground.green * alpha + background.green * (1f - alpha),
            blue = foreground.blue * alpha + background.blue * (1f - alpha),
            alpha = 1f,
        )
    }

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
}
