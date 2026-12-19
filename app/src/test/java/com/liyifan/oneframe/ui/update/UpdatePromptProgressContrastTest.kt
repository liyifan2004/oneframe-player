/*
[INPUT]: 依赖 JUnit 4 与 test/testing.KotlinSourceScanner；读取主源码 ui/update/UpdatePrompt.kt 与 ui/components/MediaBadges.kt
[OUTPUT]: 导出 UpdatePromptProgressContrastTest（UpdatePrompt 两处进度条不得覆盖 trackColor/progressColor、不得关闭分隔带，必须使用 AppLinearProgress 默认高对比轨道与分隔带）
[POS]: ui/update 的源码回归门禁。锁定更新提示与设置卡下载进度条使用默认 inactiveTrack/inactiveTrackSeparator 高对比轨道，防止再次显式覆写低对比 surfaceHigh 轨道。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.update

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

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
    fun app_linear_progress_defaults_reference_new_semantic_tokens() {
        val mediaBadges = File(mainJavaDir, "com/liyifan/oneframe/ui/components/MediaBadges.kt")
        val code = syntaxOnly(mediaBadges)
        assertTrue(code.contains("trackColor: Color = appDesignPalette.surfaceSunken"))
        assertTrue(code.contains("progressColor: Color = appDesignPalette.accent"))
        assertTrue(code.contains("separatorColor: Color = AppTransparent"))
        assertTrue(code.contains("showSeparator: Boolean = false"))
    }
}
