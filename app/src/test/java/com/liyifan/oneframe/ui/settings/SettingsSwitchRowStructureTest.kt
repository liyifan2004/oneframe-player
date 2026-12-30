/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/settings/SettingsComponents.kt 与 ui/components/AppSwitch.kt
[OUTPUT]: 导出 SettingsSwitchRowStructureTest（SwitchRow 行级 toggleable 包裹 padding 形成整行开关热区与唯一开关语义节点，AppSwitch 经 clearAndSetSemantics 清空语义并 focusProperties { canFocus = false } 不停靠焦点、select 档触觉与 item/caption 字阶，2 个用例）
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

    private fun switchRowBlock(): String {
        val source = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/settings/SettingsComponents.kt" }
            .readText(Charsets.UTF_8)
        val start = source.indexOf("internal fun SwitchRow(")
        val end = source.indexOf("@Composable", start + 1).let { if (it < 0) source.length else it }
        return source.substring(start, end)
    }

    @Test
    fun switch_row_restores_row_toggleable_touch_target_and_haptics() {
        val block = switchRowBlock()
        val heightIndex = block.indexOf("heightIn(min = AppSettingsLayout.entryRowMinHeight)")
        val toggleIndex = block.indexOf(".toggleable(")
        val paddingIndex = block.indexOf(".padding(contentPadding)")
        assertTrue(
            "SwitchRow 必须恢复行级 toggleable 且在 heightIn 之后、contentPadding 之前包裹整行热区（行铺满设置卡使按压层与卡片边界齐平）",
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
            "行点击走 SELECT 档触觉并调用外部回调",
            block.contains("val haptics = LocalAppHaptics.current") &&
                block.contains("haptics.perform(HapticTier.SELECT)") &&
                block.contains("onCheckedChange(nextChecked)"),
        )
    }

    @Test
    fun switch_row_inner_switch_is_visual_only_and_typography_matches_hierarchy() {
        val block = switchRowBlock()
        assertTrue(
            "AppSwitch 仍接收指针点击但经 clearAndSetSemantics 清空语义并 focusProperties { canFocus = false } 不停靠焦点且不暴露可访问名称",
            block.contains("clearAndSetSemantics { }") &&
                block.contains("focusProperties { canFocus = false }") &&
                block.contains("AppSwitch(") &&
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
