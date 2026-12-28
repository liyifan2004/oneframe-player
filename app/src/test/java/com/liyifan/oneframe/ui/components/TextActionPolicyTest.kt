/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/components/AppButton.kt、ui/components/AppTextButton.kt 与 ui/ 下全部 AppTextButton 调用块
[OUTPUT]: 导出 TextActionPolicyTest（2 个用例：锁定可点按文字规则——accent 色 + 按压反馈，不规定字重维度，页面 AppTextButton 内容不得覆盖颜色；页面正文破坏性触发器使用 Neutral 中性文字按钮）
[POS]: test/ui/components 的 G-04 可点按文字与纯文本区分规则门禁。可点按文字 = 强调色 + 按压反馈（纯文本 = 正文或次级色且无按压反馈），页面正文破坏性触发器使用 Neutral 中性文字按钮，danger 仅保留规范豁免三处；本门禁防止页面在 AppTextButton 内单独改文字颜色重新造成不一致。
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
    fun tappable_text_uses_accent_and_press_feedback_without_weight_rule() {
        assertAppButtonTextColors()
        assertTextButtonUsesAccentAndPressFeedback()
        assertTextButtonBlocksDoNotOverrideColor()
    }

    @Test
    fun page_body_destructive_triggers_use_neutral_text_button() {
        listOf(
            "ui/home/HomeRails.kt" to "R.string.home_clear",
            "ui/history/HistoryExportAction.kt" to "R.string.history_clear_action",
            "ui/playbackhistory/PlaybackHistoryScreen.kt" to "R.string.playback_history_clear_action",
            "ui/home/NetworkMediaDialog.kt" to "R.string.home_network_clear_recent",
            "ui/settings/SettingsResetSection.kt" to "R.string.settings_reset_button",
            "ui/settings/SettingsMissingMediaSection.kt" to "R.string.settings_missing_media_remove_action",
        ).forEach { (path, resource) ->
            val blocks = KotlinSourceScanner.callBlocks(rawSource(path), "AppButton")
            assertTrue(
                "$path 页面正文破坏性触发器必须使用 AppButtonVariant.Neutral 中性文字按钮，不得使用 danger 红",
                blocks.any { block ->
                    block.text.contains(resource) && block.text.contains("AppButtonVariant.Neutral")
                },
            )
        }
    }

    private fun assertAppButtonTextColors() {
        val button = codeOf("ui/components/AppButton.kt")
        assertTrue(
            "AppButton Ghost 使用 accent 文字",
            button.contains("AppButtonVariant.Ghost -> palette.accent"),
        )
        assertTrue(
            "AppButton Neutral 使用中性 textSecondary 文字",
            button.contains("AppButtonVariant.Neutral -> palette.textSecondary"),
        )
        assertTrue(
            "AppButton Destructive 保留 danger 豁免并禁用回退 textTertiary",
            button.contains("AppButtonVariant.Destructive -> palette.danger") &&
                button.contains("palette.textTertiary") &&
                button.contains("PRESSED_SCALE: Float = 0.98f") &&
                button.contains("HapticTier.TAP"),
        )
    }

    private fun assertTextButtonUsesAccentAndPressFeedback() {
        val textButton = codeOf("ui/components/AppTextButton.kt")
        assertTrue(
            "AppTextButton 默认使用 accent 与禁用 textTertiary",
            textButton.contains("contentColor = appDesignPalette.accent") &&
                textButton.contains("disabledContentColor = appDesignPalette.textTertiary"),
        )
        assertTrue(
            "AppTextButton 具备 0.98 按压、按压覆盖层、TAP 触觉与 Role.Button",
            textButton.contains("TEXT_BUTTON_PRESS_SCALE = 0.98f") &&
                textButton.contains("drawPressOverlay = true") &&
                textButton.contains("haptics.perform(HapticTier.TAP)") &&
                textButton.contains("role = Role.Button"),
        )
    }

    private fun assertTextButtonBlocksDoNotOverrideColor() {
        val forbiddenColorOverride = Regex("""(?:^|[,(\\s])color\\s*=""")
        val files = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .filter { KotlinSourceScanner.relativePath(it, mainJavaDir).startsWith("ui/") }
        files.forEach { file ->
            val relative = KotlinSourceScanner.relativePath(file, mainJavaDir)
            KotlinSourceScanner.callBlocks(file.readText(Charsets.UTF_8), "AppTextButton").forEach { block ->
                assertFalse(
                    "$relative 的 AppTextButton 内容不得覆盖 color，可点按文字统一由组件提供 accent 颜色与按压反馈",
                    forbiddenColorOverride.containsMatchIn(block.text),
                )
            }
        }
    }
}
