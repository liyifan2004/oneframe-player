/*
[INPUT]: 依赖 android.annotation.SuppressLint、android.content.Context、androidx.annotation（AnyRes、StringRes）、Compose runtime.Composable 与 ui.res（stringResource、pluralStringResource）
[OUTPUT]: 导出 AppUiMessage（统一一次性消息模型：直出文本或资源 ID + 参数 + 可选复数 quantity + 可选撤销动作）、AppUiUndoAction、appUiText/appUiResource 构造器、AppUiMessage.resolveText(context)/asComposableText()/undoable 与 resolveAppSnackbarText 文案解析
[POS]: ui/components 的统一一次性消息模型。收藏、搜索、目录、标签、历史、首页与隐藏媒体页的业务消息类型经各自 toUiMessage 映射到本模型，由共享文案解析器统一渲染；业务语义与撤销目标仍由各页消息类型携带。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import android.annotation.SuppressLint
import android.content.Context
import androidx.annotation.AnyRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource

/**
 * 统一一次性 UI 消息模型：text 非空时直出，否则按 resId + args + 可选复数 quantity 解析资源；
 * undoAction 非空表示该消息可撤销，kind 与 targets 供页面映射回对应 ViewModel 撤销动作。
 */
data class AppUiMessage(
    val text: String? = null,
    @AnyRes val resId: Int = 0,
    val args: List<Any> = emptyList(),
    val quantity: Int? = null,
    val undoAction: AppUiUndoAction? = null,
) {
    val undoable: Boolean
        get() = undoAction != null
}

/** 统一撤销动作描述：kind 区分页面动作类型，targets 保存定向目标标识，targetText 保存文本目标（如查询词）。 */
data class AppUiUndoAction(
    val kind: String = DEFAULT_KIND,
    val targets: List<Long> = emptyList(),
    val targetText: String? = null,
) {
    companion object {
        const val DEFAULT_KIND = "default"

        fun of(
            kind: String = DEFAULT_KIND,
            id: Long? = null,
            text: String? = null,
        ): AppUiUndoAction = AppUiUndoAction(
            kind = kind,
            targets = listOfNotNull(id),
            targetText = text,
        )

        fun ofIds(kind: String = DEFAULT_KIND, ids: List<Long> = emptyList()): AppUiUndoAction = AppUiUndoAction(kind = kind, targets = ids)
    }
}

fun appUiText(text: String, undoAction: AppUiUndoAction? = null): AppUiMessage = AppUiMessage(text = text, undoAction = undoAction)

fun appUiResource(
    @AnyRes resId: Int,
    args: List<Any> = emptyList(),
    quantity: Int? = null,
    undoAction: AppUiUndoAction? = null,
): AppUiMessage = AppUiMessage(
    resId = resId,
    args = args,
    quantity = quantity,
    undoAction = undoAction,
)

/** 按当前 Context 语言解析消息文案：直出文本优先，其余委托共享 string/plurals 与 quantity 解析。 */
fun AppUiMessage.resolveText(context: Context): String {
    text?.let { return it }
    return resolveAppSnackbarText(context, resId, args, quantity)
}

/** 组合内按当前语言解析消息文案：等价于 resolveText 的 Compose 版本。 */
@Composable
fun AppUiMessage.asComposableText(): String {
    text?.let { return it }
    val quantityValue = quantity
    return when {
        quantityValue != null -> pluralStringResource(resId, quantityValue, *args.toTypedArray())
        args.isEmpty() -> stringResource(resId)
        else -> stringResource(resId, *args.toTypedArray())
    }
}

@SuppressLint("ResourceType")
fun resolveAppSnackbarText(
    context: Context,
    @StringRes resId: Int,
    args: List<Any> = emptyList(),
    quantity: Int? = null,
): String = when {
    quantity != null -> context.resources.getQuantityString(
        resId,
        quantity,
        *args.toTypedArray(),
    )
    args.isEmpty() -> context.getString(resId)
    else -> context.getString(resId, *args.toTypedArray())
}
