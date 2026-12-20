/*
[INPUT]: 依赖 JUnit 4、R 的 tags_error_* 字符串资源、data.TagWriteResult、domain（TagMergeError、TagNameError）与同包 TagsError/TagsMessage/toUiMessage/toTagsError
[OUTPUT]: 导出 TagsFeedbackTest（TagsMessage 两种失败消息 NotFound/DeleteFailed 经 toUiMessage 映射为对应错误资源且不携带撤销动作、TagWriteResult/TagMergeError/TagNameError 到 TagsError 的全部映射分支，3 个用例）
[POS]: test/ui/tags 的标签反馈模型纯 JVM 单测。锁定删除/合并成功后的撤销提示由 data.undo 基座承担，页面消息薄映射只承载不可撤销失败文案。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.tags

import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.TagEntity
import com.liyifan.oneframe.data.TagWriteResult
import com.liyifan.oneframe.domain.TagMergeError
import com.liyifan.oneframe.domain.TagNameError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class TagsFeedbackTest {
    @Test
    fun tags_messages_map_to_plain_failure_resources_without_undo_action() {
        val expected = mapOf(
            TagsMessage.NotFound to R.string.tags_error_not_found,
            TagsMessage.DeleteFailed to R.string.tags_error_delete_failed,
        )
        expected.forEach { (message, resId) ->
            val uiMessage = message.toUiMessage()
            assertEquals(resId, uiMessage.resId)
            assertNull("页面消息不得携带撤销动作", uiMessage.undoAction)
            assertFalse("页面消息不得声明可撤销", uiMessage.undoable)
        }
    }

    @Test
    fun tag_write_result_maps_every_outcome_to_tags_error() {
        assertNull(TagWriteResult.Success(TagEntity(name = "a", createdAt = 1L)).toTagsError())
        assertEquals(TagsError.NAME_EMPTY, TagWriteResult.EmptyName.toTagsError())
        assertEquals(TagsError.NAME_TOO_LONG, TagWriteResult.TooLong.toTagsError())
        assertEquals(TagsError.NAME_INVALID, TagWriteResult.InvalidCharacter.toTagsError())
        assertEquals(TagsError.DUPLICATE_NAME, TagWriteResult.DuplicateName.toTagsError())
        assertEquals(TagsError.NOT_FOUND, TagWriteResult.NotFound.toTagsError())
    }

    @Test
    fun tag_name_and_merge_errors_map_to_tags_error() {
        assertEquals(TagsError.NAME_EMPTY, TagNameError.EMPTY.toTagsError())
        assertEquals(TagsError.NAME_TOO_LONG, TagNameError.TOO_LONG.toTagsError())
        assertEquals(TagsError.NAME_INVALID, TagNameError.INVALID_CHARACTER.toTagsError())
        assertEquals(TagsError.MERGE_SAME_TAG, TagMergeError.SAME_TAG.toTagsError())
        assertEquals(TagsError.MERGE_SOURCE_MISSING, TagMergeError.SOURCE_NOT_FOUND.toTagsError())
        assertEquals(TagsError.MERGE_TARGET_MISSING, TagMergeError.TARGET_NOT_FOUND.toTagsError())
    }
}
