/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/components 共享组件源码、ui/search、ui/favorites、ui/folder、ui/history 页面源码与 strings_components 中英资源
[OUTPUT]: 导出 SharedControlsConvergenceGateTest（DS-30 共享排序/播放队列菜单与禁止页面私有副本门禁、CP-100 共享可撤销 Snackbar 基座契约与五页改用全局提示加持久化撤销门禁，3 个用例）
[POS]: test/ui/components 的共享控件收敛源码门禁。锁定搜索、收藏、目录复用 AppSortMenu 与 AppPlayQueueMenu 且不再保留私有实现，锁定历史、收藏、目录、搜索、首页经全局提示通道投递消息、可逆操作经 UndoRepository 单事务执行，且页面不自建 Snackbar 宿主、不用旧可撤销 Snackbar 与 Toast。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SharedControlsConvergenceGateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun rawCodeOf(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .readText(Charsets.UTF_8)

    private fun codeOf(path: String): String = KotlinSourceScanner.maskNonCode(rawCodeOf(path))

    private fun resource(relativePath: String): String {
        val candidates = listOf(
            File(workingDir, "src/main/res/$relativePath"),
            File(workingDir, "app/src/main/res/$relativePath"),
        )
        return candidates.first { it.isFile }.readText(Charsets.UTF_8)
    }

    @Test
    fun search_favorites_folder_reuse_shared_sort_and_play_queue_menus_without_private_copies() {
        val sortMenu = codeOf("ui/components/AppSortMenu.kt")
        assertTrue(
            "AppSortMenu 必须提供 48dp 触发按钮、stateDescription、字段与方向菜单及焦点归还",
            sortMenu.contains("internal fun AppSortMenu(") &&
                sortMenu.contains("AppFocusIconButton(") &&
                sortMenu.contains("AppComponentTokens.IconButtonSize") &&
                sortMenu.contains(".focusRequester(triggerFocusRequester)") &&
                sortMenu.contains(".semantics { stateDescription = description }") &&
                sortMenu.contains("MediaSortField.entries.forEach") &&
                sortMenu.contains("SortDirection.entries.forEach") &&
                sortMenu.contains("returnFocusRequester = triggerFocusRequester") &&
                sortMenu.contains("AppDropdownMenu(") &&
                sortMenu.contains("AppDropdownMenuItem(") &&
                sortMenu.contains("R.string.components_sort_content_description") &&
                sortMenu.contains("R.string.components_sort_state_description"),
        )
        val queueMenu = codeOf("ui/components/AppPlayQueueMenu.kt")
        assertTrue(
            "AppPlayQueueMenu 必须提供共享触发按钮、分组菜单项、破坏项 danger 与焦点归还",
            queueMenu.contains("internal fun AppPlayQueueMenu(") &&
                queueMenu.contains("data class AppPlayQueueMenuItem(") &&
                queueMenu.contains("AppFocusIconButton(") &&
                queueMenu.contains("AppComponentTokens.IconButtonSize") &&
                queueMenu.contains("triggerFocusRequester: FocusRequester? = null") &&
                queueMenu.contains("resolvedTriggerFocusRequester") &&
                queueMenu.contains("returnFocusRequester = resolvedTriggerFocusRequester") &&
                queueMenu.contains("AppDropdownMenu(") &&
                queueMenu.contains("AppDropdownMenuItem(") &&
                queueMenu.contains("if (groupIndex > 0)") &&
                queueMenu.contains("HorizontalDivider(") &&
                queueMenu.contains("item.destructive -> palette.danger"),
        )
        val searchScreen = codeOf("ui/search/SearchScreen.kt")
        val favoritesScreen = codeOf("ui/favorites/FavoritesScreen.kt")
        val folderScreen = codeOf("ui/folder/FolderScreen.kt")
        assertTrue(
            "搜索、收藏与目录三页都必须装配共享 AppSortMenu",
            searchScreen.contains("AppSortMenu(") &&
                favoritesScreen.contains("AppSortMenu(") &&
                folderScreen.contains("AppSortMenu("),
        )
        assertTrue(
            "收藏与目录两页都必须装配共享 AppPlayQueueMenu",
            favoritesScreen.contains("AppPlayQueueMenu(") &&
                folderScreen.contains("AppPlayQueueMenu("),
        )
        val pageDirs = listOf("ui/search", "ui/favorites", "ui/folder", "ui/history")
        val pageSources = KotlinSourceScanner.kotlinSources(mainJavaDir).filter { file ->
            val relative = KotlinSourceScanner.relativePath(file, mainJavaDir)
            pageDirs.any { dir -> relative.startsWith("$dir/") }
        }
        pageSources.forEach { file ->
            val relative = KotlinSourceScanner.relativePath(file, mainJavaDir)
            val code = KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
            assertFalse(
                "$relative 不得再定义页面私有 SortMenu/PlayQueueMenu",
                Regex("""\bfun\s+\w*(SortMenu|PlayQueueMenu)\s*\(""").containsMatchIn(code),
            )
            assertFalse(
                "$relative 不得再引用页面私有排序/队列菜单实现",
                code.contains("SearchSortMenu") ||
                    code.contains("FavoritesSortMenu") ||
                    code.contains("FavoritesPlayQueueMenu") ||
                    code.contains("SortMenuOption"),
            )
        }
        assertTrue(
            "搜索页私有 SearchSortMenu.kt 与收藏页私有 FavoritesFilterControls.kt 必须已删除",
            !File(mainJavaDir, "com/liyifan/oneframe/ui/search/SearchSortMenu.kt").exists() &&
                !File(
                    mainJavaDir,
                    "com/liyifan/oneframe/ui/favorites/FavoritesFilterControls.kt",
                ).exists(),
        )
        listOf("values", "values-en").forEach { locale ->
            val strings = resource("$locale/strings_components.xml")
            listOf(
                "components_sort_content_description",
                "components_sort_state_description",
                "components_sort_field_name",
                "components_sort_field_added_at",
                "components_sort_field_duration",
                "components_sort_field_size",
                "components_sort_field_progress",
                "components_sort_direction_asc",
                "components_sort_direction_desc",
            ).forEach { key ->
                assertTrue("$locale 缺少共享排序资源 $key", strings.contains("\"$key\""))
            }
        }
    }

    @Test
    fun pages_use_global_notice_and_persistent_undo_without_private_snackbar() {
        val shared = codeOf("ui/components/AppUndoSnackbar.kt")
        assertSharedUndoSnackbarModelApi(shared)
        assertSharedUndoSnackbarHostInteractions(shared)
        assertUndoSnackbarMessageModel()
        assertFolderMessagesAvoidDirectSnackbarHost(codeOf("ui/folder/FolderMessages.kt"))
        assertPagesPostMessagesThroughGlobalNotice()
        assertPagesHaveNoPrivateSnackbarHost()
        listOf(
            "ui/history/HistoryViewModel.kt",
            "ui/favorites/FavoritesViewModel.kt",
            "ui/home/HomeViewModel.kt",
        ).forEach { path ->
            val code = codeOf(path)
            assertTrue(
                "$path 的可逆操作必须经 UndoRepository.perform 单事务执行",
                code.contains("import com.liyifan.oneframe.data.undo.UndoRepository") && code.contains(".perform("),
            )
        }
        assertTrue(
            "目录可逆动作必须经数据层可逆方法执行",
            codeOf("ui/folder/FolderMediaActionController.kt").contains("removeMediaByIdsReversible(") &&
                codeOf("ui/folder/FolderMediaActionController.kt").contains("setHiddenBatchReversible("),
        )
        assertTrue(
            "搜索隐藏结果必须经持久化撤销仓库执行",
            codeOf("ui/search/SearchViewModel.kt").contains("import com.liyifan.oneframe.data.undo.UndoRepository"),
        )
    }

    private fun assertPagesPostMessagesThroughGlobalNotice() {
        listOf(
            "ui/history/HistoryExportAction.kt",
            "ui/favorites/FavoritesScreen.kt",
            "ui/folder/FolderScreen.kt",
            "ui/search/SearchScreen.kt",
            "ui/home/HomeScreen.kt",
            "ui/home/NetworkMediaDialog.kt",
            "ui/tags/TagsScreen.kt",
            "ui/hidden/HiddenMediaScreen.kt",
        ).forEach { path ->
            val code = codeOf(path)
            assertTrue(
                "$path 必须经全局提示通道投递消息",
                code.contains("LocalAppNoticeController") || code.contains("AppNoticeBus"),
            )
        }
    }

    private fun assertPagesHaveNoPrivateSnackbarHost() {
        listOf(
            "ui/history/HistoryScreen.kt",
            "ui/history/HistoryExportAction.kt",
            "ui/favorites/FavoritesScreen.kt",
            "ui/folder/FolderScreen.kt",
            "ui/search/SearchScreen.kt",
            "ui/home/HomeScreen.kt",
            "ui/home/NetworkMediaDialog.kt",
            "ui/tags/TagsScreen.kt",
            "ui/hidden/HiddenMediaScreen.kt",
        ).forEach { path ->
            val code = codeOf(path)
            assertFalse(
                "$path 不得自建 Snackbar 宿主、使用旧可撤销 Snackbar 或 Toast",
                code.contains("AppUndoSnackbarHost") ||
                    code.contains("showAppUndoSnackbar(") ||
                    code.contains("SnackbarHostState") ||
                    code.contains("Toast.makeText"),
            )
        }
    }

    private fun assertSharedUndoSnackbarModelApi(shared: String) {
        assertTrue(
            "AppUndoSnackbar 必须提供统一消息模型、宿主、展示工具与资源文案解析",
            shared.contains("sealed interface AppUndoSnackbarMessage") &&
                shared.contains("data class Info(") &&
                shared.contains("data class Undoable(") &&
                shared.contains("fun appSnackbarMessage(") &&
                shared.contains("fun AppUndoSnackbarHost(") &&
                shared.contains("suspend fun showAppUndoSnackbar(") &&
                shared.contains("fun resolveAppSnackbarText("),
        )
    }

    private fun assertSharedUndoSnackbarHostInteractions(shared: String) {
        assertTrue(
            "AppUndoSnackbar 必须提供统一消息模型、宿主、展示工具与资源文案解析",
            shared.contains("snackbarHostState.currentSnackbarData?.dismiss()") &&
                shared.contains("duration = SnackbarDuration.Long") &&
                shared.contains("SnackbarResult.ActionPerformed") &&
                shared.contains("AppSnackbarHost(hostState = hostState, modifier = modifier)"),
        )
    }

    private fun assertFolderMessagesAvoidDirectSnackbarHost(folderMessages: String) {
        assertFalse(
            "目录消息层不得再直接关闭或展示 SnackbarHostState",
            folderMessages.contains("showSnackbar(") ||
                folderMessages.contains("currentSnackbarData") ||
                folderMessages.contains("SnackbarDuration") ||
                folderMessages.contains("SnackbarResult"),
        )
    }

    private fun assertUndoSnackbarMessageModel() {
        val info = AppUndoSnackbarMessage.Info(text = "已恢复播放记录")
        assertFalse("Info 消息不得声明可撤销", info.undoable)
        var undone = false
        val undoable = AppUndoSnackbarMessage.Undoable(
            text = "已移除「标题」",
            undoLabel = "撤销",
            onUndo = { undone = true },
        )
        assertTrue("Undoable 消息必须声明可撤销", undoable.undoable)
        assertEquals("撤销", undoable.undoLabel)
        undoable.onUndo?.invoke()
        assertTrue("Undoable 必须回调定向撤销动作", undone)
    }

    @Test
    fun shared_sort_and_queue_components_keep_accessibility_and_rtl_friendly_layout() {
        val sortMenu = codeOf("ui/components/AppSortMenu.kt")
        val queueMenu = codeOf("ui/components/AppPlayQueueMenu.kt")
        assertFalse("共享排序菜单不得写死从左到右的绝对定位", sortMenu.contains("AbsoluteAlignment"))
        assertFalse("共享播放队列菜单不得写死从左到右的绝对定位", queueMenu.contains("AbsoluteAlignment"))
        assertTrue(
            "共享排序菜单项文本采用可省略单行，保持 RTL 与窄屏可读",
            sortMenu.contains("maxLines = 1") &&
                sortMenu.contains("TextOverflow.Ellipsis"),
        )
        assertTrue(
            "共享排序菜单保留分隔线与选中高亮 Check 图标",
            sortMenu.contains("HorizontalDivider(") &&
                sortMenu.contains("AppIcons.Check") &&
                sortMenu.contains("R.string.components_filter_selected"),
        )
    }
}
