/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/settings/SettingsComponents.kt 与 ui/components/AppSwitch.kt
[OUTPUT]: 导出 SettingsSwitchRowStructureTest（SwitchRow 行级 toggleable 包裹 padding 形成整行开关热区与唯一开关语义节点、AppSwitch 仅作视觉展示并清空语义、select 档触觉与 item/caption 字阶，1 个用例）
[POS]: test/ui/settings 的开关行触控热区与控件收敛门禁。防止回退到 Material3 Switch、丢失整行点击或出现嵌套双开关语义。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SettingsSwitchRowStructureTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    @Test
    fun switch_row_uses_app_switch_with_48dp_touch_target_and_hierarchy() {
        val source = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/settings/SettingsComponents.kt" }
            .readText(Charsets.UTF_8)
        val start = source.indexOf("internal fun SwitchRow(")
        val end = source.indexOf("@Composable", start + 1).let { if (it < 0) source.length else it }
        val block = source.substring(start, end)
        val heightIndex = block.indexOf("heightIn(min = AppSettingsLayout.entryRowMinHeight)")
        val toggleIndex = block.indexOf(".toggleable(")
        val paddingIndex = block.indexOf(".padding(vertical = Spacing.s4)")
        assertTrue(
            "SwitchRow 必须恢复行级 toggleable 且在 heightIn 之后、padding 之前包裹整行热区",
            heightIndex >= 0 && toggleIndex > heightIndex && paddingIndex > toggleIndex,
        )
        assertTrue(
            "行级 toggleable 必须是唯一开关语义节点并复用 Role.Switch 与回调",
            block.contains("value = checked") &&
                block.contains("role = Role.Switch") &&
                block.contains("onValueChange = handleCheckedChange") &&
                !Regex("""(?<!App)Switch\(""").containsMatchIn(block) &&
                !block.contains("appSwitchColors()"),
        )
        assertTrue(
            "行点击与开关视觉点击统一走 SELECT 档触觉并调用外部回调",
            block.contains("val haptics = LocalAppHaptics.current") &&
                block.contains("haptics.perform(HapticTier.SELECT)") &&
                block.contains("onCheckedChange(nextChecked)"),
        )
        assertTrue(
            "AppSwitch 仅作视觉展示，经 clearAndSetSemantics 清空语义且不暴露嵌套开关或可访问名称",
            Regex("""Box\(modifier = Modifier\.clearAndSetSemantics \{ \}\) \{[\s\S]*?AppSwitch\([\s\S]*?\)""")
                .containsMatchIn(block) &&
                !Regex("""AppSwitch\([\s\S]*?contentDescription""").containsMatchIn(block),
        )
        val appSwitch = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/components/AppSwitch.kt" }
            .readText(Charsets.UTF_8)
        assertTrue("AppSwitch 热区必须引用 48dp TouchTarget 且不小于 48dp", appSwitch.contains(".size(AppComponentTokens.TouchTarget)"))
        assertTrue(
            "SwitchRow 标题使用 item、说明使用 caption 且说明为 textSecondary",
            block.contains("style = AppTextStyles.item") &&
                block.contains("style = AppTextStyles.caption") &&
                block.contains("appDesignPalette.textSecondary"),
        )
    }
}
