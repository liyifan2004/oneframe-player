/*
[INPUT]: 依赖 JUnit 4、java.io.File、test/testing.KotlinSourceScanner 与主源码 ui.folder.unmatchedPreviewTitles
[OUTPUT]: 导出 FolderPlaylistImportDialogStructureTest（超大字号折叠未匹配标题纯规则与导入确认弹层经 W0 AppBottomSheet/AppButton 呈现、未匹配标题两行换行、摘要逐行资源渲染无硬编码换行且在合并语义单一 polite liveRegion 内播报的源码门禁，2 个用例）
[POS]: test/ui/folder 的 M3U 导入确认弹层结构测试。锁定弹层使用可下滑关闭的 W0 AppBottomSheet、保留超大字号折叠未匹配标题、摘要无硬编码换行与两行省略，横屏与大字号下内容由弹层滚动承载且操作按钮不被裁切。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FolderPlaylistImportDialogStructureTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun assertContainsAll(message: String, source: String, vararg snippets: String) {
        snippets.forEach { snippet ->
            assertTrue("$message：缺少 $snippet", source.contains(snippet))
        }
    }

    private fun assertExcludesAll(message: String, source: String, vararg snippets: String) {
        snippets.forEach { snippet ->
            assertFalse("$message：不应包含 $snippet", source.contains(snippet))
        }
    }

    @Test
    fun large_font_collapses_unmatched_title_preview() {
        val titles = listOf("a.mp4", "b.mp4", "c.mp4", "d.mp4")
        assertEquals(titles, unmatchedPreviewTitles(titles, largeFont = false))
        assertEquals(listOf("a.mp4", "b.mp4"), unmatchedPreviewTitles(titles, largeFont = true))
        assertEquals(listOf("a.mp4"), unmatchedPreviewTitles(listOf("a.mp4"), largeFont = true))
        assertEquals(emptyList<String>(), unmatchedPreviewTitles(emptyList(), largeFont = true))
    }

    @Test
    fun dialog_uses_bottom_sheet_with_live_region_and_large_font_collapse() {
        val source = KotlinSourceScanner.kotlinSources(mainJavaDir).first {
            KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/folder/FolderPlaylistImportDialog.kt"
        }.readText(Charsets.UTF_8)
        val code = KotlinSourceScanner.maskNonCode(source)
        assertContainsAll(
            "导入确认弹层必须经 W0 AppBottomSheet 呈现并使用 AppButton 操作",
            code,
            "AppBottomSheet(",
            "AppButton(",
        )
        assertExcludesAll(
            "导入确认弹层不得使用旧弹层组件或文字按钮",
            code,
            "AppAlertDialog(",
            "ModalBottomSheet(",
            "AppTextButton(",
        )
        assertContainsAll(
            "弹层销毁时在 TV/键盘输入下经父窗口归还队列菜单焦点",
            code,
            "rememberTelevisionOrKeyboardInput()",
            "parentFocusManager.restoreFocusOrFallback(requester)",
        )
        assertContainsAll(
            "超大字号必须折叠未匹配标题并继续计入剩余数量",
            code,
            "LocalDensity.current.fontScale >= ScreenLayoutPolicy.THEME_GRID_LARGE_FONT_SCALE",
            "val previewUnmatchedTitles = unmatchedPreviewTitles(pending.unmatchedTitles, largeFont)",
            "pending.unmatchedCount - previewUnmatchedTitles.size",
            "previewUnmatchedTitles.forEach",
        )
        assertDialogSummaryUsesSingleLiveRegion(code)
        assertExcludesAll(
            "导入确认弹层不得引用旧颜色/旧字阶与 Material3 弹层组件",
            code,
            "appColors",
            "MaterialTheme.typography",
            "BottomSheetDefaults",
        )
    }

    private fun assertDialogSummaryUsesSingleLiveRegion(code: String) {
        assertContainsAll(
            "摘要必须按资源行分别渲染并保留单一 polite liveRegion，不得用硬编码换行拼接",
            code,
            "liveRegion = LiveRegionMode.Polite",
            "mergeDescendants = true",
            "summaryLines.forEach",
        )
        assertExcludesAll(
            "摘要不得用硬编码换行拼接",
            code,
            "joinToString",
            "\\n",
        )
        assertContainsAll(
            "未匹配标题允许两行换行以便大字号与长文件名可辨",
            code,
            "maxLines = 2",
        )
        assertExcludesAll(
            "未匹配标题不得限制为单行",
            code,
            "maxLines = 1",
        )
    }
}
