/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/update/UpdatePrompt.kt 与 strings_update 中英资源
[OUTPUT]: 导出 UpdatePromptActionStyleTest（忽略版本确认经 AppConfirmSheet 且沿用既有文案资源、非破坏性确认、UpdatePrompt 不出现危险红 error、AppTextButton 内容不显式覆盖 labelLarge 样式或字重门禁，2 个用例）
[POS]: test/ui/update 的操作按钮配色与字体门禁。锁定忽略版本等可逆操作经 AppConfirmSheet 主色确认而非危险红破坏性确认，UpdatePrompt 内不出现 appColors.error，文本按钮排版统一由 AppTextButton 承担。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.update

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UpdatePromptActionStyleTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    @Test
    fun skip_confirm_uses_confirm_sheet_without_destructive_error_red() {
        val source = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/update/UpdatePrompt.kt" }
            .readText(Charsets.UTF_8)
        val code = KotlinSourceScanner.maskNonCode(source)
        val skipBlock = KotlinSourceScanner.callBlocks(source, "AppConfirmSheet")
            .firstOrNull { block -> block.text.contains("updateManager.skipCurrentVersion()") }
        assertTrue("必须找到忽略版本确认弹层", skipBlock != null)
        assertTrue(
            "忽略版本确认必须经 AppConfirmSheet 并沿用既有确认文案资源",
            skipBlock!!.text.contains("AppConfirmSheetTexts(") &&
                skipBlock.text.contains("R.string.update_skip_confirm_title") &&
                skipBlock.text.contains("R.string.update_skip_confirm_message") &&
                skipBlock.text.contains("R.string.update_skip_confirm_action") &&
                skipBlock.text.contains("R.string.update_cancel"),
        )
        assertFalse(
            "忽略版本确认是可逆操作，不得设为破坏性确认",
            Regex("""AppConfirmSheetOptions\(\s*(destructive\s*=\s*)?true""")
                .containsMatchIn(skipBlock.text) ||
                skipBlock.text.contains("AppButtonVariant.Destructive"),
        )
        assertFalse(
            "忽略版本确认不得再使用居中 AppAlertDialog",
            skipBlock.text.contains("AppAlertDialog("),
        )
        assertFalse(
            "UpdatePrompt 内的操作均为可逆或中性操作，不得再引用 appColors.error 危险红",
            code.contains("appColors.error"),
        )
        val resDir = listOf(
            File(workingDir, "src/main/res"),
            File(workingDir, "app/src/main/res"),
        ).first { File(it, "values/strings_update.xml").isFile }
        val zh = File(resDir, "values/strings_update.xml").readText(Charsets.UTF_8)
        val en = File(resDir, "values-en/strings_update.xml").readText(Charsets.UTF_8)
        assertTrue("中文忽略确认按钮应为可逆措辞「忽略」而非删除", zh.contains("<string name=\"update_skip_confirm_action\">忽略</string>"))
        assertTrue("英文忽略确认按钮应为可逆措辞 Skip", en.contains("<string name=\"update_skip_confirm_action\">Skip</string>"))
    }

    @Test
    fun text_buttons_delegate_label_typography_to_app_text_button() {
        val source = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/update/UpdatePrompt.kt" }
            .readText(Charsets.UTF_8)
        val blocks = KotlinSourceScanner.callBlocks(source, "AppTextButton")
        assertTrue("必须扫描到 UpdatePrompt 内的文本按钮", blocks.isNotEmpty())
        blocks.forEach { block ->
            assertFalse(
                "文本按钮内容不得显式覆盖 labelLarge 或 fontStyle 字重",
                Regex("""\b(labelLarge|fontWeight)\b""").containsMatchIn(block.text),
            )
            assertFalse(
                "文本按钮内容 Text 不得显式设置标签层级 style，由 AppTextButton 统一提供",
                Regex("""style\s*=\s*MaterialTheme\.typography\.label""").containsMatchIn(block.text),
            )
        }
    }
}
