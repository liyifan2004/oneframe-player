/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；依赖主源码 ui.settings.appIconStyleGridColumns；读取 ui/settings 下 SettingsScreen.kt 与各 Settings*Page.kt、SettingsComponents.kt、SettingsMissingMediaSection.kt、SettingsBackupSection.kt、SubtitlePositionSection.kt、SubtitleColorSection.kt、PlayerOrientationSection.kt 与 strings_settings 中英资源
[OUTPUT]: 导出 SettingsRound18GateTest（概览行与二级页入口行统一 SettingsEntryRow、应用图标样式大字号单列纯规则与源码门禁、选项组标题到芯片间距统一 sectionHeaderGap、手势副标题去内部术语、返回迁移 PredictiveBackHandler 保留优先级、失效媒体与备份选择器外部启动守卫，共 6 个用例）
[POS]: test/ui/settings 的第十八轮验收回归门禁。锁定设置搜索关键词、入口行统一、大字号图标卡降单列、结果数播报、选项组间距、文案、预测性返回与外部 Activity 守卫的结构约束。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SettingsRound18GateTest {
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

    private fun stringValue(xml: String, name: String): String = Regex("""<string name="$name">([^<]*)</string>""").find(xml)?.groupValues?.get(1).orEmpty()

    @Test
    fun overview_and_secondary_entry_rows_share_single_settings_entry_row() {
        val components = rawSource("ui/settings/SettingsComponents.kt")
        val entryStart = components.indexOf("internal fun SettingsEntryRow(")
        val entryEnd = components.indexOf("@Composable", entryStart + 1)
        assertTrue("找不到 SettingsEntryRow 实现", entryStart >= 0 && entryEnd > entryStart)
        val entryRow = components.substring(entryStart, entryEnd)
        assertTrue(
            "入口行统一 56dp 最小高度、无前置图标、s20 RTL 镜像箭头与可传 modifier/horizontalPadding",
            entryRow.contains("heightIn(min = AppSettingsLayout.menuRowMinHeight)") &&
                entryRow.contains("modifier: Modifier = Modifier") &&
                entryRow.contains("horizontalPadding: Dp = AppSettingsLayout.entryRowPaddingHorizontal") &&
                !entryRow.contains("icon: ImageVector") &&
                !entryRow.contains("imageVector = icon") &&
                Regex("""imageVector = AppIcons\.ChevronRight,[\s\S]*?size\(AppIconSize\.s20\)[\s\S]*?scale\(scaleX = if \(isRtl\) -1f else 1f, scaleY = 1f\)""")
                    .containsMatchIn(entryRow) &&
                entryRow.contains("settingsSummaryMaxLines(LocalDensity.current.fontScale)"),
        )
        assertEquals(
            "SettingsEntryRow 被 Tags/Hidden/About 三个二级页入口复用",
            4,
            Regex("""SettingsEntryRow\(""").findAll(components).count(),
        )
        val screen = rawSource("ui/settings/SettingsOverviewPage.kt")
        val overviewBlock = screen
        assertTrue(
            "找不到概览页区块",
            overviewBlock.contains("internal fun LazyListScope.settingsOverviewItems("),
        )
        assertTrue(
            "概览页复用唯一 SettingsEntryRow 并引用 menuRow token，不得保留第二套概览行实现",
            Regex("""SettingsEntryRow\(""").findAll(overviewBlock).count() == 1 &&
                overviewBlock.contains("horizontalPadding = AppSettingsLayout.menuRowPaddingHorizontal") &&
                overviewBlock.contains("heightIn(min = AppSettingsLayout.menuRowMinHeight)") &&
                !screen.contains("SettingsCategoryRow"),
        )
    }

    @Test
    fun app_icon_style_grid_falls_back_to_single_column_for_large_font_scale() {
        assertEquals(3, appIconStyleGridColumns(1f))
        assertEquals(3, appIconStyleGridColumns(1.29f))
        assertEquals(1, appIconStyleGridColumns(1.3f))
        assertEquals(1, appIconStyleGridColumns(1.5f))
        assertEquals(1, appIconStyleGridColumns(2f))
        val components = rawSource("ui/settings/SettingsComponents.kt")
        val sectionStart = components.indexOf("internal fun AppIconStyleSection(")
        val cardStart = components.indexOf("private fun AppIconStyleCard(", sectionStart)
        val cardEnd = components.indexOf("private fun AppIconStylePreview(", cardStart)
        assertTrue("找不到 AppIconStyleSection 实现", sectionStart >= 0 && cardStart > sectionStart && cardEnd > cardStart)
        val section = components.substring(sectionStart, cardStart)
        val card = components.substring(cardStart, cardEnd)
        assertTrue(
            "图标样式网格按 appIconStyleGridColumns 在字体倍率 ≥1.3× 降为单列纵向堆叠",
            section.contains("appIconStyleGridColumns(LocalDensity.current.fontScale)") &&
                section.contains("if (singleColumn)") &&
                section.contains("Column(") &&
                section.contains("verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap)") &&
                section.contains("singleColumn = true") &&
                section.contains("height(IntrinsicSize.Max)") &&
                section.contains("Modifier.weight(1f).fillMaxHeight()"),
        )
        assertTrue(
            "单列大字号图标卡保持等高预览与不截断标签，多列同行继续等高",
            components.contains("AppIconStylePreview(") &&
                card.contains("if (singleColumn)") &&
                card.contains("Modifier.size(AppSize.IconPreviewSize)") &&
                card.contains("minLines = 2") &&
                card.contains("maxLines = 3") &&
                card.contains("fillMaxHeight()") &&
                card.contains("maxLines = 2"),
        )
    }

    @Test
    fun option_group_headers_share_section_header_gap_across_settings_pages() {
        val pageFiles = listOf(
            "ui/settings/SettingsScreen.kt",
            "ui/settings/SettingsOverviewPage.kt",
            "ui/settings/SettingsAppearancePage.kt",
            "ui/settings/SettingsPlaybackPage.kt",
            "ui/settings/SettingsGesturesPage.kt",
            "ui/settings/SettingsSubtitlesPage.kt",
            "ui/settings/SettingsLibraryPage.kt",
            "ui/settings/SettingsUpdatesPage.kt",
            "ui/settings/SettingsAboutPage.kt",
        )
        val screen = pageFiles.joinToString("\n") { rawSource(it) }
        assertFalse(
            "设置页选项组标题到 ChoiceChip 不得再混用 8dp 间距",
            screen.contains("Spacer(Modifier.height(Spacing.s8))"),
        )
        assertTrue(
            "设置页统一使用 AppSpacing.sectionHeaderGap 连接区块标题与选项芯片",
            Regex("""Spacer\(Modifier\.height\(AppSpacing\.sectionHeaderGap\)\)""")
                .findAll(screen).count() >= 5,
        )
        listOf(
            "ui/settings/SettingsComponents.kt",
            "ui/settings/SubtitlePositionSection.kt",
            "ui/settings/SubtitleColorSection.kt",
            "ui/settings/PlayerOrientationSection.kt",
        ).forEach { path ->
            val code = codeOf(path)
            assertTrue(
                "$path 选项组标题到芯片间距统一使用 AppSpacing.sectionHeaderGap",
                code.contains("Spacer(Modifier.height(AppSpacing.sectionHeaderGap))"),
            )
        }
    }

    @Test
    fun software_gestures_page_keeps_only_haptics_copy_in_both_locales() {
        val zh = resource("values/strings_settings.xml")
        val en = resource("values-en/strings_settings.xml")
        assertFalse("软件设置不再保留已迁移的手势页标题", zh.contains("name=\"settings_gestures_title\""))
        assertFalse("软件设置不再保留已迁移的手势页说明", zh.contains("name=\"settings_gestures_subtitle\""))
        assertFalse("英文软件设置不再保留已迁移的手势页标题", en.contains("name=\"settings_gestures_title\""))
        assertFalse("英文软件设置不再保留已迁移的手势页说明", en.contains("name=\"settings_gestures_subtitle\""))
        assertTrue("中文保留触觉反馈开关文案", stringValue(zh, "settings_gesture_haptics_title").isNotEmpty())
        assertTrue("英文保留触觉反馈开关文案", stringValue(en, "settings_gesture_haptics_title").isNotEmpty())
        val page = rawSource("ui/settings/PlayerGestureSettingsSection.kt")
        assertTrue(
            "软件设置手势区块只渲染触觉反馈开关",
            page.contains("R.string.settings_gesture_haptics_title") &&
                page.contains("SwitchRow(") &&
                !page.contains("settings_gesture_horizontal") &&
                !page.contains("settings_gesture_double_tap") &&
                !page.contains("settings_gesture_long_press"),
        )
    }

    @Test
    fun settings_return_uses_predictive_back_handler_with_existing_priority() {
        val raw = rawSource("ui/settings/SettingsScreen.kt")
        val code = codeOf("ui/settings/SettingsScreen.kt")
        assertTrue(
            "设置页返回经 AppNavigationBackHandler（带状态）在手势完成后调用 returnToOverview",
            raw.contains("import com.liyifan.oneframe.ui.components.AppNavigationBackHandler") &&
                raw.contains("import com.liyifan.oneframe.ui.components.rememberAppBackState") &&
                code.contains("AppNavigationBackHandler(") &&
                code.contains("enabled = page != SettingsPage.OVERVIEW") &&
                code.contains("state = backState") &&
                code.indexOf("returnToOverview()", code.indexOf("AppNavigationBackHandler(")) > code.indexOf("AppNavigationBackHandler("),
        )
        assertTrue(
            "不得保留旧 BackHandler 导入或调用",
            !raw.contains("import androidx.activity.compose.BackHandler") &&
                !Regex("""(?<!AppNavigation)(?<!Predictive)BackHandler\s*\(""").containsMatchIn(code),
        )
        assertTrue(
            "返回概览仍保留 lastFocusedSubPage 复位、overviewFocusEpoch 递增与页面切换优先级",
            code.contains("lastFocusedSubPage = null") &&
                code.contains("overviewFocusEpoch += 1") &&
                code.contains("page = SettingsPage.OVERVIEW"),
        )
    }

    @Test
    fun settings_return_follows_gesture_progress_with_seekable_transition() {
        val raw = rawSource("ui/settings/SettingsScreen.kt")
        val code = codeOf("ui/settings/SettingsScreen.kt")
        assertTrue(
            "设置页系统侧滑返回按 backGestureProgress 驱动 SeekableTransitionState 跟手过渡并支持取消回弹",
            raw.contains("import androidx.compose.animation.core.SeekableTransitionState") &&
                raw.contains("import com.liyifan.oneframe.ui.components.backGestureProgress") &&
                code.contains("val pageTransitionState = remember { SeekableTransitionState(page) }") &&
                code.contains("pageTransitionState.seekTo(") &&
                code.contains("targetState = SettingsPage.OVERVIEW") &&
                code.contains("backState.backGestureProgress") &&
                code.contains("onBackCancelled =") &&
                Regex("""pageTransitionState\.animateTo\(""").containsMatchIn(code) &&
                Regex("""pageTransition\.AnimatedContent\(""").containsMatchIn(code),
        )
    }

    @Test
    fun external_intent_guard_wraps_missing_media_settings_and_backup_pickers() {
        val missingRaw = rawSource("ui/settings/SettingsMissingMediaSection.kt")
        val missingCode = codeOf("ui/settings/SettingsMissingMediaSection.kt")
        val openSettingsStart = missingCode.indexOf("val onOpenSettings")
        val openSettingsEnd = missingCode.indexOf("LifecycleResumeEffect", openSettingsStart)
        assertTrue("找不到 onOpenSettings 实现", openSettingsStart >= 0 && openSettingsEnd > openSettingsStart)
        val openSettings = missingCode.substring(openSettingsStart, openSettingsEnd)
        assertTrue(
            "失效媒体打开应用详情设置必须经 markAppInitiatedExternalIntent 与 launchAppInitiatedExternalActivity(suppressPause = false) 守卫",
            openSettings.contains("markAppInitiatedExternalIntent(") &&
                openSettings.contains("launchAppInitiatedExternalActivity(suppressPause = false) {") &&
                openSettings.contains("context.startActivity(intent)") &&
                openSettings.contains("if (!launched)") &&
                !openSettings.contains("runCatching { context.startActivity(intent) }"),
        )
        assertTrue(missingRaw.contains("import com.liyifan.oneframe.ui.player.markAppInitiatedExternalIntent"))
        assertTrue(missingRaw.contains("import com.liyifan.oneframe.ui.player.launchAppInitiatedExternalActivity"))

        val backupRaw = rawSource("ui/settings/SettingsBackupSection.kt")
        val backupCode = codeOf("ui/settings/SettingsBackupSection.kt")
        val backupText = KotlinSourceScanner.stripComments(backupRaw)
        assertTrue(
            "备份 CreateDocument 契约经 markAppInitiatedExternalIntent 叠加 NO_USER_ACTION，导入 OpenDocument 复用 AppInitiatedOpenDocumentContract",
            backupCode.contains("SettingsBackupCreateDocumentContract") &&
                backupText.contains("ActivityResultContracts.CreateDocument(\"application/json\")") &&
                backupCode.contains("markAppInitiatedExternalIntent(super.createIntent(context, input))") &&
                Regex("""rememberLauncherForActivityResult\(\s*AppInitiatedOpenDocumentContract""")
                    .findAll(backupCode).count() == 2 &&
                Regex("""rememberLauncherForActivityResult\(\s*SettingsBackupCreateDocumentContract""")
                    .findAll(backupCode).count() == 2,
        )
        assertTrue(
            "设置导出/导入、媒体库导出/导入四处启动器均经 launchAppInitiatedExternalActivity 守卫",
            Regex("""launchAppInitiatedExternalActivity\s*\{""").findAll(backupCode).count() >= 4 &&
                backupText.contains("exportLauncher.launch(BACKUP_FILE_NAME)") &&
                backupText.contains("importLauncher.launch(arrayOf(\"*/*\"))") &&
                backupText.contains("libraryExportLauncher.launch(LIBRARY_BACKUP_FILE_NAME)") &&
                backupText.contains("libraryImportLauncher.launch(arrayOf(\"*/*\"))") &&
                !backupText.contains("runCatching { libraryExportLauncher.launch") &&
                !backupText.contains("runCatching { exportLauncher.launch") &&
                !backupText.contains("runCatching { importLauncher.launch") &&
                !backupText.contains("runCatching { libraryImportLauncher.launch"),
        )
        assertTrue(backupRaw.contains("import com.liyifan.oneframe.ui.player.AppInitiatedOpenDocumentContract"))
        assertTrue(backupRaw.contains("import com.liyifan.oneframe.ui.player.launchAppInitiatedExternalActivity"))
    }
}
