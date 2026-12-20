/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/settings、ui/history、ui/favorites 源码与 strings_settings 中英资源；依赖主源码 SettingsPage 与 shouldRestoreSettingsOverviewFocus
[OUTPUT]: 导出 SettingsRound12GateTest（概览返回重聚焦纯规则矩阵；历史/收藏/设置输入模式翻转不重跑首焦与 Resume 补焦；选项读屏描述资源化模板、应用图标切换 liveRegion 与禁用可聚焦源码门禁，4 个用例）
[POS]: test/ui/settings 的第十二轮焦点与无障碍回归门禁。锁定触屏首按硬件键盘不抢焦点、返回概览重聚焦、选项描述中英模板化与图标切换焦点保留。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SettingsRound12GateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun rawSource(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .readText(Charsets.UTF_8)

    private fun codeOf(path: String): String = KotlinSourceScanner.maskNonCode(rawSource(path))

    private fun resource(relativePath: String): String {
        val candidates = listOf(
            File(workingDir, "src/main/res/$relativePath"),
            File(workingDir, "app/src/main/res/$relativePath"),
        )
        return candidates.first { it.isFile }.readText(Charsets.UTF_8)
    }

    @Test
    fun overview_return_focus_rule_only_restores_from_subpages_on_keyboard_input() {
        assertTrue(
            shouldRestoreSettingsOverviewFocus(
                previousPage = SettingsPage.APPEARANCE,
                currentPage = SettingsPage.OVERVIEW,
                inputEnabled = true,
            ),
        )
        assertFalse(
            "触屏返回不主动抢焦点",
            shouldRestoreSettingsOverviewFocus(
                previousPage = SettingsPage.APPEARANCE,
                currentPage = SettingsPage.OVERVIEW,
                inputEnabled = false,
            ),
        )
        assertFalse(
            "仍在二级页时不请求概览焦点",
            shouldRestoreSettingsOverviewFocus(
                previousPage = SettingsPage.APPEARANCE,
                currentPage = SettingsPage.PLAYBACK,
                inputEnabled = true,
            ),
        )
        assertFalse(
            "首次进入概览无前页时不额外请求",
            shouldRestoreSettingsOverviewFocus(
                previousPage = null,
                currentPage = SettingsPage.OVERVIEW,
                inputEnabled = true,
            ),
        )
        assertFalse(
            "概览内部重算不重复请求",
            shouldRestoreSettingsOverviewFocus(
                previousPage = SettingsPage.OVERVIEW,
                currentPage = SettingsPage.OVERVIEW,
                inputEnabled = true,
            ),
        )
    }

    @Test
    fun owned_screens_do_not_rerun_initial_or_resume_focus_on_input_mode_flip() {
        listOf(
            "ui/history/HistoryScreen.kt",
            "ui/favorites/FavoritesScreen.kt",
        ).forEach { path ->
            val code = codeOf(path)
            assertTrue(
                "$path 首焦 LaunchedEffect 仅以 isReady/key 为键，输入模式翻转不重跑",
                code.contains("LaunchedEffect(isReady, key)") &&
                    code.contains("currentEnabled") &&
                    !code.contains("LaunchedEffect(enabled, isReady, key)"),
            )
            assertTrue(
                "$path Resume 补焦不把输入模式作为 LifecycleResumeEffect 键",
                code.contains("LifecycleResumeEffect(Unit)") &&
                    code.contains("currentTelevisionOrKeyboardInput"),
            )
        }
        val settings = codeOf("ui/settings/SettingsScreen.kt")
        val settingsRaw = rawSource("ui/settings/SettingsScreen.kt")
        assertTrue(
            "设置页 Resume 与二级页首焦不再以输入模式为键",
            settings.contains("LifecycleResumeEffect(Unit)") &&
                settings.contains("LaunchedEffect(page, updateCardActionFocusable)") &&
                settings.contains("currentSubPageFocusEnabled"),
        )
        assertTrue(
            "设置页从概览进入分类返回时用访问轮次改变首焦 key 重新聚焦原分区入口",
            settingsRaw.contains("overviewFocusEpoch") &&
                settingsRaw.contains("key = \"\$overviewFocusTarget:\$overviewFocusEpoch\"") &&
                settingsRaw.contains("shouldRestoreSettingsOverviewFocus"),
        )
    }

    @Test
    fun option_content_descriptions_use_localized_template_without_hardcoded_colon() {
        listOf(
            "ui/settings/SettingsScreen.kt",
            "ui/settings/SettingsOverviewPage.kt",
            "ui/settings/SettingsAppearancePage.kt",
            "ui/settings/SettingsPlaybackPage.kt",
            "ui/settings/SettingsGesturesPage.kt",
            "ui/settings/SettingsSubtitlesPage.kt",
            "ui/settings/SettingsLibraryPage.kt",
            "ui/settings/SettingsUpdatesPage.kt",
            "ui/settings/SettingsAboutPage.kt",
            "ui/settings/SettingsComponents.kt",
            "ui/settings/SettingsThemeSection.kt",
            "ui/settings/SubtitleColorSection.kt",
            "ui/settings/SubtitlePositionSection.kt",
        ).forEach { path ->
            val stripped = KotlinSourceScanner.stripComments(rawSource(path))
            assertFalse("$path 不得在读屏描述中硬拼中文全角冒号", stripped.contains("："))
        }
        val optionsSource = listOf(
            "ui/settings/SettingsScreen.kt",
            "ui/settings/SettingsPlaybackPage.kt",
            "ui/settings/SettingsSubtitlesPage.kt",
        ).joinToString("\n") { rawSource(it) }
        assertTrue(
            "字幕大小/字幕背景选项描述均经资源模板拼装（播放速度范围已迁出软件设置）",
            Regex("""R\.string\.settings_option_content_description_format""")
                .findAll(optionsSource).count() >= 2,
        )
        val components = rawSource("ui/settings/SettingsComponents.kt")
        assertTrue(
            "语言与字号等选项描述均经资源模板拼装",
            components.contains("R.string.settings_option_content_description_format"),
        )
        assertTrue(
            "外观明暗模式选项描述经资源模板拼装",
            rawSource("ui/settings/SettingsThemeSection.kt")
                .contains("R.string.settings_option_content_description_format"),
        )
        listOf(
            "ui/settings/SubtitleColorSection.kt",
            "ui/settings/SubtitlePositionSection.kt",
        ).forEach { path ->
            assertTrue(
                "$path 选项描述经资源模板拼装",
                rawSource(path).contains("R.string.settings_option_content_description_format"),
            )
        }
        val zh = resource("values/strings_settings.xml")
        val en = resource("values-en/strings_settings.xml")
        assertTrue("中文选项描述模板使用全角冒号", zh.contains("<string name=\"settings_option_content_description_format\">%1\$s：%2\$s</string>"))
        assertTrue("英文选项描述模板使用半角冒号", en.contains("<string name=\"settings_option_content_description_format\">%1\$s: %2\$s</string>"))
    }

    @Test
    fun app_icon_switch_keeps_focusable_cards_and_announces_status_politely() {
        val components = rawSource("ui/settings/SettingsComponents.kt")
        val code = codeOf("ui/settings/SettingsComponents.kt")
        assertTrue(
            "应用图标切换状态经 liveRegion polite 播报 applying 与成功文案",
            code.contains("liveRegion = LiveRegionMode.Polite") &&
                components.contains("settings_app_icon_applying") &&
                components.contains("settings_app_icon_applied"),
        )
        assertTrue(
            "应用期间卡片保留可聚焦焦点节点并迁移/恢复焦点",
            code.contains("focusable(interactionSource = disabledFocusInteraction)") &&
                code.contains("appFocusRingForShape(") &&
                code.contains("focusRequester(focusRequester)") &&
                code.contains("withFrameNanos") &&
                code.contains("currentSelectedFocusRequester.requestFocus()") &&
                code.contains("focusManager.moveFocus(FocusDirection.Next)"),
        )
        assertTrue(
            "禁用外观仅用 textTertiary 与 borderSubtle，不再手写透明度",
            !components.contains(".alpha(if (enabled)") &&
                code.contains("focusRequester = cardFocusRequesters.getValue(style)"),
        )
        listOf("values/strings_settings.xml", "values-en/strings_settings.xml").forEach { path ->
            val xml = resource(path)
            assertTrue("$path 缺少应用图标切换中提示", xml.contains("\"settings_app_icon_applying\""))
            assertTrue("$path 缺少应用图标切换完成提示", xml.contains("\"settings_app_icon_applied\""))
        }
    }
}
