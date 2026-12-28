/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/theme/AppFocusIndication.kt 与 ui/theme/Theme.kt
[OUTPUT]: 导出 PressFeedbackPolicyTest（按压覆盖层 token 16% accent + 12% onAccent 与中性 10% 变体、自绘按压底色组件关闭指示层覆盖层、AppFocusIndication 默认启用覆盖层与主题 LocalIndication 注入门禁，3 个用例）
[POS]: test/ui/theme 的按压反馈单一策略纯 JVM 单测。锁定全局唯一按压视觉为 AppFocusIndication 圆角覆盖层，防止主题改回 Material3 ripple 或关闭覆盖层导致组件观感分裂。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.theme

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PressFeedbackPolicyTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun codeOf(path: String): String {
        val file = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        return KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
    }

    @Test
    fun press_overlay_tokens_are_shared_and_layered() {
        assertEquals(0.16f, AppFocusDefaults.PressAccentAlpha, 0f)
        assertEquals(0.12f, AppFocusDefaults.PressOnAccentAlpha, 0f)
        assertEquals(0.10f, AppFocusDefaults.NeutralPressAlpha, 0f)
        val indication = codeOf("ui/theme/AppFocusIndication.kt")
        assertTrue(
            "按压覆盖层必须依次叠加 12% onAccent 与 16% accent 圆角矩形",
            indication.contains("drawRoundRect(\n            color = onAccent.copy(alpha = AppFocusDefaults.PressOnAccentAlpha),") &&
                indication.contains("drawRoundRect(\n            color = accent.copy(alpha = AppFocusDefaults.PressAccentAlpha),"),
        )
        assertTrue(
            "底部导航等中性按压经 pressTintColor 绘制单层 10% 中性圆角覆盖层",
            indication.contains("fun rememberNeutralPressIndication(") &&
                indication.contains("pressTintColor = { currentNeutralPress }") &&
                indication.contains("color = tint().copy(alpha = AppFocusDefaults.NeutralPressAlpha),"),
        )
    }

    @Test
    fun pressed_background_components_disable_indication_overlay() {
        listOf(
            "ui/components/AppCard.kt",
            "ui/components/AppClickableSurface.kt",
            "ui/components/AppFocusIconButton.kt",
            "ui/components/AppIconButton.kt",
            "ui/components/MediaListRow.kt",
        ).forEach { path ->
            assertTrue(
                "$path 自绘按压底色时必须关闭指示层按压覆盖层，任一屏只保留一层按压反馈",
                codeOf(path).contains("drawPressOverlay = false"),
            )
        }
    }

    @Test
    fun theme_and_indication_default_to_overlay_not_ripple() {
        val indication = codeOf("ui/theme/AppFocusIndication.kt")
        assertTrue(
            "AppFocusIndication 默认 drawPressOverlay = true 且仅在收到 Press 时绘制覆盖层",
            indication.contains("drawPressOverlay: Boolean = true") &&
                indication.contains("if (drawPressOverlay && pressed)"),
        )
        val theme = codeOf("ui/theme/Theme.kt")
        assertTrue(
            "OneFrameTheme 向 LocalIndication 注入 drawPressOverlay = true 的 AppFocusIndication",
            theme.contains("LocalIndication provides focusIndication") &&
                theme.contains("drawPressOverlay = true"),
        )
        val ripplePattern = Regex("""(?i)\bripple\b|LocalRippleConfiguration|rememberRipple""")
        assertFalse("Theme 不得引入 Material3 ripple 配置", ripplePattern.containsMatchIn(theme))
    }
}
