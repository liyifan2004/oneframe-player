/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing/KotlinSourceScanner；读取 ui/history/HistoryScreen.kt、HistoryMediaItemRow.kt、HistoryRowMenu.kt、HistoryViewModel.kt、HistoryExportAction.kt、HistoryFilterControls.kt、HistoryDateHeader.kt 与 strings_history / strings_w2_history 中英资源
[OUTPUT]: 导出 HistoryUxRegressionTest（历史摘要与筛选移入 LazyColumn 头部、破坏性清空先确认、可逆行操作不弹确认框且行菜单拆分为移出历史与重置观看进度（RotateCcw/CheckCircle/HistoryMenuItemTone.DESTRUCTIVE/ACCENT/AppIconButton hint 说明）、日期分组标题 AppTextStyles.heading 与 caption 计数及 heading 语义与大字号条数下移独占一行、全部历史被隐藏空态（仅隐藏且已播放条目计数）与跳转隐藏媒体页、顶栏清空/导出改为 AppButton Ghost 文字按钮且导出经全局提示、历史页使用 undoRepository.perform 与全局提示无私有 Snackbar 通道、错误态采用 EmptyState 默认中性样式与 appDesignPalette、空态唯一救援按钮统一 AppButton、筛选行 FlowRow 换行及中英资源键源码门禁，9 个用例）
[POS]: test/ui/history 的交互与无障碍回归门禁。锁定头部可滚动、可逆操作直达执行并由全局撤销兜底、行菜单图标语义与文案差异、日期分组与区块标题层级一致、错误态采用 EmptyState 默认中性样式、空态主按钮与筛选 FlowRow 换行及新提示资源完整。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.history

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HistoryUxRegressionTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun source(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .readText(Charsets.UTF_8)

    private fun resource(relativePath: String): String {
        val candidates = listOf(
            File(workingDir, "src/main/res/$relativePath"),
            File(workingDir, "app/src/main/res/$relativePath"),
        )
        return candidates.first { it.isFile }.readText(Charsets.UTF_8)
    }

    @Test
    fun history_headers_scroll_and_reversible_actions_execute_without_confirm_dialogs() {
        val screen = source("ui/history/HistoryScreen.kt")
        val row = source("ui/history/HistoryMediaItemRow.kt")
        val menu = source("ui/history/HistoryRowMenu.kt")
        val viewModel = source("ui/history/HistoryViewModel.kt")
        assertHistoryHeaderScrollsInList(screen)
        assertHistoryClearExecutesWithoutDialog(screen)
        assertHistoryRowActionsExecuteWithoutDialog(row)
        assertHistoryRowFavoriteIndicator(row)
        assertHistoryRowMenuActions(menu)
        assertHistoryViewModelUsesUndoTransaction(viewModel)
    }

    private fun assertHistoryHeaderScrollsInList(screen: String) {
        assertTrue(
            "统计摘要与筛选芯片必须移入 LazyColumn 头部避免 200% 横屏挤占列表",
            screen.contains("item(key = \"history-header\", contentType = \"history-header\")") &&
                screen.contains("header = headerContent"),
        )
    }

    private fun assertHistoryClearExecutesWithoutDialog(screen: String) {
        assertTrue(
            "清空历史属破坏性操作，必须先经 AppConfirmSheet 确认弹层确认再执行并保留全局撤销提示",
            screen.contains("onClearHistory = { showClearConfirm = true }") &&
                screen.contains("onClearRequest = onClearHistory") &&
                screen.contains("AppConfirmSheet(") &&
                screen.contains("R.string.history_clear_dialog_title") &&
                !screen.contains("AppAlertDialog") &&
                screen.contains("viewModel.clearHistory()"),
        )
    }

    private fun assertHistoryRowActionsExecuteWithoutDialog(row: String) {
        assertTrue(
            "标记已播完与重置进度直接回调 ViewModel，行层不得保留确认弹窗与确认文案",
            row.contains("onMarkWatched = onMarkWatched") &&
                row.contains("onResetProgress = onResetProgress") &&
                !row.contains("AppAlertDialog") &&
                !row.contains("showMarkWatchedConfirm") &&
                !row.contains("showResetConfirm") &&
                !row.contains("history_reset_progress_dialog_title"),
        )
    }

    private fun assertHistoryRowFavoriteIndicator(row: String) {
        assertTrue(
            "行标题在收藏时显示星标",
            row.contains("imageVector = AppIcons.Star") &&
                row.contains("R.string.history_favorite_indicator"),
        )
    }

    private fun assertHistoryRowMenuActions(menu: String) {
        assertTrue(
            "行菜单拆分出移出历史与重置观看进度两个独立项并使用新图标语义、语气枚举与 hint 说明",
            menu.contains("R.string.history_action_remove_from_history") &&
                menu.contains("R.string.history_action_reset_progress") &&
                menu.contains("AppIcons.RotateCcw") &&
                menu.contains("AppIcons.CheckCircle") &&
                !menu.contains("AppIcons.Replay") &&
                menu.contains("HistoryMenuItemTone.DESTRUCTIVE") &&
                menu.contains("HistoryMenuItemTone.ACCENT") &&
                menu.contains("AppIconButton(") &&
                menu.contains("hint = moreActionsLabel") &&
                !menu.contains("iconSize ="),
        )
    }

    private fun assertHistoryViewModelUsesUndoTransaction(viewModel: String) {
        assertTrue(
            "未播完进度与收藏行为保持撤销事务与全局提示",
            viewModel.contains("undoRepository.perform(") &&
                viewModel.contains("captureUpdated(UndoTable.MEDIA_ITEMS"),
        )
    }

    @Test
    fun history_date_header_uses_design_typography_with_heading_semantics() {
        val header = source("ui/history/HistoryDateHeader.kt")
        assertHistoryDateHeaderHeadingStyle(header)
        assertHistoryDateHeaderCountStyle(header)
        assertHistoryDateHeaderCountStacking(header)
        assertHistoryDateHeaderFontScaleDecision()
    }

    private fun assertHistoryDateHeaderHeadingStyle(header: String) {
        assertTrue(
            "日期分组标题使用 AppTextStyles.heading 与 textPrimary 并保留 heading 语义、日期允许两行省略",
            header.contains("style = AppTextStyles.heading") &&
                header.contains("color = palette.textPrimary") &&
                header.contains("heading()") &&
                header.contains("maxLines = HISTORY_DATE_HEADER_MAX_LABEL_LINES") &&
                header.contains("HISTORY_DATE_HEADER_MAX_LABEL_LINES = 2") &&
                header.contains("TextOverflow.Ellipsis"),
        )
    }

    private fun assertHistoryDateHeaderCountStyle(header: String) {
        assertTrue(
            "日期计数使用 caption 等宽数字与 textSecondary，大字号经 Column 下移独占一行",
            header.contains("style = AppTextStyles.caption.tabular()") &&
                header.contains("color = palette.textSecondary") &&
                header.contains("fun shouldStackHistoryDateHeaderCount(fontScale: Float): Boolean") &&
                header.contains("fontScale >= HISTORY_DATE_HEADER_STACK_FONT_SCALE") &&
                header.contains("HISTORY_DATE_HEADER_STACK_FONT_SCALE = 1.3f"),
        )
    }

    private fun assertHistoryDateHeaderCountStacking(header: String) {
        assertTrue(
            "日期计数使用 caption 等宽数字与 textSecondary，大字号经 Column 下移独占一行",
            header.contains("if (stackCount) {") &&
                header.contains("Column(") &&
                header.contains("HISTORY_DATE_HEADER_MAX_COUNT_LINES = 2") &&
                header.contains("shouldStackHistoryDateHeaderCount(LocalDensity.current.fontScale)"),
        )
    }

    private fun assertHistoryDateHeaderFontScaleDecision() {
        assertTrue("1.0× 与 1.29× 保持同行", !shouldStackHistoryDateHeaderCount(1.0f) && !shouldStackHistoryDateHeaderCount(1.29f))
        assertTrue("1.3× 与 2.0× 下移独占一行", shouldStackHistoryDateHeaderCount(1.3f) && shouldStackHistoryDateHeaderCount(2.0f))
    }

    @Test
    fun history_hidden_empty_state_opens_hidden_media_and_has_copy() {
        val screen = source("ui/history/HistoryScreen.kt")
        val viewModel = source("ui/history/HistoryViewModel.kt")
        assertTrue(
            "全部历史对应媒体被隐藏时展示隐藏说明与前往隐藏媒体主按钮",
            screen.contains("state.hiddenCount") &&
                screen.contains("R.string.history_hidden_empty_title") &&
                screen.contains("R.plurals.history_hidden_empty_description") &&
                screen.contains("R.string.history_hidden_empty_open_hidden") &&
                screen.contains("onClick = onOpenHidden"),
        )
        assertTrue(
            "历史隐藏计数仅统计隐藏且 lastPlayedAt 大于 0 的条目，不使用全库隐藏计数",
            viewModel.contains("repository.observeHiddenItems()") &&
                viewModel.contains("(item.lastPlayedAt ?: 0L) > 0L") &&
                !viewModel.contains("observeHiddenCount"),
        )
        val nav = source("ui/navigation/AppNavHost.kt")
        assertTrue(
            "AppNavHost 为历史路由注入隐藏媒体页跳转",
            nav.contains("HistoryRoute(") &&
                nav.contains("onOpenHidden = { navController.navigate(Routes.HIDDEN) }"),
        )
        listOf("values" to "values/strings_history.xml", "values-en" to "values-en/strings_history.xml")
            .forEach { (locale, path) ->
                val xml = resource(path)
                listOf(
                    "history_hidden_empty_title",
                    "history_hidden_empty_description",
                    "history_hidden_empty_open_hidden",
                ).forEach { key ->
                    assertTrue("$locale 缺少 $key", xml.contains("\"$key\""))
                }
            }
        val zh = resource("values/strings_history.xml")
        val en = resource("values-en/strings_history.xml")
        assertTrue("中文说明隐藏媒体恢复路径", zh.contains("隐藏的媒体"))
        assertTrue("英文说明隐藏媒体恢复路径", en.contains("Hidden media"))
    }

    @Test
    fun history_top_bar_uses_text_buttons_and_global_notice_for_export() {
        val exportAction = source("ui/history/HistoryExportAction.kt")
        assertTrue(
            "顶栏清空与导出使用 AppButton Ghost 文字按钮并移除图标按钮与 Snackbar 队列",
            exportAction.contains("R.string.history_clear_action") &&
                exportAction.contains("R.string.history_export_action") &&
                exportAction.contains("AppButtonVariant.Ghost") &&
                exportAction.contains("AppButtonVariant.Neutral") &&
                exportAction.contains("AppButton(") &&
                !exportAction.contains("AppFocusIconButton(") &&
                !exportAction.contains("AppIcons.FileDownload") &&
                !exportAction.contains("SnackbarHostState") &&
                !exportAction.contains("Channel<"),
        )
        assertTrue(
            "导出结果经 LocalAppNoticeController 投递全局提示",
            exportAction.contains("LocalAppNoticeController.current") &&
                exportAction.contains("AppNotice.plain(") &&
                exportAction.contains("stateDescription = exportStateDescription"),
        )
    }

    @Test
    fun history_uses_undo_repository_and_global_notice_without_private_snackbar_loop() {
        val screen = source("ui/history/HistoryScreen.kt")
        val viewModel = source("ui/history/HistoryViewModel.kt")
        assertTrue(
            "历史页不得再持有 Snackbar 宿主或收集页面消息流",
            !screen.contains("SnackbarHostState") &&
                !screen.contains("AppUndoSnackbarHost") &&
                !screen.contains("showAppUndoSnackbar") &&
                !screen.contains("snackbarHostState") &&
                !screen.contains("viewModel.messages") &&
                !screen.contains("AppSnackbarHost("),
        )
        assertTrue(
            "历史 ViewModel 撤销全部经 UndoRepository.perform 且提示默认走 AppNoticeBus",
            viewModel.contains("undoRepository.perform(") &&
                viewModel.contains("AppNoticeBus::post") &&
                viewModel.contains("noticeSink(AppNotice.plain(") &&
                !viewModel.contains("HistoryUndoSlot") &&
                !viewModel.contains("HistoryMessage"),
        )
        assertFalse(
            "旧 HistoryMessages.kt 页面消息模型必须删除",
            File(mainJavaDir, "com/liyifan/oneframe/ui/history/HistoryMessages.kt").exists(),
        )
    }

    @Test
    fun history_error_state_uses_neutral_empty_state_style_and_design_palette() {
        val screen = source("ui/history/HistoryScreen.kt")
        assertTrue(
            "历史错误态保留 ErrorOutline 图标",
            screen.contains("AppIcons.ErrorOutline"),
        )
        assertFalse(
            "历史错误态不得再使用红色 errorContainerColor 图标容器",
            screen.contains("errorContainerColor"),
        )
        assertFalse(
            "历史错误态不得再使用 onErrorContainer 红色图标前景",
            screen.contains("onErrorContainer"),
        )
        assertFalse(
            "历史错误态不得绕过语义 token 使用 MaterialTheme.colorScheme.errorContainer",
            screen.contains("MaterialTheme.colorScheme.errorContainer"),
        )
        assertFalse(
            "历史页不得保留旧 appColors 访问器",
            screen.contains("appColors."),
        )
        assertTrue(
            "历史页使用新设计色板 appDesignPalette",
            screen.contains("appDesignPalette"),
        )
    }

    @Test
    fun history_empty_states_use_primary_button_for_single_rescue_action() {
        val screen = source("ui/history/HistoryScreen.kt")
        assertFalse(
            "历史页单按钮空态与错误态不得使用 AppSecondaryButton",
            screen.contains("AppSecondaryButton"),
        )
        assertFalse(
            "历史页空态与错误态不再使用旧 AppPrimaryButton",
            screen.contains("AppPrimaryButton"),
        )
        listOf(
            "history_retry",
            "history_back_to_library",
            "history_view_all",
        ).forEach { key ->
            assertTrue(
                "历史页空态救援动作 $key 必须使用 AppButton 主按钮",
                Regex("""AppButton\(\s*text = stringResource\(R\.string\.$key\)""")
                    .containsMatchIn(screen),
            )
        }
    }

    @Test
    fun history_filter_chips_wrap_with_flow_row() {
        val controls = source("ui/history/HistoryFilterControls.kt")
        assertTrue(
            "历史筛选类型芯片改为 FlowRow 换行并保留单选分组与共享标签筛选",
            Regex("""\bFlowRow\(""").findAll(controls).count() >= 2 &&
                controls.contains(".selectableGroup()") &&
                controls.contains("ChoiceChip(") &&
                controls.contains("TagFilterChip("),
        )
        assertFalse(
            "历史筛选行不得再使用单行横向滚动",
            controls.contains("horizontalScroll"),
        )
    }

    @Test
    fun history_strings_cover_actions_undo_summaries_and_watched_terminology() {
        listOf(
            "values" to Pair("values/strings_history.xml", "values/strings_w2_history.xml"),
            "values-en" to Pair("values-en/strings_history.xml", "values-en/strings_w2_history.xml"),
        ).forEach { (locale, paths) ->
            val legacyXml = resource(paths.first)
            val newXml = resource(paths.second)
            listOf(
                "history_favorite_indicator",
                "history_message_favorited_format",
                "history_message_unfavorited_format",
                "history_message_remove_failed",
                "history_message_hide_failed",
                "history_message_clear_failed",
                "history_row_meta_format",
            ).forEach { key ->
                assertTrue("$locale 缺少 $key", legacyXml.contains("\"$key\""))
            }
            listOf(
                "history_export_action",
                "history_action_remove_from_history",
                "history_action_reset_progress",
                "history_undo_summary_clear",
                "history_undo_summary_removed_format",
                "history_undo_summary_hidden_format",
                "history_undo_summary_mark_watched_format",
                "history_undo_summary_reset_progress_format",
            ).forEach { key ->
                assertTrue("$locale 缺少新提示资源 $key", newXml.contains("\"$key\""))
            }
        }
        val zhLegacy = resource("values/strings_history.xml")
        val enLegacy = resource("values-en/strings_history.xml")
        val zhNew = resource("values/strings_w2_history.xml")
        assertFalse("历史文案不得再使用旧术语已看完", zhLegacy.contains("已看完") || zhNew.contains("已看完"))
        assertTrue("中文历史未播完进度文案使用看到而非播放中", zhLegacy.contains("<string name=\"history_progress_watched\">看到 %1${'$'}s</string>"))
        assertTrue("中文历史行副标题经资源模板拼接位置与进度", zhLegacy.contains("<string name=\"history_row_meta_format\">%1${'$'}s · %2${'$'}s</string>"))
        assertTrue("英文历史行副标题经资源模板拼接位置与进度", enLegacy.contains("<string name=\"history_row_meta_format\">%1${'$'}s · %2${'$'}s</string>"))
        assertTrue("中文历史进度状态描述使用未播完而非播放中", zhLegacy.contains("<string name=\"history_state_in_progress\">未播完</string>"))
        assertTrue("英文历史未播完进度文案使用 Watched", enLegacy.contains("<string name=\"history_progress_watched\">Watched %1${'$'}s</string>"))
        assertTrue("英文历史进度状态描述不复用 Playing", enLegacy.contains("<string name=\"history_state_in_progress\">In progress</string>"))
        assertTrue("中文新文案说明移出历史保留进度", zhNew.contains("移出历史（保留进度）"))
        assertTrue("中文新文案说明重置观看进度清零并移出", zhNew.contains("重置观看进度（清零并移出）"))
    }
}
