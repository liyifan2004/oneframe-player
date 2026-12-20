/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/folder/FolderScreen.kt、ui/home/HomeScreen.kt、ui/favorites/FavoritesScreen.kt、ui/history/HistoryScreen.kt、ui/hidden/HiddenMediaScreen.kt、ui/importflow/ImportScreen.kt
[OUTPUT]: 导出 FullScreenImePaddingGateTest（Scaffold safeDrawing 内边距已含 IME，全屏空态/错误态不得重复叠加 imePadding 的源码门禁，1 个用例）
[POS]: test/ui/folder 的全屏状态 IME 留白门禁。防止 safeDrawing padding 与 imePadding 叠加把空态/错误态压缩成细条。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FullScreenImePaddingGateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun codeOf(path: String): String {
        if (path == "ui/folder/FolderScreen.kt") return KotlinSourceScanner.folderScreenSource(mainJavaDir, mask = true)
        if (path == "ui/importflow/ImportScreen.kt") return KotlinSourceScanner.importScreenSource(mainJavaDir, mask = true)
        return KotlinSourceScanner.kotlinSources(mainJavaDir)
            .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
            .let { KotlinSourceScanner.maskNonCode(it.readText(Charsets.UTF_8)) }
    }

    @Test
    fun full_screen_empty_and_error_states_do_not_double_apply_ime_padding() {
        val pagesWithoutImePadding = listOf(
            "ui/folder/FolderScreen.kt",
            "ui/home/HomeScreen.kt",
            "ui/favorites/FavoritesScreen.kt",
            "ui/history/HistoryScreen.kt",
            "ui/hidden/HiddenMediaScreen.kt",
        )
        pagesWithoutImePadding.forEach { path ->
            val code = codeOf(path)
            assertTrue("$path 应继续显式 contentWindowInsets = WindowInsets.safeDrawing", code.contains("contentWindowInsets = WindowInsets.safeDrawing"))
            assertEquals(
                "$path 全屏空态/错误态已由 safeDrawing padding 含 IME，不得再叠加 imePadding()",
                0,
                Regex("""\.imePadding\(\)""").findAll(code).count(),
            )
            assertFalse(
                "$path 不得出现 padding(padding) 后紧跟 imePadding()",
                Regex("""\.padding\(padding\)[\s\S]{0,160}\.imePadding\(\)""").containsMatchIn(code),
            )
        }
        val importCode = codeOf("ui/importflow/ImportScreen.kt")
        assertTrue("ImportScreen 应继续显式 contentWindowInsets = WindowInsets.safeDrawing", importCode.contains("contentWindowInsets = WindowInsets.safeDrawing"))
        assertEquals(
            "ImportScreen 仅底栏保留独立 imePadding 避让键盘",
            1,
            Regex("""\.imePadding\(\)""").findAll(importCode).count(),
        )
        val bottomBarIndex = importCode.indexOf("bottomBar = {")
        val imeIndex = importCode.indexOf(".imePadding()")
        assertTrue("唯一 imePadding 必须位于 bottomBar 内", bottomBarIndex in 0 until imeIndex)
        assertFalse(
            "ImportScreen 全屏空态/权限页不得叠加 padding(padding) + imePadding()",
            Regex("""\.padding\(padding\)[\s\S]{0,160}\.imePadding\(\)""").containsMatchIn(importCode),
        )
        assertFalse(
            "ImportScreen 不得在 consumeWindowInsets(padding) 后再叠加 imePadding() 重复避让",
            Regex("""\.consumeWindowInsets\(padding\)[\s\S]{0,80}\.imePadding\(\)""").containsMatchIn(importCode),
        )
    }
}
