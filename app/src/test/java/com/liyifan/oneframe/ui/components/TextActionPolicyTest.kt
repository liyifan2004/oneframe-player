/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/components/AppButton.kt、ui/components/AppTextButton.kt 与 ui/ 下全部 AppTextButton 调用块
[OUTPUT]: 导出 TextActionPolicyTest（1 个用例：锁定可点按文字唯一视觉语言——accent 色 + label 字重 + 按压反馈与禁用 textTertiary，页面 AppTextButton 内容不得覆盖颜色与字阶）
[POS]: test/ui/components 的 G-04 可点按文字与纯文本区分规则门禁。可点按文字统一由 AppButton Ghost/Destructive 与 AppTextButton 渲染；纯文本不使用 accent 且无按压反馈。本门禁防止页面在 AppTextButton 内单独改文字色或字阶重新造成不一致。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TextActionPolicyTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun rawSource(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .readText(Charsets.UTF_8)

    private fun codeOf(path: String): String = KotlinSourceScanner.maskNonCode(rawSource(path))

    @Test
    fun tappable_text_uses_single_accent_label_press_language() {
        val button = codeOf("ui/components/AppButton.kt")
        assertTrue(
            "AppButton Ghost 使用 accent 文字，破坏性按钮使用 danger，禁用态使用 textTertiary",
            button.contains("AppButtonVariant.Ghost -> if (enabled || loading) palette.accent else palette.textTertiary") &&
                button.contains("AppButtonVariant.Destructive -> if (enabled || loading) palette.danger else palette.textTertiary") &&
                button.contains("style = AppTextStyles.label") &&
                button.contains("PRESSED_SCALE: Float = 0.98f") &&
                button.contains("HapticTier.TAP"),
        )
        val textButton = codeOf("ui/components/AppTextButton.kt")
        assertTrue(
            "AppTextButton 默认使用 accent 与禁用 textTertiary、label 字阶、0.98 按压与 TAP 触觉",
            textButton.contains("contentColor = appDesignPalette.accent") &&
                textButton.contains("disabledContentColor = appDesignPalette.textTertiary") &&
                textButton.contains("ProvideTextStyle(value = AppTextStyles.label)") &&
                textButton.contains("TEXT_BUTTON_PRESS_SCALE = 0.98f") &&
                textButton.contains("drawPressOverlay = true") &&
                textButton.contains("haptics.perform(HapticTier.TAP)") &&
                textButton.contains("role = Role.Button"),
        )
        val forbiddenOverride = Regex("""(?:^|[,(\\s])(color|style|fontWeight)\\s*=""")
        KotlinSourceScanner.kotlinSources(mainJavaDir)
            .filter { KotlinSourceScanner.relativePath(it, mainJavaDir).startsWith("ui/") }
            .forEach { file ->
                val relative = KotlinSourceScanner.relativePath(file, mainJavaDir)
                KotlinSourceScanner.callBlocks(file.readText(Charsets.UTF_8), "AppTextButton").forEach { block ->
                    assertFalse(
                        "$relative 的 AppTextButton 内容不得覆盖 color/style/fontWeight，统一由 AppTextButton 提供",
                        forbiddenOverride.containsMatchIn(block.text),
                    )
                }
            }
    }
}
