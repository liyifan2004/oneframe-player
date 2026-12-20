/*
[INPUT]: 依赖 JUnit 4、java.io.File 与 test/testing.KotlinSourceScanner；依赖主源码 ui.folder 的 FolderScrollEntry、resolveFolderScrollRestore、folderMediaLazyIndex、FolderScrollMemory
[OUTPUT]: 导出 FolderScrollPolicyTest（状态以 scrollKey 为键重建并首帧落在锚点行或记忆位置、不用 Saver 保存 Lazy 状态、同布局按索引与跨布局按媒体锚点恢复、媒体惰性索引映射、滚动记忆往返与滚动恢复源码门禁 4 个用例）
[POS]: test/ui/folder 的滚动恢复规则测试。锁定 scrollKey 变化与配置重建时以锚点行或记忆位置重建状态、位置只取自滚动记忆并持续经 snapshotFlow 写回、双窗格与单栏切换按首个可见媒体 id 锚点定位而不复用另一形态的条目索引。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import com.liyifan.oneframe.testing.KotlinSourceScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FolderScrollPolicyTest {
    private val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
    private val mainJavaDir: File by lazy { KotlinSourceScanner.resolveMainJavaDir(workingDir) }

    @Test
    fun folder_content_recreates_state_on_key_change_and_persists_scroll() {
        val sources = KotlinSourceScanner.kotlinSources(mainJavaDir)
        val content = sources.first {
            KotlinSourceScanner.relativePath(it, mainJavaDir) == "ui/folder/FolderContent.kt"
        }.readText(Charsets.UTF_8)
        val code = KotlinSourceScanner.maskNonCode(content)
        assertTrue(
            "网格与列表都必须以 scrollKey 为键创建状态",
            code.contains("val gridState = remember(scrollKey) {") &&
                code.contains("val listState = remember(scrollKey) {"),
        )
        assertFalse(
            "不得用 Saver 保存 Lazy 状态，位置只取自滚动记忆",
            code.contains("LazyGridState.Saver") || code.contains("LazyListState.Saver"),
        )
        assertTrue(
            "状态首帧必须落在锚点行或记忆位置",
            code.contains("firstVisibleItemIndex = anchorIndex ?: initialScroll?.getOrNull(0) ?: 0") &&
                code.contains("firstVisibleItemScrollOffset = if (anchorIndex != null) 0 else initialScroll?.getOrNull(1) ?: 0"),
        )
        assertFalse("不得保留已废弃的滚动应用副作用", code.contains("restoredScrollKey"))
        assertTrue("写回必须等待首帧布局完成", code.contains("filterNotNull()"))
        assertTrue("锚点必须取首个媒体项键", code.contains("firstOrNull { item -> item.key is Long }"))
        assertTrue("滚动位置必须持续经 snapshotFlow 写回", code.contains("snapshotFlow"))
        assertTrue("网格与列表都必须写回带 key 的滚动快照", code.contains("saveScrollForComposition(scrollKey"))
        assertFalse("不得用 DisposableEffect 依赖旧 key 的 onDispose 覆盖滚动记忆", code.contains("DisposableEffect"))

        val screen = KotlinSourceScanner.folderScreenSource(mainJavaDir, mask = false)
        assertTrue(
            "FolderScreen 必须按不含布局后缀的记忆键写入布局形态、索引、偏移与锚点",
            screen.contains("val saveScroll: (String, Int, Int, Long?) -> Unit") &&
                screen.contains("scrollMemory.put(memoryKey, layoutTag, index, offset, anchor)") &&
                screen.contains("val memoryKey = scrollKey.dropLast(layoutTag.length + 1)") &&
                screen.contains("resolveFolderScrollRestore(scrollMemory[memoryKey], layoutTag)"),
        )
    }

    @Test
    fun scroll_restore_uses_index_within_same_layout_and_media_anchor_across_layouts() {
        val sameLayout = resolveFolderScrollRestore(
            FolderScrollEntry(layout = "dual", index = 42, offset = 12, anchorMediaId = 7L),
            layout = "dual",
        )
        assertEquals(listOf(42, 12), sameLayout.initialScroll)
        assertNull(sameLayout.anchorMediaId)

        val crossLayout = resolveFolderScrollRestore(
            FolderScrollEntry(layout = "dual", index = 42, offset = 12, anchorMediaId = 7L),
            layout = "single",
        )
        assertNull("跨布局不得复用另一形态的条目索引", crossLayout.initialScroll)
        assertEquals(7L, crossLayout.anchorMediaId)

        val withoutAnchor = resolveFolderScrollRestore(
            FolderScrollEntry(layout = "single", index = 3, offset = 0, anchorMediaId = null),
            layout = "dual",
        )
        assertNull(withoutAnchor.initialScroll)
        assertNull(withoutAnchor.anchorMediaId)

        val noMemory = resolveFolderScrollRestore(null, layout = "single")
        assertNull(noMemory.initialScroll)
        assertNull(noMemory.anchorMediaId)
    }

    @Test
    fun media_lazy_index_maps_position_to_layout_structure() {
        assertNull(folderMediaLazyIndex(hasHeader = true, subfolderCount = 2, hasItems = true, mediaPosition = -1))
        assertEquals(
            "单栏列表：头部 + 子文件夹区段标题 + 2 个子文件夹 + 媒体区段标题之后第 2 个媒体",
            6,
            folderMediaLazyIndex(hasHeader = true, subfolderCount = 2, hasItems = true, mediaPosition = 1),
        )
        assertEquals(
            "双窗格右栏：无子文件夹区段，头部 + 媒体区段标题之后第 2 个媒体",
            3,
            folderMediaLazyIndex(hasHeader = true, subfolderCount = 0, hasItems = true, mediaPosition = 1),
        )
        assertEquals(
            "网格按列数对齐到所在行行首",
            2 + 6,
            folderMediaLazyIndex(hasHeader = true, subfolderCount = 0, hasItems = true, mediaPosition = 7, columns = 3),
        )
        assertNull(
            "列数非法时不做映射",
            folderMediaLazyIndex(hasHeader = false, subfolderCount = 0, hasItems = true, mediaPosition = 0, columns = 0),
        )
    }

    @Test
    fun scroll_memory_round_trips_layout_index_offset_and_anchor() {
        val memory = FolderScrollMemory()
        memory.put("list:Movies", "dual", 12, 34, 56L)
        memory.put("list:Music", "single", 1, 2, null)
        assertEquals(FolderScrollEntry("dual", 12, 34, 56L), memory["list:Movies"])
        assertEquals(FolderScrollEntry("single", 1, 2, null), memory["list:Music"])

        val restored = FolderScrollMemory(memory.snapshot())
        assertEquals(FolderScrollEntry("dual", 12, 34, 56L), restored["list:Movies"])
        assertEquals(FolderScrollEntry("single", 1, 2, null), restored["list:Music"])
        assertNull(FolderScrollMemory(mapOf("broken" to listOf<Any>(1, 2))).get("broken"))
    }
}
