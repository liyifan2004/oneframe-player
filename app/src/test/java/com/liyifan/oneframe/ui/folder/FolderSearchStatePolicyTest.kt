/*
[INPUT]: 依赖 JUnit 4、java.io.File、test/testing.KotlinSourceScanner 与主源码 ui.folder.shouldCollapseFolderSearch、ui.folder.shouldStackFolderSearchOptionsMeta
[OUTPUT]: 导出 FolderSearchStatePolicyTest（仅目录路径实际变化时收起搜索的纯规则、递归搜索子路径仅嵌套命中显示、rememberSaveable 搜索状态、搜索选项行字体倍率 ≥1.3× 计数下移独占整行并允许两行省略的纯规则与源码门禁、输入模式翻转不重跑首焦/补焦、仅聚焦成功才记录 lastRequestedKey 与 PredictiveBackHandler 优先级源码门禁，6 个用例）
[POS]: test/ui/folder 的目录搜索状态保持测试。锁定旋转或从播放页返回同一路径时不收起搜索栏且保留输入展开状态，大字号结果计数完整可读，首焦与 LifecycleResume 不因输入模式翻转重跑。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FolderSearchStatePolicyTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    @Test
    fun collapse_only_when_current_path_actually_changes() {
        assertFalse(shouldCollapseFolderSearch(previousPath = "", currentPath = ""))
        assertFalse(shouldCollapseFolderSearch(previousPath = "Movies", currentPath = "Movies"))
        assertTrue(shouldCollapseFolderSearch(previousPath = "", currentPath = "Movies"))
        assertTrue(shouldCollapseFolderSearch(previousPath = "Movies", currentPath = "Movies/2024"))
    }

    @Test
    fun recursive_search_subpath_only_shown_for_nested_hits() {
        val active = FolderUiState(searchQuery = "ep", searchRecursive = true, currentPath = "Season")
        assertEquals("Season/Extras", searchSubpathFor(active, "Season/Extras"))
        assertEquals("", searchSubpathFor(active, "Season"))
        assertEquals("", searchSubpathFor(active, ""))
        val nonRecursive = active.copy(searchRecursive = false)
        assertEquals("", searchSubpathFor(nonRecursive, "Season/Extras"))
        val inactive = active.copy(searchQuery = "  ")
        assertEquals("", searchSubpathFor(inactive, "Season/Extras"))
    }

    @Test
    fun search_options_stack_result_count_at_large_font_scale() {
        assertFalse(shouldStackFolderSearchOptionsMeta(1.0f))
        assertFalse(shouldStackFolderSearchOptionsMeta(1.29f))
        assertTrue(shouldStackFolderSearchOptionsMeta(1.3f))
        assertTrue(shouldStackFolderSearchOptionsMeta(2.0f))
        val source = KotlinSourceScanner.kotlinSources(mainJavaDir).first {
            KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/folder/FolderSearchBar.kt"
        }.readText(Charsets.UTF_8)
        val code = KotlinSourceScanner.maskNonCode(source)
        val optionsStart = code.indexOf("internal fun FolderSearchOptionsRow(")
        assertTrue("应找到 FolderSearchOptionsRow", optionsStart >= 0)
        val options = code.substring(optionsStart)
        assertTrue(
            "字体倍率 ≥1.3× 时结果计数下移独占一行并允许两行省略，360dp 2.0× 中英完整可读",
            code.contains("shouldStackFolderSearchOptionsMeta(LocalDensity.current.fontScale)") &&
                options.contains("if (stackMeta)") &&
                options.contains("Column(") &&
                options.contains("maxLines = 2") &&
                options.contains("overflow = TextOverflow.Ellipsis") &&
                options.contains(".fillMaxWidth()"),
        )
    }

    @Test
    fun folder_route_remembers_search_expansion_and_last_path() {
        val source = KotlinSourceScanner.kotlinSources(mainJavaDir).first {
            KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/folder/FolderScreen.kt"
        }.readText(Charsets.UTF_8)
        val code = KotlinSourceScanner.maskNonCode(source)
        assertTrue(
            "搜索展开状态必须经 rememberSaveable 保留",
            code.contains("var searchExpanded by rememberSaveable { mutableStateOf(false) }"),
        )
        assertTrue(
            "上次目录路径必须经 rememberSaveable 保留以区分配置重建与返回",
            code.contains("var lastSearchPath by rememberSaveable { mutableStateOf(uiState.currentPath) }"),
        )
        assertTrue(
            "LaunchedEffect 必须仅在 shouldCollapseFolderSearch 返回 true 时收起搜索",
            code.contains("if (!shouldCollapseFolderSearch(lastSearchPath, uiState.currentPath)) return@LaunchedEffect") &&
                code.contains("lastSearchPath = uiState.currentPath") &&
                code.contains("searchExpanded = false"),
        )
        assertFalse(
            "不得在 currentPath 的 LaunchedEffect 中无条件收起搜索",
            code.contains("LaunchedEffect(uiState.currentPath) {\n        searchExpanded = false"),
        )
    }

    @Test
    fun folder_focus_effects_ignore_input_mode_flip() {
        val source = KotlinSourceScanner.kotlinSources(mainJavaDir).first {
            KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/folder/FolderScreen.kt"
        }.readText(Charsets.UTF_8)
        val code = KotlinSourceScanner.maskNonCode(source)
        assertTrue(
            "首焦 LaunchedEffect 仅以 isReady/key 为键并经 rememberUpdatedState 读取输入模式",
            code.contains("val currentEnabled by rememberUpdatedState(enabled)") &&
                code.contains("LaunchedEffect(isReady, key)"),
        )
        assertFalse(
            "首焦 LaunchedEffect 不得以 enabled 为键",
            code.contains("LaunchedEffect(enabled, isReady, key)"),
        )
        assertTrue(
            "LifecycleResume 以状态 key 注册并经 rememberUpdatedState 读取输入模式",
            code.contains("LifecycleResumeEffect(initialFocusKey)") &&
                code.contains("val currentTelevisionOrKeyboardInput by rememberUpdatedState(televisionOrKeyboardInput)"),
        )
        assertFalse(
            "LifecycleResumeEffect 不得以输入模式为 key",
            code.contains("LifecycleResumeEffect(televisionOrKeyboardInput"),
        )
        assertTrue(
            "仅在聚焦成功后才写入 lastRequestedKey，失败后同 key 仍可补焦",
            code.contains("if (focused) lastRequestedKey = targetKey") &&
                !code.contains("lastRequestedKey = targetKey\n        withFrameNanos"),
        )
    }

    @Test
    fun folder_back_uses_predictive_back_handler_with_existing_priority() {
        val source = KotlinSourceScanner.kotlinSources(mainJavaDir).first {
            KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/folder/FolderScreen.kt"
        }.readText(Charsets.UTF_8)
        val code = KotlinSourceScanner.maskNonCode(source)
        assertTrue(
            "目录页必须使用 AppNavigationBackHandler 且按 canHandleBack 启用",
            code.contains("import com.liyifan.oneframe.ui.components.AppNavigationBackHandler") &&
                Regex("""AppNavigationBackHandler\(enabled = canHandleBack\)\s*\{\s*if \(playlistImport\.pendingImport != null\)""")
                    .containsMatchIn(code),
        )
        val handlerStart = code.indexOf("AppNavigationBackHandler(enabled = canHandleBack)")
        val handlerEnd = code.indexOf("val startVisiblePlayback", handlerStart)
        assertTrue("应找到目录返回处理块", handlerStart >= 0 && handlerEnd > handlerStart)
        val handler = code.substring(handlerStart, handlerEnd)
        val priorities = listOf(
            "playlistImport.pendingImport != null",
            "titleEditState.visible",
            "tagState.visible",
            "uiState.selectionMode",
            "viewModel.navigateUp()",
        ).map { token -> handler.indexOf(token) }
        assertTrue(
            "返回优先级保持待确认导入 → 标题编辑 → 标签弹层 → 多选 → 搜索 → 上级目录",
            priorities.all { it >= 0 } && priorities == priorities.sorted() && priorities.distinct().size == priorities.size,
        )
        assertFalse(
            "目录页不得残留旧 BackHandler 导入或调用",
            source.contains("import androidx.activity.compose.BackHandler") ||
                Regex("""(?<!AppNavigation)(?<!Predictive)BackHandler\s*[({]""").containsMatchIn(code),
        )
    }
}
