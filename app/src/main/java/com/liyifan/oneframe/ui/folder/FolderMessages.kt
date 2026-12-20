/*
[INPUT]: 依赖 android.content.Context、Compose ui.res（pluralStringResource、stringResource）、ui.notice（AppNotice）与同包 FolderMessage
[OUTPUT]: 导出 internal FolderMessage.toNotice(id) 映射为 AppNotice（Info 为纯文本，LocalizedInfo 为带参数资源或复数资源）与 internal FolderMessage.resolveText(context) 按当前语言解析纯文本
[POS]: ui/folder 的非撤销消息到全局提示的映射与文案解析层。FolderRoute 用 toNotice 投递全局提示由 AppNoticeHost 延迟解析；PlayerScreen 标签 HUD 用 resolveText 解析文本；可撤销反馈由 data.undo 基座经全局 AppNoticeHost 自动发出。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.liyifan.oneframe.ui.notice.AppNotice

internal fun FolderMessage.toNotice(id: String): AppNotice = when (this) {
    is FolderMessage.Info -> AppNotice.plain(id = id, text = text)
    is FolderMessage.LocalizedInfo -> if (quantity != null) {
        AppNotice.plural(id = id, resId = resId, quantity = quantity, args = args)
    } else {
        AppNotice.resource(id = id, resId = resId, args = args)
    }
}

@Composable
internal fun FolderMessage.asText(): String = when (this) {
    is FolderMessage.Info -> text
    is FolderMessage.LocalizedInfo -> if (quantity != null) {
        pluralStringResource(resId, quantity, *args.toTypedArray())
    } else if (args.isEmpty()) {
        stringResource(resId)
    } else {
        stringResource(resId, *args.toTypedArray())
    }
}

internal fun FolderMessage.resolveText(context: Context): String = when (this) {
    is FolderMessage.Info -> text
    is FolderMessage.LocalizedInfo -> with(context.resources) {
        when {
            quantity != null -> getQuantityString(resId, quantity, *args.toTypedArray())
            args.isEmpty() -> getString(resId)
            else -> getString(resId, *args.toTypedArray())
        }
    }
}
