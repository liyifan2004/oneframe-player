/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 ui/hidden/HiddenMediaScreen.kt、ui/favorites/FavoritesScreen.kt、ui/folder/FolderScreen.kt、ui/importflow/ImportScreen.kt、ui/history/HistoryScreen.kt 源码
[OUTPUT]: 导出 ScaffoldEdgeToEdgeGateTest（五页滚动状态消费 Scaffold 内边距而不截断视口、加载态保留居中内边距、列表经 contentPadding/bottomInset 承接底部安全区的源码门禁，2 个用例）
[POS]: test/ui/folder 的 Scaffold 内边距消费门禁。防止滚动空态/错误态与列表退回父容器 padding(padding) 截断，确保底部内容可滚到系统栏后且不重复叠加 imePadding。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ScaffoldEdgeToEdgeGateTest {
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
    fun scroll_states_consume_scaffold_insets_inside_content_padding() {
        val pagesWithoutImePadding = listOf(
            "ui/hidden/HiddenMediaScreen.kt",
            "ui/favorites/FavoritesScreen.kt",
            "ui/folder/FolderScreen.kt",
            "ui/history/HistoryScreen.kt",
        )
        (pagesWithoutImePadding + "ui/importflow/ImportScreen.kt").forEach { path ->
            val code = codeOf(path)
            assertTrue(
                "$path 应继续显式 contentWindowInsets = WindowInsets.safeDrawing",
                code.contains("contentWindowInsets = WindowInsets.safeDrawing"),
            )
            assertFalse(
                "$path 滚动容器不得用 padding(padding) 截断视口",
                Regex("""\.padding\(padding\)[\s\S]{0,160}\.verticalScroll\(""").containsMatchIn(code),
            )
            val paddingCalls = Regex("""\.padding\(padding\)""").findAll(code).toList()
            assertEquals(
                "$path 仅非滚动加载态可保留 Scaffold padding(padding)",
                1,
                paddingCalls.size,
            )
            paddingCalls.forEach { match ->
                val after = code.substring(
                    match.range.last + 1,
                    (match.range.last + 1 + 400).coerceAtMost(code.length),
                )
                assertTrue(
                    "$path padding(padding) 仅允许用于加载态居中容器",
                    after.contains("DelayedLoadingIndicator()"),
                )
                assertFalse(
                    "$path 加载态 padding(padding) 后不得跟滚动容器",
                    after.substringBefore("DelayedLoadingIndicator()").contains("verticalScroll("),
                )
            }
            assertTrue(
                "$path 滚动空态/错误态应在滚动内容内叠加安全区与底部留白",
                Regex("""\.verticalScroll\(rememberScrollState\(\)\)\s*\.padding\(""").containsMatchIn(code),
            )
            assertTrue(
                "$path 滚动内容内边距必须叠加载入的 Scaffold 底部安全区",
                code.contains("padding.calculateBottomPadding()"),
            )
            assertTrue(
                "$path 滚动状态应消费 Scaffold 内边距",
                code.contains("consumeWindowInsets(padding)"),
            )
        }
        pagesWithoutImePadding.forEach { path ->
            assertFalse("$path 不得叠加 imePadding()", codeOf(path).contains(".imePadding()"))
        }
        val importCode = codeOf("ui/importflow/ImportScreen.kt")
        assertEquals(
            "ImportScreen 仅底栏保留独立 imePadding 避让键盘",
            1,
            Regex("""\.imePadding\(\)""").findAll(importCode).count(),
        )
        assertTrue(
            "ImportScreen 唯一 imePadding 位于 bottomBar 内",
            importCode.indexOf("bottomBar = {") in 0 until importCode.indexOf(".imePadding()"),
        )
    }

    @Test
    fun lists_route_scaffold_insets_into_content_padding() {
        val hidden = codeOf("ui/hidden/HiddenMediaScreen.kt")
        assertTrue(
            "隐藏列表 contentPadding 应叠加起止横向安全区与底部安全区",
            hidden.contains("contentPadding = PaddingValues(") &&
                hidden.contains("bottom = AppSpacing.screenBottom + padding.calculateBottomPadding()"),
        )
        val favorites = codeOf("ui/favorites/FavoritesScreen.kt")
        assertTrue(
            "收藏列表应经 bottomInset 把 Scaffold 底部安全区送入 contentPadding",
            favorites.contains("bottomInset = padding.calculateBottomPadding()"),
        )
        val folder = codeOf("ui/folder/FolderScreen.kt")
        assertTrue(
            "目录列表与网格应接收 innerPadding 并消费 Scaffold 内边距",
            Regex("""innerPadding = padding""").findAll(folder).count() >= 2 &&
                folder.contains("consumeWindowInsets(padding)"),
        )
        val importCode = codeOf("ui/importflow/ImportScreen.kt")
        assertTrue(
            "导入列表与搜索结果应把 Scaffold 底部安全区送入 contentPadding",
            importCode.contains("bottom = AppLayout.screenBottom + padding.calculateBottomPadding()") &&
                importCode.contains("bottomInset = padding.calculateBottomPadding()"),
        )
        val history = codeOf("ui/history/HistoryScreen.kt")
        assertTrue(
            "历史列表与筛选空态 LazyColumn 应把顶部、起止横向与底部安全区送入 contentPadding",
            history.contains("startInset = safeStart") &&
                history.contains("endInset = safeEnd") &&
                history.contains("topInset = padding.calculateTopPadding()") &&
                history.contains("bottomInset = padding.calculateBottomPadding()") &&
                history.contains("bottom = padding.calculateBottomPadding() + AppSpacing.screenBottom"),
        )
    }
}
