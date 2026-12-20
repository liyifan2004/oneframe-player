/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/settings/SettingsComponents.kt、SettingsThemeSection.kt、AppearancePreviewParts.kt 及本包负责的全部 ui/update、ui/about、update 源码
[OUTPUT]: 导出 SettingsRound15GateTest（图标卡与主题卡选中描边动画 State 下沉绘制阶段读取、主题卡直接呈现选中态与勾选源码门禁、本包全部 tween 动画显式引用 MotionEasing 源码门禁，2 个用例）
[POS]: test/ui/settings 的第十五轮重组与动效回归门禁。锁定可选卡片切换选中时不在组合阶段读取动画 State、主题卡复用共享选中描边与勾选，且本包 tween 统一带缓动。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SettingsRound15GateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun codeOf(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .let { KotlinSourceScanner.maskNonCode(it.readText(Charsets.UTF_8)) }

    @Test
    fun selectable_card_border_animation_state_is_read_in_draw_phase_only() {
        val code = codeOf("ui/settings/SettingsComponents.kt")
        assertTrue(
            "selectableCardBorder 必须是返回 Modifier 的共享扩展并在绘制阶段读取动画 State",
            code.contains("internal fun Modifier.selectableCardBorder(") &&
                code.contains("val borderColor = animateColorAsState(") &&
                code.contains("val borderWidth = animateDpAsState(") &&
                code.contains("drawWithContent {") &&
                code.contains("color = borderColor.value") &&
                code.contains("strokeWidthPx = borderWidth.value.toPx()"),
        )
        assertFalse(
            "不得在组合阶段用 by 委托读取选中描边动画 State 导致每帧重组卡片",
            code.contains("by animateColorAsState(") || code.contains("by animateDpAsState("),
        )
        val start = code.indexOf("internal fun Modifier.selectableCardBorder(")
        val end = code.indexOf("private fun DrawScope.drawSelectableCardBorder", start)
        assertTrue("找不到 selectableCardBorder 实现块", start >= 0 && end > start)
        val block = code.substring(start, end)
        val drawLambdaStart = block.indexOf("drawWithContent {")
        assertTrue("绘制阶段 drawWithContent 必须在动画 State 读取之前声明", drawLambdaStart >= 0)
        val beforeDraw = block.substring(0, drawLambdaStart)
        assertFalse(
            "动画 State 的 value 不得在 drawWithContent 之外的组合代码读取",
            beforeDraw.contains("borderColor.value") || beforeDraw.contains("borderWidth.value"),
        )
        val components = codeOf("ui/settings/SettingsComponents.kt")
        val iconSection = components.substringAfter("internal fun AppIconStyleSection(")
        assertTrue(
            "图标样式卡继续经 selectableCardBorder 绘制选中描边",
            iconSection.contains("selectableCardBorder(selected = selected, shape = shape)"),
        )
        val themeCode = codeOf("ui/settings/SettingsThemeSection.kt")
        val previewPartsCode = codeOf("ui/settings/AppearancePreviewParts.kt")
        assertTrue(
            "主题卡复用共享选中描边与形状焦点环并以 RadioButton 语义呈现选中态",
            themeCode.contains("selectableCardBorder(selected = selected, shape = shape)") &&
                themeCode.contains("role = Role.RadioButton") &&
                themeCode.contains("rememberAppFocusIndicationForShape(shape)") &&
                previewPartsCode.contains("AppIcons.Check"),
        )
    }

    @Test
    fun owned_package_tween_animations_specify_motion_easing() {
        val ownedPrefixes = listOf(
            "ui/history/",
            "ui/favorites/",
            "ui/settings/",
            "ui/update/",
            "ui/about/",
            "update/",
        )
        val tweenCall = Regex("""\btween\s*\([^)]*\)""", RegexOption.DOT_MATCHES_ALL)
        val violations = KotlinSourceScanner.kotlinSources(mainJavaDir).flatMap { file ->
            val path = KotlinSourceScanner.relativePath(file, mainJavaDir)
            if (ownedPrefixes.none { path.startsWith(it) }) return@flatMap emptyList()
            val code = KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
            tweenCall.findAll(code).mapNotNull { match ->
                if (match.value.contains("easing = MotionEasing.")) {
                    null
                } else {
                    "$path: ${match.value.replace('\n', ' ').take(120)}"
                }
            }.toList()
        }
        assertTrue(
            "本包 tween 动画必须显式指定 MotionEasing：\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }
}
