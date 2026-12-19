/*
[INPUT]: 依赖 Compose foundation（layout.Arrangement/Column/Row/Spacer/fillMaxWidth/height）、Material3.Text、runtime（Composable、LaunchedEffect、remember、withFrameNanos）、ui（Modifier、focus.FocusRequester/focusRequester、semantics.heading/semantics）、ui.theme（AppTextStyles、Spacing、appDesignPalette）与同包（AppBottomSheet、AppButton、AppButtonOptions、AppButtonVariant）
[OUTPUT]: 导出 AppConfirmSheetTexts(title, message, confirmText, dismissText)、AppConfirmSheetOptions(destructive, confirming) 与 AppConfirmSheet(texts, onConfirm, onDismiss, modifier, options) 确认弹层：经 AppBottomSheet 实现、标题 heading、正文 body textSecondary、默认焦点在取消按钮、下滑关闭等于取消、确认按钮走 AppButton primary/danger 实底并防重复提交（confirming 禁用并加载）与 internal AppConfirmSheetContent 供预览
[POS]: ui/components 的新设计不可逆操作确认弹层唯一实现。默认焦点落在取消按钮降低误触风险；破坏操作确认按钮使用 danger 实底与 DESTRUCTIVE 触觉；可下滑关闭、无投影、无 M3 AlertDialog 外观，供 W1–W4 迁移破坏性确认。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette

data class AppConfirmSheetTexts(
    val title: String,
    val message: String,
    val confirmText: String,
    val dismissText: String,
)

data class AppConfirmSheetOptions(
    val destructive: Boolean = false,
    val confirming: Boolean = false,
)

@Composable
fun AppConfirmSheet(
    texts: AppConfirmSheetTexts,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    options: AppConfirmSheetOptions = AppConfirmSheetOptions(),
) {
    val cancelRequester = remember { FocusRequester() }
    AppBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
    ) {
        AppConfirmSheetContent(
            texts = texts,
            onConfirm = onConfirm,
            onDismiss = onDismiss,
            options = options,
            cancelFocusRequester = cancelRequester,
        )
    }
}

@Composable
internal fun AppConfirmSheetContent(
    texts: AppConfirmSheetTexts,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    options: AppConfirmSheetOptions = AppConfirmSheetOptions(),
    cancelFocusRequester: FocusRequester? = null,
) {
    val palette = appDesignPalette
    val dialogView = LocalView.current
    var cancelFocused by remember { mutableStateOf(false) }
    if (cancelFocusRequester != null) {
        LaunchedEffect(cancelFocusRequester) {
            if (cancelFocused) return@LaunchedEffect
            withFrameNanos { }
            dialogView.requestFocusFromTouch()
            withFrameNanos { }
            cancelFocusRequester.requestFocus()
        }
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = texts.title,
            style = AppTextStyles.heading,
            color = palette.textPrimary,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(Spacing.s8))
        Text(
            text = texts.message,
            style = AppTextStyles.body,
            color = palette.textSecondary,
        )
        Spacer(Modifier.height(Spacing.s12))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
        ) {
            AppButton(
                text = texts.dismissText,
                onClick = onDismiss,
                variant = AppButtonVariant.Secondary,
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { cancelFocused = it.hasFocus }
                    .then(
                        if (cancelFocusRequester != null) {
                            Modifier.focusRequester(cancelFocusRequester)
                        } else {
                            Modifier
                        },
                    ),
            )
            AppButton(
                text = texts.confirmText,
                onClick = onConfirm,
                variant = if (options.destructive) AppButtonVariant.Destructive else AppButtonVariant.Primary,
                options = AppButtonOptions(
                    enabled = !options.confirming,
                    loading = options.confirming,
                ),
                modifier = Modifier.weight(1f),
            )
        }
    }
}
