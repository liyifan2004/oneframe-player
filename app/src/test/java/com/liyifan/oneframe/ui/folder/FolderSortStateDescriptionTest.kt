/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/components/AppSortMenu.kt、ui/folder/FolderScreen.kt 与 strings_components 中英资源
[OUTPUT]: 导出 FolderSortStateDescriptionTest（共享排序菜单当前字段与方向 stateDescription 的中英资源、共享组件与目录装配源码门禁，2 个用例）
[POS]: test/ui/folder 的排序无障碍状态测试。锁定目录排序按钮随 uiState 播报当前排序字段与方向，并复用共享 ui.components.AppSortMenu 与 components_sort_* 资源。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FolderSortStateDescriptionTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun codeOf(path: String): String {
        if (path == "ui/folder/FolderScreen.kt") return KotlinSourceScanner.folderScreenSource(mainJavaDir, mask = true)
        return KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
            .let { KotlinSourceScanner.maskNonCode(it.readText(Charsets.UTF_8)) }
    }

    private fun resDir(): File {
        val candidates = listOf(
            File(workingDir, "src/main/res"),
            File(workingDir, "app/src/main/res"),
        )
        return candidates.firstOrNull { File(it, "values").isDirectory && File(it, "values-en").isDirectory }
            ?: error("找不到 res 目录，当前目录：${workingDir.absolutePath}")
    }

    @Test
    fun sort_state_description_resources_exist_in_both_locales() {
        listOf("values" to "按", "values-en" to "Sorted by").forEach { (folder, expectedPrefix) ->
            val strings = File(resDir(), "$folder/strings_components.xml").readText(Charsets.UTF_8)
            assertTrue(
                "$folder/strings_components.xml 必须定义了带字段与方向占位的 components_sort_state_description",
                strings.contains("<string name=\"components_sort_state_description\">") &&
                    strings.contains("%1\$s") &&
                    strings.contains("%2\$s") &&
                    strings.contains(expectedPrefix),
            )
        }
    }

    @Test
    fun folder_sort_button_exposes_state_description_updated_with_ui_state() {
        val sharedMenu = codeOf("ui/components/AppSortMenu.kt")
        assertTrue(
            "共享 AppSortMenu 必须提供 appSortStateDescription 组合函数并引用共享排序资源",
            sharedMenu.contains("internal fun appSortStateDescription(") &&
                sharedMenu.contains("R.string.components_sort_state_description") &&
                sharedMenu.contains("appSortFieldLabel(field)") &&
                sharedMenu.contains("appSortDirectionLabel(direction)") &&
                sharedMenu.contains("internal fun AppSortMenu(") &&
                sharedMenu.contains(".semantics { stateDescription = description }"),
        )
        val screen = codeOf("ui/folder/FolderScreen.kt")
        assertTrue(
            "目录排序按钮必须复用共享 AppSortMenu 并根据 uiState.sortField/sortDirection 传入当前排序",
            screen.contains("AppSortMenu(") &&
                screen.contains("sortField = uiState.sortField") &&
                screen.contains("sortDirection = uiState.sortDirection") &&
                screen.contains("onSortFieldChange = onSortFieldChange") &&
                screen.contains("onSortDirectionChange = onSortDirectionChange"),
        )
    }
}
