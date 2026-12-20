/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；读取 app/src/main/java 下 ui 页面源码与资源文件
[OUTPUT]: 导出 PageAccessibilityGateTest（liveRegion 必须位于 Text 节点或带 mergeDescendants/contentDescription 的语义节点，允许组件内部 AppStatusMessage/HomeSkeletonPlaceholder 等实现；appSheetWindowInsets 仅底部安全区且仍在用 ModalBottomSheet 的弹层同步引用，网络媒体与标签弹层使用基座 AppBottomSheet；收藏/历史/首页/标签页使用 lastRequestedKey 并经共享 requestFocusVerified 重新聚焦；页面小字号不使用 SemiBold 覆盖；隐藏媒体空态使用通用「返回上一页」文案）
[POS]: test/ui/a11y 的页面级无障碍与设计源码门禁。经 KotlinSourceScanner 词法遮蔽后扫描，防止 liveRegion 挂在无文本未合并容器、弹层安全区回退、首焦点一次性消费或裸 runCatching requestFocus、字重覆盖回退与隐藏媒体空态返回文案失真。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.a11y

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PageAccessibilityGateTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun kotlinSources(): List<File> = KotlinSourceScanner.kotlinSources(mainJavaDir)

    private fun relativePath(file: File): String = KotlinSourceScanner.relativePath(file, mainJavaDir)

    private fun codeOf(path: String): String = kotlinSources().first { relativePath(it) == path }.let {
        KotlinSourceScanner.maskNonCode(it.readText(Charsets.UTF_8))
    }

    private fun resDir(): File {
        val candidates = listOf(
            File(workingDir, "src/main/res"),
            File(workingDir, "app/src/main/res"),
        )
        return candidates.firstOrNull { File(it, "values").isDirectory && File(it, "values-en").isDirectory }
            ?: error("找不到 res 目录，当前目录：${workingDir.absolutePath}")
    }

    private fun matchingBraceEnd(source: String, openBraceIndex: Int): Int {
        var depth = 0
        var index = openBraceIndex
        while (index < source.length) {
            when (source[index]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return index
                }
            }
            index++
        }
        return source.length - 1
    }

    private fun enclosingSemanticsBlock(source: String, occurrence: Int): Pair<Int, String>? {
        val semanticsIndex = source.lastIndexOf("semantics", occurrence)
        if (semanticsIndex < 0) return null
        val between = source.substring(semanticsIndex + "semantics".length, occurrence)
        if (between.length > 800) return null
        val braceIndex = source.indexOf('{', semanticsIndex)
        if (braceIndex < 0 || braceIndex > occurrence) return null
        val end = matchingBraceEnd(source, braceIndex)
        if (end < occurrence) return null
        return semanticsIndex to source.substring(semanticsIndex, end + 1)
    }

    @Test
    fun live_region_is_on_text_node_or_merged_semantics_container() {
        val allowlistedImplementationFiles = setOf(
            "ui/components/AppStatusMessage.kt",
            "ui/components/SkeletonPlaceholder.kt",
            "ui/components/DelayedLoadingIndicator.kt",
            "ui/components/AppButtons.kt",
            "ui/components/EmptyState.kt",
        )
        val assignment = Regex("""\bliveRegion\s*=""")
        val violations = kotlinSources()
            .filter { file ->
                val path = relativePath(file)
                (path.startsWith("ui/") || path.startsWith("update/")) &&
                    !path.startsWith("ui/player/") &&
                    path !in allowlistedImplementationFiles
            }
            .flatMap { file ->
                val path = relativePath(file)
                val content = file.readText(Charsets.UTF_8)
                val masked = KotlinSourceScanner.maskNonCode(content)
                val textBlocks = KotlinSourceScanner.callBlocks(content, "Text")
                assignment.findAll(masked).mapNotNull { match ->
                    val index = match.range.first
                    val insideText = textBlocks.any { block ->
                        index >= block.start && index < block.start + block.text.length
                    }
                    if (insideText) return@mapNotNull null
                    val semantics = enclosingSemanticsBlock(masked, index)
                    val allowedBySemantics = semantics != null &&
                        (
                            semantics.second.contains("mergeDescendants = true") ||
                                Regex("""\bcontentDescription\s*=""").containsMatchIn(semantics.second)
                            )
                    if (allowedBySemantics) {
                        null
                    } else {
                        "$path:${KotlinSourceScanner.lineOf(content, index)}: liveRegion 挂在无文本且未合并的语义容器上"
                    }
                }
            }
        assertTrue(
            "liveRegion 必须放在 Text 节点或带 mergeDescendants/contentDescription 的语义节点：\n" +
                violations.joinToString("\n"),
            violations.isEmpty(),
        )
    }

    @Test
    fun app_sheet_window_insets_only_apply_bottom_safe_area_and_sheets_use_it() {
        val insets = codeOf("ui/components/AppWindowInsets.kt")
        val sheetStart = insets.indexOf("fun appSheetWindowInsets(")
        assertTrue("应找到 appSheetWindowInsets", sheetStart >= 0)
        val sheetBody = insets.substring(sheetStart)
        assertTrue(
            "appSheetWindowInsets 仅保留底部安全区以对齐 Material3 BottomSheetDefaults",
            sheetBody.contains("WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)"),
        )
        assertFalse(
            "appSheetWindowInsets 不得再包含顶部/横向安全区或复用 appTopSafeInsets",
            sheetBody.contains("appTopSafeInsets") ||
                sheetBody.contains("WindowInsetsSides.Top") ||
                sheetBody.contains("WindowInsetsSides.Horizontal"),
        )
        listOf(
            "ui/player/PlayerSheets.kt",
        ).forEach { path ->
            val code = codeOf(path)
            assertTrue(
                "$path 必须使用 appSheetWindowInsets 作为 ModalBottomSheet contentWindowInsets",
                code.contains("contentWindowInsets = { appSheetWindowInsets() }"),
            )
        }
        listOf(
            "ui/folder/FolderTagDialog.kt",
            "ui/home/NetworkMediaDialog.kt",
        ).forEach { path ->
            val code = codeOf(path)
            assertTrue(
                "$path 使用基座 AppBottomSheet 容器承接安全区与滚动",
                code.contains("AppBottomSheet(") && !code.contains("ModalBottomSheet("),
            )
        }
    }

    @Test
    fun first_entry_focus_uses_last_requested_key_and_move_focus_fallback() {
        listOf(
            "ui/favorites/FavoritesScreen.kt",
            "ui/history/HistoryScreen.kt",
            "ui/home/HomeScreen.kt",
            "ui/tags/TagsScreen.kt",
        ).forEach { path ->
            val code = codeOf(path)
            assertTrue("$path 必须以 lastRequestedKey 记录成功聚焦的 key", code.contains("lastRequestedKey"))
            assertFalse("$path 不得使用一次性 consumed 标志阻止状态切换后重新聚焦", code.contains("var consumed"))
            assertTrue(
                "$path 聚焦恢复必须经共享 requestFocusVerified 校验实际焦点并失败兜底",
                code.contains("requestFocusVerified("),
            )
        }
        val focusHelper = codeOf("ui/components/InputDeviceFocus.kt")
        assertTrue(
            "共享 requestFocusVerified 必须读取实际 hasFocus、失败重试一次并以 moveFocusOrClear 兜底",
            focusHelper.contains("internal suspend fun FocusRequester.requestFocusVerified(") &&
                focusHelper.contains("if (hasFocus()) return true") &&
                focusHelper.contains("moveFocusOrClear(FocusDirection.Next)") &&
                focusHelper.contains("AppLog.w("),
        )
    }

    @Test
    fun small_text_weights_do_not_override_with_semibold() {
        listOf(
            "ui/home/NetworkMediaDialog.kt",
            "ui/folder/FolderTagDialog.kt",
            "ui/components/FilterChips.kt",
        ).forEach { path ->
            val code = codeOf(path)
            assertFalse("$path 不得继续覆盖 FontWeight.SemiBold", code.contains("FontWeight.SemiBold"))
        }
        assertFalse(
            "FolderTagDialog 必须使用 AppTextStyles.label 而非就地覆盖字重",
            codeOf("ui/folder/FolderTagDialog.kt").contains("FontWeight."),
        )
        assertFalse(
            "首页网络媒体弹层不得再用行内 FontWeight 覆盖，改用语义字阶角色",
            codeOf("ui/home/NetworkMediaDialog.kt").contains("FontWeight"),
        )
    }

    @Test
    fun hidden_empty_state_back_label_is_generic_previous_page() {
        val screen = codeOf("ui/hidden/HiddenMediaScreen.kt")
        assertTrue("隐藏媒体空态按钮必须引用通用返回资源", screen.contains("R.string.hidden_back)"))
        assertFalse("隐藏媒体空态不得再写返回设置", screen.contains("R.string.hidden_back_to_settings"))
        assertFalse("隐藏媒体空态不得再写返回媒体库", screen.contains("R.string.hidden_back_to_library"))
        listOf(
            "values/strings_hidden.xml" to """<string name="hidden_back">返回上一页</string>""",
            "values-en/strings_hidden.xml" to """<string name="hidden_back">Back</string>""",
        ).forEach { (relativePath, expected) ->
            val text = File(resDir(), relativePath).readText(Charsets.UTF_8)
            assertTrue("$relativePath 应包含 $expected", text.contains(expected))
        }
    }
}
