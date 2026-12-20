/*
[INPUT]: 依赖 Compose runtime、ui.res.stringResource 与 R.string 的 tags_* 字符串资源；依赖 data.TagWriteResult；依赖 domain（TagMergeError、TagNameError、TagPolicy）；依赖 ui.components（AppUiMessage、appUiResource、asComposableText）、ui.notice（AppNotice、AppNoticeTone）
[OUTPUT]: 导出 TagsError、TagsMessage（不可撤销失败消息 NotFound/DeleteFailed）、TagsMessage.toUiMessage() 统一消息薄映射、TagsError 映射扩展（TagNameError.toTagsError、TagWriteResult.toTagsError、TagMergeError.toTagsError）与可组合文案映射 tagsErrorMessage、tagsMessageText（经统一模型解析）、tagsMessageTone（失败消息取 DANGER）与 tagsMessageNotice（映射为不带动作的 AppNotice）
[POS]: ui/tags 的标签错误与一次性消息模型层。TagsViewModel 用枚举保存校验、写库与合并错误；创建/重命名与合并校验/失败错误经回调展示弹窗内联错误，NotFound/DeleteFailed 经 TagsRoute 投递全局提示通道，映射结果不含撤销动作（撤销提示与撤销执行由 data.undo 基座与全局 AppNoticeHost 承担）。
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
import com.liyifan.oneframe.ui.components.appUiResource
import com.liyifan.oneframe.ui.components.asComposableText
import com.liyifan.oneframe.ui.notice.AppNotice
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

/** 标签页不可撤销的失败消息；成功后的撤销提示由 data.undo 基座经全局提示宿主发出。 */
sealed interface TagsMessage {
    data object NotFound : TagsMessage

    data object DeleteFailed : TagsMessage
}

/** 标签消息到统一一次性消息模型的薄映射：只承载普通失败文案，不携带撤销动作。 */
internal fun TagsMessage.toUiMessage(): AppUiMessage = when (this) {
    TagsMessage.NotFound -> appUiResource(R.string.tags_error_not_found)
    TagsMessage.DeleteFailed -> appUiResource(R.string.tags_error_delete_failed)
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
    -> AppNoticeTone.DANGER
}

/** 把标签页一次性消息映射为全局提示：只展示文案与失败语气，不带动作。 */
internal fun tagsMessageNotice(
    message: TagsMessage,
    id: String,
    text: String,
): AppNotice = AppNotice.plain(
    id = id,
    text = text,
    tone = tagsMessageTone(message),
)
