/*
[INPUT]: 依赖 android.content.Context、ui.components（resolveAppSnackbarText）与同包 FolderMessage 与 toUiMessage 薄映射
[OUTPUT]: 导出 internal FolderMessage.resolveText(context) 非撤销提示文本解析
[POS]: ui/folder 的非撤销消息文案解析层。FolderMessage 经 toUiMessage 映射为共享 AppUiMessage 后由 resolveAppSnackbarText 按当前语言资源渲染并支持复数 quantity；可撤销反馈由 data.undo 基座经全局 AppNoticeHost 自动发出，本文件不再提供撤销提示映射。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.folder

import android.content.Context
import com.liyifan.oneframe.ui.components.resolveAppSnackbarText

internal fun FolderMessage.resolveText(context: Context): String {
    val message = toUiMessage()
    val rawText = message.text
    if (rawText != null) return rawText
    return resolveAppSnackbarText(context, message.resId, message.args, message.quantity)
}
