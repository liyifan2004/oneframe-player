/*
[INPUT]: 依赖 JUnit 4、R.string/R.plurals 资源键、主源码 ui.folder（FolderMessage、toUiMessage）
[OUTPUT]: 导出 FolderRemovalUndoTest（目录非撤销消息 Info 与 LocalizedInfo 到共享 AppUiMessage 的薄映射、资源参数与复数保真、始终不携带撤销动作，2 个用例）
[POS]: ui/folder 的非撤销消息映射单元测试。锁定目录页移除内存撤销快照后剩余普通消息模型的映射语义；可撤销反馈改由 data.undo 基座经全局提示宿主发出。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import com.liyifan.oneframe.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class FolderRemovalUndoTest {
    @Test
    fun info_message_maps_to_plain_non_undoable_message() {
        val mapped = FolderMessage.Info("已导出播放列表").toUiMessage()

        assertEquals("已导出播放列表", mapped.text)
        assertFalse(mapped.undoable)
        assertNull(mapped.undoAction)
    }

    @Test
    fun localized_message_preserves_resource_args_and_quantity_without_undo_action() {
        val mapped = FolderMessage.LocalizedInfo(
            resId = R.plurals.folder_mark_watched_partial_format,
            args = listOf(2, 1),
            quantity = 2,
        ).toUiMessage()

        assertEquals(R.plurals.folder_mark_watched_partial_format, mapped.resId)
        assertEquals(listOf<Any>(2, 1), mapped.args)
        assertEquals(2, mapped.quantity ?: -1)
        assertFalse(mapped.undoable)
        assertNull(mapped.undoAction)
    }
}
