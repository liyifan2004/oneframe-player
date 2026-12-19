/*
[INPUT]: 依赖 JUnit 4、同包 removeImportedSelection 与 ImportNotice、domain.ImportSummary
[OUTPUT]: 导出 ImportTaskSelectionTest（导入成功后仅移除已导入来源路径、保留新选择与结果/取消通知模型）
[POS]: ui/importflow 导入任务相关纯逻辑测试，锁定后台导入完成后的选择清理与跨页面通知模型。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.importflow

import com.liyifan.oneframe.domain.ImportSummary
import org.junit.Assert.assertEquals
import org.junit.Test

class ImportTaskSelectionTest {
    @Test
    fun remove_imported_selection_keeps_new_choices_and_normalizes_paths() {
        val remaining = removeImportedSelection(
            selectedPaths = setOf("/Movies/", "Music", "Movies/Season"),
            importedSourcePaths = setOf("Movies"),
        )
        assertEquals(setOf("Music", "Movies/Season"), remaining)
    }

    @Test
    fun remove_imported_selection_with_empty_imported_set_keeps_normalized_selection() {
        assertEquals(
            setOf("Movies", "Music"),
            removeImportedSelection(setOf("/Movies/", "Music"), emptySet()),
        )
    }

    @Test
    fun notice_models_carry_summary_or_failure_detail() {
        val summary = ImportSummary(
            foldersImported = 2,
            foldersReused = 1,
            filesImported = 5,
            filesSkipped = 1,
        )
        val succeeded: ImportNotice = ImportNotice.Succeeded(summary)
        assertEquals(summary, (succeeded as ImportNotice.Succeeded).summary)
        assertEquals("io", (ImportNotice.Failed("io") as ImportNotice.Failed).detail)
        assertEquals(null, (ImportNotice.Failed(null) as ImportNotice.Failed).detail)
        assertEquals(ImportNotice.ImportCancelled, ImportNotice.ImportCancelled)
        assertEquals("cancel", (ImportNotice.Failed("cancel") as ImportNotice.Failed).detail)
    }
}
