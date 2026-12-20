/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/search 源码与中英搜索/共享组件资源
[OUTPUT]: 导出 SearchRowLayoutPolicyTest（搜索结果迁移共享 MediaListRow/MediaRowStackPolicy/HighlightedText、顶栏复用共享 AppSortMenu、顶栏横向安全区与 micro 等宽计数、筛选芯片 8dp 间距、空库按钮文案与导入路由直达接线、收藏星标/成功失败消息映射与错误态中性 EmptyState 样式、最近搜索行共享焦点环/TAP 触觉/DeleteOutline 删除按钮与 8dp 间隔、隐藏空态跳转，10 个用例）
[POS]: test/ui/search 的搜索布局约束测试。锁定搜索结果复用共享无描边媒体行与共享高亮组件、顶栏输入区横向安全区、结果计数等宽数字、收藏星标与全局提示消息映射、最近搜索操作按钮语义与错误态中性 EmptyState 样式。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.search

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SearchRowLayoutPolicyTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun codeOf(path: String): String {
        val source = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        return KotlinSourceScanner.maskNonCode(source.readText(Charsets.UTF_8))
    }

    @Test
    fun search_top_bar_reuses_shared_sort_menu_and_drops_private_copy() {
        val screen = codeOf("ui/search/SearchScreen.kt")
        val sharedSortMenu = codeOf("ui/components/AppSortMenu.kt")
        assertTrue(
            "搜索顶栏必须复用共享 AppSortMenu 传入当前排序状态与回调",
            screen.contains("AppSortMenu(") &&
                screen.contains("sortField = uiState.sortField") &&
                screen.contains("sortDirection = uiState.sortDirection") &&
                screen.contains("onSortFieldChange = onSortFieldChange") &&
                screen.contains("onSortDirectionChange = onSortDirectionChange"),
        )
        val privateCopy = File(mainJavaDir, "com/liyifan/oneframe/ui/search/SearchSortMenu.kt")
        assertTrue("搜索页不得再保留私有 SearchSortMenu 文件", !privateCopy.exists())
        assertTrue(
            "共享 AppSortMenu 必须使用 AppDropdownMenu/AppDropdownMenuItem、48dp 触达与焦点归还",
            sharedSortMenu.contains("AppDropdownMenu(") &&
                sharedSortMenu.contains("AppDropdownMenuItem(") &&
                sharedSortMenu.contains("returnFocusRequester = triggerFocusRequester") &&
                sharedSortMenu.contains("heightIn(min = AppComponentTokens.TouchTarget)") &&
                sharedSortMenu.contains("AppComponentTokens.IconButtonSize"),
        )
    }

    @Test
    fun search_results_reuse_shared_media_row_stack_policy_and_highlighted_text() {
        val results = codeOf("ui/search/SearchResults.kt")
        assertTrue(
            "搜索结果必须复用共享 MediaListRow 与 MediaRowStackPolicy",
            results.contains("MediaListRow(") &&
                results.contains("MediaRowStackPolicy.shouldStackActions("),
        )
        assertTrue(
            "搜索结果必须复用共享 HighlightedText 高亮组件",
            results.contains("HighlightedText("),
        )
        assertFalse(
            "搜索结果不得再保留私有 ColorHighlightedText 或阈值副本",
            results.contains("ColorHighlightedText") ||
                results.contains("CompactRowWidthThreshold") ||
                results.contains("LargeFontScaleThreshold"),
        )
    }

    @Test
    fun search_screen_top_bar_consumes_horizontal_safe_drawing_insets() {
        val code = codeOf("ui/search/SearchScreen.kt")
        assertTrue(code.contains("WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)"))
        assertTrue(code.contains("windowInsetsPadding("))
        assertTrue(code.contains("micro.tabular()"))
    }

    @Test
    fun search_filter_chips_use_eight_dp_vertical_gap() {
        val code = codeOf("ui/search/SearchFilterControls.kt")
        assertTrue(
            "搜索筛选 FlowRow 横向与纵向间距必须均为 8dp",
            Regex("""horizontalArrangement = Arrangement\.spacedBy\(AppSpacing\.controlGap\)""")
                .findAll(code).count() >= 2 &&
                Regex("""verticalArrangement = Arrangement\.spacedBy\(Spacing\.s8\)""")
                    .findAll(code).count() >= 2,
        )
        assertFalse(
            "搜索筛选 FlowRow 不得保留 4dp 纵向间距",
            code.contains("verticalArrangement = Arrangement.spacedBy(Spacing.s4)"),
        )
    }

    @Test
    fun search_empty_library_action_copy_matches_import_navigation() {
        val screenRaw = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/search/SearchScreen.kt" }
            .readText(Charsets.UTF_8)
        val actionBlocks = KotlinSourceScanner.callBlocks(screenRaw, "AppPrimaryButton")
            .filter { block -> block.text.contains("R.string.search_empty_library_action") }
        assertTrue(
            "空库主按钮两处分支均经 onImportClick 直达导入路由且使用资源化文案",
            actionBlocks.size >= 2 && actionBlocks.all { block -> block.text.contains("onClick = onImportClick") },
        )
        assertTrue(
            "SearchRoute 与 SearchScreen 均接收并透传 onImportClick 回调",
            screenRaw.contains("onImportClick: () -> Unit") &&
                screenRaw.contains("onImportClick = onImportClick"),
        )
        val navRaw = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/navigation/AppNavHost.kt" }
            .readText(Charsets.UTF_8)
        assertTrue(
            "AppNavHost 为搜索页传入导入路由跳转",
            navRaw.contains("onImportClick = { navController.navigate(Routes.IMPORT) }"),
        )
        val resDir = listOf(
            File(workingDir, "src/main/res"),
            File(workingDir, "app/src/main/res"),
        ).first { File(it, "values").isDirectory && File(it, "values-en").isDirectory }
        val zh = File(resDir, "values/strings_search.xml").readText(Charsets.UTF_8)
        val en = File(resDir, "values-en/strings_search.xml").readText(Charsets.UTF_8)
        assertTrue(
            "中文空库按钮文案必须与导入行为一致",
            zh.contains("""<string name="search_empty_library_action">导入文件夹</string>"""),
        )
        assertTrue(
            "英文空库按钮文案必须与导入行为一致",
            en.contains("""<string name="search_empty_library_action">Import folder</string>"""),
        )
    }

    @Test
    fun recent_search_rows_use_shared_focus_ring_and_keep_semantics() {
        val code = codeOf("ui/search/SearchScreen.kt")
        val recentStart = code.indexOf("private fun RecentSearches(")
        val recentEnd = code.indexOf("@Composable\nprivate fun SearchInput(", recentStart)
        assertTrue("应找到 RecentSearches", recentStart >= 0 && recentEnd > recentStart)
        val recent = code.substring(recentStart, recentEnd)
        assertTrue(
            "最近搜索主点击行必须经 MutableInteractionSource 与 rememberAppFocusIndicationForShape 接入共享焦点环",
            recent.contains("rememberAppFocusIndicationForShape(") &&
                recent.contains("MutableInteractionSource()") &&
                recent.contains("interactionSource = rowInteractionSource") &&
                recent.contains("indication = rowFocusIndication"),
        )
        assertTrue(
            "最近搜索行必须保留 Role.Button、onClickLabel、48dp 触达与 TAP 触觉",
            recent.contains("role = Role.Button") &&
                recent.contains("onClickLabel = stringResource(R.string.search_history_click_label)") &&
                recent.contains("heightIn(min = AppComponentTokens.TouchTarget)") &&
                recent.contains(".appHaptic(HapticTier.TAP)"),
        )
        val deleteButtonStart = recent.indexOf("AppIconButton(")
        val gapSpacerIndex = recent.lastIndexOf(
            "Spacer(Modifier.width(AppSpacing.controlGap))",
            deleteButtonStart,
        )
        assertTrue(
            "最近搜索主行与删除按钮之间必须保留 8dp 间隔并为主行右侧留内边距，避免误触",
            deleteButtonStart > 0 &&
                gapSpacerIndex in 0 until deleteButtonStart &&
                recent.substring(0, gapSpacerIndex).contains("end = Spacing.s8"),
        )
        assertTrue(
            "删除搜索历史使用 DeleteOutline 图标并保留删除说明",
            recent.contains("icon = AppIcons.DeleteOutline") &&
                recent.contains("R.string.search_history_delete_format"),
        )
    }

    @Test
    fun search_results_show_favorite_star_and_screen_reports_favorite_feedback_and_error_style() {
        val results = codeOf("ui/search/SearchResults.kt")
        assertTrue(
            "已收藏搜索结果行必须在标题旁显示共享 Star 图标与收藏描述",
            results.contains("imageVector = AppIcons.Star") &&
                results.contains("R.string.search_favorite_indicator") &&
                results.contains("Modifier.size(AppIconSize.inline)"),
        )
        val screen = codeOf("ui/search/SearchScreen.kt")
        assertTrue(
            "收藏切换成功与失败都必须映射为 Snackbar 消息",
            screen.contains("SearchMessage.FavoriteUpdated") &&
                screen.contains("R.string.search_favorite_added_format") &&
                screen.contains("R.string.search_favorite_removed_format") &&
                screen.contains("R.string.search_favorite_update_failed"),
        )
        assertTrue(
            "搜索错误态必须保留 ErrorOutline 与 EmptyState 默认中性图标样式",
            screen.contains("icon = AppIcons.ErrorOutline") &&
                !screen.contains("errorContainerColor") &&
                !screen.contains("onErrorContainer") &&
                !screen.contains("iconTint =") &&
                !screen.contains("iconContainer ="),
        )
    }

    @Test
    fun search_error_copy_is_neutral_actionable_and_synced_in_both_languages() {
        val resDir = listOf(
            File(workingDir, "src/main/res"),
            File(workingDir, "app/src/main/res"),
        ).first { File(it, "values").isDirectory && File(it, "values-en").isDirectory }
        val zh = File(resDir, "values/strings_search.xml").readText(Charsets.UTF_8)
        val en = File(resDir, "values-en/strings_search.xml").readText(Charsets.UTF_8)
        assertTrue(
            "中文搜索失败文案必须中性可操作且不归因存储权限",
            zh.contains("""<string name="search_error_failed">搜索失败，请稍后重试</string>""") &&
                !zh.contains("存储权限"),
        )
        assertTrue(
            "英文搜索失败文案必须中性可操作且不归因存储权限",
            en.contains("""<string name="search_error_failed">Search failed. Try again.</string>""") &&
                !en.contains("storage access", ignoreCase = true),
        )
        val screen = codeOf("ui/search/SearchScreen.kt")
        assertTrue(
            "搜索错误态映射统一使用中性 failure 文案资源",
            Regex("""is SearchError\.Failed -> stringResource\(R\.string\.search_error_failed\)""")
                .containsMatchIn(screen),
        )
    }

    @Test
    fun search_hidden_empty_state_opens_hidden_media_instead_of_claiming_empty_library() {
        val screenRaw = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/search/SearchScreen.kt" }
            .readText(Charsets.UTF_8)
        val screen = KotlinSourceScanner.maskNonCode(screenRaw)
        assertTrue(
            "搜索页两处空库分支在 hiddenCount > 0 时展示隐藏说明与前往隐藏媒体主按钮",
            screen.contains("uiState.libraryEmpty && uiState.hiddenCount > 0") &&
                screen.contains("libraryEmpty && hiddenCount > 0") &&
                Regex("""R\.string\.search_hidden_empty_title""").findAll(screen).count() >= 2 &&
                Regex("""R\.plurals\.search_hidden_empty_description""").findAll(screen).count() >= 2 &&
                Regex("""R\.string\.search_hidden_empty_open_hidden""").findAll(screen).count() >= 2 &&
                Regex("""onClick = onOpenHidden""").findAll(screen).count() >= 2,
        )
        assertTrue(
            "SearchRoute 与 SearchScreen 接收并透传 onOpenHidden",
            screenRaw.contains("onOpenHidden: () -> Unit") &&
                screenRaw.contains("onOpenHidden = onOpenHidden"),
        )
        val navRaw = KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/navigation/AppNavHost.kt" }
            .readText(Charsets.UTF_8)
        assertTrue(
            "AppNavHost 为搜索路由注入隐藏媒体页跳转",
            navRaw.contains("onOpenHidden = { navController.navigate(Routes.HIDDEN) }"),
        )
        val resDir = listOf(
            File(workingDir, "src/main/res"),
            File(workingDir, "app/src/main/res"),
        ).first { File(it, "values").isDirectory && File(it, "values-en").isDirectory }
        val zh = File(resDir, "values/strings_search.xml").readText(Charsets.UTF_8)
        val en = File(resDir, "values-en/strings_search.xml").readText(Charsets.UTF_8)
        listOf(
            "search_hidden_empty_title",
            "search_hidden_empty_description",
            "search_hidden_empty_open_hidden",
        ).forEach { key ->
            assertTrue("中文缺少 $key", zh.contains("\"$key\""))
            assertTrue("英文缺少 $key", en.contains("\"$key\""))
        }
        assertTrue("中文说明隐藏媒体恢复路径", zh.contains("隐藏的媒体"))
        assertTrue("英文说明隐藏媒体恢复路径", en.contains("Hidden media"))
    }

    @Test
    fun search_empty_state_actions_follow_primary_and_secondary_button_rule() {
        val screen = codeOf("ui/search/SearchScreen.kt")
        val emptyStart = screen.indexOf("private fun EmptySearchResults(")
        val emptyEnd = screen.indexOf("private suspend fun FocusRequester.requestFocusVerified(", emptyStart)
        assertTrue("应找到 EmptySearchResults", emptyStart >= 0 && emptyEnd > emptyStart)
        val empty = screen.substring(emptyStart, emptyEnd)
        assertTrue(
            "空库空态导入动作使用 AppPrimaryButton",
            Regex("""AppPrimaryButton\(\s*text = stringResource\(R\.string\.search_empty_library_action\)""")
                .containsMatchIn(empty),
        )
        assertTrue(
            "单按钮无结果空态清除搜索动作使用 AppPrimaryButton 并保持紧凑",
            Regex("""AppPrimaryButton\(\s*text = stringResource\(R\.string\.search_clear_query\),\s*onClick = clearAndFocus,\s*leadingIcon = AppIcons\.Close,?\s*\)""")
                .containsMatchIn(empty),
        )
        assertTrue(
            "清除筛选与清除搜索双动作空态才使用 AppPrimaryButton + AppSecondaryButton 全宽等宽",
            Regex("""AppPrimaryButton\(\s*text = stringResource\(R\.string\.search_clear_filters\)[\s\S]{0,400}?AppSecondaryButton\(\s*text = stringResource\(R\.string\.search_clear_query\)""")
                .containsMatchIn(empty),
        )
    }
}
