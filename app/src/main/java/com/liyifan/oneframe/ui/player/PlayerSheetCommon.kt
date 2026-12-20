/*
[INPUT]: 依赖 Compose Material3 ButtonDefaults/Icon/MaterialTheme/Text、foundation.layout.PaddingValues/Row/Spacer/heightIn/size/width、runtime.Composable、ui.Modifier、ui.graphics.vector.ImageVector、ui.components.AppTextButton 与 ui.theme（AppIconSize、AppComponentTokens、Spacing、appColors）
[OUTPUT]: 导出 internal 的可复用文本操作按钮 SheetTextAction（可选 modifier 与 leadingIcon；48dp 最小触达高度，禁用态使用三级文字色，复用 AppTextButton 统一焦点环与内置 ripple，图标仅装饰不重复朗读）
[POS]: ui/player 弹层集合的共享基础组件。被 PlayerSettingsSpeedSection、VolumeSheets、BrightnessTimerSheets、TrackSelectionSheet、QueueSheet 与错误遮罩引用，统一各弹层底部文本按钮与队列撤销按钮的排版、可选前置图标、圆角点击态与禁用配色，不再维护自定义 indication=null、裸 TextButton 与局部圆角常量。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.liyifan.oneframe.ui.components.AppTextButton
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appColors

@Composable
internal fun SheetTextAction(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
) {
    AppTextButton(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.textButtonColors(
            contentColor = appColors.accent,
            disabledContentColor = appColors.textTertiary,
        ),
        contentPadding = PaddingValues(horizontal = Spacing.s8),
        modifier = modifier.heightIn(min = AppComponentTokens.TouchTarget),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(AppIconSize.s18),
            )
            Spacer(Modifier.width(Spacing.s4))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}
