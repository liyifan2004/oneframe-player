/*
[INPUT]: 依赖 JUnit 4 与 test/testing.KotlinSourceScanner；读取主源码 ui/update/UpdatePrompt.kt 与 ui/components/MediaBadges.kt
[OUTPUT]: 导出 UpdatePromptProgressContrastTest（横幅与设置卡进度条不得覆盖 trackColor/progressColor、不得关闭分隔带；顶部更新横幅浮层边界对页面底与卡底三模式 ≥3:1；底部下载进度卡逆向卡底对页面底、未填充轨道对卡底、已播强调色对轨道均 ≥3:1 且内容文字对卡底 ≥4.5:1）
[POS]: ui/update 的源码回归门禁。锁定横幅与设置卡下载进度条使用默认高对比轨道，底部进度卡以逆向表面 token 保证卡底、轨道、已播段与文字四组对比达标。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.update

import androidx.compose.ui.graphics.Color
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.updateBannerBorder
import com.liyifan.oneframe.ui.theme.updateBottomCardContent
import com.liyifan.oneframe.ui.theme.updateBottomCardSurface
import com.liyifan.oneframe.ui.theme.updateBottomCardTrack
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
        val bottomCardStart = source.indexOf("internal fun UpdateBottomProgressBarContent(")
        val bottomCardEnd = source.indexOf("private fun MobileDownloadConfirmSheet(", bottomCardStart)
        assertTrue("找不到底部进度卡实现块", bottomCardStart >= 0 && bottomCardEnd > bottomCardStart)
        val bottomCard = source.substring(bottomCardStart, bottomCardEnd)
        assertTrue(
            "底部进度卡进度条必须使用承载 updateBottomCardTrack 的 AppInverseLinearProgress",
            bottomCard.contains("AppInverseLinearProgress(") &&
                !bottomCard.contains("AppLinearProgress(") &&
                bottomCard.contains("fraction = clampedProgress"),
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
    }

    @Test
    fun bottom_progress_card_separates_track_from_surface_and_fill_from_track() {
        val updatePrompt = File(mainJavaDir, "com/liyifan/oneframe/ui/update/UpdatePrompt.kt")
        val code = syntaxOnly(updatePrompt)
        val bottomCard = code.substringAfter("internal fun UpdateBottomProgressBarContent(")
            .substringBefore("private fun MobileDownloadConfirmSheet(")
        assertTrue(
            "底部下载进度卡必须使用逆向卡底 + borderHairline 边界 + 内容色与 AppInverseLinearProgress 高对比轨道",
            bottomCard.contains(".background(palette.updateBottomCardSurface)") &&
                bottomCard.contains("palette.borderHairline") &&
                bottomCard.contains("color = palette.updateBottomCardContent") &&
                bottomCard.contains("AppInverseLinearProgress(") &&
                bottomCard.contains("fraction = clampedProgress"),
        )
        val resolvedModes = listOf(AppThemeMode.LIGHT, AppThemeMode.DARK, AppThemeMode.BLACK)
        resolvedModes.forEach { mode ->
            AppAccentId.entries.forEach { accent ->
                val palette = appDesignPalette(mode, accent)
                val cardVsPage = contrast(palette.updateBottomCardSurface, palette.bg)
                val trackVsCard = contrast(palette.updateBottomCardTrack, palette.updateBottomCardSurface)
                val fillVsTrack = contrast(palette.accent, palette.updateBottomCardTrack)
                val contentVsCard = contrast(palette.updateBottomCardContent, palette.updateBottomCardSurface)
                assertTrue(
                    "$mode/$accent 底部卡底对页面底对比 ${"%.2f".format(cardVsPage)} < 3",
                    cardVsPage >= 3.0,
                )
                assertTrue(
                    "$mode/$accent 未填充轨道与卡底对比 ${"%.2f".format(trackVsCard)} < 3",
                    trackVsCard >= 3.0,
                )
                assertTrue(
                    "$mode/$accent 已播强调色对轨道对比 ${"%.2f".format(fillVsTrack)} < 3",
                    fillVsTrack >= 3.0,
                )
                assertTrue(
                    "$mode/$accent 卡内文字对卡底对比 ${"%.2f".format(contentVsCard)} < 4.5",
                    contentVsCard >= 4.5,
                )
            }
        }
    }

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
