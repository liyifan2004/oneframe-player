/*
[INPUT]: 依赖 JUnit 4 与 test/testing/KotlinSourceScanner；读取 ui/favorites/FavoritesScreen.kt、FavoritesComponents.kt、FavoritesViewModel.kt、ui/components/AppSortMenu.kt、AppPlayQueueMenu.kt 与 strings_favorites / strings_w2_history 中英资源
[OUTPUT]: 导出 FavoritesUxRegressionTest（顶栏队列菜单 PlaylistPlay 触发与 Download 导出图标保留文字、清除全部直接执行经撤销事务并走全局提示、全部收藏被隐藏空态提示与隐藏媒体入口导航、未就绪重置 lastRequestedKey 并经共享 requestFocusVerified 重试补焦、错误态采用 EmptyState 默认中性样式与 appDesignPalette、空态唯一救援按钮统一 AppButton 与筛选行 FlowRow 换行、收藏复用共享排序/队列菜单与 AppIconButton hint 及新撤销摘要资源源码门禁，8 个用例）
[POS]: test/ui/favorites 的交互与无障碍回归门禁。锁定收藏页队列菜单触发按钮焦点归还与图标语义、清除全部不再确认而经 perform 写入撤销日志、隐藏收藏空态引导、重试后首焦点补焦不丢失与错误态中性样式与筛选行换行，并锁定排序/队列菜单收敛到共享组件、行与操作栏采用新设计契约组件。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.favorites

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FavoritesUxRegressionTest {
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
    fun top_bar_queue_menu_uses_queue_music_trigger_and_returns_focus() {
        val screen = source("ui/favorites/FavoritesScreen.kt")
        assertTrue(
            "顶栏队列菜单触发按钮使用 PlaylistPlay 图标并与排序图标语义区分，经 triggerFocusRequester 归还焦点",
            screen.contains("val queueMenuTriggerRequester = remember { FocusRequester() }") &&
                screen.contains("AppPlayQueueMenu(") &&
                screen.contains("triggerIcon = AppIcons.PlaylistPlay") &&
                screen.contains("triggerFocusRequester = queueMenuTriggerRequester"),
        )
        assertTrue(
            "导出菜单项不使用含义不明的 FileDownload 并保留文字标签",
            screen.contains("R.string.favorites_export_playlist") &&
                screen.contains("icon = AppIcons.Download") &&
                !screen.contains("AppIcons.FileDownload") &&
                !screen.contains("AppIcons.PlayArrow,"),
        )
        val sharedQueueMenu = source("ui/components/AppPlayQueueMenu.kt")
        assertTrue(
            "共享 AppPlayQueueMenu 支持外部传入触发按钮 FocusRequester 并经 resolvedTriggerFocusRequester 归还",
            sharedQueueMenu.contains("triggerFocusRequester: FocusRequester? = null") &&
                sharedQueueMenu.contains("resolvedTriggerFocusRequester"),
        )
    }

    @Test
    fun favorites_reuses_shared_menus_and_global_notice_without_undo_snackbar() {
        val screen = source("ui/favorites/FavoritesScreen.kt")
        val viewModel = source("ui/favorites/FavoritesViewModel.kt")
        assertFavoritesUsesSharedMenus(screen)
        assertFavoritesScreenAvoidsSnackbar(screen)
        assertFavoritesExportUsesGlobalNotice(screen)
        assertFavoritesViewModelUsesUndoRepository(viewModel)
    }

    private fun assertFavoritesUsesSharedMenus(screen: String) {
        assertTrue(
            "收藏页必须复用共享 AppSortMenu 与 AppPlayQueueMenu 并删除私有菜单文件",
            screen.contains("AppSortMenu(") &&
                screen.contains("AppPlayQueueMenu(") &&
                !File(mainJavaDir, "com/liyifan/oneframe/ui/favorites/FavoritesFilterControls.kt").exists(),
        )
    }

    private fun assertFavoritesScreenAvoidsSnackbar(screen: String) {
        assertTrue(
            "收藏页不得再持有 Snackbar 宿主、自建消息 Channel 或页面消息映射",
            !screen.contains("showAppUndoSnackbar(") &&
                !screen.contains("AppUndoSnackbarHost(") &&
                !screen.contains("SnackbarHostState") &&
                !screen.contains("Channel<") &&
                !screen.contains("FavoritesMessage") &&
                !screen.contains("favoritesSnackbarMessage(") &&
                !screen.contains("showSnackbar(") &&
                !screen.contains("currentSnackbarData"),
        )
    }

    private fun assertFavoritesExportUsesGlobalNotice(screen: String) {
        assertTrue(
            "导出结果经 LocalAppNoticeController 投递全局提示",
            screen.contains("LocalAppNoticeController.current") &&
                screen.contains("AppNotice.plain(") &&
                screen.contains("FAVORITES_EXPORT_RESULT_NOTICE_ID"),
        )
    }

    private fun assertFavoritesViewModelUsesUndoRepository(viewModel: String) {
        assertTrue(
            "收藏 ViewModel 撤销经 UndoRepository.perform 且提示默认走 AppNoticeBus",
            viewModel.contains("undoRepository.perform(") &&
                viewModel.contains("captureUpdated(UndoTable.MEDIA_ITEMS") &&
                viewModel.contains("AppNoticeBus::post") &&
                !viewModel.contains("removedSnapshots") &&
                !viewModel.contains("hiddenSnapshots") &&
                !viewModel.contains("undoRemoveFavorite") &&
                !viewModel.contains("consumeMessage"),
        )
    }

    @Test
    fun clear_all_executes_directly_with_undo_instead_of_confirmation_dialog() {
        val screen = source("ui/favorites/FavoritesScreen.kt")
        val viewModel = source("ui/favorites/FavoritesViewModel.kt")
        assertTrue(
            "清除全部收藏直接调用 ViewModel，不再弹 AppAlertDialog 或展开确认状态",
            screen.contains("onClearAll = viewModel::clearAllFavorites") &&
                !screen.contains("AppAlertDialog") &&
                !screen.contains("showClearAllDialog") &&
                !screen.contains("favorites_clear_all_dialog_title") &&
                !screen.contains("favorites_clear_all_confirm"),
        )
        assertTrue(
            "清除全部收藏走 undoRepository.perform 并捕获全部收藏前像",
            viewModel.contains("fun clearAllFavorites()") &&
                viewModel.contains("(allFavoriteIds + hiddenFavoriteIds.value).distinct()") &&
                viewModel.contains("captureUpdated(UndoTable.MEDIA_ITEMS, ids)") &&
                viewModel.contains("repository.setFavoriteBatch(ids, favorite = false)"),
        )
        assertTrue(
            "清除全部仍提供独立破坏性菜单分组",
            screen.contains("favorites_clear_all_action") &&
                screen.contains("destructive = true"),
        )
    }

    @Test
    fun focus_request_resets_when_state_not_ready_so_retry_refocuses() {
        val screen = source("ui/favorites/FavoritesScreen.kt")
        assertTrue(
            "未就绪时重置 lastRequestedKey，重试回到同一状态后仍能补焦",
            screen.contains("if (!isReady) {") &&
                screen.contains("lastRequestedKey = null") &&
                screen.contains("requestFocusVerified(") &&
                screen.contains("hasFocus = hasFocus"),
        )
    }

    @Test
    fun hidden_only_empty_state_explains_hidden_favorites_and_opens_hidden_media() {
        val screen = source("ui/favorites/FavoritesScreen.kt")
        assertTrue(
            "全部收藏被隐藏时读取 hiddenFavoritesCount 并展示隐藏空态与隐藏媒体入口",
            screen.contains("hiddenFavoritesCount") &&
                screen.contains("favorites_hidden_empty_title") &&
                screen.contains("favorites_hidden_empty_description") &&
                screen.contains("favorites_hidden_empty_open_hidden") &&
                screen.contains("onHiddenClick"),
        )
        val nav = source("ui/navigation/AppNavHost.kt")
        assertTrue(
            "AppNavHost 将收藏页隐藏空态入口接到隐藏媒体路由",
            nav.contains("FavoritesRoute(") &&
                nav.contains("onHiddenClick = { navController.navigate(Routes.HIDDEN) }"),
        )
        val zh = resource("values/strings_favorites.xml")
        val en = resource("values-en/strings_favorites.xml")
        listOf(
            "favorites_hidden_empty_title",
            "favorites_hidden_empty_description",
            "favorites_hidden_empty_open_hidden",
        ).forEach { key ->
            assertTrue("中文缺少 $key", zh.contains("\"$key\""))
            assertTrue("英文缺少 $key", en.contains("\"$key\""))
        }
        assertTrue("中文说明隐藏媒体恢复路径", zh.contains("隐藏的媒体"))
        assertTrue("英文说明隐藏媒体恢复路径", en.contains("Hidden media"))
    }

    @Test
    fun favorites_error_state_uses_neutral_empty_state_style_and_design_palette() {
        val screen = source("ui/favorites/FavoritesScreen.kt")
        assertTrue(
            "收藏错误态保留 ErrorOutline 图标",
            screen.contains("AppIcons.ErrorOutline"),
        )
        assertFalse(
            "收藏错误态不得再使用红色 errorContainerColor 图标容器",
            screen.contains("errorContainerColor"),
        )
        assertFalse(
            "收藏错误态不得再使用 onErrorContainer 红色图标前景",
            screen.contains("onErrorContainer"),
        )
        assertFalse(
            "收藏错误态不得绕过语义 token 使用 MaterialTheme.colorScheme.errorContainer",
            screen.contains("MaterialTheme.colorScheme.errorContainer"),
        )
        assertFalse(
            "收藏页不得保留旧 appColors 访问器",
            screen.contains("appColors."),
        )
        assertTrue(
            "收藏页使用新设计色板 appDesignPalette",
            screen.contains("appDesignPalette"),
        )
    }

    @Test
    fun favorites_empty_states_use_primary_button_for_single_rescue_action() {
        val screen = source("ui/favorites/FavoritesScreen.kt")
        assertFalse(
            "收藏页单按钮空态与错误态不得使用 AppSecondaryButton",
            screen.contains("AppSecondaryButton"),
        )
        assertFalse(
            "收藏页空态与错误态不再使用旧 AppPrimaryButton",
            screen.contains("AppPrimaryButton"),
        )
        listOf(
            "favorites_retry",
            "favorites_hidden_empty_open_hidden",
            "favorites_back_to_library",
            "favorites_clear_filters",
        ).forEach { key ->
            assertTrue(
                "收藏页空态救援动作 $key 必须使用 AppButton 主按钮",
                Regex("""AppButton\(\s*text = stringResource\([\s\S]{0,200}?R\.string\.$key""")
                    .containsMatchIn(screen),
            )
        }
    }

    @Test
    fun favorites_filter_row_wraps_without_horizontal_scroll() {
        val components = source("ui/favorites/FavoritesComponents.kt")
        assertTrue(
            "收藏筛选行必须经 FlowRow 换行且保留标签筛选与类型单选分组",
            Regex("""\bFlowRow\(""").findAll(components).count() >= 2 &&
                components.contains(".selectableGroup()") &&
                components.contains("TagFilterChip(") &&
                components.contains("ChoiceChip("),
        )
        assertTrue(
            "收藏筛选 FlowRow 横向与纵向间距均为 8dp",
            Regex("""horizontalArrangement = Arrangement\.spacedBy\(AppSpacing\.controlGap\)""")
                .findAll(components).count() >= 2 &&
                Regex("""verticalArrangement = Arrangement\.spacedBy\(Spacing\.s8\)""")
                    .findAll(components).count() >= 2,
        )
        assertFalse(
            "收藏筛选行不得保留窄条横向滑动",
            components.contains("horizontalScroll"),
        )
    }
}
