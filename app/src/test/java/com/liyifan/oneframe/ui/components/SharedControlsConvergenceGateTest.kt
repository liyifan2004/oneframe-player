/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/components 共享组件源码、ui/search、ui/favorites、ui/folder、ui/history 页面源码与 strings_components 中英资源
[OUTPUT]: 导出 SharedControlsConvergenceGateTest（DS-30 共享排序/播放队列菜单与禁止页面私有副本门禁、CP-100 共享可撤销 Snackbar 消息模型/宿主/展示工具与三页复用门禁，3 个用例）
[POS]: test/ui/components 的共享控件收敛源码门禁。锁定搜索、收藏、目录复用 AppSortMenu 与 AppPlayQueueMenu 且不再保留私有实现，锁定目录、历史、收藏复用 AppUndoSnackbarMessage/showAppUndoSnackbar/AppUndoSnackbarHost 且页面不再直接操作 SnackbarHostState。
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
    fun folder_history_favorites_reuse_shared_undo_snackbar_and_drop_direct_snackbar_control() {
        val shared = codeOf("ui/components/AppUndoSnackbar.kt")
        assertTrue(
            "AppUndoSnackbar 必须提供统一消息模型、宿主、展示工具与资源文案解析",
            shared.contains("sealed interface AppUndoSnackbarMessage") &&
                shared.contains("data class Info(") &&
                shared.contains("data class Undoable(") &&
                shared.contains("fun appSnackbarMessage(") &&
                shared.contains("fun AppUndoSnackbarHost(") &&
                shared.contains("suspend fun showAppUndoSnackbar(") &&
                shared.contains("fun resolveAppSnackbarText(") &&
                shared.contains("snackbarHostState.currentSnackbarData?.dismiss()") &&
                shared.contains("duration = SnackbarDuration.Long") &&
                shared.contains("SnackbarResult.ActionPerformed") &&
                shared.contains("AppSnackbarHost(hostState = hostState, modifier = modifier)"),
        )
        val folderMessages = codeOf("ui/folder/FolderMessages.kt")
        val historyMessages = codeOf("ui/history/HistoryMessages.kt")
        val favoritesScreen = codeOf("ui/favorites/FavoritesScreen.kt")
        listOf(
            "ui/folder/FolderMessages.kt" to folderMessages,
            "ui/history/HistoryMessages.kt" to historyMessages,
            "ui/favorites/FavoritesScreen.kt" to favoritesScreen,
        ).forEach { (path, code) ->
            assertFalse(
                "$path 不得再直接关闭或展示 SnackbarHostState",
                code.contains("showSnackbar(") ||
                    code.contains("currentSnackbarData") ||
                    code.contains("SnackbarDuration") ||
                    code.contains("SnackbarResult"),
            )
        }
        assertTrue(
            "历史消息模型映射到共享 AppUndoSnackbarMessage 并各置撤销回调；目录消息只解析文本，不再提供撤销映射",
            !folderMessages.contains("toAppUndoSnackbarMessage(") &&
                folderMessages.contains("fun FolderMessage.resolveText(") &&
                folderMessages.contains("resolveAppSnackbarText(") &&
                historyMessages.contains("toAppUndoSnackbarMessage(") &&
                historyMessages.contains("AppUndoSnackbarMessage.Undoable(") &&
                historyMessages.contains("resolveAppSnackbarText("),
        )
        assertTrue(
            "收藏页消息映射到共享 AppUndoSnackbarMessage 并保留撤销定向分派",
            favoritesScreen.contains("FavoritesMessage.toAppUndoSnackbarMessage(") &&
                favoritesScreen.contains("favoritesSnackbarMessage(") &&
                favoritesScreen.contains("AppUndoSnackbarMessage.Info(text = text)") &&
                favoritesScreen.contains("viewModel.undoRemoveFavorite(message.mediaId)") &&
                favoritesScreen.contains("viewModel.undoHideFavorite(message.mediaId)"),
        )
        val folderScreen = codeOf("ui/folder/FolderScreen.kt")
        val historyScreen = codeOf("ui/history/HistoryScreen.kt")
        assertFalse(
            "目录页可逆反馈由撤销基座经全局 AppNoticeHost 发出，页面不得再自建 Snackbar 宿主",
            folderScreen.contains("showAppUndoSnackbar(") ||
                folderScreen.contains("AppUndoSnackbarHost(") ||
                folderScreen.contains("AppSnackbarHost(") ||
                folderScreen.contains("snackbarHostState"),
        )
        assertTrue(
            "目录页非撤销消息必须经全局提示通道投递",
            folderScreen.contains("LocalAppNoticeController") &&
                folderScreen.contains("AppNotice.plain("),
        )
        listOf(
            "ui/history/HistoryScreen.kt" to historyScreen,
            "ui/favorites/FavoritesScreen.kt" to favoritesScreen,
        ).forEach { (path, code) ->
            assertTrue(
                "$path 必须经 showAppUndoSnackbar 展示并复用 AppUndoSnackbarHost",
                code.contains("showAppUndoSnackbar(") &&
                    code.contains("AppUndoSnackbarHost(hostState = snackbarHostState)"),
            )
        }
        assertTrue(
            "目录与历史的收集循环必须使用 collectLatest 使新消息取消旧展示",
            folderScreen.contains("viewModel.messages.collectLatest") &&
                historyScreen.contains("viewModel.messages.collectLatest"),
        )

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
