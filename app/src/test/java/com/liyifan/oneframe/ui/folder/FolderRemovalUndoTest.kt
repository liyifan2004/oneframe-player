/*
[INPUT]: 依赖 JUnit 4、R.string/R.plurals 资源键、主源码 ui.folder（FolderMessage、toNotice）、ui.notice（AppNoticeText）
[OUTPUT]: 导出 FolderRemovalUndoTest（目录非撤销消息 Info 与 LocalizedInfo 到 AppNotice 的资源/复数映射、资源参数与复数保真、始终不携带动作，2 个用例）
[POS]: ui/folder 的非撤销消息映射单元测试。锁定目录页普通消息映射为 AppNotice 的语义；可撤销反馈由 data.undo 基座经全局提示宿主发出。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.notice.AppNoticeText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FolderRemovalUndoTest {
    @Test
    fun info_message_maps_to_plain_notice_without_action() {
        val mapped = FolderMessage.Info("已导出播放列表").toNotice(id = "folder-message-1")

        assertEquals("folder-message-1", mapped.id)
        assertEquals(AppNoticeText.Plain("已导出播放列表"), mapped.text)
        assertNull("目录普通消息不得携带动作", mapped.action)
    }

    @Test
    fun localized_message_preserves_resource_args_and_quantity_without_action() {
        val plural = FolderMessage.LocalizedInfo(
            resId = R.plurals.folder_mark_watched_partial_format,
            args = listOf(2, 1),
            quantity = 2,
        ).toNotice(id = "folder-message-2")

        assertEquals("folder-message-2", plural.id)
        assertEquals(
            AppNoticeText.Quantity(
                resId = R.plurals.folder_mark_watched_partial_format,
                quantity = 2,
                args = listOf(2, 1),
            ),
            plural.text,
        )
        assertNull("目录普通消息不得携带动作", plural.action)

        val resource = FolderMessage.LocalizedInfo(
            resId = R.string.folder_title_renamed,
            args = listOf("新标题"),
        ).toNotice(id = "folder-message-3")
        assertEquals(
            AppNoticeText.Resource(R.string.folder_title_renamed, listOf("新标题")),
            resource.text,
        )
        assertNull("目录普通消息不得携带动作", resource.action)
    }
}
