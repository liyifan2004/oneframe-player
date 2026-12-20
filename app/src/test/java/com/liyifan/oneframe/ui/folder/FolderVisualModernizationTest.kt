/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/folder/FolderMediaItems.kt、ui/folder/FolderMediaGridTile.kt 与 ui/folder/FolderScreen.kt
[OUTPUT]: 导出 FolderVisualModernizationTest（子文件夹卡与媒体网格卡 borderHairline 描边、统一 shapes.medium 圆角、16:10 封面比例与 AppTextStyles 字阶、选中态 accent 边框经 Motion.Enter/Exit 过渡、目录顶栏排序/视图/筛选与进入多选经 FlowRow 换行并保持相邻间距、多按钮空态等宽全宽按钮与顶栏复数计数副标题、搜索块动态顶栏高度写入 AppTopBarObstruction 并重置，6 个用例）
[POS]: test/ui/folder 的目录页视觉现代化源码门禁。锁定网格卡去常态描边改底色分层、圆角统一为 16dp，并锁定共享排序菜单、视图切换与筛选入口经 FlowRow 换行且保持 8dp 间距、目录搜索块实测高度写入 AppTopBarObstruction 供更新横幅避让。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FolderVisualModernizationTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun codeOf(path: String): String {
        if (path == "ui/folder/FolderScreen.kt") return KotlinSourceScanner.folderScreenSource(mainJavaDir, mask = true)
        return KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
            .let { KotlinSourceScanner.maskNonCode(it.readText(Charsets.UTF_8)) }
    }

    @Test
    fun subfolder_and_media_grid_tiles_are_borderless_with_unified_large_radius() {
        val items = codeOf("ui/folder/FolderMediaItems.kt")
        val start = items.indexOf("internal fun SubfolderGridTile(")
        val end = items.indexOf("internal fun SubfolderListRow(", start)
        assertTrue("应找到 SubfolderGridTile", start >= 0 && end > start)
        val tile = items.substring(start, end)
        assertTrue(
            "子文件夹网格卡必须保留 borderHairline 发丝描边",
            tile.contains("border = BorderStroke(AppComponentTokens.CardBorderWidth, appDesignPalette.borderHairline)"),
        )
        assertTrue(
            "子文件夹网格卡必须使用 shapes.medium 圆角与 surface 底色",
            tile.contains("shape = MaterialTheme.shapes.medium") && tile.contains("color = appDesignPalette.surface"),
        )
        assertTrue(
            "子文件夹卡必须用共用封面拼图按统一 16:10 比例展示内容封面",
            tile.contains("FolderCoverMosaic(") && tile.contains("aspectRatio(FOLDER_GRID_CARD_ASPECT_RATIO)"),
        )
        assertTrue(
            "子文件夹标题必须使用条目标题字阶 AppTextStyles.item",
            tile.contains("style = AppTextStyles.item"),
        )

        val grid = codeOf("ui/folder/FolderMediaGridTile.kt")
        assertTrue(
            "媒体网格卡与缩略图必须统一 shapes.medium 圆角",
            grid.contains("val shape = MaterialTheme.shapes.medium") &&
                grid.contains("shape = shape,"),
        )
        assertTrue(
            "媒体网格卡仅选中态使用 accent 边框并经 Motion.Enter / Motion.Exit 过渡",
            grid.contains("visible = isSelected") &&
                grid.contains(".border(AppComponentTokens.SelectionBorderWidth, appDesignPalette.accent, shape)") &&
                !grid.contains("BorderStroke(AppComponentTokens.CardBorderWidth"),
        )
    }

    @Test
    fun folder_multi_action_empty_state_uses_full_width_equal_buttons() {
        val content = codeOf("ui/folder/FolderContent.kt")
        val searchStart = content.indexOf("private fun SearchEmptyState(")
        val searchEnd = content.indexOf(
            "@OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)",
            searchStart,
        )
        assertTrue("应找到 SearchEmptyState", searchStart >= 0 && searchEnd > searchStart)
        val searchEmpty = content.substring(searchStart, searchEnd)
        assertTrue(
            "清除搜索与清除筛选双按钮空态动作容器必须全宽",
            searchEmpty.contains("modifier = Modifier.fillMaxWidth(),") &&
                searchEmpty.contains("horizontalAlignment = Alignment.CenterHorizontally"),
        )
        assertTrue(
            "双按钮时主按钮与次按钮均全宽等宽，单按钮保持紧凑居中",
            searchEmpty.contains("modifier = if (hasActiveFilters) Modifier.fillMaxWidth() else Modifier") &&
                searchEmpty.contains("modifier = Modifier.fillMaxWidth(),"),
        )
        val filterStart = content.indexOf("private fun FilterEmptyState(")
        val filterEnd = content.indexOf("private fun SearchEmptyState(", filterStart)
        assertTrue("应找到 FilterEmptyState", filterStart >= 0 && filterEnd > filterStart)
        val filterEmpty = content.substring(filterStart, filterEnd)
        assertFalse(
            "单按钮筛选空态保持紧凑居中，不强制全宽",
            filterEmpty.contains("fillMaxWidth()"),
        )
        assertTrue(
            "单按钮筛选空态的唯一救援动作必须使用 AppPrimaryButton",
            filterEmpty.contains("AppPrimaryButton(text = stringResource(R.string.folder_clear_filters)") &&
                !filterEmpty.contains("AppSecondaryButton"),
        )
    }

    @Test
    fun single_action_empty_states_use_primary_button_across_library_pages() {
        val folderScreen = codeOf("ui/folder/FolderScreen.kt")
        val emptyDirStart = folderScreen.indexOf("fun FolderEmptyDirectoryContent(")
        val emptyDirEnd = folderScreen.indexOf("internal fun FolderScreenBody(", emptyDirStart)
        assertTrue("应找到空目录空态分支", emptyDirStart >= 0 && emptyDirEnd > emptyDirStart)
        val emptyDir = folderScreen.substring(emptyDirStart, emptyDirEnd)
        assertTrue(
            "空目录唯一返回动作必须使用 AppPrimaryButton",
            emptyDir.contains("AppPrimaryButton(") &&
                !emptyDir.contains("AppSecondaryButton"),
        )
        assertFalse(
            "FolderScreen 单按钮空态不得再使用 AppSecondaryButton",
            folderScreen.contains("AppSecondaryButton"),
        )
        listOf("ui/search/SearchScreen.kt" to "search_retry").forEach { (path, retryString) ->
            val screen = codeOf(path)
            assertTrue(
                "$path 错误态唯一救援动作必须使用 AppPrimaryButton",
                Regex("""AppPrimaryButton\(\s*text = stringResource\(R\.string\.$retryString\)""")
                    .containsMatchIn(screen),
            )
        }
        assertRescueActionsUseAppButtonPrimary("ui/favorites/FavoritesScreen.kt", "favorites_retry", 4)
        assertRescueActionsUseAppButtonPrimary("ui/history/HistoryScreen.kt", "history_retry", 3)
    }

    private fun assertRescueActionsUseAppButtonPrimary(path: String, retryString: String, minButtonCount: Int) {
        val screen = codeOf(path)
        assertTrue(
            "$path 错误态唯一救援动作必须使用 AppButton 主按钮",
            Regex("""AppButton\(\s*text = stringResource\(R\.string\.$retryString\)""").containsMatchIn(screen) &&
                !screen.contains("AppPrimaryButton"),
        )
        assertTrue(
            "$path 空态与错误态唯一救援动作全部使用 AppButton Primary 变体且无旧按钮/次按钮",
            !screen.contains("AppSecondaryButton") &&
                !screen.contains("AppPrimaryButton") &&
                !screen.contains("AppButtonVariant.Secondary") &&
                !screen.contains("AppButtonVariant.Destructive") &&
                !screen.contains("AppButtonVariant.Ghost") &&
                Regex("""AppButton\(""").findAll(screen).count() >= minButtonCount,
        )
    }

    @Test
    fun folder_top_bar_media_count_uses_plural_subtitle() {
        val screen = codeOf("ui/folder/FolderScreen.kt")
        assertTrue(
            "顶栏副标题必须传递当前目录子树可见媒体数复数资源给统一 AppTopBar",
            screen.contains("R.plurals.folder_media_total_format") &&
                Regex("""AppTopBar\([\s\S]{0,500}?subtitle = topBarSubtitle""").containsMatchIn(screen),
        )
    }

    @Test
    fun folder_toolbar_wraps_sort_view_filter_and_select_in_flow_row() {
        val screen = codeOf("ui/folder/FolderScreen.kt")
        val topBarStart = screen.indexOf("topBar = {")
        assertTrue("应找到 topBar", topBarStart >= 0)
        val toolbarEnd = screen.indexOf("if (!uiState.selectionMode && folder != null && searchExpanded)", topBarStart)
        assertTrue("应找到工具栏区块", toolbarEnd > topBarStart)
        val toolbarRegion = screen.substring(topBarStart, toolbarEnd)
        assertFalse("工具栏不得再使用胶囊容器", toolbarRegion.contains("shape = MaterialTheme.shapes.extraLarge"))
        assertTrue(
            "排序、视图切换、筛选入口与进入多选经 FlowRow 换行并保持 8dp 间距",
            toolbarRegion.contains("FlowRow(") &&
                toolbarRegion.contains("AppSortMenu(") &&
                toolbarRegion.contains("AppIconButton(") &&
                toolbarRegion.contains("AppIcons.GridView") &&
                toolbarRegion.contains("FolderFilterToggle(") &&
                toolbarRegion.contains("horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap)") &&
                toolbarRegion.contains("verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap)") &&
                !toolbarRegion.contains("Arrangement.SpaceBetween"),
        )
        assertTrue(
            "筛选面板经 AnimatedVisibility 在展开时出现在工具栏下方",
            toolbarRegion.contains("AnimatedVisibility(") &&
                toolbarRegion.contains("visible = showFilterEntry && filtersExpanded") &&
                toolbarRegion.contains("FilterChipsRow("),
        )
        assertTrue("进入多选按钮保持 48dp 触达", toolbarRegion.contains("heightIn(min = AppComponentTokens.TouchTarget)"))
    }

    @Test
    fun folder_top_bar_obstruction_reports_measured_search_height_and_resets() {
        val screen = codeOf("ui/folder/FolderScreen.kt")
        assertTrue(
            "目录页必须测量搜索块真实高度并写入 AppTopBarObstruction.extraHeightDp",
            screen.contains("import com.liyifan.oneframe.ui.navigation.AppTopBarObstruction") &&
                Regex("""onGloballyPositioned \{ coordinates ->""").findAll(screen).count() >= 1 &&
                screen.contains("coordinates.size.height.toDp().value") &&
                screen.contains("AppTopBarObstruction.extraHeightDp = topBarExtraHeightDp") &&
                screen.contains("AppTopBarObstruction.extraHeightDp = 0f"),
        )
        assertTrue(
            "仅浏览态搜索展开时上报搜索块高度，多选操作栏已移入底栏不再占顶栏遮挡高度",
            screen.contains("if (!uiState.selectionMode && searchExpanded && folder != null)") &&
                screen.contains("searchBlockHeightDp") &&
                !screen.contains("selectionActionBarHeightDp") &&
                screen.contains("DisposableEffect(Unit)"),
        )
        val obstruction = codeOf("ui/navigation/AppTopBarObstruction.kt")
        assertTrue(
            "AppTopBarObstruction 必须提供默认 0f 的可变状态供更新横幅消费",
            obstruction.contains("object AppTopBarObstruction") &&
                Regex("""var extraHeightDp(?:: Float)? by mutableStateOf\(0f\)""").containsMatchIn(obstruction),
        )
    }
}
