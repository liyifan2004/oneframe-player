/*
[INPUT]: 依赖 JUnit 4 与 test/testing.KotlinSourceScanner；读取主源码 ui/update/UpdatePrompt.kt 与 ui/components/MediaBadges.kt
[OUTPUT]: 导出 UpdatePromptProgressContrastTest（UpdatePrompt 进度条不得覆盖 trackColor/progressColor、不得关闭分隔带；底部下载进度卡卡底与轨道可辨、已播段对轨道 ≥3:1 且比未播醒目）
[POS]: ui/update 的源码回归门禁。锁定更新提示与设置卡下载进度条使用默认 inactiveTrack/inactiveTrackSeparator 高对比轨道，防止再次显式覆写低对比 surfaceHigh 轨道。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.update

import androidx.compose.ui.graphics.Color
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.theme.appDesignPalette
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
        val calls = appLinearProgressCalls(syntaxOnly(updatePrompt))
        assertTrue("UpdatePrompt 应包含两处下载进度条调用", calls.size >= 2)
        calls.forEachIndexed { index, call ->
            assertFalse(
                "UpdatePrompt 第 ${index + 1} 处 AppLinearProgress 仍显式覆盖 trackColor",
                call.contains("trackColor"),
            )
            assertFalse(
                "UpdatePrompt 第 ${index + 1} 处 AppLinearProgress 仍显式覆盖 progressColor",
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
            "底部下载进度卡必须使用 surface 卡底 + borderHairline 边界，并复用默认 track surfaceSunken 的 AppLinearProgress(fraction)",
            bottomCard.contains(".background(palette.surface)") &&
                bottomCard.contains("palette.borderHairline") &&
                bottomCard.contains("AppLinearProgress(") &&
                bottomCard.contains("fraction = clampedProgress"),
        )
        val resolvedModes = listOf(AppThemeMode.LIGHT, AppThemeMode.DARK, AppThemeMode.BLACK)
        resolvedModes.forEach { mode ->
            AppAccentId.entries.forEach { accent ->
                val palette = appDesignPalette(mode, accent)
                val trackVsCard = contrast(palette.surfaceSunken, palette.surface)
                val fillVsTrack = contrast(palette.accent, palette.surfaceSunken)
                assertTrue(
                    "$mode/$accent 未填充轨道与卡底对比 ${"%.2f".format(trackVsCard)} 不可辨",
                    trackVsCard >= 1.05 && palette.surfaceSunken != palette.surface,
                )
                assertTrue(
                    "$mode/$accent 已播强调色对轨道对比 ${"%.2f".format(fillVsTrack)} < 3",
                    fillVsTrack >= 3.0,
                )
                assertTrue(
                    "$mode/$accent 已播段必须比未播轨道更醒目",
                    fillVsTrack > trackVsCard,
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
