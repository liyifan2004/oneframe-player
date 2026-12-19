/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/settings/SettingsComponents.kt 与 ui/components/AppSwitch.kt
[OUTPUT]: 导出 SettingsSwitchRowStructureTest（SwitchRow 复用 AppSwitch 48dp 热区并保持 52dp 行高与 item/caption 字阶，1 个用例）
[POS]: test/ui/settings 的开关行触控热区与控件收敛门禁。防止回退到 Material3 Switch 或字号层级漂移。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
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
        assertTrue(
            "SwitchRow 必须复用 W0 AppSwitch 并提供与标题一致的可访问名称",
            block.contains("AppSwitch(") &&
                block.contains("checked = checked") &&
                block.contains("onCheckedChange = onCheckedChange") &&
                block.contains("contentDescription = title"),
        )
        assertFalse(
            "SwitchRow 不得继续使用 Material3 Switch 或旧 appSwitchColors",
            Regex("""(?<!App)Switch\(""").containsMatchIn(block) ||
                block.contains("appSwitchColors()"),
        )
        assertFalse(
            "SwitchRow 不得在行内再嵌套 toggleable 导致双开关语义节点",
            block.contains(".toggleable("),
        )
        assertTrue(
            "SwitchRow 保持 52dp 最小行高并让 48dp 热区 AppSwitch 与垂直内边距共处",
            block.contains("heightIn(min = AppSettingsLayout.entryRowMinHeight)") &&
                block.contains(".padding(vertical = Spacing.s4)"),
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
