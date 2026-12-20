/*
[INPUT]: 依赖 JUnit 4、java.io.File、test/testing.KotlinSourceScanner 与主源码 ui.folder.shouldAutoFocusFolderSearch、FolderSearchBar.kt、FolderScreen.kt 源码
[OUTPUT]: 导出 FolderSearchAutoFocusTest（自动聚焦纯规则 1 个用例、FolderSearchInput 仅在用户点击展开且无搜索词时触屏聚焦并复用 W0 AppSearchField 的源码门禁 1 个用例、目录与导入搜索清除后按输入模式回焦且仅触屏聚焦成功弹软键盘的源码门禁 1 个用例、FolderRoute 仅在 onOpenSearch 置位 searchAutoFocus 并清除的源码门禁 1 个用例）
[POS]: test/ui/folder 的目录搜索键盘门禁。锁定旋转恢复、返回或已有搜索词时不自动聚焦弹出软键盘，仅触屏点击搜索图标首次展开触发；清除分支清空查询后复用 requestInputFocus 回焦输入框，触屏聚焦成功才弹软键盘、TV/键盘不弹 IME；搜索输入复用 W0 AppSearchField（内置清除按钮带 clearHint），FolderSearchInput 只保留自动聚焦与焦点归还胶水并移除旧 AppOutlinedTextField/AppFocusIconButton 实现。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FolderSearchAutoFocusTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun rawCodeOf(path: String): String {
        if (path == "ui/folder/FolderScreen.kt") return KotlinSourceScanner.folderScreenSource(mainJavaDir, mask = false)
        return KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
            .readText(Charsets.UTF_8)
    }

    private fun codeOf(path: String): String = KotlinSourceScanner.maskNonCode(rawCodeOf(path))

    @Test
    fun auto_focus_only_when_expansion_requested_handled_false_query_empty_and_touch() {
        assertTrue(shouldAutoFocusFolderSearch(true, false, "", false))
        assertFalse(shouldAutoFocusFolderSearch(false, false, "", false))
        assertFalse(shouldAutoFocusFolderSearch(true, true, "", false))
        assertFalse(shouldAutoFocusFolderSearch(true, false, "movie", false))
        assertFalse(shouldAutoFocusFolderSearch(true, false, "", true))
    }

    @Test
    fun search_input_gates_autofocus_with_saveable_handled_flag_and_empty_query() {
        val code = codeOf("ui/folder/FolderSearchBar.kt")
        val stripped = KotlinSourceScanner.stripComments(rawCodeOf("ui/folder/FolderSearchBar.kt"))
        assertTrue(
            "FolderSearchInput 必须接收显式 autoFocus 与处理后回调",
            stripped.contains("autoFocus: Boolean = false") &&
                stripped.contains("onAutoFocusHandled: () -> Unit = {}"),
        )
        assertTrue(
            "自动聚焦处理状态必须经 rememberSaveable 保留以扛旋转恢复",
            code.contains("var autoFocusHandled by rememberSaveable { mutableStateOf(false) }"),
        )
        assertTrue(
            "仅在 autoFocus 请求且未处理时进入聚焦分支，并经纯规则判定是否聚焦",
            code.contains("LaunchedEffect(televisionOrKeyboardInput, autoFocus)") &&
                code.contains("if (!autoFocus || autoFocusHandled) return@LaunchedEffect") &&
                code.contains("shouldAutoFocusFolderSearch(") &&
                code.contains("if (shouldFocus)"),
        )
        assertTrue(
            "不得再在仅依赖输入设备的 LaunchedEffect 中无条件聚焦弹键盘",
            !code.contains("LaunchedEffect(televisionOrKeyboardInput) {"),
        )
        assertTrue(
            "自动聚焦与控制回焦必须经 requestFocusBestEffort 与 moveFocusOrClear 判定兜底",
            code.contains("focusRequester.requestFocusBestEffort()") &&
                code.contains("focusManager.moveFocusOrClear()") &&
                !code.contains(".isFailure"),
        )
        assertTrue(
            "搜索输入必须复用 W0 AppSearchField 并传入非空 clearHint 与 IME Search 动作",
            code.contains("AppSearchField(") &&
                code.contains("AppSearchFieldOptions(") &&
                code.contains("clearHint = stringResource(R.string.folder_search_clear)") &&
                code.contains("KeyboardOptions(imeAction = ImeAction.Search)") &&
                code.contains("keyboardActions = KeyboardActions("),
        )
        assertFalse(
            "不得保留旧 AppOutlinedTextField 与自建清除图标按钮实现",
            code.contains("AppOutlinedTextField") ||
                code.contains("AppFocusIconButton") ||
                code.contains("trailingIcon ="),
        )
    }

    @Test
    fun folder_and_import_search_refocus_after_clear_and_only_show_ime_on_touch() {
        val folder = codeOf("ui/folder/FolderSearchBar.kt")
        val import = codeOf("ui/importflow/ImportSearchBar.kt")
        assertTrue(
            "目录搜索清除分支必须清空查询后按输入模式回焦，触屏聚焦成功才弹软键盘",
            Regex(
                """if \(newValue\.isEmpty\(\)\) \{\s*onClearQuery\(\)\s*requestInputFocus\(!televisionOrKeyboardInput\)\s*\}""",
            ).containsMatchIn(folder),
        )
        assertTrue(
            "导入搜索清除为空后必须按输入模式回焦，触屏聚焦成功才弹软键盘",
            Regex(
                """if \(newValue\.isEmpty\(\) && query\.isNotEmpty\(\)\) \{\s*requestInputFocus\(!televisionOrKeyboardInput\)\s*\}""",
            ).containsMatchIn(import),
        )
        for ((name, code) in listOf("FolderSearchBar" to folder, "ImportSearchBar" to import)) {
            assertTrue(
                "$name 回焦必须经 requestFocusBestEffort 判定、失败 moveFocusOrClear 兜底，仅聚焦成功且 showKeyboard 时弹软键盘",
                code.contains("val requestInputFocus: (Boolean) -> Unit = { showKeyboard ->") &&
                    code.contains("val focused = focusRequester.requestFocusBestEffort()") &&
                    code.contains("if (showKeyboard) keyboardController?.show()") &&
                    code.contains("focusManager.moveFocusOrClear()") &&
                    code.contains("requestInputFocus(false)"),
            )
        }
    }

    @Test
    fun folder_route_sets_autofocus_only_from_open_search_and_clears_on_close_collapse_or_selection() {
        val source = rawCodeOf("ui/folder/FolderScreen.kt")
        val code = KotlinSourceScanner.maskNonCode(source)
        assertTrue(
            "展开标记必须经 rememberSaveable 保留",
            code.contains("var searchAutoFocus by rememberSaveable { mutableStateOf(false) }"),
        )
        assertEquals(
            "仅 onOpenSearch 可将 searchAutoFocus 置为 true",
            1,
            Regex("searchAutoFocus = true").findAll(code).count(),
        )
        val openStart = code.indexOf("private fun openSearchAction(")
        val openEnd = code.indexOf("private fun closeSearchAction(", openStart)
        assertTrue("应找到 openSearchAction 与 closeSearchAction 块", openStart >= 0 && openEnd > openStart)
        val openBlock = code.substring(openStart, openEnd)
        assertTrue(
            "onOpenSearch 必须先置位 searchAutoFocus 再展开搜索",
            openBlock.indexOf("searchAutoFocus = true") in 0 until openBlock.indexOf("searchExpanded = true"),
        )
        assertTrue(
            "关闭搜索、路径变化收起、返回键收起、进入多选与处理后都必须清除 searchAutoFocus",
            Regex("searchAutoFocus = false").findAll(code).count() >= 4,
        )
        assertTrue(
            "FolderSearchInput 必须接入 autoFocus 与处理回调",
            code.contains("autoFocus = searchAutoFocus") &&
                code.contains("onAutoFocusHandled = onSearchAutoFocusHandled"),
        )
    }
}
