/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取首页、隐藏媒体、目录、标签、搜索、导入、历史、收藏八个页面的错误态 EmptyState 源码与播放器错误视图源码
[OUTPUT]: 导出 EmptyStateErrorTokenGateTest（八个页面错误空态采用 EmptyState 默认中性图标样式并保留 ErrorOutline 与救援操作、禁止页面错误态引用 errorContainerColor/onErrorContainer、播放器错误遮罩与加载失败页采用中性表面提示，2 个用例）
[POS]: test/ui/a11y 的友好容错颜色 token 源码门禁。锁定瞬时/加载异常以中性状态提示呈现，不向用户暴露红色技术报错；表单校验与危险确认保留 error 红色。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.a11y

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class EmptyStateErrorTokenGateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun rawOf(relativePath: String): String = if (relativePath == "ui/player/PlayerScreenLayout.kt") {
        KotlinSourceScanner.playerScreenLayoutSource(mainJavaDir, mask = false)
    } else if (relativePath == "ui/folder/FolderScreen.kt") {
        KotlinSourceScanner.folderScreenSource(mainJavaDir, mask = false)
    } else if (relativePath == "ui/importflow/ImportScreen.kt") {
        KotlinSourceScanner.importScreenSource(mainJavaDir, mask = false)
    } else {
        KotlinSourceScanner.kotlinSources(mainJavaDir).first {
            KotlinSourceScanner.relativePath(it, mainJavaDir) == relativePath
        }.readText(Charsets.UTF_8)
    }

    private fun codeOf(relativePath: String): String = KotlinSourceScanner.maskNonCode(rawOf(relativePath))

    @Test
    fun page_error_empty_states_use_neutral_default_style() {
        val directEmptyStatePages = listOf(
            "ui/home/HomeScreen.kt",
            "ui/hidden/HiddenMediaScreen.kt",
            "ui/folder/FolderScreen.kt",
            "ui/tags/TagsScreen.kt",
            "ui/importflow/ImportScreen.kt",
            "ui/history/HistoryScreen.kt",
            "ui/favorites/FavoritesScreen.kt",
        )
        val pages = directEmptyStatePages + "ui/search/SearchScreen.kt"
        pages.forEach { path ->
            val code = codeOf(path)
            assertTrue(
                "$path 错误态保留 ErrorOutline 图标",
                code.contains("AppIcons.ErrorOutline"),
            )
            assertFalse(
                "$path 错误态不得再使用红色 errorContainerColor 图标容器",
                code.contains("errorContainerColor"),
            )
            assertFalse(
                "$path 错误态不得再使用 onErrorContainer 红色图标前景",
                code.contains("onErrorContainer"),
            )
            assertFalse(
                "$path 不得绕过语义 token 读取 MaterialTheme.colorScheme.errorContainer",
                code.contains("MaterialTheme.colorScheme.errorContainer"),
            )
        }
        directEmptyStatePages.forEach { path ->
            val raw = rawOf(path)
            val errorBlocks = KotlinSourceScanner.callBlocks(raw, "EmptyState").filter { block ->
                val code = KotlinSourceScanner.maskNonCode(block.text)
                code.contains("AppIcons.ErrorOutline")
            }
            assertTrue("$path 应存在带 ErrorOutline 的错误态 EmptyState", errorBlocks.isNotEmpty())
            errorBlocks.forEach { block ->
                val code = KotlinSourceScanner.maskNonCode(block.text)
                assertFalse(
                    "$path 错误态 EmptyState 不得覆盖 iconTint（使用默认中性 textSecondary）",
                    code.contains("iconTint"),
                )
                assertFalse(
                    "$path 错误态 EmptyState 不得覆盖 iconContainer（使用默认中性 surfaceElevated）",
                    code.contains("iconContainer"),
                )
            }
        }
        val search = codeOf("ui/search/SearchScreen.kt")
        assertFalse(
            "SearchScreen StateMessage 不再暴露 iconTint/iconContainer 红色覆盖参数",
            search.contains("iconTint =") || search.contains("iconContainer ="),
        )
    }

    @Test
    fun player_error_views_use_neutral_surface_tokens() {
        val stateViews = codeOf("ui/player/PlayerStateViews.kt")
        assertFalse(
            "PlayerStateViews 不得继续使用 errorContainerColor",
            stateViews.contains("errorContainerColor"),
        )
        assertFalse(
            "PlayerStateViews 不得继续使用 onErrorContainer",
            stateViews.contains("onErrorContainer"),
        )
        val errorOverlay = stateViews.substringAfter("fun ErrorOverlay")
            .substringBefore("fun PlayerErrorContent")
        assertTrue(
            "ErrorOverlay 保留 ErrorOutline 与中性表面图标容器",
            errorOverlay.contains("icon = AppIcons.ErrorOutline") &&
                errorOverlay.contains("iconTint = appColors.textSecondary") &&
                errorOverlay.contains("iconContainerColor = appColors.surfaceHigh"),
        )
        val errorContent = stateViews.substringAfter("fun PlayerErrorContent")
            .substringBefore("internal class FocusRequestTarget")
        assertTrue(
            "PlayerErrorContent 复用 EmptyState 与 ErrorOutline",
            errorContent.contains("EmptyState(") && errorContent.contains("icon = AppIcons.ErrorOutline"),
        )
        assertFalse(
            "PlayerErrorContent 采用 EmptyState 默认中性图标样式",
            errorContent.contains("iconTint =") || errorContent.contains("iconContainer ="),
        )
        val layout = codeOf("ui/player/PlayerScreenLayout.kt")
        assertFalse(
            "PlayerScreenLayout 不承载红色错误装饰",
            layout.contains("errorContainerColor"),
        )
    }
}
