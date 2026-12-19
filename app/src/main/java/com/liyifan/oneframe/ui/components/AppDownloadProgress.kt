/*
[INPUT]: 依赖 Compose foundation（layout.Arrangement/Column/Row/fillMaxWidth）、Material3.Text、runtime（Composable、stringResource）、ui（Alignment、Modifier）、R.string.update_cancel、ui.theme（AppSpacing、AppIcons、AppTextStyles、Spacing、appDesignPalette、tabular）与同包（AppButton、AppButtonOptions、AppButtonVariant、AppLinearProgress）
[OUTPUT]: 导出 AppDownloadProgressOptions(title, statusText, onCancel, cancelText) 与 AppDownloadProgress(progress, modifier, options) 下载进度行：标题 item、状态 caption、百分比 label 等宽数字、4dp AppLinearProgress 与 Ghost 取消按钮
[POS]: ui/components 的下载进度行统一实现。供更新流程与 W1–W4 其他下载场景复用，进度条固定使用新 AppLinearProgress 的 surfaceSunken/borderControl/accent 三色不得覆写，取消按钮经 AppButton ghost 自带触觉与焦点环；不投影、不承载瞬时提示。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.liyifan.oneframe.R
import com.liyifan.oneframe.ui.theme.AppIcons
import com.liyifan.oneframe.ui.theme.AppSpacing
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appDesignPalette
import com.liyifan.oneframe.ui.theme.tabular
import kotlin.math.roundToInt

private const val PERCENT_SCALE: Float = 100f

data class AppDownloadProgressOptions(
    val title: String? = null,
    val statusText: String? = null,
    val onCancel: (() -> Unit)? = null,
    val cancelText: String? = null,
)

@Composable
private fun AppDownloadProgressHeader(
    title: String?,
    statusText: String?,
    percentText: String,
) {
    val palette = appDesignPalette
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.tightGap),
        ) {
            if (!title.isNullOrBlank()) {
                Text(text = title, style = AppTextStyles.item, color = palette.textPrimary)
            }
            if (!statusText.isNullOrBlank()) {
                Text(text = statusText, style = AppTextStyles.caption, color = palette.textSecondary)
            }
        }
        Text(
            text = percentText,
            style = AppTextStyles.label.tabular(),
            color = palette.textSecondary,
        )
    }
}

@Composable
fun AppDownloadProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    options: AppDownloadProgressOptions = AppDownloadProgressOptions(),
) {
    val palette = appDesignPalette
    val clamped = progress.coerceIn(0f, 1f)
    val percentText = "${(clamped * PERCENT_SCALE).roundToInt()}%"
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(Spacing.s8),
    ) {
        AppDownloadProgressHeader(
            title = options.title,
            statusText = options.statusText,
            percentText = percentText,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
        ) {
            AppLinearProgress(
                fraction = clamped,
                modifier = Modifier.weight(1f),
                contentDescription = options.title,
            )
            if (options.onCancel != null) {
                AppButton(
                    text = options.cancelText ?: stringResource(R.string.update_cancel),
                    onClick = options.onCancel,
                    variant = AppButtonVariant.Ghost,
                    options = AppButtonOptions(leadingIcon = AppIcons.Close),
                )
            }
        }
    }
}
