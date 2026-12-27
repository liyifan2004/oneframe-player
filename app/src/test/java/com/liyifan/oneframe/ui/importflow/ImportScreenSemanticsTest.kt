/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；依赖主源码 ui.importflow.folderSelectionStateDescription、ui.importflow 的进度/底栏/顶栏刷新纯规则与 ImportScreen.kt、ImportComponents.kt、ImportSearchBar.kt、ImportSearchResults.kt、ImportViewModel.kt 源码
[OUTPUT]: 导出 ImportScreenSemanticsTest（导入行无障碍状态描述映射 3 个用例、系统返回经 PredictiveBackHandler 优先关闭搜索的 importBackAction 纯规则与搜索框接入 AppSearchField 1 个用例、权限快照编解码与 rememberSaveable 恢复 2 个用例，以及安全区/可滚动空态/空态单一主操作与受限空态主操作加次级链接/扫描失败条对称栅格/扫描取消焦点/扫描进度与 ViewModel 回调/受限横幅 AppStatusBanner 警告档 + 双动作/当前文件夹与文件夹行字阶及 Motion spring 与 SELECT/TAP 触觉/底栏单行摘要等宽数字/导入跳过单复数文案/错误语义条 AppStatusBanner Error 档/文件夹主点击行共享焦点环、AppTextButton 继承共享样式与搜索无结果 SearchOff 源码门禁）
[POS]: ui/importflow 的单元测试。锁定导入页交互纯规则与实现契约：状态描述互不混淆、系统返回优先关闭搜索、权限快照可跨重建还原、空态可滚动且不重复 IME 留白、受限横幅与错误状态条语义分档、层级字阶与 spring 动效、触觉接入与搜索无结果图标语义。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.importflow

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

private val semanticsWorkingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile

private val semanticsMainJavaDir: File by lazy {
    KotlinSourceScanner.resolveMainJavaDir(semanticsWorkingDir)
}

private fun componentsCode(): String = KotlinSourceScanner.kotlinSources(semanticsMainJavaDir).first {
    KotlinSourceScanner.relativePath(it, semanticsMainJavaDir) == "ui/importflow/ImportComponents.kt"
}.let { KotlinSourceScanner.maskNonCode(it.readText(Charsets.UTF_8)) }

private fun componentsSource(): String = KotlinSourceScanner.kotlinSources(semanticsMainJavaDir).first {
    KotlinSourceScanner.relativePath(it, semanticsMainJavaDir) == "ui/importflow/ImportComponents.kt"
}.readText(Charsets.UTF_8)

private fun importScreenSource(): String = KotlinSourceScanner.importScreenSource(semanticsMainJavaDir, mask = false)

private fun importScreenCode(): String = KotlinSourceScanner.importScreenSource(semanticsMainJavaDir, mask = true)

class ImportScreenSemanticsTest {
    @Test
    fun state_description_is_unselected_when_not_selected_nor_covered() {
        assertEquals("未选中", folderSelectionStateDescription(selected = false, coveredByAncestor = false))
    }

    @Test
    fun state_description_is_selected_when_directly_selected() {
        assertEquals("已选中", folderSelectionStateDescription(selected = true, coveredByAncestor = false))
    }

    @Test
    fun state_description_prefers_covered_by_ancestor() {
        assertEquals(
            "已包含在上级文件夹中",
            folderSelectionStateDescription(selected = true, coveredByAncestor = true),
        )
    }

    @Test
    fun system_back_closes_search_before_navigating_up() {
        assertEquals(
            ImportBackAction.CLOSE_SEARCH,
            importBackAction(searchExpanded = true, searchQuery = "movie", currentPath = "Movies"),
        )
        assertEquals(
            ImportBackAction.CLOSE_SEARCH,
            importBackAction(searchExpanded = true, searchQuery = "", currentPath = "Movies"),
        )
        assertEquals(
            ImportBackAction.CLOSE_SEARCH,
            importBackAction(searchExpanded = false, searchQuery = "movie", currentPath = "Movies"),
        )
        assertEquals(
            ImportBackAction.NAVIGATE_UP,
            importBackAction(searchExpanded = false, searchQuery = "", currentPath = "Movies"),
        )
        assertEquals(
            ImportBackAction.NAVIGATE_UP,
            importBackAction(searchExpanded = false, searchQuery = "  ", currentPath = "Movies"),
        )
        assertEquals(
            ImportBackAction.LEAVE,
            importBackAction(searchExpanded = false, searchQuery = "", currentPath = ""),
        )
        assertEquals(
            ImportBackAction.LEAVE,
            importBackAction(searchExpanded = false, searchQuery = "  ", currentPath = ""),
        )
        val code = importScreenCode()
        val raw = importScreenSource()
        assertTrue(
            "系统返回必须迁至 AppNavigationBackHandler 并经 importBackAction 分派搜索关闭与目录返回",
            code.contains("AppNavigationBackHandler(") &&
                code.contains("when (importBackAction(searchExpanded, uiState.searchQuery, uiState.currentPath))"),
        )
        assertFalse(
            "不得保留旧 BackHandler 导入",
            raw.contains("import androidx.activity.compose.BackHandler\n"),
        )
        assertTrue(
            "导入页首焦必须经共享 rememberInitialScreenFocusRequester",
            code.contains("rememberInitialScreenFocusRequester(") &&
                !code.contains("rememberFirstEntryFocusRequester("),
        )
        assertTrue(
            "LifecycleResume 以状态 key 注册并经 rememberUpdatedState 读取输入模式",
            code.contains("LifecycleResumeEffect(initialFocusKey)") &&
                code.contains("currentTelevisionOrKeyboardInput by rememberUpdatedState(televisionOrKeyboardInput)"),
        )
        assertFalse(
            "LifecycleResumeEffect 不得以输入模式为 key",
            code.contains("LifecycleResumeEffect(televisionOrKeyboardInput"),
        )
        val searchBar = KotlinSourceScanner.kotlinSources(semanticsMainJavaDir).first {
            KotlinSourceScanner.relativePath(it, semanticsMainJavaDir) == "ui/importflow/ImportSearchBar.kt"
        }.let { KotlinSourceScanner.maskNonCode(it.readText(Charsets.UTF_8)) }
        assertTrue(
            "导入搜索框焦点成败必须经 requestFocusBestEffort 与 moveFocusOrClear 判定",
            searchBar.contains("requestFocusBestEffort()") &&
                searchBar.contains("focusManager.moveFocusOrClear()") &&
                !searchBar.contains(".isFailure"),
        )
    }

    @Test
    fun permission_snapshot_encodes_and_decodes_without_losing_states() {
        val granted = PermissionSnapshot(
            granted = true,
            limited = false,
            permissionStates = listOf(true, false, true),
        )
        assertEquals("10|1,0,1", encodePermissionSnapshot(granted))
        assertEquals(granted, decodePermissionSnapshot(encodePermissionSnapshot(granted)))

        val limited = PermissionSnapshot(
            granted = true,
            limited = true,
            permissionStates = listOf(true),
        )
        assertEquals("11|1", encodePermissionSnapshot(limited))
        assertEquals(limited, decodePermissionSnapshot(encodePermissionSnapshot(limited)))

        val denied = PermissionSnapshot(
            granted = false,
            limited = false,
            permissionStates = emptyList(),
        )
        assertEquals("00", encodePermissionSnapshot(denied))
        assertEquals(denied, decodePermissionSnapshot(encodePermissionSnapshot(denied)))

        assertNull(decodePermissionSnapshot(null))
        assertNull(decodePermissionSnapshot(""))
        assertNull(decodePermissionSnapshot("2"))
        assertNull(decodePermissionSnapshot("20"))
        assertNull(decodePermissionSnapshot("10|1x"))
        assertNull(decodePermissionSnapshot("10|1,2"))
    }

    @Test
    fun permission_snapshot_is_saved_with_rememberSaveable_for_recreation() {
        val code = importScreenCode()
        assertTrue(
            "权限申请前快照必须编码为 String? 并经 rememberSaveable 保存",
            code.contains("var lastPermissionRequestSnapshotRaw by rememberSaveable") &&
                code.contains("encodePermissionSnapshot(readPermissionSnapshot(context))") &&
                code.contains("decodePermissionSnapshot(lastPermissionRequestSnapshotRaw)"),
        )
        assertFalse(
            "不得继续用非 saveable 的 remember 保存权限快照",
            code.contains("var lastPermissionRequestSnapshot by remember "),
        )
    }

    @Test
    fun scanning_progress_shows_stage_and_read_count_from_viewmodel_callbacks() {
        val screenCode = importScreenCode()
        assertTrue(
            "扫描加载态必须读取 uiState.scanProgress 并展示阶段与已读取数量",
            screenCode.contains("val scanProgress = uiState.scanProgress") &&
                screenCode.contains("scanProgress != null -> scanProgressText(scanProgress)") &&
                screenCode.contains("MediaScanStage.VIDEO") &&
                screenCode.contains("MediaScanStage.AUDIO") &&
                screenCode.contains("R.plurals.import_scanning_video_progress") &&
                screenCode.contains("R.plurals.import_scanning_audio_progress"),
        )
        assertTrue(
            "扫描进度文案为空时必须回退通用扫描文案",
            screenCode.contains("else -> stringResource(R.string.import_scanning)"),
        )
        val viewModelCode = KotlinSourceScanner.kotlinSources(semanticsMainJavaDir).first {
            KotlinSourceScanner.relativePath(it, semanticsMainJavaDir) == "ui/importflow/ImportViewModel.kt"
        }.let { KotlinSourceScanner.maskNonCode(it.readText(Charsets.UTF_8)) }
        assertTrue(
            "ImportViewModel 必须把 MediaStoreScanner.scan 的 onProgress 回调写入当前代际 scanProgress",
            viewModelCode.contains("MediaStoreScanner.scan(application.contentResolver) { progress ->") &&
                viewModelCode.contains("if (generation == scanGeneration)") &&
                viewModelCode.contains("_uiState.update { it.copy(scanProgress = progress) }"),
        )
        assertTrue(
            "扫描开始设初始进度，完成、失败与取消均清空 scanProgress",
            viewModelCode.contains("scanProgress = MediaScanProgressPolicy.initial()") &&
                viewModelCode.contains("scanProgress = null"),
        )
        val resDir = listOf(
            File(semanticsWorkingDir, "src/main/res"),
            File(semanticsWorkingDir, "app/src/main/res"),
        ).first { File(it, "values").isDirectory && File(it, "values-en").isDirectory }
        val zh = File(resDir, "values/strings_import.xml").readText(Charsets.UTF_8)
        val en = File(resDir, "values-en/strings_import.xml").readText(Charsets.UTF_8)
        assertTrue(
            "中文扫描进度资源需包含视频/音频阶段与已读取数量",
            zh.contains("import_scanning_video_progress") &&
                zh.contains("import_scanning_audio_progress") &&
                zh.contains("已读取 %1${'$'}d 项"),
        )
        assertTrue(
            "英文扫描进度资源需包含视频/音频阶段与已读取数量",
            en.contains("import_scanning_video_progress") &&
                en.contains("import_scanning_audio_progress") &&
                en.contains("%1${'$'}d item read") &&
                en.contains("%1${'$'}d items read"),
        )
    }

    @Test
    fun limited_access_banner_uses_warning_status_and_two_actions() {
        val code = componentsCode()
        val start = code.indexOf("internal fun LimitedAccessBanner(")
        val end = code.indexOf("private val GroupedCornerRadius", start)
        assertTrue("应找到 LimitedAccessBanner", start >= 0 && end > start)
        val body = code.substring(start, end)
        assertTrue(
            "受限横幅使用 AppStatusBanner 警告档承载说明，并由 FlowRow 放置主操作与次级链接",
            body.contains("AppStatusBanner(") &&
                body.contains("AppStatusBannerTone.Warning") &&
                body.contains("R.string.import_limited_access_title") &&
                body.contains("R.string.import_limited_access_message") &&
                body.contains("FlowRow(") &&
                body.contains("Arrangement.spacedBy(Spacing.s8, Alignment.End)") &&
                body.contains("R.string.import_select_more_videos") &&
                body.contains("R.string.import_go_to_settings"),
        )
        assertFalse(
            "受限横幅不得使用描边",
            body.contains("BorderStroke") || body.contains("border ="),
        )
        assertFalse(
            "受限横幅不得保留旧 surfaceElevated 或中性旧提示组件",
            body.contains("surfaceElevated") || body.contains("ImportNeutralStatusMessage"),
        )
    }

    @Test
    fun current_folder_card_uses_page_title_spring_and_shape_focus_ring() {
        val code = componentsCode()
        val start = code.indexOf("internal fun CurrentFolderCard(")
        val end = code.indexOf("private fun ImportedFolderMarkerLabel(", start)
        assertTrue("应找到 CurrentFolderCard", start >= 0 && end > start)
        val body = code.substring(start, end)
        assertTrue(
            "当前文件夹卡标题降到 item 字阶（低于区块标题）且选区背景使用 Motion spring",
            body.contains("style = AppTextStyles.item") &&
                body.contains("animationSpec = Motion.microSpring<Color>()") &&
                !body.contains("tween("),
        )
        assertTrue(
            "当前文件夹卡焦点环经 rememberAppFocusIndicationForShape 对齐 AppRadii.card 圆角",
            body.contains("val cardShape: Shape = RoundedCornerShape(AppRadii.card)") &&
                body.contains("rememberAppFocusIndicationForShape(") &&
                body.contains("CompositionLocalProvider(LocalIndication provides focusIndication)"),
        )
        assertTrue(
            "当前文件夹卡自定义 toggleable 触发 SELECT 触觉",
            body.contains("haptics.perform(HapticTier.SELECT)"),
        )
    }

    @Test
    fun folder_row_uses_item_caption_hierarchy_and_motion_spring() {
        val code = componentsCode()
        val start = code.indexOf("internal fun FolderNodeRow(")
        val end = code.indexOf("internal fun DirectMediaRow(", start)
        assertTrue("应找到 FolderNodeRow", start >= 0 && end > start)
        val body = code.substring(start, end)
        assertTrue(
            "文件夹行标题使用 item 15/500、说明与计数使用 caption 13/400，背景动画使用 Motion spring 而非 tween",
            body.contains("style = AppTextStyles.item") &&
                body.contains("style = AppTextStyles.caption") &&
                body.contains("AppTextStyles.caption.tabular()") &&
                body.contains("animationSpec = Motion.microSpring<Color>()") &&
                !body.contains("tween("),
        )
        assertTrue(
            "文件夹行复选框使用 W0 AppCheckbox 并支持搜索路径说明放在标题下方",
            body.contains("AppCheckbox(") &&
                body.contains("pathLabel: String? = null"),
        )
        assertTrue(
            "文件夹行进入区使用 TAP 触觉",
            body.contains("haptics.perform(HapticTier.TAP)"),
        )
    }

    @Test
    fun import_result_skipped_copy_distinguishes_single_and_multiple_files() {
        val resDir = listOf(
            File(semanticsWorkingDir, "src/main/res"),
            File(semanticsWorkingDir, "app/src/main/res"),
        ).first { File(it, "values").isDirectory && File(it, "values-en").isDirectory }
        val zh = File(resDir, "values/strings_import.xml").readText(Charsets.UTF_8)
        val en = File(resDir, "values-en/strings_import.xml").readText(Charsets.UTF_8)
        assertTrue(
            "中文单数 skipped 文案不得带「都」",
            zh.contains("""<item quantity="one">%1${'$'}d 个媒体文件已在媒体库中</item>"""),
        )
        assertTrue(
            "中文复数 skipped 文案保留「都」",
            zh.contains("""<item quantity="other">%1${'$'}d 个媒体文件都已在媒体库中</item>"""),
        )
        assertTrue(
            "英文单数 skipped 文案使用单数谓语",
            en.contains("""<item quantity="one">%1${'$'}d media file is already in your media library</item>"""),
        )
        assertTrue(
            "英文复数 skipped 文案使用复数谓语",
            en.contains("""<item quantity="other">%1${'$'}d media files are already in your media library</item>"""),
        )
    }

    @Test
    fun selected_folder_summary_uses_single_line_tabular_numbers() {
        val code = componentsCode()
        val raw = componentsSource()
        assertTrue(
            "底部栏已选摘要使用单行复合复数资源与等宽数字",
            code.contains("R.plurals.import_selection_summary_format") &&
                code.contains("AppTextStyles.caption.tabular()") &&
                raw.contains("import_selection_summary_format"),
        )
        assertFalse(
            "底部栏不再保留已选名称预览",
            code.contains("selectedFolderNames") ||
                code.contains("import_selected_names_preview_format"),
        )
    }

    @Test
    fun permission_content_scaffold_consumes_safe_drawing_insets() {
        val code = importScreenCode()
        val start = code.indexOf("fun PermissionContent(")
        val end = code.indexOf("fun ImportContent(", start)
        assertTrue("应找到 PermissionContent 函数", start >= 0 && end > start)
        val permissionCode = code.substring(start, end)
        assertTrue(
            "PermissionContent Scaffold 必须设置 contentWindowInsets = WindowInsets.safeDrawing",
            permissionCode.contains("contentWindowInsets = WindowInsets.safeDrawing"),
        )
        assertTrue(
            "PermissionContent 内容必须消费 Scaffold 内边距",
            permissionCode.contains("consumeWindowInsets(padding)"),
        )
    }

    @Test
    fun full_screen_permission_and_empty_states_are_scrollable_without_duplicate_ime_padding() {
        val code = importScreenCode()
        val permissionStart = code.indexOf("fun PermissionContent(")
        val permissionEnd = code.indexOf("fun ImportContent(", permissionStart)
        assertTrue("应找到 PermissionContent 函数", permissionStart >= 0 && permissionEnd > permissionStart)
        val permissionCode = code.substring(permissionStart, permissionEnd)
        assertTrue(
            "PermissionContent 必须可垂直滚动",
            permissionCode.contains("verticalScroll(rememberScrollState())"),
        )
        assertTrue(
            "PermissionContent 必须保留安全 drawing 内边距消费与底部留白",
            permissionCode.contains("consumeWindowInsets(padding)") &&
                permissionCode.contains("padding(bottom = AppLayout.screenBottom)"),
        )
        assertTrue(
            "PermissionContent 已由 safeDrawing padding 含 IME，不得再叠加 imePadding",
            !permissionCode.contains("imePadding()"),
        )
        val scrollModifierStart = code.indexOf("fun importFullScreenScrollModifier(")
        assertTrue("应找到全屏空态滚动容器修饰符", scrollModifierStart >= 0)
        val scrollModifier = code.substring(scrollModifierStart, (scrollModifierStart + 900).coerceAtMost(code.length))
        assertTrue(
            "导入无媒体/错误/取消空态必须可垂直滚动并保留底部安全留白",
            scrollModifier.contains("verticalScroll(rememberScrollState())") &&
                scrollModifier.contains("padding(bottom = AppLayout.screenBottom)"),
        )
        assertTrue(
            "导入全屏空态不得重复叠加 imePadding",
            !scrollModifier.contains("imePadding()"),
        )
        val noMediaStart = code.indexOf("fun ImportNoMediaState(")
        assertTrue("应找到无媒体空态分支", noMediaStart >= 0)
        val noMediaBranch = code.substring(noMediaStart, (noMediaStart + 1200).coerceAtMost(code.length))
        assertTrue(
            "导入无媒体空态复用全屏滚动容器",
            noMediaBranch.contains("importFullScreenScrollModifier("),
        )
        assertTrue(
            "导入无媒体空态不得重复叠加 imePadding",
            !noMediaBranch.contains("imePadding()"),
        )
        val errorStart = code.indexOf("fun ImportScanErrorState(")
        assertTrue("应找到扫描错误空态分支", errorStart >= 0)
        val errorBranch = code.substring(errorStart, (errorStart + 900).coerceAtMost(code.length))
        assertTrue("扫描错误空态复用全屏滚动容器", errorBranch.contains("importFullScreenScrollModifier("))
        assertTrue("扫描错误空态不得重复叠加 imePadding", !errorBranch.contains("imePadding()"))
        val cancelStart = code.indexOf("fun ImportScanCancelledState(")
        assertTrue("应找到扫描取消空态分支", cancelStart >= 0)
        val cancelBranch = code.substring(cancelStart, (cancelStart + 900).coerceAtMost(code.length))
        assertTrue("扫描取消空态复用全屏滚动容器", cancelBranch.contains("importFullScreenScrollModifier("))
        assertTrue("扫描取消空态不得重复叠加 imePadding", !cancelBranch.contains("imePadding()"))
    }

    @Test
    fun scan_error_bar_uses_symmetric_sixteen_dp_grid() {
        val code = importScreenCode()
        val anchor = code.indexOf("if (errorMessage is ImportError.ScanFailed)")
        assertTrue("应找到扫描失败错误条分支", anchor >= 0)
        val block = code.substring(anchor, (anchor + 1400).coerceAtMost(code.length))
        assertTrue(
            "扫描失败错误条起始边距必须为 safeStart + groupedInset + rowContentInset",
            block.contains("start = safeStart + AppLayout.groupedInset + AppLayout.rowContentInset"),
        )
        assertTrue(
            "扫描失败错误条结束边距必须为 safeEnd + groupedInset + rowContentInset",
            block.contains("end = safeEnd + AppLayout.groupedInset + AppLayout.rowContentInset"),
        )
    }

    @Test
    fun scanning_state_focuses_cancel_button_and_hands_off_to_content() {
        val source = importScreenSource()
        val stripped = KotlinSourceScanner.stripComments(source)
        val code = importScreenCode()
        assertTrue(
            "首次扫描期间必须生成 loading-cancel 初始焦点 key",
            stripped.contains("uiState.isLoading -> \"loading-cancel\""),
        )
        assertTrue(
            "纯导入无目录树态不得抢占初始焦点",
            code.contains("importingWithoutTree -> null"),
        )
        val loadingStart = code.indexOf("fun ImportLoadingState(")
        assertTrue("应找到扫描/导入加载分支", loadingStart >= 0)
        val errorStart = code.indexOf("fun ImportScanErrorState(", loadingStart)
        assertTrue("应找到扫描错误空态分支", errorStart > loadingStart)
        val loadingBranch = code.substring(loadingStart, errorStart)
        assertTrue(
            "取消扫描按钮必须挂 focusRequester 承接 TV/键盘初始焦点",
            loadingBranch.contains("R.string.import_cancel_scan") &&
                loadingBranch.contains("Modifier.focusRequester(initialFocusRequester)"),
        )
        assertTrue(
            "扫描结束内容首项经 initialFocusGroup 承接焦点",
            code.contains("Modifier.initialFocusGroup(initialFocusRequester)"),
        )
    }

    @Test
    fun empty_state_single_rescue_action_uses_primary_button() {
        val screen = importScreenCode()
        val errorStart = screen.indexOf("fun ImportScanErrorState(")
        val cancelledStart = screen.indexOf("fun ImportScanCancelledState(", errorStart)
        val noMediaStart = screen.indexOf("fun ImportNoMediaState(", cancelledStart)
        val contentStart = screen.indexOf("@Composable", noMediaStart + 1).let { index ->
            if (index == -1) screen.length else index
        }
        assertTrue(
            "应找到扫描错误、扫描取消与无媒体空态分支",
            errorStart >= 0 &&
                cancelledStart > errorStart &&
                noMediaStart > cancelledStart &&
                contentStart > noMediaStart,
        )
        val errorBranch = screen.substring(errorStart, cancelledStart)
        assertTrue(
            "扫描错误空态唯一重试救援动作使用 AppPrimaryButton 且保持单按钮紧凑",
            errorBranch.contains("AppPrimaryButton(") &&
                errorBranch.contains("R.string.import_retry") &&
                !errorBranch.contains("AppSecondaryButton(") &&
                !errorBranch.contains("fillMaxWidth()"),
        )
        val cancelledBranch = screen.substring(cancelledStart, noMediaStart)
        assertTrue(
            "扫描取消空态唯一重新扫描救援动作使用 AppPrimaryButton 且保持单按钮紧凑",
            cancelledBranch.contains("AppPrimaryButton(") &&
                cancelledBranch.contains("R.string.import_rescan") &&
                !cancelledBranch.contains("AppSecondaryButton(") &&
                !cancelledBranch.contains("fillMaxWidth()"),
        )
        val noMediaBranch = screen.substring(noMediaStart, contentStart)
        val actionStart = noMediaBranch.indexOf("action = {")
        val limitedStart = noMediaBranch.indexOf("if (limitedAccess) {", actionStart)
        val limitedEnd = noMediaBranch.indexOf("} else {", limitedStart)
        assertTrue(
            "无媒体空态应区分受限访问与非受限分支",
            actionStart >= 0 &&
                limitedStart >= actionStart &&
                limitedEnd > limitedStart,
        )
        val limitedBranch = noMediaBranch.substring(limitedStart, limitedEnd)
        val singleBranch = noMediaBranch.substring(limitedEnd)
        assertTrue(
            "受限空态只保留一个主操作与一个次级链接，不再提供第三个重新扫描按钮",
            limitedBranch.contains("AppPrimaryButton(") &&
                limitedBranch.contains("R.string.import_select_more_videos") &&
                limitedBranch.contains("AppTextButton(") &&
                limitedBranch.contains("R.string.import_go_to_settings") &&
                !limitedBranch.contains("AppSecondaryButton(") &&
                !limitedBranch.contains("R.string.import_rescan"),
        )
        assertTrue(
            "非受限无媒体空态唯一重新扫描救援动作使用 AppPrimaryButton 且保持单按钮紧凑",
            singleBranch.contains("AppPrimaryButton(") &&
                singleBranch.contains("R.string.import_rescan") &&
                !singleBranch.contains("AppSecondaryButton(") &&
                !singleBranch.contains("fillMaxWidth()"),
        )
        val searchResults = KotlinSourceScanner.kotlinSources(semanticsMainJavaDir).first {
            KotlinSourceScanner.relativePath(it, semanticsMainJavaDir) == "ui/importflow/ImportSearchResults.kt"
        }.let { KotlinSourceScanner.maskNonCode(it.readText(Charsets.UTF_8)) }
        val emptyStateStart = searchResults.indexOf("EmptyState(")
        assertTrue("应找到搜索结果无结果空态", emptyStateStart >= 0)
        val emptyStateBlock = searchResults.substring(emptyStateStart)
        assertTrue(
            "搜索结果无结果空态使用 SearchOff 图标与唯一清除搜索主按钮",
            emptyStateBlock.contains("AppIcons.SearchOff") &&
                emptyStateBlock.contains("AppPrimaryButton(") &&
                emptyStateBlock.contains("R.string.import_clear_search") &&
                !emptyStateBlock.contains("AppSecondaryButton("),
        )
        val components = componentsCode()
        val bannerStart = components.indexOf("internal fun LimitedAccessBanner(")
        val bannerEnd = components.indexOf("private val GroupedCornerRadius", bannerStart)
        val banner = components.substring(bannerStart, bannerEnd)
        assertFalse(
            "受限横幅不得使用 AppSecondaryButton",
            banner.contains("AppSecondaryButton("),
        )
    }

    @Test
    fun limited_access_empty_state_offers_request_more_and_settings_actions() {
        val code = importScreenCode()
        val branchStart = code.indexOf("fun ImportNoMediaState(")
        assertTrue("应找到无媒体空态分支", branchStart >= 0)
        val branch = code.substring(branchStart, (branchStart + 6000).coerceAtMost(code.length))
        assertTrue("受限访问空态需判断 limitedAccess", branch.contains("if (limitedAccess)"))
        assertTrue(
            "受限访问空态需提供选择更多视频入口",
            branch.contains("R.string.import_select_more_videos"),
        )
        assertTrue(
            "受限访问空态需提供去系统设置入口",
            branch.contains("R.string.import_go_to_settings") && branch.contains("onOpenSettings"),
        )
        assertTrue("受限空态文案使用专门说明", branch.contains("R.string.import_no_media_limited_description"))
    }

    @Test
    fun import_failures_use_semantic_status_banners_by_tone() {
        val screen = importScreenCode()
        val components = componentsCode()
        assertFalse(
            "导入页不得使用旧 error 红色状态提示组件",
            screen.contains("AppMessageSeverity.ERROR"),
        )
        assertFalse(
            "导入页不得保留中性 Info 状态提示组件",
            screen.contains("ImportNeutralStatusMessage(") ||
                components.contains("ImportNeutralStatusMessage(") ||
                screen.contains("ImportNeutralStatusMessage"),
        )
        val permissionStart = screen.indexOf("fun PermissionContent(")
        val permissionEnd = screen.indexOf("fun scanProgressText(", permissionStart)
        val permission = screen.substring(permissionStart, permissionEnd)
        assertTrue(
            "权限永久拒绝使用 AppStatusBanner Error 档",
            permission.contains("permanentlyDenied") &&
                permission.contains("AppStatusBannerTone.Error") &&
                permission.contains("R.string.import_permission_denied_message"),
        )
        assertTrue(
            "权限软拒绝使用 AppStatusBanner Warning 档",
            permission.contains("AppStatusBannerTone.Warning") &&
                permission.contains("R.string.import_permission_denied_soft_message"),
        )
        val scanFailedAnchor = screen.indexOf("if (errorMessage is ImportError.ScanFailed)")
        assertTrue("应找到扫描失败状态条分支", scanFailedAnchor >= 0)
        val scanFailedBlock = screen.substring(scanFailedAnchor, (scanFailedAnchor + 1600).coerceAtMost(screen.length))
        assertTrue(
            "扫描失败状态条使用 AppStatusBanner Error 档",
            scanFailedBlock.contains("AppStatusBanner(") &&
                scanFailedBlock.contains("AppStatusBannerTone.Error"),
        )
        val bottomStart = components.indexOf("internal fun ImportBottomBar(")
        val bottomEnd = components.indexOf("internal fun LimitedAccessBanner(", bottomStart)
        assertTrue("应找到 ImportBottomBar", bottomStart >= 0 && bottomEnd > bottomStart)
        val bottom = components.substring(bottomStart, bottomEnd)
        assertTrue(
            "导入底栏失败提示使用 AppStatusBanner Error 档",
            bottom.contains("AppStatusBanner(") &&
                bottom.contains("AppStatusBannerTone.Error"),
        )
        val viewModel = KotlinSourceScanner.kotlinSources(semanticsMainJavaDir).first {
            KotlinSourceScanner.relativePath(it, semanticsMainJavaDir) == "ui/importflow/ImportViewModel.kt"
        }.let { KotlinSourceScanner.maskNonCode(it.readText(Charsets.UTF_8)) }
        assertTrue(
            "选择变化时静默清除旧导入失败瞬时错误",
            viewModel.contains("state.errorMessage is ImportError.ImportFailed") &&
                viewModel.contains("errorMessage = null"),
        )
    }

    @Test
    fun folder_row_main_click_area_has_shared_focus_ring() {
        val components = componentsCode()
        val start = components.indexOf("internal fun FolderNodeRow(")
        val end = components.indexOf("internal fun DirectMediaRow(", start)
        assertTrue("应找到 FolderNodeRow", start >= 0 && end > start)
        val body = components.substring(start, end)
        assertTrue(
            "文件夹主点击行使用共享 MutableInteractionSource 与 appFocusRing 绘制焦点环",
            body.contains("val enterInteractionSource = remember { MutableInteractionSource() }") &&
                body.contains(".appFocusRing(") &&
                body.contains("interactionSource = enterInteractionSource") &&
                body.contains("drawPressOverlay = true") &&
                body.contains("clickable(") &&
                body.contains("indication = null") &&
                body.contains("enabled = enabled") &&
                body.contains("onClickLabel = stringResource(R.string.import_enter_folder_action)") &&
                body.contains("role = Role.Button"),
        )
    }

    @Test
    fun import_text_buttons_inherit_shared_label_large_style() {
        val source = componentsSource()
        val blocks = KotlinSourceScanner.callBlocks(source, "AppTextButton")
        assertTrue("ImportComponents 应包含 AppTextButton 调用", blocks.isNotEmpty())
        val inlineLabels = listOf(
            "import_selected_folders_manage",
            "import_go_to_settings",
        )
        inlineLabels.forEach { label ->
            assertTrue("应找到内联文字按钮 $label", blocks.any { it.text.contains(label) })
        }
        blocks.forEach { block ->
            assertFalse(
                "ImportComponents AppTextButton 文案不得显式覆盖 typography.label 或字重，应继承共享 labelLarge",
                Regex("""MaterialTheme\.typography\.label|\bfontWeight\b""").containsMatchIn(block.text),
            )
        }
    }
}
