/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取主源码 ui/folder/FolderControls.kt、FolderScreen.kt、FolderSelectionActionBar.kt、FolderMessages.kt、FolderContent.kt 与 strings_folder 中英资源
[OUTPUT]: 导出 FolderControlsStructureTest（筛选 FlowRow 换行与 8dp 间距、展开分组标题独占一行且收藏开关独立成行、默认折叠单行筛选入口与 rememberSaveable 展开状态、activeFolderFilterCount 纯规则、多选底栏经 W0 SelectionActionBar 主操作直出与低频收进更多菜单且无旧 FlowRow/横向滚动、筛选面板展开隐藏摘要行与双侧摘要控制、多选顶栏保留目录路径且单 AppTopBar 同元素切换、工具栏 FlowRow 换行与动画显隐、目录页可逆操作免确认直连 viewModel、全局提示通道投递与无自建 Snackbar/撤销映射、空闲/失败/不存在隐藏队列且空目录保留导入、队列触发 QueueMusic 与禁用 FileDownload、空目录全隐藏态隐藏说明与前往隐藏媒体入口、当前目录隐藏计数来源及 AppNavHost 接线、筛选分组 selectableGroup 带分组标题 contentDescription、面包屑与筛选摘要移入 Lazy 列表 header 首项而非 topBar、根路径返回描述与空态通用返回上一页文案、目录复用共享排序/播放队列组件与无私有副本、双窗格使用 shouldShowFolderDualPane 并传入 leftPaneVisible、AppTextButton 内联文字按钮不显式覆盖字号字重继承共享 label）
[POS]: test/ui/folder 的目录筛选与顶栏布局结构门禁。锁定筛选默认折叠为单行紧凑入口且展开状态可保存、展开后每组以 Column 纵排组标题与 FlowRow 芯片、相邻可点控件间距 8dp、收藏开关独立成行、PlaybackFilter/MediaTypeFilter 分组语义可区分；锁定多选操作栏更名 FolderSelectionActionBar 并经 W0 SelectionActionBar 固定栏高、主操作（收藏/标签/更多/移除）直出、低频（重命名/全选/标记已看/未看/隐藏）收进更多菜单，多选顶栏同元素切换并保留当前目录相对路径，工具栏经 FlowRow 换行且筛选面板展开时隐藏摘要行，可逆操作不弹确认直接执行，非撤销消息走 LocalAppNoticeController 全局提示通道，队列菜单图标语义符合规范，并锁定 AppTextButton 内联文字按钮不显式覆盖标签字号字重。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import com.liyifan.oneframe.domain.MediaTypeFilter
import com.liyifan.oneframe.domain.PlaybackFilter
import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

private val controlsWorkingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
private val controlsMainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(controlsWorkingDir) }

private fun rawCodeOf(relativePath: String): String {
    if (relativePath == "ui/folder/FolderScreen.kt") return KotlinSourceScanner.folderScreenSource(controlsMainJavaDir, mask = false)
    return KotlinSourceScanner.kotlinSources(controlsMainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, controlsMainJavaDir) == relativePath }
        .readText(Charsets.UTF_8)
}

private fun codeOf(relativePath: String): String = KotlinSourceScanner.maskNonCode(rawCodeOf(relativePath))

private fun assertContainsAll(message: String, source: String, vararg snippets: String) {
    snippets.forEach { snippet ->
        assertTrue("$message：缺少 $snippet", source.contains(snippet))
    }
}

private fun assertExcludesAll(message: String, source: String, vararg snippets: String) {
    snippets.forEach { snippet ->
        assertFalse("$message：不应包含 $snippet", source.contains(snippet))
    }
}

private fun blockStartingAt(source: String, openBraceIndex: Int): String {
    var depth = 0
    var index = openBraceIndex
    while (index < source.length) {
        when (source[index]) {
            '{' -> depth++
            '}' -> {
                depth--
                if (depth == 0) return source.substring(openBraceIndex, index + 1)
            }
        }
        index++
    }
    return source.substring(openBraceIndex)
}

class FolderControlsStructureTest {
    @Test
    fun folder_back_description_and_empty_states_use_previous_page_copy() {
        val screen = codeOf("ui/folder/FolderScreen.kt")
        assertTrue(
            "目录页根路径返回描述与空态按钮必须引用通用返回上一页资源",
            screen.contains("stringResource(R.string.folder_back)"),
        )
        assertFalse(
            "目录页不得继续使用返回媒体库文案",
            screen.contains("R.string.folder_back_to_library"),
        )
        val resDir = listOf(
            File(controlsWorkingDir, "src/main/res"),
            File(controlsWorkingDir, "app/src/main/res"),
        ).first { File(it, "values").isDirectory && File(it, "values-en").isDirectory }
        val zh = File(resDir, "values/strings_folder.xml").readText(Charsets.UTF_8)
        val en = File(resDir, "values-en/strings_folder.xml").readText(Charsets.UTF_8)
        assertTrue(
            "中文通用返回文案必须为返回上一页",
            zh.contains("""<string name="folder_back">返回上一页</string>"""),
        )
        assertTrue(
            "英文通用返回文案必须为 Back",
            en.contains("""<string name="folder_back">Back</string>"""),
        )
        assertTrue(
            "目录不存在说明必须指向返回上一页",
            zh.contains("返回上一页重新导入") && en.contains("Go back to import"),
        )
        assertTrue(
            "根目录空态说明必须指向返回上一页",
            zh.contains("返回上一页重新扫描") && en.contains("Go back to rescan"),
        )
    }

    @Test
    fun filter_chips_wrap_in_flow_row_instead_of_horizontal_scroll() {
        val code = codeOf("ui/folder/FolderControls.kt")
        val start = code.indexOf("internal fun FilterChipsRow(")
        val end = code.indexOf("internal fun ActiveFiltersSummaryRow(", start)
        assertTrue("应找到 FilterChipsRow", start >= 0 && end > start)
        val functionBody = code.substring(start, end)
        assertTrue("目录筛选芯片行必须使用 FlowRow 换行", functionBody.contains("FlowRow("))
        assertFalse("目录筛选芯片行不得继续使用横向滚动", functionBody.contains("horizontalScroll"))
    }

    @Test
    fun selection_action_bar_converges_into_shared_bar_with_overflow_menu() {
        val code = codeOf("ui/folder/FolderSelectionActionBar.kt")
        val start = code.indexOf("internal fun FolderSelectionActionBar(")
        assertTrue("应找到 FolderSelectionActionBar", start >= 0)
        val bar = code.substring(start)
        assertFalse("多选底栏不得使用横向滚动隐藏操作", bar.contains("horizontalScroll"))
        assertFalse("多选底栏不得依赖 rememberScrollState", bar.contains("rememberScrollState"))
        assertFalse("多选底栏不得再用 FlowRow 换行导致栏高抖动", bar.contains("FlowRow("))
        assertContainsAll(
            "多选底栏必须复用 W0 SelectionActionBar 与 SelectionActionBarButton 并保持必填 hint",
            bar,
            "SelectionActionBar(countText = selectionCountTitle)",
            "SelectionActionBarButton(",
            "AppIconButton(",
            "AppIconButtonOptions(",
            "hint =",
        )
        assertContainsAll(
            "主操作直出：收藏、标签（Sell）、更多（MoreVert）与移除（DeleteOutline danger）",
            bar,
            "AppIcons.StarBorder",
            "AppIcons.Star",
            "AppIcons.Sell",
            "AppIcons.MoreVert",
            "AppIcons.DeleteOutline",
            "tint = palette.danger",
        )
        assertContainsAll(
            "低频操作收进更多菜单：重命名、全选/取消全选、标记已播完、标记未播放（RotateCcw）与隐藏",
            bar,
            "AppDropdownMenu(",
            "AppDropdownMenuItem(",
            "folder_rename_title_content_description",
            "folder_select_all",
            "folder_deselect_all",
            "folder_mark_watched_content_description",
            "folder_mark_unwatched_content_description",
            "folder_hide_content_description",
            "AppIcons.CheckCircle",
            "AppIcons.RotateCcw",
            "AppIcons.VisibilityOff",
        )
        assertContainsAll(
            "菜单关闭归还触发焦点并保留状态描述与数量播报",
            bar,
            "returnFocusRequester = moreMenuTriggerRequester",
            "tagsStateDescription",
            "watchedStateDescription",
            "unwatchedStateDescription",
            "hideStateDescription",
            "removeStateDescription",
        )
        assertExcludesAll(
            "多选底栏不得保留旧 AppFocusIconButton 或总时长堆叠元素",
            bar,
            "AppFocusIconButton",
            "folder_selected_total_duration",
        )
    }

    @Test
    fun empty_directory_hidden_state_links_to_hidden_media_in_both_locales() {
        val screen = codeOf("ui/folder/FolderScreen.kt")
        val viewModel = codeOf("ui/folder/FolderViewModel.kt")
        assertTrue(
            "空目录 hiddenCount 大于 0 时展示隐藏说明与前往隐藏媒体主按钮",
            screen.contains("uiState.hiddenCount") &&
                screen.contains("R.string.folder_hidden_empty_title") &&
                screen.contains("R.plurals.folder_hidden_empty_description") &&
                screen.contains("R.string.folder_hidden_empty_open_hidden") &&
                screen.contains("onClick = onOpenHidden"),
        )
        assertTrue(
            "空目录隐藏计数按当前文件夹当前目录子树隐藏条目统计，不使用全库隐藏计数",
            viewModel.contains("repository.observeHiddenItems()") &&
                viewModel.contains("RelativeFolderTree.isWithinDirectory(item.parentPath, content.normalizedPath)") &&
                !viewModel.contains("observeHiddenCount"),
        )
        val nav = codeOf("ui/navigation/AppNavHost.kt")
        assertTrue(
            "AppNavHost 为目录路由注入隐藏媒体页跳转",
            nav.contains("onOpenHidden = { navController.navigate(Routes.HIDDEN) }"),
        )
        val resDir = listOf(
            File(controlsWorkingDir, "src/main/res"),
            File(controlsWorkingDir, "app/src/main/res"),
        ).first { File(it, "values").isDirectory && File(it, "values-en").isDirectory }
        val zh = File(resDir, "values/strings_folder.xml").readText(Charsets.UTF_8)
        val en = File(resDir, "values-en/strings_folder.xml").readText(Charsets.UTF_8)
        listOf(
            "folder_hidden_empty_title",
            "folder_hidden_empty_description",
            "folder_hidden_empty_open_hidden",
        ).forEach { key ->
            assertTrue("中文缺少 $key", zh.contains("\"$key\""))
            assertTrue("英文缺少 $key", en.contains("\"$key\""))
        }
        assertTrue("中文说明隐藏媒体恢复路径", zh.contains("隐藏的媒体"))
        assertTrue("英文说明隐藏媒体恢复路径", en.contains("Hidden media"))
    }

    @Test
    fun filter_chips_use_eight_dp_spacing_between_adjacent_controls() {
        val code = codeOf("ui/folder/FolderControls.kt")
        val start = code.indexOf("internal fun FilterChipsRow(")
        val end = code.indexOf("internal fun ActiveFiltersSummaryRow(", start)
        assertTrue("应找到 FilterChipsRow", start >= 0 && end > start)
        val functionBody = code.substring(start, end)
        assertTrue(
            "筛选芯片 FlowRow 横向与纵向间距必须均为 8dp",
            Regex("""verticalArrangement = Arrangement\.spacedBy\(Spacing\.s8\)""")
                .findAll(functionBody).count() >= 3 &&
                Regex("""horizontalArrangement = Arrangement\.spacedBy\(Spacing\.s8\)""")
                    .findAll(functionBody).count() >= 3,
        )
        assertFalse(
            "筛选芯片 FlowRow 不得保留 4dp 纵向间距",
            functionBody.contains("verticalArrangement = Arrangement.spacedBy(Spacing.s4)"),
        )
        val searchControls = codeOf("ui/search/SearchFilterControls.kt")
        assertTrue(
            "搜索筛选 FlowRow 纵向间距必须为 8dp 且不保留 4dp",
            Regex("""verticalArrangement = Arrangement\.spacedBy\(Spacing\.s8\)""")
                .findAll(searchControls).count() >= 2 &&
                !searchControls.contains("verticalArrangement = Arrangement.spacedBy(Spacing.s4)"),
        )
    }

    @Test
    fun filter_groups_expose_distinct_group_titles_as_content_description() {
        val code = codeOf("ui/folder/FolderControls.kt")
        val start = code.indexOf("internal fun FilterChipsRow(")
        assertTrue("应找到 FilterChipsRow", start >= 0)
        val functionBody = code.substring(start, code.indexOf("internal fun ActiveFiltersSummaryRow(", start))
        assertTrue(
            "播放状态分组 selectableGroup 必须带播放分组标题 contentDescription",
            Regex("""\.selectableGroup\(\)\s*\.semantics \{ contentDescription = playbackGroupLabel \}""")
                .containsMatchIn(functionBody),
        )
        assertTrue(
            "媒体类型分组 selectableGroup 必须带类型分组标题 contentDescription",
            Regex("""\.selectableGroup\(\)\s*\.semantics \{ contentDescription = mediaTypeGroupLabel \}""")
                .containsMatchIn(functionBody),
        )
        assertTrue(
            "分组标题取自 folder_filter_group_playback 与 folder_filter_group_type 资源",
            functionBody.contains("R.string.folder_filter_group_playback") &&
                functionBody.contains("R.string.folder_filter_group_type"),
        )
    }

    @Test
    fun filter_chips_collapse_to_single_compact_trigger_and_expand_with_saved_state() {
        val code = codeOf("ui/folder/FolderControls.kt")
        val screen = codeOf("ui/folder/FolderScreen.kt")
        val start = code.indexOf("internal fun FilterChipsRow(")
        assertTrue("应找到 FilterChipsRow", start >= 0)
        val functionBody = code.substring(start, code.indexOf("internal fun ActiveFiltersSummaryRow(", start))
        val toggleStart = code.indexOf("internal fun FolderFilterToggle(")
        assertTrue("应找到 FolderFilterToggle", toggleStart in 0 until start)
        val toggleBody = code.substring(toggleStart, start)
        assertTrue(
            "展开状态可由调用方托管，未托管时以 rememberSaveable 保存",
            functionBody.contains("var internalExpanded by rememberSaveable { mutableStateOf(false) }") &&
                functionBody.contains("expanded: Boolean? = null") &&
                screen.contains("var filtersExpanded by rememberSaveable { mutableStateOf(false) }"),
        )
        assertTrue(
            "折叠入口为单行紧凑筛选按钮并显示激活筛选计数",
            toggleBody.contains("AppClickableSurface(") &&
                toggleBody.contains("AppIcons.FilterList") &&
                toggleBody.contains("R.string.folder_filter_expand") &&
                toggleBody.contains("R.string.folder_filter_expand_with_count"),
        )
        assertTrue(
            "折叠入口提供 Button 角色、48dp 触达与展开/收起 stateDescription",
            toggleBody.contains("heightIn(min = AppComponentTokens.TouchTarget)") &&
                toggleBody.contains(".semantics { stateDescription = filterToggleState }") &&
                toggleBody.contains("R.string.folder_filter_expanded") &&
                toggleBody.contains("R.string.folder_filter_collapsed"),
        )
        assertTrue(
            "仅在展开后渲染完整 FlowRow 筛选芯片组",
            functionBody.contains("if (filtersExpanded) {") &&
                functionBody.indexOf("FlowRow(") > functionBody.indexOf("if (filtersExpanded) {"),
        )
        assertEquals(
            0,
            activeFolderFilterCount(
                playbackFilter = PlaybackFilter.ALL,
                mediaTypeFilter = MediaTypeFilter.ALL,
                onlyFavorites = false,
                selectedTagId = null,
            ),
        )
        assertEquals(
            1,
            activeFolderFilterCount(
                playbackFilter = PlaybackFilter.UNWATCHED,
                mediaTypeFilter = MediaTypeFilter.ALL,
                onlyFavorites = false,
                selectedTagId = null,
            ),
        )
        assertEquals(
            2,
            activeFolderFilterCount(
                playbackFilter = PlaybackFilter.ALL,
                mediaTypeFilter = MediaTypeFilter.VIDEO,
                onlyFavorites = true,
                selectedTagId = null,
            ),
        )
        assertEquals(
            3,
            activeFolderFilterCount(
                playbackFilter = PlaybackFilter.WATCHED,
                mediaTypeFilter = MediaTypeFilter.AUDIO,
                onlyFavorites = false,
                selectedTagId = 7L,
            ),
        )
    }

    @Test
    fun breadcrumb_and_active_filters_stay_in_list_header_while_filter_entry_moves_to_toolbar() {
        val screen = codeOf("ui/folder/FolderScreen.kt")
        assertTrue("应找到 topBar", screen.indexOf("topBar = {") >= 0)
        val topBarStart = screen.indexOf("internal fun FolderFilterPanel(")
        val topBarEnd = screen.indexOf("internal fun FolderSearchBlock(", topBarStart)
        assertTrue("应找到顶栏与筛选面板区块", topBarStart >= 0 && topBarEnd > topBarStart)
        val topBarBody = screen.substring(topBarStart, topBarEnd)
        assertFalse("topBar 不得再包含 BreadcrumbBar", topBarBody.contains("BreadcrumbBar("))
        assertFalse("topBar 不得再包含 ActiveFiltersSummaryRow", topBarBody.contains("ActiveFiltersSummaryRow("))
        assertTrue("筛选入口位于工具栏同一区域", topBarBody.contains("FolderFilterToggle("))
        assertTrue(
            "筛选面板只在展开时经 AnimatedVisibility 出现在工具栏下方",
            topBarBody.contains("AnimatedVisibility(") &&
                topBarBody.contains("visible = showFilterEntry && filtersExpanded") &&
                topBarBody.contains("FilterChipsRow("),
        )
        assertTrue(
            "筛选面板展开时隐藏单栏列表头摘要行，收起时才显示",
            screen.contains("uiState.hasActiveFilters && !filtersExpanded"),
        )
        assertTrue(
            "双窗格右栏筛选摘要由其面板展开状态隐藏，收起时才显示",
            screen.contains("uiState.hasActiveFilters && !dualPaneFiltersExpanded"),
        )

        val headerStart = screen.indexOf("internal fun FolderListHeader(")
        val headerEnd = screen.indexOf("internal fun FolderDualPaneHeader(", headerStart)
        assertTrue("FolderScreen 应构建 FolderListHeader 首项内容", headerStart >= 0 && headerEnd > headerStart)
        val headerSlice = screen.substring(headerStart, headerEnd)
        assertTrue(headerSlice.contains("BreadcrumbBar("))
        assertTrue(headerSlice.contains("ActiveFiltersSummaryRow("))
        assertFalse("筛选入口不再占用列表首项", headerSlice.contains("FilterChipsRow("))
        assertTrue(
            "网格与列表内容都必须接收 header 槽位",
            Regex("""header\s*=\s*listHeader""").findAll(screen).count() >= 2,
        )

        val content = rawCodeOf("ui/folder/FolderContent.kt")
        assertTrue(
            "网格内容把 header 作为 Lazy 首项渲染",
            content.contains("key = \"folder-header\"") &&
                content.contains("span = { GridItemSpan(maxLineSpan) }") &&
                content.contains("headerContent()"),
        )
        assertTrue(
            "列表内容把 header 作为 Lazy 首项渲染",
            Regex("""item\(key = "folder-header", contentType = "header"\)""").containsMatchIn(content),
        )
    }

    @Test
    fun expanded_filters_stack_group_titles_and_keep_favorites_in_own_row() {
        val code = codeOf("ui/folder/FolderControls.kt")
        val start = code.indexOf("internal fun FilterChipsRow(")
        assertTrue("应找到 FilterChipsRow", start >= 0)
        val functionBody = code.substring(start, code.indexOf("internal fun ActiveFiltersSummaryRow(", start))
        val expandedStart = functionBody.indexOf("if (filtersExpanded) {")
        assertTrue("应找到展开筛选区", expandedStart >= 0)
        val expanded = blockStartingAt(functionBody, functionBody.indexOf('{', expandedStart))
        val playbackTitle = expanded.indexOf("text = playbackGroupLabel")
        val playbackFlow = expanded.indexOf("contentDescription = playbackGroupLabel")
        val playbackChips = expanded.indexOf("PlaybackFilter.entries")
        assertTrue(
            "播放状态组标题必须独占一行并位于芯片 FlowRow 之前",
            playbackTitle in 0 until playbackFlow && playbackFlow < playbackChips,
        )
        val typeTitle = expanded.indexOf("text = mediaTypeGroupLabel")
        val typeFlow = expanded.indexOf("contentDescription = mediaTypeGroupLabel")
        val typeChips = expanded.indexOf("MediaTypeFilter.entries")
        assertTrue(
            "媒体类型组标题必须独占一行并位于芯片 FlowRow 之前",
            typeTitle in 0 until typeFlow && typeFlow < typeChips,
        )
        assertTrue(
            "展开筛选区必须按组使用 Column 纵向 8dp 间距",
            expanded.contains("Column(") &&
                Regex("""verticalArrangement = Arrangement\.spacedBy\(Spacing\.s8\)""")
                    .findAll(expanded).count() >= 3,
        )
        val favoritesFlowStart = expanded.indexOf("FlowRow(", expanded.indexOf("MediaTypeFilter.entries"))
        val typeFlowStart = expanded.lastIndexOf("FlowRow(", typeChips)
        val typeFlowBlock = expanded.substring(typeFlowStart, favoritesFlowStart)
        assertTrue("媒体类型 FlowRow 必须包含媒体类型芯片", typeFlowBlock.contains("MediaTypeFilter.entries"))
        assertFalse(
            "收藏开关不得被放进媒体类型芯片组",
            typeFlowBlock.contains("FilterToggleChip("),
        )
        val favoritesBlock = expanded.substring(favoritesFlowStart)
        assertTrue(
            "收藏开关必须独立成组/行并复用 FilterToggleChip",
            favoritesFlowStart > typeChips && favoritesBlock.contains("FilterToggleChip("),
        )
    }

    @Test
    fun folder_uses_shared_sort_queue_menus_and_global_notices() {
        val controls = rawCodeOf("ui/folder/FolderControls.kt")
        assertExcludesAll(
            "FolderControls 不得再保留私有排序与播放队列菜单副本",
            controls,
            "fun sortStateDescription(",
            "fun SortMenuOption(",
            "fun PlayQueueMenu(",
            "fun sortFieldLabelText(",
        )
        val screen = codeOf("ui/folder/FolderScreen.kt")
        assertContainsAll(
            "目录页必须复用共享 AppSortMenu 与 AppPlayQueueMenu",
            screen,
            "AppSortMenu(",
            "AppPlayQueueMenu(",
            "AppPlayQueueMenuItem(",
        )
        assertContainsAll(
            "播放队列菜单触发器改 QueueMusic，播放全部保留 PlaylistPlay，导出/导入为带文字菜单项且禁用 FileDownload",
            screen,
            "triggerIcon = AppIcons.QueueMusic",
            "icon = AppIcons.PlaylistPlay",
            "icon = AppIcons.Download",
            "icon = AppIcons.FileUpload",
        )
        assertExcludesAll(
            "播放队列菜单不得使用 FileDownload 图标",
            screen,
            "AppIcons.FileDownload",
        )
        assertFolderQueueMenuGuards(screen)
        assertFolderMessagesUseGlobalNotices(screen)
    }

    private fun assertFolderQueueMenuGuards(screen: String) {
        assertTrue(
            "加载中、加载失败、不存在或 folder 为空时不得展示播放队列主操作，正常空目录仍保留导入入口",
            Regex(
                """val showQueueMenu = folder != null &&\s*!uiState\.isLoading &&\s*!uiState\.loadFailed &&\s*!uiState\.notFound""",
            ).containsMatchIn(screen),
        )
        assertContainsAll(
            "加载中、加载失败、不存在或 folder 为空时不得展示播放队列主操作，正常空目录仍保留导入入口",
            screen,
            "if (showQueueMenu) {",
        )
        val queueMenuStart = screen.indexOf("private fun FolderQueueMenuTrigger(")
        val queueMenuEnd = screen.indexOf("private fun FolderSortControl(", queueMenuStart)
        assertTrue("应找到队列菜单触发按钮函数", queueMenuStart >= 0 && queueMenuEnd > queueMenuStart)
        val queueMenuBlock = screen.substring(queueMenuStart, queueMenuEnd)
        assertTrue(
            "队列菜单触发按钮绑定导入中禁用状态",
            queueMenuBlock.contains("enabled = !isImportingPlaylist"),
        )
    }

    private fun assertFolderMessagesUseGlobalNotices(screen: String) {
        assertContainsAll(
            "目录页消息必须经 LocalAppNoticeController 投递资源 AppNotice 全局提示",
            screen,
            "LocalAppNoticeController.current",
            "viewModel.messages.collectLatest",
            "message.toNotice(",
        )
        assertExcludesAll(
            "目录页不得再自建 Snackbar 宿主或调用旧撤销提示映射",
            screen,
            "snackbarHost",
            "SnackbarHostState",
            "AppUndoSnackbar",
            "showAppUndoSnackbar",
            "toAppUndoSnackbarMessage",
        )
        val messages = codeOf("ui/folder/FolderMessages.kt")
        assertContainsAll(
            "FolderMessages 将目录消息映射为 AppNotice 资源/复数提示并保留文本解析，不得直接操作 SnackbarHostState 或撤销映射",
            messages,
            "internal fun FolderMessage.toNotice(",
            "AppNoticeText.Resource(",
            "AppNoticeText.Quantity(",
            "internal fun FolderMessage.resolveText(context: Context)",
        )
        assertExcludesAll(
            "FolderMessages 不得直接操作 SnackbarHostState 或撤销映射",
            messages,
            "SnackbarHostState",
            "showSnackbar(",
            "currentSnackbarData",
            "AppUndoSnackbarMessage",
        )
    }

    @Test
    fun reversible_folder_operations_execute_directly_without_confirmation() {
        val screen = codeOf("ui/folder/FolderScreen.kt")
        assertTrue(
            "可逆操作直接调用 ViewModel：移除、隐藏、标记已看/未看、批量收藏",
            screen.contains("onRequestRemoveItem = { mediaId, _ -> viewModel.removeMedia(mediaId) }") &&
                screen.contains("onHideItem = viewModel::hideMedia") &&
                screen.contains("onMarkSelectedWatched = viewModel::markSelectedWatched") &&
                screen.contains("onMarkSelectedUnwatched = viewModel::resetSelectedWatched") &&
                screen.contains("onHideSelected = viewModel::hideSelectedMedia") &&
                screen.contains("onRemoveSelected = viewModel::removeSelectedMedia"),
        )
        assertTrue(
            "多选底栏回调直接触发最终动作，不打开确认弹窗",
            screen.contains("onRequestMarkWatched = onMarkSelectedWatched") &&
                screen.contains("onRequestMarkUnwatched = onMarkSelectedUnwatched") &&
                screen.contains("onRequestHide = onHideSelected") &&
                screen.contains("onRequestRemove = onRemoveSelected"),
        )
        assertFalse(
            "目录页不得再保留移除/标记已看/标记未看的确认弹窗与状态",
            screen.contains("RemoveSelectedMediaDialog(") ||
                screen.contains("MarkWatchedConfirmDialog(") ||
                screen.contains("MarkUnwatchedConfirmDialog(") ||
                screen.contains("showRemoveDialog") ||
                screen.contains("showMarkWatchedDialog") ||
                screen.contains("showMarkUnwatchedDialog"),
        )
    }

    @Test
    fun selection_mode_top_bar_keeps_directory_path_and_uses_single_top_bar() {
        val screen = codeOf("ui/folder/FolderScreen.kt")
        assertTrue(
            "多选顶栏在同一 AppTopBar 上切换标题与副标题，副标题保留当前目录相对路径",
            screen.contains("val topBarTitle = if (uiState.selectionMode) {") &&
                screen.contains("val selectionPathLabel = if (uiState.currentPath.isEmpty()) {") &&
                screen.contains("displayFolderName") &&
                screen.contains("uiState.selectionMode -> selectionPathLabel") &&
                screen.contains("uiState.selectionMode -> stringResource(R.string.folder_exit_selection)"),
        )
        assertEquals(
            "目录页顶栏只保留一个 AppTopBar 调用，多选状态就地切换而非双元素交叉淡入淡出",
            1,
            Regex("""\bAppTopBar\(""").findAll(screen).count(),
        )
    }

    @Test
    fun folder_toolbar_wraps_in_flow_row_and_animates_filter_panel_and_bottom_bar() {
        val screen = codeOf("ui/folder/FolderScreen.kt")
        assertContainsAll(
            "工具栏经 FlowRow 换行并保持 8dp 间距与居中对齐",
            screen,
            "FlowRow(",
            "horizontalArrangement = Arrangement.spacedBy(AppSpacing.controlGap)",
            "verticalArrangement = Arrangement.spacedBy(AppSpacing.controlGap)",
            "itemVerticalAlignment = Alignment.CenterVertically",
        )
        assertContainsAll(
            "视图切换与顶栏搜索改用 W0 AppIconButton 并传必填 hint",
            screen,
            "hint = viewModeLabel",
            "hint = folderSearchLabel",
        )
        assertExcludesAll(
            "视图切换与顶栏搜索不得使用旧 AppFocusIconButton",
            screen,
            "AppFocusIconButton",
        )
        assertContainsAll(
            "筛选面板与多选底栏显隐使用 Motion.Enter/Motion.Exit 淡入淡出与位移",
            screen,
            "AnimatedVisibility(",
            "Motion.Enter.spec",
            "Motion.Exit.spec",
            "Motion.Enter.offsetY",
            "Motion.Exit.offsetY",
            "enter = visibilityEnter",
            "exit = visibilityExit",
        )
        assertContainsAll(
            "多选操作栏移入 Scaffold bottomBar，顶部不再为多选操作栏叠加遮挡高度",
            screen,
            "bottomBar = {",
            "FolderSelectionActionBar(",
        )
        assertExcludesAll(
            "多选操作栏不得再使用旧固定高度常量",
            screen,
            "selectionActionBarHeightDp",
        )
        assertContainsAll(
            "双窗格条件改用 shouldShowFolderDualPane 并在叶目录保留左栏",
            screen,
            "shouldShowFolderDualPane(",
            "searchActive = uiState.isSearchActive",
            "searchExpanded = searchExpanded",
            "leftPaneVisible = !uiState.isSearchActive && !searchExpanded",
        )
        assertExcludesAll(
            "目录页不得残留旧颜色 token、旧 MaterialTheme 字阶与旧撤销组件",
            screen,
            "appColors",
            "MaterialTheme.typography",
            "AppUndoSnackbarHost",
        )
    }

    @Test
    fun text_buttons_in_folder_controls_inherit_shared_label_large_style() {
        val source = rawCodeOf("ui/folder/FolderControls.kt")
        val blocks = KotlinSourceScanner.callBlocks(source, "AppTextButton")
        assertTrue("FolderControls 应包含 AppTextButton 调用", blocks.isNotEmpty())
        val clearFilterBlock = blocks.firstOrNull { it.text.contains("folder_clear_filters") }
        assertTrue("应找到清除筛选文字按钮", clearFilterBlock != null)
        blocks.forEach { block ->
            assertFalse(
                "AppTextButton 文案不得显式覆盖 typography.label 或字重，应继承共享 labelLarge",
                Regex("""MaterialTheme\.typography\.label|\bfontWeight\b""").containsMatchIn(block.text),
            )
        }
    }
}
