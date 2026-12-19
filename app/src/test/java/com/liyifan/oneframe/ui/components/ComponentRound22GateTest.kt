/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/components/AppTextButton.kt 与 ui/components/AppWindowInsets.kt
[OUTPUT]: 导出 ComponentRound22GateTest（AppTextButton 内容外层经 ProvideTextStyle 默认提供 labelLarge 且保留禁用色/触达/焦点环/语义、appSheetWindowInsets 底部 safeDrawing 排除 IME 并保留 TV 过扫描，2 个用例）
[POS]: test/ui/components 的第二十二轮验收修复门禁。锁定文本按钮默认字重跨页一致，并防止底部弹层在键盘弹出时被 contentWindowInsets 与 imePadding 双倍顶起。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ComponentRound22GateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun codeOf(path: String): String {
        val file = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        return KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
    }

    @Test
    fun text_button_provides_label_large_default_without_regressing_states() {
        val button = codeOf("ui/components/AppTextButton.kt")
        assertTrue(
            "AppTextButton 内容外层必须经 ProvideTextStyle 提供 AppTextStyles.label",
            button.contains("ProvideTextStyle(value = AppTextStyles.label) {"),
        )
        assertTrue(
            "ProvideTextStyle 必须包裹内容 Row，调用方显式 style 覆盖保持兼容",
            Regex(
                """ProvideTextStyle\(value = AppTextStyles\.label\)\s*\{\s*Row\(""",
            ).containsMatchIn(button),
        )
        assertTrue(
            "ProvideTextStyle 的写法与 AppButtons 一致使用 M3 ProvideTextStyle 导入",
            button.contains("import androidx.compose.material3.ProvideTextStyle"),
        )
        assertTrue(
            "AppTextButton 默认 ghost 视觉：accent 内容色、无底无描边、TAP 触觉、显式 colors 覆盖与 48dp 触控",
            button.contains("disabledContentColor = appDesignPalette.textTertiary") &&
                button.contains("contentColor = appDesignPalette.accent") &&
                button.contains("ButtonDefaults.textButtonColors(") &&
                button.contains("colors.disabledContainerColor") &&
                button.contains("colors.disabledContentColor") &&
                button.contains("minimumInteractiveComponentSize()") &&
                button.contains("indication = focusIndication") &&
                button.contains(".defaultMinSize(") &&
                button.contains("haptics.perform(HapticTier.TAP)") &&
                button.contains("content = content,"),
        )
        assertTrue(
            "AppTextButton 保留 Role.Button 语义与共享按压覆盖层",
            button.contains("role = Role.Button") &&
                button.contains("drawPressOverlay = true"),
        )
        assertFalse(
            "AppTextButton 不得回退到 Material3 TextButton 或 ripple",
            Regex("""\bTextButton\s*\(""").containsMatchIn(button) ||
                Regex("""(?i)\bripple\b|LocalRippleConfiguration|rememberRipple""").containsMatchIn(button),
        )
    }

    @Test
    fun sheet_insets_exclude_ime_and_keep_bottom_safe_area_with_tv_overscan() {
        val insets = codeOf("ui/components/AppWindowInsets.kt")
        val sheetStart = insets.indexOf("fun appSheetWindowInsets(")
        assertTrue("应找到 appSheetWindowInsets", sheetStart >= 0)
        val sheetBody = insets.substring(sheetStart)
        assertTrue(
            "appSheetWindowInsets 必须保留底部 safeDrawing 语义并排除 IME，避免与内容 imePadding 双倍避让",
            sheetBody.contains("WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)") &&
                sheetBody.contains(".exclude(WindowInsets.ime)"),
        )
        assertTrue(
            "appSheetWindowInsets 必须在排除 IME 后叠加上 TV 过扫描横向/纵向安全边距",
            sheetBody.contains(".union(televisionOverscanWindowInsets())"),
        )
        assertTrue(
            "AppWindowInsets.kt 必须导入 WindowInsets.ime 与 exclude",
            insets.contains("import androidx.compose.foundation.layout.exclude") &&
                insets.contains("import androidx.compose.foundation.layout.ime"),
        )
        assertFalse(
            "appSheetWindowInsets 仍不得混入顶部/横向 safeDrawing 或复用 appTopSafeInsets",
            sheetBody.contains("appTopSafeInsets") ||
                sheetBody.contains("WindowInsetsSides.Top") ||
                sheetBody.contains("WindowInsetsSides.Horizontal"),
        )
    }
}
