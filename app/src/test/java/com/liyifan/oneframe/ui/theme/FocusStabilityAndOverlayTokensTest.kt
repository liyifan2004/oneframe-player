/*
[INPUT]: 依赖 JUnit 4、java.io.File、test/testing.KotlinSourceScanner、androidx.compose.ui.graphics.Color 与 ui.theme.MediaOverlayTokens；读取 ui/theme/AppFocusIndication.kt、ui/theme/Theme.kt
[OUTPUT]: 导出 FocusStabilityAndOverlayTokensTest（焦点环实例跨主题/输入模式动画稳定且节点绘制期读取动态颜色、新增播放器遮罩 token 透明度与纯白/遮罩合成底对比度门禁，2 个用例）
[POS]: test/ui/theme 的主题焦点环稳定性与播放器遮罩 token 纯 JVM 单测。防止 remember 键包含动画色导致节点重建丢焦点态，并锁定新增次级文字/遮罩 token 的对比度下限。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import androidx.compose.ui.graphics.Color
import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.pow

class FocusStabilityAndOverlayTokensTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun codeOf(path: String): String {
        val file = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        return KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
    }

    @Test
    fun focus_indication_updates_dynamic_colors_without_rebuilding_node() {
        val indication = codeOf("ui/theme/AppFocusIndication.kt")
        assertTrue(
            "rememberAppFocusIndication 必须经 rememberUpdatedState 提供动态 accent/onAccent",
            indication.contains("rememberUpdatedState(colors.accent)") &&
                indication.contains("rememberUpdatedState(colors.onAccent)") &&
                indication.contains("rememberUpdatedState(enhancedForTv)"),
        )
        assertTrue(
            "rememberAppFocusIndication 的 remember 键不得包含动画颜色，避免每帧重建节点丢焦点态",
            indication.contains("remember(cornerRadius, drawPressOverlay)") &&
                indication.contains("accentColor = { currentAccent }") &&
                indication.contains("onAccentColor = { currentOnAccent }"),
        )
        assertFalse(
            "rememberAppFocusIndication 不得再以 appColors 作为 remember 键",
            indication.contains("remember(colors"),
        )
        assertTrue(
            "AppFocusIndicationNode 必须在绘制期读取动态提供者",
            indication.contains("private data class AppFocusColors(") &&
                indication.contains("private val colors: AppFocusColors") &&
                indication.contains("val accent = colors.accent()") &&
                indication.contains("val onAccent = colors.onAccent()") &&
                indication.contains("val enhanced = enhancedForTv()"),
        )
        val theme = codeOf("ui/theme/Theme.kt")
        assertTrue(
            "OneFrameTheme 的 LocalIndication 实例必须跨主题切换保持稳定并经 rememberUpdatedState 更新颜色",
            theme.contains("val currentAccent by rememberUpdatedState(targetColors.accent)") &&
                theme.contains("val currentOnAccent by rememberUpdatedState(targetColors.onAccent)") &&
                theme.contains("val focusIndication = remember {") &&
                theme.contains("accentColor = { currentAccent }"),
        )
        assertFalse(
            "Theme 不得再按 targetColors accent 作为 remember 键重建焦点环实例",
            theme.contains("remember(targetColors.accent"),
        )
    }

    @Test
    fun new_player_overlay_tokens_have_required_alpha_and_contrast() {
        assertTrue("scrimSoft 必须为 40% 黑", kotlin.math.abs(MediaOverlayTokens.scrimSoft.alpha - 0.40f) < 0.002f)
        assertTrue("scrim 必须为 60% 黑", kotlin.math.abs(MediaOverlayTokens.scrim.alpha - 0.60f) < 0.002f)
        assertTrue("scrimStrong 必须为 78% 黑", kotlin.math.abs(MediaOverlayTokens.scrimStrong.alpha - 0.78f) < 0.002f)
        assertTrue("scrimDense 必须为 88% 黑", kotlin.math.abs(MediaOverlayTokens.scrimDense.alpha - 0.88f) < 0.002f)
        assertTrue(
            "四档黑遮罩 alpha 必须严格递增",
            MediaOverlayTokens.scrimSoft.alpha < MediaOverlayTokens.scrim.alpha &&
                MediaOverlayTokens.scrim.alpha < MediaOverlayTokens.scrimStrong.alpha &&
                MediaOverlayTokens.scrimStrong.alpha < MediaOverlayTokens.scrimDense.alpha,
        )
        assertTrue("overlayTextSoft 必须为 64% 白", kotlin.math.abs(MediaOverlayTokens.overlayTextSoft.alpha - 0.64f) < 0.002f)
        assertTrue("overlayText 必须为 88% 白", kotlin.math.abs(MediaOverlayTokens.overlayText.alpha - 0.88f) < 0.002f)
        assertTrue(
            "overlayText 必须高于 overlayTextSoft",
            MediaOverlayTokens.overlayText.alpha > MediaOverlayTokens.overlayTextSoft.alpha,
        )

        val bottomBarWorstBackdrop = blackScrimOver(Color.White, MediaOverlayTokens.scrimStrong.alpha)
        val softComposite = alphaOver(MediaOverlayTokens.overlayTextSoft, bottomBarWorstBackdrop)
        assertTrue(
            "overlayTextSoft 在最低 78% 黑底栏遮罩 + 纯白画面合成底上对比度必须 ≥4.5:1",
            contrast(softComposite, bottomBarWorstBackdrop) >= 4.5,
        )
        val scrimBackdrop = blackScrimOver(Color.White, MediaOverlayTokens.scrim.alpha)
        val textComposite = alphaOver(MediaOverlayTokens.overlayText, scrimBackdrop)
        assertTrue(
            "overlayText 在 60% 黑遮罩 + 纯白画面合成底上对比度必须 ≥4.5:1",
            contrast(textComposite, scrimBackdrop) >= 4.5,
        )
        listOf(
            "scrim" to MediaOverlayTokens.scrim,
            "scrimStrong" to MediaOverlayTokens.scrimStrong,
            "scrimDense" to MediaOverlayTokens.scrimDense,
        ).forEach { (name, scrim) ->
            val backdrop = blackScrimOver(Color.White, scrim.alpha)
            assertTrue(
                "$name 上 OverlayTextPrimary 对比度必须 ≥4.5:1",
                contrast(MediaOverlayTokens.OverlayTextPrimary, backdrop) >= 4.5,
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

    private fun blackScrimOver(base: Color, alpha: Float): Color = alphaOver(
        Color(red = 0f, green = 0f, blue = 0f, alpha = alpha),
        base,
    )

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
