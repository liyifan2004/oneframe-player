/*
[INPUT]: 依赖 JUnit 4、java.io.File、test/testing.KotlinSourceScanner；读取 ui.history.HistoryScreen 与 HistoryMediaItemRow 源码
[OUTPUT]: 导出 HistoryRowLayoutPolicyTest（历史列表行迁移共享 MediaListRow/MediaRowStackPolicy、进度条与进度文案合并为单行副标题的源码门禁，3 个用例）
[POS]: test/ui/history 的历史行演化测试。锁定历史页复用共享无描边媒体行与紧凑堆叠规则，行实现提取至 HistoryMediaItemRow.kt 后仍保持无私有阈值副本，续播进度集中在缩略图进度条与单行副标题文案而非独立进度块。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.history

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HistoryRowLayoutPolicyTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    private fun codeOf(path: String): String = KotlinSourceScanner.kotlinSources(mainJavaDir)
        .first { KotlinSourceScanner.relativePath(it, mainJavaDir) == path }
        .let { KotlinSourceScanner.maskNonCode(it.readText(Charsets.UTF_8)) }

    @Test
    fun history_list_uses_shared_media_row_and_stack_policy() {
        val screen = codeOf("ui/history/HistoryScreen.kt")
        val row = codeOf("ui/history/HistoryMediaItemRow.kt")
        assertTrue(
            "HistoryList 必须经共享 MediaRowStackPolicy 计算紧凑标志",
            screen.contains("MediaRowStackPolicy.shouldStackActions("),
        )
        assertTrue(
            "历史行必须复用共享 MediaListRow",
            row.contains("MediaListRow("),
        )
        assertFalse(
            "历史页不得保留私有阈值副本",
            screen.contains("CompactRowWidthThreshold") ||
                screen.contains("LargeFontScaleThreshold") ||
                row.contains("CompactRowWidthThreshold") ||
                row.contains("LargeFontScaleThreshold"),
        )
    }

    @Test
    fun history_row_keeps_page_specific_menu_and_favorite_indicator() {
        val row = codeOf("ui/history/HistoryMediaItemRow.kt")
        assertTrue(
            "历史行必须保留尾部菜单与收藏星标指示",
            row.contains("HistoryRowMenu(") &&
                row.contains("imageVector = AppIcons.Star") &&
                row.contains("R.string.history_favorite_indicator"),
        )
    }

    @Test
    fun history_row_shows_progress_on_thumbnail_and_status_in_subtitle() {
        val row = codeOf("ui/history/HistoryMediaItemRow.kt")
        assertTrue("历史行进度条叠加在缩略图底边", row.contains("progressFraction = progress"))
        assertTrue(
            "状态文字经资源模板并入副标题，与位置同行",
            row.contains("R.string.history_row_meta_format") &&
                row.contains("locationLabel") &&
                row.contains("progressText") &&
                row.contains("maxLines = 1"),
        )
        assertFalse(
            "历史行不得再单独用一行放进度块",
            row.contains("HistoryProgressBlock(") || row.contains("progressLabel ="),
        )
    }
}
