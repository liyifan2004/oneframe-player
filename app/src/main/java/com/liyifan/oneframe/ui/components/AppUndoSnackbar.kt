/*
[INPUT]: 依赖 android.annotation.SuppressLint、android.content.Context、androidx.annotation.StringRes、Compose runtime.Composable、ui.Modifier、Material3（SnackbarDuration/SnackbarResult/SnackbarHostState）；同包 AppSnackbarHost 提供 surface 底 + 1dp borderHairline + radiusControl 的主题化 Snackbar 宿主
[OUTPUT]: 导出统一消息模型 AppUndoSnackbarMessage（Info 纯提示 / Undoable 带撤销操作）、appSnackbarMessage 构造器、AppUndoSnackbarHost 主题化宿主、挂起函数 showAppUndoSnackbar 与 resolveAppSnackbarText 本地化文案解析
[POS]: ui/components 的共享可撤销提示基础设施。目录、历史与收藏三页以同一消息模型映射各自业务消息后经 showAppUndoSnackbar 展示：先关闭当前尚未结束的 Snackbar，再按 Info/Undoable 展示短时或带撤销操作的长时（SnackbarDuration.Long）提示，操作触发时回调撤销；resolveAppSnackbarText 统一按 string/plurals 与可选 quantity 解析资源文案，供各页消息模型复用。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import android.annotation.SuppressLint
import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

sealed interface AppUndoSnackbarMessage {
    val text: String
    val undoLabel: String? get() = null
    val onUndo: (() -> Unit)? get() = null
    val undoable: Boolean get() = undoLabel != null && onUndo != null

    data class Info(override val text: String) : AppUndoSnackbarMessage

    data class Undoable(
        override val text: String,
        override val undoLabel: String,
        override val onUndo: () -> Unit,
    ) : AppUndoSnackbarMessage
}

fun appSnackbarMessage(
    text: String,
    undoLabel: String? = null,
    onUndo: (() -> Unit)? = null,
): AppUndoSnackbarMessage = if (undoLabel != null && onUndo != null) {
    AppUndoSnackbarMessage.Undoable(
        text = text,
        undoLabel = undoLabel,
        onUndo = onUndo,
    )
} else {
    AppUndoSnackbarMessage.Info(text = text)
}

@Composable
fun AppUndoSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    AppSnackbarHost(hostState = hostState, modifier = modifier)
}

suspend fun showAppUndoSnackbar(
    snackbarHostState: SnackbarHostState,
    message: AppUndoSnackbarMessage,
) {
    snackbarHostState.currentSnackbarData?.dismiss()
    when (message) {
        is AppUndoSnackbarMessage.Info -> {
            snackbarHostState.showSnackbar(message.text)
        }
        is AppUndoSnackbarMessage.Undoable -> {
            val result = snackbarHostState.showSnackbar(
                message = message.text,
                actionLabel = message.undoLabel,
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) {
                message.onUndo()
            }
        }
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
