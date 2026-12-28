/*
[INPUT]: 依赖 Compose foundation（clickable、layout、shape clip）、Material3（Icon、MaterialTheme、Text）、ui（Alignment、Modifier、graphics.Color）、ui.graphics.vector.ImageVector、ui.semantics（Role、semantics、stateDescription）、ui.theme（AppComponentTokens、AppIconSize、Spacing、appColors）与同包 seekPressRepeat
[OUTPUT]: 导出 internal 可组合 AppMediaActionRow（图标 + 可见 AppTextStyles.label 文字 + accent 着色 + 可选长按重复点击；onClickLabel 与可见文字一致，仅以 stateDescription 补充状态，不额外声明重复 contentDescription）
[POS]: ui/player 媒体信息操作行的统一实现（点击经 rememberAppFocusIndicationForShape(extraSmall) 对齐 6dp 形状焦点环，长按重复经 seekPressRepeat 使用 AppComponentTokens.ShapeCornerRadiusExtraSmall）。QueueMediaInfoSection 的录制屏幕/保存当前画面/逐帧步进/分享时间点/分享文件或链接/外部打开或浏览器打开六个操作全部复用本组件，避免点击语义、触达高度、禁用色与重复朗读规则漂移。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.liyifan.oneframe.ui.theme.AppComponentTokens
import com.liyifan.oneframe.ui.theme.AppIconSize
import com.liyifan.oneframe.ui.theme.AppTextStyles
import com.liyifan.oneframe.ui.theme.Spacing
import com.liyifan.oneframe.ui.theme.appColors
import com.liyifan.oneframe.ui.theme.rememberAppFocusIndicationForShape

@Composable
internal fun AppMediaActionRow(
    icon: ImageVector,
    label: String,
    stateDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = appColors.accent,
    repeating: Boolean = false,
    onClickLabel: String = label,
) {
    val shape = MaterialTheme.shapes.extraSmall
    val interactionSource = remember { MutableInteractionSource() }
    val focusIndication = rememberAppFocusIndicationForShape(shape)
    val interactionModifier = if (repeating) {
        Modifier.seekPressRepeat(
            enabled = enabled,
            onClickLabel = onClickLabel,
            focusCornerRadius = AppComponentTokens.ShapeCornerRadiusExtraSmall,
            onClick = onClick,
        )
    } else {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = focusIndication,
            enabled = enabled,
            role = Role.Button,
            onClickLabel = onClickLabel,
            onClick = onClick,
        )
    }
    Row(
        modifier = modifier
            .clip(shape)
            .then(interactionModifier)
            .heightIn(min = AppComponentTokens.TouchTarget)
            .semantics(mergeDescendants = true) {
                this.stateDescription = stateDescription
            }
            .padding(horizontal = Spacing.s4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(AppIconSize.s20),
        )
        Spacer(Modifier.width(Spacing.s4))
        Text(
            text = label,
            style = AppTextStyles.label,
            color = tint,
        )
    }
}
