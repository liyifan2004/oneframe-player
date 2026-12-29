/*
[INPUT]: 依赖 JUnit 4 与 test/testing.KotlinSourceScanner；读取主源码 ui/update/UpdatePrompt.kt、ui/components/MediaBadges.kt、ui/components/AppLinearProgress.kt、ui/theme/Color.kt 与 ui/components/PlayerSeekBar.kt
[OUTPUT]: 导出 UpdatePromptProgressContrastTest（横幅与设置卡进度条不得覆盖 trackColor/progressColor、不得关闭分隔带；顶部更新横幅浮层边界对页面底与卡底三模式 ≥3:1；底部下载进度细线为 2dp 强调色填充 + 中性灰半透明轨道且无衬底/无描边/无端帽/无文字卡片，与播放页常驻进度条同款；旧逆向卡 token 与 AppInverseLinearProgress 已删除）
[POS]: ui/update 的源码回归门禁。锁定横幅与设置卡下载进度条使用默认高对比轨道，底部进度细线复用播放页常驻进度条配色与 2dp 高度，不再使用逆向卡片与文字。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.update

import androidx.compose.ui.graphics.Color
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.updateBannerBorder
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.pow

class UpdatePromptProgressContrastTest {
    private val mainJavaDir: File by lazy {
        val workingDir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        KotlinSourceScanner.resolveMainJavaDir(workingDir)
    }

    private fun syntaxOnly(file: File): String = KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))

    private fun appLinearProgressCalls(source: String): List<String> {
        val calls = mutableListOf<String>()
        var searchFrom = 0
        while (true) {
            val start = source.indexOf("AppLinearProgress(", searchFrom)
            if (start < 0) break
            var depth = 0
            var end = start + "AppLinearProgress".length
            while (end < source.length) {
                when (source[end]) {
                    '(' -> depth++
                    ')' -> {
                        depth--
                        if (depth == 0) {
                            end++
                            break
                        }
                    }
                }
                end++
            }
            calls += source.substring(start, end)
            searchFrom = end
        }
        return calls
    }

    @Test
    fun update_prompt_progress_bars_use_default_high_contrast_track_and_separator() {
        val updatePrompt = File(mainJavaDir, "com/liyifan/oneframe/ui/update/UpdatePrompt.kt")
        val source = syntaxOnly(updatePrompt)
        val calls = appLinearProgressCalls(source)
        assertTrue("UpdatePrompt 应保留至少两处默认轨道 AppLinearProgress 调用", calls.size >= 2)
        val bottomLineStart = source.indexOf("internal fun UpdateBottomProgressBarContent(")
        val bottomLineEnd = source.indexOf("private fun MobileDownloadConfirmSheet(", bottomLineStart)
        assertTrue("找不到底部进度细线实现块", bottomLineStart >= 0 && bottomLineEnd > bottomLineStart)
        val bottomLine = source.substring(bottomLineStart, bottomLineEnd)
        assertFalse(
            "底部下载进度改为 2dp 细线，不再使用卡片内的 AppLinearProgress/AppInverseLinearProgress",
            bottomLine.contains("AppLinearProgress(") ||
                bottomLine.contains("AppInverseLinearProgress("),
        )
        calls.forEachIndexed { index, call ->
            assertFalse(
                "UpdatePrompt 第 ${index + 1} 处 AppLinearProgress 不得覆盖 trackColor",
                call.contains("trackColor"),
            )
            assertFalse(
                "UpdatePrompt 第 ${index + 1} 处 AppLinearProgress 不得覆盖 progressColor",
                call.contains("progressColor"),
            )
            assertFalse(
                "UpdatePrompt 第 ${index + 1} 处 AppLinearProgress 不得关闭分隔带",
                call.contains("showSeparator = false"),
            )
        }
        val appLinearProgress = syntaxOnly(File(mainJavaDir, "com/liyifan/oneframe/ui/components/AppLinearProgress.kt"))
        assertFalse(
            "逆向卡进度条 AppInverseLinearProgress 已无调用方，必须删除",
            appLinearProgress.contains("fun AppInverseLinearProgress("),
        )
        val color = syntaxOnly(File(mainJavaDir, "com/liyifan/oneframe/ui/theme/Color.kt"))
        assertFalse(
            "旧底部下载卡逆向 token 已无调用方，必须删除",
            color.contains("updateBottomCardSurface") ||
                color.contains("updateBottomCardContent") ||
                color.contains("updateBottomCardTrack"),
        )
    }

    @Test
    fun bottom_progress_line_matches_player_persistent_bar_without_card_surface_or_text() {
        val updatePrompt = File(mainJavaDir, "com/liyifan/oneframe/ui/update/UpdatePrompt.kt")
        val code = syntaxOnly(updatePrompt)
        val bottomLine = code.substringAfter("internal fun UpdateBottomProgressBarContent(")
            .substringBefore("private fun MobileDownloadConfirmSheet(")
        assertTrue(
            "底部下载进度细线必须为 2dp 高、全宽、Canvas 直接绘制强调色填充与中性灰半透明轨道",
            bottomLine.contains("Canvas(") &&
                bottomLine.contains(".fillMaxWidth()") &&
                bottomLine.contains(".height(AppComponentTokens.ProgressThinHeight)") &&
                bottomLine.contains("color = MediaOverlayTokens.ProgressTrack") &&
                bottomLine.contains("color = palette.accent") &&
                bottomLine.contains("cornerRadius = corner"),
        )
        assertFalse(
            "底部下载进度细线不得使用衬底、描边、圆角卡片、文字或点击交互",
            bottomLine.contains(".background(") ||
                bottomLine.contains(".border(") ||
                bottomLine.contains("RoundedCornerShape") ||
                bottomLine.contains("Text(") ||
                bottomLine.contains("clickable(") ||
                bottomLine.contains("borderHairline") ||
                bottomLine.contains("updateBottomCard"),
        )
        val playerSeekBar = syntaxOnly(File(mainJavaDir, "com/liyifan/oneframe/ui/components/PlayerSeekBar.kt"))
        assertTrue(
            "细线轨道与填充必须与播放页常驻进度条同源 token",
            playerSeekBar.contains("MediaOverlayTokens.ProgressTrack") &&
                playerSeekBar.contains("palette.accent"),
        )
    }

    @Test
    fun bottom_progress_line_fill_and_track_meet_visibility_in_all_appearances() {
        listOf(AppThemeMode.LIGHT, AppThemeMode.DARK, AppThemeMode.BLACK).forEach { mode ->
            AppAccentId.entries.forEach { accent ->
                val palette = appDesignPalette(mode, accent)
                val trackOverSurface = MediaOverlayTokens.ProgressTrack
                    .copy(alpha = MediaOverlayTokens.ProgressTrack.alpha)
                    .compositeOverSurface(palette.surface)
                val fillVsTrack = contrast(palette.accent, trackOverSurface)
                assertTrue(
                    "$mode/$accent 底部细线强调色填充对导航栏表面上的中性灰轨道对比 ${"%.2f".format(fillVsTrack)} < 2",
                    fillVsTrack >= 2.0,
                )
                assertFalse(
                    "$mode/$accent 底部细线轨道必须为半透明中性灰",
                    MediaOverlayTokens.ProgressTrack.alpha >= 1f,
                )
                assertTrue(
                    "$mode/$accent 底部细线填充必须为不透明主题强调色",
                    palette.accent.alpha == 1f,
                )
            }
        }
    }

    private fun Color.compositeOverSurface(surface: Color): Color = Color(
        red = surface.red * (1f - alpha) + red * alpha,
        green = surface.green * (1f - alpha) + green * alpha,
        blue = surface.blue * (1f - alpha) + blue * alpha,
        alpha = 1f,
    )

    @Test
    fun update_banner_border_is_distinct_from_page_and_card_in_all_modes() {
        val updatePrompt = File(mainJavaDir, "com/liyifan/oneframe/ui/update/UpdatePrompt.kt")
        val code = syntaxOnly(updatePrompt)
        val bannerCard = code.substringAfter("private fun UpdateBannerCard(")
            .substringBefore("/** 非快照可变持有器")
        assertTrue(
            "顶部更新横幅必须使用 updateBannerBorder 浮层边界",
            bannerCard.contains("appDesignPalette.updateBannerBorder") &&
                !bannerCard.contains("appDesignPalette.borderHairline"),
        )
        val resolvedModes = listOf(AppThemeMode.LIGHT, AppThemeMode.DARK, AppThemeMode.BLACK)
        resolvedModes.forEach { mode ->
            AppAccentId.entries.forEach { accent ->
                val palette = appDesignPalette(mode, accent)
                val borderVsPage = contrast(palette.updateBannerBorder, palette.bg)
                val borderVsCard = contrast(palette.updateBannerBorder, palette.surface)
                assertTrue(
                    "$mode/$accent 顶部横幅边界对页面底对比 ${"%.2f".format(borderVsPage)} < 3",
                    borderVsPage >= 3.0,
                )
                assertTrue(
                    "$mode/$accent 顶部横幅边界对卡底对比 ${"%.2f".format(borderVsCard)} < 3",
                    borderVsCard >= 3.0,
                )
            }
        }
    }

    private fun relativeLuminance(color: Color): Double {
        fun channel(value: Float): Double {
            val c = value.toDouble()
            return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
    }

    private fun contrast(foreground: Color, background: Color): Double {
        val first = relativeLuminance(foreground)
        val second = relativeLuminance(background)
        return (maxOf(first, second) + 0.05) / (minOf(first, second) + 0.05)
    }

    @Test
    fun app_linear_progress_defaults_reference_new_semantic_tokens() {
        val mediaBadges = File(mainJavaDir, "com/liyifan/oneframe/ui/components/MediaBadges.kt")
        val code = syntaxOnly(mediaBadges)
        assertTrue(code.contains("trackColor: Color = appDesignPalette.surfaceSunken"))
        assertTrue(code.contains("progressColor: Color = appDesignPalette.accent"))
        assertTrue(code.contains("separatorColor: Color = AppTransparent"))
        assertTrue(code.contains("showSeparator: Boolean = false"))
    }
}
