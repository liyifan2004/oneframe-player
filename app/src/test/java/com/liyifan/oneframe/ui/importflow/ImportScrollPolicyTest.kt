/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；依赖主源码 ui.importflow.shouldResetImportScroll
[OUTPUT]: 导出 ImportScrollPolicyTest（路径变化滚动判定纯规则与 rememberSaveable 上回路径源码门禁 2 个用例）
[POS]: test/ui/importflow 的滚动恢复规则测试。锁定仅 currentPath 变化时滚到首项，配置重建由 LazyListState Saver 恢复位置。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.importflow

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ImportScrollPolicyTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    @Test
    fun import_scroll_resets_only_when_path_changes() {
        assertFalse(shouldResetImportScroll(previousPath = "", currentPath = ""))
        assertFalse(shouldResetImportScroll(previousPath = "Movies", currentPath = "Movies"))
        assertTrue(shouldResetImportScroll(previousPath = "", currentPath = "Movies"))
        assertTrue(shouldResetImportScroll(previousPath = "Movies", currentPath = "Movies/Season1"))
    }

    @Test
    fun import_screen_remembers_previous_path_and_guards_scroll() {
        val code = KotlinSourceScanner.importScreenSource(mainJavaDir, mask = true)
        assertTrue(
            "上次路径必须经 rememberSaveable 保留以区分配置重建",
            code.contains("var previousScrollPath by rememberSaveable { mutableStateOf(uiState.currentPath) }"),
        )
        assertTrue(
            "滚到首项前必须经 shouldResetImportScroll 判断路径是否变化",
            code.contains("shouldResetImportScroll(previousScrollPath, uiState.currentPath)"),
        )
        assertTrue("路径变化时必须滚到首项", code.contains("contentListState.scrollToItem(0)"))
    }
}
