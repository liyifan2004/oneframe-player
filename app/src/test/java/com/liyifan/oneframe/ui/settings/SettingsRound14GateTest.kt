/*
[INPUT]: 依赖 JUnit 4、java.io.File、test/testing.KotlinSourceScanner；读取 ui/settings 下 SettingsScreen.kt 与各 Settings*Page.kt、SettingsBackupSection.kt、SettingsBackupViewModel.kt、SettingsMissingMediaSection.kt、SettingsMissingMediaViewModel.kt、SettingsResetSection.kt、SettingsOperationEvent.kt、SettingsComponents.kt
[OUTPUT]: 导出 SettingsRound14GateTest（离开页面清空事件纯规则、备份与失效媒体经 ViewModel 作用域与状态流在旋转后继续、备份结果事件经全局 AppNoticeBus 投递并携带失败语气、设置 Lazy 列表每项 contentType、概览按三组单卡与发丝分割线渲染并复用 SettingsEntryRow、入口行摘要按 settingsSummaryMaxLines 常规单行/≥1.3× 两行、合并后媒体库页高级分区去嵌套并以分割线分层、并入播放页的通知状态行 FlowRow 换行、恢复按钮复用破坏性 AppButton、设置页按钮统一迁移 AppButton 且无旧 AppSecondaryButton、按 page 经 SaveableStateProvider 保留 LazyListState，10 个用例）
[POS]: test/ui/settings 的第十四轮旋转恢复与设计一致性源码门禁。锁定备份/清理任务不随组合取消、一次性结果不常驻、Lazy 列表稳定 contentType、概览三组分组标题与单行摘要、窄屏/大字号排版。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.settings

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SettingsRound14GateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun rawSource(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .readText(Charsets.UTF_8)

    private fun codeOf(path: String): String = KotlinSourceScanner.maskNonCode(rawSource(path))

    @Test
    fun only_non_configuration_dispose_clears_one_shot_settings_events() {
        assertTrue(shouldClearSettingsEventsOnDispose(activityChangingConfigurations = null))
        assertTrue(shouldClearSettingsEventsOnDispose(activityChangingConfigurations = false))
        assertFalse(
            "旋转（配置变更）期间不得清空未消费结果事件",
            shouldClearSettingsEventsOnDispose(activityChangingConfigurations = true),
        )
    }

    @Test
    fun backup_and_missing_media_operations_continue_in_viewmodel_scope_across_rotation() {
        listOf(
            "ui/settings/SettingsBackupSection.kt",
            "ui/settings/SettingsMissingMediaSection.kt",
        ).forEach { path ->
            val code = codeOf(path)
            assertFalse("$path 不得再用 rememberCoroutineScope 运行导入导出/扫描清理", code.contains("rememberCoroutineScope"))
            assertTrue("$path 必须从 ViewModel 收集状态", code.contains("collectAsStateWithLifecycle()"))
            assertTrue("$path 必须委托 ViewModel 清空/消费一次性事件", code.contains("shouldClearSettingsEventsOnDispose"))
        }
        val backupViewModel = codeOf("ui/settings/SettingsBackupViewModel.kt")
        assertTrue(
            "备份任务必须在 viewModelScope 与 IO 调度器执行并在完成后更新 busy 状态",
            backupViewModel.contains("viewModelScope.launch") &&
                backupViewModel.contains("withContext(ioDispatcher)") &&
                backupViewModel.contains("settingsBusy") &&
                backupViewModel.contains("libraryBusy") &&
                backupViewModel.contains("importInProgress") &&
                backupViewModel.contains("MutableStateFlow") &&
                backupViewModel.contains("throw cancelled"),
        )
        val missingViewModel = codeOf("ui/settings/SettingsMissingMediaViewModel.kt")
        assertTrue(
            "失效媒体扫描与清理必须在 viewModelScope 与 IO 调度器执行并保存 scanning/removing",
            missingViewModel.contains("viewModelScope.launch") &&
                missingViewModel.contains("withContext(ioDispatcher)") &&
                missingViewModel.contains("val scanning") &&
                missingViewModel.contains("val removing") &&
                missingViewModel.contains("MutableStateFlow") &&
                missingViewModel.contains("throw cancelled"),
        )
        val backupSection = codeOf("ui/settings/SettingsBackupSection.kt")
        assertTrue(
            "备份结果不再写入 rememberSaveable 常驻文本且展示完成后按事件 id 消费",
            !backupSection.contains("rememberSaveable") &&
                !backupSection.contains("backupMessage") &&
                backupSection.contains("consumeResultEvent") &&
                backupSection.contains("clearResultEvents"),
        )
        val components = codeOf("ui/settings/SettingsComponents.kt")
        assertFalse(
            "BackupSection 不再接收内联结果文本参数",
            Regex("""internal fun BackupSection\([^)]*message\s*:""").containsMatchIn(components),
        )
    }

    @Test
    fun settings_lazy_column_items_all_declare_content_type() {
        val screenFiles = listOf(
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
        val code = screenFiles.joinToString("\n") {
            KotlinSourceScanner.stripComments(rawSource(it))
        }
        val itemCalls = Regex("""\bitem\s*\(\s*key\s*=""").findAll(code).count()
        val typedCalls = Regex("\\bitem\\s*\\([^)]*contentType\\s*=\\s*\"[^\"]+\"").findAll(code).count()
        assertTrue("设置页应包含 Lazy 列表 item 声明", itemCalls >= 20)
        assertEquals("每个设置 Lazy 列表 item 都必须声明稳定 contentType", itemCalls, typedCalls)
    }

    @Test
    fun settings_overview_groups_render_single_cards_with_group_titles_and_dividers() {
        val block = rawSource("ui/settings/SettingsOverviewPage.kt")
        val screen = rawSource("ui/settings/SettingsScreen.kt")
        assertTrue(
            "找不到概览页区块",
            block.contains("internal fun LazyListScope.settingsOverviewItems("),
        )
        assertTrue(
            "概览必须经 settingsOverviewGroups 按任务频率分组渲染",
            block.contains("settingsOverviewGroups(includeUpdates = overview.includeUpdates)") &&
                screen.contains("includeUpdates = updateManager != null"),
        )
        assertTrue(
            "每组概览必须声明带 contentType 的 overview-group-{group} Lazy item",
            block.contains("key = \"overview-group-\${groupSpec.group.name}\"") &&
                block.contains("contentType = \"settings-category-group\""),
        )
        assertFalse(
            "概览不得为每个分类各建独立 Lazy item",
            block.contains("item(key = \"cat-"),
        )
        assertTrue(
            "概览分组复用唯一入口行 SettingsEntryRow，仅渲染一次且不再保留独立 SettingsCategoryRow 实现",
            Regex("""SettingsEntryRow\(""").findAll(block).count() == 1 &&
                !block.contains("SettingsCategoryRow("),
        )
        assertTrue(
            "分组标题使用 heading textPrimary 且上间距为 24dp 语义 token",
            block.contains("style = AppTextStyles.heading") &&
                block.contains("color = appDesignPalette.textPrimary") &&
                block.contains("padding(top = AppSpacing.sectionGap)") &&
                block.contains("heading()"),
        )
        assertTrue(
            "概览每组使用无内边距 SettingsCard，标题置于卡内并按标题文字起点内缩分割线",
            block.contains("SettingsCard(") &&
                block.contains("contentPadding = PaddingValues(Spacing.none)") &&
                block.contains("HorizontalDivider(") &&
                block.contains("color = appDesignPalette.borderHairline") &&
                block.contains("padding(start = AppSettingsLayout.dividerInsetWithLeadingIcon)"),
        )
    }

    @Test
    fun settings_summaries_follow_font_scale_line_policy() {
        assertEquals(1, settingsSummaryMaxLines(1f))
        assertEquals(1, settingsSummaryMaxLines(1.29f))
        assertEquals(2, settingsSummaryMaxLines(1.3f))
        assertEquals(2, settingsSummaryMaxLines(2f))
        val overview = rawSource("ui/settings/SettingsOverviewPage.kt")
        assertTrue(
            "概览页必须复用 SettingsEntryRow 作为唯一入口行实现",
            overview.contains("SettingsEntryRow(") && !overview.contains("SettingsCategoryRow("),
        )
        assertTrue(
            "概览分区入口通过 SettingsEntryRow 渲染并透传 56dp 最小高度与横向内边距 token",
            overview.contains("SettingsEntryRow("),
        )
        val components = rawSource("ui/settings/SettingsComponents.kt")
        val entryStart = components.indexOf("internal fun SettingsEntryRow(")
        val entryEnd = components.indexOf("@Composable", entryStart + 1)
        assertTrue("找不到 SettingsEntryRow 实现", entryStart >= 0 && entryEnd > entryStart)
        val entryRow = components.substring(entryStart, entryEnd)
        assertTrue(
            "SettingsEntryRow 摘要必须按字体倍率阈值单行或两行省略",
            entryRow.contains("settingsSummaryMaxLines(LocalDensity.current.fontScale)") &&
                Regex("""text = content\.subtitle,[\s\S]*?maxLines = summaryMaxLines,[\s\S]*?TextOverflow\.Ellipsis""")
                    .containsMatchIn(entryRow),
        )
    }

    @Test
    fun advanced_settings_flatten_long_press_and_separate_sections_with_hairline() {
        val raw = rawSource("ui/settings/SettingsLibraryPage.kt")
        val languageStart = raw.indexOf("item(key = \"language-card\"")
        val advancedStart = raw.indexOf("item(key = \"advanced-playback-card\"", languageStart)
        val advancedEnd = raw.indexOf("item(key = \"advanced-privacy-card\"", advancedStart)
        assertTrue("找不到高级设置语言卡与播放卡", languageStart >= 0 && advancedStart > languageStart && advancedEnd > advancedStart)
        val languageBlock = raw.substring(languageStart, advancedStart)
        assertTrue(
            "首选音轨与字幕两组必须在同卡内以 borderHairline 分割线分层",
            languageBlock.contains("HorizontalDivider(color = appDesignPalette.borderHairline)"),
        )
        val playbackBlock = raw.substring(advancedStart, advancedEnd)
        assertTrue(
            "长按倍速档位已迁移到播放设置面板，媒体库页高级播放卡只保留续播回退",
            playbackBlock.contains("R.string.settings_resume_rewind_title") &&
                playbackBlock.contains("SettingsCodec.RESUME_REWIND_OPTIONS") &&
                !playbackBlock.contains("LongPressInfoRow(") &&
                !playbackBlock.contains("settings_long_press_speed_title"),
        )
        assertFalse(
            "高级设置播放卡不得再嵌套 Surface 或额外底色子卡",
            playbackBlock.contains("Surface(") || playbackBlock.contains("surfaceElevated"),
        )
    }

    @Test
    fun notification_permission_row_wraps_with_flow_row_instead_of_squeezing_status() {
        val screen = rawSource("ui/settings/SettingsPlaybackPage.kt")
        val start = screen.indexOf("item(key = \"notification-permission-card\"")
        val end = screen.length
        assertTrue("找不到通知权限卡片", start >= 0 && end > start)
        val block = screen.substring(start, end)
        assertTrue("通知权限卡片必须使用 FlowRow 让状态与按钮自动换行", block.contains("FlowRow("))
        assertTrue("通知权限卡片保留状态文案 liveRegion 与打开设置按钮", block.contains("LiveRegionMode.Polite") && block.contains("settings_notification_open"))
        assertFalse("通知状态文案不得再用 weight(1f) 挤压或固定单排", block.contains(".weight(1f)"))
    }

    @Test
    fun reset_button_reuses_destructive_app_button() {
        val reset = codeOf("ui/settings/SettingsResetSection.kt")
        val buttons = KotlinSourceScanner.callBlocks(rawSource("ui/settings/SettingsResetSection.kt"), "AppButton")
            .filter { block -> block.text.contains("onReset") }
        assertTrue("恢复默认设置危险按钮必须复用 AppButton", buttons.size == 1)
        val button = buttons.single().text
        assertTrue("必须使用 destructive 变体保留危险外观", button.contains("variant = AppButtonVariant.Destructive"))
        assertTrue(
            "必须保留禁用/进行中状态与全宽",
            button.contains("options = AppButtonOptions(enabled = resetEnabled)") &&
                button.contains("fillMaxWidth()"),
        )
        assertTrue(
            "进行中必须保留 stateDescription 可访问状态描述",
            button.contains("stateDescription = resettingDescription"),
        )
        assertFalse(
            "恢复按钮不得再手写 BorderStroke 描边或覆写禁用色",
            reset.contains("BorderStroke") || reset.contains("borderSubtle"),
        )
    }

    @Test
    fun settings_pages_use_unified_app_button_and_drop_legacy_secondary_button() {
        val sources = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .filter { KotlinSourceScanner.relativePath(it, mainJavaDir).startsWith("ui/settings/") }
            .associate { file ->
                val path = KotlinSourceScanner.relativePath(file, mainJavaDir)
                path to file.readText(Charsets.UTF_8)
            }
        val legacy = sources.filterValues { source -> KotlinSourceScanner.maskNonCode(source).contains("AppSecondaryButton") }.keys
        assertTrue("设置页不得继续使用旧 AppSecondaryButton：$legacy", legacy.isEmpty())
        listOf(
            "ui/settings/SettingsComponents.kt" to 4,
            "ui/settings/SettingsCacheSection.kt" to 2,
            "ui/settings/SettingsMissingMediaSection.kt" to 3,
            "ui/settings/SettingsResetSection.kt" to 1,
            "ui/settings/SettingsPlaybackPage.kt" to 1,
        ).forEach { (path, expectedCalls) ->
            val code = KotlinSourceScanner.maskNonCode(sources.getValue(path))
            assertEquals("$path 迁移到 AppButton 的调用数", expectedCalls, Regex("""\bAppButton\(""").findAll(code).count())
        }
        assertTrue(sources.getValue("ui/settings/SettingsResetSection.kt").contains("variant = AppButtonVariant.Destructive"))
        assertTrue(sources.getValue("ui/settings/SettingsMissingMediaSection.kt").contains("variant = AppButtonVariant.Destructive"))
    }

    @Test
    fun settings_page_keeps_lazy_list_state_per_page_across_navigation() {
        val code = codeOf("ui/settings/SettingsScreen.kt")
        assertTrue(
            "设置页必须以 rememberSaveableStateHolder 为每个 page 保存并恢复滚动位置",
            code.contains("val listStateHolder = rememberSaveableStateHolder()") &&
                code.contains("listStateHolder.SaveableStateProvider(currentPage.name)") &&
                code.contains("val listState = rememberLazyListState()") &&
                code.contains("state = listState,"),
        )
        assertFalse(
            "AnimatedContent 内容内不得再创建二级页独立 rememberLazyListState 导致离开即销毁",
            code.contains("subPageListState") || code.contains("overviewListState"),
        )
    }
}
