/*
[INPUT]: 依赖 JUnit 4、Compose ui.graphics.Color、domain（AppAccentId、AppThemeMode）、testing.KotlinSourceScanner、ui.theme（appDesignPalette、MediaOverlayTokens）与主源码 ui/player/PlayerGestureHud.kt、ui/player/PlayerGestureProgress.kt
[OUTPUT]: 导出 Q8GestureBubbleTest（G-22 手势信息气泡改用主题强调色实心背景 + onAccent 前景门禁：源码不得回退 scrimStrong/OverlayTextPrimary、3 模式 × 3 强调色 onAccent 对 accent 对比 ≥4.5:1、圆角沿用 AppRadii.pill、G-09 进度位置与 G-10 系统栏规则源码不回退，3 个用例）
[POS]: test/ui/player 的 Q8 反馈批次（G-22）源码与对比度门禁。锁定手势倍速/逐秒位移/双击累加气泡的主题强调色实心胶囊语言，并确保不破坏 G-09/G-10。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.ui.graphics.Color
import com.liyifan.oneframe.domain.AppAccentId
import com.liyifan.oneframe.domain.AppThemeMode
import com.liyifan.oneframe.testing.KotlinSourceScanner
import com.liyifan.oneframe.ui.theme.MediaOverlayTokens
import com.liyifan.oneframe.ui.theme.appDesignPalette
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.pow

class Q8GestureBubbleTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun source(relativePath: String): String {
        val file = File(mainJavaDir, "com/liyifan/oneframe/$relativePath")
        assertTrue("找不到源码：$relativePath", file.isFile)
        return KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
    }

    private fun relativeLuminance(color: Color): Double {
        fun channel(value: Float): Double {
            val linear = value.toDouble()
            return if (linear <= 0.04045) linear / 12.92 else ((linear + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
    }

    private fun contrast(foreground: Color, background: Color): Double {
        val first = relativeLuminance(foreground)
        val second = relativeLuminance(background)
        return (maxOf(first, second) + 0.05) / (minOf(first, second) + 0.05)
    }

    @Test
    fun gesture_status_bubble_uses_theme_accent_surface_and_on_accent_foreground() {
        val hud = source("ui/player/PlayerGestureHud.kt")
        val bubble = hud.substringAfter("private fun GestureStatusHud(")
        assertTrue(
            "手势信息气泡必须取主题强调色背景与 onAccent 前景",
            bubble.contains("val palette = appDesignPalette") &&
                bubble.contains("color = palette.accent") &&
                bubble.contains("contentColor = palette.onAccent") &&
                bubble.contains("color = palette.onAccent"),
        )
        assertTrue(
            "手势信息气泡圆角沿用设计系统 AppRadii.pill",
            bubble.contains("shape = AppRadii.pill"),
        )
        assertFalse(
            "手势信息气泡不得再回退 scrimStrong 深色遮罩底或白色前景",
            bubble.contains("MediaOverlayTokens.scrimStrong") ||
                bubble.contains("MediaOverlayTokens.OverlayTextPrimary") ||
                bubble.contains("scrimStrong"),
        )
        assertTrue(
            "手势气泡仍携带 PLAYER_GESTURE_BUBBLE_TAG 供位置测距与像素扫描",
            bubble.contains("PLAYER_GESTURE_BUBBLE_TAG"),
        )
    }

    @Test
    fun gesture_bubble_foreground_meets_wcag_aa_over_accent_in_all_appearances() {
        listOf(AppThemeMode.LIGHT, AppThemeMode.DARK, AppThemeMode.BLACK).forEach { mode ->
            AppAccentId.entries.forEach { accent ->
                val palette = appDesignPalette(mode, accent)
                val ratio = contrast(palette.onAccent, palette.accent)
                assertTrue(
                    "$mode/$accent 手势气泡 onAccent 对 accent 对比 ${"%.2f".format(ratio)} < 4.5",
                    ratio >= 4.5,
                )
                assertTrue("$mode/$accent 手势气泡背景必须为不透明实心强调色", palette.accent.alpha == 1f)
                assertFalse(
                    "$mode/$accent 手势气泡强调色不得等于 scrim 深色",
                    palette.accent == MediaOverlayTokens.scrimStrong,
                )
            }
        }
    }

    @Test
    fun g09_position_and_g10_system_bars_rules_remain_intact() {
        val progress = source("ui/player/PlayerGestureProgress.kt")
        assertTrue(
            "G-09 气泡仍按当前进度位置对齐并位于轨道顶上方 8dp",
            progress.contains("resolveGestureBubbleOffset(") &&
                progress.contains("clampSeekBubbleOffset(") &&
                progress.contains("trackTopPx - metrics.gapPx - metrics.bubbleHeightPx") &&
                progress.contains("AppSpacing.controlGap"),
        )
        val effects = source("ui/player/PlayerScreenEffects.kt")
        val hideRule = effects.substringAfter("val shouldHideSystemBars: Boolean")
            .substringBefore("val shouldAutoHideControls")
        assertTrue(
            "G-10 系统栏仍只在单击呼出控件且无手势进行时显示",
            hideRule.contains("(!controlsVisible || gestureInProgress)") &&
                !hideRule.contains("longPressHolding"),
        )
        val progressRules = source("ui/player/PlayerGestureProgress.kt")
        assertTrue(
            "G-10 手势进行中规则仍覆盖指针按下与全部手势相位",
            progressRules.contains("internal fun isGestureInProgress(") &&
                progressRules.contains("PlayerGestureUiState.Phase.SPEED_ADJUST") &&
                progressRules.contains("PlayerGestureUiState.Phase.VERTICAL_ADJUST"),
        )
    }
}
