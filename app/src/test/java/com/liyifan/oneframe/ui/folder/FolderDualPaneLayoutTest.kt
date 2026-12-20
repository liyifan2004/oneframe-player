/*
[INPUT]: 依赖 JUnit 4、java.io.File、test/testing.KotlinSourceScanner；依赖主源码 domain（ScreenLayoutPolicy、ScreenWidthClass）与 ui.folder 纯规则 shouldUseFolderDualPane，并读取 ui/folder 下 FolderScreen.kt、FolderDualPane.kt、FolderMediaItems.kt、FolderUiState.kt、FolderViewModel.kt、FolderContent.kt 源码与 values/values-en strings_folder.xml
[OUTPUT]: 导出 FolderDualPaneLayoutTest（展开宽度子文件夹导航双窗格纯规则与源码门禁：宽度分级判定、shouldShowFolderDualPane 在展开宽度仅排除搜索态且叶目录保留左栏、FolderDualPane 左栏显隐用 Motion spring 过渡、FolderScreen 按 shouldShowFolderDualPane 判定双窗格并传 leftPaneVisible、左栏子文件夹导航语义与路径切换重置滚动、左栏大字号加宽、多选隐藏左栏面包屑与返回上级、右栏单栏同源媒体与筛选 header、右栏列表不限宽居中、scrollKey 区分双窗格与单栏、1dp 分隔与安全区不重复叠加、引导空态、子文件夹行仅 Role.Button 且元信息大字号两行、FolderUiState/ViewModel 无详情选中模型，7 个用例）
[POS]: test/ui/folder 的展开宽度子文件夹导航双窗格门禁。锁定仅 ScreenWidthClass.EXPANDED（≥840dp）启用双窗格且仅搜索态回退单栏，叶目录（无子文件夹）仍保留左栏显示祖先路径、返回上级与无子文件夹说明以免内容区宽度突变，左栏显隐以 Motion.medium/Motion.short spring 过渡，左栏点击子文件夹走同一 openDirectory 进入该目录、不加选中态，右栏复用 FolderGridContent/FolderListContent 渲染 uiState.items，紧凑/中等宽度路径保持原整页网格/列表，返回与单栏一致直接返回上级目录。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import com.liyifan.oneframe.domain.ScreenLayoutPolicy
import com.liyifan.oneframe.domain.ScreenWidthClass
import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FolderDualPaneLayoutTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun rawCodeOf(relativePath: String): String {
        if (relativePath == "ui/folder/FolderScreen.kt") return KotlinSourceScanner.folderScreenSource(mainJavaDir, mask = false)
        return KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == relativePath }
            .readText(Charsets.UTF_8)
    }

    private fun codeOf(relativePath: String): String = KotlinSourceScanner.maskNonCode(rawCodeOf(relativePath))

    @Test
    fun dual_pane_rule_enabled_only_at_expanded_width() {
        assertFalse(shouldUseFolderDualPane(ScreenWidthClass.COMPACT))
        assertFalse(shouldUseFolderDualPane(ScreenWidthClass.MEDIUM))
        assertTrue(shouldUseFolderDualPane(ScreenWidthClass.EXPANDED))
        assertFalse("839dp 仍属中等宽度保持单栏", shouldUseFolderDualPane(ScreenLayoutPolicy.widthClass(839f)))
        assertTrue("840dp 起进入展开宽度双窗格", shouldUseFolderDualPane(ScreenLayoutPolicy.widthClass(840f)))
    }

    @Test
    fun folder_screen_gates_dual_pane_to_expanded_directory_with_subfolders_only() {
        val screen = codeOf("ui/folder/FolderScreen.kt")
        val routeStart = screen.indexOf("fun FolderRoute(")
        val screenStart = screen.indexOf("internal fun FolderScreen(")
        assertTrue("应找到 FolderRoute 与 FolderScreen", routeStart >= 0 && screenStart > routeStart)
        val route = screen.substring(routeStart, screenStart)
        assertTrue(
            "FolderRoute 不持有详情选中模型，播放队列交接、播放全部与导出统一读取 uiState.items",
            route.contains("mediaIds = uiState.items.map { item -> item.id }") &&
                route.contains("uiState.items.map { item ->") &&
                route.contains("M3uEntry(title = item.title, uri = item.uri, durationMs = item.durationMs)") &&
                route.contains("val visibleIds = uiState.items.map { item -> item.id }"),
        )
        assertFalse(
            "FolderRoute 不得残留详情选中模型与宽度回落清空分支",
            route.contains("detailSubfolderPath") ||
                route.contains("detailItems") ||
                route.contains("clearDetailSubfolder") ||
                route.contains("onSelectDetailSubfolder") ||
                route.contains("LaunchedEffect(dualPane)") ||
                route.contains("visibleItems"),
        )
        val handlerStart = route.indexOf("AppNavigationBackHandler(enabled = canHandleBack)")
        val handlerEnd = route.indexOf("val startVisiblePlayback", handlerStart)
        assertTrue("应找到目录返回处理块", handlerStart >= 0 && handlerEnd > handlerStart)
        val handler = route.substring(handlerStart, handlerEnd)
        assertTrue(
            "系统返回在搜索之后直接返回上级目录，无清空详情选中分支",
            handler.contains("uiState.selectionMode") &&
                handler.contains("viewModel.navigateUp()") &&
                !handler.contains("detail") &&
                handler.indexOf("uiState.selectionMode") < handler.indexOf("viewModel.navigateUp()"),
        )
        assertTrue(
            "顶栏返回与系统返回都直接返回上级目录",
            route.contains("onNavigateUp = navigateUpAction(env)") &&
                route.contains("{ if (!viewModel.navigateUp()) onBack() }"),
        )

        val body = screen.substring(screenStart)
        val dualStart = body.indexOf("val dualPane = shouldShowFolderDualPane(")
        val dualEnd = body.indexOf("val notFoundShown", dualStart)
        assertTrue("FolderScreen 必须经 shouldShowFolderDualPane 判定双窗格", dualStart >= 0 && dualEnd > dualStart)
        val dualGate = body.substring(dualStart, dualEnd)
        assertTrue(
            "双窗格在展开宽度下仅搜索态收起，叶目录保留左栏",
            dualGate.contains("widthClass = windowSize.widthClass") &&
                dualGate.contains("searchActive = uiState.isSearchActive") &&
                dualGate.contains("searchExpanded = searchExpanded") &&
                !dualGate.contains("uiState.subfolders.isNotEmpty()"),
        )
        assertTrue(
            "展开宽度渲染 FolderDualPane 并传筛选 header 与左栏显隐，紧凑/中等宽度仍走原 FolderGridContent/FolderListContent 分支",
            body.contains("if (dualPane) {") &&
                body.contains("FolderDualPane(") &&
                body.contains("header = dualPaneHeader,") &&
                body.contains("leftPaneVisible = !uiState.isSearchActive && !searchExpanded") &&
                body.contains("} else if (uiState.gridMode) {") &&
                body.contains("header = listHeader,"),
        )
        assertTrue(
            "多选目标、播放队列计数、导出与进入多选入口统一读取 uiState.items",
            body.contains("val selectionTargets = remember(uiState.items)") &&
                body.contains("val visibleMediaCount = uiState.items.size") &&
                body.contains("if (uiState.items.isNotEmpty()) {"),
        )
        assertFalse(
            "FolderScreen 不得残留详情选中、详情媒体集合或 detail 滚动 key",
            body.contains("detailSubfolderPath") ||
                body.contains("detailItems") ||
                body.contains("detailHeader") ||
                body.contains("onSelectDetailSubfolder") ||
                body.contains("visibleItems") ||
                body.contains(":dual:"),
        )
        assertTrue(
            "scrollKey 必须区分双窗格与单栏，使右栏与单栏列表的条目索引基准不混用",
            rawCodeOf("ui/folder/FolderScreen.kt")
                .contains("val layoutTag = if (dualPane) \"dual\" else \"single\"") &&
                rawCodeOf("ui/folder/FolderScreen.kt").contains("append(':').append(layoutTag)"),
        )
        assertTrue(
            "必须提供展开宽度页面级 @Preview",
            screen.contains("@Preview(showBackground = true, widthDp = 1280, heightDp = 800)") &&
                screen.contains("private fun FolderScreenDualPanePreview()"),
        )
    }

    @Test
    fun folder_dual_pane_navigates_subfolders_and_reuses_current_directory_media_content() {
        val pane = codeOf("ui/folder/FolderDualPane.kt")
        assertTrue(
            "左栏宽度 280dp（大字号 ≥1.3× 加宽 56dp）并与右侧以 1dp borderSubtle 分隔",
            pane.contains("private val FolderDualPaneListWidth = AppThreshold.FolderDualPaneListMinWidth") &&
                pane.contains("private val FolderDualPaneLargeFontListWidth = AppThreshold.FolderDualPaneLargeFontListMinWidth") &&
                pane.contains("if (shouldWrapSubfolderMetaText(LocalDensity.current.fontScale))") &&
                pane.contains(".width(AppComponentTokens.ProgressSeparatorWidth)") &&
                pane.contains(".background(appDesignPalette.borderHairline)"),
        )
        assertTrue(
            "右栏列表保留 840dp 可读行宽并起始对齐，使列表首列与网格首列同样距分隔线一个栅格间距",
            pane.contains("contentAlignment = Alignment.TopStart") &&
                !pane.contains("constrainContentWidth"),
        )
        assertTrue(
            "右栏把跨布局锚点媒体 id 透传给网格与列表",
            pane.contains("anchorMediaId = anchorMediaId"),
        )
        assertTrue(
            "左栏复用 BreadcrumbBar、返回上级行与 SubfolderListRow 导航语义并调用与单栏相同的 onOpenDirectory",
            pane.contains("BreadcrumbBar(") &&
                pane.contains("R.string.folder_back_to_parent") &&
                pane.contains("SubfolderListRow(") &&
                pane.contains("onNavigate = actions.onOpenDirectory") &&
                pane.contains("onNavigateUp = actions.onNavigateUp") &&
                pane.contains("enabled = !uiState.selectionMode") &&
                pane.contains("onClick = { onNavigate(subfolder.path) }"),
        )
        assertFalse(
            "左栏不得引入选中状态、Role.Tab、selectableGroup 或 accentContainer 选中高亮",
            pane.contains("selected =") ||
                pane.contains("selectableGroup") ||
                pane.contains("Role.Tab") ||
                pane.contains("accentContainer") ||
                pane.contains("onSelectSubfolder"),
        )
        assertTrue(
            "切换目录时重置左栏滚动到顶部，避免面包屑与返回上级被滚出视口",
            pane.contains("LaunchedEffect(uiState.currentPath)") &&
                pane.contains("listState.scrollToItem(0)"),
        )
        val selectionGuardStart = pane.indexOf("if (!uiState.selectionMode) {")
        val selectionGuardEnd = pane.indexOf("if (uiState.subfolders.isNotEmpty())", selectionGuardStart)
        assertTrue(
            "多选态隐藏左栏面包屑与返回上级，与单栏隐藏 listHeader 一致",
            selectionGuardStart >= 0 &&
                selectionGuardEnd > selectionGuardStart &&
                pane.substring(selectionGuardStart, selectionGuardEnd).let { block ->
                    block.contains("BreadcrumbBar(") &&
                        block.contains("FolderBackToParentRow(") &&
                        block.contains("if (uiState.currentPath.isNotEmpty())")
                },
        )
        assertTrue(
            "右栏复用 FolderGridContent/FolderListContent 渲染当前目录直属媒体与 header",
            pane.contains("FolderGridContent(") &&
                pane.contains("FolderListContent(") &&
                pane.contains("header = header") &&
                pane.contains("uiState.copy(subfolders = emptyList())") &&
                pane.contains("innerPadding = rightPanePadding"),
        )
        assertFalse(
            "右栏不得拼接或新增详情媒体集合",
            pane.contains("detailItems") || pane.contains("visibleItems") || pane.contains("deriveFolderDetailItems"),
        )
        assertTrue(
            "右栏不重复叠加左栏已消费的起始安全区，分隔线两侧间距对称",
            pane.contains("start = Spacing.none,") &&
                pane.contains("end = innerPadding.calculateEndPadding(layoutDirection),") &&
                pane.contains("end = AppSpacing.screenHorizontal,"),
        )
        assertTrue(
            "有子文件夹但无直属媒体且非搜索/筛选态时右栏展示引导空态",
            pane.contains("uiState.subfolders.isNotEmpty()") &&
                pane.contains("uiState.mediaInDirectoryCount == 0") &&
                pane.contains("!uiState.hasActiveFilters") &&
                pane.contains("!uiState.isSearchActive") &&
                pane.contains("FolderNoDirectMediaEmpty(") &&
                pane.contains("R.string.folder_dual_pane_empty_title") &&
                pane.contains("R.string.folder_dual_pane_empty_description") &&
                pane.contains("EmptyState("),
        )
        assertTrue(
            "两栏各自声明 focusGroup 提供可聚焦区且不新增第二套按键/焦点方案",
            Regex("""\.focusGroup\(\)""").findAll(pane).count() >= 2 &&
                !pane.contains("onPreviewKeyEvent") &&
                !pane.contains("FocusRequester("),
        )
    }

    @Test
    fun dual_pane_keeps_left_pane_in_leaf_directories_and_animates_visibility() {
        assertFalse(shouldShowFolderDualPane(ScreenWidthClass.MEDIUM, searchActive = false, searchExpanded = false))
        assertTrue(shouldShowFolderDualPane(ScreenWidthClass.EXPANDED, searchActive = false, searchExpanded = false))
        assertFalse(shouldShowFolderDualPane(ScreenWidthClass.EXPANDED, searchActive = true, searchExpanded = false))
        assertFalse(shouldShowFolderDualPane(ScreenWidthClass.EXPANDED, searchActive = false, searchExpanded = true))
        val pane = codeOf("ui/folder/FolderDualPane.kt")
        assertTrue(
            "FolderDualPane 提供可选 leftPaneVisible 参数且左栏宽度与分隔线用 Motion spring 过渡",
            pane.contains("leftPaneVisible: Boolean = true") &&
                pane.contains("animateFloatAsState(") &&
                pane.contains("animationSpec = Motion.medium") &&
                pane.contains("animationSpec = Motion.short") &&
                pane.contains(".clipToBounds()"),
        )
        assertTrue(
            "叶目录无子文件夹时左栏展示无子文件夹说明",
            pane.contains("R.string.folder_dual_pane_no_subfolders") &&
                pane.contains("uiState.subfolders.isEmpty()"),
        )
        val resDir = listOf(
            File(workingDir, "src/main/res"),
            File(workingDir, "app/src/main/res"),
        ).first { File(it, "values").isDirectory && File(it, "values-en").isDirectory }
        val zh = File(resDir, "values/strings_folder.xml").readText(Charsets.UTF_8)
        val en = File(resDir, "values-en/strings_folder.xml").readText(Charsets.UTF_8)
        assertTrue(
            "中英文均登记叶目录无子文件夹说明文案",
            zh.contains("""<string name="folder_dual_pane_no_subfolders">""") &&
                en.contains("""<string name="folder_dual_pane_no_subfolders">"""),
        )
    }

    @Test
    fun dual_pane_empty_state_strings_exist_in_both_locales() {
        val resDir = listOf(
            File(workingDir, "src/main/res"),
            File(workingDir, "app/src/main/res"),
        ).first { File(it, "values").isDirectory && File(it, "values-en").isDirectory }
        val zh = File(resDir, "values/strings_folder.xml").readText(Charsets.UTF_8)
        val en = File(resDir, "values-en/strings_folder.xml").readText(Charsets.UTF_8)
        assertTrue(
            "中英文均登记双窗格无直属媒体引导空态文案",
            zh.contains("""<string name="folder_dual_pane_empty_title">""") &&
                zh.contains("""<string name="folder_dual_pane_empty_description">""") &&
                en.contains("""<string name="folder_dual_pane_empty_title">""") &&
                en.contains("""<string name="folder_dual_pane_empty_description">"""),
        )
    }

    @Test
    fun subfolder_list_row_keeps_navigation_button_semantics_only() {
        val items = codeOf("ui/folder/FolderMediaItems.kt")
        val start = items.indexOf("internal fun SubfolderListRow(")
        val end = items.indexOf("internal fun MediaListRow(", start)
        assertTrue("应找到 SubfolderListRow", start >= 0 && end > start)
        val row = items.substring(start, end)
        assertTrue(
            "子文件夹列表行保持 clickable(Role.Button)、打开文件夹标签与 48dp 最小触达",
            row.contains(".clickable(") &&
                row.contains("role = Role.Button") &&
                row.contains("R.string.folder_action_open_folder") &&
                row.contains("heightIn(min = AppComponentTokens.TouchTarget)") &&
                row.contains("MutableInteractionSource()") &&
                row.contains("rememberAppFocusIndicationForShape(") &&
                row.contains("interactionSource = interactionSource") &&
                row.contains("indication = focusIndication"),
        )
        assertFalse(
            "子文件夹列表行不再提供选中态、selectable 或 Role.Tab",
            row.contains("selected:") ||
                row.contains(".selectable(") ||
                row.contains("Role.Tab") ||
                row.contains("accentContainer") ||
                row.contains("SelectionBorderWidthCompact"),
        )
        assertTrue(
            "子文件夹列表行的元信息在大字号（≥1.3×）允许两行，避免左栏窄宽截断",
            row.contains("val metaMaxLines = if (shouldWrapSubfolderMetaText(LocalDensity.current.fontScale)) 2 else 1") &&
                row.contains("maxLines = metaMaxLines"),
        )
    }

    @Test
    fun folder_state_and_viewmodel_drop_detail_selection_model() {
        val uiState = codeOf("ui/folder/FolderUiState.kt")
        assertFalse(
            "FolderUiState 不得携带详情选中状态",
            uiState.contains("detailSubfolderPath") || uiState.contains("detailItems"),
        )
        val viewModel = codeOf("ui/folder/FolderViewModel.kt")
        assertFalse(
            "ViewModel 不得残留详情选中流、状态键、合并函数或 activeItems 包装",
            viewModel.contains("detailSubfolderPath") ||
                viewModel.contains("detailItems") ||
                viewModel.contains("activeItems") ||
                viewModel.contains("selectDetailSubfolder") ||
                viewModel.contains("clearDetailSubfolder") ||
                viewModel.contains("STATE_DETAIL_SUBFOLDER_PATH") ||
                viewModel.contains("folder_detail_subfolder_path") ||
                viewModel.contains("resolveFolderDetailPath") ||
                viewModel.contains("deriveFolderDetailItems") ||
                viewModel.contains("persistDetailSubfolderPath"),
        )
        assertTrue(
            "可见媒体批量与选择操作统一读取当前目录 items",
            viewModel.contains("uiState.value.items") &&
                viewModel.contains("state.items.map { it.toSelectionTarget() }") &&
                viewModel.contains("fun openDirectory(path: String)") &&
                viewModel.contains("fun navigateUp(): Boolean"),
        )
        val content = codeOf("ui/folder/FolderContent.kt")
        assertFalse(
            "FolderContent 移除详情路径与详情媒体推导纯规则",
            content.contains("resolveFolderDetailPath") || content.contains("deriveFolderDetailItems"),
        )
        assertTrue(
            "shouldUseFolderDualPane 仅保留 EXPANDED 规则",
            content.contains("internal fun shouldUseFolderDualPane(widthClass: ScreenWidthClass): Boolean") &&
                content.contains("widthClass == ScreenWidthClass.EXPANDED"),
        )
    }
}
