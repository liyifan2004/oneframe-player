/*
[INPUT]: 依赖 JUnit 4、java.io.File、test/testing.KotlinSourceScanner 与主源码 ui.importflow.selectedFolderRelativeLabel
[OUTPUT]: 导出 ImportSelectedFoldersTest（已选文件夹相对根路径展示纯规则（本地化分隔符由调用方传入）与已选清单底部弹层/移除描述源码门禁，2 个用例）
[POS]: test/ui/importflow 的已选文件夹可区分性测试。锁定已选清单底部弹层与移除读屏描述使用相对根路径（分隔符取自资源）并允许两行省略，底栏不再展示名称预览。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.importflow

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ImportSelectedFoldersTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    @Test
    fun relative_label_joins_path_segments_from_storage_root() {
        assertEquals("内部存储", selectedFolderRelativeLabel("内部存储", "", " / "))
        assertEquals("Internal storage", selectedFolderRelativeLabel("Internal storage", "/", " / "))
        assertEquals("Movies", selectedFolderRelativeLabel("内部存储", "Movies", " / "))
        assertEquals("Movies / 2024", selectedFolderRelativeLabel("内部存储", "Movies/2024", " / "))
        assertEquals(
            "Movies / 2024 / Season 1",
            selectedFolderRelativeLabel("Internal storage", "/Movies/2024/Season 1/", " / "),
        )
        assertEquals(
            "本地化分隔符由调用方传入而非写死在纯函数内",
            "Movies › 2024",
            selectedFolderRelativeLabel("内部存储", "Movies/2024", " › "),
        )
    }

    @Test
    fun selected_folder_sheet_and_remove_description_use_relative_path() {
        val source = KotlinSourceScanner.kotlinSources(mainJavaDir).first {
            KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/importflow/ImportScreen.kt"
        }.readText(Charsets.UTF_8)
        val code = KotlinSourceScanner.maskNonCode(source)
        assertTrue(
            "已选条目必须携带相对根路径并使用本地化分隔符资源",
            code.contains("val folderPathSeparator = stringResource(R.string.import_folder_path_separator)") &&
                code.contains("relativePath = selectedFolderRelativeLabel(rootName, path, folderPathSeparator)"),
        )
        assertFalse(
            "底栏不再展示已选名称预览",
            code.contains("selectedFolderNames") ||
                code.contains("import_selected_names_preview_format"),
        )
        assertTrue(
            "已选清单使用可下滑关闭的 AppBottomSheet 而非居中 AppAlertDialog",
            code.contains("AppBottomSheet(") &&
                !code.contains("AppAlertDialog"),
        )
        assertTrue(
            "清单弹层行必须展示相对根路径并允许两行省略",
            code.contains("text = entry.relativePath") &&
                code.contains("maxLines = 2") &&
                code.contains("TextOverflow.Ellipsis"),
        )
        assertTrue(
            "移除按钮读屏描述必须使用相对根路径而非短名",
            code.contains("R.string.import_selected_folder_remove_description") &&
                code.contains("entry.relativePath") &&
                code.contains("contentDescription = removeDescription"),
        )
        assertTrue(
            "点击移除必须回传相对条目路径",
            code.contains("onRemove = { path -> onToggleSelection(path) }") &&
                code.contains("onRemove(entry.path)"),
        )
    }
}
