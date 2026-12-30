/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/theme/AppFocusIndication.kt 与 ui/theme/Theme.kt
[OUTPUT]: 导出 PressFeedbackPolicyTest（按压覆盖层 token 16% accent + 12% onAccent 与中性 10% 变体、共享 AppPressIndication 与各控件挂载边界门禁、AppFocusIndication 默认启用覆盖层与主题 LocalIndication 注入门禁，3 个用例）
[POS]: test/ui/theme 的按压反馈单一策略纯 JVM 单测。锁定全局唯一按压视觉为 AppFocusIndication/AppPressIndication 共享圆角覆盖层（16% accent + 12% onAccent，形状与控件自身一致），禁止整块变黑底色、自绘 surfaceSunken 按压块与 Material3 ripple。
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
            "共享按压覆盖层必须依次叠加 12% onAccent 与 16% accent 圆角矩形",
            indication.contains("private fun ContentDrawScope.drawAppPressOverlay(") &&
                indication.contains("color = onAccent.copy(alpha = AppFocusDefaults.PressOnAccentAlpha),") &&
                indication.contains("color = accent.copy(alpha = AppFocusDefaults.PressAccentAlpha),"),
        )
        assertTrue(
            "独立视觉盒指示 AppPressIndication 复用同一覆盖层绘制函数",
            indication.contains("class AppPressIndication(") &&
                indication.contains("private class AppPressIndicationNode(") &&
                indication.contains("fun rememberAppPressIndication(") &&
                Regex("""AppPressIndicationNode[\s\S]{0,3000}drawAppPressOverlay\(""").containsMatchIn(indication),
        )
        assertTrue(
            "底部导航等中性按压经 pressTintColor 绘制单层 10% 中性圆角覆盖层",
            indication.contains("fun rememberNeutralPressIndication(") &&
                indication.contains("pressTintColor = { currentNeutralPress }") &&
                indication.contains("color = tint().copy(alpha = AppFocusDefaults.NeutralPressAlpha),"),
        )
    }

    @Test
    fun all_controls_use_shared_press_layer_matching_their_own_shape() {
        val boundDirectly = listOf(
            "ui/components/AppCard.kt",
            "ui/components/AppClickableSurface.kt",
            "ui/components/AppTextButton.kt",
            "ui/components/MediaListRow.kt",
        )
        boundDirectly.forEach { path ->
            val code = codeOf(path)
            assertTrue(
                "$path 必须经共享 AppFocusIndication 启用 drawPressOverlay = true",
                code.contains("drawPressOverlay = true") && !code.contains("drawPressOverlay = false"),
            )
            assertTrue(
                "$path 不得切自绘按压底色或整块变黑",
                !code.contains("pressedColor") &&
                    !code.contains("pressedContainerColor") &&
                    !code.contains("OverlayControlPressed") &&
                    !code.contains("pressed -> palette.surfaceSunken"),
            )
        }
        val visualBoxBound = listOf(
            "ui/components/AppIconButton.kt",
            "ui/components/AppFocusIconButton.kt",
            "ui/components/AppButton.kt",
            "ui/components/AppButtons.kt",
            "ui/components/ChoiceChip.kt",
            "ui/components/FilterChips.kt",
            "ui/components/AppCheckbox.kt",
            "ui/components/AppRadio.kt",
            "ui/components/AppSwitch.kt",
            "ui/components/AppHudPill.kt",
        )
        visualBoxBound.forEach { path ->
            val code = codeOf(path)
            assertTrue(
                "$path 焦点环只画焦点，共享 AppPressIndication 铺在视觉盒上且与控件同形同界",
                code.contains("drawPressOverlay = false") &&
                    code.contains("rememberAppPressIndication(") &&
                    code.contains("indication = pressIndication") &&
                    !code.contains("pressedColor") &&
                    !code.contains("pressedContainerColor"),
            )
        }
        val forbidden = listOf("pressedColor", "pressedContainerColor", "OverlayControlPressed")
        val offenders = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .filter { file ->
                val path = KotlinSourceScanner.relativePath(file, mainJavaDir)
                path.startsWith("ui/")
            }
            .flatMap { file ->
                val path = KotlinSourceScanner.relativePath(file, mainJavaDir)
                val code = KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
                forbidden.filter { code.contains(it) }.map { "$path:$it" }
            }
        assertTrue("ui/ 不得残留整块底色替换式按压：$offenders", offenders.isEmpty())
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
        assertTrue(
            "AppPressIndication 同样只监听 Press/Release/Cancel，不重复绘制焦点环",
            indication.contains("private class AppPressIndicationNode(") &&
                indication.contains("is PressInteraction.Press ->") &&
                !indication.substring(
                    indication.indexOf("private class AppPressIndicationNode("),
                    indication.indexOf("private class AppFocusIndicationNode("),
                ).contains("drawFocusRing("),
        )
    }
}
