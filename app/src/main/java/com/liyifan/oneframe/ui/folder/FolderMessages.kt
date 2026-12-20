/*
[INPUT]: 依赖 android.content.Context、ui.notice（AppNotice、AppNoticeText、resolveNoticePluralText、resolveNoticeResourceText）与同包 FolderMessage
[OUTPUT]: 导出 internal FolderMessage.toNotice(id) 映射为 AppNotice（Info 为纯文本，LocalizedInfo 为带参数资源或复数资源）与 internal FolderMessage.resolveText(context) 按当前语言解析纯文本
[POS]: ui/folder 的非撤销消息到全局提示的映射与文案解析层。FolderRoute 用 toNotice 投递全局提示由 AppNoticeHost 延迟解析；PlayerScreen 标签 HUD 用 resolveText 解析文本；可撤销反馈由 data.undo 基座经全局 AppNoticeHost 自动发出。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import android.content.Context
import com.liyifan.oneframe.ui.notice.AppNotice
import com.liyifan.oneframe.ui.notice.AppNoticeText
import com.liyifan.oneframe.ui.notice.resolveNoticePluralText
import com.liyifan.oneframe.ui.notice.resolveNoticeResourceText

internal fun FolderMessage.toNotice(id: String): AppNotice = when (this) {
    is FolderMessage.Info -> AppNotice.plain(id = id, text = text)
    is FolderMessage.LocalizedInfo -> AppNotice(
        id = id,
        text = if (quantity != null) {
            AppNoticeText.Quantity(resId = resId, quantity = quantity, args = args)
        } else {
            AppNoticeText.Resource(resId = resId, args = args)
        },
    )
}

internal fun FolderMessage.resolveText(context: Context): String = when (this) {
    is FolderMessage.Info -> text
    is FolderMessage.LocalizedInfo -> if (quantity != null) {
        resolveNoticePluralText(
            context = context,
            resId = resId,
            quantity = quantity,
            args = args,
        )
    } else {
        resolveNoticeResourceText(
            context = context,
            resId = resId,
            args = args,
        )
    }
}
