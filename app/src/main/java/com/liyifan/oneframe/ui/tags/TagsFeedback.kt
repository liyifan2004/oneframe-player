/*
[INPUT]: 依赖 Compose runtime、ui.res.stringResource 与 R.string 的 tags_* 字符串资源；依赖 data.TagWriteResult；依赖 domain（TagMergeError、TagNameError、TagPolicy）；依赖 ui.components（AppUiMessage、AppUiUndoAction、appUiResource、asComposableText）、ui.notice（AppNotice、AppNoticeAction、AppNoticeTone）
[OUTPUT]: 导出 TagsError、TagsMessage（含 Deleted(tagName, deleteId)/DeleteUndone/DeleteUndoFailed 与 Merged/MergeUndone/MergeUndoFailed）、TagsMessage.toUiMessage() 统一消息薄映射、TagsError 映射扩展（TagNameError.toTagsError、TagWriteResult.toTagsError、TagMergeError.toTagsError）与可组合文案映射 tagsErrorMessage、tagsMessageText（经统一模型解析）、tagsMessageTone（失败类消息取 DANGER）与 tagsMessageNotice（映射为带可选「撤销」动作的 AppNotice）
[POS]: ui/tags 的标签错误与一次性消息模型层（含删除撤销与合并撤销成功/失败消息）。TagsViewModel 用枚举保存校验、写库与合并错误；重命名/创建错误仅经回调展示内联错误，TagsScreen 与编辑/合并弹窗在 Composable 中按当前语言渲染内联错误；一次性消息经 tagsMessageText 解析文案并由 tagsMessageNotice 映射为全局提示，TagsRoute 投递至 LocalAppNoticeController。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.tags

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.liyifan.oneframe.R
import com.liyifan.oneframe.data.TagWriteResult
import com.liyifan.oneframe.domain.TagMergeError
import com.liyifan.oneframe.domain.TagNameError
import com.liyifan.oneframe.domain.TagPolicy
import com.liyifan.oneframe.ui.components.AppUiMessage
import com.liyifan.oneframe.ui.components.AppUiUndoAction
import com.liyifan.oneframe.ui.components.appUiResource
import com.liyifan.oneframe.ui.components.asComposableText
import com.liyifan.oneframe.ui.notice.AppNotice
import com.liyifan.oneframe.ui.notice.AppNoticeAction
import com.liyifan.oneframe.ui.notice.AppNoticeTone

/** 标签页错误枚举；UI 经 tagsErrorMessage 按当前语言渲染文案。 */
enum class TagsError {
    NAME_EMPTY,
    NAME_TOO_LONG,
    NAME_INVALID,
    DUPLICATE_NAME,
    NOT_FOUND,
    CREATE_FAILED,
    RENAME_FAILED,
    DELETE_FAILED,
    MERGE_FAILED,
    MERGE_SAME_TAG,
    MERGE_SOURCE_MISSING,
    MERGE_TARGET_MISSING,
}

/** 标签页单次提示消息；Deleted/Merged 携带撤销标识，改名与创建错误只走弹窗/输入框内联回调。 */
sealed interface TagsMessage {
    data class Deleted(val tagName: String, val deleteId: Long) : TagsMessage

    data object NotFound : TagsMessage

    data object DeleteFailed : TagsMessage

    data class DeleteUndone(val tagName: String) : TagsMessage

    data object DeleteUndoFailed : TagsMessage

    data class Merged(val targetName: String, val mergeId: Long) : TagsMessage

    data class MergeUndone(val sourceName: String) : TagsMessage

    data object MergeUndoFailed : TagsMessage
}

/** 标签消息到统一一次性消息模型的薄映射：保留删除/合并撤销目标与参数。 */
internal fun TagsMessage.toUiMessage(): AppUiMessage = when (this) {
    is TagsMessage.Deleted -> appUiResource(
        resId = R.string.tags_message_deleted,
        undoAction = AppUiUndoAction.of(kind = "DELETE", id = deleteId, text = tagName),
    )
    TagsMessage.NotFound -> appUiResource(R.string.tags_error_not_found)
    TagsMessage.DeleteFailed -> appUiResource(R.string.tags_error_delete_failed)
    is TagsMessage.DeleteUndone -> appUiResource(
        resId = R.string.tags_message_delete_undone_format,
        args = listOf(tagName),
    )
    TagsMessage.DeleteUndoFailed -> appUiResource(R.string.tags_message_delete_undo_failed)
    is TagsMessage.Merged -> appUiResource(
        resId = R.string.tags_message_merged_format,
        args = listOf(targetName),
        undoAction = AppUiUndoAction.of(kind = "MERGE", id = mergeId, text = targetName),
    )
    is TagsMessage.MergeUndone -> appUiResource(
        resId = R.string.tags_message_merge_undone_format,
        args = listOf(sourceName),
    )
    TagsMessage.MergeUndoFailed -> appUiResource(R.string.tags_message_merge_undo_failed)
}

internal fun TagNameError.toTagsError(): TagsError = when (this) {
    TagNameError.EMPTY -> TagsError.NAME_EMPTY
    TagNameError.TOO_LONG -> TagsError.NAME_TOO_LONG
    TagNameError.INVALID_CHARACTER -> TagsError.NAME_INVALID
}

internal fun TagWriteResult.toTagsError(): TagsError? = when (this) {
    is TagWriteResult.Success -> null
    TagWriteResult.EmptyName -> TagsError.NAME_EMPTY
    TagWriteResult.TooLong -> TagsError.NAME_TOO_LONG
    TagWriteResult.InvalidCharacter -> TagsError.NAME_INVALID
    TagWriteResult.DuplicateName -> TagsError.DUPLICATE_NAME
    TagWriteResult.NotFound -> TagsError.NOT_FOUND
}

internal fun TagMergeError.toTagsError(): TagsError = when (this) {
    TagMergeError.SAME_TAG -> TagsError.MERGE_SAME_TAG
    TagMergeError.SOURCE_NOT_FOUND -> TagsError.MERGE_SOURCE_MISSING
    TagMergeError.TARGET_NOT_FOUND -> TagsError.MERGE_TARGET_MISSING
}

@Composable
internal fun tagsErrorMessage(error: TagsError): String = when (error) {
    TagsError.NAME_EMPTY -> stringResource(R.string.tags_error_name_empty)
    TagsError.NAME_TOO_LONG -> stringResource(
        R.string.tags_error_name_too_long,
        TagPolicy.MAX_NAME_CODE_POINTS,
    )
    TagsError.NAME_INVALID -> stringResource(R.string.tags_error_name_invalid)
    TagsError.DUPLICATE_NAME -> stringResource(R.string.tags_error_duplicate)
    TagsError.NOT_FOUND -> stringResource(R.string.tags_error_not_found)
    TagsError.CREATE_FAILED -> stringResource(R.string.tags_error_create_failed)
    TagsError.RENAME_FAILED -> stringResource(R.string.tags_error_rename_failed)
    TagsError.DELETE_FAILED -> stringResource(R.string.tags_error_delete_failed)
    TagsError.MERGE_FAILED -> stringResource(R.string.tags_error_merge_failed)
    TagsError.MERGE_SAME_TAG -> stringResource(R.string.tags_error_merge_same)
    TagsError.MERGE_SOURCE_MISSING -> stringResource(R.string.tags_error_merge_source_missing)
    TagsError.MERGE_TARGET_MISSING -> stringResource(R.string.tags_error_merge_target_missing)
}

@Composable
internal fun tagsMessageText(message: TagsMessage): String = message.toUiMessage().asComposableText()

/** 失败类标签消息使用危险语气，其余使用中性语气。 */
internal fun tagsMessageTone(message: TagsMessage): AppNoticeTone = when (message) {
    TagsMessage.NotFound,
    TagsMessage.DeleteFailed,
    TagsMessage.DeleteUndoFailed,
    TagsMessage.MergeUndoFailed,
    -> AppNoticeTone.DANGER
    is TagsMessage.Deleted,
    is TagsMessage.DeleteUndone,
    is TagsMessage.Merged,
    is TagsMessage.MergeUndone,
    -> AppNoticeTone.NEUTRAL
}

/** 把标签页一次性消息映射为全局提示：删除与合并消息附「撤销」动作，其余仅展示文案。 */
internal fun tagsMessageNotice(
    message: TagsMessage,
    id: String,
    text: String,
    undoLabel: String,
    onUndo: (TagsMessage) -> Unit,
): AppNotice = AppNotice.plain(
    id = id,
    text = text,
    tone = tagsMessageTone(message),
    action = when (message) {
        is TagsMessage.Deleted -> AppNoticeAction(label = undoLabel) { onUndo(message) }
        is TagsMessage.Merged -> AppNoticeAction(label = undoLabel) { onUndo(message) }
        else -> null
    },
)
